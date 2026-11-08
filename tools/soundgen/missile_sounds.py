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


def beep():
    """The lock warning: one short, hard tone. The game speeds and raises it as the missile closes."""
    samples = int(RATE * 0.14)
    t = np.arange(samples) / RATE
    tone = np.sin(2 * np.pi * 1760 * t) + 0.35 * np.sin(2 * np.pi * 3520 * t)
    envelope = np.minimum(1, t / 0.004) * np.exp(-t * 14)
    mix = normalized(tone * envelope, 0.7)
    mix[-200:] *= np.linspace(1, 0, 200)
    return mix


def impact():
    """The missile's detonation: a sharp crack, a deep falling boom, a wall of noise and a rumble that trails off."""
    samples = int(RATE * 3.4)
    rng = np.random.default_rng(2448)
    t = np.arange(samples) / RATE
    crack = normalized(shaped_noise(rng, samples, lambda f: band(f, 3000, 1.2)), 1) * np.exp(-t * 45)
    boom = np.sin(2 * np.pi * (28 * t + 70 * (1 - np.exp(-t * 9)) / 9)) * np.exp(-t * 2.6)
    blast = normalized(shaped_noise(rng, samples, lambda f: 1 / f ** 0.7 * band(f, 240, 2.0)), 1) * np.exp(-t * 2.2)
    rumble = normalized(shaped_noise(rng, samples, lambda f: band(f, 70, 0.8)), 1) * np.minimum(1, t / 0.2) * np.exp(-t * 1.1)
    debris = normalized(shaped_noise(rng, samples, lambda f: band(f, 1400, 1.0)), 1) * np.exp(-t * 2.0) * (0.6 + 0.4 * np.sin(2 * np.pi * 9 * t))
    mix = normalized(1.0 * crack + 1.1 * boom + 0.9 * blast + 0.7 * rumble + 0.25 * debris, 0.98)
    mix[-3000:] *= np.linspace(1, 0, 3000)
    return mix


def star_charge():
    """Two seconds of something coming down from orbit: a climbing whine and a swelling roar, cut off by the impact."""
    samples = RATE * 2
    rng = np.random.default_rng(3148)
    t = np.arange(samples) / RATE
    rise = (t / 2) ** 2
    phase = 2 * np.pi * np.cumsum(180 + 1500 * rise) / RATE
    whine = (np.sin(phase) + 0.5 * np.sin(phase * 1.5) + 0.3 * np.sin(phase * 2.01)) * (0.2 + 0.8 * rise)
    roar = normalized(shaped_noise(rng, samples, lambda f: 1 / f ** 0.8), 1) * (0.1 + 0.9 * rise ** 1.5)
    shimmer = normalized(shaped_noise(rng, samples, lambda f: band(f, 5000, 0.6)), 1) * (0.5 + 0.5 * np.sin(2 * np.pi * (8 * t + 10 * t ** 2))) * rise
    mix = normalized(0.55 * normalized(whine, 1) + 0.9 * roar + 0.2 * shimmer, 0.9)
    mix[:400] *= np.linspace(0, 1, 400)
    mix[-300:] *= np.linspace(1, 0, 300)
    return mix


def star_impact():
    """A star hitting the ground: the crack of its arrival, a boom you feel, and the long roll of the shockwave going away."""
    samples = int(RATE * 4.5)
    rng = np.random.default_rng(4148)
    t = np.arange(samples) / RATE
    crack = normalized(shaped_noise(rng, samples, lambda f: band(f, 2600, 1.4)), 1) * np.exp(-t * 30)
    boom = np.sin(2 * np.pi * (24 * t + 90 * (1 - np.exp(-t * 7)) / 7)) * np.exp(-t * 1.8)
    blast = normalized(shaped_noise(rng, samples, lambda f: 1 / f ** 0.8), 1) * np.exp(-t * 1.9)
    roll = normalized(shaped_noise(rng, samples, lambda f: band(f, 60, 0.9)), 1) * np.minimum(1, t / 0.35) * np.exp(-t * 0.8)
    ring = sum(np.sin(2 * np.pi * h * 330 * t) / h for h in (1, 2.4, 3.1)) * np.exp(-t * 3.5)
    mix = normalized(0.9 * crack + 1.2 * boom + 0.8 * blast + 0.8 * roll + 0.08 * ring, 0.98)
    mix[-4000:] *= np.linspace(1, 0, 4000)
    return mix


for name, signal in (("missile_flight", flight()), ("missile_launch", launch()), ("missile_beep", beep()), ("missile_impact", impact()),
                     ("star_charge", star_charge()), ("star_impact", star_impact())):
    soundfile.write(OUT + name + ".ogg", signal, RATE, format="OGG", subtype="VORBIS")
