"""Synthesizes the voice of the Divine Powers, one sound for each letter. Needs numpy and soundfile. Run from the
repository root; with a folder as argument it also writes a spoken line there to listen to.

divine_voice: a soft sung tone, seven voices a hair apart, with a glassy fifth above and a long airy tail.
divine_command: the same choir an octave down, harder, for what they say when they are done asking.
"""
import sys

import numpy as np
import soundfile

RATE = 48000
OUT = "wintersmp/src/main/resources/assets/wintersmp/sounds/"


def band(signal, low, high):
    freq = np.fft.rfftfreq(signal.size, 1 / RATE)
    keep = 1 / np.sqrt((1 + (low / np.maximum(freq, 1)) ** 4) * (1 + (freq / high) ** 4))
    return np.fft.irfft(np.fft.rfft(signal) * keep, signal.size)


def choir(pitch, partials, attack, decay, rng, voices=7, spread=0.007):
    t = np.arange(int(RATE * 0.5)) / RATE
    signal = np.zeros_like(t)
    for ratio, level, fall in partials:
        for v in range(voices):
            freq = pitch * ratio * (1 + spread * (v / (voices - 1) * 2 - 1) + rng.normal(0, 0.0008))
            signal += level / voices * np.sin(2 * np.pi * freq * t + rng.uniform(0, 6.28)) * np.exp(-t * decay * fall)
    return t, signal * np.clip(t / attack, 0, 1) ** 1.5


def finish(t, signal, rng, breath, wet, peak):
    air = band(rng.standard_normal(t.size), 1800, 6500)
    signal = signal + breath * air * np.exp(-t * 22) * np.clip(t / 0.01, 0, 1)
    room = rng.standard_normal(int(RATE * 0.45)) * np.exp(-np.arange(int(RATE * 0.45)) / RATE * 11)
    room = band(room, 350, 5000)
    size = 2 * t.size
    tail = np.fft.irfft(np.fft.rfft(signal, size) * np.fft.rfft(room, size), size)[:t.size]
    signal = signal / np.max(np.abs(signal)) + wet * tail / np.max(np.abs(tail))
    signal *= np.clip((t[-1] - t) / 0.12, 0, 1)
    return signal / np.max(np.abs(signal)) * peak


def voice(seed):
    rng = np.random.default_rng(seed)
    t, s = choir(320, [(1, 1, 1), (2, 0.42, 1.3), (3, 0.3, 1.8), (4, 0.09, 2), (6, 0.07, 1.2), (8, 0.035, 1)], 0.009, 13, rng)
    return finish(t, s, rng, 0.05, 0.55, 0.6)


def command(seed):
    rng = np.random.default_rng(seed)
    t, s = choir(160, [(1, 1, 1), (2, 0.9, 1.1), (3, 0.6, 1.4), (4, 0.5, 1.6), (5, 0.3, 2), (6, 0.35, 2), (9, 0.12, 2)], 0.004, 15, rng, spread=0.012)
    return finish(t, np.tanh(s * 2.2), rng, 0.08, 0.45, 0.85)


if __name__ == "__main__":
    voices = [voice(seed) for seed in (3, 11, 29)]
    for i, signal in enumerate(voices):
        soundfile.write(OUT + "divine_voice" + (f"_{i + 1}" if i else "") + ".ogg", signal, RATE, format="OGG", subtype="VORBIS")
    orders = [command(5), command(17)]
    for i, signal in enumerate(orders):
        soundfile.write(OUT + "divine_command" + (f"_{i + 1}" if i else "") + ".ogg", signal, RATE, format="OGG", subtype="VORBIS")
    if len(sys.argv) > 1:
        rng = np.random.default_rng(1)

        def spoken(words, sounds, gain, pitch=1.0):
            out, at = np.zeros(RATE * 12), 0
            for i, letter in enumerate(words):
                if not letter.isspace():
                    s = sounds[rng.integers(len(sounds))]
                    s = np.interp(np.arange(0, s.size - 1, pitch), np.arange(s.size), s)
                    n = int(at * RATE / 20)
                    out[n:n + s.size] += s * gain
                at += 1 / (0.72 if pitch < 0.9 else 1)
                if i + 1 < len(words) and words[i + 1].isspace():
                    at += {",": 5, ".": 12, "?": 14}.get(letter, 0)
            return out[:int((at / 20 + 0.8) * RATE)]
        soundfile.write(sys.argv[1] + "/divine_voice_preview.wav", np.clip(np.concatenate([
            spoken("You came. Few ever look up.", voices, 0.3),
            spoken("If you would be worthy of more, drop your gem here.", voices, 0.3, 1.0),
            spoken("Next is sacrifice.", voices, 0.3, 0.84),
            spoken("BECOME A WEAPON.", orders, 0.4)]), -1, 1), RATE)
