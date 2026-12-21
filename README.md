# Still

**A to-do app that behaves like a quiet mind.** One page is one day. No accounts, no network, no third-party
dependencies — Jetpack Compose and Kotlin, and nothing else.

[![latest release](https://img.shields.io/github/v/release/harshit-nimje/Still?label=download&color=6f80ff)](https://github.com/harshit-nimje/Still/releases/latest)
[![min sdk](https://img.shields.io/badge/Android-8.0%2B-6f80ff)](https://developer.android.com/about/versions/oreo)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-6f80ff)](https://kotlinlang.org)
[![licence](https://img.shields.io/badge/licence-MIT-6f80ff)](LICENSE)
[![no network](https://img.shields.io/badge/network-none-6f80ff)](#privacy)
[![Orion Store](https://img.shields.io/badge/Orion%20Store-Get%20it-6f80ff)](https://rookieenough.github.io/Orion-Data/app/?id=still)

## Screenshots

**Today, and the dial.** The page is one day. Hold a task and slide sideways to set its minutes, up and down for
its weight; every step clicks.

| Today | The dial | Settings |
|:---:|:---:|:---:|
| <img src="docs/screenshots/01-today.png" width="240"> | <img src="docs/screenshots/02-dial.png" width="240"> | <img src="docs/screenshots/03-settings.png" width="240"> |

**The other two pages, behind the dock.** Habits: things to build, things to quit, one streak each. Insights:
screen time, the week, top apps, and what is being kept off.

| Habits | Insights |
|:---:|:---:|
| <img src="docs/screenshots/04-habits.png" width="240"> | <img src="docs/screenshots/05-insights.png" width="240"> |

**The same page in daylight.** Light, dark, or whatever the phone is doing.

| Today | Habits | Insights |
|:---:|:---:|:---:|
| <img src="docs/screenshots/06-today-light.png" width="240"> | <img src="docs/screenshots/07-habits-light.png" width="240"> | <img src="docs/screenshots/08-insights-light.png" width="240"> |

## Install

### From Orion Store

[**Get it on Orion Store**](https://rookieenough.github.io/Orion-Data/app/?id=still) — it handles the download and
the updates for you.

### From the releases here

Download the APK from [Releases](https://github.com/harshit-nimje/Still/releases/latest) and tap it, or:

```bash
adb install -r Still-1.7.4.apk
```

Android 8.0 (API 26) or newer. Releases from 1.5.2 up are signed with Still's permanent key, so they install over
each other. A build from before that was signed with the debug key: uninstall it once, then install.

### If Play Protect blocks the install

Still is not on Google Play, so Play Protect has never seen it. Sideloaded builds from a developer it does not
recognise get "Play Protect doesn't recognise this app's developer" or "Unsafe app blocked" — that is the app
being unknown, not the app being dangerous. You can install anyway:

1. On the warning, tap **More details**, then **Install anyway**. If the dialog offers only **OK**, continue below.
2. Open **Play Store → your profile picture → Play Protect → the gear icon → Scan apps with Play Protect**, and
   turn it off. Install Still. Turn it back on afterwards.
3. If nothing happens when you tap the APK, the browser or file manager is the blocker, not Play Protect: open
   **Settings → Apps → Special app access → Install unknown apps** and allow the app you are downloading with.
4. After the install, tap **Play Store → Play Protect → Scan now**. Still should come back clean.

Only do this for a build you trust, and turn scanning back on when you are done — it is what protects you from
everything else. Every APK in this repo is signed with the same key; compare the certificate fingerprint against
the one in the release notes if you want to be sure of what you installed.

## Gestures

| Do this | Get this |
| --- | --- |
| Tap a task | Bring it forward. Tap the first one again to edit it in place. |
| Swipe right | Release it. It dissolves. |
| Swipe left | Set it aside, into "later". |
| Hold, then drag without lifting | Sideways sets minutes, up and down sets weight. Every step clicks. Lift to start the timer right there. |
| Tap empty space | Write. Enter commits. |
| Tap a glyph in the dock | Today, habits, insights. The page you are on is the only one in colour. |
| Swipe up on the dock (or on empty space) | Settings. |
| Long-press the weekday | Sound off or on. A plain tap still opens the page. |

## The day

The page is one day. At midnight the list is wiped. The next open shows what you finished, what was left, and
lets you tap leftovers back in — they wear "from past you".

- **Goal line** above the weekday: start line, end line, one mark per day. A mark grows with the share of that
  day's tasks done; today's moves live.
- **Heat**: the more on today's list (bolder counts more), the warmer the page and its glow. Finishing cools it.
- **Hints** at the bottom shuffle every few seconds.
- **First run** (black, nothing around): "What is your goal?" Type it. "How long until achieved?" Slide a finger
  anywhere: the timer's ruler rises, 2 to 90 days. Lift, tap "set". One quiet screen explains the app.

## Sound and touch

Every gesture has a matching sound and haptic, defined together in `Feel.kt`.

- **Sounds** are short generated bells and bowls (`tools/gen_sounds.py` renders them into `res/raw`, about 110 KB
  in all). Writing a thought is a low pluck; done is two rising glass notes; set aside is two falling ones;
  holding opens a bowl.
- **Dials click.** The ruler (timer minutes, and the first-run days) is a camera-dial detent: a bright "tk" with a
  short pitched body, climbing a two-octave pentatonic scale as you slide, so a run of clicks still sounds like a
  tune. The weight dots are duller "tocks", lower for heavier thoughts. The dials in settings click the same way.
- **Timer ends** on the page: a three-note bell and two slow pulses. With the page closed: a quiet notification
  (task text hidden on the lock screen). The morning page opens with a slow arpeggio.
- Sounds ride the *sonification* stream: your music keeps playing, and the phone's silent mode silences the app.
  Haptics follow the system's touch-feedback setting.

## Nudges

Random, direct check-ins through the day — the conscience, not the coach: "Procrastinating?", "Still haven't
started “…”?", "Nothing on today's list. What is one step?" (`Nudges.kt`, pure and tested).

- You choose how many (2 to 8 a day) and from when to when (default 09:00 to 21:00).
- Times are one per equal slice of the window, jittered inside it, and seeded by the date: spread out but never
  on a rhythm, and re-arming after a reboot or a settings change gives the same day.
- Only while something is open (or the list is empty). A day with everything done is left alone. Never while the
  page is open, never outside your window.
- One alarm at a time, inexact (no special permission). The lock screen says "A quick check-in", never the line,
  since lines can name your tasks.
- "try one" in settings sends one now.

## Insights and blocking

Tap the middle glyph in the dock (Back also returns to today).

- **Screen time**: today's total and the last seven days, then your top apps. Swipe an app **right** if it helps
  you (useful) or **left** if it steals your time (distracting). A *useful* label comes off with a tap; a
  *distracting* one needs a **ten-second hold**, because taking that off is the one thing here that makes an app
  easier to open.
- **Block now**: hold the line, then slide sideways for how long (15 minutes to 8 hours), the same gesture as a
  task's timer. A block can be made longer but never shorter.
- **Automatic**: distracting apps are also covered for as long as any task timer is running.
- **The pause screen**: opening a covered app puts a quiet one-liner over it ("Take a few deep breaths to check if
  you need to use Instagram."). The only way in is to press and hold anywhere on it for 30 seconds in one go;
  lifting your finger starts the count again, and letting go early earns nothing. That earns 10 minutes in that
  app, then the pause screen returns. "leave" backs out of the app and goes home. Phone, settings and the
  installer are never covered.

**Light enough to leave on.** The accessibility service does nothing until an app opens, and then very little:

- It subscribes to one event, a window changing, and never reads the screen. No wake locks, no foreground service.
  With nothing to cover it sleeps until the next app opens.
- The safety net that asks the system what is in front (for window changes Android never announces) is not a clock
  that always runs. It starts only while an app is flagged **and** a block or a task timer is running, only with the
  screen on, and only with usage access. Starting a block or a timer, or flagging an app, starts it at once; the
  first tick that finds nothing left to enforce, or the screen going off, ends it. With none of that, it does not
  poll at all.
- For any app you have not flagged, which is nearly all of them, it stops at one set lookup: it does not read your
  list, parse anything or schedule a recheck. For a flagged app your saved list is parsed only if it has changed
  since the last look.
- Whether a package is a keyboard is asked of Android once, not on every window.
- The sounds are loaded only while the page or a pause screen is up. With the page closed and only the service
  alive, nothing of Still's sound or screens is held in memory. The pause screen itself exists only while it is
  showing.

It needs four switches, all on the insights page, each opening the right system screen:

| Switch | Why |
| --- | --- |
| Usage access | To read how long each app was in front. Only for the screen-time numbers. |
| Display over other apps | So the pause screen can sit on top of an app. |
| Accessibility | To learn which app just opened. Still listens to window changes only and cannot read the screen (`canRetrieveWindowContent` is off). |
| Device admin | Only so Still can't be uninstalled in one tap while it is blocking. Switch it off in settings to uninstall. |

If you installed the APK by hand, Android 13+ may grey out Accessibility: open App info, the ⋮ menu, then
*Allow restricted settings*.

## Habits

Tap the first glyph in the dock (Back also returns to today).

- **Build**: something to do every day. Swipe it **right** when it is done; the streak counts days in a row. Today
  is not over until it ends, so the streak waits, dimmed, on yesterday's count and only falls to zero after a
  whole missed day.
- **Quit**: something to stay away from. It grows by itself every day since you made it; swipe it **left** the day
  you slip. That day reads "slipped", and the next one is day one again.

Tap a marked habit to take today's mark back. Hold one to delete it. **A habit's kind can never be changed**:
to switch, delete it and start a new one (its streak goes with it). Each habit shows its last seven days, a
quiet word at the milestones (a week, a month, a year), and its best run once it has been beaten. Habits are kept
apart from today's list, so the midnight wipe never touches them. Days are stored as calendar days, not
timestamps, so a streak can't be bent by the time of day or a change of time zone (`Habits.kt`, pure and tested).

## The dock

Three glyphs, bottom right, always there and never in the way: habits, insights, today — today last, on the edge,
because everything else is a step away from it. No labels, no bar, no background; the page you are on is the only
one drawn in colour. Swipe up on the dock for settings.

It replaced a set of swipes, for two reasons: a page you cannot find is a page that does not exist, and closing a
page under a moving finger dropped the release onto the page underneath, which read it as a tap on empty space and
opened the keyboard.

## Settings

Swipe up on the dock, or on the empty space at the bottom of the page. Theme (system, light, dark), sound, haptics, nudges and
their window, change goal. Tap a value, or slide across it like a dial.

Notification permission is asked in context: the first time a timer starts, or when nudges are switched on or
tried in settings. Declined is fine — timers still run on the page.

## Privacy

No account, no analytics, no network permission at all. Your list lives in this app's private storage on your
phone, and nothing else reads it. Notifications hide the text on the lock screen.

Screen time is read from Android's own usage stats and shown on the page; it is never stored or sent anywhere. The
accessibility service sees only which app is in front, nothing on its screen.

## Build from source

Needs a JDK 17 and the Android SDK (compile SDK 35). Nothing else — there is no Gradle wrapper to download.

```bash
# once: point the build at your SDK
echo "sdk.dir=$ANDROID_HOME" > local.properties

gradle :app:testDebugUnitTest :app:assembleDebug     # tests + a debug APK
gradle :app:assembleRelease :app:bundleRelease       # signed release APK + Play bundle
```

Without a release key the release build falls back to the debug key, so it always builds. See
[docs/SIGNING.md](docs/SIGNING.md) for the permanent key and the four repository secrets CI expects.

A push to `main` runs the tests, builds the debug APK, the release APK and the release bundle, and publishes a
release tagged `v<version>-b<run>` with the APK and the `.aab` attached.

## Tests

Pure Kotlin, on the JVM, no device:

```bash
gradle :app:testDebugUnitTest
```

They cover the parts that would hurt if they broke: the JSON codec for the list (`Thoughts.encode`/`decode`),
timers, habit streaks and their codec, the goal journey, the scale the dials climb, the nudge schedule and wording, and the blocking rules
(when an app is covered, how the 30-second hold earns 10 minutes) and the screen-time maths.

## Store assets

`store/` holds the Play listing graphics: the 512×512 icon and the 1024×500 feature graphic. Screenshots for the
listing go in `docs/screenshots/`.

## License

MIT — see [LICENSE](LICENSE). © 2026 Harshit Nimje.
