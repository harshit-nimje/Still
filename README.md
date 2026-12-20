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
- **Dials click.** The ruler (timer minutes, and the first-run days) is a camera-dial detent: a bright "tk" with a short pitched body, climbing a two-octave pentatonic scale as you slide, so a run of clicks still sounds like a tune. The weight dots are duller "tocks", lower for heavier thoughts. The dials in settings click the same way.
- **Timer ends** on the page: a three-note bell and two slow pulses. With the page closed: a quiet notification (task text hidden on the lock screen). The morning page opens with a slow arpeggio.
- Sounds ride the *sonification* stream: your music keeps playing, and the phone's silent mode silences the app. Haptics follow the system's touch-feedback setting.
- **Settings**: swipe up on the empty space at the bottom of the page. Theme (system, light, dark), sound, haptics, nudges and their window, change goal. Tap a value, or slide across it like a dial. Long-pressing the weekday is still a shortcut for sound.
- Notification permission is asked in context: the first time a timer starts, or when nudges are switched on or tried in settings. Declined is fine: timers still run on the page.

## Nudges
Random, direct check-ins through the day, the conscience and not the coach: "Procrastinating?", "Still haven't started “…”?", "Nothing on today's list. What is one step?" (`Nudges.kt`, pure and tested).
- You choose how many (2 to 8 a day) and from when to when (default 09:00 to 21:00).
- Times are one per equal slice of the window, jittered inside it, and seeded by the date: spread out but never on a rhythm, and re-arming after a reboot or a settings change gives the same day.
- Only while something is open (or the list is empty). A day with everything done is left alone. Never while the page is open, never outside your window.
- One alarm at a time, inexact (no special permission). The lock screen says "A quick check-in", never the line, since lines can name your tasks.
- "try one" in settings sends one now.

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
