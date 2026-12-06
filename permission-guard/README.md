# Permission Guard (Android, no root)

Turns off apps' sensitive permissions (camera, microphone, location, contacts, SMS,
files, and more) when you stop using them. It can also give them back when you open the app again.

It uses **[Shizuku](https://shizuku.rikka.app/)** to get the same rights as `adb shell`.
That is what lets it change other apps' permissions without root.

## Install

1. Install **Shizuku** from the Play Store.
2. Install `dist/PermissionGuard.apk` (allow "Install unknown apps" when asked).
3. Start Shizuku without a computer (Android 11+):
   - Settings → About phone → tap **Build number** 7 times to enable Developer options.
   - Settings → Developer options → turn on **Wireless debugging**.
   - Open Shizuku → **Start via Wireless debugging** → **Pairing**. Follow the notification
     to enter the pairing code, then tap **Start**.
4. Open Permission Guard and finish the **Setup** card. Tap *Allow* for Shizuku; the
   app can grant the other items to itself through Shizuku.
5. Turn on **Auto-lock**.

> After each phone restart, open Shizuku and tap **Start** again (step 3, no new pairing needed).
> Until you do, Guard is paused, and apps that were already locked stay locked.

## What it does

- **App list**: every app that uses sensitive permissions. The switch turns guarding on or off for that app.
  User-installed apps are guarded by default. System apps and essential apps (launcher, phone,
  SMS, keyboard) are not guarded unless you turn them on.
- **App details**: manual on/off switches for each permission, plus *Lock now* and *Restore*.
- **Auto-lock**: a background service watches which app is on screen. When you leave a guarded app,
  it waits for the grace period (default 30 s), then revokes that app's sensitive permissions.
  **Default: ask every time.** Permissions stay off, and when you use the app again Android shows
  its normal prompt (Allow / Only this time / Don't allow). Guard also clears Android's
  "don't ask again" state, so apps can always ask. In Settings you can switch to
  "give them back automatically" instead.
- **Lock all now / Restore all** buttons.
- **Settings**: choose which permission groups get auto-locked, the wait time, and whether to lock on screen-off.
- **Activity log** of every change. It stays on the phone; the app has no internet permission.

## Known limits

- Android **kills an app's process** when one of its permissions is revoked. That is why
  Guard only locks apps in the background, after a wait.
- Apps that work in the background (music, navigation, fitness trackers, messengers) may stop
  working or delay notifications while locked. Turn off guarding for those apps.
- In "give back" mode, the permission comes back a moment *after* the app opens. A few apps check
  only at startup; reopen them if a feature complains.
- Notification permission is never changed.

## Build from source

Requires JDK 17+ and the Android SDK (platform 35).

```
./gradlew assembleRelease     # → app/build/outputs/apk/release/app-release.apk
```

The release build is signed with the local debug key so it can be sideloaded. If you build
it on a different computer, uninstall the old version before installing the new one.
