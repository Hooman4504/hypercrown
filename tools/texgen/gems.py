"""The ten catastrophe gems: one shared faceting/lighting rule, ten distinct cuts."""
import math

import numpy as np

from core import Canvas, ramp, hexramp, GOLD, DARKGOLD, WHITE, sparkle, scale_pts, regular

# Gem ramps (hues match the in-world shader colours in client/fx/Fx.java).
R = {
    "celestial_sapphire": ramp(0.60, 0.85, 0.50),
    "apocalyptic_ruby": ramp(0.995, 0.85, 0.47),
    "void_emerald": ramp(0.765, 0.80, 0.45),
    "thunder_diamond": ramp(0.535, 0.85, 0.55),
    "frost_topaz": ramp(0.55, 0.55, 0.66, spread=0.85),
    "solar_opal": ramp(0.085, 0.92, 0.55),
    "shadow_amethyst": ramp(0.78, 0.62, 0.42, spread=1.05),
    "tectonic_jade": ramp(0.38, 0.62, 0.45),
    "wind_sapphire": ramp(0.52, 0.45, 0.70, spread=0.85),
    "time_quartz": ramp(0.73, 0.40, 0.66, spread=0.9),
}
EMBER = ramp(0.10, 1.0, 0.62)
VOIDCORE = hexramp("#05020a", "#0c0616", "#170a28", "#2a1046", "#7b3cff", "#d6b8ff")


def celestial_sapphire(c, s=1.0, ox=0, oy=0):
    m = R["celestial_sapphire"]
    outer = scale_pts([(16, 2), (24, 9), (24, 22), (16, 30), (8, 22), (8, 9)], s, ox=ox, oy=oy)
    inner = scale_pts([(16, 8), (20, 11.5), (20, 20), (16, 24), (12, 20), (12, 11.5)], s, ox=ox, oy=oy)
    c.facets(outer, inner, m)
    # table split: lit left half
    c.shade(c.poly_mask(scale_pts([(12, 11.5), (16, 8), (16, 24), (12, 20)], s, ox=ox, oy=oy)), 5)
    p = lambda x, y: (round((x - 16) * s + 16 + ox), round((y - 16) * s + 16 + oy))
    sparkle(c, *p(13, 13), size=2)


def apocalyptic_ruby(c, s=1.0, ox=0, oy=0):
    m = R["apocalyptic_ruby"]
    outer = regular(8, 16 + ox, 16.5 + oy, 13.5 * s, 13.5 * s, math.pi / 8)
    inner = regular(8, 16 + ox, 16.5 + oy, 6.5 * s, 6.5 * s, math.pi / 8)
    c.facets(outer, inner, m, table_level=3)
    core = c.ellipse_mask(16.5 + ox, 17 + oy, 4.2 * s, 4.2 * s)
    c.dome(core, EMBER, 16 + ox, 16.5 + oy, 4.5 * s, 4.5 * s, lo=2, hi=5)
    p = lambda x, y: (round((x - 16) * s + 16 + ox), round((y - 16) * s + 16 + oy))
    c.px(*p(15, 15), WHITE, 5)
    sparkle(c, *p(9, 9), size=1)


def void_emerald(c, s=1.0, ox=0, oy=0):
    m = R["void_emerald"]
    o = lambda pts: scale_pts(pts, s, ox=ox, oy=oy)
    outer = o([(11, 3), (21, 3), (26, 8), (26, 24), (21, 29), (11, 29), (6, 24), (6, 8)])
    mid = o([(12.5, 6.5), (19.5, 6.5), (22.5, 9.5), (22.5, 22.5), (19.5, 25.5), (12.5, 25.5), (9.5, 22.5), (9.5, 9.5)])
    inner = o([(13.5, 10), (18.5, 10), (19.5, 11), (19.5, 21), (18.5, 22), (13.5, 22), (12.5, 21), (12.5, 11)])
    c.facets(outer, mid, m)
    c.facets(mid, inner, m, bias=-0.15)
    core = c.poly_mask(inner)
    c.paint(core, VOIDCORE, 2)
    c.shade(core & c.ellipse_mask(16 + ox, 16 + oy, 2.6 * s, 4.5 * s), 1)
    p = lambda x, y: (round((x - 16) * s + 16 + ox), round((y - 16) * s + 16 + oy))
    for x, y, lv in ((15, 15, 4), (17, 15, 4), (15, 17, 5), (17, 17, 5)):
        c.px(*p(x, y), VOIDCORE, lv)
    sparkle(c, *p(10, 8), size=1)


def thunder_diamond(c, s=1.0, ox=0, oy=0):
    m = R["thunder_diamond"]
    o = lambda pts: scale_pts(pts, s, ox=ox, oy=oy)
    crown = o([(9, 6), (23, 6), (28.5, 12), (3.5, 12)])
    crown_in = o([(12, 7.5), (20, 7.5), (23, 11), (9, 11)])
    c.facets(crown, crown_in, m, table_level=5)
    pav = [o([(3.5, 12), (10, 12), (16, 29.5)]), o([(10, 12), (16, 12), (16, 29.5)]),
           o([(16, 12), (22, 12), (16, 29.5)]), o([(22, 12), (28.5, 12), (16, 29.5)])]
    for pts, lv in zip(pav, (4, 3, 2, 1)):
        c.paint(c.poly_mask(pts), m, lv)
    # lightning glint across the pavilion
    p = lambda x, y: (round((x - 16) * s + 16 + ox), round((y - 16) * s + 16 + oy))
    for x, y in ((18, 13), (16, 15), (18, 17), (16, 19), (14, 21)):
        c.px(*p(x, y), WHITE, 5)
    sparkle(c, *p(11, 8), size=1)


def frost_topaz(c, s=1.0, ox=0, oy=0):
    m = R["frost_topaz"]
    ys = [-1 + 2 * i / 12 for i in range(13)]
    right = [(16 + 11.5 * (1 - y * y) ** 0.85 * s + ox, 16.5 + 14.5 * y * s + oy) for y in ys]
    left = [(32 - x + 2 * ox, y) for x, y in reversed(right[1:-1])]
    pts = right + left
    inner = [((x - 16 - ox) * 0.42 + 16 + ox, (y - 16.5 - oy) * 0.55 + 16.5 + oy) for x, y in pts]
    c.facets(pts, inner, m, table_level=4)
    p = lambda x, y: (round((x - 16) * s + 16 + ox), round((y - 16) * s + 16 + oy))
    # frost fern: white branching line
    for x, y in ((16, 9), (16, 11), (16, 13), (16, 15), (16, 17), (16, 19), (16, 21), (14, 12), (18, 12), (14, 18),
                 (18, 18)):
        c.px(*p(x, y), WHITE, 4)
    sparkle(c, *p(11, 10), size=1)


def solar_opal(c, s=1.0, ox=0, oy=0):
    m = R["solar_opal"]
    cx, cy, rx, ry = 16 + ox, 16.5 + oy, 11 * s, 13.5 * s
    mask = c.ellipse_mask(cx, cy, rx, ry)
    c.dome(mask, m, cx, cy, rx, ry, lo=1, hi=5)
    # opal fire: fixed flecks of other hues
    fire = [ramp(0.0, 0.9, 0.62), ramp(0.33, 0.8, 0.6), ramp(0.55, 0.8, 0.65), ramp(0.14, 1.0, 0.7)]
    p = lambda x, y: (round((x - 16) * s + 16 + ox), round((y - 16) * s + 16 + oy))
    flecks = [(13, 13, 0), (20, 11, 1), (11, 19, 2), (19, 17, 3), (15, 23, 0), (21, 21, 2), (16, 15, 1)]
    for x, y, f in flecks:
        xx, yy = p(x, y)
        X, Y = int(xx * c.k), int(yy * c.k)
        if 0 <= X < c.n and 0 <= Y < c.n and mask[Y, X]:
            c.px(xx, yy, fire[f], 4)
    sparkle(c, *p(11, 9), size=1)


def shadow_amethyst(c, s=1.0, ox=0, oy=0):
    m = R["shadow_amethyst"]
    o = lambda pts: scale_pts(pts, s, ox=ox, oy=oy)

    def point(base_l, base_r, tip, tilt_light):
        mid = ((base_l[0] + base_r[0]) / 2, (base_l[1] + base_r[1]) / 2)
        left = o([base_l, tip, (mid[0] + (tip[0] - mid[0]) * 0.15, mid[1] + (tip[1] - mid[1]) * 0.15)])
        right = o([tip, base_r, (mid[0] + (tip[0] - mid[0]) * 0.15, mid[1] + (tip[1] - mid[1]) * 0.15)])
        c.paint(c.poly_mask(left), m, 4 + tilt_light)
        c.paint(c.poly_mask(right), m, 2 + tilt_light)

    point((2, 27), (14, 29), (5.5, 10), 0)
    point((18, 29), (30, 27), (26.5, 9), -1)
    point((7.5, 29.5), (24.5, 29.5), (16, 1.5), 1)
    # base rock
    base = o([(4, 26), (28, 26), (26, 30), (6, 30)])
    c.paint(c.poly_mask(base), hexramp("#0d0812", "#1b1222", "#2a1f33", "#3b2e45", "#4d3f58", "#655670"), 2)
    c.shade(c.poly_mask(o([(4, 26), (28, 26), (27.5, 27), (4.5, 27)])), 3)
    p = lambda x, y: (round((x - 16) * s + 16 + ox), round((y - 16) * s + 16 + oy))
    for x, y in ((15, 8), (14, 12), (15, 13)):
        c.px(*p(x, y), m, 5)
    sparkle(c, *p(14, 14), size=1)


def tectonic_jade(c, s=1.0, ox=0, oy=0):
    m = R["tectonic_jade"]
    o = lambda pts: scale_pts(pts, s, ox=ox, oy=oy)
    outer = o([(10, 3), (22, 4), (28, 12), (27, 23), (19, 29.5), (8, 28), (3.5, 19), (4.5, 9)])
    inner = o([(12, 9), (19, 9.5), (22, 14), (21.5, 19), (17, 23), (12, 22.5), (9.5, 18), (10, 12.5)])
    c.facets(outer, inner, m)
    # tectonic fault: dark crack with a glowing seam
    crack = [(12, 11), (14, 13), (16, 15), (18, 17), (20, 19)]
    p = lambda x, y: (round((x - 16) * s + 16 + ox), round((y - 16) * s + 16 + oy))
    for x, y in crack:
        c.px(*p(x, y), m, 1)
    c.px(*p(16, 16), EMBER, 4)
    sparkle(c, *p(11, 7), size=1)


def wind_sapphire(c, s=1.0, ox=0, oy=0):
    m = R["wind_sapphire"]
    ys = [-1 + 2 * i / 14 for i in range(15)]
    right = [(16 + 12 * math.sqrt(max(0.0, 1 - y * y)) * ((1 + y) / 2) ** 0.55 * s + ox, 16.5 + 14.5 * y * s + oy) for y in ys]
    left = [(32 - x + 2 * ox, y) for x, y in reversed(right[1:-1])]
    pts = right + left
    inner = [((x - 16 - ox) * 0.45 + 16 + ox, (y - 17 - oy) * 0.45 + 18.5 + oy) for x, y in pts]
    c.facets(pts, inner, m, table_level=4)
    p = lambda x, y: (round((x - 16) * s + 16 + ox), round((y - 16) * s + 16 + oy))
    # swirl streak
    for x, y in ((11, 22), (13, 24), (15, 24), (17, 22), (19, 20), (17, 18)):
        c.px(*p(x, y), WHITE, 5 if y > 21 else 4)
    sparkle(c, *p(13, 11), size=1)


def time_quartz(c, s=1.0, ox=0, oy=0):
    m = R["time_quartz"]
    o = lambda pts: scale_pts(pts, s, ox=ox, oy=oy)
    top = o([(6, 3), (26, 3), (17.2, 16), (14.8, 16)])
    top_in = o([(11, 5.5), (21, 5.5), (16.6, 12.5), (15.4, 12.5)])
    bot = o([(14.8, 16), (17.2, 16), (26, 29), (6, 29)])
    bot_in = o([(15.4, 19.5), (16.6, 19.5), (21, 26.5), (11, 26.5)])
    c.facets(top, top_in, m)
    c.facets(bot, bot_in, m)
    # gold caps
    c.paint(c.poly_mask(o([(5, 1.5), (27, 1.5), (27, 3.5), (5, 3.5)])), GOLD, 4)
    c.paint(c.poly_mask(o([(5, 28.5), (27, 28.5), (27, 30.5), (5, 30.5)])), GOLD, 2)
    p = lambda x, y: (round((x - 16) * s + 16 + ox), round((y - 16) * s + 16 + oy))
    # falling sand of light
    for x, y in ((16, 15), (16, 17), (16, 19), (16, 25), (14, 27), (16, 27), (18, 27)):
        c.px(*p(x, y), GOLD, 5 if y < 20 else 4)
    sparkle(c, *p(13, 8), size=1)


GEMS = {
    "celestial_sapphire": celestial_sapphire,
    "apocalyptic_ruby": apocalyptic_ruby,
    "void_emerald": void_emerald,
    "thunder_diamond": thunder_diamond,
    "frost_topaz": frost_topaz,
    "solar_opal": solar_opal,
    "shadow_amethyst": shadow_amethyst,
    "tectonic_jade": tectonic_jade,
    "wind_sapphire": wind_sapphire,
    "time_quartz": time_quartz,
}


def plain(name):
    c = Canvas()
    GEMS[name](c)
    return c.render()


def enhanced(name):
    """Same cut, set in the shared gold crown-setting: halo ring, four beads and a small crown crest."""
    c = Canvas()
    ring = c.ellipse_mask(16, 17, 14.6, 14.6) & ~c.ellipse_mask(16, 17, 12.6, 12.6)
    c.dome(ring, GOLD, 16, 17, 14.6, 14.6, lo=2, hi=5)
    for x, y in ((16, 2.4), (30.6, 17), (16, 31.6), (1.4, 17)):
        c.dome(c.ellipse_mask(x, y, 1.9, 1.9), GOLD, x, y, 1.9, 1.9, lo=2, hi=5)
    crest = c.poly_mask([(11, 4.5), (12.5, 0.5), (14, 3), (16, -0.5), (18, 3), (19.5, 0.5), (21, 4.5)])
    c.paint(crest, GOLD, 4)
    # The setting: the inside of the ring is a gold bed, so no gap shows between ring and gem.
    bed = c.ellipse_mask(16, 17, 12.7, 12.7) & ~ring
    c.dome(bed, DARKGOLD, 16, 17, 12.7, 12.7, lo=2, hi=4)
    setting = c.mat.copy()
    GEMS[name](c, s=0.74, ox=0, oy=1)
    gem = (c.mat != setting) & (c.mat >= 0)
    # The gem's own rim, in its deep shade, where it sits on the bed.
    import numpy as np
    near = np.zeros_like(gem)
    near[1:, :] |= gem[:-1, :]
    near[:-1, :] |= gem[1:, :]
    near[:, 1:] |= gem[:, :-1]
    near[:, :-1] |= gem[:, 1:]
    rim = near & ~gem & bed
    c.paint(rim, R[name], 1)
    img = c.render()
    # enhanced glints in the gem's own highlight colour at the corners
    px = img.load()
    hi = R[name][5]
    k = img.width / 32
    for (x, y) in ((3, 4), (28, 5), (4, 28), (27, 29)):
        if k < 1:
            break  # at 16x16 a corner glint is a lone pixel: the gold setting says enhanced on its own
        X, Y = int(x * k), int(y * k)
        px[X, Y] = hi
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            r, g, b, a = hi
            px[X + dx, Y + dy] = (r, g, b, 150)
    return img
