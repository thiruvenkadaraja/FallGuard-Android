package com.example.falldetector;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private TextView statusText;
    private TextView magnitudeText;
    private TextView configHint;
    private TextView countdownText;
    private View statusDot;
    private Button cancelButton;
    private SwitchCompat monitoringSwitch;

    private CountDownTimer countDownTimer;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable resetUi = this::showIdle;

    // Receives messages broadcast by FallService
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();

            if (FallService.ACTION_MAGNITUDE.equals(action)) {
                double magnitude = intent.getDoubleExtra(FallService.EXTRA_MAGNITUDE, 0);
                magnitudeText.setText(String.format(Locale.US, "%.2f", magnitude));

            } else if (FallService.ACTION_STATUS.equals(action)) {
                String status = intent.getStringExtra(FallService.EXTRA_STATUS);
                uiHandler.removeCallbacks(resetUi);

                if (FallService.STATUS_PENDING.equals(status)) {
                    int seconds = intent.getIntExtra(FallService.EXTRA_SECONDS, 15);
                    showFall("FALL DETECTED");
                    startCountdown(seconds);

                } else if (FallService.STATUS_SENT.equals(status)) {
                    stopCountdown();
                    showFall("ALERT SENT");
                    uiHandler.postDelayed(resetUi, 5000);

                } else if (FallService.STATUS_FAILED.equals(status)) {
                    stopCountdown();
                    showFall("ALERT FAILED — check connection");
                    uiHandler.postDelayed(resetUi, 6000);

                } else if (FallService.STATUS_CANCELLED.equals(status)) {
                    stopCountdown();
                    statusText.setText("Cancelled — you're OK");
                    statusDot.setBackgroundResource(R.drawable.circle_green);
                    magnitudeText.setTextColor(0xFF4CAF50);
                    uiHandler.postDelayed(resetUi, 3000);
                }
            }
        }
    };

    // Runtime permissions: notifications (Android 13+) and location
    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> startFallService());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusText = findViewById(R.id.statusText);
        magnitudeText = findViewById(R.id.magnitudeText);
        statusDot = findViewById(R.id.statusDot);
        configHint = findViewById(R.id.configHint);
        countdownText = findViewById(R.id.countdownText);
        cancelButton = findViewById(R.id.cancelButton);
        monitoringSwitch = findViewById(R.id.monitoringSwitch);

        View sosButton = findViewById(R.id.sosButton);
        View testButton = findViewById(R.id.testButton);

        cancelButton.setOnClickListener(v -> sendServiceAction(FallService.ACTION_CANCEL));
        testButton.setOnClickListener(v -> sendServiceAction(FallService.ACTION_SIMULATE));
        findViewById(R.id.historyButton).setOnClickListener(
                v -> startActivity(new Intent(this, HistoryActivity.class)));
        findViewById(R.id.settingsButton).setOnClickListener(
                v -> startActivity(new Intent(this, SettingsActivity.class)));

        // SOS needs a long press so it cannot be sent by accident
        sosButton.setOnClickListener(v ->
                Toast.makeText(this, "Hold the button to send an SOS", Toast.LENGTH_SHORT).show());
        sosButton.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            sendServiceAction(FallService.ACTION_SOS);
            Toast.makeText(this, "Sending SOS...", Toast.LENGTH_SHORT).show();
            return true;
        });

        SensorManager sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) == null) {
            statusText.setText("No accelerometer on this device");
            statusDot.setBackgroundResource(R.drawable.circle_red);
            magnitudeText.setText("--");
            testButton.setEnabled(false);
            sosButton.setEnabled(false);
            monitoringSwitch.setEnabled(false);
            return;
        }

        monitoringSwitch.setChecked(AppSettings.isMonitoringEnabled(this));
        monitoringSwitch.setOnCheckedChangeListener((button, checked) -> {
            AppSettings.setMonitoringEnabled(this, checked);
            if (checked) {
                requestPermissionsThenStart();
            } else {
                stopService(new Intent(this, FallService.class));
                stopCountdown();
            }
            showIdle();
        });

        showIdle();
        if (AppSettings.isMonitoringEnabled(this)) {
            requestPermissionsThenStart();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();

        // Keep a recent location saved for the alert message
        LocationHelper.refreshCache(this);

        configHint.setVisibility(AppSettings.isConfigured(this) ? View.GONE : View.VISIBLE);

        IntentFilter filter = new IntentFilter();
        filter.addAction(FallService.ACTION_MAGNITUDE);
        filter.addAction(FallService.ACTION_STATUS);
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);

        // If a countdown is already running, show it
        long remaining = AppSettings.getPendingUntil(this) - System.currentTimeMillis();
        if (remaining > 0) {
            uiHandler.removeCallbacks(resetUi);
            showFall("FALL DETECTED");
            startCountdown((int) Math.ceil(remaining / 1000.0));
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Only the screen stops listening; the service keeps detecting falls
        unregisterReceiver(receiver);
        stopCountdown();
    }

    private void requestPermissionsThenStart() {
        List<String> needed = new ArrayList<>();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION);
            needed.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }

        if (needed.isEmpty()) {
            startFallService();
        } else {
            permissionLauncher.launch(needed.toArray(new String[0]));
        }
    }

    private void startFallService() {
        if (AppSettings.isMonitoringEnabled(this)) {
            sendServiceAction(null);
        }
    }

    private void sendServiceAction(String action) {
        Intent intent = new Intent(this, FallService.class);
        if (action != null) {
            intent.setAction(action);
        }
        ContextCompat.startForegroundService(this, intent);
    }

    // ---------- Countdown display ----------

    private void startCountdown(int seconds) {
        stopCountdown();
        cancelButton.setVisibility(View.VISIBLE);
        countdownText.setVisibility(View.VISIBLE);

        countDownTimer = new CountDownTimer(seconds * 1000L, 250) {
            @Override
            public void onTick(long millisUntilFinished) {
                countdownText.setText("Sending alert in " + (millisUntilFinished / 1000 + 1) + " s");
            }

            @Override
            public void onFinish() {
                countdownText.setText("Sending alert...");
            }
        }.start();
    }

    private void stopCountdown() {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
        cancelButton.setVisibility(View.GONE);
        countdownText.setVisibility(View.GONE);
    }

    // ---------- Status display ----------

    private void showFall(String message) {
        statusText.setText(message);
        statusDot.setBackgroundResource(R.drawable.circle_red);
        magnitudeText.setTextColor(0xFFF44336);
    }

    private void showIdle() {
        if (AppSettings.isMonitoringEnabled(this)) {
            statusText.setText("Monitoring");
            statusDot.setBackgroundResource(R.drawable.circle_green);
            magnitudeText.setTextColor(0xFF4CAF50);
        } else {
            statusText.setText("Monitoring paused");
            statusDot.setBackgroundResource(R.drawable.circle_grey);
            magnitudeText.setText("--");
            magnitudeText.setTextColor(0xFF777788);
        }
    }
}