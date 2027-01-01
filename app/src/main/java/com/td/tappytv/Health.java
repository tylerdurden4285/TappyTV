package com.td.tappytv;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Remembers which channels failed, and on how many separate days. A channel that answers is forgotten. */
final class Health {
    private static final int DAYS_TO_HIDE = 3;
    private final SharedPreferences marks;      // name -> last failed day * 10 + number of failed days

    Health(Context context) { marks = context.getSharedPreferences("health", Context.MODE_PRIVATE); }

    static int today() { return (int) (System.currentTimeMillis() / 86_400_000L); }

    Set<String> hidden() {
        Set<String> names = new HashSet<>();
        for (Map.Entry<String, ?> e : marks.getAll().entrySet()) if ((Integer) e.getValue() % 10 >= DAYS_TO_HIDE) names.add(e.getKey());
        return names;
    }

    /** Failed before, not hidden yet, and not looked at today. */
    boolean suspect(String name) {
        int m = marks.getInt(name, 0);
        return m > 0 && m % 10 < DAYS_TO_HIDE && m / 10 < today();
    }

    void failed(String name) {
        int m = marks.getInt(name, 0);
        if (m / 10 != today()) marks.edit().putInt(name, today() * 10 + Math.min(DAYS_TO_HIDE, m % 10 + 1)).apply();
    }

    void answered(String name) {
        if (marks.contains(name)) marks.edit().remove(name).apply();
    }
}
