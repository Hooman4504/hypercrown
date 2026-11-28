"""Synthesizes Whiteout's sounds (the Frost Topaz's ultimate). Needs numpy and soundfile. Run from the repository root.

whiteout_wind: a blizzard's howl, ten seconds that loop seamlessly (heard while inside the storm).
whiteout_rise: the storm gathering, three and a half seconds (heard as it is cast).
"""
import numpy as np
import soundfile

RATE = 44100
OUT = "src/main/resources/assets/hypercrown/sounds/"


def normalized(signal, peak):
    return signal / np.max(np.abs(signal)) * peak


def band_noise(rng, samples, centre, width):
    """Noise in a band about {centre} (an array: the band's middle at each moment, so it can move), {width} octaves wide."""
    out = np.zeros(samples)
    block = 4096
    hop = block // 2
    window = np.hanning(block)
    freq = np.fft.rfftfreq(block, 1 / RATE)
    for start in range(0, samples - block, hop):
        c = centre[start + block // 2]
        gain = np.exp(-(np.log(np.maximum(freq, 1) / c) / width) ** 2)
        spectrum = gain * np.exp(2j * np.pi * rng.random(freq.size))
        out[start:start + block] += np.fft.irfft(spectrum, block) * window
    return out


def smooth_random(rng, samples, points, low, high):
    """A slow wandering line between {low} and {high}: {points} random values joined smoothly."""
    xs = np.linspace(0, samples, points)
    ys = rng.uniform(low, high, points)
    line = np.interp(np.arange(samples), xs, ys)
    k = int(RATE * 0.4)
    return np.convolve(line, np.ones(k) / k, mode="same")


def wind():
    length = 10.0
    extra = 1.0
    samples = int(RATE * (length + extra))
    rng = np.random.default_rng(31415)
    # The body: a rushing band that wanders, gusting.
    body = band_noise(rng, samples, smooth_random(rng, samples, 14, 260, 700), 0.9)
    gust = 0.55 + 0.45 * smooth_random(rng, samples, 18, 0.0, 1.0)
    # The howl: a narrow, whistling band sliding up and down, coming and going.
    howl = band_noise(rng, samples, smooth_random(rng, samples, 10, 700, 1500), 0.18)
    howl_level = np.clip(smooth_random(rng, samples, 12, -0.4, 1.0), 0, 1)
    # A thin hiss of driven snow on top.
    hiss = band_noise(rng, samples, np.full(samples, 5500.0), 0.8)
    mix = normalized(body, 1) * gust + 0.55 * normalized(howl, 1) * howl_level + 0.12 * normalized(hiss, 1) * gust
    # Seamless: the last second fades into the first.
    n = int(RATE * length)
    tail = int(RATE * extra)
    fade = np.linspace(0, 1, tail)
    loop = mix[:n].copy()
    loop[:tail] = loop[:tail] * fade + mix[n:n + tail] * (1 - fade)
    return normalized(loop, 0.8)


def rise():
    length = 3.5
    samples = int(RATE * length)
    rng = np.random.default_rng(27182)
    t = np.arange(samples) / RATE
    swell = np.clip(t / 3.0, 0, 1) ** 2
    body = band_noise(rng, samples, 250 + 600 * swell, 0.9)
    howl = band_noise(rng, samples, 500 + 1100 * swell, 0.15)
    rumble = band_noise(rng, samples, np.full(samples, 70.0), 0.6)
    end = np.exp(-np.clip(t - 3.0, 0, None) * 6) * (t >= 3.0)
    whoomp = normalized(band_noise(rng, samples, np.full(samples, 120.0), 0.8), 1) * end
    mix = normalized(body, 1) * swell + 0.6 * normalized(howl, 1) * swell ** 1.5 + 0.5 * normalized(rumble, 1) * swell + 0.9 * whoomp
    mix[-2000:] *= np.linspace(1, 0, 2000)
    mix[:2000] *= np.linspace(0, 1, 2000)
    return normalized(mix, 0.9)


for name, signal in (("whiteout_wind", wind()), ("whiteout_rise", rise())):
    soundfile.write(OUT + name + ".ogg", signal, RATE, format="OGG", subtype="VORBIS")
    print("wrote", name)
