# Still

A to-do app that behaves like a quiet mind. Jetpack Compose + Kotlin, no dependencies, no network.

## Gestures
- **Tap** a thought: bring it forward. **Tap the first one again**: edit it in place.
- **Swipe right**: release it (it dissolves). **Swipe left**: set it aside, into "later".
- **Hold, then drag without lifting**: sideways sets minutes (leftmost = no timer), up and down sets weight (thin to bold). Every step clicks. Lift to start the timer right there.
- Write anywhere: tap empty space and type. Enter commits.

## Days
- **First run** (black, nothing around): "What is your goal?" Type it. "How long until achieved?" Slide a finger anywhere: the timer's ruler rises, 2 to 90 days. Lift, tap "set". One quiet screen explains the app.
- **The page is one day.** At midnight the list is wiped. The next open shows what you finished, what was left, and lets you tap leftovers back in. Brought-back tasks wear "from past you".
- **Goal line** above the weekday: start line, end line, one mark per day. A mark grows with the share of that day's tasks done; today's moves live.
- **Heat**: the more on today's list (bolder counts more), the warmer the page and its glow. Finishing cools it.
- **Hints** at the bottom shuffle every few seconds.

## Sound, touch and notifications
Every gesture has a matching sound and haptic, defined together in `Feel.kt`.
- **Sounds** are short generated bells and bowls (`tools/gen_sounds.py` renders them into `res/raw`, about 110 KB in all). Writing a thought is a low pluck; done is two rising glass notes; set aside is two falling ones; holding opens a bowl.
- **The ruler** (timer minutes, and the first-run days) climbs a two-octave pentatonic scale as you slide, so it always sounds like a tune. Heavier thoughts sound lower.
- **Timer ends** on the page: a three-note bell and two slow pulses. With the page closed: a quiet notification (task text hidden on the lock screen). The morning page opens with a slow arpeggio.
- Sounds ride the *sonification* stream: your music keeps playing, and the phone's silent mode silences the app. Haptics follow the system's touch-feedback setting.
- **Long-press the weekday** to switch sound off or on. A plain tap still opens the page for writing.
- Notification permission is asked once, the first time a timer starts. Declined is fine: timers still run on the page.

## Focus mode (next update)
Groundwork is in place, nothing is watching your phone yet.
- `Focus.kt`: a focus session is the front-most thought with a live timer (`vm.focusSession()`); `NudgePolicy` decides when a nudge is fair (20 s grace, 4 min apart, three at most, none in the last minute); `DistractionMonitor` is the interface the detector will implement.
- `Notifier.nudge()` and the `nudge` and `focus` notification channels exist already, with a soft bowl sound for nudges.

## Look
- Fraunces (variable, "soft" axis on, "wonk" off). Weight is the thought's temperature.
- Thoughts fade by distance from your attention. A hairline under each one keeps the order; when a timer runs, an accent line drains along it.
- No scrolling: the page only holds what fits ("3 more on your mind" for the rest).

## Install

Grab the APK from the [latest release](https://github.com/harshit-nimje/Still/releases/latest), then:

```bash
adb install -r Still-<version>.apk
```

Builds are signed with the debug key, so a new APK installs over the old one and keeps your thoughts.

## Build

Open in Android Studio, or:

```bash
gradle testDebugUnitTest assembleRelease    # Gradle 8.9, JDK 17
```

Every push to `main` runs the workflow: unit tests, the release APK, and a GitHub release tagged
`v<version>-b<run>` with the APK attached.

The list lives in `SharedPreferences("still")` as one JSON array of `Thought`s. `Thoughts.encode` and
`Thoughts.decode` are the only two functions that touch it, and `ThoughtsTest` is what stops them
drifting apart. Goal, day logs and the day rollover logic are in `Journey.kt`, covered by `JourneyTest`.
