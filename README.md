<p align="center">
  <img src="docs/header.png" width="100%" alt="Pora, a clock you can read from across the desk. Also a Pomodoro, a timer and a stopwatch.">
</p>

**Pora** turns an Android phone into a quiet desk clock. The digits fill the screen, and all other things go away when you do not need them.

"Pora" is Polish for "it is time".

<!-- DEMO VIDEO: in the GitHub web editor, replace this comment with docs/demo.mp4 (drag the file here). Keep the link alone on its line, with an empty line above and below. -->

<p align="center">
  <img src="docs/modes.png" width="100%" alt="Five screens: the clock, a focus round, the start of a break, the timer and the stopwatch">
</p>

## Why it is different

- **Only digits.** One tap hides all the controls. One more tap shows them again.
- **Nothing jumps.** The digits never move or change size.
- **Only hours and minutes.** No seconds that take your attention.
- **Color has a meaning.** Orange is focus. Blue is a break. When a part ends, the full screen changes color.
- **Always on.** The screen stays on while the app is open.
- **It wakes the phone.** When a timer or a Pomodoro part ends, the phone rings, vibrates and shows the end, also with the screen off.

## On your desk

It works in portrait and in landscape. It follows the dark or light theme of the phone.

| Dark | Light |
|:---:|:---:|
| <img src="docs/desk.png" alt="The clock in landscape on a black screen"> | <img src="docs/light.png" alt="A focus round in landscape on a light screen"> |

## How to use it

| Do this | Result |
|---|---|
| Tap the screen | Show or hide the controls |
| Swipe left or right | Change the mode |
| Swipe up or down on the digits | Set the time before the start. Hours and minutes change separately. After the start, the time is locked. |
| Hold minus or plus | Change the time faster |

### The Pomodoro

A session has four focus rounds, with a break after each one. The last break is long. One line shows the full session, and it fills while you work.

- Choose **Focus**, **Break** or **Long break** at the top to set its length. The app starts with 25, 5 and 15 minutes.
- **Skip** ends the current part.
- **Start over** ends the session and goes back to the setup.

### The alerts

At the first start of a timer, Android asks if Pora can send notifications. Allow this. Without it, the phone stays silent when the app is not on the screen.

- With the screen off or locked, the screen turns on and shows the end. You can start the next part there, without a PIN.
- In a different app, a notification has a button for the next part.
- It rings and vibrates until you touch the screen or press a volume button, for one minute at most.
- It uses the alarm sound and the alarm volume of the phone, so it also rings in silent mode.

## Install

### With F-Droid, with updates

Pora has its own source for the [F-Droid](https://f-droid.org) app. It is not in the official F-Droid catalogue.

1. On your phone, open [this link](https://tobked.dev/pora/fdroid/repo?fingerprint=97ECE77AD1FD4F242D944AE42F87C27D59EC3209BB7CE687AD30FBAA4680D055). If it opens a web page, copy the address.
2. In F-Droid, open **Settings**, then **Repositories**, and tap **+**. Paste the address there if F-Droid did not open by itself.
3. Compare the fingerprint, then add the source.
4. Search for **Pora** and install it.

```
https://tobked.dev/pora/fdroid/repo?fingerprint=97ECE77AD1FD4F242D944AE42F87C27D59EC3209BB7CE687AD30FBAA4680D055
```

F-Droid then shows each new version of Pora.

### Without F-Droid

Download the APK from the [latest release](https://github.com/TobKed/pora/releases/latest) and open it on your phone. It is the same file, so you can change to F-Droid later without a new install.

## Build it

[RELEASING.md](RELEASING.md) tells how to make a release.

You need JDK 17 or newer and the Android SDK (platform 37.1, build tools 36). The app runs on Android 8.0 and newer.

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Then install it on a connected phone:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

<details>
<summary>Notes for development</summary>

On the Mac where this project started, Java 21 is in `~/Library/Android/jdk-21`:

```bash
export JAVA_HOME=~/Library/Android/jdk-21/Contents/Home
```

The app uses Kotlin and Jetpack Compose, without Material.

| File | Content |
|---|---|
| `Model.kt` | The state and the rules of all four modes. No Android code. |
| `Face.kt` | The digits and the label for a given moment. No Android code. |
| `Digits.kt` | The fixed layout and the drawing of the digits. |
| `ClockApp.kt` | The screen, the controls and the colors. |
| `Alerts.kt` | The alarm of the phone and the notification, for when the app is not on the screen. |
| `Store.kt` | Saves the state on the phone. |

To change the name, edit `app.name` in `gradle.properties`. `app.id` is the permanent ID on the phone. A new ID installs as a new app.

</details>

## License

Copyright 2026 Tobiasz Kędzierski. Pora is free software under the [GNU General Public License, version 3](LICENSE).

The font is [TeX Gyre Heros](third_party/TeX-Gyre-Heros.md), under the [GUST Font License](third_party/GUST-FONT-LICENSE.txt).
