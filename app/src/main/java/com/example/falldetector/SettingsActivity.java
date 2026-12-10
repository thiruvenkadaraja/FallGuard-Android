package com.example.falldetector;

import android.os.Bundle;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class SettingsActivity extends AppCompatActivity {

    private EditText userNameInput;
    private EditText tokenInput;
    private EditText chatIdInput;
    private EditText countdownInput;
    private CheckBox alarmInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        userNameInput = findViewById(R.id.userNameInput);
        tokenInput = findViewById(R.id.tokenInput);
        chatIdInput = findViewById(R.id.chatIdInput);
        countdownInput = findViewById(R.id.countdownInput);
        alarmInput = findViewById(R.id.alarmInput);

        userNameInput.setText(AppSettings.getUserName(this));
        tokenInput.setText(AppSettings.getBotToken(this));
        chatIdInput.setText(AppSettings.getChatId(this));
        countdownInput.setText(String.valueOf(AppSettings.getCountdownSeconds(this)));
        alarmInput.setChecked(AppSettings.isAlarmEnabled(this));

        findViewById(R.id.saveButton).setOnClickListener(v -> {
            if (save()) {
                Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
                finish();
            }
        });

        findViewById(R.id.testMessageButton).setOnClickListener(v -> {
            if (!save()) {
                return;
            }
            Toast.makeText(this, "Sending test message...", Toast.LENGTH_SHORT).show();

            final android.content.Context appContext = getApplicationContext();
            new Thread(() -> {
                boolean ok = AlertSender.send(appContext, "Test message from Fall Guard", 1);
                runOnUiThread(() -> Toast.makeText(this,
                        ok ? "Test message sent" : "Failed — check token, chat IDs and internet",
                        Toast.LENGTH_LONG).show());
            }).start();
        });
    }

    // Returns false (and shows an error) if the input is invalid
    private boolean save() {
        String token = tokenInput.getText().toString().trim();
        String chatIds = chatIdInput.getText().toString().trim();

        if (token.isEmpty() || chatIds.isEmpty()) {
            Toast.makeText(this, "Bot token and at least one chat ID are required",
                    Toast.LENGTH_SHORT).show();
            return false;
        }

        int seconds;
        try {
            seconds = Integer.parseInt(countdownInput.getText().toString().trim());
        } catch (NumberFormatException e) {
            seconds = AppSettings.DEFAULT_COUNTDOWN_SECONDS;
        }
        if (seconds < 5 || seconds > 120) {
            seconds = AppSettings.DEFAULT_COUNTDOWN_SECONDS;
        }

        AppSettings.save(this, token, chatIds, seconds,
                userNameInput.getText().toString(), alarmInput.isChecked());
        return true;
    }
}