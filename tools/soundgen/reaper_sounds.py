"""Synthesizes the Void Reaper's sounds. Needs numpy and soundfile. Run from the repository root.

Only the reaper_* files are written, so running this cannot disturb any other weapon's sounds.
"""
import numpy as np
import soundfile

RATE = 44100
OUT = "src/main/resources/assets/hypercrown/sounds/"


def swept(rng, samples, centre, width):
    """Noise pushed through a band that moves: {centre} gives the band's middle in Hz at each sample."""
    window, hop = 1024, 256
    signal = np.zeros(samples + window)
    hann = np.hanning(window)
    freq = np.maximum(np.fft.rfftfreq(window, 1 / RATE), 1)
    for start in range(0, samples, hop):
        spectrum = np.fft.rfft(rng.normal(size=window) * hann)
        spectrum *= np.exp(-(np.log(freq / centre[start]) / width) ** 2)
        signal[start:start + window] += np.fft.irfft(spectrum, window) * hann
    return signal[:samples]


def normalized(signal, peak):
    return signal / np.max(np.abs(signal)) * peak


def bell(t, middle, width):
    return np.exp(-((t - middle) / width) ** 2)


def faded(mix):
    mix[-1500:] *= np.linspace(1, 0, 1500)
    return mix


def ring(t, pitches, decay):
    """Inharmonic partials, as a long blade rings."""
    return sum(np.sin(2 * np.pi * p * t) / (i + 1) for i, p in enumerate(pitches)) * np.exp(-t * decay)


def swing():
    """The plain scythe: a long blade cutting air, its pitch rising to the middle of the arc and falling, with a faint ring."""
    samples = int(RATE * 0.62)
    rng = np.random.default_rng(71)
    t = np.arange(samples) / RATE
    arc = bell(t, 0.17, 0.11)
    whoosh = normalized(swept(rng, samples, 320 + 1900 * arc, 0.7), 1) * bell(t, 0.17, 0.13)
    body = normalized(swept(rng, samples, 110 + 240 * arc, 0.6), 1) * bell(t, 0.16, 0.12)
    edge = ring(np.maximum(t - 0.13, 0), (1320, 1967, 2831), 13) * (t > 0.13) * np.minimum(1, np.maximum(t - 0.13, 0) / 0.01)
    return faded(normalized(whoosh + 0.7 * body + 0.07 * edge, 0.75))


def rift():
    """The sharpened scythe: the same arc, hollowed out, as space tears along it and the tear sings on after."""
    samples = int(RATE * 1.25)
    rng = np.random.default_rng(1949)
    t = np.arange(samples) / RATE
    arc = bell(t, 0.15, 0.1)
    whoosh = normalized(swept(rng, samples, 240 + 2400 * arc, 0.55), 1) * bell(t, 0.15, 0.13)
    # The tear: bursts of noise that come apart as it goes.
    gate = (np.sin(2 * np.pi * (60 * t + 35 * t * t)) > 0.2) * np.exp(-t * 7) * np.minimum(1, t / 0.06)
    tear = normalized(swept(rng, samples, 1500 + 900 * np.exp(-t * 5), 0.9), 1) * gate
    # A deep drop under it, and a high glassy tone sliding down as the rift flies off.
    drop = np.sin(2 * np.pi * (46 * t + 75 * (1 - np.exp(-t * 11)) / 11)) * np.exp(-t * 5) * np.minimum(1, t / 0.03)
    phase = 2 * np.pi * (1500 * t - 480 * t * t)
    glass = (np.sin(phase) + 0.5 * np.sin(1.503 * phase)) * np.minimum(1, t / 0.05) * np.exp(-t * 4.2)
    return faded(normalized(whoosh + 0.65 * tear + 0.8 * drop + 0.09 * glass, 0.9))


def blink():
    """Stepping through: everything sucks backward for an instant, then the world snaps shut behind you."""
    samples = int(RATE * 0.8)
    rng = np.random.default_rng(404)
    t = np.arange(samples) / RATE
    snap_at = 0.11
    rush = normalized(swept(rng, samples, 500 + 4200 * np.minimum(1, t / snap_at) ** 2, 0.6), 1) * (t / snap_at) ** 2 * (t < snap_at)
    after = np.maximum(t - snap_at, 0)
    on = t >= snap_at
    crack = normalized(swept(rng, samples, 3200 * np.ones(samples), 1.2), 1) * np.exp(-after * 60) * on
    thump = np.sin(2 * np.pi * (38 * after + 95 * (1 - np.exp(-after * 16)) / 16)) * np.exp(-after * 8) * on
    phase = 2 * np.pi * (880 * after - 400 * after * after)
    tail = (np.sin(phase) + 0.6 * np.sin(1.498 * phase)) * np.exp(-after * 6.5) * on
    return faded(normalized(0.8 * rush + 0.9 * crack + thump + 0.14 * tail, 0.9))


for name, sound in (("reaper_swing", swing), ("reaper_rift", rift), ("reaper_blink", blink)):
    soundfile.write(OUT + name + ".ogg", sound(), RATE, format="OGG", subtype="VORBIS")
