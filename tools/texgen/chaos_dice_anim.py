"""Animates the Chaos Dice: a glitch every couple of seconds. Run: python3 tools/texgen/chaos_dice_anim.py (repo root).

The dice itself is hand-drawn (textures/item/chaos_dice.png, 16x16, or the first frame of the strip this writes), so this
reads that frame and builds the glitch frames from its pixels: rows torn sideways, a magenta/cyan colour split, a row of
static, and the faces rerolling to other numbers for a frame or two. It writes the frames as a vertical strip into the
same file, with a chaos_dice.png.mcmeta giving Minecraft each frame's time. Rerunning it keeps the same first frame.
"""
import json
import os
import random

import numpy as np
from PIL import Image

PATH = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "hypercrown", "textures",
                    "item", "chaos_dice.png")
N = 16
MAGENTA = (255, 64, 216, 255)
CYAN = (64, 232, 255, 255)
SIDE_PIP = (0x34, 0x0d, 0x4a, 255)
TOP_PIP = (0x61, 0x18, 0x86, 255)


def base():
    img = np.array(Image.open(PATH).convert("RGBA"))
    return img[:N].copy()  # the first frame, whether the file is the still or the strip


def opaque(f):
    return f[..., 3] > 0


def tear(f, rows, dx):
    """Shifts the given rows sideways, as a torn signal does."""
    out = f.copy()
    for y in rows:
        out[y] = 0
        for x in range(N):
            if 0 <= x - dx < N:
                out[y, x] = f[y, x - dx]
    return out


def split(f):
    """A magenta ghost a pixel to the left and a cyan one a pixel to the right, the dice over them."""
    out = np.zeros_like(f)
    on = opaque(f)
    for dx, col in ((-1, MAGENTA), (1, CYAN)):
        for y in range(N):
            for x in range(N):
                if 0 <= x - dx < N and on[y, x - dx]:
                    out[y, x] = col
    out[on] = f[on]
    return out


def static(f, rows, seed):
    """Replaces the dice's pixels on the given rows with magenta, cyan and white static."""
    rnd = random.Random(seed)
    out = f.copy()
    for y in rows:
        for x in range(N):
            if opaque(f)[y, x]:
                out[y, x] = rnd.choice((MAGENTA, CYAN, (255, 255, 255, 255), tuple(f[y, x])))
    return out


def reroll(f, top, side):
    """The faces showing other numbers: clears the pips, then draws the given ones (pixel positions)."""
    out = f.copy()
    face = {}  # each pip's face colour: what its neighbours on the same face are
    for y in range(N):
        for x in range(N):
            px = tuple(out[y, x])
            if px in (SIDE_PIP, TOP_PIP):
                # a pip takes the colour of the pixel beside it on its face
                for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    q = tuple(f[y + dy, x + dx])
                    if q not in (SIDE_PIP, TOP_PIP) and q[3] and 0 < y + dy < N - 1:
                        face[(x, y)] = q
                        break
    for (x, y), col in face.items():
        out[y, x] = col
    for x, y in top:
        out[y, x] = TOP_PIP
    for x, y in side:
        out[y, x] = SIDE_PIP
    return out


def frames():
    f0 = base()
    # Three on top, one on the left, four on the right.
    roll_a = reroll(f0, [(5, 4), (8, 4), (11, 4)], [(5, 9), (9, 9), (12, 7), (9, 12), (12, 10)])
    # Two on top, three on the left, two on the right.
    roll_b = reroll(f0, [(6, 3), (10, 4)], [(3, 6), (5, 9), (7, 12), (10, 8), (12, 10)])
    return [
        f0,                                                  # 0 the dice
        tear(tear(f0, range(4, 8), 1), range(10, 13), -1),   # 1 torn
        split(tear(f0, range(8, 10), 2)),                    # 2 colour split, a band torn
        split(roll_a),                                       # 3 rerolled, split
        static(tear(f0, range(2, 4), -1), (6, 11), 7),       # 4 static
        tear(roll_b, range(5, 7), 1),                        # 5 rerolled again, torn
        static(split(f0), (8,), 3),                          # 6 split with static
    ]


# Each step: (frame, ticks). The dice sits still for a couple of seconds, then glitches for a few ticks.
SEQUENCE = [
    (0, 50), (1, 1), (2, 1), (3, 3), (2, 1),
    (0, 30), (4, 1), (5, 3), (1, 1),
    (0, 40), (6, 1), (4, 1), (3, 2), (2, 1),
]


def main():
    fs = frames()
    strip = np.concatenate(fs, axis=0)
    Image.fromarray(strip, "RGBA").save(PATH, optimize=True)
    meta = {"animation": {"interpolate": False, "frametime": 1,
                          "frames": [i if t == 1 else {"index": i, "time": t} for i, t in SEQUENCE]}}
    with open(PATH + ".mcmeta", "w", encoding="utf-8", newline="\n") as fh:
        json.dump(meta, fh, indent=2)
        fh.write("\n")
    print(len(fs), "frames,", sum(t for _, t in SEQUENCE), "ticks a loop")


if __name__ == "__main__":
    main()
