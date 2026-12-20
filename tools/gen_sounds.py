#!/usr/bin/env python3
"""
Renders every sound Still plays into app/src/main/res/raw/*.ogg.

Nothing here is sampled: each cue is a few sine partials under a soft envelope, with a faint echo for room.
Edit the numbers, run `python3 tools/gen_sounds.py`, rebuild. Needs numpy, and ffmpeg (libvorbis) on PATH.

Why generated: the app has no dependencies and no network, so there is no sample pack to license and the
whole set weighs about 110 KB as Vorbis (1.3 MB as WAV).
"""
import os, subprocess, tempfile, wave
import numpy as np

SR = 22050
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def t_axis(dur):
    return np.arange(int(SR * dur)) / SR


def tone(freq, dur, attack=0.01, tau=0.3, partials=((1, 1.0, 1.0),), detune=0.0):
    """Sum of partials. Each is (ratio, amplitude, decay multiplier); decay is exp(-t / (tau * mult))."""
    t = t_axis(dur)
    y = np.zeros_like(t)
    for ratio, amp, dm in partials:
        env = np.exp(-t / (tau * dm))
        y += amp * env * np.sin(2 * np.pi * freq * ratio * t)
        if detune:
            y += 0.6 * amp * env * np.sin(2 * np.pi * freq * ratio * (1 + detune) * t)
    a = max(1, int(SR * attack))
    ramp = 0.5 - 0.5 * np.cos(np.linspace(0, np.pi, a))
    y[:a] *= ramp
    return y


def place(total, pieces):
    """Mix (start_seconds, signal, gain) pieces into one buffer."""
    out = np.zeros(int(SR * total))
    for start, sig, gain in pieces:
        i = int(SR * start)
        n = min(len(sig), len(out) - i)
        if n > 0:
            out[i:i + n] += gain * sig[:n]
    return out


def echo(y, delay=0.3, feedback=0.35, mix=0.35, damp=0.45, tail=1.2):
    """Feedback delay with a one-pole low-pass in the loop, so every repeat is softer and rounder."""
    d = int(SR * delay)
    y = np.concatenate([y, np.zeros(int(SR * tail))])
    wet = np.zeros_like(y)
    lp = 0.0
    for i in range(d, len(y)):
        x = y[i - d] + wet[i - d] * feedback
        lp = lp + damp * (x - lp)
        wet[i] = lp
    return y + mix * wet


def finish(y, peak=0.7):
    """Trim silence, fade the last 30 ms so there is never a click, normalise to a modest peak."""
    y = y.copy()
    env = np.abs(y)
    keep = np.nonzero(env > 0.0006 * env.max())[0]
    y = y[: keep[-1] + 1]
    f = min(len(y), int(SR * 0.03))
    y[-f:] *= np.linspace(1, 0, f)
    y = y - y.mean()
    return y / np.abs(y).max() * peak


def save(name, y):
    y = finish(y)
    out = os.path.join(OUT, f"{name}.ogg")
    with tempfile.TemporaryDirectory() as tmp:
        wav = os.path.join(tmp, f"{name}.wav")
        with wave.open(wav, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((y * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "4", out], check=True)
    print(f"{name:14s} {len(y)/SR:4.2f}s  {os.path.getsize(out)/1024:5.1f} KB")


SOFT = ((1, 1.0, 1.0), (2, 0.22, 0.6), (3, 0.06, 0.4))                      # a rounded pluck
BELL = ((1, 1.0, 1.0), (2.4, 0.18, 0.55), (4.1, 0.06, 0.3))                 # glass, not church
BOWL = ((1, 1.0, 1.0), (2.0, 0.45, 0.8), (2.76, 0.22, 0.6), (5.4, 0.06, 0.3))  # singing bowl

os.makedirs(OUT, exist_ok=True)

# ruler step and small selections: pitched up and down at play time (SoundPool rate), so one file is enough
save("still_tick", tone(523.25, 0.22, attack=0.003, tau=0.045, partials=((1, 1.0, 1.0), (2, 0.15, 0.5))))

# a thought written: low, round, one note
save("still_pluck", echo(tone(392.0, 1.1, attack=0.008, tau=0.26, partials=SOFT), delay=0.27, feedback=0.3, mix=0.25))

# tapping a thought forward: a breath of a note
save("still_focus", tone(440.0, 0.5, attack=0.006, tau=0.09, partials=SOFT))

# released / done: two rising glass notes with air around them (C5, G5, a faint E6)
save("still_release", echo(place(2.6, [
    (0.00, tone(523.25, 2.0, 0.01, 0.55, BELL), 1.0),
    (0.11, tone(783.99, 2.0, 0.01, 0.60, BELL), 0.8),
    (0.26, tone(1318.5, 1.6, 0.01, 0.40, BELL), 0.28),
]), delay=0.31, feedback=0.38, mix=0.4))

# set aside for later: two slow, falling notes
save("still_aside", echo(place(1.6, [
    (0.00, tone(329.63, 1.2, 0.05, 0.30, SOFT), 1.0),
    (0.20, tone(261.63, 1.2, 0.06, 0.34, SOFT), 0.8),
]), delay=0.33, feedback=0.3, mix=0.25))

# hold begins: a bowl, with two slightly detuned copies so it shimmers
save("still_hold", echo(tone(261.63, 1.5, attack=0.04, tau=0.45, partials=BOWL, detune=0.003),
                        delay=0.35, feedback=0.3, mix=0.3))

# timer set / goal set / begin: two soft rising notes (A4, E5)
save("still_confirm", echo(place(1.8, [
    (0.00, tone(440.0, 1.3, 0.012, 0.34, SOFT), 1.0),
    (0.15, tone(659.25, 1.3, 0.012, 0.38, SOFT), 0.8),
]), delay=0.30, feedback=0.33, mix=0.32))

# timer finished: three descending bell notes, spaced like someone walking over to tell you
save("still_bell", echo(place(4.4, [
    (0.00, tone(783.99, 2.4, 0.01, 0.9, BELL), 1.0),
    (0.50, tone(659.25, 2.4, 0.01, 0.9, BELL), 0.9),
    (1.00, tone(523.25, 2.6, 0.01, 1.0, BELL), 0.9),
    (1.00, tone(261.63, 2.6, 0.04, 1.2, SOFT), 0.35),
]), delay=0.4, feedback=0.4, mix=0.4, tail=1.5))

# morning page: a slow rising arpeggio (C4 E4 G4 B4 C5), like light coming in
save("still_morning", echo(place(5.0, [
    (0.00, tone(261.63, 3.0, 0.12, 0.9, SOFT), 0.8),
    (0.30, tone(329.63, 3.0, 0.12, 0.9, SOFT), 0.8),
    (0.60, tone(392.00, 3.0, 0.12, 0.9, SOFT), 0.8),
    (0.90, tone(493.88, 3.0, 0.12, 0.9, SOFT), 0.7),
    (1.25, tone(523.25, 3.0, 0.14, 1.0, BELL), 0.6),
]), delay=0.45, feedback=0.42, mix=0.45, tail=1.8))

# nudge: a low bowl that swells in; asks, never shouts (reserved for the focus-mode update)
save("still_nudge", echo(tone(220.0, 2.4, attack=0.25, tau=0.8, partials=BOWL, detune=0.002),
                         delay=0.5, feedback=0.35, mix=0.3))
