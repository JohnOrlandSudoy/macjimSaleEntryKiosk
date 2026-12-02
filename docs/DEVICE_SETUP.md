# Device setup

Lock task is on. With a device owner, Home, Recents, and the status bar stay inside this app. Without a device owner, Android offers screen pinning instead. Back never leaves the app.

Do not set device owner on a phone you still use for other work. On a release APK, device owner can only be cleared by a factory reset. A debug install from Android Studio is `testOnly`, and that one can be cleared with adb or Settings › Remove device owner. Do not ship `android:testOnly="true"` on a release build.

`DISALLOW_FACTORY_RESET` is not applied. Turning it on would block the factory-reset exit that a production device needs.

## Eyoyo scanner

Use the programming barcodes in the Eyoyo manual:

- Bluetooth HID mode
- US keyboard layout
- Suffix = Enter (CR)
- No prefix
- Batch / inventory mode off
- Beep on

Pair it from Settings › Exit kiosk for maintenance › Open Bluetooth settings. That window lasts 5 minutes, then lock task returns. On a Samsung phone, open Samsung Keyboard settings and turn **Show on-screen keyboard** on while a physical keyboard is connected. That is only for text fields such as search and Customer Info. Price, qty, cash, card, and PIN stay on the in-app pad.

The first scan that the app accepts is remembered as this phone's scanner. The grey dot beside the store chip turns green while that scanner (or any external keyboard, before one is remembered) is connected. USB OTG uses the same path. The emulator has no Eyoyo, so the dot stays grey there.

## Galaxy A07

1. Factory reset the phone. During setup, skip Google and Samsung account sign-in. Device owner cannot be set while any account exists. Connect Wi-Fi.
2. Enable Developer options, then USB debugging.
3. Install the debug APK while developing, or `app-live-release.apk` on a production device.
4. `adb shell dpm set-device-owner com.macjim.saleskiosk/.kiosk.KioskDeviceAdminReceiver`
5. Open the app. Settings shows **Device owner: YES**. The red pinning banner is hidden.
6. To undo a debug / `testOnly` install: Settings › Maintenance › Remove device owner, or `adb shell dpm remove-active-admin com.macjim.saleskiosk/.kiosk.KioskDeviceAdminReceiver`. A release APK is not `testOnly`. Those commands fail. Clear device owner with a factory reset. You cannot just uninstall the app.

## Emulator (Galaxy_A07)

Use a debug APK. The emulator must have no Google account. `adb` is not on PATH on this PC.

Install, from `C:\Users\ADMIN\AndroidStudioProjects\MacjimKioskSaleEntry`:

```
& "C:\Users\ADMIN\AppData\Local\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\mock\debug\app-mock-debug.apk
```

Set device owner:

```
& "C:\Users\ADMIN\AppData\Local\Android\Sdk\platform-tools\adb.exe" shell dpm set-device-owner com.macjim.saleskiosk/.kiosk.KioskDeviceAdminReceiver
```

Remove it again (debug / `testOnly` only):

```
& "C:\Users\ADMIN\AppData\Local\Android\Sdk\platform-tools\adb.exe" shell dpm remove-active-admin com.macjim.saleskiosk/.kiosk.KioskDeviceAdminReceiver
```

If set-device-owner says an account already exists, wipe the AVD and skip the Google sign-in. A release APK on the emulator follows the same factory-reset rule as the phone.

## What the app does

- `applyPolicies()` allow-lists only this package, sets lock-task features to none, disables the status bar and keyguard, sets this activity as the persistent Home, keeps the screen on while plugged in, and blocks safe boot and adding a user.
- `startLockTask()` runs when lock task is off, maintenance is off, and the keyguard is not showing. If the package is allow-listed this is full lock task. If it is not, Android asks to pin the screen.
- System bars are immersive and can be shown briefly by a swipe.
- Maintenance stops lock task for 5 minutes and, when this app is device owner, also allow-lists `com.android.settings`. When the 5 minutes end, the policies return and lock task starts again.
- Without a device owner, Settings shows: **Kiosk: screen pinning only — not fully locked.** Turn on Settings › Security › Other security settings › Pin windows, with Ask for PIN before unpinning.
- The screen stays on while charging, dims after 60 seconds idle, and returns to the system PIN after 300 seconds. `BootReceiver` still starts the activity after boot. Persistent Home is the path that survives reboot.
