# Screenshots

The images the README uses, and the Play listing will. 1260 × 2800 phone shots on a real device: five in the dark
theme, three in the light one.

| File | Screen |
| --- | --- |
| `01-today.png` | Today: the goal line at 2/14, three tasks, one set aside, the dock. |
| `02-dial.png` | Shaping a task: the minutes ruler and the weight dots. |
| `03-settings.png` | The settings sheet: look, feel, nudges and their window, goal. |
| `04-habits.png` | Habits: 3 of 5 today, build and quit, streaks, a slip. |
| `05-insights.png` | Insights: screen time, the week, top apps, one flagged each way. |
| `06-today-light.png` | Today, light theme, a timer running. |
| `07-habits-light.png` | Habits, light theme. |
| `08-insights-light.png` | Insights, light theme. |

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
