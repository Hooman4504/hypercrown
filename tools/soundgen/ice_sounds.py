"""Synthesizes the Frost Topaz's ice sounds. Needs numpy and soundfile. Run from the repository root."""
import numpy as np
import soundfile

RATE = 44100
OUT = "src/main/resources/assets/hypercrown/sounds/"


def shaped_noise(rng, samples, gain):
    freq = np.fft.rfftfreq(samples, 1 / RATE)
    phase = np.exp(2j * np.pi * rng.random(freq.size))
    return np.fft.irfft(gain(np.maximum(freq, 1)) * phase, samples)


def band(f, centre, width):
    return np.exp(-(np.log(f / centre) / width) ** 2)


def normalized(signal, peak):
    return signal / np.max(np.abs(signal)) * peak


def ping(t, at, freq, decay, gain):
    """A small crystalline ring starting at {at}: a pure tone with a slightly sharp partial, dying away."""
    s = np.clip(t - at, 0, None)
    on = t >= at
    return on * gain * np.exp(-s * decay) * (np.sin(2 * np.pi * freq * s) + 0.4 * np.sin(2 * np.pi * freq * 2.76 * s))


def grow():
    """Ice forcing its way up: a run of sharp cracks speeding up, a creaking groan under them, and a cold ring at the end."""
    samples = int(RATE * 1.1)
    rng = np.random.default_rng(6148)
    t = np.arange(samples) / RATE
    cracks = np.zeros(samples)
    at = 0.0
    while at < 0.75:
        start = int(at * RATE)
        length = int(RATE * rng.uniform(0.004, 0.012))
        burst = rng.standard_normal(length) * np.exp(-np.arange(length) / (length / 4))
        cracks[start:start + length] += burst[:max(0, min(length, samples - start))] * rng.uniform(0.5, 1)
        at += rng.uniform(0.015, 0.06) * (1 - at)  # closer and closer together
    cracks = np.real(np.fft.irfft(np.fft.rfft(cracks) * band(np.maximum(np.fft.rfftfreq(samples, 1 / RATE), 1), 2800, 1.1), samples))
    groan_phase = 2 * np.pi * np.cumsum(70 + 50 * t) / RATE
    groan = (np.sin(groan_phase) + 0.5 * np.sin(groan_phase * 2.1)) * normalized(shaped_noise(rng, samples, lambda f: band(f, 300, 0.6)), 1)
    groan *= np.minimum(1, t / 0.1) * np.exp(-t * 2.2)
    ring = sum(ping(t, 0.7, f, 6, 0.3 / (i + 1)) for i, f in enumerate((2093, 2637, 3136)))
    mix = normalized(normalized(cracks, 1) + 0.45 * normalized(groan, 1) + 0.6 * ring, 0.9)
    mix[-2000:] *= np.linspace(1, 0, 2000)
    return mix


def shatter():
    """Ice breaking: a hard crack, a spray of glassy tinkles that scatter and fall away, and the hiss of the shards."""
    samples = int(RATE * 1.6)
    rng = np.random.default_rng(7148)
    t = np.arange(samples) / RATE
    crack = normalized(shaped_noise(rng, samples, lambda f: band(f, 3500, 1.3)), 1) * np.exp(-t * 40)
    thump = np.sin(2 * np.pi * (90 * t + 60 * (1 - np.exp(-t * 30)) / 30)) * np.exp(-t * 22)
    tinkles = np.zeros(samples)
    for _ in range(70):
        at = rng.exponential(0.18) + 0.01
        if at > 1.3:
            continue
        tinkles += ping(t, at, rng.uniform(2200, 7500), rng.uniform(25, 60), rng.uniform(0.2, 1) * np.exp(-at * 2.5))
    hiss = normalized(shaped_noise(rng, samples, lambda f: band(f, 6000, 0.7)), 1) * np.exp(-t * 6)
    mix = normalized(1.0 * crack + 0.7 * thump + 0.9 * normalized(tinkles, 1) + 0.3 * hiss, 0.95)
    mix[-3000:] *= np.linspace(1, 0, 3000)
    return mix


def chain():
    """A chain of ice links paying out (or coming back): a quick run of glassy clinks, link on link, and a cold swish."""
    samples = int(RATE * 0.6)
    rng = np.random.default_rng(8148)
    t = np.arange(samples) / RATE
    clinks = np.zeros(samples)
    at = 0.0
    while at < 0.45:
        click = normalized(shaped_noise(rng, samples, lambda f: band(f, 5000, 0.9)), 1) * (t >= at) * np.exp(-np.clip(t - at, 0, None) * 300)
        clinks += rng.uniform(0.5, 1) * (click + ping(t, at, rng.uniform(1900, 3600), rng.uniform(45, 80), 0.8))
        at += rng.uniform(0.022, 0.05)
    swish = normalized(shaped_noise(rng, samples, lambda f: band(f, 2500, 0.8)), 1) * np.sin(np.pi * np.clip(t / 0.5, 0, 1)) ** 2
    mix = normalized(normalized(clinks, 1) + 0.35 * swish, 0.9)
    mix[-1500:] *= np.linspace(1, 0, 1500)
    return mix


for name, signal in (("ice_grow", grow()), ("ice_shatter", shatter()), ("hook_chain", chain())):
    soundfile.write(OUT + name + ".ogg", signal, RATE, format="OGG", subtype="VORBIS")
