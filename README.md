# FocusLock Android App

An Android focus-lockdown app built with Kotlin and Material 3.

## What It Does
1. **Permissions Checklist**: Prompts you to grant Accessibility Service, Display Over Other Apps, Usage Access, Device Admin (anti-uninstall), and Notifications.
2. **3-App Whitelist**: Lets you search and pick **exactly 3 apps** that remain usable.
3. **Timer & Confirmation**: Lets you pick hours & minutes and confirm before locking.
4. **App Blocking & Anti-Uninstall**:
   - Uses `FocusLockAccessibilityService` to immediately intercept any non-whitelisted app and show `BlockerActivity` with the live countdown and quick-launch buttons for your 3 allowed apps.
   - Uses `FocusDeviceAdminReceiver` to block app uninstallation, and blocks `Settings` / `PackageInstaller` during an active session so permissions cannot be turned off early.
   - Automatically unlocks when the countdown ends (persisted across reboots via `BootReceiver` and `FocusTimerService`).

## How to Build & Run
1. Extract this ZIP and open the `FocusLockApp` folder in **Android Studio** (Jellyfish or newer).
2. Let Gradle sync.
3. Connect your Android phone via USB (with USB Debugging enabled) and click **Run** (`app`).
4. Note for Android 13/14+ sideloaded APKs: When enabling **Accessibility Service**, if Android shows *"Restricted setting"*, open **Settings → Apps → FocusLock → ⋮ (top right) → Allow restricted settings** first, then enable the Accessibility Service.
