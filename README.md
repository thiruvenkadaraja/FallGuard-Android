# Fall Guard – Android Fall Detection and Emergency Alert App

## Overview

Fall Guard is an Android application concept designed to detect a possible fall using a smartphone's motion sensors and help the user send an emergency alert. The app can monitor movement, show a cancellation countdown after a suspected fall, and send an alert through Telegram when configured.

> **Safety notice:** Fall detection can produce false positives or miss real falls. This project must not be treated as a certified medical device or as the only means of requesting emergency help.

## Features

- Monitors motion using the phone's accelerometer.
- Uses a sequence of motion events to identify a possible fall.
- Provides a countdown so the user can cancel a false alarm.
- Supports a manual SOS action.
- Can send Telegram alerts when the bot token and chat ID are configured.
- Can include location information when location access is available.
- Keeps a history of recent fall-alert outcomes.
- Includes settings for configuring alert behavior.

Feature availability depends on the implementation, device permissions, Android version, and whether Telegram and location are configured correctly.

## Technology Stack

- **Language:** Java
- **Platform:** Android
- **IDE:** Android Studio
- **Build system:** Gradle
- **Motion sensing:** Android sensor APIs
- **Emergency notifications:** Telegram Bot API (when configured)
- **Location:** Android location APIs (when permission and provider are available)

## Project Structure

The source listing identifies these main classes:

| Class | Purpose |
|---|---|
| `MainActivity` | Main screen and monitoring controls |
| `SettingsActivity` | Configuration screen |
| `HistoryActivity` | Displays recent alert history |
| `FallService` | Background/foreground monitoring service |
| `FallDetector` | Fall-detection logic |
| `AlertSender` | Sends configured Telegram alerts |
| `LocationHelper` | Retrieves location when available |
| `AppSettings` | Reads and saves app preferences |
| `FallLog` | Represents or manages fall-history records |
| `BootReceiver` | Handles the device boot event |

The exact files and behavior should be verified against the complete Android Studio project.

## Requirements

- Android Studio with a compatible Android SDK
- A JDK supported by the project's Gradle version
- An Android phone or emulator
- Internet access for Telegram alerts
- Optional: a Telegram bot and destination chat ID
- Optional: location permission and location services for location links

## Open the Project

1. Open Android Studio.
2. Select **Open** and choose the folder containing `settings.gradle.kts` and `build.gradle.kts`.
3. Allow Gradle sync to complete.
4. Review any SDK or JDK version prompts and install/configure the required components.
5. Connect an Android device with USB debugging enabled, or start an emulator.
6. Build and run the app.
7. Test all functions carefully before relying on them.

## Configure Telegram Alerts

1. In Telegram, create a bot using the official **@BotFather** account.
2. Copy the bot token and configure it in the app's settings, if the settings screen supports this.
3. Configure the destination chat ID using the method supported by the app.
4. Start a conversation with the bot or otherwise ensure the bot can message the intended destination.
5. Send a test alert and confirm that it reaches the correct chat.

**Never commit a real bot token, chat ID, password, or API secret to a public repository.** If a token has been exposed, revoke it through BotFather and generate a replacement. Android `SharedPreferences` with `MODE_PRIVATE` restricts access to the app under normal conditions, but it does not encrypt stored values.

## Permissions

Depending on the features enabled, the app may request permissions or special access for:

- Activity or sensor monitoring
- Location
- Notifications
- Foreground services
- Boot-completed handling

Review the manifest and runtime permission requests in the actual source code. Request only permissions that are needed, and explain their purpose to users.

## Testing Checklist

- Test ordinary walking, sitting, and phone movement to check for false alarms.
- Test the countdown and verify that a false alarm can be cancelled.
- Test manual SOS separately.
- Verify Telegram configuration using a test chat.
- Test behavior when internet or location is unavailable.
- Test battery and notification behavior on the target Android version.
- Verify that monitoring stops and starts as expected.
- Do not perform dangerous falls or put yourself at risk to test the app.

## Limitations

- Accelerometer-based detection can mistake abrupt movements for falls or fail to detect some falls.
- Results can vary with phone placement, device hardware, and user movement.
- Telegram alerts require correct configuration and network access.
- Location may be unavailable, inaccurate, or denied by the user.
- Background execution and reboot behavior vary by Android version and manufacturer.
- The project should be thoroughly built, tested, and reviewed before release.

## Future Improvements

- Add configurable sensitivity and countdown settings.
- Improve fall detection using sensor fusion and validated datasets.
- Add automated unit and device tests.
- Improve accessibility and battery-efficiency handling.
- Provide clear privacy information and secure credential handling.
- Evaluate detection performance using precision, recall, and false-alarm rate.

## Author

**Thiruvenkadaraja K K**  
B.Tech – Artificial Intelligence and Data Science  
Anna University Regional Campus, Tirunelveli

## License

No license has been specified. All rights are reserved by default, subject to applicable law.
