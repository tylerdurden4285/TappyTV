package com.td.tappytv;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Walks the public channels about once a week, a little each hour the TV is awake, and stays out of the way while anything plays.
 * Start one by hand: adb shell cmd jobscheduler run -f com.td.tappytv 1
 */
@androidx.media3.common.util.UnstableApi
public final class Checker extends JobService {
    private static final int JOB = 1, LAP_DAYS = 7, AT_ONCE = 2, BATCH = 60;
    private static final long RUN_MS = 8 * 60_000L;              // Android ends a job after 10 minutes
    private static final double OFFLINE = 0.8;                   // when this many fail together, the TV's own connection is at fault

    static volatile boolean watching;
    private volatile boolean stop;

    static void schedule(Context context) {
        JobScheduler jobs = context.getSystemService(JobScheduler.class);
        if (jobs.getPendingJob(JOB) != null) return;
        jobs.schedule(new JobInfo.Builder(JOB, new ComponentName(context, Checker.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(3_600_000L).setPersisted(true).build());
    }

    @Override public boolean onStartJob(JobParameters job) {
        stop = false;
        new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            try {
                run();
            } catch (Exception | OutOfMemoryError e) {
                Log.w("TappyTV", "check stopped: " + e.getClass().getSimpleName());
            }
            jobFinished(job, false);
        }, "checker").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters job) {
        stop = true;
        return false;      // the next hourly run carries on from the saved place
    }

    /** True while anything on the TV is playing: this app, Stremio, YouTube and the rest. */
    private boolean busy() { return watching || getSystemService(AudioManager.class).isMusicActive(); }

    private void run() throws Exception {
        if (busy()) return;
        long end = SystemClock.elapsedRealtime() + RUN_MS;
        Store store = new Store(this);
        List<Source> lists = store.active();
        for (Source s : lists) if (store.isOld(s)) try {
            store.download(s);
        } catch (IOException e) {
            Log.w("TappyTV", "list " + s.id + " did not load");
        }
        List<Playlist.Channel> feed = store.read(lists);
        if (feed.isEmpty()) return;
        try {
            store.refreshGuide(lists, feed);
        } catch (Exception e) {
            Log.w("TappyTV", "guide: " + e.getClass().getSimpleName());      // the channel check does not need it
        }
        List<Playlist.Channel> all = feed;
        feed = new ArrayList<>();
        for (Playlist.Channel c : all) if (c.checkable) feed.add(c);
        if (feed.isEmpty()) return;
        Health health = new Health(this);
        SharedPreferences place = getSharedPreferences("checker", MODE_PRIVATE);

        List<Playlist.Channel> again = new ArrayList<>();
        for (Playlist.Channel c : feed) if (!c.geoBlocked && health.suspect(c.key)) again.add(c);

        int today = Health.today(), quota = (feed.size() + LAP_DAYS - 1) / LAP_DAYS;
        int done = place.getInt("day", 0) == today ? place.getInt("done", 0) : 0;
        int next = place.getInt("next", 0) % feed.size(), looked = 0, dead = 0;
        ExecutorService pool = Executors.newFixedThreadPool(AT_ONCE, work -> new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            work.run();
        }, "checker"));
        try {
            while (!stop && !busy() && SystemClock.elapsedRealtime() < end) {
                boolean lap = again.isEmpty();
                List<Playlist.Channel> batch = new ArrayList<>();
                int step = 0;
                if (!lap) {
                    List<Playlist.Channel> head = again.subList(0, Math.min(BATCH, again.size()));
                    batch.addAll(head);
                    head.clear();
                } else {
                    step = Math.min(BATCH, quota - done);
                    if (step <= 0) break;
                    for (int i = 0; i < step; i++) {
                        Playlist.Channel c = feed.get((next + i) % feed.size());
                        if (!c.geoBlocked) batch.add(c);
                    }
                }
                int failed = check(batch, pool, health, lists);
                if (failed < 0) break;
                looked += batch.size();
                dead += failed;
                Log.d("TappyTV", "check: " + batch.size() + " more, " + failed + " did not answer");
                if (lap) {
                    next = (next + step) % feed.size();
                    done += step;
                    place.edit().putInt("next", next).putInt("done", done).putInt("day", today).apply();
                }
            }
        } finally {
            pool.shutdownNow();
        }
        Log.i("TappyTV", "check: " + looked + " looked at, " + dead + " did not answer, " + done + " of " + quota + " done today, place " + next + " of " + feed.size());
    }

    /** Returns how many failed, or -1 when the batch was cut short or the TV itself looks offline. Then nothing is recorded. */
    private int check(List<Playlist.Channel> batch, ExecutorService pool, Health health, List<Source> lists) throws Exception {
        List<Future<Probe.Verdict>> answers = new ArrayList<>();
        for (Playlist.Channel c : batch) answers.add(pool.submit(() -> stop || busy() ? null : Probe.check(c)));
        List<Probe.Verdict> verdicts = new ArrayList<>();
        int failed = 0;
        for (Future<Probe.Verdict> f : answers) {
            Probe.Verdict v = f.get();
            if (v == null) return -1;
            if (v == Probe.Verdict.DEAD) failed++;
            verdicts.add(v);
        }
        if (batch.size() >= 3 && failed > batch.size() * OFFLINE && !online(lists)) return -1;
        for (int i = 0; i < batch.size(); i++) {
            if (verdicts.get(i) == Probe.Verdict.DEAD) health.failed(batch.get(i).key);
            else if (verdicts.get(i) == Probe.Verdict.ALIVE) health.answered(batch.get(i).key);
        }
        return failed;
    }

    /** True when the site of any list answers. A list on the home network says nothing about the internet. */
    private static boolean online(List<Source> lists) {
        for (Source s : lists) {
            Playlist.Channel c = new Playlist.Channel();
            c.url = s.url;
            try {
                if (Probe.isPublic(s.url) && Probe.check(c) != Probe.Verdict.DEAD) return true;
            } catch (IOException e) {
                continue;      // its name was not found
            }
        }
        return false;
    }
}
