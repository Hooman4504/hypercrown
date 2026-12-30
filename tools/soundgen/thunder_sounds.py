"""Synthesizes the sounds of the Thunder Diamond's moves. Needs numpy and soundfile. Run from the repository root.

thunder_dash: a crack, and the air tearing after it. thunder_zap: an afterimage's strike, a snap of electricity.
overdrive_on: a turbine catching, with a crack of thunder. overdrive_charge: three seconds of a railgun taking more than it
can hold, cut dead. overdrive_fire: the shot, a tearing roar that chokes and surges, and its thunder rolling away.
"""
import numpy as np
import soundfile

RATE = 44100
OUT = "src/main/resources/assets/hypercrown/sounds/"


def normalized(signal, peak=1.0):
    return signal / np.max(np.abs(signal)) * peak


def band_noise(rng, samples, centre, width):
    """Noise in a band about {centre} (an array, so it can move), {width} octaves wide."""
    block, out = 2048, np.zeros(samples + 4096)
    window = np.hanning(block)
    freq = np.fft.rfftfreq(block, 1 / RATE)
    for start in range(0, samples, block // 2):
        c = centre[min(samples - 1, start + block // 2)]
        gain = np.exp(-(np.log(np.maximum(freq, 1) / c) / width) ** 2)
        out[start:start + block] += np.fft.irfft(gain * np.exp(2j * np.pi * rng.random(freq.size)), block) * window
    return normalized(out[:samples])


def tone(freq):
    """A sine whose frequency follows an array."""
    return np.sin(2 * np.pi * np.cumsum(freq) / RATE)


def saw(freq):
    phase = np.cumsum(freq) / RATE
    return 2 * (phase % 1) - 1


def crackle(rng, t, rate):
    """Sparks: short clicks at random, about {rate} (an array) of them a second."""
    hits = (rng.random(t.size) < rate / RATE) * rng.uniform(0.3, 1.0, t.size) * rng.choice([-1, 1], t.size)
    decay = np.exp(-np.arange(400) / 45) * rng.standard_normal(400)
    return np.convolve(hits, decay)[:t.size]


def seconds(length):
    return np.arange(int(RATE * length)) / RATE


def dash():
    t, rng = seconds(0.9), np.random.default_rng(11)
    crack = rng.standard_normal(t.size) * np.exp(-t * 55)
    tear = band_noise(rng, t.size, 5200 * np.exp(-t * 4.5) + 260, 0.8) * np.exp(-t * 6.5)
    drop = tone(70 + 900 * np.exp(-t * 26)) * np.exp(-t * 11)
    return normalized(np.tanh(1.6 * (0.8 * crack + 1.2 * tear + 0.8 * drop + 0.35 * crackle(rng, t, 160 * np.exp(-t * 5)))) * np.clip((0.9 - t) / 0.1, 0, 1), 0.92)


def zap():
    t, rng = seconds(0.3), np.random.default_rng(23)
    buzz = np.sign(tone(1900 * np.exp(-t * 14) + 120)) * np.exp(-t * 22) * (0.6 + 0.4 * np.sign(tone(np.full(t.size, 97.0))))
    snap = rng.standard_normal(t.size) * np.exp(-t * 75)
    air = band_noise(rng, t.size, 3600 * np.exp(-t * 9) + 500, 0.6) * np.exp(-t * 18)
    return normalized((0.5 * buzz + snap + 0.9 * air) * np.clip((0.3 - t) / 0.05, 0, 1), 0.85)


def on():
    t, rng = seconds(2.0), np.random.default_rng(37)
    rise = 1 - np.exp(-t * 3.2)
    spin = saw(55 + 165 * rise) * 0.35 + tone(110 + 660 * rise) * 0.4 + tone(111.5 + 668 * rise) * 0.4
    air = band_noise(rng, t.size, 300 + 3800 * rise, 0.7) * rise
    boom = tone(34 + 110 * np.exp(-t * 9)) * np.exp(-t * 3)
    crack = rng.standard_normal(t.size) * np.exp(-t * 32)
    mix = 0.6 * spin * np.exp(-t * 1.3) + 0.7 * air * np.exp(-t * 1.6) + 1.2 * boom + 0.8 * crack + 0.3 * crackle(rng, t, 90 * np.exp(-t * 1.5))
    return normalized(np.tanh(1.3 * mix) * np.clip((2.0 - t) / 0.5, 0, 1), 0.92)


def charge():
    length = 3.0
    t, rng = seconds(length), np.random.default_rng(53)
    u = t / length
    climb = 2 ** (u ** 1.5 * 3.2)
    wail = tone(110 * climb) + 0.7 * tone(110.9 * climb) + 0.5 * tone(165 * climb) + 0.3 * saw(55 * climb)
    # Past two thirds it holds too much: the pitch shakes, and it clips harder and harder.
    over = np.clip((u - 0.6) / 0.4, 0, 1)
    shake = tone(220 * climb * (1 + 0.04 * over * np.sin(2 * np.pi * 31 * t)))
    beat = 0.5 + 0.5 * np.cos(2 * np.pi * np.cumsum(5 + 26 * u ** 2) / RATE)
    air = band_noise(rng, t.size, 400 * 2 ** (u * 4), 0.5)
    sub = tone(36 + 34 * u)
    mix = (normalized(wail) + 0.7 * over * shake) * (0.5 + 0.5 * beat) * (0.2 + 0.8 * u) + 0.6 * air * u ** 1.5 + 0.8 * sub * (0.3 + 0.7 * u)
    mix = np.tanh(mix * (1 + 3.5 * over)) + 0.55 * crackle(rng, t, 25 + 420 * u ** 2) * (0.3 + 0.7 * u)
    return normalized(mix * np.minimum(1, t / 0.08) * np.clip((length - t) / 0.015, 0, 1), 0.92)


def fire():
    length = 6.0
    t, rng = seconds(length), np.random.default_rng(71)
    crack = rng.standard_normal(t.size) * np.exp(-t * 24)
    boom = tone(26 + 150 * np.exp(-t * 7)) * np.exp(-t * 1.5)
    # The beam itself holds for a second, surging, then chokes out.
    hold = np.clip((1.75 - t) / 0.75, 0, 1)
    surge = np.interp(t, np.arange(0, length + 0.05, 0.05), rng.uniform(0.45, 1.0, int(length / 0.05) + 1))
    roar = band_noise(rng, t.size, 380 + 2600 * np.exp(-t * 1.8), 1.3)
    scream = saw(92 * (1 + 0.03 * np.sin(2 * np.pi * 23 * t))) * 0.6 + tone(740 * np.exp(-t * 0.35)) * 0.35 + saw(138.0 * (1 + 0.02 * np.sin(2 * np.pi * 17 * t))) * 0.4
    beam = np.tanh(2.2 * (0.9 * roar + 0.6 * scream)) * hold * surge
    roll = np.interp(t, np.linspace(0, length, 22), rng.uniform(0.3, 1.0, 22))
    rumble = band_noise(rng, t.size, np.full(t.size, 62.0), 0.8) * roll * np.exp(-t * 0.55)
    mix = 0.9 * crack + 1.6 * boom + 1.0 * beam + 0.9 * rumble + 0.4 * crackle(rng, t, 260 * np.exp(-t * 0.9))
    return normalized(np.tanh(1.4 * mix) * np.clip((length - t) / 1.5, 0, 1), 0.97)


for name, signal in (("thunder_dash", dash()), ("thunder_zap", zap()), ("overdrive_on", on()), ("overdrive_charge", charge()), ("overdrive_fire", fire())):
    # In blocks: the encoder overruns its stack on a long signal handed over all at once.
    with soundfile.SoundFile(OUT + name + ".ogg", "w", RATE, 1, format="OGG", subtype="VORBIS") as out:
        for start in range(0, len(signal), 4096):
            out.write(signal[start:start + 4096])
    print("wrote", name, len(signal) / RATE)
