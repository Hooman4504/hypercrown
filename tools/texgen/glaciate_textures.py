"""Glaciate's ice items: 16x16 see-through ice, faceted, with dark edges and a white glint.

python tools/texgen/glaciate_textures.py  (writes src/main/resources/assets/hypercrown/textures/item/ice_*.png)
"""
import math
import os
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "hypercrown", "textures", "item")
EDGE = (52, 104, 170, 255)
DEEP = (92, 160, 220, 205)
BODY = (150, 214, 250, 165)
LIGHT = (205, 240, 255, 190)
GLINT = (245, 253, 255, 240)
CORE = (70, 130, 200, 235)  # the handle: denser ice


def diagonal(px, py):
    """Along and across a tool's diagonal, from its bottom-left (handle end) to its top-right."""
    ox, oy = 1.5, 14.5
    dx, dy = px + 0.5 - ox, py + 0.5 - oy
    return (dx - dy) / math.sqrt(2), (dx + dy) / math.sqrt(2)


def paint(inside, shade):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            if not inside(x, y):
                continue
            edge = any(not (0 <= x + a < 16 and 0 <= y + b < 16) or not inside(x + a, y + b)
                       for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            img.putpixel((x, y), EDGE if edge else shade(x, y))
    return img


def hammer():
    def part(x, y):
        u, v = diagonal(x, y)
        if 0 <= u <= 13 and abs(v) <= 0.8:
            return "handle"
        # The head: a faceted block across the top of the handle, its ends drawn out into points.
        if 11.6 <= u <= 17.2:
            reach = 4.6 - max(0, abs(u - 14.4) - 1.6) * 1.6 + (1.3 if abs(u - 14.4) < 0.7 else 0)
            if abs(v) <= reach:
                return "head"
        return None

    def shade(x, y):
        u, v = diagonal(x, y)
        if part(x, y) == "handle":
            return CORE if v < 0 else DEEP
        if abs(u - 14.4) < 0.6 and abs(v) < 3.6:
            return GLINT
        if u > 14.4:
            return LIGHT if v > 0 else BODY
        return BODY if v > 0 else DEEP
    return paint(lambda x, y: part(x, y) is not None, shade)


def spear():
    def part(x, y):
        u, v = diagonal(x, y)
        if 0 <= u <= 12.5 and abs(v) <= 0.6:
            return "shaft"
        if 10.4 <= u <= 18.6:
            width = 2.6 * (u - 10.4) / 2.4 if u < 12.8 else 2.6 * (18.6 - u) / 5.8
            if abs(v) <= width + 0.3:
                return "tip"
        return None

    def shade(x, y):
        u, v = diagonal(x, y)
        if part(x, y) == "shaft":
            return CORE if v < 0 else DEEP
        if abs(v) < 0.55 and u > 13:
            return GLINT
        return LIGHT if v > 0 else BODY
    return paint(lambda x, y: part(x, y) is not None, shade)


def shield():
    def inside(x, y):
        cx = x + 0.5 - 8
        cy = y + 0.5
        if cy < 1 or cy > 15.5:
            return False
        if cy <= 9:
            # The top: flat, its corners cut.
            half = 6.2 - max(0, 2.2 - cy) * 1.2
        else:
            half = 6.2 * (15.6 - cy) / 6.6
        return abs(cx) <= half

    def shade(x, y):
        cx = x + 0.5 - 8
        cy = y + 0.5
        if abs(cx) < 0.6:
            return GLINT if cy < 12 else LIGHT
        # Facets: an upper and a lower pair of planes on each side of the ridge.
        upper = cy < 6 + abs(cx) * 0.4
        if cx < 0:
            return LIGHT if upper else BODY
        return BODY if upper else DEEP
    return paint(inside, shade)


def bow():
    """The Permafrost Bow, laid out as a bow's icon: the string from corner to corner (bottom left to top right), the grip
    in the far bend toward the top left, the limbs jagged with shards along their backs."""
    sx, sy = 1 / math.sqrt(2), 1 / math.sqrt(2)  # along the string
    fx, fy = -1 / math.sqrt(2), 1 / math.sqrt(2)  # toward the grip
    def point(t):
        bend = 6.2 * (1 - abs(t) ** 1.7)
        return 8 + sx * 9 * t + fx * bend, 8 + sy * 9 * t + fy * bend
    curve = [point(i / 60 - 1) for i in range(121)]

    def at(x, y):
        cx, cy = x + 0.5, 16 - (y + 0.5)  # icon pixel to the bow's own (y up)
        best, bt = 99, 0
        for i, (px, py) in enumerate(curve):
            d = math.hypot(cx - px, cy - py)
            if d < best:
                best, bt = d, i / 60 - 1
        width = 1.6 - 0.75 * abs(bt)
        # Shards along the back (away from the string): the limb is wider there, in teeth.
        back = (cx - 8) * fx + (cy - 8) * fy - 6.2 * (1 - abs(bt) ** 1.7)
        tooth = 1.4 * max(0, math.sin(abs(bt) * math.pi * 3.2)) if 0.2 < abs(bt) < 0.95 else 0
        if best <= width or (back > 0 and best <= width + tooth):
            return "limb" if abs(bt) > 0.2 else "grip"
        # The string.
        along = (cx - 8) * sx + (cy - 8) * sy
        across = (cx - 8) * fx + (cy - 8) * fy
        if abs(across) <= 0.45 and abs(along) <= 8.6:
            return "string"
        return None

    def shade(x, y):
        part = at(x, y)
        if part == "grip":
            return CORE
        if part == "string":
            return LIGHT
        cx, cy = x + 0.5, 16 - (y + 0.5)
        back = (cx - 8) * fx + (cy - 8) * fy
        return GLINT if (x + y) % 5 == 0 else (LIGHT if back > 5.6 else BODY)

    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            part = at(x, y)
            if part is None:
                continue
            if part == "string":
                img.putpixel((x, y), shade(x, y))
                continue
            edge = any(not (0 <= x + a < 16 and 0 <= y + b < 16) or at(x + a, y + b) in (None, "string")
                       for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            img.putpixel((x, y), EDGE if edge else shade(x, y))
    return img


if __name__ == "__main__":
    for name, img in (("ice_hammer", hammer()), ("ice_spear", spear()), ("ice_shield", shield()), ("permafrost_bow", bow())):
        img.save(os.path.join(OUT, name + ".png"))
        print("wrote", name)
