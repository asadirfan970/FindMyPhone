# Find My Phone (Android)

Find My Phone is an Android app that listens for incoming notifications and triggers actions based on configurable keywords. The app can trigger a loud alarm and override Do Not Disturb mode, and it can also locate the device and send the location to a set of emergency contacts via SMS.

---

## 🚀 Key Features

- Keyword Alarm
  - Detects custom keyword (default: "ASAD") in notifications and starts a loud alarm (overrides DND and sets maximum volume).
- Device Locator
  - Detects a different keyword (default: "FINDME") and attempts to fetch high accuracy device location.
  - Sends an SMS containing a Google Maps link with the coordinates to configured emergency contacts.
- Background Monitoring
  - Uses a NotificationListener to continuously monitor incoming notifications even when the app is closed.
  - A foreground service and WorkManager (Hilt-backed) maintain background tasks and long-running work.
- Local Logs and Storage
  - Activity and trigger logs are stored in a Room database.
  - User preferences are stored in DataStore (keywords, contacts).
- Jetpack Compose UI
  - Modern Compose screens for Dashboard, Settings, Permissions, and Logs.
- Dependency Injection & Worker Integration
  - Hilt for DI and HiltWorkerFactory integration with WorkManager.

---

## 📁 Project Structure (Overview)

- `app/` - Android application module
  - `src/main/java/com/example/findmyphone` - Main Kotlin source
    - `service/` - AlarmManager, ForegroundService, NotificationListener, DndManager, SmsHelper, LocationHelper
    - `worker/` - `LocateWorker` (WorkManager job for locating & sending SMS)
    - `data/` - Room entities/DAO, Repository, DataStore-based `SettingsRepository`
    - `ui/` - Jetpack Compose UI screens and `MainViewModel`
    - `MainActivity.kt`, `AlarmActivity.kt`, and `FindMyPhoneApp.kt` (HiltApplication)
  - `AndroidManifest.xml` - application metadata and permissions
  - `build.gradle.kts` - dependencies and plugin setup

---

## 🛠️ Build & Run (Development)

Requirements
- Android Studio (recommended) or command-line Gradle
- Android SDK (compileSdk 36) and corresponding platform tools
- A device/emulator with Play Services for Fused Location or split fallback to last known location

Build (Windows PowerShell)
```powershell
# Build debug APK
.\gradlew.bat assembleDebug

# Install (if device/emulator connected)
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

Run and Debug
- Open `app` module in Android Studio, run app on your device/emulator.
- Check logcat for relevant tags (e.g., `NotificationListener`, `LocateWorker`)

Test Quick ADB Commands (to grant normal permissions only):
```powershell
# Replace com.example.findmyphone with applicationId if changed
adb shell pm grant com.example.findmyphone android.permission.ACCESS_FINE_LOCATION
adb shell pm grant com.example.findmyphone android.permission.SEND_SMS
adb shell pm grant com.example.findmyphone android.permission.POST_NOTIFICATIONS
```

Note: Some permissions & features need manual activation via system settings (notification listener, Do Not Disturb access, overlay permission, background location on Android 10+).

---

## ⚙️ Permissions & Why They Are Needed

- BIND_NOTIFICATION_LISTENER_SERVICE - required for NotificationListener to monitor notifications.
- SEND_SMS - to send SMS messages to emergency contacts.
- ACCESS_FINE_LOCATION / ACCESS_COARSE_LOCATION / ACCESS_BACKGROUND_LOCATION - required to fetch location (background for Android 10+).
- FOREGROUND_SERVICE - to run background monitoring reliably.
- POST_NOTIFICATIONS - to display notifications on Android 13+.
- WAKE_LOCK - to ensure the device wakes for full-screen alarm activity when triggered.
- MODIFY_AUDIO_SETTINGS / ACCESS_NOTIFICATION_POLICY - to set maximum volume and override DND when alarm plays.
- SYSTEM_ALERT_WINDOW - used to show the alarm screen over lock screen on some OS versions (special permission).

Important: Some of these permissions are special or require user action. Guide users to the `Permissions` screen in-app to open settings for Notification access, DND access, Overlay permission, or Battery optimization settings.

---

## 🧠 How It Works (Flow)

1. The NotificationListener monitors incoming notifications on the device.
2. If a notification's title or text contains the configured "alarm keyword" (default: "ASAD"), the app:
   - Logs the event (Room)
   - Uses `DndManager` to set max volume and override DND (if permitted)
   - Starts the alarm via `AlarmManager` (MediaPlayer)
   - Launches `AlarmActivity` as a full-screen activity (turns screen on and shows over lock)
3. If a notification contains the configured "locate keyword" (default: "FINDME"), the app:
   - Logs the event (Room)
   - Enqueues `LocateWorker` via WorkManager
   - `LocateWorker` fetches the current location using `LocationHelper` (FusedLocationProvider)
   - Sends SMS messages with a Google Maps link to the list of emergency contacts using `SmsHelper`

---

## 💡 Usage

1. Install the app on your device/emulator.
2. Open the app and go to `Permissions` → Grant Location (Allow all the time if required), SMS and Notification access.
3. Go `Settings` to set your ``Alarm Keyword`` and ``Locate Keyword`` and add emergency contacts.
4. Ensure DND override, display over other apps and battery optimizations are handled for intended behavior.
5. Test with the `Test` screen or by creating a notification (e.g., send an SMS to yourself or use another app to post a notification with the trigger keyword).

---

## 📦 Architecture & Libraries

- Kotlin + Jetpack Compose (UI)
- Hilt (DI)
- Room (Local DB for logs)
- WorkManager (LocateWorker for background work)
- DataStore (Preferences)
- Play Services Location (Fused Location Provider)
- Gson (JSON for contact storage)
- Accompanist (permissions UI)

---

## ⚠️ Limitations & Notes

- Location accuracy depends on device GPS availability, network and battery settings.
- Background location and some permissions require manual user approval and OS-specific handling (Android 10+ nuances). The app provides UI to guide users to settings.
- `SEND_SMS` is a sensitive permission; on Android 6+ the user must grant it.
- Sending SMS from device may incur costs depending on carrier plans.

---

## 🧪 Triggering & Testing Examples

- Trigger an Alarm
  - Send an SMS (or create a notification) containing the `Alarm Keyword` (default: `ASAD`) — for example: "ASAD panic". When the device receives this notification, the app will attempt to start the alarm and launch the full-screen alarm UI.
- Trigger Locate
  - Send a message (or notification) containing the `Locate Keyword` (default: `FINDME`). The app will attempt to fetch the current location and send an SMS with a Google Maps link to all configured emergency contacts.

Tips for tests:
- Use another device or your own SMS app to send a message containing the keywords.
- The NotificationListener reads notification title and text; the presence of the keyword in either field triggers the action.

---

## 🧰 Troubleshooting & Notes

- NotificationListener not active: Visit `Permissions` → `Notification Access` and toggle the permission. The `Dashboard` status card displays if the listener is enabled.
- If SMS sending fails: Verify `SEND_SMS` permission is granted and check physical device capabilities (some emulators cannot send SMS).
- Location errors: Ensure location services are enabled and permissions are set (background location for Android 10+). The app may attempt last known location if GPS is off.
- Alarm not audible: Confirm Do Not Disturb permission is granted, try setting Maximum Volume in Settings, and check the alarm sound and media volume.
- Background work reliability: Device-specific battery optimizations can prevent work from running. Use the `Permissions` screen to add the app to ignore battery optimizations.

---

## 🧪 How to Test

- Use the `Test` screen in the app for simulated behavior.
- Use ADB or other apps to trigger a notification containing keyword text to see how NotificationListener responds.
- Check `Logcat` and the `Logs` screen in-app for history of triggers.

---

## 🔧 Development Notes

- Hilt's `@HiltWorker` is used with WorkManager — ensure the Hilt WorkerFactory is configured in `FindMyPhoneApp`.
- For CI or Gradle tasks, `minSdk` is 26 and `compileSdk` is 36 as defined in `app/build.gradle.kts`.

---

## 📄 License

The project does not include an explicit license file. If you intend to publish this repository, consider adding a `LICENSE` (for example MIT, Apache-2.0) and update `README.md` accordingly.

---

## 👋 Contributing

Welcome contributions! If you want to add features or fix issues:
- Fork the repository
- Create a feature branch
- Run `./gradlew.bat assembleDebug` and make sure changes build
- Open a PR with a clear description of changes

---

If you want a shorter or different README flavor (great GitHub summary, badges, or a CHANGELOG), tell me and I’ll adapt it. 
