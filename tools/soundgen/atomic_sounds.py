"""Synthesizes ATOMIC's sounds (the Apocalyptic Ruby's ultimate). Needs numpy and soundfile. Run from the repository root.

atomic_charge: five seconds winding up, a chord climbing over a pulse that quickens, and cut dead at the end.
atomic_blast: the crack, a very deep boom, and twelve seconds of rumble rolling away.
"""
import numpy as np
import soundfile

RATE = 44100
OUT = "src/main/resources/assets/hypercrown/sounds/"


def normalized(signal, peak=1.0):
    return signal / np.max(np.abs(signal)) * peak


def band_noise(rng, samples, centre, width):
    """Noise in a band about {centre} (an array, so it can move), {width} octaves wide."""
    block, out = 4096, np.zeros(samples + 8192)
    window = np.hanning(block)
    freq = np.fft.rfftfreq(block, 1 / RATE)
    for start in range(0, samples, block // 2):
        c = centre[min(samples - 1, start + block // 2)]
        gain = np.exp(-(np.log(np.maximum(freq, 1) / c) / width) ** 2)
        out[start:start + block] += np.fft.irfft(gain * np.exp(2j * np.pi * rng.random(freq.size)), block) * window
    return out[:samples]


def tone(freq):
    """A sine whose frequency follows an array."""
    return np.sin(2 * np.pi * np.cumsum(freq) / RATE)


def charge():
    samples = int(RATE * 5.0)
    t = np.arange(samples) / RATE
    u = t / 5.0
    rng = np.random.default_rng(1618)
    climb = 2 ** (u ** 1.6 * 1.6)
    # A low, open chord (root, fifth, octave, and the uneasy second above it), each voice two strings a little apart.
    chord = np.zeros(samples)
    for freq, level in ((55, 1.0), (82.5, 0.7), (110, 0.6), (123.5, 0.35), (220, 0.25)):
        chord += level * (tone(freq * climb) + tone(freq * climb * 1.006))
    chord = np.tanh(normalized(chord) * (1 + 2.5 * u))
    # The pulse, quickening from three beats a second to fourteen.
    beat = 0.5 + 0.5 * np.cos(2 * np.pi * np.cumsum(3 + 11 * u ** 2) / RATE)
    rush = normalized(band_noise(rng, samples, 300 * 2 ** (u * 4), 0.6))
    whine = tone(440 * 2 ** (u ** 1.4 * 2.2)) * 0.5 + tone(443 * 2 ** (u ** 1.4 * 2.2)) * 0.5
    sub = tone(np.full(samples, 38.0) + 14 * u)
    mix = chord * (0.45 + 0.55 * beat) * (0.25 + 0.75 * u) + 0.6 * rush * u ** 1.5 * (0.5 + 0.5 * beat) + 0.22 * whine * u ** 2 + 0.8 * sub * (0.3 + 0.7 * u)
    fade = np.minimum(1, t / 0.25) * np.clip((5.0 - t) / 0.03, 0, 1)
    return normalized(mix * fade, 0.92)


def blast():
    samples = int(RATE * 12.0)
    t = np.arange(samples) / RATE
    rng = np.random.default_rng(2718)
    crack = normalized(rng.standard_normal(samples)) * np.exp(-t * 28)
    # The boom falls from a thump to below hearing, and a second one, later and lower, answers it.
    boom = tone(24 + 95 * np.exp(-t * 5)) * np.exp(-t * 0.9)
    late = np.clip(t - 0.55, 0, None)
    second = tone(20 + 60 * np.exp(-late * 4)) * np.exp(-late * 0.8) * (t > 0.55) * np.minimum(1, late / 0.02)
    body = normalized(band_noise(rng, samples, 60 + 700 * np.exp(-t * 1.6), 1.1)) * np.exp(-t * 0.75)
    roll = np.interp(t, np.linspace(0, 12, 30), rng.uniform(0.35, 1.0, 30))
    rumble = normalized(band_noise(rng, samples, np.full(samples, 52.0), 0.7)) * roll * np.exp(-t * 0.28)
    ring = sum(tone(np.full(samples, f)) * a for f, a in ((110, 0.5), (164.8, 0.35), (220, 0.25))) * np.exp(-t * 0.6) * np.minimum(1, t / 0.6)
    mix = 0.8 * crack + 1.5 * boom + 0.9 * second + 1.3 * body + 0.9 * rumble + 0.16 * ring
    mix = np.tanh(mix * 1.4) * np.clip((12.0 - t) / 2.0, 0, 1)
    return normalized(mix, 0.97)


for name, signal in (("atomic_charge", charge()), ("atomic_blast", blast())):
    # In blocks: the encoder overruns its stack on a long signal handed over all at once.
    with soundfile.SoundFile(OUT + name + ".ogg", "w", RATE, 1, format="OGG", subtype="VORBIS") as out:
        for start in range(0, len(signal), 4096):
            out.write(signal[start:start + 4096])
    print("wrote", name, len(signal) / RATE)
