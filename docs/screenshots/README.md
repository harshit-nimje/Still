# Screenshots

The images the README uses, and the Play listing will. They are 1260 × 2800 phone shots, dark theme, taken on a
real device; the README scales them down, Play takes them as they are.

| File | Screen |
| --- | --- |
| `01-today.png` | Today: the list, a running timer, the goal line at 1/30, one task set aside. |
| `02-timer-dial.png` | Shaping a task: the minutes ruler and the weight dots. |
| `03-settings.png` | The settings sheet: look, feel, nudges and their window, goal. |
| `04-onboarding-goal.png` | First run: "What is your goal?" |
| `05-onboarding-days.png` | First run: "How long until achieved?" |

## Still wanted, for the Play listing

Play wants at least 2 phone shots; five are enough to ship. These would round it out:

| File | Screen |
| --- | --- |
| `06-writing.png` | Writing a thought, keyboard up, a half-typed line. |
| `07-morning.png` | The morning page: yesterday's leftovers with "from past you". |
| `08-checkin.png` | A check-in on the lock screen, text hidden as it is by default. |
| `09-today-light.png` | Today in the light theme, to show the theme switch. |

## How to take them

On the phone, with the release APK installed:

```bash
adb exec-out screencap -p > docs/screenshots/01-today.png
```

- Take the shot after the screen has settled: mid-animation frames look like a rendering bug, and a sheet caught
  while it is still fading lets the page show through.
- Keep one theme per group of shots, and clear notifications off the status bar where you can.
- `pngquant --quality=70-90 --strip *.png` or `optipng -o5` keeps each file well under a megabyte.

## Sizes

- Play: 16:9 or 9:16, shortest side at least 320 px, longest at most 3840 px. 1260 × 2800 is fine.
- README: shown at a fixed 240 px wide, so any phone resolution works.
