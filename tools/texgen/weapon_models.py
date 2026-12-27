"""Writes the forged weapons' 3D item models and their palette textures. Run: python tools/texgen/weapon_models.py [preview.png]

Each weapon is a list of boxes in item-model units (1/16 block, -16..32). Melee weapons stand along +Y with the tip up;
guns and the lens point along -Z. Display transforms are worked out from each weapon's grip point, so it sits in the hand
where a vanilla sword's handle would, and from its bounds, so its inventory icon always fills the slot.
"""
import json
import math
import os
import random
import sys

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "hypercrown")
CELL = 4  # pixels per material swatch in the 32x32 palette texture
GRID = 8
GLOW = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}


class Weapon:
    def __init__(self, name, palette, grip, kind="melee", hand=0.9, first_hand=None, first_target=(-1, 3.5, 2)):
        self.name, self.palette, self.grip, self.kind, self.hand = name, palette, grip, kind, hand
        self.first_hand, self.first_target = first_hand or hand, list(first_target)
        self.boxes = []
        self.overrides = []
        self.extra_display = {}
        self.index = {m: i for i, m in enumerate(palette)}

    def box(self, x0, y0, z0, x1, y1, z1, mat, rot=None):
        """rot is (axis, degrees, origin); degrees must be a multiple of 22.5 within 45. Minecraft refuses a model with a
        coordinate outside -16..32, so anything past the edge is trimmed."""
        frm, to = [tuple(max(-16, min(32, v)) for v in p) for p in ((x0, y0, z0), (x1, y1, z1))]
        self.boxes.append((frm, to, mat, rot))

    def c(self, cx, cy, cz, sx, sy, sz, mat, rot=None):
        self.box(cx - sx / 2, cy - sy / 2, cz - sz / 2, cx + sx / 2, cy + sy / 2, cz + sz / 2, mat, rot)

    def uv(self, mat):
        i = self.index[mat]
        u, v = (i % GRID) * 2, (i // GRID) * 2
        return [u + 0.25, v + 0.25, u + 1.75, v + 1.75]

    def texture(self):
        rng = random.Random(self.name)
        image = Image.new("RGBA", (GRID * CELL, GRID * CELL), (0, 0, 0, 0))
        for mat, i in self.index.items():
            r, g, b, *rest = self.palette[mat]
            grain = rest[0] if rest else 0.06
            alpha = rest[1] if len(rest) > 1 else 255  # a fifth number makes a material see-through
            for py in range(CELL):
                for px in range(CELL):
                    shade = 1.06 - 0.12 * py / (CELL - 1) + rng.uniform(-grain, grain)
                    image.putpixel(((i % GRID) * CELL + px, (i // GRID) * CELL + py),
                                   (min(255, int(r * shade)), min(255, int(g * shade)), min(255, int(b * shade)), alpha))
        return image

    def model(self):
        tex = "hypercrown:item/forged/" + self.name
        elements = []
        for frm, to, mat, rot in self.boxes:
            faces = {side: {"uv": self.uv(mat), "texture": "#t"} for side in ("north", "south", "east", "west", "up", "down")}
            element = {"from": list(frm), "to": list(to), "faces": faces}
            if rot:
                element["rotation"] = {"origin": list(rot[2]), "axis": rot[0], "angle": rot[1]}
            if mat.endswith("*"):
                element["neoforge_data"] = GLOW
            elements.append(element)
        result = {"gui_light": "front", "textures": {"t": tex, "particle": tex}, "elements": elements, "display": self.display()}
        if self.overrides:
            result["overrides"] = self.overrides
        return result

    # ------------------------------------------------------------------ transforms

    def corners(self):
        for frm, to, mat, rot in self.boxes:
            for x in (frm[0], to[0]):
                for y in (frm[1], to[1]):
                    for z in (frm[2], to[2]):
                        yield element_point((x, y, z), rot)

    def fit(self, rotation, size):
        """Scale and translation that fill a square of {size} units with the rotated model, centered."""
        points = [apply(matrix(rotation), (p[0] - 8, p[1] - 8, p[2] - 8)) for p in self.corners()]
        lo = [min(p[i] for p in points) for i in range(3)]
        hi = [max(p[i] for p in points) for i in range(3)]
        scale = min(4, size / max(hi[0] - lo[0], hi[1] - lo[1]))
        return scale, [round(-scale * (lo[i] + hi[i]) / 2, 3) for i in range(3)]

    def held(self, rotation, scale, target):
        """Translation putting the grip point at {target}, in display space."""
        grip = apply(matrix(rotation), [self.grip[i] - 8 for i in range(3)])
        return [round(target[i] - scale * grip[i], 3) for i in range(3)]

    def display(self):
        gui = [20, 110, 0] if self.kind == "gun" else [14, -28, -45]
        gui_scale, gui_move = self.fit(gui, 15.5)
        ground_scale, ground_move = self.fit(gui, 8)
        fixed_scale, fixed_move = self.fit([0, 180, 0] if self.kind != "gun" else [0, 90, 0], 15)
        result = {
            "gui": {"rotation": gui, "translation": gui_move, "scale": [gui_scale] * 3},
            "ground": {"rotation": gui, "translation": ground_move, "scale": [ground_scale] * 3},
            "fixed": {"rotation": [0, 180, 0] if self.kind != "gun" else [0, 90, 0], "translation": fixed_move, "scale": [fixed_scale] * 3},
        }
        if self.kind == "gun":
            # Identity already points -Z along the arm in third person and into the screen in first person.
            first, third = [0, 3, 0], [0, 0, 0]
            result["firstperson_righthand"] = {"rotation": first, "translation": self.held(first, self.first_hand, self.first_target), "scale": [self.first_hand] * 3}
            result["thirdperson_righthand"] = {"rotation": third, "translation": self.held(third, self.hand, [0, 0, 0]), "scale": [self.hand] * 3}
        else:
            # A vanilla sword is drawn on the diagonal; these upright models take that 45 degrees in their rotation.
            sword_grip = (-4.5, -4.5, 0)
            first, third = [0, -90, -20], [0, -90, 10]
            first_target = [t + 0.68 * g for t, g in zip((1.13, 3.2, 1.13), apply(matrix((0, -90, 25)), sword_grip))]
            third_target = [t + 0.85 * g for t, g in zip((0, 4, 0.5), apply(matrix((0, -90, 55)), sword_grip))]
            result["firstperson_righthand"] = {"rotation": first, "translation": self.held(first, self.hand * 0.8, first_target), "scale": [round(self.hand * 0.8, 3)] * 3}
            result["thirdperson_righthand"] = {"rotation": third, "translation": self.held(third, self.hand, third_target), "scale": [self.hand] * 3}
        result.update(self.extra_display)
        return result


def matrix(rotation):
    """Rx * Ry * Rz, as an item display transform applies them."""
    rx, ry, rz = (math.radians(a) for a in rotation)
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    return [
        [cy * cz, -cy * sz, sy],
        [sx * sy * cz + cx * sz, -sx * sy * sz + cx * cz, -sx * cy],
        [-cx * sy * cz + sx * sz, cx * sy * sz + sx * cz, cx * cy],
    ]


def apply(m, p):
    return [m[i][0] * p[0] + m[i][1] * p[1] + m[i][2] * p[2] for i in range(3)]


def element_point(p, rot):
    if not rot:
        return tuple(p)
    axis, degrees, origin = rot
    a = math.radians(degrees)
    c, s = math.cos(a), math.sin(a)
    x, y, z = (p[i] - origin[i] for i in range(3))
    if axis == "x":
        y, z = y * c - z * s, y * s + z * c
    elif axis == "y":
        x, z = x * c + z * s, -x * s + z * c
    else:
        x, y = x * c - y * s, x * s + y * c
    return (x + origin[0], y + origin[1], z + origin[2])


# ---------------------------------------------------------------------- the weapons

def starcaster():
    w = Weapon("starcaster", {
        "grip": (28, 42, 88), "gold": (226, 182, 86), "shaft": (46, 92, 186), "shaft2": (92, 150, 232), "steel": (176, 192, 214),
        "star*": (232, 246, 255, 0.02), "blue*": (120, 196, 255, 0.04),
    }, (8, -7, 8), hand=1.0)
    w.c(8, -14, 8, 2.8, 2, 2.8, "gold")
    w.c(8, -7, 8, 2.2, 12, 2.2, "grip")
    for y in (-11, -7, -3):
        w.c(8, y, 8, 2.5, 0.6, 2.5, "gold")
    w.c(8, 0, 8, 1.8, 4, 1.8, "steel")
    w.c(10.8, -0.5, 8, 2.2, 3.2, 3.2, "steel")  # the reel
    w.c(12, -0.5, 8, 0.5, 2, 2, "blue*")
    w.c(10.8, -0.5, 9.9, 0.7, 0.7, 1, "gold")
    w.c(8, 8, 8, 1.3, 12, 1.3, "shaft")
    w.c(8, 19, 8, 1.0, 10, 1.0, "shaft")
    w.c(8, 27, 8, 0.7, 6, 0.7, "shaft2")
    for y in (6, 13, 19, 25):
        w.c(9, y, 8, 1.3, 0.5, 0.5, "gold")
    # Lit runs of energy along the rod.
    for y0, y1 in ((3, 7), (9, 13), (15, 19), (21, 24)):
        w.box(8.5, y0, 7.8, 8.8, y1, 8.2, "blue*")
    # The star at the tip.
    o = (8, 30.5, 8)
    w.c(8, 30.5, 8, 0.8, 5, 0.8, "star*")
    w.c(8, 30.5, 8, 5, 0.8, 0.8, "star*")
    w.c(8, 30.5, 8, 3, 0.7, 0.7, "blue*", ("z", 45, o))
    w.c(8, 30.5, 8, 3, 0.7, 0.7, "blue*", ("z", -45, o))
    return w


def apocalypse_blade():
    w = Weapon("apocalypse_blade", {
        "black": (34, 26, 30, 0.1), "iron": (64, 50, 54), "edge": (136, 118, 116), "gold": (196, 132, 62), "wrap": (72, 28, 28),
        "fire*": (255, 124, 28, 0.08), "hot*": (255, 214, 120, 0.04), "ruby*": (255, 44, 30, 0.04),
    }, (8, -8.5, 8), hand=1.05)
    w.c(8, -14.5, 8, 3.2, 3, 3.2, "gold")
    w.c(8, -14.5, 8, 1.6, 1.6, 3.6, "ruby*")
    w.c(8, -8.5, 8, 2.2, 9, 2.2, "wrap")
    for y in (-12, -10, -8, -6, -4.5):
        w.c(8, y, 8, 2.5, 0.5, 2.5, "black")
    # The guard: a heavy bar with horns swept up.
    w.c(8, -2.5, 8, 15, 3, 4, "iron")
    w.c(8, -2.5, 8, 16, 1, 4.2, "gold")
    o1, o2 = (1, -2.5, 8), (15, -2.5, 8)
    w.box(-0.5, -2.5, 6.8, 1.5, 4, 9.2, "iron", ("z", 22.5, o1))
    w.box(14.5, -2.5, 6.8, 16.5, 4, 9.2, "iron", ("z", -22.5, o2))
    w.c(8, -2.5, 8, 3.6, 3.6, 4.6, "ruby*")
    # The blade narrows in steps, black with bright edges, split by a molten core.
    sections = [(-1, 11, 10), (11, 19, 9), (19, 25, 7.4), (25, 29, 5.2), (29, 31, 3), (31, 32, 1.4)]
    for y0, y1, width in sections:
        w.box(8 - width / 2, y0, 7, 8 + width / 2, y1, 9, "black")
        w.box(8 - width / 2 - 0.5, y0, 7.5, 8 - width / 2, y1, 8.5, "edge")
        w.box(8 + width / 2, y0, 7.5, 8 + width / 2 + 0.5, y1, 8.5, "edge")
    for y0, y1, width in ((-1, 11, 2.4), (11, 19, 2.0), (19, 25, 1.4), (25, 29, 0.8)):
        w.box(8 - width / 2, y0, 6.9, 8 + width / 2, y1, 9.1, "fire*")
        w.box(8 - width / 4, y0, 6.85, 8 + width / 4, y1, 9.15, "hot*")
    # Cracks running out from the core.
    for y, side in ((2, 1), (6, -1), (10, 1), (15, -1), (20, 1)):
        o = (8, y, 8)
        w.box(8, y - 0.3, 6.88, 8 + side * 3.6, y + 0.3, 9.12, "fire*", ("z", 22.5 * side, o))
    return w


def void_reaper():
    w = Weapon("void_reaper", {
        "pole": (42, 28, 62, 0.1), "wrap": (24, 16, 38), "metal": (82, 74, 102), "edge": (182, 158, 226), "gold": (120, 200, 132),
        "gem*": (72, 255, 150, 0.04), "void*": (168, 72, 255, 0.05), "hot*": (232, 196, 255, 0.03),
    }, (8, -3, 8), hand=1.05)
    # Sharpened, it takes the form drawn by void_scythe.py.
    w.overrides = [{"predicate": {"hypercrown:sharpened": 1}, "model": "hypercrown:item/void_reaper_sharpened"}]
    w.c(8, -15, 8, 1.1, 2.6, 1.1, "metal")
    w.c(8, 7, 8, 1.7, 42, 1.7, "pole")
    w.c(8, -3, 8, 2.1, 10, 2.1, "wrap")
    for y in (-7, -3, 1):
        w.c(8, y, 8, 2.4, 0.6, 2.4, "metal")
    w.c(8, 14, 8, 2.1, 1.4, 2.1, "metal")
    # The collar and its emerald.
    w.c(8, 28.5, 8, 3.2, 5, 3.2, "metal")
    w.c(8, 28.5, 8, 3.6, 2.4, 3.6, "gem*")
    w.c(8, 31.5, 8, 1.2, 1.8, 1.2, "gem*")
    # The blade sweeps out and down in three bent segments, a lit edge along its inside.
    w.box(-2, 26, 7.5, 7, 31.5, 8.5, "metal")
    w.box(-2, 25.2, 7.7, 7, 26, 8.3, "void*")
    o = (-2, 31, 8)
    w.box(-9.5, 26.6, 7.55, -2, 31, 8.45, "metal", ("z", 22.5, o))
    w.box(-9.5, 25.8, 7.75, -2, 26.6, 8.25, "void*", ("z", 22.5, o))
    o2 = (-8.9, 28.2, 8)
    w.box(-15.5, 24.8, 7.6, -8.9, 28.2, 8.4, "metal", ("z", 45, o2))
    w.box(-15.5, 24, 7.8, -8.9, 24.8, 8.2, "hot*", ("z", 45, o2))
    # A thin rail of edge steel along the top of the blade.
    w.box(-2, 31.5, 7.7, 7, 32, 8.3, "edge")
    w.box(-9.5, 31, 7.75, -2, 31.5, 8.25, "edge", ("z", 22.5, o))
    return w


def diamondback():
    w = Weapon("diamondback", {
        "body": (54, 64, 76), "dark": (28, 32, 40), "steel": (142, 160, 178), "trim": (196, 214, 226), "copper": (196, 118, 64),
        "rubber": (22, 24, 28), "plasma*": (96, 232, 255, 0.04), "white*": (226, 250, 255, 0.02), "gem*": (160, 246, 255, 0.05),
    }, (8, 3, 19.5), kind="gun", hand=0.72, first_target=(-1, 2, 2))  # RAIL_BREECH and RAIL_TIP in WeaponFxPainters follow this
    # Two rails, one above the other, with the slug's channel lit between them.
    w.box(6.6, 11.6, -16, 9.4, 13.4, 10, "steel")
    w.box(6.6, 6.6, -16, 9.4, 8.4, 10, "steel")
    w.box(7, 13.4, -16, 9, 13.8, 10, "trim")
    w.box(7, 6.2, -16, 9, 6.6, 10, "trim")
    w.box(7.4, 8.4, -15.5, 8.6, 11.6, 10, "plasma*")
    w.box(7.7, 9.4, -15.5, 8.3, 10.6, 10, "white*")
    # Spacers tie the rails together down both sides, like teeth along the open channel.
    for z in range(-15, 8, 3):
        w.box(6.7, 8.4, z, 7.3, 11.6, z + 1.2, "dark")
        w.box(8.7, 8.4, z, 9.3, 11.6, z + 1.2, "dark")
    # Thin coils clamped around the pair, heaviest toward the breech.
    for i, z in enumerate((-13, -7, -1, 5)):
        grow = 0.15 * i
        x0, x1, y0, y1 = 6.0 - grow, 10.0 + grow, 5.6 - grow, 14.4 + grow
        w.box(x0, y1 - 0.8, z, x1, y1, z + 1.6, "copper")
        w.box(x0, y0, z, x1, y0 + 0.8, z + 1.6, "copper")
        w.box(x0, y0, z, x0 + 0.7, y1, z + 1.6, "copper")
        w.box(x1 - 0.7, y0, z, x1, y1, z + 1.6, "copper")
        w.box(x0 - 0.1, y0 + 1.2, z + 0.5, x0 + 0.1, y1 - 1.2, z + 1.1, "plasma*")
        w.box(x1 - 0.1, y0 + 1.2, z + 0.5, x1 + 0.1, y1 - 1.2, z + 1.1, "plasma*")
    # Receiver, slab-sided, with the capacitors set flush into its flanks.
    w.box(5.8, 5.5, 9.5, 10.2, 14, 22.5, "body")
    w.box(6.2, 13.6, 10, 9.8, 14.4, 21, "dark")
    w.box(5.6, 7, 11, 5.8, 11.5, 21, "dark")
    w.box(10.2, 7, 11, 10.4, 11.5, 21, "dark")
    for z in (12, 15, 18):
        w.box(5.5, 8.6, z, 5.7, 9.8, z + 2, "plasma*")
        w.box(10.3, 8.6, z, 10.5, 9.8, z + 2, "plasma*")
    # The diamond magazine, lit from inside.
    w.box(6.5, 1.5, 10.5, 9.5, 5.5, 15, "dark")
    w.c(8, 3.5, 10.4, 2, 2, 0.4, "gem*", ("x", 0, (8, 3.5, 10.4)))
    w.c(6.45, 3.5, 12.75, 0.2, 2.4, 2.4, "gem*")
    w.c(9.55, 3.5, 12.75, 0.2, 2.4, 2.4, "gem*")
    # Grip, raked back behind the magazine, and a stock in line with the receiver.
    w.box(6.8, 0, 17, 9.2, 5.8, 20, "rubber", ("x", -22.5, (8, 5.8, 18.5)))
    w.box(6.6, 5, 16, 9.4, 5.5, 20.5, "dark")
    w.box(6.9, 11.6, 22.5, 9.1, 13.2, 29.5, "dark")
    w.box(6.9, 6.6, 22.5, 9.1, 7.8, 29.5, "dark")
    w.box(7.2, 7.8, 25, 8.8, 11.6, 26, "dark")
    w.box(6.6, 5.5, 29.5, 9.4, 13.8, 32, "body")
    w.box(6.8, 13.8, 26, 9.2, 14.4, 32, "dark")
    # Scope on its mount, back over the receiver.
    w.box(7.2, 14.4, 11, 8.8, 14.8, 19, "dark")
    w.box(6.8, 14.8, 8.5, 9.2, 17.2, 21.5, "body")
    w.box(6.5, 14.5, 7.5, 9.5, 17.5, 9.5, "dark")
    w.box(7, 15, 7.4, 9, 17, 7.6, "plasma*")
    w.box(7, 15, 21.4, 9, 17, 21.6, "white*")
    # A gem set in the breech.
    w.c(8, 14.6, 6.5, 1.4, 0.6, 1.4, "gem*")
    return w


def frostmaw():
    w = Weapon("frostmaw", {
        "shaft": (70, 122, 170), "dark": (30, 60, 96), "ice": (176, 228, 246, 0.04), "frost": (222, 244, 252, 0.03), "wrap": (34, 48, 74),
        "gem*": (120, 232, 255, 0.04), "topaz*": (255, 214, 118, 0.04),
    }, (8, -4, 8), hand=1.05)
    w.c(8, -14.5, 8, 2, 2.4, 2, "ice")
    w.c(8, -16, 8, 1, 1.2, 1, "gem*")
    w.c(8, 4, 8, 1.5, 34, 1.5, "shaft")
    w.c(8, -4, 8, 1.9, 9, 1.9, "wrap")
    for y in (-8, -4, 0):
        w.c(8, y, 8, 2.2, 0.5, 2.2, "ice")
    # Ice growing along the shaft.
    for y, side in ((6, 1), (10, -1), (14, 1)):
        o = (8, y, 8)
        w.box(8, y, 7.5, 8 + side * 3, y + 0.9, 8.5, "ice", ("z", 45 * side, o))
    # The head: a collar, a topaz, and three prongs of ice.
    w.c(8, 20.5, 8, 3.6, 2.4, 3.2, "dark")
    w.c(8, 20.5, 8, 2.2, 2.2, 3.6, "topaz*")
    w.c(8, 22.3, 8, 11, 1.6, 1.6, "ice")
    w.c(8, 26, 8, 2, 6, 1.2, "frost")
    w.c(8, 30, 8, 1.3, 2.6, 1, "frost")
    w.c(8, 31.8, 8, 0.6, 1.2, 0.7, "gem*")
    w.c(8, 26, 8, 0.6, 7, 1.3, "gem*")
    for x, side in ((2.8, -1), (13.2, 1)):
        w.c(x, 25.5, 8, 1.5, 5, 1.1, "frost")
        w.c(x, 29, 8, 0.9, 2.4, 0.9, "frost")
        w.c(x, 30.6, 8, 0.45, 1, 0.6, "gem*")
        o = (8 + side * 3, 22, 8)
        w.box(8 + side * 3 - 0.6, 22, 7.5, 8 + side * 3 + 0.6, 25.5, 8.5, "ice", ("z", -22.5 * side, o))
    return w


def helioscope():
    # A spyglass of the simplest kind: a square of glass in a square gold frame, on a handle. The frame's bars are as deep
    # as they are wide, and the handle and its pommel are turned 45 degrees about their length. HELIO_* in client/gun
    # follow the frame and the grip.
    w = Weapon("helioscope", {
        "gold": (244, 196, 88), "glass": (214, 230, 236, 0.02, 70), "handle": (84, 52, 30),
    }, (8, 1.5, 8), hand=0.9)
    w.box(2, 17.5, 7.25, 14, 19, 8.75, "gold")
    w.box(2, 7, 7.25, 14, 8.5, 8.75, "gold")
    w.box(2, 8.5, 7.25, 3.5, 17.5, 8.75, "gold")
    w.box(12.5, 8.5, 7.25, 14, 17.5, 8.75, "gold")
    w.box(3.5, 8.5, 7.8, 12.5, 17.5, 8.2, "glass")
    # A gold collar where the handle meets the frame, in line with the frame's bottom bar but a little wider than it is
    # tall and turned 45 degrees with the handle, so the handle can be as thick as the frame's bars.
    w.box(7, 7, 7, 9, 8.5, 9, "gold", ("y", 45, (8, 7.75, 8)))
    w.box(7.25, -4, 7.25, 8.75, 7, 8.75, "handle", ("y", 45, (8, 1.5, 8)))
    w.box(6.9, -6.2, 6.9, 9.1, -4, 9.1, "gold", ("y", 45, (8, -5.1, 8)))
    # Put to the eye in third person (drawn as the game draws its spyglass, at the head; see PlayerItemInHandLayerMixin):
    # the middle of the glass just before the face, turned 45 degrees with the handle down toward the hand.
    w.extra_display["head"] = {"rotation": [0, 0, 45], "translation": [2.83, -2.83, -8.8], "scale": [0.8, 0.8, 0.8]}
    return w


def event_horizon():
    w = Weapon("event_horizon", {
        "hull": (46, 36, 66, 0.08), "dark": (22, 18, 32), "trim": (112, 94, 142), "rubber": (20, 18, 24),
        "void*": (150, 60, 240, 0.05), "crystal": (168, 108, 226, 0.05), "hot*": (226, 180, 255, 0.03), "black": (6, 4, 10, 0.01),
    }, (8, 2.5, 11.5), kind="gun", hand=0.55)  # Gun.EVENT_HORIZON in client/gun follows this
    # A long launch tube, with its reinforcing bands and flared ends.
    w.box(4, 5, -13, 12, 13, 27, "hull")
    w.box(3.4, 4.4, -15.5, 12.6, 13.6, -12.5, "trim")
    w.box(3.6, 4.6, 26.5, 12.4, 13.4, 31.5, "trim")
    for z in (-5, 3, 11, 19):
        w.box(3.7, 4.7, z, 12.3, 13.3, z + 1.2, "dark")
    # The muzzle looks like a way in.
    w.box(5, 6, -15.6, 11, 12, -15.5, "black")
    w.box(5.8, 6.8, -15.7, 10.2, 11.2, -15.6, "void*")
    w.box(6.9, 7.9, -15.8, 9.1, 10.1, -15.7, "black")
    w.box(5.2, 6.2, 31.5, 10.8, 11.8, 31.6, "dark")
    # Lit stripes down the sides.
    for x0, x1 in ((3.9, 4.0), (12.0, 12.1)):
        w.box(x0, 8.4, -11, x1, 9.6, 26, "void*")
    # Amethyst growing out of the tube, clear of the scope.
    for z, x, angle, height in ((-10, 6.5, 22.5, 4), (-5, 9.5, -22.5, 5), (0, 7.5, 0, 3.4), (8, 10, -22.5, 3.6), (21, 9, -22.5, 3)):
        o = (x, 13, z)
        w.box(x - 0.9, 12.6, z - 0.9, x + 0.9, 12.6 + height, z + 0.9, "crystal", ("z", angle, o))
        w.box(x - 0.4, 12.6 + height, z - 0.4, x + 0.4, 13.6 + height, z + 0.4, "hot*", ("z", angle, o))
    # Grips: a pistol grip under the middle, a fore grip ahead of it.
    w.box(7, 0, 10, 9, 5, 13, "rubber", ("x", -22.5, (8, 5, 11.5)))
    w.box(7, 1, -1, 9, 5, 1.5, "rubber")
    # The scope, on the tube's upper left: a bracket, the tube of the sight, and its lenses.
    w.box(3.2, 10, 7, 4.2, 12, 11, "dark")
    w.box(1.2, 11.6, 4.5, 3.8, 14.4, 14.5, "dark")
    w.box(0.9, 11.3, 3.5, 4.1, 14.7, 4.5, "trim")
    w.box(0.9, 11.3, 14.5, 4.1, 14.7, 15.5, "trim")
    w.box(1.6, 12, 3.4, 3.4, 14, 3.5, "void*")
    w.box(1.6, 12, 15.5, 3.4, 14, 15.6, "hot*")
    return w


def singularity_missile():
    w = Weapon("singularity_missile", {
        "hull": (58, 46, 82), "trim": (124, 104, 156), "void*": (150, 60, 240, 0.05), "hot*": (226, 180, 255, 0.03), "crystal": (168, 108, 226, 0.05),
    }, (8, 8, 8))
    # A proper warhead: over two blocks long, nose along +Y.
    w.c(8, 6, 8, 7, 24, 7, "hull")
    w.c(8, 20.5, 8, 5, 5, 5, "crystal")
    w.c(8, 25, 8, 3, 4, 3, "hot*")
    w.c(8, 28, 8, 1.4, 2, 1.4, "hot*")
    for y in (15, 7, -3):
        w.c(8, y, 8, 7.6, 1.4, 7.6, "trim")
    w.c(8, -7, 8, 4.6, 2, 4.6, "trim")
    w.c(8, -8.2, 8, 3.2, 0.4, 3.2, "void*")
    for sx, sz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        w.c(8 + sx * 5, -2, 8 + sz * 5, 4 if sx else 0.7, 8, 4 if sz else 0.7, "trim")
    for sx, sz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        w.c(8 + sx * 3.55, 6, 8 + sz * 3.55, 0.1 if sx else 1.4, 12, 0.1 if sz else 1.4, "void*")
    return w


def tectonic_breaker():
    w = Weapon("tectonic_breaker", {
        "stone": (86, 84, 84, 0.1), "stone2": (58, 56, 60, 0.1), "wood": (66, 44, 32), "wrap": (32, 24, 22), "gold": (176, 142, 72),
        "jade": (74, 150, 96, 0.06), "vein*": (92, 255, 136, 0.05), "hot*": (200, 255, 214, 0.03),
    }, (8, -6, 8), hand=1.05)
    w.c(8, -14.5, 8, 3.4, 3, 3.4, "stone2")
    w.c(8, 0, 8, 2.4, 30, 2.4, "wood")
    w.c(8, -6, 8, 2.8, 12, 2.8, "wrap")
    for y in (-11, -7, -3, 1):
        w.c(8, y, 8, 3.1, 0.6, 3.1, "gold")
    w.c(8, 13.5, 8, 4.4, 4, 4.4, "gold")
    # A head like a block of the world's crust, jade set in each striking face.
    w.box(-3, 16, 2.5, 19, 30, 13.5, "stone")
    w.box(-6, 17.5, 3.5, -3, 28.5, 12.5, "stone2")
    w.box(19, 17.5, 3.5, 22, 28.5, 12.5, "stone2")
    w.box(-7, 19, 5, -6, 27, 11, "jade")
    w.box(22, 19, 5, 23, 27, 11, "jade")
    w.box(1, 30, 4, 15, 31.5, 12, "stone2")
    w.box(4, 31.5, 5.5, 12, 32, 10.5, "jade")
    w.box(1, 14.8, 4, 15, 16, 12, "stone2")
    # Jagged chips off its top corners.
    w.box(-2, 29, 4, 2, 31, 8, "stone", ("z", 22.5, (0, 30, 6)))
    w.box(14, 29, 8, 18, 31, 12, "stone", ("z", -22.5, (16, 30, 10)))
    w.box(-6, 27, 8, -3, 30, 11, "stone2", ("z", 22.5, (-4.5, 28.5, 9.5)))
    # Veins of glowing jade through the stone, on the broad faces.
    for z0, z1 in ((2.4, 2.5), (13.5, 13.6)):
        w.box(-3, 22.5, z0, 19, 23.3, z1, "vein*")
        w.box(7.6, 16, z0, 8.4, 30, z1, "vein*")
        o = (8, 23, z0)
        w.box(8, 22.7, z0, 16, 23.3, z1, "hot*", ("z", 45, o))
        w.box(0, 22.7, z0, 8, 23.3, z1, "hot*", ("z", 45, o))
    return w


def gale_dancer():
    w = Weapon("gale_dancer", {
        "silk": (150, 214, 236, 0.04), "silk2": (112, 182, 214, 0.04), "rib": (74, 92, 112), "steel": (196, 214, 226), "white": (240, 250, 254, 0.02),
        "wrap": (36, 56, 78), "gem*": (160, 236, 255, 0.04), "wind*": (214, 248, 255, 0.03),
    }, (8, -6, 8), hand=1.05)
    pivot = (8, -2, 8)
    for i, angle in enumerate((-45, -22.5, 0, 22.5, 45)):
        lift = 0.07 * i
        rot = ("z", angle, pivot)
        w.box(3.4, 7, 7.75 + lift, 12.6, 21, 8.25 + lift, "silk" if i % 2 == 0 else "silk2", rot)
        w.box(5.2, 1, 7.8 + lift, 10.8, 7, 8.2 + lift, "silk2" if i % 2 == 0 else "silk", rot)
        w.box(3.8, 21, 7.8 + lift, 12.2, 23, 8.2 + lift, "white", rot)
        w.box(7.6, -2, 7.45 + lift, 8.4, 25, 8.55 + lift, "steel", rot)
        w.box(7.8, 25, 7.7 + lift, 8.2, 27, 8.3 + lift, "wind*", rot)
    w.c(8, -2, 8.1, 2.6, 2.6, 2.6, "steel")
    w.c(8, -2, 8.1, 1.4, 1.4, 3, "gem*")
    w.c(8, -7, 8.1, 2, 8, 2, "wrap")
    for y in (-10, -7, -4):
        w.c(8, y, 8.1, 2.3, 0.5, 2.3, "steel")
    w.c(8, -13, 8.1, 0.7, 4.4, 0.7, "wind*")
    return w


def last_hour():
    w = Weapon("last_hour", {
        "dark": (30, 28, 46), "gold": (214, 176, 96), "brass": (160, 124, 66), "steel": (204, 206, 224), "ink": (18, 16, 26, 0.02),
        "gem*": (226, 210, 255, 0.04), "hot*": (250, 246, 255, 0.02), "wrap": (56, 40, 72),
    }, (8, -5, 8), hand=1.05)
    w.c(8, -15, 8, 2.4, 2, 2.4, "gold")
    w.c(8, -0.5, 8, 1.9, 28, 1.9, "dark")
    w.c(8, -5, 8, 2.2, 11, 2.2, "wrap")
    for y in (-10.5, -5, 0.5, 6, 10):
        w.c(8, y, 8, 2.4, 0.6, 2.4, "gold")
    # The great gear at the hub.
    hub = (8, 15, 8)
    w.c(8, 15, 8, 8.4, 8.4, 1.6, "brass")
    w.c(8, 15, 8, 8.4, 8.4, 1.6, "brass", ("z", 45, hub))
    w.c(8, 15, 8, 9.6, 2.2, 1.2, "gold")
    w.c(8, 15, 8, 2.2, 9.6, 1.2, "gold")
    w.c(8, 15, 8, 9.6, 2.2, 1.2, "gold", ("z", 45, hub))
    w.c(8, 15, 8, 2.2, 9.6, 1.2, "gold", ("z", 45, hub))
    w.c(8, 15, 8, 5, 5, 1.9, "ink")
    w.c(8, 15, 8, 2.6, 2.6, 2.3, "gem*")
    # The minute hand is the blade: a shaft, a spade of steel, a long point.
    w.c(8, 21, 8, 1.5, 8, 1, "gold")
    w.c(8, 26, 8, 5.2, 5.2, 1, "steel", ("z", 45, (8, 26, 8)))
    w.c(8, 26, 8, 3.4, 3.4, 1.15, "ink", ("z", 45, (8, 26, 8)))
    w.c(8, 26, 8, 1.6, 1.6, 1.3, "gem*", ("z", 45, (8, 26, 8)))
    w.c(8, 31, 8, 1.4, 2.6, 0.9, "steel")
    w.c(8, 32, 8, 0.6, 1, 0.8, "hot*")
    # The hour hand, shorter, sets the cutting edge off to one side.
    w.box(7.3, 15, 7.5, 8.7, 25, 8.5, "steel", ("z", 45, hub))
    w.box(7.6, 25, 7.6, 8.4, 28, 8.4, "hot*", ("z", 45, hub))
    # A weight on the short end of the minute hand.
    w.c(8, 8.5, 8, 4.4, 1.2, 1.1, "gold")
    return w


ALL = [starcaster, apocalypse_blade, void_reaper, diamondback, frostmaw, helioscope, event_horizon, tectonic_breaker, gale_dancer, last_hour]


# ---------------------------------------------------------------------- output

def write(weapon):
    model_path = os.path.join(ROOT, "models", "item", weapon.name + ".json")
    with open(model_path, "w", encoding="utf8", newline="\n") as out:
        json.dump(weapon.model(), out, separators=(",", ":"))
        out.write("\n")
    texture_path = os.path.join(ROOT, "textures", "item", "forged", weapon.name + ".png")
    os.makedirs(os.path.dirname(texture_path), exist_ok=True)
    weapon.texture().save(texture_path, optimize=True)


def render(weapon, display, pixels):
    """A small orthographic painter's-algorithm render of one display transform, to check shapes by eye."""
    image = Image.new("RGBA", (pixels, pixels), (58, 58, 64, 255))
    draw = ImageDraw.Draw(image)
    m = matrix(display["rotation"])
    s = display["scale"][0]
    t = display["translation"]
    unit = pixels / 16
    faces = []
    for frm, to, mat, rot in weapon.boxes:
        color = weapon.palette[mat][:3]
        xs, ys, zs = (frm[0], to[0]), (frm[1], to[1]), (frm[2], to[2])
        sides = [((0, 0, 0), (1, 0, 0), (1, 1, 0), (0, 1, 0), 0.8), ((0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1), 0.8),
                 ((0, 0, 0), (0, 1, 0), (0, 1, 1), (0, 0, 1), 0.6), ((1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1), 0.6),
                 ((0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1), 1.0), ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1), 0.5)]
        for *corners, light in sides:
            points = []
            for c in corners:
                p = element_point((xs[c[0]], ys[c[1]], zs[c[2]]), rot)
                q = apply(m, (p[0] - 8, p[1] - 8, p[2] - 8))
                points.append([q[i] * s + t[i] for i in range(3)])
            glow = 1.0 if mat.endswith("*") else light
            depth = sum(p[2] for p in points) / 4
            faces.append((depth, [(pixels / 2 + p[0] * unit, pixels / 2 - p[1] * unit) for p in points],
                          tuple(int(v * glow) for v in color)))
    for _, polygon, color in sorted(faces, key=lambda f: f[0]):
        draw.polygon(polygon, fill=color)
    return image


def preview(path):
    weapons = [fn() for fn in ALL] + [singularity_missile()]
    size = 192
    sheet = Image.new("RGBA", (size * len(weapons), size * 2), (40, 40, 44, 255))
    for i, weapon in enumerate(weapons):
        display = weapon.display()
        sheet.paste(render(weapon, display["gui"], size), (i * size, 0))
        side = dict(display["gui"])
        side["rotation"] = [10, 200, 0] if weapon.kind != "gun" else [15, 150, 0]
        scale, move = weapon.fit(side["rotation"], 15)
        side["scale"], side["translation"] = [scale] * 3, move
        sheet.paste(render(weapon, side, size), (i * size, size))
    sheet.save(path)


if __name__ == "__main__":
    for fn in ALL + [singularity_missile]:
        write(fn())
    if len(sys.argv) > 1:
        preview(sys.argv[1])
    print("weapon models written")
