"""Writes the sharpened Void Reaper: the shape its blade takes and the void moving inside it. Run: python tools/texgen/void_scythe.py [preview.png]

The weapon is one drawing laid over the whole 48x48 model space, so it can have a far finer outline than boxes would give. A few
copies of it stacked close together make it solid from the side. The outer copies are slightly smaller, which bevels the edges.
Only this weapon's sharpened files are written, so running it cannot disturb the other models. Needs numpy and Pillow.
"""
import json
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(__file__))
from weapon_models import GLOW, ROOT, void_reaper

SIZE = 256  # pixels per frame side, across model units -16..32
FRAMES = 12
SUPER = 4
RAMP = [(0.0, (3, 1, 8)), (0.34, (20, 5, 52)), (0.56, (62, 20, 150)), (0.76, (128, 62, 240)), (0.9, (204, 170, 255)), (1.0, (255, 250, 255))]


def pixel(p, scale=1):
    return (p[0] + 16) * SIZE * scale / 48, (32 - p[1]) * SIZE * scale / 48


def curve(*points, steps=28):
    """A Bezier through control points, in model units."""
    points = np.array(points, dtype=float)
    out = []
    for t in np.linspace(0, 1, steps):
        p = points.copy()
        while len(p) > 1:
            p = p[:-1] * (1 - t) + p[1:] * t
        out.append(tuple(p[0]))
    return out


def fill(shapes):
    image = Image.new("L", (SIZE * SUPER, SIZE * SUPER), 0)
    draw = ImageDraw.Draw(image)
    for shape in shapes:
        draw.polygon([pixel(p, SUPER) for p in shape], fill=255)
    return np.asarray(image.resize((SIZE, SIZE), Image.LANCZOS), dtype=float) / 255


# ---------------------------------------------------------------------- the drawing

# The great blade sweeps out over the wielder's left, past a barb, to a long point.
BLADE = (curve((7, 27.5), (2, 33.5), (-4, 32), (-15.9, 7.5)) + curve((-15.9, 7.5), (-9, 19), (-5.5, 23), (-1.6, 24.5))
         + [(-0.8, 21.6)] + curve((-0.8, 21.6), (1, 24), (3, 24.5), (6, 23.5)))
BARB = [(-1, 28), (-5.5, 31.9), (-1.4, 31.2), (1.2, 29.5)]
# Two thin counter-blades trail the other way.
COUNTER = curve((9, 27.5), (17, 30), (24, 27), (31.8, 20.2)) + curve((31.8, 20.2), (24, 24), (17, 25), (9, 24.5))
COUNTER_UPPER = curve((9, 29.5), (14, 32), (20, 31.5), (25.5, 28.5)) + curve((25.5, 28.5), (20, 29.5), (15, 29), (10, 27.8))
COUNTER_LOWER = curve((9.5, 23.5), (14, 23.4), (18, 22), (22, 17.5)) + curve((22, 17.5), (17, 20), (13, 21), (9.5, 21.2))
# The jagged spine that binds the blades to the haft.
SPINE = [(8, 32), (9.3, 29.6), (11.6, 30.7), (10.4, 27.8), (11.9, 26.8), (10.1, 25.6), (12.8, 22.1), (9.8, 22.6), (11.5, 18.8),
         (9.2, 19.6), (10.4, 15.2), (8.9, 16.6), (8, 11.6), (7.1, 16.6), (5.6, 15.2), (6.8, 19.6), (4.5, 17.9), (5.9, 22.6),
         (3.2, 22.5), (5.9, 25.8), (3.9, 27), (6.1, 28), (4.4, 30.9), (6.7, 29.7)]
HAFT = [(7.35, -16), (8.65, -16), (8.65, 32), (7.35, 32)]
# The foot of the haft splits into a fork around a spear point.
FORK = [(8, -16), (9.7, -11.6), (13.2, -5.8), (11.7, -6.6), (10.8, -9), (9.3, -8), (9.7, -5.4), (8.4, -7), (8, -5.8), (7.6, -7),
        (6.3, -5.4), (6.7, -8), (5.2, -9), (4.3, -6.6), (2.8, -5.8), (6.3, -11.6)]
# Where the light shows through: slashes across the spine, and a bolt on the head and on the foot.
SLASHES = [[(3.8, 26.9), (6.9, 26.2), (10.6, 28.4), (6.8, 27.4)], [(12, 26.3), (9.3, 24.2), (8, 21.3), (9.4, 23)],
           [(5.2, 21.8), (6.9, 21), (7.2, 17.6), (6.2, 20)]]
BOLTS = [[(9.1, 21.9), (7.1, 18.5), (8.1, 18.6), (7, 15.4), (9.4, 19.4), (8.3, 19.3)],
         [(8.4, -8), (7.3, -10.2), (8, -10.2), (7.5, -12.2), (8.8, -9.6), (8.1, -9.6)]]
BLADES = [BLADE, BARB, COUNTER, COUNTER_UPPER, COUNTER_LOWER]
BODY = [SPINE, HAFT, FORK]


def looping_noise(rng, shape, falloff):
    """Noise made in the frequency domain, so that it wraps around in time and the animation closes without a seam."""
    freq = np.meshgrid(*[np.fft.fftfreq(n, 1 / n) for n in shape], indexing="ij")
    radius = np.sqrt(sum((f * w) ** 2 for f, w in zip(freq, (5, 1, 1))))
    spectrum = np.exp(2j * np.pi * rng.random(shape)) / np.maximum(radius, 1) ** falloff * (radius < SIZE / 3)
    noise = np.fft.ifftn(spectrum).real
    return noise / np.std(noise)


def ramp(values):
    stops = [s[0] for s in RAMP]
    return np.stack([np.interp(values, stops, [s[1][i] for s in RAMP]) for i in range(3)], axis=-1)


def shrink(mask, by):
    image = Image.fromarray(np.uint8(mask * 255))
    for _ in range(by):
        image = image.filter(ImageFilter.MinFilter(3))
    return np.asarray(image, dtype=float) / 255


def spread(mask, radius):
    return np.asarray(Image.fromarray(np.uint8(mask * 255)).filter(ImageFilter.GaussianBlur(radius)), dtype=float) / 255


def frames():
    """Each frame's brightness along the ramp, where the void shows; and the slightly larger edge copy behind it, as colours."""
    rng = np.random.default_rng(1983)
    blades, body = fill(BLADES), fill(BODY)
    whole = np.maximum(blades, body)
    inner = shrink(whole, 2)
    slashes, bolts = fill(SLASHES), fill(BOLTS)
    cloud = looping_noise(rng, (FRAMES, SIZE, SIZE), 1.5)
    # Veins of lightning are the places where smooth noise crosses zero; they race around while the clouds drift.
    veins = np.clip(1 - np.abs(looping_noise(rng, (FRAMES, SIZE, SIZE), 2.1)) / 0.05, 0, 1) ** 1.5
    # Stars are fixed in place and twinkle, each on its own beat.
    stars = np.zeros((FRAMES, SIZE, SIZE))
    for _ in range(170):
        x, y, beat = rng.integers(SIZE), rng.integers(SIZE), rng.integers(FRAMES)
        stars[:, y, x] = np.maximum(0, np.cos((np.arange(FRAMES) - beat) * 2 * np.pi / FRAMES)) ** 2
    rim = np.clip(inner - shrink(inner, 1), 0, 1)
    out = []
    for f in range(FRAMES):
        pulse = np.cos(2 * np.pi * f / FRAMES)
        # A bright nebula in the blades, near black in the body so the veins stand out on it.
        base = np.clip(0.42 + 0.17 * cloud[f], 0.04, 0.74) * blades + np.clip(0.14 + 0.09 * cloud[f], 0, 0.36) * (1 - blades) * body
        value = base + veins[f] * (0.62 * blades + 0.72 * (1 - blades)) + stars[f] * blades
        value = np.maximum(value, rim * (0.58 + 0.08 * pulse))
        value = np.maximum(value, slashes * (0.94 + 0.06 * pulse))
        out.append(np.clip(np.maximum(value, bolts), 0, 1))
    edge = np.dstack([ramp(0.42 + 0.2 * spread(whole, 2)), (whole > 0.5) * 255.0])
    return out, inner > 0.5, edge, whole


# ---------------------------------------------------------------------- the model

def sheet(a, b):
    """One copy of the drawing, its two faces at depths {a} and {b}."""
    return {"from": [-16, -16, a], "to": [32, 32, b], "neoforge_data": GLOW, "faces": {
        "north": {"uv": [16, 0, 0, 16], "texture": "#edge" if a > 7.7 else "#face"},
        "south": {"uv": [0, 0, 16, 16], "texture": "#edge" if b < 8.3 else "#face"}}}


def model(base):
    edge_tex, face_tex = "hypercrown:item/forged/void_reaper_edge", "hypercrown:item/forged/void_reaper_void"
    # The faces come in pairs that cover each other, so the interior copies only show from a low angle.
    elements = [sheet(7.6, 8.4), sheet(7.72, 8.28), sheet(7.86, 8.14)]
    # The haft is real: it takes the same void, read from where the drawing has it.
    u0, u1 = (7.35 + 16) / 3, (8.65 + 16) / 3
    side = {"uv": [u0, 0, u1, 16], "texture": "#face"}
    elements.append({"from": [7.35, -16, 7.35], "to": [8.65, 32, 8.65], "neoforge_data": GLOW,
                     "faces": {s: dict(side) for s in ("north", "south", "east", "west")}})
    # The grip stays what it was before sharpening, so the hand does not move.
    wrap = {"from": [6.95, -8, 6.95], "to": [9.05, 2, 9.05]}
    parts = [wrap] + [{"from": [6.8, y - 0.3, 6.8], "to": [9.2, y + 0.3, 9.2]} for y in (-7, -3, 1)]
    for part, mat in zip(parts, ("wrap", "metal", "metal", "metal")):
        part["faces"] = {s: {"uv": base.uv(mat), "texture": "#t"} for s in ("north", "south", "east", "west", "up", "down")}
        elements.append(part)
    return {"gui_light": "front",
            "textures": {"t": "hypercrown:item/forged/void_reaper", "face": face_tex, "edge": edge_tex, "particle": face_tex},
            "elements": elements, "display": base.display()}


def main(preview=None):
    face, inner, edge, whole = frames()
    out = os.path.join(ROOT, "textures", "item", "forged")
    # One palette entry for each step along the ramp, which is all a frame uses, and one for nothing: small, and no banding.
    steps = (1 + np.round(np.concatenate(face, axis=0) * 254)) * np.concatenate([inner] * FRAMES, axis=0)
    strip = Image.fromarray(np.uint8(steps), "P")
    strip.putpalette([0, 0, 0] + np.uint8(ramp(np.arange(255) / 254)).ravel().tolist())
    strip.info["transparency"] = 0
    strip.save(os.path.join(out, "void_reaper_void.png"), optimize=False, transparency=0)
    with open(os.path.join(out, "void_reaper_void.png.mcmeta"), "w", encoding="utf8", newline="\n") as meta:
        json.dump({"animation": {"frametime": 2}}, meta)
        meta.write("\n")
    Image.fromarray(np.uint8(edge)).save(os.path.join(out, "void_reaper_edge.png"), optimize=True)
    with open(os.path.join(ROOT, "models", "item", "void_reaper_sharpened.json"), "w", encoding="utf8", newline="\n") as target:
        json.dump(model(void_reaper()), target, separators=(",", ":"))
        target.write("\n")
    if preview:
        board = Image.new("RGBA", (SIZE * 3, SIZE * 3), (58, 58, 64, 255))
        shown = Image.fromarray(np.uint8(np.dstack([edge[..., :3], (whole > 0.5) * 255.0])))
        over = strip.crop((0, 0, SIZE, SIZE)).convert("RGBA")
        shown.alpha_composite(over)
        board.alpha_composite(shown.resize((SIZE * 3, SIZE * 3), Image.NEAREST))
        board.save(preview)
    print("sharpened void reaper written")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else None)
