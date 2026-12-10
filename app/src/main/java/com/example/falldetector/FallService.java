package com.example.falldetector;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FallService extends Service implements FallDetector.FallListener {

    // Messages from the service to MainActivity
    public static final String ACTION_MAGNITUDE = "com.example.falldetector.ACTION_MAGNITUDE";
    public static final String ACTION_STATUS = "com.example.falldetector.ACTION_STATUS";
    public static final String EXTRA_MAGNITUDE = "magnitude";
    public static final String EXTRA_STATUS = "status";
    public static final String EXTRA_SECONDS = "seconds";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_SENT = "SENT";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_FAILED = "FAILED";

    // Commands sent to the service
    public static final String ACTION_CANCEL = "com.example.falldetector.ACTION_CANCEL";
    public static final String ACTION_SIMULATE = "com.example.falldetector.ACTION_SIMULATE";
    public static final String ACTION_SOS = "com.example.falldetector.ACTION_SOS";

    private static final String MONITOR_CHANNEL_ID = "fall_monitor";
    private static final String ALERT_CHANNEL_ID = "fall_alert";
    private static final int MONITOR_NOTIFICATION_ID = 1;
    private static final int ALERT_NOTIFICATION_ID = 2;
    private static final int FAILURE_NOTIFICATION_ID = 3;

    private FallDetector fallDetector;
    private boolean detectorStarted = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService alertExecutor = Executors.newSingleThreadExecutor();

    // Non-null while a countdown is running
    private Runnable pendingAlert = null;

    private Ringtone ringtone;
    private Vibrator vibrator;

    private long lastMagnitudeBroadcast = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannels();

        SensorManager sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        fallDetector = new FallDetector(sensorManager, this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        // Always enter foreground mode first so Android never kills us for skipping it
        if (!startAsForeground()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!fallDetector.hasSensor()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_CANCEL.equals(action)) {
                cancelPendingAlert();
            } else if (ACTION_SIMULATE.equals(action)) {
                onFall();
            } else if (ACTION_SOS.equals(action)) {
                sendSos();
            }
        }

        if (!detectorStarted) {
            fallDetector.start();
            detectorStarted = true;
        }

        return START_STICKY;
    }

    private boolean startAsForeground() {
        try {
            Notification notification = buildMonitoringNotification();

            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(MONITOR_NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(MONITOR_NOTIFICATION_ID, notification);
            }
            return true;
        } catch (Exception e) {
            Log.e("FallService", "Could not start in foreground", e);
            return false;
        }
    }

    // ---------- FallDetector callbacks ----------

    @Override
    public void onFall() {
        // A countdown is already running, ignore duplicates
        if (pendingAlert != null) {
            return;
        }

        final int seconds = AppSettings.getCountdownSeconds(this);
        AppSettings.setPendingUntil(this, System.currentTimeMillis() + seconds * 1000L);

        sendStatus(STATUS_PENDING, seconds);
        showCountdownNotification(seconds);
        startAlarm();

        pendingAlert = () -> {
            pendingAlert = null;
            AppSettings.setPendingUntil(this, 0);
            stopAlarm();
            getSystemService(NotificationManager.class).cancel(ALERT_NOTIFICATION_ID);
            dispatchAlert("🚨 FALL DETECTED. No response within " + seconds + " seconds.", false);
        };
        handler.postDelayed(pendingAlert, seconds * 1000L);
    }

    @Override
    public void onMagnitudeUpdate(double magnitude) {
        // Readings arrive ~50 times a second, so limit broadcasts to 5 a second
        long now = System.currentTimeMillis();
        if (now - lastMagnitudeBroadcast > 200) {
            lastMagnitudeBroadcast = now;
            Intent intent = new Intent(ACTION_MAGNITUDE);
            intent.setPackage(getPackageName());
            intent.putExtra(EXTRA_MAGNITUDE, magnitude);
            sendBroadcast(intent);
        }
    }

    // ---------- Countdown, cancel, SOS, send ----------

    private void clearPendingState() {
        if (pendingAlert != null) {
            handler.removeCallbacks(pendingAlert);
            pendingAlert = null;
        }
        AppSettings.setPendingUntil(this, 0);
        stopAlarm();
        getSystemService(NotificationManager.class).cancel(ALERT_NOTIFICATION_ID);
    }

    private void cancelPendingAlert() {
        if (pendingAlert != null) {
            clearPendingState();
            FallLog.add(this, "Fall detected: cancelled by user");
            sendStatus(STATUS_CANCELLED, 0);
        }
    }

    private void sendSos() {
        clearPendingState();
        dispatchAlert("🆘 SOS: help was requested manually.", true);
    }

    private void dispatchAlert(String headline, boolean manual) {
        final Context appContext = getApplicationContext();
        alertExecutor.submit(() -> {
            String message = buildMessage(headline);
            boolean sent = AlertSender.send(appContext, message);

            String label = manual ? "SOS" : "Fall detected";
            FallLog.add(appContext, label + (sent ? ": alert sent" : ": alert FAILED"));

            sendStatus(sent ? STATUS_SENT : STATUS_FAILED, 0);
            if (!sent) {
                showFailureNotification();
            }
        });
    }

    private String buildMessage(String headline) {
        StringBuilder builder = new StringBuilder(headline);

        String name = AppSettings.getUserName(this);
        if (!name.isEmpty()) {
            builder.append("\nPerson: ").append(name);
        }

        builder.append("\nTime: ").append(
                new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(new Date()));

        int battery = batteryPercent();
        if (battery > 0) {
            builder.append("\nBattery: ").append(battery).append("%");
        }

        builder.append("\n").append(LocationHelper.describe(getApplicationContext()));
        return builder.toString();
    }

    private int batteryPercent() {
        BatteryManager manager = (BatteryManager) getSystemService(BATTERY_SERVICE);
        if (manager == null) {
            return -1;
        }
        return manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    // ---------- Alarm sound and vibration ----------

    private void startAlarm() {
        if (!AppSettings.isAlarmEnabled(this)) {
            return;
        }

        try {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (uri == null) {
                uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            }
            ringtone = RingtoneManager.getRingtone(getApplicationContext(), uri);
            if (ringtone != null) {
                ringtone.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
                if (Build.VERSION.SDK_INT >= 28) {
                    ringtone.setLooping(true);
                }
                ringtone.play();
            }
        } catch (Exception e) {
            Log.e("FallService", "Could not play alarm", e);
        }

        try {
            vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null) {
                long[] pattern = {0, 600, 400};
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
                } else {
                    vibrator.vibrate(pattern, 0);
                }
            }
        } catch (Exception e) {
            Log.e("FallService", "Could not vibrate", e);
        }
    }

    private void stopAlarm() {
        try {
            if (ringtone != null && ringtone.isPlaying()) {
                ringtone.stop();
            }
            ringtone = null;
            if (vibrator != null) {
                vibrator.cancel();
            }
        } catch (Exception e) {
            Log.e("FallService", "Could not stop alarm", e);
        }
    }

    // ---------- Notifications ----------

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);

            manager.createNotificationChannel(new NotificationChannel(
                    MONITOR_CHANNEL_ID, "Fall monitoring",
                    NotificationManager.IMPORTANCE_LOW));

            manager.createNotificationChannel(new NotificationChannel(
                    ALERT_CHANNEL_ID, "Fall alerts",
                    NotificationManager.IMPORTANCE_HIGH));
        }
    }

    private Notification buildMonitoringNotification() {
        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this, 0, openApp, PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, MONITOR_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Fall Guard is running")
                .setContentText("Monitoring for falls")
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .build();
    }

    private void showCountdownNotification(int seconds) {
        Intent cancelIntent = new Intent(this, FallService.class);
        cancelIntent.setAction(ACTION_CANCEL);
        PendingIntent cancelPending = PendingIntent.getService(
                this, 0, cancelIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notification = new NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Fall detected")
                .setContentText("Alert will be sent in " + seconds + " seconds unless you tap \"I'm OK\"")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setOngoing(true)
                .setTimeoutAfter(seconds * 1000L)
                .addAction(0, "I'm OK", cancelPending)
                .build();

        getSystemService(NotificationManager.class).notify(ALERT_NOTIFICATION_ID, notification);
    }

    private void showFailureNotification() {
        Notification notification = new NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Fall alert could not be sent")
                .setContentText("Check your internet connection and Telegram settings")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build();

        getSystemService(NotificationManager.class).notify(FAILURE_NOTIFICATION_ID, notification);
    }

    // ---------- Talking to MainActivity ----------

    private void sendStatus(String status, int seconds) {
        Intent intent = new Intent(ACTION_STATUS);
        intent.setPackage(getPackageName());
        intent.putExtra(EXTRA_STATUS, status);
        intent.putExtra(EXTRA_SECONDS, seconds);
        sendBroadcast(intent);
    }

    // ---------- Cleanup ----------

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        stopAlarm();
        AppSettings.setPendingUntil(this, 0);
        fallDetector.stop();
        alertExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null; // started service, not a bound one
    }
}