package com.example.falldetector;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

public class AppSettings {

    private static final String FILE = "fallguard_prefs";
    private static final String KEY_TOKEN = "bot_token";
    private static final String KEY_CHAT_ID = "chat_id";
    private static final String KEY_COUNTDOWN = "countdown_seconds";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_ALARM = "alarm_enabled";
    private static final String KEY_MONITORING = "monitoring_enabled";
    private static final String KEY_PENDING_UNTIL = "pending_until";

    public static final int DEFAULT_COUNTDOWN_SECONDS = 15;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static String getBotToken(Context context) {
        return prefs(context).getString(KEY_TOKEN, "");
    }

    // Raw text as typed, may contain several IDs separated by commas
    public static String getChatId(Context context) {
        return prefs(context).getString(KEY_CHAT_ID, "");
    }

    public static List<String> getChatIds(Context context) {
        List<String> ids = new ArrayList<>();
        for (String part : getChatId(context).split("[,;\\s]+")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                ids.add(trimmed);
            }
        }
        return ids;
    }

    public static int getCountdownSeconds(Context context) {
        return prefs(context).getInt(KEY_COUNTDOWN, DEFAULT_COUNTDOWN_SECONDS);
    }

    public static String getUserName(Context context) {
        return prefs(context).getString(KEY_USER_NAME, "");
    }

    public static boolean isAlarmEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ALARM, true);
    }

    public static boolean isMonitoringEnabled(Context context) {
        return prefs(context).getBoolean(KEY_MONITORING, true);
    }

    public static void setMonitoringEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_MONITORING, enabled).apply();
    }

    // Time (epoch millis) when the running countdown ends, 0 if none is running
    public static long getPendingUntil(Context context) {
        return prefs(context).getLong(KEY_PENDING_UNTIL, 0);
    }

    public static void setPendingUntil(Context context, long time) {
        prefs(context).edit().putLong(KEY_PENDING_UNTIL, time).apply();
    }

    public static void save(Context context, String token, String chatIds, int seconds,
                            String userName, boolean alarmEnabled) {
        prefs(context).edit()
                .putString(KEY_TOKEN, token.trim())
                .putString(KEY_CHAT_ID, chatIds.trim())
                .putInt(KEY_COUNTDOWN, seconds)
                .putString(KEY_USER_NAME, userName.trim())
                .putBoolean(KEY_ALARM, alarmEnabled)
                .apply();
    }

    public static boolean isConfigured(Context context) {
        return !getBotToken(context).isEmpty() && !getChatIds(context).isEmpty();
    }
}