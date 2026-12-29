# Wakeup Alarm

A minimalist, high-reliability alarm clock app built with **Kotlin** and **Jetpack Compose**. Designed to be a bloat-free alternative to mainstream alarm apps while maintaining the essential features needed for a consistent wakeup routine.

## 🚀 Features

- **Reliability First**:
  - Automatically reschedules alarms after device reboots, time/timezone changes, and app updates.
  - Proactive checks for Battery Optimization to prevent the system from killing alarms.
  - Uses `AlarmManager.setAlarmClock` for reliable exact wakeup timing.
- **Customizable Alarms**:
  - Set multiple alarms with specific hours and minutes.
  - Repeat alarms on specific weekdays.
  - Toggle alarms on/off with a single tap.
  - **Vacation Mode**: Pause alarms automatically across a chosen date range.
- **Smart Snooze**:
  - Set your preferred snooze duration.
  - Limit the number of snoozes allowed—once reached, you *must* dismiss the alarm.
  - Resumes custom alarm audio from where it left off across snoozes.
- **Waking Experience**:
  - **Gradual Volume**: Configure both start volume and target volume along with ramp duration.
  - **Vibration**: Global vibration toggle using alarm vibration attributes.
  - **Lock Screen Support**: Alarm trigger screen shows over the lock screen with large, easy-to-hit buttons and edge-to-edge safe padding.
- **Music Selection**: Pick and preview any audio file from your device to wake up to.
- **Modern Tech Stack**: Fully leverages the `java.time` API for high-precision alarm scheduling and locale-aware formatting.

## 🛠 Tech Stack

- **UI**: Jetpack Compose with Material 3 (edge-to-edge).
- **Database**: Room for persistent alarm and settings storage.
- **Architecture**: MVVM with `StateFlow` and `ViewModel`.
- **Service**: Android Foreground Service (`mediaPlayback`) with audio focus management.
- **Scheduling**: `AlarmManager.setAlarmClock` and `java.time` APIs.
- **Min SDK**: 33 (Android 13).

## 📦 Installation & Setup

1. **Clone project**
2. **Open in Android Studio**
3. **Build & Run**: Target a device or emulator running API 33 (Android 13) or higher.

## ⚠️ Important Configuration

To ensure your alarms are 100% reliable:
1. **Disable Battery Optimization**: When prompted by the app, go to settings and set Wakeup Alarm to "Don't Optimize" or "Unrestricted".
2. **Enable Notifications**: Necessary for the alarm to trigger the full-screen wake-up UI and notification controls.

## 📄 License

This project is licensed under the Apache License 2.0 - see the LICENSE file for details.
