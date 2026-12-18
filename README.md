# Find My Phone (Android Anti-Theft & Recovery Suite)

Find My Phone is a modern Android anti-theft, lock-screen protection, and remote recovery application built with Kotlin, Jetpack Compose, Hilt, Room, and WorkManager. It monitors incoming messages across all apps (WhatsApp, Instagram, Telegram, SMS, etc.) for configurable trigger keywords, overrides Do Not Disturb to sound a loud alarm, tracks and texts the device's GPS location to emergency contacts, and blocks unauthorized lock-screen tampering.

---

## Key Features

- **Universal Keyword Alarm**
  - Monitors incoming notifications across **all apps** (WhatsApp, Instagram, Telegram, Messenger, Gmail, SMS, etc.) and direct incoming SMS (`SmsTriggerReceiver`) for the configured alarm keyword (default: `ASAD`).
  - Turns **Do Not Disturb (DND) OFF** via both `NotificationManager` and `NotificationListenerService`, maximizes alarm/ring/media volumes (restoring previous volumes on stop while keeping DND off), enables vibration, and opens a full-screen lock-screen `AlarmActivity`.
- **Resilient Device Locator & Dual-SIM SMS Recovery**
  - Detects the locate keyword (default: `FINDME`) via notifications or direct SMS and runs immediately via `TriggerEngine` (with `PARTIAL_WAKE_LOCK`) or `LocateWorker`.
  - Fetches live GPS/network coordinates in parallel using Google Play Services `FusedLocationProviderClient` and native `LocationManager` (`GPS`, `NETWORK`, `PASSIVE`) with automatic last-known location fallback.
  - Sends a compact single-part GSM-7 SMS containing a Google Maps link, accuracy, and battery percentage to all emergency contacts, with Dual-SIM fallback and carrier `PendingIntent` delivery verification.
- **Lock Screen Control Panel & Power Menu Guard**
  - Powered by `AntiTheftAccessibilityService` + `KeyguardManager`:
    - **Control Panel Lock**: Automatically collapses Quick Settings and the notification shade when accessed on the lock screen so thieves cannot toggle Wi-Fi, Mobile Data, or Airplane Mode.
    - **Power Menu Guard (Anti-Shutdown / Anti-Restart)**: Detects and dismisses the Power Off / Restart menu (`GlobalActions`) while locked (or always, if configured).
    - **Tamper Response**: Logs blocked attempts in Room DB and optionally triggers an anti-tamper alarm or sends an emergency SMS alert.
- **App Security PIN & Anti-Uninstall**
  - Optional 4–8 digit Security PIN (salted SHA-256 hash in DataStore) to lock the app and optionally require PIN entry before silencing an active alarm.
  - Optional **Device Admin** (`AntiTheftAdminReceiver`) to prevent unauthorized one-tap uninstallation.
- **120Hz Smooth Jetpack Compose UI**
  - Requests peak display refresh rate (`enablePeakRefreshRate()`) for 120Hz/144Hz devices.
  - 4-tab `HorizontalPager` navigation (**Shield**, **Lock Guard**, **Logs**, **Settings**) plus smooth animated **Permissions & Guards** and **Diagnostics & Testing** screens, with System / Light / Dark themes.
- **Boot Persistence & Activity Audit Logs**
  - `BootReceiver` restarts `ForegroundService` and rebinds `NotificationListener` after device reboot.
  - Room database logs alarm triggers, location dispatches (with clickable Maps links), and blocked tamper attempts with category filters (`All`, `Alarm`, `Locate`, `Tamper`).

---

## Project Structure

- `app/src/main/java/com/example/findmyphone/`
  - `MainActivity.kt`, `AlarmActivity.kt`, `FindMyPhoneApp.kt`
  - `data/` — `AppDatabase`, `LogDao`, `LogEntity`, `Repository`, `SettingsRepository` (DataStore)
  - `di/` — `AppModule` (Hilt)
  - `service/` — `TriggerEngine`, `NotificationListener`, `SmsTriggerReceiver`, `AntiTheftAccessibilityService`, `AntiTheftAdminReceiver`, `BootReceiver`, `ForegroundService`, `AlarmManager`, `DndManager`, `LocationHelper`, `SmsHelper`, `PermissionChecker`
  - `worker/` — `LocateWorker`
  - `ui/` — `MainViewModel`, `DisplayUtils`, `components/`, `screens/`, `theme/`, `viewmodels/`

---

## Build & Run

### Requirements
- Android Studio or command-line Gradle (`JDK 17+`, `compileSdk 36`, `minSdk 26`, `targetSdk 36`)
- Android SDK Platform 36

### Build Commands (Windows PowerShell)
```powershell
# Run unit tests
.\gradlew.bat testDebugUnitTest

# Build debug APK
.\gradlew.bat assembleDebug

# Install on connected device/emulator
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

---

## Permissions & Device Setup

Open **Permissions & Guards** inside the app after installing to configure:
- **Precise & Background Location** (`Allow all the time`) — required for locating the phone while locked.
- **SMS (Send, Receive & SIM)** — required for direct SMS keyword fallback and Dual-SIM emergency replies.
- **Notification Listener Access** — required to detect keywords across WhatsApp, Instagram, Telegram, SMS, and other apps.
- **Accessibility Lock Guard** — required to block Quick Settings (Control Panel) and the Power Menu on the lock screen.
- **Do Not Disturb Override** — required to turn off DND mode when the emergency alarm triggers.
- **Display Over Other Apps & Unrestricted Battery** — ensures alarm screens and background monitoring stay reliable.
- **Device Admin (Optional)** — protects the app against easy uninstallation.

---

## Limitations & Notes

- **Hardware Force-Restart**: On non-rooted Android devices, Accessibility Service blocks software Quick Settings and the software Power Menu dialog; a 10–15 second hardware power-button hold (chipset/bootloader reset) cannot be blocked by standard user apps.
- **App Lock Previews**: Messaging apps with built-in App/Fingerprint Lock that redact notification text to `"New message"` hide keywords from `NotificationListener`; keep notification content previews enabled for trigger apps.

---

## Author

- **Asad Irfan** — [Portfolio](https://metabizsolutions.github.io/asadirfan/)
