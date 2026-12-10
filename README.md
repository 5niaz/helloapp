# Internet Traffic Monitor (Android)

A small native Android app that displays total received/sent bytes and mobile-data received/sent bytes using Android's `TrafficStats` counters. It refreshes every two seconds while visible and also has a manual refresh button.

## Important behavior

- Counters are device-wide and represent usage since the most recent device reboot; this app does not calculate a daily/monthly carrier billing cycle.
- Android may return `-1` when a counter is unavailable.
- These are system byte-counter estimates, not the carrier's billing totals. Network tethering and certain system traffic can be counted differently.
- No special permissions or account are required.

## Build

1. Open this folder in Android Studio (current stable release).
2. Allow Gradle sync; Android Gradle Plugin 8.6.1, JDK 17, and Android SDK 35 are configured.
3. Select **Build > Make Project**, or run `gradle assembleDebug` if Gradle is installed.

The debug APK, when built, is normally under `app/build/outputs/apk/debug/`. This archive contains source code, not a prebuilt APK.
