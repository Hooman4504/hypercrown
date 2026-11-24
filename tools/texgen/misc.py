"""Crowns, crown fragment, passive crown gems, the field manual and the Celestial Focusing Table block."""
import math

import numpy as np

from core import (Canvas, ramp, hexramp, GOLD, DARKGOLD, STEEL, STONE, NETHERITE, CROWN_VIOLET, WHITE, sparkle,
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


def hypercrown():
    c = Canvas()
    crown(c, GOLD, CROWN_VIOLET, side_jewel=ramp(0.60, 0.85, 0.5))
    sparkle(c, 6, 4, size=1)
    return c.render()


def hypercrown_netherite():
    """The Hypercrown in its netherite skin: the same crown, dark, with gold trim for its side stones."""
    c = Canvas()
    crown(c, NETHERITE, CROWN_VIOLET, side_jewel=GOLD)
    sparkle(c, 6, 4, size=1)
    return c.render()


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
    for x0, y0, x1, y1 in ((16, 5, 16, 1), (6, 9, 2.5, 6), (26, 9, 29.5, 6)):
        c.paint(c.poly_mask([(x0 - 1.6, y0), (x1, y1), (x0 + 1.6, y0)]), ABYSS_IRIS, 3)
    orb = c.ellipse_mask(16, 17, 11.5, 11.5)
    c.dome(orb, ABYSS, 16, 17, 11.5, 11.5, lo=1, hi=5)
    iris = c.ellipse_mask(16, 17, 6.6, 6.6)
    c.dome(iris, ABYSS_IRIS, 16, 17, 6.6, 6.6, lo=2, hi=5)
    c.paint(c.poly_mask([(16, 11.5), (18.2, 17), (16, 22.5), (13.8, 17)]), ABYSS, 0)
    c.px(12, 12, WHITE, 5)
    c.px(13, 12, WHITE, 4)
    c.px(12, 13, WHITE, 4)
    return c.render()


def sculk_heart():
    """The Warden's heart: a dark sculk heart, split by glowing veins around a bright core."""
    c = Canvas()
    shape = [(16, 28.5), (4.5, 16.5), (3.5, 11), (6, 6.5), (10.5, 4.5), (14, 6), (16, 9), (18, 6), (21.5, 4.5), (26, 6.5),
             (28.5, 11), (27.5, 16.5)]
    heart = c.poly_mask(shape)
    c.dome(heart, SCULK, 15, 14, 14, 15, lo=1, hi=4)
    for pts in ([(16, 10), (15, 13), (17, 16), (15, 20), (16, 26)], [(15, 13), (11, 12), (8, 14)], [(17, 16), (21, 15), (24, 12)],
                [(15, 20), (12, 22)], [(21, 15), (22, 19)]):
        for x, y in _line(pts):
            if heart[y, x]:
                c.px(x, y, SCULK_GLOW, 4)
    c.dome(c.ellipse_mask(16, 15.5, 3.2, 3.2), SCULK_GLOW, 16, 15.5, 3.2, 3.2, lo=3, hi=5)
    c.px(9, 8, SCULK_GLOW, 3)
    c.px(23, 8, SCULK_GLOW, 3)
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
    """Passive crown gems: a round cabochon in the shared gold hex bezel, with a light emblem."""
    c = Canvas()
    bezel = regular(6, 16, 16, 14.5, 14.5, math.pi / 6)
    inner = regular(6, 16, 16, 11.5, 11.5, math.pi / 6)
    c.facets(bezel, inner, GOLD)
    m = ramp(hue, sat, light)
    stone = c.ellipse_mask(16, 16, 10.2, 10.2)
    c.dome(stone, m, 16, 16, 10.2, 10.2, lo=1, hi=5)
    for x, y in emblem:
        c.px(x, y, WHITE, 4)
    c.px(11, 10, WHITE, 5)
    c.px(12, 10, WHITE, 4)
    c.px(11, 11, WHITE, 4)
    return c.render()


def _line(pts):
    out = []
    for (x1, y1), (x2, y2) in zip(pts[:-1], pts[1:]):
        n = max(abs(x2 - x1), abs(y2 - y1))
        for i in range(n + 1):
            out.append((round(x1 + (x2 - x1) * i / n), round(y1 + (y2 - y1) * i / n)))
    return out


def strider_gem():
    return crown_gem(0.40, _line([(11, 11), (15, 16), (11, 21)]) + _line([(16, 11), (20, 16), (16, 21)]))


def bulwark_gem():
    shield = _line([(11, 11), (16, 10), (21, 11), (21, 16), (19, 19), (16, 22), (13, 19), (11, 16), (11, 11)])
    return crown_gem(0.58, shield + [(16, 13), (16, 14), (16, 15), (16, 16), (16, 17), (14, 15), (15, 15), (17, 15),
                                      (18, 15)], sat=0.6)


def edge_gem():
    return crown_gem(0.995, _line([(11, 21), (20, 12)]) + _line([(12, 21), (21, 12)]) + _line([(11, 17), (15, 21)])
                     + [(21, 11), (20, 11), (21, 12)], light=0.45)


def gravity_gem():
    arrow = _line([(16, 9), (16, 19)]) + _line([(12, 15), (16, 19), (20, 15)]) + _line([(11, 22), (21, 22)])
    return crown_gem(0.77, arrow)


def crown_manual():
    c = Canvas()
    cover = ramp(0.80, 0.55, 0.36)
    pages = hexramp("#3a2f28", "#8a7a66", "#b9a88e", "#dccbb0", "#efe2c9", "#fff8e8")
    c.paint(c.poly_mask([(7, 4), (27, 4), (27, 29), (7, 29)]), pages, 3)
    for y in range(6, 28, 2):
        c.px(26, y, pages, 2)
    c.paint(c.poly_mask([(4, 3), (25, 3), (25, 28), (4, 28)]), cover, 3)
    c.shade(c.poly_mask([(4, 3), (7, 3), (7, 28), (4, 28)]), 2)  # spine
    c.shade(c.poly_mask([(4, 3), (25, 3), (25, 4.5), (4, 4.5)]), 4)
    c.shade(c.poly_mask([(4, 26.5), (25, 26.5), (25, 28), (4, 28)]), 1)
    for y in (7, 23):
        c.paint(c.poly_mask([(4, y), (7, y), (7, y + 1.5), (4, y + 1.5)]), GOLD, 4)
    # gold corner fittings
    for x, y in ((23, 3), (23, 26)):
        c.paint(c.poly_mask([(x, y), (x + 2, y), (x + 2, y + 2), (x, y + 2)]), GOLD, 4)
    # crown emblem
    em = c.poly_mask([(10, 18), (10, 11), (12.5, 14), (15, 9.5), (17.5, 14), (20, 11), (20, 18)])
    c.paint(em, GOLD, 4)
    c.shade(c.poly_mask([(10, 16.5), (20, 16.5), (20, 18), (10, 18)]), 3)
    c.px(15, 15, CROWN_VIOLET, 5)
    c.paint(c.poly_mask([(10, 20), (20, 20), (20, 21), (10, 21)]), GOLD, 2)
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
