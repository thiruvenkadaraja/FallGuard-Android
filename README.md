# Fall Guard

An Android app (Java) that watches the phone's accelerometer for falls. When a fall is confirmed, it sounds an alarm and starts a countdown. If the user doesn't cancel it, the app sends an emergency alert to Telegram.

> **Safety notice:** this is a student project, not a certified medical device. It can miss real falls or raise false alarms, and it should never be the only way to ask for help.

## How detection works

Detection is a state machine on the accelerometer signal. All four stages must pass before an alert starts:

| Stage | Condition |
|---|---|
| 1. Free-fall | Total acceleration below 0.75 g for at least 30 ms |
| 2. Impact | Acceleration rises above 2.0 g within 500 ms |
| 3. Stillness | Stays within ±0.2 g of 1 g for 1 second, within 3.5 s of the impact |
| 4. Orientation check | Phone orientation changed by more than 66° compared to before the fall |

The phase structure and the free-fall, impact and timing thresholds follow Gimpel et al. (2015), *Evaluation of Threshold-based Fall Detection on Android Smartphones* (HEALTHINF 2015, pp. 598-604).

## Features

- Runs in the background as a foreground service, and resumes monitoring after a phone reboot
- Alarm and vibration, then a countdown (5-120 seconds, default 15) that the user can cancel
- Manual SOS button (long-press)
- Telegram alerts to one or more chat IDs, with retries
- Alert text includes the person's name, time, battery percentage and last known location as a Google Maps link
- History of the last 50 alert outcomes
- Test alert on the main screen, and a test message button on the Settings screen

## Tech

Java, Android Studio, Android sensor API, Telegram Bot API

## Setup

1. Open the project folder in Android Studio and let Gradle sync.
2. Run it on a real phone. The accelerometer behaves more realistically than on an emulator.
3. In Telegram, create a bot with @BotFather and copy its token.
4. Get your chat ID, then open the app's Settings and enter your name, the token and the chat ID(s).
5. Tap the test message button and check that it arrives in Telegram.

The token and chat IDs are stored on the device, not in the code. Never publish a real token. If one leaks, revoke it in BotFather.

Permissions used: internet, notifications, location, vibration, foreground service, boot-complete.

## Testing

- Installed and run on a real Android phone over USB
- Telegram test message sent from the Settings screen and received
- The Test alert button runs the full countdown and alert flow without needing a real fall

## Limitations

- Accelerometer-only detection can mistake sudden movements for falls, and can miss some falls
- Thresholds are fixed in the code and are not adjustable by the user
- The thresholds have not been validated on real falls
- Needs internet for Telegram, and location permission for the map link

## Future improvements

- Adjustable sensitivity
- Machine-learning classification to reduce false alarms
- SMS fallback when there is no internet

## Author

Thiruvenkadaraja K K, B.Tech Artificial Intelligence and Data Science, Anna University Regional Campus, Tirunelveli

## License

No license specified; all rights reserved.
