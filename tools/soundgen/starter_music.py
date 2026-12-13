"""Composes the starter screen's music: an original ambient loop of slow pads and sparse bell chimes in D, made here
from sine waves, so it belongs to the mod. Needs numpy and soundfile. Run from the repository root.

Everything is rendered into a circular buffer (notes wrap past the end, the reverb is a circular convolution), so the
file loops without a seam."""
import numpy as np
import soundfile

RATE = 44100
SECONDS = 90.0
N = int(RATE * SECONDS)
OUT = "src/main/resources/assets/hypercrown/sounds/music/starter.ogg"
rng = np.random.default_rng(1983)


def hz(note):
    """A note's frequency from its name, like 'F#4'."""
    names = {"C": 0, "C#": 1, "D": 2, "D#": 3, "E": 4, "F": 5, "F#": 6, "G": 7, "G#": 8, "A": 9, "A#": 10, "B": 11}
    name, octave = note[:-1], int(note[-1])
    return 440.0 * 2 ** ((names[name] + 12 * (octave + 1) - 69) / 12)


def place(buffer, start, sound):
    """Adds a sound to the buffer at a sample, wrapping round the end."""
    idx = (start + np.arange(sound.shape[-1])) % N
    np.add.at(buffer, (slice(None), idx), sound)


# Pads: four chords, twice through, each fading into the next.
CHORDS = [
    ["D3", "A3", "C#4", "E4", "F#4"],  # Dmaj9
    ["B2", "F#3", "A3", "D4", "E4"],   # Bm11
    ["G2", "D3", "F#3", "B3", "C#4"],  # Gmaj7#11
    ["A2", "E3", "B3", "D4", "E4"],    # Asus2
    ["D3", "A3", "E4", "F#4", "A4"],
    ["B2", "F#3", "D4", "E4", "A4"],
    ["G2", "D3", "B3", "C#4", "F#4"],
    ["A2", "E3", "A3", "B3", "E4"],
]
SPAN = N // len(CHORDS)
FADE = int(RATE * 4.5)
out = np.zeros((2, N))
length = SPAN + FADE * 2
t = np.arange(length) / RATE
envelope = np.ones(length)
ramp = 0.5 - 0.5 * np.cos(np.linspace(0, np.pi, FADE * 2))
envelope[: FADE * 2] = ramp
envelope[-FADE * 2:] = ramp[::-1]
for i, chord in enumerate(CHORDS):
    pad = np.zeros((2, length))
    for note in chord:
        f = hz(note)
        gain = 0.16 if f < 120 else 0.11
        for side, cents in ((0, -5), (1, 5)):  # a little apart in each ear, for width
            for detune in (-3, 0, 3):
                g = f * 2 ** ((cents + detune) / 1200)
                phase = rng.random() * 2 * np.pi
                pad[side] += gain / 3 * (np.sin(2 * np.pi * g * t + phase) + 0.18 * np.sin(4 * np.pi * g * t + phase))
    # A slow breath in the loudness.
    pad *= 0.85 + 0.15 * np.sin(2 * np.pi * t / 7.5 + i)
    place(out, i * SPAN - FADE, pad * envelope)

# A low drone on the root of each chord, an octave down.
for i, chord in enumerate(CHORDS):
    f = hz(chord[0]) / 2
    drone = 0.09 * np.sin(2 * np.pi * f * t) * envelope
    place(out, i * SPAN - FADE, np.stack([drone, drone]))

# Chimes: bells on the D major pentatonic, now and then, high and soft, each somewhere left or right.
SCALE = ["D5", "E5", "F#5", "A5", "B5", "D6", "E6", "F#6", "A6"]
bell_t = np.arange(int(RATE * 5.0)) / RATE
at = 1.0
while at < SECONDS:
    f = hz(SCALE[rng.integers(len(SCALE))])
    partials = [(1.0, 1.0, 1.0), (2.0, 0.28, 1.6), (2.76, 0.22, 2.4), (5.4, 0.07, 4.0)]
    bell = sum(a * np.exp(-bell_t * 0.9 * d) * np.sin(2 * np.pi * f * m * bell_t) for m, a, d in partials)
    bell *= np.minimum(1, bell_t / 0.004) * rng.uniform(0.035, 0.07)
    pan = rng.uniform(0.2, 0.8)
    place(out, int(at * RATE), np.stack([bell * (1 - pan), bell * pan]))
    if rng.random() < 0.35:  # sometimes a second, softer, a little after
        g = hz(SCALE[rng.integers(len(SCALE))])
        echo = 0.6 * sum(a * np.exp(-bell_t * 0.9 * d) * np.sin(2 * np.pi * g * m * bell_t) for m, a, d in partials)
        echo *= np.minimum(1, bell_t / 0.004) * rng.uniform(0.02, 0.04)
        place(out, int((at + rng.uniform(0.25, 0.6)) * RATE), np.stack([echo * pan, echo * (1 - pan)]))
    at += rng.uniform(1.6, 4.8)

# A wide, soft reverb: circular convolution with decaying noise (different in each ear).
ir_len = int(RATE * 4.0)
for side in range(2):
    ir = np.zeros(N)
    ir[:ir_len] = rng.standard_normal(ir_len) * np.exp(-np.arange(ir_len) / RATE * 1.6)
    # Darken the tail: a gentle low-pass on the impulse.
    spectrum = np.fft.rfft(ir)
    freq = np.fft.rfftfreq(N, 1 / RATE)
    spectrum *= 1 / (1 + (freq / 3500) ** 2)
    wet = np.fft.irfft(np.fft.rfft(out[side]) * spectrum, N)
    out[side] = 0.6 * out[side] + 0.4 * wet / np.max(np.abs(wet)) * np.max(np.abs(out[side]))

out = out / np.max(np.abs(out)) * 0.55
# Written in blocks: libsndfile's Vorbis encoder fails on one very large write.
data = out.T.astype(np.float32)
with soundfile.SoundFile(OUT, "w", RATE, 2, format="OGG", subtype="VORBIS") as f:
    for start in range(0, len(data), RATE):
        f.write(data[start:start + RATE])
print("wrote", OUT, round(SECONDS), "s")
