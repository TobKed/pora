# Pora

A minimal clock for Android. It is also a Pomodoro, a timer and a stopwatch.
"Pora" is Polish for "it is time". The name is a working name.

- Tap the screen to show or hide the controls. Swipe left or right to change the mode.
- In Pomodoro and Timer, swipe up or down on the digits to change the time, also while it runs. The hours and the minutes change separately.
- In Pomodoro, choose focus, break or long break at the top. Then set its length with minus and plus. Hold to go faster.
- A Pomodoro session has four rounds and ends with the long break. The line shows the full session. "Start over" goes back to the setup.
- The screen stays on while the app is in front.
- The digits never move or change size when the controls show or hide.

## Build

You need JDK 17 or newer and the Android SDK (platform 37.1, build tools 36).

On the Mac where this project started, Java 21 is in `~/Library/Android/jdk-21`:

```bash
export JAVA_HOME=~/Library/Android/jdk-21/Contents/Home
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

## Change the name

Edit `app.name` in `gradle.properties`. `app.id` is the permanent ID on the phone. A new ID installs as a new app.

## Code

| File | Content |
|---|---|
| `Model.kt` | The state and the rules of all four modes. No Android code. |
| `Face.kt` | The digits and the label for a given moment. No Android code. |
| `Digits.kt` | The fixed layout and the drawing of the digits. |
| `ClockApp.kt` | The screen, the controls and the colors. |
| `Store.kt` | Saves the state on the phone. |

## Known limits

The app makes a sound only while it is open. An alert with the screen off, or from a different app, is not there yet.
