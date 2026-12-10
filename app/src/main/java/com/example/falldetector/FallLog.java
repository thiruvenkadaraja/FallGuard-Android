package com.example.falldetector;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class FallLog {

    private static final String FILE = "fallguard_log";
    private static final String KEY = "entries";
    private static final int MAX_ENTRIES = 50;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // Newest entry first, stored as "epochMillis|text" lines
    public static synchronized void add(Context context, String outcome) {
        String existing = prefs(context).getString(KEY, "");
        String line = System.currentTimeMillis() + "|" + outcome;
        String all = existing.isEmpty() ? line : line + "\n" + existing;

        String[] lines = all.split("\n");
        if (lines.length > MAX_ENTRIES) {
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < MAX_ENTRIES; i++) {
                if (i > 0) {
                    builder.append("\n");
                }
                builder.append(lines[i]);
            }
            all = builder.toString();
        }
        prefs(context).edit().putString(KEY, all).apply();
    }

    public static synchronized List<String> readAll(Context context) {
        List<String> result = new ArrayList<>();
        String stored = prefs(context).getString(KEY, "");
        if (stored.isEmpty()) {
            return result;
        }

        SimpleDateFormat format = new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault());
        for (String line : stored.split("\n")) {
            int separator = line.indexOf('|');
            if (separator < 0) {
                continue;
            }
            try {
                long time = Long.parseLong(line.substring(0, separator));
                result.add(format.format(new Date(time)) + "  —  " + line.substring(separator + 1));
            } catch (NumberFormatException ignored) {
                // skip a damaged line
            }
        }
        return result;
    }

    public static synchronized void clear(Context context) {
        prefs(context).edit().remove(KEY).apply();
    }
}