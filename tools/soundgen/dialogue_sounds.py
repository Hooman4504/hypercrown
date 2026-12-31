"""Synthesizes the click of a message appearing above the hotbar. Needs numpy and soundfile. Run from the repository root.

dialogue_click: a small switch pressed and let go, a soft tick and then a brighter one, over a low knock.
"""
import numpy as np
import soundfile

RATE = 44100
OUT = "src/main/resources/assets/hypercrown/sounds/"


def tick(t, at, tones, decay, noise, rng):
    """One contact at {at} seconds: a few short rings and a breath of noise."""
    s = np.maximum(t - at, 0)
    on = (t >= at) * np.clip(s / 0.0004, 0, 1)
    ring = sum(level * np.sin(2 * np.pi * freq * s + phase) for freq, level, phase in tones)
    return on * (ring * np.exp(-s * decay) + noise * rng.standard_normal(t.size) * np.exp(-s * decay * 2.2))


def click():
    t, rng = np.arange(int(RATE * 0.09)) / RATE, np.random.default_rng(5)
    press = tick(t, 0.002, [(1900, 0.6, 0), (3100, 0.35, 1)], 520, 0.25, rng)
    release = tick(t, 0.0135, [(2450, 0.7, 0.4), (3650, 0.55, 2), (5200, 0.2, 1)], 260, 0.35, rng)
    knock = tick(t, 0.0125, [(130, 0.5, 0), (240, 0.3, 0)], 95, 0, rng)
    signal = 0.4 * press + release + knock
    signal *= np.clip((0.09 - t) / 0.02, 0, 1)
    return signal / np.max(np.abs(signal)) * 0.7


if __name__ == "__main__":
    soundfile.write(OUT + "dialogue_click.ogg", click(), RATE, format="OGG", subtype="VORBIS")
