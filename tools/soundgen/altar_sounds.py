"""Synthesizes the Forging Altar's charging hum. Needs numpy and soundfile. Run from the repository root."""
import numpy as np
import soundfile

RATE = 44100
OUT = "src/main/resources/assets/hypercrown/sounds/"


def normalized(signal, peak):
    return signal / np.max(np.abs(signal)) * peak


def band_noise(rng, samples, centre, width):
    freq = np.maximum(np.fft.rfftfreq(samples, 1 / RATE), 1)
    gain = np.exp(-(np.log(freq / centre) / width) ** 2)
    return np.fft.irfft(gain * np.exp(2j * np.pi * rng.random(freq.size)), samples)


def charge():
    """A rising magical hum: a chorus of slightly detuned tones a fifth and an octave apart, drifting upward, with a
    flickering glassy shimmer over it and a soft swell of air. It fades in and out so the altar can lay one over the last."""
    seconds = 4.5
    samples = int(RATE * seconds)
    rng = np.random.default_rng(2117)
    t = np.arange(samples) / RATE
    glide = 1 + 0.07 * t / seconds
    drone = np.zeros(samples)
    for base, gain in ((110, 1.0), (165, 0.6), (220, 0.55), (330, 0.3), (440, 0.2)):
        for detune in (-0.8, 0.0, 0.8):
            phase = 2 * np.pi * np.cumsum(base * glide + detune) / RATE
            drone += gain * np.sin(phase + rng.random() * 6.28)
    drone *= 0.8 + 0.2 * np.sin(2 * np.pi * 0.7 * t)
    shimmer = np.zeros(samples)
    for freq in (1760, 2217, 2637, 3520, 4186):
        flicker = np.clip(np.sin(2 * np.pi * rng.uniform(5, 9) * t + rng.random() * 6.28), 0, None) ** 2
        shimmer += flicker * np.sin(2 * np.pi * np.cumsum(freq * glide) / RATE) / (freq / 1760)
    air = band_noise(rng, samples, 1400, 0.5) * (0.5 + 0.5 * np.sin(np.pi * t / seconds))
    mix = normalized(drone, 1) + 0.22 * normalized(shimmer, 1) + 0.12 * normalized(air, 1)
    fade_in, fade_out = int(RATE * 0.6), int(RATE * 0.9)
    mix[:fade_in] *= 0.5 - 0.5 * np.cos(np.linspace(0, np.pi, fade_in))
    mix[-fade_out:] *= 0.5 + 0.5 * np.cos(np.linspace(0, np.pi, fade_out))
    return normalized(mix, 0.85)


if __name__ == "__main__":
    soundfile.write(OUT + "altar_charge.ogg", charge(), RATE, format="OGG", subtype="VORBIS")
