"""Synthesizes the sounds of a gem being given up at the shrine. Needs numpy and soundfile. Run from the repository root.

divine_gather: the seven part, a rising run of soft bells over an opening choir.
divine_hold: three seconds of letting go, a chord that climbs and tightens.
divine_crack: the gem cracks, glass over a small bell.
divine_drain: its power drawn out for 6.3 seconds, a rising unstable whine that stops dead.
divine_beat: one beat of a gem about to go off, played faster and higher.
divine_blast: it goes off, held in (1.6 s of strain); then up it goes, and a choir rings out as they are one again at 4.2 s.
"""
import numpy as np
import soundfile

RATE = 48000
OUT = "wintersmp/src/main/resources/assets/wintersmp/sounds/"
SCALE = [320 * r for r in (1, 9 / 8, 5 / 4, 3 / 2, 5 / 3, 2, 9 / 4)]


def time(seconds): return np.arange(int(RATE * seconds)) / RATE


def band(signal, low, high):
    freq = np.fft.rfftfreq(signal.size, 1 / RATE)
    keep = 1 / np.sqrt((1 + (low / np.maximum(freq, 1)) ** 4) * (1 + (freq / high) ** 4))
    return np.fft.irfft(np.fft.rfft(signal) * keep, signal.size)


def bell(t, at, pitch, decay, rng, bright=1.0):
    s = np.maximum(t - at, 0)
    tone = sum(level * np.sin(2 * np.pi * pitch * ratio * s + rng.uniform(0, 6.28)) * np.exp(-s * decay * fall)
               for ratio, level, fall in ((1, 1, 1), (2.01, 0.45 * bright, 1.6), (2.99, 0.28 * bright, 2.3), (5.41, 0.14 * bright, 3.6)))
    return (t >= at) * np.clip(s / 0.004, 0, 1) * tone


def choir(t, pitches, rng, glide=0.0):
    """Many slightly different voices on each note; glide in octaves over the whole length."""
    bend = 2 ** (glide * (t / t[-1]) ** 1.4)
    out = np.zeros_like(t)
    for pitch in pitches:
        for _ in range(6):
            slow = 1 + 0.003 * np.sin(2 * np.pi * rng.uniform(3, 5.5) * t + rng.uniform(0, 6.28))
            phase = 2 * np.pi * np.cumsum(pitch * (1 + rng.normal(0, 0.004)) * bend * slow) / RATE
            out += np.sin(phase) + 0.35 * np.sin(2 * phase + 1) + 0.18 * np.sin(3 * phase + 2) + 0.05 * np.sin(4 * phase)
    return out / np.max(np.abs(out))


def finish(t, signal, rng, wet, peak, room=1.2, fade=0.25):
    r = time(room)
    tail = band(rng.standard_normal(r.size) * np.exp(-r * 5 / room), 300, 5200)
    size = t.size + r.size
    echo = np.fft.irfft(np.fft.rfft(signal, size) * np.fft.rfft(tail, size), size)[:t.size]
    signal = signal / np.max(np.abs(signal)) + wet * echo / np.max(np.abs(echo))
    signal *= np.clip((t[-1] - t) / fade, 0, 1)
    return signal / np.max(np.abs(signal)) * peak


def swell(t, rise, peak, fall): return np.where(t < peak, np.clip((t - rise) / (peak - rise), 0, 1) ** 1.8, np.exp(-(t - peak) * fall))


def gather():
    t, rng = time(3.8), np.random.default_rng(7)
    s = 0.45 * choir(t, [160, 240, 320], rng) * swell(t, 0, 1.7, 1.5)
    for i, pitch in enumerate(SCALE):
        s += 0.42 * bell(t, 0.1 + i * 0.2, pitch * 2, 3.2, rng, 0.6)
    return finish(t, s, rng, 0.6, 0.6, fade=0.8)


def hold():
    t, rng = time(3.3), np.random.default_rng(12)
    s = choir(t, [160, 240, 320, 480], rng, 0.5) * np.clip(t / 0.5, 0, 1) * (0.35 + 0.65 * t / 3.3)
    air = band(rng.standard_normal(t.size), 900, 5000)
    s += 0.12 * air / np.std(air) * 0.4 * (t / 3.3) ** 2
    beat = 2 * np.pi * np.cumsum(3 + 3.2 * t) / RATE
    return finish(t, s * (0.8 + 0.2 * np.sin(beat)), rng, 0.4, 0.55, fade=0.15)


def crack():
    t, rng = time(1.3), np.random.default_rng(4)
    s = 0.7 * bell(t, 0.002, 640, 6, rng, 0.8)
    for _ in range(16):
        s += rng.uniform(0.1, 0.4) * bell(t, 0.002 + rng.exponential(0.028), rng.uniform(2600, 7600), rng.uniform(22, 60), rng, 0.3)
    snap = band(rng.standard_normal(t.size), 1500, 9000) * np.exp(-t * 90)
    s += 1.1 * snap / np.max(np.abs(snap)) + 0.6 * np.sin(2 * np.pi * 105 * t) * np.exp(-t * 20)
    return finish(t, s, rng, 0.35, 0.65, 0.8)


def drain():
    t, rng = time(6.3), np.random.default_rng(21)
    x = t / 6.3
    rise = np.cumsum(70 * 2 ** (3.1 * x ** 1.8)) / RATE
    wobble = 1 + 0.35 * x * np.sin(2 * np.pi * np.cumsum(5 + 22 * x ** 2) / RATE)
    whine = sum(level * np.sin(2 * np.pi * rise * ratio + rng.uniform(0, 6.28)) for ratio, level in ((1, 1), (1.012, 0.8), (2.01, 0.6), (3.03, 0.45), (5.02, 0.25), (6.98, 0.16)))
    s = np.tanh(whine * wobble * (0.5 + 1.3 * x)) * (0.12 + 0.88 * x ** 1.6)
    air = band(rng.standard_normal(t.size), 500, 6000)
    s += 0.35 * air / np.std(air) * 0.35 * x ** 2 * (0.7 + 0.3 * np.sin(2 * np.pi * np.cumsum(9 + 25 * x) / RATE))
    for _ in range(70):  # Sparks, thicker towards the end.
        at = 6.3 * rng.beta(3, 1.2)
        s += rng.uniform(0.1, 0.4) * (t >= at) * rng.choice([-1, 1]) * np.sin(2 * np.pi * rng.uniform(1800, 6000) * (t - at)) * np.exp(-np.maximum(t - at, 0) * 90)
    return finish(t, s * np.clip(t / 0.3, 0, 1), rng, 0.18, 0.72, 0.5, 0.012)


def beat():
    t, rng = time(0.9), np.random.default_rng(3)
    s = np.sin(2 * np.pi * np.cumsum(42 + 90 * np.exp(-t * 26)) / RATE) * np.exp(-t * 7)
    s += 0.35 * np.sin(2 * np.pi * np.cumsum(170 + 200 * np.exp(-t * 18)) / RATE) * np.exp(-t * 16)
    snap = band(rng.standard_normal(t.size), 300, 3000) * np.exp(-t * 60)
    return finish(t, np.tanh(2 * s) + 0.4 * snap / np.max(np.abs(snap)), rng, 0.25, 0.85, 0.6)


def blast():
    t, rng = time(8.5), np.random.default_rng(9)
    noise = rng.standard_normal(t.size)
    def norm(x): return x / np.max(np.abs(x))
    # Muffled, as if from behind a wall, and straining against it.
    boom = np.tanh(3 * np.sin(2 * np.pi * np.cumsum(34 + 95 * np.exp(-t * 9)) / RATE) * np.exp(-t * 2.3))
    held = t < 1.6
    push = norm(band(noise, 40, 420)) * held * (0.75 + 0.25 * np.sin(2 * np.pi * 11 * t)) * np.exp(-np.maximum(0.5 - t, 0))
    groan = np.sin(2 * np.pi * np.cumsum(60 * 2 ** (1.6 * np.clip(t / 1.6, 0, 1))) / RATE) * held * np.clip(t / 1.6, 0, 1)
    glass = np.zeros_like(t)
    for _ in range(80): glass += rng.uniform(0.05, 0.3) * bell(t, 0.003 + rng.exponential(0.12), rng.uniform(1800, 8200), rng.uniform(12, 40), rng, 0.3)
    s = 0.9 * boom + 0.65 * push + 0.35 * groan + 0.3 * norm(glass)
    # Then nothing in its way.
    u = np.maximum(t - 1.6, 0)
    on = (t >= 1.6) * np.clip(u / 0.004, 0, 1)
    s += on * np.tanh(3.5 * np.sin(2 * np.pi * np.cumsum(30 + 130 * np.exp(-u * 8)) / RATE)) * np.exp(-u * 1.7) * 1.1
    s += on * norm(band(noise, 200, 7000)) * np.exp(-u * 2.4) * 1.0
    s += 0.5 * choir(t, [160, 240, 320, 400, 480], rng) * swell(t, 1.6, 4.2, 0.8)
    for pitch, at in ((640, 4.2), (800, 4.23), (960, 4.26), (1280, 4.3)): s += 0.18 * bell(t, at, pitch, 1.5, rng, 0.5)
    return finish(t, np.tanh(s), rng, 0.3, 0.92, 1.8, 1.4)


if __name__ == "__main__":
    for make in (gather, hold, crack, drain, beat, blast):
        soundfile.write(OUT + f"divine_{make.__name__}.ogg", make(), RATE, format="OGG", subtype="VORBIS")
