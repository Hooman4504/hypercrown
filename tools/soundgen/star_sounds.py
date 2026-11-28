"""Synthesizes Shooting Star's flight loop. Needs numpy and soundfile. Run from the repository root.

(The star's charge and impact are in missile_sounds.py; this is kept apart so remaking it leaves those files alone.)
"""
import numpy as np
import soundfile

RATE = 44100
OUT = "src/main/resources/assets/hypercrown/sounds/"
LOOP = 4  # seconds


def shaped_noise(rng, samples, gain):
    """Noise made in the frequency domain, which makes it periodic: it loops without a seam."""
    freq = np.fft.rfftfreq(samples, 1 / RATE)
    phase = np.exp(2j * np.pi * rng.random(freq.size))
    return np.fft.irfft(gain(np.maximum(freq, 1)) * phase, samples)


def band(f, centre, width):
    return np.exp(-(np.log(f / centre) / width) ** 2)


def normalized(signal, peak):
    return signal / np.max(np.abs(signal)) * peak


def star_flight():
    """Four seconds of flying as a star: wind rushing past, a low roar of air, and a faint glitter of starlight.

    Everything in it repeats a whole number of times a loop, so it loops without a seam; the game raises its volume and
    pitch with the flier's speed.
    """
    samples = RATE * LOOP
    rng = np.random.default_rng(5148)
    t = np.arange(samples) / RATE
    cycle = lambda n: 2 * np.pi * n / LOOP * t  # n whole cycles a loop
    # The wind: a broad rush, swelling and easing as gusts would.
    wind = normalized(shaped_noise(rng, samples, lambda f: band(f, 1100, 0.85)), 1)
    gusts = 1 + 0.22 * np.sin(cycle(3)) + 0.12 * np.sin(cycle(7) + 1.3)
    # The roar under it: the air a fast body pushes aside.
    roar = normalized(shaped_noise(rng, samples, lambda f: 1 / f ** 0.9 * (1 - np.exp(-f / 50)) * band(f, 180, 1.4)), 1)
    roar *= 1 + 0.15 * np.sin(cycle(5) + 0.4)
    # Starlight: a soft high shimmer that twinkles, and a few chime partials (an E major chord) drifting in and out.
    shimmer = normalized(shaped_noise(rng, samples, lambda f: band(f, 6500, 0.5)), 1)
    twinkle = np.zeros(samples)
    for _ in range(26):
        at = rng.integers(samples)
        length = int(RATE * rng.uniform(0.05, 0.18))
        burst = np.sin(np.linspace(0, np.pi, length)) ** 2 * rng.uniform(0.4, 1)
        idx = (at + np.arange(length)) % samples  # wrapped, so a twinkle across the seam is whole
        twinkle[idx] += burst
    chime = sum(np.sin(2 * np.pi * round(f * LOOP) / LOOP * t) * (0.5 + 0.5 * np.sin(cycle(n) + p)) / (i + 1)
                for i, (f, n, p) in enumerate(((1318.5, 1, 0.0), (1661.2, 2, 2.1), (1975.5, 3, 4.0), (2637.0, 1, 1.0))))
    mix = (1.0 * wind * gusts + 0.75 * roar + 0.18 * shimmer * (0.3 + twinkle)
           + 0.05 * normalized(chime, 1))
    return normalized(mix, 0.8)


soundfile.write(OUT + "star_flight.ogg", star_flight(), RATE, format="OGG", subtype="VORBIS")
