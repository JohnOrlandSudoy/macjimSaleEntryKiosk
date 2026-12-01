# Device setup (draft)

This is the step 4 draft. Lock-task policies, `startLockTask()`, immersive system bars, and the maintenance exit are **step 15**. They are not active. `KioskManager.applyPolicies()` is empty on purpose, so a development phone is not pinned or locked by this build.

Do not run `adb shell dpm set-device-owner` on a phone you still need for other work. On a release build, device owner can only be cleared by a factory reset. Debug installs from Android Studio are usually `testOnly`, and those can be cleared with the adb command below.

## Eyoyo scanner

Use the programming barcodes in the Eyoyo manual:

- Bluetooth HID mode
- US keyboard layout
- Suffix = Enter (CR)
- No prefix
- Batch / inventory mode off
- Beep on

Pair it in the phone's Bluetooth settings. The Maintenance screen that will own pairing is not in this build. On a Samsung phone, open Samsung Keyboard settings and turn **Show on-screen keyboard** on while a physical keyboard is connected. That is only for text fields such as search and Customer Info. Price, qty, cash, card, and PIN stay on the in-app pad.

The first scan that the app accepts is remembered as this phone's scanner. The grey dot beside the store chip turns green while that scanner (or any external keyboard, before one is remembered) is connected. USB OTG uses the same path. The emulator has no Eyoyo, so the dot stays grey there.

## What this build already does

- The app is a portrait activity with `lockTaskMode="if_whitelisted"` and `launchMode="singleTask"`.
- It is also a Home candidate (`MAIN` / `HOME` / `DEFAULT`). If Android shows a Home-app chooser, pick the emulator launcher and **Always** until step 15. Choosing this app as Home only brings it forward; it does not hide the status bar.
- `KioskDeviceAdminReceiver` is declared. It does not apply restrictions when enabled.
- While the app is open, the screen stays on when the phone is plugged in, and the flag is removed when it is unplugged.
- After 60 seconds with no touch, the screen dims to 5% brightness. A touch restores it.
- After 300 seconds with no touch, an unlocked screen returns to SYSTEM LOCKED. Those two times are `dim_after_sec` and `lock_after_sec` in the local database. A scan counts as a touch.

- `BootReceiver` tries to open the app after boot. Android often blocks that background start. Becoming the default Home app, in step 15, is the reliable path.

## Later, on the Galaxy A07 (step 15)

1. Factory reset the phone. During setup, skip Google and Samsung account sign-in. Device owner cannot be set while any account exists. Connect Wi-Fi.
2. Enable Developer options, then USB debugging.
3. Install the APK. Use `adb install` of the `live` debug APK while developing, or `app-live-release.apk` on a production device.
4. `adb shell dpm set-device-owner com.macjim.saleskiosk/.kiosk.KioskDeviceAdminReceiver`
5. Open the app. Settings will show "Device owner: YES" once that screen exists.
6. To undo on a debug / `testOnly` build: Settings › Maintenance › Remove device owner, or `adb shell dpm remove-active-admin com.macjim.saleskiosk/.kiosk.KioskDeviceAdminReceiver`. A release APK is not `testOnly`. Those commands fail, and clearing device owner takes a factory reset. Do not ship `android:testOnly="true"` on release.

Screen pinning (no device owner) needs Settings › Security › Other security settings › Pin windows, with "Ask for PIN before unpinning". That fallback is also step 15. This build does not call `startLockTask()`, so the emulator will not show a pinning dialog.
