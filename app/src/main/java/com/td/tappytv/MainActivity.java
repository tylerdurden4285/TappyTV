package com.td.tappytv;

import android.app.Activity;
import android.graphics.drawable.Animatable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.os.Process;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.leanback.widget.VerticalGridView;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.ui.PlayerView;
import com.td.tappytv.Playlist.Channel;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@UnstableApi
public final class MainActivity extends Activity implements Tuner.Screen {
    private static final String SEARCH = "#search", FAVORITES = "#favorites", RECENT = "#recent", ALL = "#all", SILENT = "#silent";
    private static final int[] QUALITIES = {0, 720, 1080, 2160};
    private static final String[] QUALITY_NAMES = {"Any quality", "720p and up", "1080p and up", "4K"};
    private static final int BAR_MS = 5_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newCachedThreadPool();
    private final Map<String, Channel> byName = new HashMap<>();
    private List<Channel> all = new ArrayList<>();
    private Store store;
    private Health health;
    private Rows rail, panelRows, listRows;
    private final Map<Integer, String> trouble = new HashMap<>();      // lists that are loading or did not load
    private Cards cards;
    private String section;

    private Tuner tuner;
    private List<Channel> lineup = new ArrayList<>();     // what ▲ and ▼ move through
    private int playing = -1;
    private static final int COLUMNS = 4;
    private boolean broken, okHeld, loading, listsChanged;
    private int load;                                     // the newest load; an older one that ends late is ignored
    private Source editing;

    private View cog, browse, watch, panel, bar, waiting, emptyBox, settings, form, save, remove;
    private ImageView cat, emptyCat;
    private VerticalGridView railList, grid, panelList, lists;
    private TextView heading, total, clear, quality, country, empty, message, now, stats, panelTitle, notice, emptyButton, settingsTitle, formError;
    private Speech help;
    private EditText query, panelQuery, listUrl, listName;
    private List<String> groups = new ArrayList<>();
    private List<Rows.Row> countries = new ArrayList<>();
    private PlayerView video;

    private final Runnable hideBar = () -> bar.animate().alpha(0).setDuration(200).start();
    private final Runnable hideNotice = () -> notice.animate().alpha(0).setDuration(250).start();
    private final Runnable showSection = this::refreshGrid;
    private final Runnable minute = new Runnable() {
        @Override public void run() {
            if (tuner == null) cards.clockMoved();
            handler.postDelayed(this, 60_000);
        }
    };
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (tuner == null) return;
            if (bar.getAlpha() > 0) stats.setText(statsLine());
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        Logos.register(this);
        store = new Store(this);
        health = new Health(this);
        Checker.schedule(this);
        browse = findViewById(R.id.browse); watch = findViewById(R.id.watch); panel = findViewById(R.id.panel); bar = findViewById(R.id.bar);
        cog = findViewById(R.id.cog); emptyCat = findViewById(R.id.emptyCat);
        waiting = findViewById(R.id.waiting); cat = findViewById(R.id.cat); emptyBox = findViewById(R.id.emptyBox); railList = findViewById(R.id.rail); grid = findViewById(R.id.grid);
        panelList = findViewById(R.id.panelList); heading = findViewById(R.id.heading); total = findViewById(R.id.total); clear = findViewById(R.id.clear);
        quality = findViewById(R.id.quality); country = findViewById(R.id.country); empty = findViewById(R.id.empty); message = findViewById(R.id.message);
        now = findViewById(R.id.now); stats = findViewById(R.id.stats); panelTitle = findViewById(R.id.panelTitle); notice = findViewById(R.id.notice);
        query = findViewById(R.id.query); panelQuery = findViewById(R.id.panelQuery); video = findViewById(R.id.video);
        settings = findViewById(R.id.settings); form = findViewById(R.id.form); save = findViewById(R.id.save); remove = findViewById(R.id.remove);
        emptyButton = findViewById(R.id.emptyButton); settingsTitle = findViewById(R.id.settingsTitle); help = findViewById(R.id.help); help.from(findViewById(R.id.speaker));
        formError = findViewById(R.id.formError); listUrl = findViewById(R.id.listUrl); listName = findViewById(R.id.listName); lists = findViewById(R.id.lists);

        float dp = getResources().getDisplayMetrics().density;
        grid.setNumColumns(COLUMNS);
        grid.setColumnWidth(Math.round(166 * dp));
        grid.setHorizontalSpacing(Math.round(9 * dp));
        grid.setVerticalSpacing(Math.round(9 * dp));
        grid.setItemAnimator(null);
        for (VerticalGridView list : new VerticalGridView[]{railList, panelList, lists}) {
            list.setVerticalSpacing(Math.round(2 * dp));
            list.setItemAnimator(null);
        }

        section = store.get("section").isEmpty() ? FAVORITES : store.get("section");
        cards = new Cards(store.favorites, (c, p) -> play(cards.channels, p), (c, p) -> {
            toggleFavorite(c);
            if (!section.equals(FAVORITES)) cards.notifyItemChanged(p);
            else refreshGrid();
        });
        grid.setAdapter(cards);
        rail = new Rows((r, p) -> enter(r.id), (r, p) -> {
            if (r.id.equals(SEARCH)) type(); else if (!cards.channels.isEmpty()) grid.requestFocus();
        });
        railList.setAdapter(rail);

        quality.setOnClickListener(v -> {
            store.put("quality", (store.number("quality") + 1) % QUALITIES.length);
            refreshRail();
            refreshGrid();
        });
        country.setOnClickListener(v -> pickCountry());
        clear.setOnClickListener(v -> {
            store.put("quality", 0);
            store.put("country", "");
            quality.requestFocus();
            query.setText("");
            refreshRail();
            refreshGrid();
        });
        query.setText(store.get("query"));
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                store.put("query", s.toString());
                later(showSection, 250);
            }
        });
        query.setOnClickListener(v -> type());
        panelQuery.setOnClickListener(v -> getSystemService(InputMethodManager.class).showSoftInput(panelQuery, 0));
        panelQuery.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { matchCountries(s.toString()); }
        });
        panelQuery.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH && event == null) return false;
            if (event != null && event.getAction() != KeyEvent.ACTION_DOWN) return true;
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(), 0);
            if (!panelRows.rows.isEmpty()) panelList.requestFocus();
            return true;
        });
        query.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH && event == null) return false;
            if (event != null && event.getAction() != KeyEvent.ACTION_DOWN) return true;
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(), 0);
            handler.removeCallbacks(showSection);
            refreshGrid();
            if (!cards.channels.isEmpty()) grid.requestFocus();
            return true;
        });
        cog.setOnClickListener(v -> openSettings());
        listRows = new Rows(null, (r, p) -> listClicked(r.id));
        listRows.held = (r, p) -> { if (find(r.id) != null) edit(find(r.id)); };
        lists.setAdapter(listRows);
        for (EditText t : new EditText[]{listUrl, listName}) t.setOnClickListener(v -> keyboard(t));
        listUrl.setOnEditorActionListener((v, action, event) -> {
            if (event != null && event.getAction() != KeyEvent.ACTION_DOWN) return true;
            listName.requestFocus();
            keyboard(listName);
            return true;
        });
        listName.setOnEditorActionListener((v, action, event) -> {
            if (event != null && event.getAction() != KeyEvent.ACTION_DOWN) return true;
            hideKeyboard();
            save.requestFocus();
            return true;
        });
        save.setOnClickListener(v -> save());
        remove.setOnClickListener(v -> {
            store.remove(editing);
            listsChanged = true;
            closeForm();
        });
        load();
        handler.postDelayed(minute, 60_000);
    }

    // ---- The channel list

    private void load() {
        if (loading) return;
        List<Source> from = store.active();
        int mine = ++load;
        if (from.isEmpty()) {
            loaded(new ArrayList<>());
            return;
        }
        loading = true;
        say("");
        alone(true);
        cog.setVisibility(View.INVISIBLE);
        emptyCat.setImageResource(R.drawable.tappy_waiting);
        if (emptyCat.getDrawable() instanceof Animatable) ((Animatable) emptyCat.getDrawable()).start();
        handler.removeCallbacks(slow);
        handler.postDelayed(slow, 8_000);
        worker.execute(() -> {
            List<Source> missing = new ArrayList<>();
            for (Source s : from) if (!store.has(s)) missing.add(s);
            List<Channel> ready = missing.size() < from.size() ? show(from, mine) : new ArrayList<>();      // a slow list must not hold back the others
            if (!missing.isEmpty()) {
                boolean more = false;
                for (Source s : missing) {
                    fetch(s);
                    more |= store.has(s);
                }
                if (more || ready.isEmpty()) ready = show(from, mine);
            }
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            for (Source s : from) if (store.has(s) && store.isOld(s)) fetch(s);       // used the next time the app opens
            if (!ready.isEmpty()) freshGuide(from, ready);
            Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT);               // the pool uses this thread again
        });
    }

    /** A list that takes long must not lock the viewer out of the settings. */
    private final Runnable slow = () -> {
        if (!loading) return;
        say("Still loading channels…");
        cog.setVisibility(View.VISIBLE);
        if (browse.isShown()) cog.requestFocus();
    };

    /** With nothing to list, Tappy sits in the middle of the whole screen, under the logo only. */
    private void alone(boolean alone) {
        for (View v : new View[]{railList, grid, findViewById(R.id.top)}) v.setVisibility(alone ? View.INVISIBLE : View.VISIBLE);
        emptyBox.post(() -> {
            View area = (View) emptyBox.getParent();
            int[] screen = new int[2], at = new int[2];
            browse.getLocationInWindow(screen);
            area.getLocationInWindow(at);
            float x = at[0] + (area.getWidth() + emptyBox.getPaddingLeft() - emptyBox.getPaddingRight()) / 2f;
            float y = at[1] + (area.getHeight() + emptyBox.getPaddingTop() - emptyBox.getPaddingBottom()) / 2f;
            emptyBox.setTranslationX(alone ? screen[0] + browse.getWidth() / 2f - x : 0);
            emptyBox.setTranslationY(alone ? screen[1] + browse.getHeight() / 2f - y : 0);
        });
    }

    /** Reads the saved lists and puts them on the screen, unless a newer load has started. */
    private List<Channel> show(List<Source> from, int mine) {
        List<Channel> channels = new ArrayList<>();
        Guide guide = new Guide();
        try {
            channels = store.read(from);
            guide = Guide.load(store.guide);
        } catch (Exception | OutOfMemoryError e) {
            Log.w("TappyTV", "load: " + e.getClass().getSimpleName());
        }
        List<Channel> ready = channels;
        Guide shows = guide;
        runOnUiThread(() -> {
            if (mine != load) return;
            cards.guide = shows;
            loaded(ready);
        });
        return ready;
    }

    /** Runs off the screen's thread. The settings page shows how it went. */
    private void fetch(Source s) {
        String problem = null;
        try {
            store.download(s);
        } catch (Exception | OutOfMemoryError e) {
            problem = e instanceof Capped.TooBig ? "Too big for a TV" : "Did not load";
        }
        String text = problem;
        runOnUiThread(() -> {
            if (!store.sources.contains(s)) store.forget(s);      // removed while it was loading
            if (text == null) trouble.remove(s.id); else trouble.put(s.id, text);
            if (settings.getVisibility() == View.VISIBLE) showLists();
        });
    }

    private void freshGuide(List<Source> from, List<Channel> channels) {
        try {
            if (!Guide.isOld(store.guide)) return;
            store.refreshGuide(from, channels);
            Guide fresh = Guide.load(store.guide);
            runOnUiThread(() -> {
                cards.guide = fresh;
                cards.clockMoved();
            });
        } catch (Exception | OutOfMemoryError e) {
            Log.w("TappyTV", "guide: " + e.getClass().getSimpleName());      // the channels work without it
        }
    }

    private void loaded(List<Channel> channels) {
        if (isDestroyed()) return;
        loading = false;
        boolean first = all.isEmpty();
        all = channels;
        handler.removeCallbacks(slow);
        cog.setVisibility(View.VISIBLE);
        emptyCat.setImageResource(R.drawable.tappy_normal);
        alone(all.isEmpty());
        byName.clear();
        Map<String, Integer> sizes = new HashMap<>();
        for (Channel c : all) {
            byName.put(c.key, c);
            for (String g : c.groups) sizes.merge(g, 1, Integer::sum);
        }
        groups = new ArrayList<>(sizes.keySet());
        Collections.sort(groups, (a, b) -> {
            int x = a.equals("Undefined") ? -1 : sizes.get(a), y = b.equals("Undefined") ? -1 : sizes.get(b);
            return Integer.compare(y, x);
        });
        if (all.isEmpty()) {
            nothingToShow();
            return;
        }
        if (all.size() >= Playlist.MOST) notice("Only the first " + number(Playlist.MOST) + " channels are shown.");
        if (section.equals(SILENT) || !groups.contains(section) && !section.equals(ALL) && !section.equals(SEARCH) && !section.equals(RECENT)) section = FAVORITES;
        if (section.equals(FAVORITES) && store.favorites.isEmpty()) section = ALL;
        refreshRail();
        refreshGrid();
        railList.setSelectedPosition(rail.indexOf(section));
        grid.post(() -> {
            if (settings.getVisibility() == View.VISIBLE || panel.getVisibility() == View.VISIBLE) return;
            View at = getCurrentFocus();
            if (!first && at != null && at.isShown() && at.getId() != R.id.cog) return;      // another list arrived while the viewer was busy
            if (cards.channels.isEmpty()) railList.requestFocus(); else grid.requestFocus();
        });
    }

    /** No list is on yet, or none of them loaded. */
    private void nothingToShow() {
        boolean none = store.active().isEmpty();
        rail.show(new ArrayList<>(), "");
        cards.show(new ArrayList<>());
        for (View v : new View[]{clear, quality, country, query}) v.setVisibility(View.GONE);
        heading.setText("");
        total.setText("");
        say(!none ? "No channels loaded.\nCheck the internet connection and the list's address."
            : store.sources.isEmpty() ? "Welcome to TappyTV.\nIt comes without channels, so add a channel list to begin." : "All your channel lists are off.");
        emptyButton.setText(none ? store.sources.isEmpty() ? "Add a channel list" : "Channel lists" : "Try again");
        emptyButton.setOnClickListener(v -> {
            if (none) openSettings(); else load();
        });
        emptyButton.setVisibility(View.VISIBLE);
        emptyButton.post(emptyButton::requestFocus);      // it can take the focus only once it has a size
    }

    /** The counts follow the quality and country filters, and a category with nothing left is not listed. */
    private void refreshRail() {
        Map<String, Integer> sizes = new HashMap<>();
        int total = 0, silent = 0, min = QUALITIES[store.number("quality")];
        String land = store.get("country");
        Set<String> hidden = health.hidden();
        for (Channel c : all) {
            if (!passes(c, min, land)) continue;
            if (hidden.contains(c.key)) {
                silent++;
                continue;
            }
            total++;
            for (String g : c.groups) sizes.merge(g, 1, Integer::sum);
        }
        List<Rows.Row> rows = new ArrayList<>();
        rows.add(new Rows.Row(SEARCH, "Search", ""));
        rows.add(new Rows.Row(FAVORITES, "Favorites", ""));
        rows.add(new Rows.Row(RECENT, "Recent", ""));
        rows.add(new Rows.Row(ALL, "All channels", number(total)));
        for (String g : groups) {
            int n = sizes.getOrDefault(g, 0);
            if (n > 0 || g.equals(section)) rows.add(new Rows.Row(g, g.equals("Undefined") ? "Other" : g, number(n)));
        }
        if (silent > 0 || section.equals(SILENT)) rows.add(new Rows.Row(SILENT, "Not answering", number(silent)));
        rail.show(rows, section);
        railList.setSelectedPosition(rail.indexOf(section));
    }

    private static boolean passes(Channel c, int min, String land) {
        return c.atLeast(min) && (land.isEmpty() || land.equals(c.country));
    }

    private void enter(String id) {
        if (id.equals(section)) return;
        section = id;
        store.put("section", id);
        rail.choose(id, railList);
        later(showSection, 130);
    }

    private boolean filtered() { return !section.equals(FAVORITES) && !section.equals(RECENT); }

    private void refreshGrid() {
        if (all.isEmpty()) return;
        List<Channel> out = new ArrayList<>();
        int min = QUALITIES[store.number("quality")];
        String land = store.get("country"), words = query.getText().toString().trim().toLowerCase(Locale.ROOT);
        boolean search = section.equals(SEARCH);
        if (!filtered()) {
            for (String name : section.equals(FAVORITES) ? store.favorites : store.recent) {
                Channel c = byName.get(name);
                if (c == null && name.indexOf('\t') > 0) c = byName.get(name.substring(0, name.indexOf('\t')));      // its address changed
                if (c != null && !out.contains(c)) out.add(c);
            }
        } else if (!search || !words.isEmpty()) {
            Set<String> hidden = health.hidden();
            for (Channel c : all) {
                if (hidden.contains(c.key) != section.equals(SILENT)) continue;
                if (!passes(c, min, land)) continue;
                if (search ? c.name.toLowerCase(Locale.ROOT).contains(words) : section.equals(ALL) || section.equals(SILENT) || c.in(section)) out.add(c);
            }
        }
        boolean narrowed = filtered() && (min > 0 || !land.isEmpty() || search && !words.isEmpty());
        if (!narrowed && clear.isFocused()) quality.requestFocus();
        clear.setVisibility(narrowed ? View.VISIBLE : View.GONE);
        for (TextView v : new TextView[]{quality, country}) v.setVisibility(filtered() ? View.VISIBLE : View.GONE);
        quality.setText(QUALITY_NAMES[store.number("quality")]);
        quality.setActivated(min > 0);
        country.setText(land.isEmpty() ? "All countries" : Cards.country(land));
        country.setActivated(!land.isEmpty());
        query.setVisibility(search ? View.VISIBLE : View.GONE);
        heading.setVisibility(search ? View.GONE : View.VISIBLE);
        heading.setText(rail.rows.get(rail.indexOf(section)).label);
        total.setText(out.isEmpty() ? "" : number(out.size()) + (out.size() == 1 ? " channel" : " channels"));

        boolean gridHadFocus = grid.hasFocus();
        int at = grid.getSelectedPosition();
        cards.show(out);
        grid.setSelectedPosition(gridHadFocus ? Math.max(0, Math.min(at, out.size() - 1)) : 0);
        if (out.isEmpty() && gridHadFocus) railList.requestFocus();
        int missing = section.equals(FAVORITES) ? store.favorites.size() - out.size() : 0;
        if (missing > 0) notice(missing + (missing == 1 ? " favorite is" : " favorites are") + " not in your channel lists.");
        if (!out.isEmpty()) emptyBox.setVisibility(View.GONE);
        else if (section.equals(FAVORITES)) say("No favorites yet.\nHold OK on a channel to add it here.");
        else if (section.equals(RECENT)) say("Channels you watch will show here.");
        else if (search && words.isEmpty()) say("Press OK on Search and type a channel name.");
        else say("No channel matches.\nPress Clear at the top to see them all.");
    }

    private void say(String text) {
        empty.setText(text);
        empty.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        emptyButton.setVisibility(View.GONE);
        emptyBox.setVisibility(View.VISIBLE);
    }

    private void type() {
        query.setVisibility(View.VISIBLE);
        query.requestFocus();
        query.setSelection(query.length());
        query.post(() -> getSystemService(InputMethodManager.class).showSoftInput(query, 0));
    }

    private void toggleFavorite(Channel c) {
        notice(c.title + (store.toggleFavorite(c.key) ? " added to Favorites" : " removed from Favorites"));
    }

    // ---- The panel on the left: countries, or the channels over the video

    private void pickCountry() {
        Map<String, Integer> sizes = new HashMap<>();
        int min = QUALITIES[store.number("quality")];
        Set<String> hidden = health.hidden();
        for (Channel c : all) if (!c.country.isEmpty() && !hidden.contains(c.key) && c.atLeast(min)) sizes.merge(c.country, 1, Integer::sum);
        TreeMap<String, String> sorted = new TreeMap<>();
        for (String code : sizes.keySet()) sorted.put(Cards.country(code), code);
        List<Rows.Row> rows = new ArrayList<>();
        rows.add(new Rows.Row("", "All countries", ""));
        for (Map.Entry<String, String> e : sorted.entrySet()) rows.add(new Rows.Row(e.getValue(), e.getKey(), number(sizes.get(e.getValue()))));
        openPanel("Country", rows, store.get("country"), (r, p) -> {
            store.put("country", r.id);
            closePanel();
            refreshRail();
            if (rail.rows.get(rail.indexOf(section)).count.equals("0")) {       // this category has nothing from that country
                section = ALL;
                store.put("section", ALL);
                refreshRail();
            }
            refreshGrid();
        });
        countries = rows;
        panelQuery.setText("");
        panelQuery.setVisibility(View.VISIBLE);
        panelQuery.requestFocus();
    }

    private void matchCountries(String typed) {
        String words = plain(typed);
        List<Rows.Row> rows = new ArrayList<>();
        for (Rows.Row r : countries) if (words.isEmpty() || !r.id.isEmpty() && plain(r.label).contains(words)) rows.add(r);
        panelRows.show(rows, store.get("country"));
        panelList.setSelectedPosition(panelRows.indexOf(store.get("country")));
    }

    /** Lower case without accents, so "cote" finds "Côte d'Ivoire". */
    private static String plain(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").trim().toLowerCase(Locale.ROOT);
    }

    private void openLineup() {
        List<Rows.Row> rows = new ArrayList<>();
        for (Channel c : lineup) rows.add(new Rows.Row(c.key, c.title, c.quality()));
        bar.setAlpha(0);
        openPanel("Channels", rows, lineup.get(playing).key, (r, p) -> {
            closePanel();
            if (p != playing) tune(p);
        });
    }

    private void openPanel(String title, List<Rows.Row> rows, String chosen, Rows.Action clicked) {
        panelTitle.setText(title);
        panelRows = new Rows(null, clicked);
        panelRows.show(rows, chosen);
        panelList.setAdapter(panelRows);
        panelList.setSelectedPosition(panelRows.indexOf(chosen));
        panelQuery.setVisibility(View.GONE);
        panel.setVisibility(View.VISIBLE);
        panelList.requestFocus();
    }

    private void closePanel() {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(panel.getWindowToken(), 0);
        panel.setVisibility(View.GONE);
        if (tuner == null) country.requestFocus();
    }

    // ---- The settings page: the channel lists

    private static final String EVERY = "*every", ADD = "*add";
    private static final String HELP = "I only play the lists you add. Please use ones you have the right to watch where you live.\n\n"
        + "New to this? Have a look at iptv-org, a well-known community list of publicly available streams. It has no link to me, so read about it first:\ngithub.com/iptv-org/iptv\n\nIts address is:\niptv-org.github.io/iptv/index.m3u";

    private void openSettings() {
        listsChanged = false;
        browse.setVisibility(View.GONE);
        settings.setVisibility(View.VISIBLE);
        closeForm();
        help.again();
    }

    private void closeSettings() {
        settings.setVisibility(View.GONE);
        help.hush();
        browse.setVisibility(View.VISIBLE);
        if (listsChanged) {
            loading = false;
            findViewById(R.id.cog).requestFocus();
            load();
        } else if (all.isEmpty()) emptyButton.post(emptyButton::requestFocus);
        else findViewById(R.id.cog).requestFocus();
    }

    private void showLists() {
        List<Rows.Row> rows = new ArrayList<>();
        int on = store.active().size();
        if (store.sources.size() > 1) rows.add(new Rows.Row(EVERY, "All lists", on == store.sources.size() ? "On" : on == 0 ? "Off" : on + " of " + store.sources.size() + " on"));
        for (Source s : store.sources) {
            String note = trouble.containsKey(s.id) ? trouble.get(s.id) : number(store.count(s)) + (store.count(s) == 1 ? " channel" : " channels");
            Rows.Row r = new Rows.Row(String.valueOf(s.id), s.name, s.on ? note + "   ·   On" : "Off");
            r.on = s.on;
            rows.add(r);
        }
        rows.add(new Rows.Row(ADD, "Add a list", ""));
        listRows.show(rows, "");
        if (form.getVisibility() != View.VISIBLE) help.say(store.sources.isEmpty() ? "Hi, I'm Tappy! " + HELP : "Press OK to turn a list on or off. Hold OK to change or remove it.\n\n" + HELP);
    }

    private Source find(String id) {
        for (Source s : store.sources) if (String.valueOf(s.id).equals(id)) return s;
        return null;
    }

    private void listClicked(String id) {
        if (id.equals(ADD)) {
            edit(null);
            return;
        }
        boolean turnOn = id.equals(EVERY) ? store.active().size() < store.sources.size() : !find(id).on;
        for (Source s : store.sources) {
            if (!id.equals(EVERY) && s != find(id)) continue;
            s.on = turnOn;
            if (turnOn && !store.has(s)) start(s);
        }
        store.saveSources();
        listsChanged = true;
        showLists();
    }

    private void start(Source s) {
        trouble.put(s.id, "Loading…");
        worker.execute(() -> fetch(s));
    }

    private void edit(Source s) {
        editing = s;
        settingsTitle.setText(s == null ? "Add a list" : "Change this list");
        listUrl.setText(s == null ? "" : s.url);
        listName.setText(s == null ? "" : s.name);
        formError.setText("");
        help.say("Type the address of an M3U channel list for me. You can leave out https://, but type http:// if your list needs it.\n\nDid you choose iptv-org? Its address is:\niptv-org.github.io/iptv/index.m3u");
        remove.setVisibility(s == null ? View.GONE : View.VISIBLE);
        lists.setVisibility(View.GONE);
        form.setVisibility(View.VISIBLE);
        listUrl.requestFocus();
        if (s == null) listUrl.post(() -> keyboard(listUrl));
    }

    private void closeForm() {
        hideKeyboard();
        int at = editing == null ? 0 : store.sources.indexOf(editing) + (store.sources.size() > 1 ? 1 : 0);
        form.setVisibility(View.GONE);
        lists.setVisibility(View.VISIBLE);
        settingsTitle.setText("Channel lists");
        showLists();
        lists.setSelectedPosition(Math.max(0, at));
        lists.requestFocus();
        editing = null;
    }

    private void save() {
        String url = Source.address(listUrl.getText().toString());
        if (url.isEmpty()) {
            formError.setText("Type the full web address of the list, like example.com/channels.m3u");
            listUrl.requestFocus();
            return;
        }
        for (Source s : store.sources) if (s != editing && s.url.equals(url)) {
            formError.setText("You already have this list. It is called " + s.name + ".");
            return;
        }
        String name = Source.name(listName.getText().toString(), url);
        if (editing == null) {
            editing = store.add(name, url);
            start(editing);
        } else {
            boolean moved = !editing.url.equals(url);
            editing.name = name;
            editing.url = url;
            store.saveSources();
            if (moved) {
                store.forget(editing);
                start(editing);
            }
        }
        listsChanged = true;
        closeForm();
    }

    private void keyboard(EditText t) {
        t.setSelection(t.length());
        getSystemService(InputMethodManager.class).showSoftInput(t, 0);
    }

    private void hideKeyboard() { getSystemService(InputMethodManager.class).hideSoftInputFromWindow(settings.getWindowToken(), 0); }

    // ---- Watching

    private void play(List<Channel> from, int position) {
        lineup = new ArrayList<>(from);
        browse.setVisibility(View.GONE);
        watch.setVisibility(View.VISIBLE);
        startTuner();
        tune(position);
    }

    private void startTuner() {
        Checker.watching = true;
        tuner = new Tuner(this, this);
        video.setPlayer(tuner.player);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        handler.post(tick);
    }

    private void stopTuner() {
        if (tuner == null) return;
        handler.removeCallbacks(tick);
        video.setPlayer(null);
        tuner.release();
        Checker.watching = false;
        tuner = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private void tune(int position) {
        playing = Math.floorMod(position, lineup.size());
        Channel c = lineup.get(playing);
        store.watched(c.key);
        tuner.tune(c);
        showBar();
    }

    private void leavePlayer() {
        stopTuner();
        watch.setVisibility(View.GONE);
        browse.setVisibility(View.VISIBLE);
        String name = lineup.get(playing).key;
        playing = -1;
        refreshGrid();
        for (int i = 0; i < cards.channels.size(); i++) if (cards.channels.get(i).key.equals(name)) grid.setSelectedPosition(i);
        if (!cards.channels.isEmpty()) grid.requestFocus(); else railList.requestFocus();
    }

    private String statsLine() {
        Guide.Show show = cards.guide.on(lineup.get(playing), System.currentTimeMillis());
        if (show == null) return tuner.stats();
        return "Now: " + show.title + ", until " + DateFormat.format("h:mm a", show.stop) + "   ·   " + tuner.stats();
    }

    private void showBar() {
        Channel c = lineup.get(playing);
        now.setText(store.favorites.contains(c.key) ? c.title + "  ★" : c.title);
        stats.setText(statsLine());
        bar.animate().cancel();
        bar.setAlpha(1);
        later(hideBar, BAR_MS);
    }

    @Override public void status(String text, boolean working) {
        if (text == null) health.answered(lineup.get(playing).key);
        waiting.setVisibility(text == null ? View.GONE : View.VISIBLE);
        cat.setImageResource(working ? R.drawable.tappy_waiting : R.drawable.tappy_shocked);
        if (text != null && cat.getDrawable() instanceof Animatable) ((Animatable) cat.getDrawable()).start();
        message.setText(text);
        broken = text != null && !working;
    }

    @Override public void notice(String text) {
        notice.setText(text);
        notice.animate().cancel();
        notice.setAlpha(1);
        later(hideNotice, 4_000);
    }

    // ---- The remote

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int key = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (key == KeyEvent.KEYCODE_BACK) {
            if (!down) back();
            return true;
        }
        if (key == KeyEvent.KEYCODE_DPAD_UP && panelQuery.isShown() && panelList.hasFocus() && panelList.getSelectedPosition() <= 0) {
            if (down) panelQuery.requestFocus();
            return true;
        }
        if (tuner == null || panel.getVisibility() == View.VISIBLE) return super.dispatchKeyEvent(e);
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (down && e.getRepeatCount() == 0) okHeld = false;
                else if (down && e.isLongPress()) {
                    okHeld = true;
                    toggleFavorite(lineup.get(playing));
                    showBar();
                } else if (!down && !okHeld) {
                    if (broken) tune(playing);
                    else if (bar.getAlpha() > 0) { handler.removeCallbacks(hideBar); hideBar.run(); }
                    else showBar();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_MEDIA_NEXT:
                if (down && e.getRepeatCount() == 0) tune(playing + 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                if (down && e.getRepeatCount() == 0) tune(playing - 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) openLineup();
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) showBar();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (down) tuner.player.setPlayWhenReady(!tuner.player.getPlayWhenReady());
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    /** Each press goes one step up: top of the list, the menu, Favorites, and only then out of the app. */
    private void back() {
        if (form.isShown()) closeForm();
        else if (settings.isShown()) closeSettings();
        else if (panel.getVisibility() == View.VISIBLE) {
            if (panelQuery.isShown() && panelList.hasFocus()) {
                panelList.setSelectedPosition(0);
                panelQuery.requestFocus();
            } else closePanel();
        } else if (tuner != null) leavePlayer();
        else if (grid.hasFocus() && grid.getSelectedPosition() >= COLUMNS) grid.setSelectedPosition(0);
        else if (!railList.hasFocus() && !rail.rows.isEmpty()) railList.requestFocus();
        else if (rail.indexOf(section) > rail.indexOf(FAVORITES)) railList.setSelectedPosition(rail.indexOf(FAVORITES));
        else finish();
    }

    private void later(Runnable what, long ms) {
        handler.removeCallbacks(what);
        handler.postDelayed(what, ms);
    }

    private static String number(int n) { return String.format(Locale.ENGLISH, "%,d", n); }

    @Override protected void onStart() {
        super.onStart();
        if (all.isEmpty() && !settings.isShown()) load();      // covers a first start without internet
        List<Source> from = store.active();
        List<Channel> shown = all;
        if (!shown.isEmpty()) worker.execute(() -> freshGuide(from, shown));      // the app can stay open for days
        if (playing >= 0 && tuner == null) {
            startTuner();
            tune(playing);
        }
    }

    @Override protected void onStop() {
        stopTuner();
        super.onStop();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        super.onDestroy();
    }
}
