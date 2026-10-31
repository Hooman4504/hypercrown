"""Crown-forged weapons. All share one hilt (netherite grip, gold crown guard with the weapon's gem set in it),
held diagonally like vanilla handheld items; each has its own head silhouette.

Shapes are described in diagonal coordinates: t runs from the pommel (bottom-left) to the tip (top-right),
s is across the blade (negative = upper-left, the lit side)."""
import math

import numpy as np

from core import Canvas, ramp, hexramp, GOLD, NETHERITE, LEATHER, WHITE, STONE, sparkle
from gems import R as GEM, EMBER, VOIDCORE


def xy(t, s):
    return (t + s, 32 - t + s)


def ts_arrays(c):
    t = (c.cx - c.cy + 32) / 2
    s = (c.cx + c.cy - 32) / 2
    return t, s


def poly(c, pts_ts):
    return c.poly_mask([xy(t, s) for t, s in pts_ts])


def blade(c, t0, t1, lo, hi, mat, ridge=None, tip=None):
    """Blade between s=lo(t) and s=hi(t) for t in [t0, t1]; shaded lit-edge / lit / shadow / shadow-edge."""
    T, S = ts_arrays(c)
    ridge = ridge or (lambda t: (lo(t) + hi(t)) / 2)
    l, h, r = np.vectorize(lo)(T), np.vectorize(hi)(T), np.vectorize(ridge)(T)
    mask = (T >= t0) & (T <= t1) & (S >= l) & (S <= h)
    if tip:
        mask |= tip
    lv = np.where(S < r - 0.25, 4, 2)
    lv = np.where((S < r - 0.25) & (S - l < 0.9), 5, lv)
    lv = np.where((S >= r - 0.25) & (h - S < 0.9), 3, lv)
    lv = np.where(np.abs(S - r) <= 0.25, 3, lv)
    m = c.material(mat)
    c.mat[mask] = m
    c.lvl[mask] = lv[mask]
    return mask


def hilt(c, gem, guard=4.5, t_guard=9.5, grip_end=2.5, pommel=True):
    T, S = ts_arrays(c)
    grip = (T >= grip_end) & (T <= t_guard) & (np.abs(S) <= 0.75)
    m = c.material(LEATHER)
    c.mat[grip] = m
    c.lvl[grip] = np.where((np.floor(T * 1.0) % 2) == 0, 3, 2)[grip]
    c.lvl[grip & (S < 0)] += 1
    if pommel:
        pm = (np.hypot(T - (grip_end - 0.6), S) <= 1.35)
        c.dome(pm, GOLD, *xy(grip_end - 0.6, 0), 1.6, 1.6, lo=2, hi=5)
    # crown guard: a bar with small raised points toward the blade
    bar = (T >= t_guard) & (T <= t_guard + 1.6) & (np.abs(S) <= guard)
    c.paint(bar, GOLD, 3)
    c.shade(bar & (T >= t_guard + 0.8), 4)
    c.shade(bar & (S < -guard + 1.0), 5)
    c.shade(bar & (S > guard - 1.0), 2)
    for sp in (-guard + 0.5, guard - 0.5):
        c.paint(poly(c, [(t_guard + 1.4, sp - 0.6), (t_guard + 2.8, sp), (t_guard + 1.4, sp + 0.6)]), GOLD, 4)
    # gem socket in the guard
    gm = (np.abs(T - (t_guard + 0.9)) <= 0.9) & (np.abs(S) <= 0.9)
    c.paint(gm, GEM[gem], 3)
    c.shade(gm & (S < 0) & (T > t_guard + 0.9), 5)
    c.shade(gm & (S > 0) & (T < t_guard + 0.9), 2)


def steel(hue, sat=0.25, light=0.62):
    return ramp(hue, sat, light, spread=1.0)


def celestial_edge():
    c = Canvas()
    m = steel(0.60, 0.45, 0.62)
    T, S = ts_arrays(c)
    blade(c, 11, 28.5, lambda t: -1.6, lambda t: 1.6, m)
    blade(c, 28.5, 31.2, lambda t: -1.6 * (31.2 - t) / 2.7, lambda t: 1.6 * (31.2 - t) / 2.7, m)
    # sapphire fuller
    fuller = (T >= 12) & (T <= 26) & (np.abs(S) <= 0.3)
    c.paint(fuller, GEM["celestial_sapphire"], 4)
    hilt(c, "celestial_sapphire")
    sparkle(c, *map(round, xy(24, -3.5)), size=2)
    return c.render()


def apocalypse_blade():
    c = Canvas()
    m = hexramp("#14060a", "#2c0c12", "#4a141b", "#6e1f22", "#9a3328", "#c9573a")
    T, S = ts_arrays(c)
    lo = lambda t: -1.8
    hi = lambda t: 2.0 + 2.6 * min(1.0, (t - 11) / 10)
    mask = blade(c, 11, 27, lo, hi, m, ridge=lambda t: 0.4)
    tip = poly(c, [(27, -1.8), (31, -1.8), (27, hi(27))])
    c.paint(tip, m, 3)
    c.shade(tip & (S < 0.2), 4)
    # ember cutting edge along the broad side
    edge = (((T >= 11) & (T <= 27) & (S > np.vectorize(hi)(T) - 0.9) & (S <= np.vectorize(hi)(T)))
            | (tip & (S + (T - 27) * (hi(27) + 1.8) / 4 > hi(27) - 1.6)))
    c.paint(edge & (c.mat >= 0), EMBER, 4)
    # molten cracks
    for t, s, l in ((15, 1.5, 5), (19, 2.5, 4), (23, 1.0, 5), (16, 3.0, 3)):
        c.px(*map(round, xy(t, s)), EMBER, l)
    hilt(c, "apocalyptic_ruby", guard=5)
    return c.render()


def void_reaper():
    c = Canvas()
    m = ramp(0.77, 0.55, 0.50)
    bend = lambda t: -0.018 * (t - 11) ** 2
    blade(c, 11, 29.5, lambda t: bend(t) - 1.3 * min(1, (30.5 - t) / 3),
          lambda t: bend(t) + 1.3 * min(1, (30.5 - t) / 3), m)
    T, S = ts_arrays(c)
    core = (T >= 13) & (T <= 26) & (np.abs(S - np.vectorize(bend)(T)) <= 0.3)
    c.paint(core, VOIDCORE, 2)
    for t in (16, 21):
        c.px(*map(round, xy(t, bend(t))), VOIDCORE, 5)
    hilt(c, "void_emerald", guard=3.5)
    return c.render()


def thunder_fang():
    c = Canvas()
    m = steel(0.53, 0.55, 0.62)
    saw = lambda t: 1.4 + (1.1 if (t % 3) < 1.5 else 0.0)
    blade(c, 11, 28, lambda t: -1.4, saw, m, ridge=lambda t: 0.0)
    blade(c, 28, 31.2, lambda t: -1.4 * (31.2 - t) / 3.2, lambda t: 1.6 * (31.2 - t) / 3.2, m, ridge=lambda t: 0)
    for t, s in ((13, 0), (14, -0.5), (15, 0), (16, 0.5), (17, 0), (18, -0.5), (19, 0), (20, 0.5), (21, 0), (22, -0.5),
                 (23, 0), (24, 0.5), (25, 0)):
        c.px(*map(round, xy(t, s)), WHITE, 5)
    hilt(c, "thunder_diamond")
    return c.render()


def frostmaw():
    c = Canvas()
    m = GEM["frost_topaz"]
    blade(c, 11, 28, lambda t: -1.5, lambda t: 1.5, m)
    blade(c, 28, 31.2, lambda t: -1.5 * (31.2 - t) / 3.2, lambda t: 1.5 * (31.2 - t) / 3.2, m)
    # ice spikes on both edges
    for t, side in ((14, -1), (18, 1), (21, -1), (25, 1)):
        base = 1.4 * side
        c.paint(poly(c, [(t - 1.2, base), (t + 1.6, base + 2.6 * side), (t + 0.8, base)]), m, 5 if side < 0 else 2)
    T, S = ts_arrays(c)
    c.paint((T >= 12) & (T <= 27) & (np.abs(S) <= 0.3), WHITE, 3)
    hilt(c, "frost_topaz")
    return c.render()


def solar_brand():
    c = Canvas()
    m = ramp(0.09, 0.9, 0.5)
    wave = lambda t: 0.8 * math.sin((t - 11) * 0.95)
    blade(c, 11, 28, lambda t: wave(t) - 1.4, lambda t: wave(t) + 1.4, m, ridge=wave)
    # flame tip
    c.paint(poly(c, [(28, wave(28) - 1.4), (31.5, -0.3), (30, 0.4), (31, 1.2), (28, wave(28) + 1.4)]), EMBER, 4)
    T, S = ts_arrays(c)
    core = (T >= 12) & (T <= 27) & (np.abs(S - np.vectorize(wave)(T)) <= 0.3)
    c.paint(core, EMBER, 5)
    hilt(c, "solar_opal")
    return c.render()


def shadow_scythe():
    c = Canvas()
    T, S = ts_arrays(c)
    pole = (T >= 1) & (T <= 23) & (np.abs(S) <= 0.75)
    c.paint(pole, NETHERITE, 3)
    c.shade(pole & (S < 0), 4)
    for tb in (8, 9.5, 21.5):
        c.paint((np.abs(T - tb) <= 0.5) & (np.abs(S) <= 1.0), GOLD, 4)
    m = ramp(0.78, 0.55, 0.42)
    outer = [(22, 1.2), (24.2, -1.2), (25.2, -4.5), (24.6, -7.8), (22.4, -10.4), (18.4, -12.6)]
    inner = [(19.8, -10.0), (21.6, -7.4), (22.2, -4.6), (21.6, -2.2), (20.2, -0.4)]
    shape = poly(c, outer + inner)
    c.paint(shape, m, 2)
    # lit cutting edge along the inside curve, dark spine outside
    edge_pts = [(20.5, -14.5)] + inner + [(23.5, 0.8), (22.5, 0.5)]
    T2, S2 = T, S
    near = np.zeros_like(shape)
    for (ta, sa), (tb, sb) in zip(inner[:-1], inner[1:]):
        for k in np.linspace(0, 1, 8):
            tt, ss = ta + (tb - ta) * k, sa + (sb - sa) * k
            near |= (np.abs(T2 - tt) + np.abs(S2 - ss)) <= 1.0
    c.shade(shape & near, 5)
    c.shade(shape & ~near & (T > 23.8), 3)
    c.paint((np.abs(T - 22.6) <= 0.9) & (np.abs(S) <= 0.9), GEM["shadow_amethyst"], 4)
    c.px(*map(round, xy(22.8, -0.3)), GEM["shadow_amethyst"], 5)
    c.dome(np.hypot(T - 0.8, S) <= 1.3, GOLD, *xy(0.8, 0), 1.5, 1.5, lo=2, hi=5)
    return c.render()


def tectonic_breaker():
    c = Canvas()
    T, S = ts_arrays(c)
    pole = (T >= 1.5) & (T <= 21) & (np.abs(S) <= 0.8)
    c.paint(pole, NETHERITE, 3)
    c.shade(pole & (S < 0), 4)
    for tb in (8.5,):
        c.paint((np.abs(T - tb) <= 0.6) & (np.abs(S) <= 1.1), GOLD, 4)
    m = GEM["tectonic_jade"]
    head = poly(c, [(19.5, -5.5), (20.5, -6.5), (27.5, -6.5), (28.5, -5.5), (28.5, 5.5), (27.5, 6.5), (20.5, 6.5),
                    (19.5, 5.5)])
    c.paint(head, m, 3)
    c.shade(head & (T > 27), 4)
    c.shade(head & (S < -5), 5)
    c.shade(head & (T < 20.6), 1)
    c.shade(head & (S > 5.2), 2)
    # gold bands across the head and a glowing fault line
    c.paint(head & (np.abs(S + 2.5) <= 0.4), GOLD, 4)
    c.paint(head & (np.abs(S - 2.5) <= 0.4), GOLD, 3)
    for t, s in ((21, -0.3), (22, 0.3), (23, -0.3), (24, 0.6), (25, 0), (26, -0.4), (27, 0.3)):
        c.px(*map(round, xy(t, s)), EMBER, 4)
    gm = (np.abs(T - 24) <= 0.9) & (np.abs(S + 4.5) <= 0.8)
    c.dome(np.hypot(T - 1.2, S) <= 1.3, GOLD, *xy(1.2, 0), 1.5, 1.5, lo=2, hi=5)
    return c.render()


def gale_dancer():
    c = Canvas()
    m = steel(0.52, 0.25, 0.72)
    blade(c, 11, 29, lambda t: -0.8, lambda t: 0.8, m)
    blade(c, 29, 31.5, lambda t: -0.8 * (31.5 - t) / 2.5, lambda t: 0.8 * (31.5 - t) / 2.5, m)
    T, S = ts_arrays(c)
    # swept hilt: a gold ring guarding the hand
    ring = (np.hypot(T - 8.5, (S - 1.8) * 1.0) <= 3.2) & (np.hypot(T - 8.5, S - 1.8) >= 2.2) & (S > 0.2)
    c.paint(ring, GOLD, 3)
    c.shade(ring & (T > 8.5), 4)
    hilt(c, "wind_sapphire", guard=3.0, t_guard=10)
    # wind ribbon wrapping the blade
    for t, s in ((14, -1.5), (15, -1.6), (16, 1.6), (17, 1.7), (20, -1.6), (21, -1.7), (22, 1.6), (23, 1.7)):
        c.px(*map(round, xy(t, s)), GEM["wind_sapphire"], 4)
    return c.render()


def chrono_blade():
    c = Canvas()
    m = steel(0.73, 0.30, 0.68)
    blade(c, 13, 28.5, lambda t: -1.5, lambda t: 1.5, m)
    blade(c, 28.5, 31.3, lambda t: -1.5 * (31.3 - t) / 2.8, lambda t: 1.5 * (31.3 - t) / 2.8, m)
    T, S = ts_arrays(c)
    for tk in (16, 19, 22, 25):
        c.paint((np.abs(T - tk) <= 0.3) & (np.abs(S) <= 0.4), GOLD, 4)
    hilt(c, "time_quartz", guard=2.0, t_guard=9.5)
    # clock-face guard
    face_c = xy(11, 0)
    rim = c.ellipse_mask(*face_c, 4.0, 4.0)
    c.dome(rim, GOLD, *face_c, 4.0, 4.0, lo=2, hi=5)
    face = c.ellipse_mask(*face_c, 2.9, 2.9)
    c.paint(face, GEM["time_quartz"], 5)
    fx, fy = map(int, face_c)
    for dx, dy in ((0, 0), (0, -1), (0, -2), (1, 0)):
        c.px(fx + dx, fy + dy, NETHERITE, 2)
    return c.render()


WEAPONS = {
    "celestial_edge": celestial_edge,
    "apocalypse_blade": apocalypse_blade,
    "void_reaper": void_reaper,
    "thunder_fang": thunder_fang,
    "frostmaw": frostmaw,
    "solar_brand": solar_brand,
    "shadow_scythe": shadow_scythe,
    "tectonic_breaker": tectonic_breaker,
    "gale_dancer": gale_dancer,
    "chrono_blade": chrono_blade,
}
