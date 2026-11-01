"""Synthesizes the Event Horizon missile's sounds. Needs numpy and soundfile. Run from the repository root."""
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


def flight():
    """A three second loop: the roar of the motor, a hiss of air over the hull, and a slow flutter."""
    samples = RATE * 3
    rng = np.random.default_rng(148)
    t = np.arange(samples) / RATE
    roar = shaped_noise(rng, samples, lambda f: 1 / f ** 0.9 * (1 - np.exp(-f / 40)))
    crackle = shaped_noise(rng, samples, lambda f: band(f, 420, 0.7))
    hiss = shaped_noise(rng, samples, lambda f: band(f, 3200, 0.8))
    # Whole cycles per loop, so the flutter and the eerie drone close the loop too.
    flutter = 1 + 0.18 * np.sin(2 * np.pi * 11 / 3 * t) + 0.1 * np.sin(2 * np.pi * 29 / 3 * t)
    drone = sum(np.sin(2 * np.pi * (h * 165 / 3) * t) / h for h in (1, 2, 3))
    mix = normalized(roar, 1) * flutter + 0.45 * normalized(crackle, 1) * flutter + 0.22 * normalized(hiss, 1) + 0.1 * normalized(drone, 1)
    return normalized(mix, 0.8)


def launch():
    """The boom of the launch: a falling thump under a burst of noise that dies away."""
    samples = int(RATE * 2.2)
    rng = np.random.default_rng(1948)
    t = np.arange(samples) / RATE
    thump = np.sin(2 * np.pi * (34 * t + 45 * (1 - np.exp(-t * 14)) / 14)) * np.exp(-t * 5)
    blast = normalized(shaped_noise(rng, samples, lambda f: 1 / f ** 0.6), 1) * np.exp(-t * 3.2)
    crack = normalized(shaped_noise(rng, samples, lambda f: band(f, 2500, 1.0)), 1) * np.exp(-t * 28)
    swell = normalized(shaped_noise(rng, samples, lambda f: band(f, 700, 0.6)), 1) * t / 0.25 * np.exp(1 - t / 0.25)
    mix = normalized(thump + 0.8 * blast + 0.5 * crack + 0.35 * swell, 0.95)
    mix[-2000:] *= np.linspace(1, 0, 2000)
    return mix


for name, signal in (("missile_flight", flight()), ("missile_launch", launch())):
    soundfile.write(OUT + name + ".ogg", signal, RATE, format="OGG", subtype="VORBIS")
