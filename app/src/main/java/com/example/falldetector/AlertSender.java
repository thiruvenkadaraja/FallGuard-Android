package com.example.falldetector;

import android.content.Context;
import android.util.Log;

import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.List;

public class AlertSender {

    private static final int DEFAULT_ATTEMPTS = 3;
    private static final long RETRY_DELAY_MS = 5000;

    // Blocking call: run it on a background thread
    public static boolean send(Context context, String message) {
        return send(context, message, DEFAULT_ATTEMPTS);
    }

    // Returns true if at least one contact received the message
    public static boolean send(Context context, String message, int maxAttempts) {
        String token = AppSettings.getBotToken(context);
        List<String> chatIds = AppSettings.getChatIds(context);

        if (token.isEmpty() || chatIds.isEmpty()) {
            Log.e("FallAlert", "Telegram is not configured");
            return false;
        }

        boolean anyDelivered = false;
        for (String chatId : chatIds) {
            if (sendToChat(token, chatId, message, maxAttempts)) {
                anyDelivered = true;
            }
        }
        return anyDelivered;
    }

    private static boolean sendToChat(String token, String chatId, String message, int maxAttempts) {
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            if (trySend(token, chatId, message)) {
                return true;
            }
            if (attempt < maxAttempts) {
                try {
                    Thread.sleep(RETRY_DELAY_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
        return false;
    }

    private static boolean trySend(String token, String chatId, String message) {
        HttpURLConnection connection = null;
        try {
            String urlString = "https://api.telegram.org/bot" + token
                    + "/sendMessage?chat_id=" + URLEncoder.encode(chatId, "UTF-8")
                    + "&text=" + URLEncoder.encode(message, "UTF-8");

            connection = (HttpURLConnection) new URL(urlString).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);

            int code = connection.getResponseCode();
            Log.d("FallAlert", "Response code: " + code);
            return code == 200;
        } catch (Exception e) {
            Log.e("FallAlert", "Failed to send alert", e);
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}