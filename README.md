<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" alt="" width="96">
</p>

<h1 align="center">AODLed</h1>

<p align="center">
  <b>A notification LED for phones without one.</b><br>
  An always-on display with nothing on it but your notifications, in each app's colour.
</p>

<p align="center">
  <a href="https://f-droid.org/packages/com.binaryunit.aodled/"><img src=".github/badges/fdroid.png" alt="Get it on F-Droid" height="56"></a>
  <a href="https://github.com/7Ds7/AODLed/releases/latest"><img src=".github/badges/github.png" alt="Get it on GitHub" height="56"></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/7Ds7/AODLed"><img src=".github/badges/obtainium.png" alt="Get it on Obtainium" height="56"></a>
</p>

<p align="center">
  <a href="https://github.com/7Ds7/AODLed/releases/latest"><img src="https://img.shields.io/github/v/release/7Ds7/AODLed?label=release" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-12%2B-3ddc84" alt="Android 12+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue" alt="GPL-3.0"></a>
</p>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Settings screen" width="270">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Editor placing the light" width="270">
</p>

## Features

- **Six styles:** ring, dot, ripples, radar, a glow along the screen edges, the camera cutout's own outline.
  Adjustable size, position and thickness.
- **Still or animated:** off (a still light, kindest to the battery), a pulse, a swirl around the ring, a line tracing
  the cutout, a comet along the edges.
- **Pulse your way:** blink length, blinks per burst, and a pause between bursts.
- **App colours:** taken from each notification or app icon, or one colour of your choice.
- **Only what matters:** silent and ongoing notifications stay dark. Allow or Ignore lists pick which apps light it,
  including Private Space apps. Respect Do Not Disturb or ignore it.
- **Turns itself off:** when you dismiss the notification, or as soon as you unlock.
- **Banking apps keep working:** with one extra permission, granted once, the accessibility service is on only while
  the screen is off, so apps that refuse to run beside one never see it.
- **Drag to place:** a full-screen editor that uses the same drawing code as the always-on display.
- **Burn-in care:** the light shifts slightly every 3 minutes and each time the screen turns off.
- **Charging:** a charging indicator while plugged in. Can be turned off.
- **Private:** no internet permission, no tracking, and notification text is never read.

## Why

[HoleyLight](https://github.com/Chainfire/HoleyLight) by Chainfire had this idea first. It hasn't been updated in
three years and no longer works, so AODLed brings the idea back for current Android.

Like Chainfire, I'm building AODLed for myself: an always-on display that is completely black, with nothing on it
but a notification light. It's deliberately bare, and I want to keep it that way.

Pull requests are welcome, especially fixes and support for other phones. New features need a good reason to exist,
so please open an issue to talk about one before you build it.

## Works on

**Needs a phone with an always-on display**, usually one with an OLED screen.

Pixel 10a with GrapheneOS (Android 17). Needs Android 12 or newer.

**Tried it on another phone?** [Open an issue](https://github.com/7Ds7/AODLed/issues) with the model, Android version
and whether the light works.

## Install

- **GitHub:** download `AODLed-<version>-release.apk` from [Releases](https://github.com/7Ds7/AODLed/releases/latest).
- **Obtainium:** use the badge above, or add `https://github.com/7Ds7/AODLed`, to get updates automatically.
- **F-Droid:** use the badge above, or search for AODLed in your F-Droid client.

Every channel ships the same APK signed with the same key, so you can switch channels without reinstalling.
Certificate SHA-256: `9b:c1:75:87:5c:de:a6:72:a4:30:d5:69:ec:7b:f3:74:64:ed:4a:95:f2:28:03:eb:fb:69:88:96:bf:3c:18:c0`

## Setup

Open AODLed. The Status card lists what's missing, and tapping a row takes you to the right setting.

| Permission | Why |
|---|---|
| Notification access | To see pending notifications and their colours. The text is never read. |
| Accessibility service | To draw over the always-on display. It doesn't read the screen. |
| Battery unrestricted | So Android doesn't stop the light while the phone sleeps. |
| Always-on display | The system setting itself. |
| Notifications | Only for the test notification (Android 13+). |
| Screen-off switching (optional) | `WRITE_SECURE_SETTINGS`, through Shizuku or adb: the accessibility service is on only while the screen is off, and the brighter always-on display switch works. |

**Toggle greyed out?** Android restricts settings for sideloaded apps: go to App info → ⋮ → *Allow restricted settings*.

### Screen-off switching

Some apps, banking ones especially, refuse to run while an accessibility service that didn't come from Google Play is
on; Play Integrity's app access risk counts only enabled ones. With `WRITE_SECURE_SETTINGS`, AODLed turns its own
service on when the screen goes off and off as soon as the screen comes back on, before you unlock: the service
switches itself off the moment it sees the screen on, and the app does the same on the screen-on broadcast.

Grant it once: tap *Screen-off switching* in the Status card with [Shizuku](https://shizuku.rikka.app/) running, or
run once from a computer:

```
adb shell pm grant com.binaryunit.aodled android.permission.WRITE_SECURE_SETTINGS
```

(add `--user N` for an app in another user or profile). The grant survives reboots and updates, so Shizuku isn't
needed afterwards; it's lost only when the app is uninstalled. Without it, the accessibility service stays on all the
time, as before.

On Android 14 and 15, for an APK installed from a file, the system may turn the service back off as a restricted
setting even when AODLed switches it on. Then turn it on once by hand in Accessibility settings and, if it's greyed
out, allow it in App info → ⋮ → *Allow restricted settings*.

## Brighter always-on display (power users)

The always-on display is dimmed by Android, and the light is drawn on top of it, so it's dimmed too. AODLed can't change that brightness without an extra permission that only adb (or Shizuku) can grant. Chainfire's AOD Helper for HoleyLight did it by overriding one system setting, and anyone comfortable with adb can do the same:

**Check if anything is set** (usually `null`):

```
adb shell settings get global always_on_display_constants
```

**Set full brightness:**

```
adb shell settings put global always_on_display_constants "screen_brightness_array=-1:255:255:255:255,dimming_scrim_array=-1:0:0:0:0"
```

**Roll back:**

```
adb shell settings delete global always_on_display_constants
```

If the first command showed a value instead of `null`, put that value back instead of deleting it.

Drawbacks: this makes the whole always-on display brighter all the time, so it uses more battery.

Once *Screen-off switching* is granted, the *Brighter always-on display* switch does the same without adb and puts the
previous value back when switched off. Switch it off before uninstalling: an uninstalled app can't put the value back
(then use the roll back command above).

Since Android 15 QPR1 (December 2024), if the phone's display configuration has its own always-on display brightness
table, SystemUI takes the brightness from it and uses this setting only for the dimming scrim: the brightness doesn't
change.

## Building

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Needs JDK 17+ (releases use JDK 21) and the Android SDK. Release signing reads `keystore.properties` in the repository
root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Without that file you get an unsigned APK, which is
what F-Droid builds and compares against the signed release.

## License

[GPL-3.0-or-later](LICENSE). Copyright (C) 2026 BinaryUnit.
