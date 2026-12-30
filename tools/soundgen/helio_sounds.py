"""Synthesizes the Helioscope flare's sounds, which are meant to sound like a rocket engine. Needs numpy and soundfile.
Run from the repository root.

helio_charge: a loop of an engine spooling up, a deep rumble with a rising turbine whine in it; the game raises its pitch
    and volume as the flare charges, and holds it at full while the charge is held.
helio_ignite: the flare going off: a heavy thump and crack, then a tearing roar that falls away.
helio_roar: a loop of the flare's ray: the full-throated roar of an engine at full burn, crackling.
"""
import numpy as np
import soundfile

RATE = 44100
OUT = "src/main/resources/assets/hypercrown/sounds/"


def shaped_noise(rng, samples, gain):
    """Noise made in the frequency domain, which makes it periodic: it loops without a seam."""
    freq = np.fft.rfftfreq(samples, 1 / RATE)
    phase = np.exp(2j * np.pi * rng.random(freq.size))
    return np.fft.irfft(gain(np.maximum(freq, 1)) * phase, samples)


def band(f, centre, width):
    return np.exp(-(np.log(f / centre) / width) ** 2)


def normalized(signal, peak):
    return signal / np.max(np.abs(signal)) * peak


def rumble_gain(f):
    """The body of a rocket's roar: strongest low down, rolling off above a few hundred hertz but never quite gone."""
    return (1 - np.exp(-f / 25)) / f ** 0.55 * (band(f, 70, 1.2) + 0.55 * band(f, 400, 1.1) + 0.18 * band(f, 2500, 0.9))


def crackle(rng, samples, per_second, looped):
    """The rattle of a rocket's exhaust: sharp clicks, many of them, at random strengths."""
    out = np.zeros(samples)
    for _ in range(int(per_second * samples / RATE)):
        at = rng.integers(samples)
        length = int(RATE * rng.uniform(0.002, 0.008))
        click = np.exp(-np.linspace(0, 6, length)) * rng.uniform(0.2, 1) * rng.choice((-1, 1))
        idx = at + np.arange(length)
        if looped: idx %= samples
        else: idx = idx[idx < samples]; click = click[:idx.size]
        out[idx] += click
    return out


def charge():
    """Two seconds of an engine spooling up, looped: a rumble that throbs and a turbine whine over it."""
    loop = 2
    samples = RATE * loop
    rng = np.random.default_rng(3301)
    t = np.arange(samples) / RATE
    cycle = lambda n: 2 * np.pi * n / loop * t
    rumble = normalized(shaped_noise(rng, samples, rumble_gain), 1) * (1 + 0.25 * np.sin(cycle(9)))
    hiss = normalized(shaped_noise(rng, samples, lambda f: band(f, 3500, 0.7)), 1)
    # The whine: a few partials of a turbine, each a whole number of cycles a loop, wavering a little.
    whine = sum(np.sin(2 * np.pi * round(f * loop) / loop * t + 0.004 * np.sin(cycle(3) + i)) / (i + 1)
                for i, f in enumerate((660, 990, 1320, 1985)))
    mix = 1.0 * rumble + 0.22 * hiss * (1 + 0.3 * np.sin(cycle(5))) + 0.16 * normalized(whine, 1)
    return normalized(mix, 0.85)


def ignite():
    """The flare going off: a thump and crack, then a tearing roar that falls away over two seconds."""
    length = 2.4
    samples = int(RATE * length)
    rng = np.random.default_rng(3302)
    t = np.arange(samples) / RATE
    # The thump: a falling low tone, hit hard.
    thump = np.sin(2 * np.pi * (55 * t + 60 * (1 - np.exp(-t * 18)) / 18)) * np.exp(-t * 7)
    crack = normalized(shaped_noise(rng, samples, lambda f: band(f, 1800, 1.3)), 1) * np.exp(-t * 30)
    roar = normalized(shaped_noise(rng, samples, rumble_gain), 1)
    roar *= (1 - np.exp(-t * 40)) * np.exp(-t * 1.3)
    tear = normalized(shaped_noise(rng, samples, lambda f: band(f, 900, 1.0)), 1) * np.exp(-t * 3.5) * (1 - np.exp(-t * 60))
    rattle = crackle(rng, samples, 900, False) * np.exp(-t * 2)
    mix = 1.0 * thump + 0.7 * crack + 0.9 * roar + 0.35 * tear + 0.3 * normalized(rattle, 1)
    fade = np.minimum(1, (length - t) / 0.3)
    return normalized(mix * fade, 0.95)


def roar():
    """Three seconds of an engine at full burn, looped: a deep roar, a tearing mid, a hiss and the crackle."""
    loop = 3
    samples = RATE * loop
    rng = np.random.default_rng(3303)
    t = np.arange(samples) / RATE
    cycle = lambda n: 2 * np.pi * n / loop * t
    body = normalized(shaped_noise(rng, samples, rumble_gain), 1) * (1 + 0.12 * np.sin(cycle(11)) + 0.08 * np.sin(cycle(17) + 1))
    tear = normalized(shaped_noise(rng, samples, lambda f: band(f, 800, 0.9)), 1) * (1 + 0.3 * np.sin(cycle(7) + 0.5))
    hiss = normalized(shaped_noise(rng, samples, lambda f: band(f, 5000, 0.6)), 1)
    rattle = normalized(crackle(rng, samples, 1400, True), 1)
    mix = 1.0 * body + 0.4 * tear + 0.15 * hiss + 0.28 * rattle
    return normalized(mix, 0.9)


for name, sound in (("helio_charge", charge), ("helio_ignite", ignite), ("helio_roar", roar)):
    soundfile.write(OUT + name + ".ogg", sound(), RATE, format="OGG", subtype="VORBIS")
