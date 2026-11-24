"""The stands' surface materials: one strip of grey 32px tiles, tinted by each box's colour as it is drawn.

Run: python3 tools/texgen/stands.py (from the repo root), or with generate.py. The order of the tiles, and the mean
brightness each is scaled to, must match Voxels.Mat (the renderer divides a box's colour by that mean, so a textured
box is about as bright as its colour on average).
"""
import os

import numpy as np
from PIL import Image

T = 32
# (name, mean brightness): the order of Voxels.Mat.
TILES = [("smooth", 0.93), ("cloth", 0.86), ("metal", 0.84), ("stone", 0.78), ("crystal", 0.84),
         ("shadow", 0.62), ("glow", 0.95), ("plain", 1.0)]


def blocky(rng, cell, lo=0.0, hi=1.0):
    """Noise in square cells of this size."""
    n = T // cell
    return np.kron(lo + (hi - lo) * rng.random((n, n)), np.ones((cell, cell)))


def blur(a, passes=1):
    for _ in range(passes):
        a = (a + np.roll(a, 1, 0) + np.roll(a, -1, 0) + np.roll(a, 1, 1) + np.roll(a, -1, 1)) / 5
    return a


def smooth(rng):
    """Skin, masks, cloud: barely there, a few soft blotches."""
    a = 1 - 0.07 * rng.random((T, T))
    a -= 0.05 * (blur(blocky(rng, 4), 2) > 0.62)
    return a


def cloth(rng):
    """A weave, with folds hanging down it (each a dark crease beside a lit ridge)."""
    y, x = np.mgrid[0:T, 0:T]
    a = 1 - 0.05 * ((x + y) % 2) - 0.05 * rng.random((T, T))
    a -= 0.03 * (y % 3 == 0)
    col = 0
    while col < T:
        col += int(rng.integers(4, 8))
        if col < T:
            a[:, col] -= 0.14
            if col + 1 < T:
                a[:, col + 1] += 0.06
    return a


def metal(rng):
    """Brushed plate in bands: a dark seam, a lit edge under it, and rivets along the seams."""
    a = np.ones((T, T))
    a -= 0.06 * rng.random((T, 1))          # brushed: each row a touch apart
    a -= 0.035 * rng.random((T, T))
    for row in range(0, T, 8):
        a[row, :] -= 0.24                   # seam
        a[(row + 1) % T, :] += 0.07         # the lit lip below it
        a[(row + 7) % T, :] -= 0.06         # and the plate's shadowed foot above the next seam
        for col in range(int(rng.integers(1, 4)), T, int(rng.integers(5, 8))):
            a[(row + 2) % T, col] = 1.12    # rivet
            a[(row + 3) % T, col] -= 0.08
    for _ in range(6):                      # a few scratches catching the light
        x, y = int(rng.integers(0, T)), int(rng.integers(0, T))
        for i in range(int(rng.integers(2, 5))):
            if 0 <= x + i < T and 0 <= y + i < T:
                a[y + i, x + i] += 0.1
    return a


def stone(rng):
    """Chunky rock: blotches of two sizes, cracks wandering through, and pale flecks."""
    a = 0.55 * blocky(rng, 4) + 0.3 * blocky(rng, 2) + 0.15 * rng.random((T, T))
    a = 0.74 + 0.3 * a
    for _ in range(9):
        x, y = int(rng.integers(0, T)), int(rng.integers(0, T))
        for _ in range(int(rng.integers(5, 11))):
            a[y % T, x % T] -= 0.3
            if rng.random() < 0.5:
                a[(y + 1) % T, x % T] += 0.05   # crack edge catching light
            x += int(rng.integers(-1, 2))
            y += 1
    flecks = rng.random((T, T)) < 0.03
    a[flecks] += 0.12
    return a


def crystal(rng):
    """Facets in slanted bands, each its own brightness, with bright edges between them and a few glints."""
    y, x = np.mgrid[0:T, 0:T]
    d = x + (y * 0.55)
    edges = np.sort(rng.choice(np.arange(2, int(T * 1.55)), size=9, replace=False))
    band = np.searchsorted(edges, d)
    levels = 0.78 + 0.22 * rng.random(len(edges) + 1)
    a = levels[band]
    a[np.isin(np.floor(d).astype(int), edges)] = 1.1   # a lit facet edge
    a -= 0.03 * rng.random((T, T))
    for _ in range(5):
        gx, gy = int(rng.integers(1, T - 1)), int(rng.integers(1, T - 1))
        a[gy, gx] = 1.2
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            a[gy + dy, gx + dx] = max(a[gy + dy, gx + dx], 1.05)
    return a


def shadow(rng):
    """Smoke: soft mottling deep and pale, with a few faint motes of light in it."""
    a = blur(0.6 * blocky(rng, 4) + 0.4 * blocky(rng, 2), 2)
    a = (a - a.min()) / (a.max() - a.min())
    a = 0.45 + 0.55 * a
    motes = rng.random((T, T)) < 0.018
    a[motes] = 1.25
    return a


def glow(rng):
    """Light: near even, with a slight flicker of grain."""
    return 1 - 0.1 * blur(rng.random((T, T)), 1) - 0.03 * rng.random((T, T))


def plain(rng):
    return np.ones((T, T))


MAKERS = {"smooth": smooth, "cloth": cloth, "metal": metal, "stone": stone, "crystal": crystal,
          "shadow": shadow, "glow": glow, "plain": plain}


def atlas():
    rng = np.random.default_rng(1405)
    strip = np.zeros((T, T * len(TILES)))
    for i, (name, mean) in enumerate(TILES):
        tile = MAKERS[name](rng)
        tile = tile * (mean / tile.mean())
        strip[:, i * T:(i + 1) * T] = tile
    grey = np.clip(np.round(strip * 255), 0, 255).astype(np.uint8)
    rgba = np.dstack([grey, grey, grey, np.full_like(grey, 255)])
    return Image.fromarray(rgba, "RGBA")


def save(root):
    path = os.path.join(root, "entity", "stand_materials.png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    atlas().save(path, optimize=True)
    return path


if __name__ == "__main__":
    here = os.path.dirname(__file__)
    print(save(os.path.join(here, "..", "..", "src", "main", "resources", "assets", "hypercrown", "textures")))
