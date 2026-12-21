"""Makes the Team Chest's textures from vanilla's obsidian: a dark chest banded in gold, its front split red and blue.

python -I tools/team_chest_textures.py <minecraft client resources jar> <output folder>
"""
import sys, zipfile, io
from PIL import Image

jar, out = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(jar) as z:
    obsidian = Image.open(io.BytesIO(z.read('assets/minecraft/textures/block/obsidian.png'))).convert('RGBA')

GOLD, GOLD_DARK = (232, 184, 62, 255), (150, 104, 30, 255)
RED, BLUE = (178, 44, 44, 255), (52, 82, 190, 255)


def base():
    img = obsidian.copy()
    px = img.load()
    for x in range(16):
        for y in range(16):
            r, g, b, a = px[x, y]
            px[x, y] = (int(r * 0.9), int(g * 0.85), int(b * 1.0), 255)
    return img


def frame(img):
    px = img.load()
    for i in range(16):
        for (x, y) in ((i, 0), (i, 15), (0, i), (15, i)):
            px[x, y] = GOLD_DARK
    for (x, y) in ((0, 0), (1, 0), (0, 1), (15, 0), (14, 0), (15, 1), (0, 15), (1, 15), (0, 14), (15, 15), (14, 15), (15, 14)):
        px[x, y] = GOLD
    return img


def side():
    img = frame(base())
    px = img.load()
    for x in range(1, 15):
        px[x, 6] = GOLD
        px[x, 7] = GOLD_DARK
    return img


def front():
    img = side()
    px = img.load()
    for x in range(1, 15):
        for y in range(8, 15):
            tint = RED if x < 8 else BLUE
            r, g, b, a = px[x, y]
            px[x, y] = ((r + tint[0] * 2) // 3, (g + tint[1] * 2) // 3, (b + tint[2] * 2) // 3, 255)
    for (x, y) in ((7, 5), (8, 5), (7, 6), (8, 6), (7, 7), (8, 7), (7, 8), (8, 8), (7, 9), (8, 9)):
        px[x, y] = GOLD
    px[7, 9] = px[8, 9] = GOLD_DARK
    return img


def top():
    img = frame(base())
    px = img.load()
    for i in range(4, 12):
        px[i, 4] = px[i, 11] = px[4, i] = px[11, i] = GOLD_DARK
    for (x, y) in ((7, 7), (8, 7), (7, 8), (8, 8)):
        px[x, y] = GOLD
    return img


side().save(f'{out}/team_chest_side.png')
front().save(f'{out}/team_chest_front.png')
top().save(f'{out}/team_chest_top.png')
