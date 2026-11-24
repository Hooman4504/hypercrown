"""Soul shards and the artifacts omens hand out: the same lighting and outline rules as every other item."""
import math

import numpy as np

from core import Canvas, ramp, hexramp, GOLD, STEEL, NETHERITE, WHITE, sparkle, regular

SOUL = hexramp("#0b2a33", "#145462", "#1f8a98", "#45c4cc", "#9df0ee", "#f0fffe")
DOUGH = hexramp("#3a1d0a", "#6b3a16", "#9c5e2a", "#c58a45", "#e0b06a", "#f3d79c")
CHOC = hexramp("#120703", "#25110a", "#3b1d11", "#55301d", "#6e4429", "#8a5a38")
CLOUD = hexramp("#2a3040", "#4b5568", "#727e93", "#9eaabd", "#c8d1de", "#eef2f8")
BOLT = ramp(0.14, 1.0, 0.6)
GLASS = hexramp("#1d2a38", "#3a5266", "#5f8198", "#93b4c8", "#c6dce8", "#f2fbff")
RED = ramp(0.99, 0.85, 0.5)
SKY = ramp(0.57, 0.75, 0.62)
CHICK = ramp(0.14, 0.95, 0.6)
ORANGE = ramp(0.07, 0.95, 0.55)
PAPER = hexramp("#3d2e1a", "#6e5634", "#a08458", "#cdb488", "#e8d8b2", "#fbf3dc")
MOON = hexramp("#3a3c48", "#666a7c", "#9a9eb2", "#c8ccdc", "#e6e9f2", "#ffffff")
TOTEM = ramp(0.30, 0.6, 0.45)
PURPLE = ramp(0.78, 0.7, 0.5)


def _line(c, pts, mat, level):
    for (x1, y1), (x2, y2) in zip(pts[:-1], pts[1:]):
        n = max(abs(x2 - x1), abs(y2 - y1), 1)
        for i in range(n + 1):
            c.px(round(x1 + (x2 - x1) * i / n), round(y1 + (y2 - y1) * i / n), mat, level)


def soul_shard():
    c = Canvas()
    outer = [(16, 2), (22, 10), (21, 22), (16, 30), (10, 21), (11, 9)]
    inner = [(16, 8), (18.5, 12), (18, 20), (16, 24), (13.5, 19), (14, 12)]
    c.facets(outer, inner, SOUL)
    # a wisp curling up through it
    _line(c, [(16, 26), (15, 22), (17, 18), (15, 14), (16, 10)], WHITE, 4)
    sparkle(c, 12, 7, size=2)
    sparkle(c, 23, 25, size=1)
    return c.render()


def grandmas_last_cookie():
    c = Canvas()
    m = c.ellipse_mask(16, 16.5, 12.5, 12)
    c.dome(m, DOUGH, 16, 16.5, 12.5, 12, lo=2, hi=4)
    for x, y in ((11, 11), (19, 9), (21, 16), (13, 18), (18, 22), (9, 16), (23, 21)):
        c.dome(c.ellipse_mask(x, y, 1.7, 1.5), CHOC, x, y, 1.7, 1.5, lo=1, hi=3)
    # a bite out of it
    bite = c.ellipse_mask(27, 8, 4.5, 4.5)
    c.mat[bite] = -1
    return c.render()


def pocket_thunderstorm():
    c = Canvas()
    for x, y, rx, ry in ((11, 13, 6.5, 5.5), (18, 10, 7, 6.5), (23, 14, 5.5, 5), (16, 15, 9, 5)):
        c.dome(c.ellipse_mask(x, y, rx, ry), CLOUD, x, y, rx, ry, lo=2, hi=5)
    c.paint(c.poly_mask([(16, 17), (19.5, 17), (17.5, 22), (21, 22), (13, 31), (15.5, 24), (12.5, 24)]), BOLT, 4)
    c.shade(c.poly_mask([(16, 17), (17.5, 17), (15, 24), (13.5, 24)]), 5)
    return c.render()


def _bottle(c, liquid):
    neck = c.poly_mask([(13.5, 3), (18.5, 3), (18.5, 10), (13.5, 10)])
    c.paint(neck, GLASS, 3)
    c.paint(c.poly_mask([(12.5, 2), (19.5, 2), (19.5, 4.5), (12.5, 4.5)]), PAPER, 2)  # cork
    body = c.ellipse_mask(16, 20, 10, 10)
    c.dome(body, GLASS, 16, 20, 10, 10, lo=2, hi=5)
    fill = body & (c.cy > 16)
    c.dome(fill, liquid, 16, 20, 10, 10, lo=1, hi=4)
    c.px(11, 15, WHITE, 5)
    c.px(11, 16, WHITE, 4)
    c.px(12, 14, WHITE, 4)


def the_unfair_advantage():
    c = Canvas()
    _bottle(c, RED)
    # an arrow pointing up through it, as on every misleading chart
    _line(c, [(16, 27), (16, 17)], GOLD, 5)
    _line(c, [(13, 20), (16, 17), (19, 20)], GOLD, 5)
    return c.render()


def bottled_tuesday():
    c = Canvas()
    _bottle(c, SKY)
    c.dome(c.ellipse_mask(16, 22, 3.6, 3.6), BOLT, 16, 22, 3.6, 3.6, lo=3, hi=5)
    for x, y in ((16, 16.5), (10.5, 22), (21.5, 22), (12, 18), (20, 18)):
        c.px(round(x), round(y), BOLT, 4)
    return c.render()


def rubber_chicken_of_destiny():
    c = Canvas()
    c.dome(c.ellipse_mask(14, 20, 10, 6.5), CHICK, 14, 20, 10, 6.5, lo=2, hi=5)
    c.dome(c.ellipse_mask(23, 11, 4.5, 4.5), CHICK, 23, 11, 4.5, 4.5, lo=2, hi=5)
    c.paint(c.poly_mask([(20.5, 15), (25, 15), (24, 20), (20, 21)]), CHICK, 3)  # neck
    c.paint(c.poly_mask([(27, 10), (31, 11.5), (27, 13)]), ORANGE, 4)  # beak
    c.paint(c.poly_mask([(20.5, 7), (22, 4), (23.5, 6.5), (25, 4), (26, 7.5)]), RED, 3)  # comb
    c.px(24, 10, NETHERITE, 0)
    c.paint(c.poly_mask([(4, 17), (7, 13), (8, 19)]), CHICK, 2)  # tail
    _line(c, [(11, 26), (10, 29)], ORANGE, 3)
    _line(c, [(17, 26), (18, 29)], ORANGE, 3)
    return c.render()


def deed_to_the_moon():
    c = Canvas()
    c.paint(c.poly_mask([(6, 6), (26, 6), (26, 27), (6, 27)]), PAPER, 4)
    c.dome(c.ellipse_mask(6, 16.5, 2.5, 11), PAPER, 6, 16.5, 2.5, 11, lo=2, hi=4)  # roll
    c.dome(c.ellipse_mask(26, 16.5, 2.5, 11), PAPER, 26, 16.5, 2.5, 11, lo=2, hi=3)
    moon = c.ellipse_mask(16, 14, 6, 6) & ~c.ellipse_mask(19, 12.5, 5, 5)
    c.dome(moon, MOON, 16, 14, 6, 6, lo=2, hi=5)
    for y in (22, 24):
        _line(c, [(10, y), (22, y)], PAPER, 2)
    c.dome(c.ellipse_mask(21, 24, 2, 2), RED, 21, 24, 2, 2, lo=2, hi=4)  # seal
    return c.render()


def suspiciously_large_magnet():
    c = Canvas()
    outer = c.ellipse_mask(16, 13, 12, 10)
    hole = c.ellipse_mask(16, 13, 6, 5)
    arms = c.poly_mask([(4, 13), (10, 13), (10, 27), (4, 27)]) | c.poly_mask([(22, 13), (28, 13), (28, 27), (22, 27)])
    body = (outer & ~hole & (c.cy <= 13.5)) | arms
    c.paint(body, RED, 3)
    c.shade(body & (c.cx < 7), 4)
    c.shade(body & (c.cy < 6), 4)
    c.paint(c.poly_mask([(4, 23), (10, 23), (10, 28), (4, 28)]), STEEL, 4)
    c.paint(c.poly_mask([(22, 23), (28, 23), (28, 28), (22, 28)]), STEEL, 3)
    sparkle(c, 25, 4, size=1)
    return c.render()


def mirror_of_somebody_else():
    c = Canvas()
    c.dome(c.ellipse_mask(16, 13, 10, 11.5), GOLD, 16, 13, 10, 11.5, lo=2, hi=5)
    glass = c.ellipse_mask(16, 13, 7.5, 9)
    c.dome(glass, GLASS, 16, 13, 7.5, 9, lo=2, hi=4)
    _line(c, [(12, 9), (14, 6)], WHITE, 5)
    _line(c, [(12, 12), (16, 7)], WHITE, 4)
    # a silhouette that is not yours
    c.dome(c.ellipse_mask(17, 13, 2.2, 2.2), NETHERITE, 17, 13, 2.2, 2.2, lo=1, hi=2)
    c.paint(c.poly_mask([(13.5, 21), (14.5, 16.5), (19.5, 16.5), (20.5, 21)]), NETHERITE, 1)
    c.paint(c.poly_mask([(14.5, 24), (17.5, 24), (17, 31), (15, 31)]), GOLD, 3)  # handle
    return c.render()


def the_second_opinion():
    c = Canvas()
    c.dome(c.ellipse_mask(16, 9, 6, 6), TOTEM, 16, 9, 6, 6, lo=2, hi=5)
    c.paint(c.poly_mask([(10, 15), (22, 15), (21, 29), (11, 29)]), TOTEM, 3)
    c.paint(c.poly_mask([(6, 16), (10, 15), (10, 21), (6, 20)]), TOTEM, 2)
    c.paint(c.poly_mask([(22, 15), (26, 16), (26, 20), (22, 21)]), TOTEM, 4)
    c.paint(c.poly_mask([(10, 18), (22, 18), (22, 20), (10, 20)]), GOLD, 4)
    for x in (14, 18):
        c.px(x, 8, NETHERITE, 0)
        c.px(x, 9, NETHERITE, 0)
    # a "2" stitched on its front
    _line(c, [(14, 22), (17, 22), (17, 24), (14, 26), (17, 26)], GOLD, 5)
    return c.render()


def chaos_dice():
    c = Canvas()
    top = [(16, 3), (28, 9), (16, 15), (4, 9)]
    left = [(4, 9), (16, 15), (16, 29), (4, 23)]
    right = [(16, 15), (28, 9), (28, 23), (16, 29)]
    c.paint(c.poly_mask(top), WHITE, 5)
    c.paint(c.poly_mask(left), WHITE, 3)
    c.paint(c.poly_mask(right), WHITE, 2)
    for x, y in ((16, 9),):
        c.dome(c.ellipse_mask(x, y, 1.8, 1.2), PURPLE, x, y, 1.8, 1.2, lo=1, hi=3)
    for x, y in ((8, 15), (12, 22)):
        c.dome(c.ellipse_mask(x, y, 1.4, 1.6), PURPLE, x, y, 1.4, 1.6, lo=1, hi=2)
    for x, y in ((20, 17), (24, 15), (20, 23), (24, 21), (22, 19)):
        c.dome(c.ellipse_mask(x, y, 1.2, 1.4), PURPLE, x, y, 1.2, 1.4, lo=1, hi=2)
    return c.render()


def gem_glue():
    c = Canvas()
    tube = c.poly_mask([(7, 24), (21, 10), (26, 15), (12, 29)])
    c.paint(tube, WHITE, 4)
    c.shade(tube & (c.cx + c.cy > 37), 2)
    c.paint(c.poly_mask([(21, 10), (24, 7), (29, 12), (26, 15)]), RED, 3)  # cap
    c.paint(c.poly_mask([(5, 24), (9, 22), (14, 27), (12, 31)]), STEEL, 3)  # crimped end
    c.paint(c.poly_mask([(11, 20), (17, 14), (19, 16), (13, 22)]), RED, 4)  # label
    c.dome(c.ellipse_mask(27, 5, 2.4, 2.4), GLASS, 27, 5, 2.4, 2.4, lo=3, hi=5)  # a drop
    return c.render()


def crown_polish():
    c = Canvas()
    c.dome(c.ellipse_mask(16, 20, 13, 8.5), STEEL, 16, 20, 13, 8.5, lo=1, hi=3)
    lid = c.ellipse_mask(16, 16, 13, 8)
    c.dome(lid, GOLD, 16, 16, 13, 8, lo=2, hi=5)
    crown = [(10, 19), (10, 12), (13, 15.5), (16, 11), (19, 15.5), (22, 12), (22, 19)]
    c.paint(c.poly_mask(crown), PURPLE, 3)
    sparkle(c, 25, 7, size=2)
    return c.render()


ITEMS = {
    "soul_shard": soul_shard,
    "grandmas_last_cookie": grandmas_last_cookie,
    "pocket_thunderstorm": pocket_thunderstorm,
    "the_unfair_advantage": the_unfair_advantage,
    "bottled_tuesday": bottled_tuesday,
    "rubber_chicken_of_destiny": rubber_chicken_of_destiny,
    "deed_to_the_moon": deed_to_the_moon,
    "suspiciously_large_magnet": suspiciously_large_magnet,
    "mirror_of_somebody_else": mirror_of_somebody_else,
    "the_second_opinion": the_second_opinion,
    "chaos_dice": chaos_dice,
    "gem_glue": gem_glue,
    "crown_polish": crown_polish,
}


# ---------------------------------------------------------------------- the Gem Reliquary block (16x16)
OBSIDIAN = hexramp("#06040b", "#0f0a18", "#1a1228", "#271b3a", "#38284f", "#4c3a68")
GEM_HUES = [0.60, 0.995, 0.765, 0.535, 0.085, 0.38]


def _speck(c, mask, seed):
    rng = np.random.default_rng(seed)
    vals = rng.choice((1, 2, 3), size=mask.shape, p=(0.3, 0.5, 0.2))
    c.lvl[mask] = vals[mask]


def reliquary_side():
    c = Canvas(16)
    every = np.ones((16, 16), bool)
    c.paint(every, OBSIDIAN, 2)
    _speck(c, every, 41)
    c.paint(c.cy < 3, GOLD, 4)
    c.shade(c.cy < 1, 5)
    c.paint(c.cy > 14, GOLD, 2)
    # three gem niches with stones in them
    for i, x in enumerate((3.5, 8, 12.5)):
        niche = c.poly_mask([(x - 2, 5), (x + 2, 5), (x + 2, 12), (x - 2, 12)])
        c.paint(niche, OBSIDIAN, 0)
        stone = c.ellipse_mask(x, 8.5, 1.4, 2.1)
        c.dome(stone, ramp(GEM_HUES[i * 2], 0.85, 0.52), x, 8.5, 1.4, 2.1, lo=2, hi=5)
    return c.render(outline=False, inner_edges=False)


def reliquary_top():
    c = Canvas(16)
    every = np.ones((16, 16), bool)
    c.paint(every, GOLD, 3)
    c.shade((c.cx < 1) | (c.cy < 1), 5)
    c.shade((c.cx > 15) | (c.cy > 15), 1)
    inner = c.poly_mask([(2, 2), (14, 2), (14, 14), (2, 14)])
    c.paint(inner, OBSIDIAN, 2)
    _speck(c, inner, 43)
    for i, angle in enumerate(range(0, 360, 60)):
        x = 8 + 3.6 * math.cos(math.radians(angle)); y = 8 + 3.6 * math.sin(math.radians(angle))
        c.dome(c.ellipse_mask(x, y, 1.2, 1.2), ramp(GEM_HUES[i], 0.85, 0.52), x, y, 1.2, 1.2, lo=2, hi=5)
    c.dome(c.ellipse_mask(8, 8, 1.6, 1.6), WHITE, 8, 8, 1.6, 1.6, lo=3, hi=5)
    return c.render(outline=False, inner_edges=False)


def reliquary_bottom():
    c = Canvas(16)
    every = np.ones((16, 16), bool)
    c.paint(every, OBSIDIAN, 1)
    _speck(c, every, 47)
    return c.render(outline=False, inner_edges=False)


BLOCKS = {"gem_reliquary_side": reliquary_side, "gem_reliquary_top": reliquary_top, "gem_reliquary_bottom": reliquary_bottom}
