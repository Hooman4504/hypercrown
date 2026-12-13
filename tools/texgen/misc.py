"""Crowns, crown fragment, passive crown gems, the field manual and the Celestial Focusing Table block."""
import math

import numpy as np

from core import (Canvas, LEATHER, ramp, hexramp, GOLD, DARKGOLD, STEEL, STONE, NETHERITE, CROWN_VIOLET, WHITE, sparkle, scale_pts,
                  regular)
from gems import EMBER


def crown(c, metal, jewel, side_jewel=None, style="royal", dim=False):
    """Front view of a crown: a band with points. Shared by all three crown items."""
    band = c.poly_mask([(3, 18), (29, 18), (29, 26), (3, 26)])
    if style == "royal":
        pts = [(3, 18), (3, 8), (8.5, 14), (11, 6), (16, 12.5), (21, 6), (23.5, 14), (29, 8), (29, 18)]
        c.paint(c.poly_mask([(3, 18.5)] + pts[1:-1] + [(29, 18.5)]), metal, 3)
        # inner shadow of the back of the crown seen through the points
        c.shade(c.poly_mask([(8.5, 14.5), (11, 9), (16, 14), (21, 9), (23.5, 14.5), (23.5, 18.5), (8.5, 18.5)]), 2)
        c.shade(c.poly_mask([(3, 18), (3, 8), (5.5, 11), (5.5, 18)]), 4)
        beads = [(3.2, 6.8), (11, 4.6), (21, 4.6), (28.8, 6.8), (16, 11.2)]
    else:  # tactical circlet: low, flat-topped battlements
        pts = [(3, 18.5), (3, 11), (8, 11), (8, 15), (12, 15), (12, 9), (20, 9), (20, 15), (24, 15), (24, 11),
               (29, 11), (29, 18.5)]
        c.paint(c.poly_mask(pts), metal, 3)
        c.shade(c.poly_mask([(3, 18.5), (3, 11), (5, 11), (5, 18.5)]), 4)
        c.shade(c.poly_mask([(12, 9), (14, 9), (14, 15), (12, 15)]), 4)
        c.shade(c.poly_mask([(18, 9), (20, 9), (20, 15), (18, 15)]), 2)
        c.shade(c.poly_mask([(27, 11), (29, 11), (29, 18.5), (27, 18.5)]), 2)
        beads = []
    c.paint(band, metal, 3)
    c.shade(c.poly_mask([(3, 18), (29, 18), (29, 19.5), (3, 19.5)]), 5)
    c.shade(c.poly_mask([(3, 24.5), (29, 24.5), (29, 26), (3, 26)]), 1)
    c.shade(c.poly_mask([(3, 19.5), (5, 19.5), (5, 24.5), (3, 24.5)]), 4)
    c.shade(c.poly_mask([(27, 19.5), (29, 19.5), (29, 24.5), (27, 24.5)]), 2)
    for x, y in beads:
        c.dome(c.ellipse_mask(x, y, 1.9, 1.9), metal, x, y, 1.9, 1.9, lo=2, hi=5)
    # centre jewel
    jm = c.poly_mask([(16, 17.5), (19.5, 22), (16, 26.5), (12.5, 22)])
    c.dome(jm, jewel, 16, 22, 3.5, 4.5, lo=1 if dim else 2, hi=3 if dim else 5)
    if not dim:
        c.px(15, 20, jewel, 5)
    if side_jewel is not None:
        for x in (8, 24):
            m = c.ellipse_mask(x, 22, 1.8, 1.8)
            c.dome(m, side_jewel, x, 22, 1.8, 1.8, lo=1 if dim else 2, hi=3 if dim else 5)


# The Hypercrown's icon at 16x16, pixel by pixel: four pointed spikes over a band, each spike's tip on its outer side and
# its long slope running in toward the middle (leaning outward, as the crown's own points do), a violet stone in the
# middle of the band and a side stone each side. Digits are the metal's shade (5 lit, 1 deep); j/J a
# side stone, v/V/w/W the middle one. Mirrored about the middle, lit from the left.
CROWN_ROWS = [
    "................",
    "................",
    "................",
    "....5......4....",
    ".5..54....43..3.",
    ".54.544..443.43.",
    ".54444443333332.",
    ".54444443333332.",
    ".54444443333332.",
    ".55555555555555.",
    ".444j44vV33j332.",
    ".444J44wW33J332.",
    ".11111111111111.",
    "................",
    "................",
    "................",
]


def _crown_icon(metal, side):
    c = Canvas()
    legend = {str(lv): (metal, lv) for lv in range(1, 6)}
    legend.update({"j": (side, 5), "J": (side, 2), "v": (CROWN_VIOLET, 5), "V": (CROWN_VIOLET, 4),
                   "w": (CROWN_VIOLET, 3), "W": (CROWN_VIOLET, 2)})
    c.grid(CROWN_ROWS, legend)
    return c.render()


def hypercrown():
    return _crown_icon(GOLD, ramp(0.60, 0.85, 0.5))


def hypercrown_netherite():
    """The Hypercrown in its netherite skin: the same crown, dark, with gold side stones."""
    return _crown_icon(NETHERITE, GOLD)


def tactical_crown():
    c = Canvas()
    crown(c, STEEL, ramp(0.58, 0.85, 0.5), side_jewel=GOLD, style="tactical")
    sparkle(c, 5, 8, size=1)
    return c.render()


ABYSS = hexramp("#04141c", "#0a2c3a", "#12505e", "#1f8088", "#49b8ae", "#b4f2dc")
ABYSS_IRIS = hexramp("#2a0d04", "#6a2108", "#b04a0e", "#e8861c", "#ffc24a", "#fff0b0")
SCULK = hexramp("#02080c", "#05161d", "#0a2a34", "#0f4250", "#1a6470", "#38a0a4")
SCULK_GLOW = hexramp("#03303a", "#0a5c66", "#12939a", "#29d6d0", "#8af6ec", "#e6fffb")


def abyssal_eye():
    """The Elder Guardian's eye: a prismarine orb with a slit pupil in an orange iris, and three broken spines."""
    c = Canvas()
    # The three broken spines, a pixel or two each (pixel positions).
    for x, y, lv in ((8, 0, 4), (8, 1, 3), (2, 3, 4), (3, 4, 3), (13, 3, 4), (12, 4, 3)):
        c.pixel(x, y, ABYSS_IRIS, lv)
    orb = c.ellipse_mask(16, 17, 11.5, 11.5)
    c.dome(orb, ABYSS, 16, 17, 11.5, 11.5, lo=1, hi=5)
    iris = c.ellipse_mask(16, 17, 6.6, 6.6)
    c.dome(iris, ABYSS_IRIS, 16, 17, 6.6, 6.6, lo=2, hi=5)
    for y in range(7, 11):  # the slit pupil
        c.pixel(8, y, ABYSS, 0)
    c.pixel(6, 6, WHITE, 5)
    return c.render()


def sculk_heart():
    """The Warden's heart: a dark sculk heart, split by glowing veins around a bright core."""
    c = Canvas()
    shape = [(16, 28.5), (4.5, 16.5), (3.5, 11), (6, 6.5), (10.5, 4.5), (14, 6), (16, 9), (18, 6), (21.5, 4.5), (26, 6.5),
             (28.5, 11), (27.5, 16.5)]
    heart = c.poly_mask(shape)
    c.dome(heart, SCULK, 15, 14, 14, 15, lo=1, hi=4)
    # One-pixel veins out of a bright core (pixel positions).
    for x, y in ((6, 6), (5, 5), (10, 6), (11, 5), (8, 10), (8, 11), (7, 12)):
        if heart[y, x]:
            c.pixel(x, y, SCULK_GLOW, 4)
    c.dome(c.ellipse_mask(16, 16, 2.6, 2.6), SCULK_GLOW, 16, 16, 2.6, 2.6, lo=3, hi=5)
    return c.render()


def apex_core():
    """The three boss drops fused: a white star core in a gold cage, banded with the eye's teal and the heart's glow."""
    c = Canvas()
    outer = regular(8, 16, 16, 14.5, 14.5, math.pi / 8)
    inner = regular(8, 16, 16, 10.5, 10.5, math.pi / 8)
    c.facets(outer, inner, GOLD)
    c.dome(c.ellipse_mask(16, 16, 9.6, 9.6), SCULK, 16, 16, 9.6, 9.6, lo=1, hi=4)
    c.dome(c.ellipse_mask(16, 16, 7.2, 7.2), ABYSS, 16, 16, 7.2, 7.2, lo=2, hi=5)
    star = [(16, 8.5), (17.8, 14.2), (23.5, 16), (17.8, 17.8), (16, 23.5), (14.2, 17.8), (8.5, 16), (14.2, 14.2)]
    c.paint(c.poly_mask(star), WHITE, 4)
    c.dome(c.ellipse_mask(16, 16, 2.6, 2.6), WHITE, 16, 16, 2.6, 2.6, lo=4, hi=5)
    for x, y in ((16, 3), (29, 16), (16, 29), (3, 16)):
        c.dome(c.ellipse_mask(x, y, 1.7, 1.7), SCULK_GLOW, x, y, 1.7, 1.7, lo=3, hi=5)
    sparkle(c, 24, 7, size=1)
    return c.render()


def crown_gem(hue, emblem, sat=0.75, light=0.48):
    """Passive crown gems: a round cabochon in the shared gold hex bezel, with a light emblem (its pixels at 16x16)."""
    c = Canvas()
    bezel = regular(6, 16, 16, 14.5, 14.5, math.pi / 6)
    inner = regular(6, 16, 16, 11.5, 11.5, math.pi / 6)
    c.facets(bezel, inner, GOLD)
    m = ramp(hue, sat, light)
    stone = c.ellipse_mask(16, 16, 10.2, 10.2)
    c.dome(stone, m, 16, 16, 10.2, 10.2, lo=1, hi=5)
    for x, y in emblem:
        c.pixel(x, y, WHITE, 4)
    c.pixel(5, 4, WHITE, 5)
    return c.render()


def _line(pts):
    out = []
    for (x1, y1), (x2, y2) in zip(pts[:-1], pts[1:]):
        n = max(abs(x2 - x1), abs(y2 - y1))
        for i in range(n + 1):
            out.append((round(x1 + (x2 - x1) * i / n), round(y1 + (y2 - y1) * i / n)))
    return out


def strider_gem():
    # Two chevrons, pointing on.
    return crown_gem(0.40, [(5, 6), (6, 7), (7, 8), (6, 9), (5, 10), (8, 6), (9, 7), (10, 8), (9, 9), (8, 10)])


def bulwark_gem():
    # A shield, its middle marked.
    return crown_gem(0.58, [(6, 5), (7, 5), (8, 5), (9, 5), (10, 5), (6, 6), (10, 6), (6, 7), (10, 7), (7, 8), (9, 8),
                            (8, 9), (8, 6), (8, 7)], sat=0.6)


def edge_gem():
    # A blade on the slant, with its guard.
    return crown_gem(0.995, [(10, 5), (9, 6), (8, 7), (7, 8), (6, 9), (5, 8), (7, 10), (5, 10)], light=0.45)


def gravity_gem():
    # An arrow down onto the ground.
    return crown_gem(0.77, [(8, 5), (8, 6), (8, 7), (8, 8), (8, 9), (6, 7), (7, 8), (9, 8), (10, 7), (6, 11), (7, 11),
                            (8, 11), (9, 11), (10, 11)])


def _edge_distance(c, a, b):
    """Each pixel centre's distance (in units) from the line through a and b."""
    ax, ay = a
    bx, by = b
    length = ((bx - ax) ** 2 + (by - ay) ** 2) ** 0.5
    return abs((c.cx - ax) * (by - ay) - (c.cy - ay) * (bx - ax)) / length


def crown_manual():
    """The Crown Field Manual: a book lying flat, seen from above at an angle as Minecraft's own books are: a diamond of
    purple cover with a gold crown on it, the edges of its pages a pale V along its lower sides, its back board under."""
    c = Canvas()
    cover = ramp(0.80, 0.55, 0.46)
    pages = hexramp("#3a2f28", "#8a7a66", "#b9a88e", "#dccbb0", "#efe2c9", "#fff8e8")
    left, top, right, bottom = (1, 10), (18, 2), (31, 11), (14, 20)  # the cover's corners
    corners = [left, top, right, bottom]

    def dropped(dy):
        return [(x, y + dy) for x, y in corners]

    c.paint(c.poly_mask(dropped(6)), cover, 1)  # the back board
    c.paint(c.poly_mask(dropped(4)), pages, 4)  # the page edges
    face = c.poly_mask(corners)
    c.paint(face, cover, 3)
    # Lit from the upper left: a bright rim along the upper-left edge, a shaded one along the lower-right.
    c.shade(face & (_edge_distance(c, left, top) < 3), 4)
    c.shade(face & (_edge_distance(c, right, bottom) < 3), 2)
    # The crown on the cover (pixel positions).
    for x in (6, 8, 10):
        c.pixel(x, 5, GOLD, 5)
    for x in range(6, 11):
        c.pixel(x, 6, GOLD, 4)
    for x in range(7, 10):
        c.pixel(x, 7, GOLD, 2)
    return c.render()


# ---------------------------------------------------------------------- block (16x16)
OBSIDIAN = hexramp("#06040b", "#0f0a18", "#1a1228", "#271b3a", "#38284f", "#4c3a68")


def _speckle(c, mask, seed, levels=(1, 2, 3), weight=(0.25, 0.5, 0.25)):
    rng = np.random.default_rng(seed)
    vals = rng.choice(levels, size=mask.shape, p=weight)
    c.lvl[mask] = vals[mask]


def table_top():
    c = Canvas(16)
    all_ = np.ones((16, 16), bool)
    c.paint(all_, OBSIDIAN, 2)
    _speckle(c, all_, 3)
    ring = c.ellipse_mask(8, 8, 6.5, 6.5) & ~c.ellipse_mask(8, 8, 5.4, 5.4)
    c.paint(ring, GOLD, 3)
    c.shade(ring & (c.cy < 8), 4)
    star = c.poly_mask([(8, 3.5), (9, 7), (12.5, 8), (9, 9), (8, 12.5), (7, 9), (3.5, 8), (7, 7)])
    c.paint(star, ramp(0.60, 0.85, 0.5), 4)
    c.px(8, 8, WHITE, 5)
    c.px(7, 7, ramp(0.60, 0.85, 0.5), 5)
    # gold rim
    edge = ~c.poly_mask([(1, 1), (15, 1), (15, 15), (1, 15)])
    c.paint(edge, GOLD, 3)
    c.shade(edge & ((c.cy < 1) | (c.cx < 1)), 4)
    return c.render(outline=False, inner_edges=False)


def table_side(front=False):
    c = Canvas(16)
    all_ = np.ones((16, 16), bool)
    c.paint(all_, OBSIDIAN, 2)
    _speckle(c, all_, 7 if front else 11)
    top = c.cy < 3
    c.paint(top, GOLD, 3)
    c.shade(c.cy < 1, 4)
    c.shade((c.cy > 2) & top, 2)
    foot = c.cy > 14
    c.paint(foot, GOLD, 2)
    violet = ramp(0.78, 0.9, 0.5)
    if front:
        lens = c.ellipse_mask(8, 8.5, 3.6, 3.6)
        c.paint(lens & ~c.ellipse_mask(8, 8.5, 2.6, 2.6), GOLD, 3)
        core = c.ellipse_mask(8, 8.5, 2.6, 2.6)
        c.dome(core, ramp(0.60, 0.85, 0.5), 8, 8.5, 2.6, 2.6, lo=2, hi=5)
    else:
        for x, y in ((3, 5), (3, 6), (4, 7), (4, 8), (5, 9), (11, 6), (12, 7), (12, 8), (11, 9), (11, 10), (12, 11)):
            c.px(x, y, violet, 3 if (x + y) % 2 else 4)
    return c.render(outline=False, inner_edges=False)


def table_bottom():
    c = Canvas(16)
    all_ = np.ones((16, 16), bool)
    c.paint(all_, OBSIDIAN, 2)
    _speckle(c, all_, 19, levels=(0, 1, 2), weight=(0.15, 0.55, 0.3))
    return c.render(outline=False, inner_edges=False)


UPGRADE_AMETHYST = ramp(0.78, 0.62, 0.5)
UPGRADE_ECHO = hexramp("#03222a", "#06404c", "#0b6470", "#139aa0", "#4fd8d0", "#c8fff6")
UPGRADE_STAR = hexramp("#1c1630", "#2e2650", "#4a4380", "#7a72c0", "#b8b2ee", "#f4f2ff")


def crown_upgrader(tier):
    """Crown Upgraders I to III: a pointed plaque (gold for I, netherite trimmed with gold for II and III) holding a stone
    of what it is made from (amethyst, echo, a nether star's light), a crown on it over rising chevrons, one per tier."""
    c = Canvas()
    frame = GOLD if tier == 1 else NETHERITE
    field = {1: UPGRADE_AMETHYST, 2: UPGRADE_ECHO, 3: UPGRADE_STAR}[tier]
    outer = [(16, 1.5), (28.5, 8), (28.5, 22.5), (16, 30.5), (3.5, 22.5), (3.5, 8)]
    inner = [(16, 5), (25.5, 10), (25.5, 21), (16, 27.2), (6.5, 21), (6.5, 10)]
    c.facets(outer, inner, frame)
    stone = inner
    if tier >= 2:
        # a gold rim inside the netherite
        c.paint(c.poly_mask(inner), GOLD, 4)
        stone = scale_pts(inner, 0.86, cy=16.1)
        c.shade(c.poly_mask(inner) & ~c.poly_mask(stone) & (c.cy > 17), 2)
    c.dome(c.poly_mask(stone), field, 16, 15.5, 10, 12, lo=1, hi=4)
    # the crown, three points over a band (pixel positions)
    for x in (6, 8, 10):
        c.pixel(x, 4, GOLD, 5)
    for x in range(6, 11):
        c.pixel(x, 5, GOLD, 4)
        c.pixel(x, 6, GOLD, 2)
    # the arches, one per tier, rising
    for i in range(tier):
        r = 12 - 2 * i
        for x, y in ((6, r), (7, r - 1), (8, r - 1), (9, r - 1), (10, r)):
            c.pixel(x, y, WHITE, 5 if i == tier - 1 else 4)
    if tier == 3:
        sparkle(c, 26, 5, size=1)
    return c.render()


HYPERSWAP_RAINBOW = [hexramp(*c) for c in (
    ("#3a0610", "#6e0c1c", "#a8162a", "#e0283c", "#ff5a64", "#ffb0b0"),
    ("#3a1606", "#70300a", "#b0520e", "#ec7a18", "#ffa63c", "#ffd8a0"),
    ("#3a3006", "#6e5c0a", "#b09612", "#ecd02a", "#fff060", "#fffac0"),
    ("#06300e", "#0c5a1c", "#16922e", "#2ccc4a", "#6cf07c", "#c8ffc8"),
    ("#061a3a", "#0c346e", "#1658b0", "#2a86ec", "#64b4ff", "#c0e0ff"),
    ("#1e0a3a", "#38126e", "#5a1eb0", "#8636ec", "#b070ff", "#e0c8ff"),
)]


def hyperswap_module():
    """The Hyperswap Module: a USB drive held point up to the right, a netherite body capped and collared in gold, a
    steel plug with its two holes, a rainbow down its back half and an upright gold crown in front of it."""
    c = Canvas()
    o = (5.0, 27.0)
    d = (1 / math.sqrt(2), -1 / math.sqrt(2))   # along the drive, toward the plug
    n = (-1 / math.sqrt(2), -1 / math.sqrt(2))  # across it, toward the upper left (the lit side)

    def p(u, v):
        return (o[0] + u * d[0] + v * n[0], o[1] + u * d[1] + v * n[1])

    def rect(u0, u1, w):
        return c.poly_mask([p(u0, -w), p(u1, -w), p(u1, w), p(u0, w)])

    V = (c.cx - o[0]) * n[0] + (c.cy - o[1]) * n[1]

    def lit(base, up, down):
        return lambda x, y: (base + (V > up) * 1 - (V < down) * 1 + 0 * x).astype(int)

    c.paint(rect(21, 30.5, 3.6), STEEL, lit(3, 1.2, -1.2))
    for v in (1.6, -1.6):
        c.px(*p(26.0, v), NETHERITE, 0)
    body = rect(-1, 21, 5.0)
    c.paint(body, NETHERITE, lit(3, 3, -3))
    gold = lambda x, y: (3 + (V > 2.5) * 2 - (V < -2.5) * 1 + 0 * x).astype(int)
    c.paint(rect(20.2, 21.8, 5.4), GOLD, gold)
    c.paint(rect(-1.5, 0.5, 5.0), GOLD, gold)
    for i, mat in enumerate(HYPERSWAP_RAINBOW):
        v1 = 4.3 - i * 1.43
        c.paint(rect(0.8, 7.4, 5) & (V <= v1) & (V > v1 - 1.43), mat, 4 if i < 2 else 3)
    cx, cy = p(12.4, -0.6)
    X, Y = int(cx * c.k), int(cy * c.k)
    for (dx, dy), lv in {(-2, -2): 5, (0, -2): 5, (2, -2): 5, (-2, -1): 4, (-1, -1): 4, (0, -1): 5, (1, -1): 4, (2, -1): 4,
                         (-2, 0): 3, (-1, 0): 3, (0, 0): 3, (1, 0): 3, (2, 0): 2}.items():
        c.pixel(X + dx, Y + dy, GOLD, lv)
    return c.render()



COPPER = hexramp("#3a1a0e", "#6a3018", "#9c4a26", "#c46a3a", "#e48e5a", "#ffc8a0")
TABLET_SCREEN = hexramp("#03100e", "#06201c", "#0b3a32", "#13665a", "#3fb8a4", "#c8fff2")
REDSTONE = hexramp("#2a0202", "#5a0606", "#8e0c0c", "#c81818", "#ff4a3a", "#ffb0a0")
ENDER = hexramp("#02100e", "#052824", "#0b4a40", "#147a66", "#3cb898", "#b4f4e0")


def tracker_tablet():
    """The Tracker Tablet: a copper slate with a dark radar screen, a gold crown blip and a violet egg blip on its rings,
    and a redstone button on its chin."""
    c = Canvas()
    T, B, C = (COPPER, 4), (COPPER, 2), (COPPER, 3)
    d, r, w = (TABLET_SCREEN, 1), (TABLET_SCREEN, 3), (TABLET_SCREEN, 5)
    g, v, R = (GOLD, 5), (CROWN_VIOLET, 4), (REDSTONE, 4)
    inner = ["dddddddd", "ddrrrrdd", "drddgdrd", "rddddddr", "rddwdddr", "rddddddr", "drdddvrd", "ddrrrrdd", "dddddddd"]
    rows = ["", "", "...TTTTTTTTTT..."] + ["...T" + line + "B..." for line in inner] + ["...TCCCRRCCCB...", "...BBBBBBBBBB..."]
    c.grid(rows, {"T": T, "B": B, "C": C, "d": d, "r": r, "w": w, "g": g, "v": v, "R": R})
    return c.render()


def ender_bundle():
    """The Ender Bundle: a round leather pouch, its neck gathered and tied with gold cord, an ender pearl set in its front."""
    c = Canvas()
    body = c.ellipse_mask(16, 21.5, 11, 8.5)
    c.dome(body, LEATHER, 13, 18, 11, 8.5, lo=1, hi=4)
    neck = c.poly_mask([(12, 9), (20, 9), (19, 14.5), (13, 14.5)])
    c.paint(neck, LEATHER, 2)
    c.paint(c.ellipse_mask(16, 8.5, 6.5, 2.6), LEATHER, 4)
    c.paint(c.poly_mask([(12, 12.5), (20, 12.5), (20, 14.5), (12, 14.5)]), GOLD, 4)
    c.px(21.0, 15.0, GOLD, 3)
    c.px(22.5, 17.0, GOLD, 3)
    c.dome(c.ellipse_mask(16, 21.5, 3.6, 3.6), ENDER, 15, 20.5, 3.6, 3.6, lo=1, hi=4)
    c.px(14.5, 19.5, ENDER, 5)
    return c.render()



def hyper_enchanted_book():
    """The Hyper Enchanted Book: a book lying flat like the Crown Field Manual, its cover a deep enchanted magenta, on it
    a gold chevron rising past a gold bar (past the cap), with a spark beside it."""
    c = Canvas()
    cover = hexramp("#1a0418", "#3a0a36", "#5e1458", "#8a2280", "#b63aa8", "#e888d8")
    pages = hexramp("#3a2f28", "#8a7a66", "#b9a88e", "#dccbb0", "#efe2c9", "#fff8e8")
    left, top, right, bottom = (1, 10), (18, 2), (31, 11), (14, 20)
    corners = [left, top, right, bottom]

    def dropped(dy):
        return [(x, y + dy) for x, y in corners]

    c.paint(c.poly_mask(dropped(6)), cover, 1)
    c.paint(c.poly_mask(dropped(4)), pages, 4)
    face = c.poly_mask(corners)
    c.paint(face, cover, 3)
    c.shade(face & (_edge_distance(c, left, top) < 3), 4)
    c.shade(face & (_edge_distance(c, right, bottom) < 3), 2)
    # The bar (the usual cap) and the chevron rising past it (pixel positions on the 16-pixel icon).
    for x in range(6, 11):
        c.pixel(x, 7, GOLD, 3)
    for x, y, level in ((8, 3, 5), (7, 4, 5), (9, 4, 5), (6, 5, 4), (10, 5, 4)):
        c.pixel(x, y, GOLD, level)
    c.pixel(12, 4, WHITE, 5)
    return c.render()


ITEMS = {
    "hypercrown": hypercrown,
    "hypercrown_netherite": hypercrown_netherite,
    "tactical_crown": tactical_crown,
    "abyssal_eye": abyssal_eye,
    "sculk_heart": sculk_heart,
    "apex_core": apex_core,
    "strider_gem": strider_gem,
    "bulwark_gem": bulwark_gem,
    "edge_gem": edge_gem,
    "gravity_gem": gravity_gem,
    "crown_manual": crown_manual,
    "crown_upgrader_1": lambda: crown_upgrader(1),
    "crown_upgrader_2": lambda: crown_upgrader(2),
    "crown_upgrader_3": lambda: crown_upgrader(3),
    "hyperswap_module": hyperswap_module,
    "tracker_tablet": tracker_tablet,
    "ender_bundle": ender_bundle,
}
BLOCKS = {
    "celestial_focusing_table_top": table_top,
    "celestial_focusing_table_side": table_side,
    "celestial_focusing_table_front": lambda: table_side(True),
    "celestial_focusing_table_bottom": table_bottom,
}


def crown_material():
    """16x16 brushed-gold material for the 3D Hypercrown model (held and dropped)."""
    c = Canvas(16)
    all_ = np.ones((16, 16), bool)
    c.paint(all_, GOLD, 3)
    _speckle(c, all_, 23, levels=(2, 3, 4), weight=(0.2, 0.6, 0.2))
    c.shade(c.cy < 2, 4)
    c.shade(c.cy < 1, 5)
    c.shade(c.cy > 15, 2)
    return c.render(outline=False, inner_edges=False)


def crown_netherite_material():
    """The same brushed material in netherite, for the crown's netherite skin."""
    c = Canvas(16)
    all_ = np.ones((16, 16), bool)
    c.paint(all_, NETHERITE, 3)
    _speckle(c, all_, 29, levels=(2, 3, 4), weight=(0.25, 0.55, 0.2))
    c.shade(c.cy < 2, 4)
    c.shade(c.cy < 1, 5)
    c.shade(c.cy > 15, 2)
    return c.render(outline=False, inner_edges=False)


def crown_jewel_material():
    c = Canvas(16)
    all_ = np.ones((16, 16), bool)
    c.dome(all_, CROWN_VIOLET, 8, 8, 9, 9, lo=2, hi=5)
    return c.render(outline=False, inner_edges=False)


MATERIALS = {"hypercrown_gold": crown_material, "hypercrown_netherite_metal": crown_netherite_material, "hypercrown_gem": crown_jewel_material}
