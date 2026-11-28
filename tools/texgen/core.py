"""Shared pixel-art primitives for Hypercrown textures.

Every texture is built on a Canvas of material ids and shade levels. Each material has a six-step ramp
(0 = outline, 1 = deep shadow ... 5 = highlight) built with the same hue-shifting rule, so every item shares
one lighting model: light from the upper left, a one-pixel hue-tinted outline, warm highlights, cool shadows.
"""
import colorsys
import math

import numpy as np
from PIL import Image

LIGHT = (-0.62, -0.78)  # upper-left light direction (x right, y down)


def ramp(hue, sat=0.75, light=0.55, spread=1.0, outline_light=0.09):
    """Six RGBA colours from outline to highlight. Shadows drift toward violet, highlights toward warm."""
    out = []
    steps = [(-0.0, outline_light), (-0.035, 0.22), (-0.018, 0.36), (0.0, light), (0.012, 0.70), (0.022, 0.86)]
    for i, (shift, l) in enumerate(steps):
        if i >= 1:
            l = light + (l - 0.55) * spread
        h = hue
        # shadows rotate toward 0.72 (violet), highlights toward 0.14 (gold)
        if i <= 2:
            h = _toward(hue, 0.72, 0.06 * (3 - i))
        elif i >= 4:
            h = _toward(hue, 0.14, 0.04 * (i - 3))
        s = sat * (0.75 if i == 0 else 1.0) * (0.8 if i == 5 else 1.0)
        r, g, b = colorsys.hls_to_rgb(h % 1.0, max(0.0, min(1.0, l)), max(0.0, min(1.0, s)))
        out.append((round(r * 255), round(g * 255), round(b * 255), 255))
    return out


def hexramp(*colors):
    """Explicit ramp from six hex strings."""
    return [tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,) for c in colors]


def _toward(h, target, amount):
    d = ((target - h + 0.5) % 1.0) - 0.5
    return h + d * amount


# Which step of a material's ramp its outline is drawn in: 1, its deep shadow, so an item's edge is a deep shade of its
# own colour, as vanilla's gems are (0, near black, read as a heavy dark rim at 16x16).
OUTLINE = 1

# How many pixels across an item icon is drawn (its layout is in 32 units): 16, as Minecraft's own items.
ICON_PIXELS = 16

# Shared materials, used by every item so metals read the same everywhere.
GOLD = hexramp("#3b1f0a", "#7a4512", "#b8741d", "#e3a92f", "#f8d25a", "#fff4b0")
DARKGOLD = hexramp("#2a1708", "#5a3510", "#83561b", "#a8782a", "#c99a3c", "#e6c46a")
NETHERITE = hexramp("#120d16", "#231b29", "#352b3c", "#4a3f52", "#655a6e", "#8a8094")
STEEL = hexramp("#1c2230", "#3d4658", "#5d6a80", "#8494aa", "#b4c2d4", "#e8f0f8")
STONE = hexramp("#1d1b20", "#38353d", "#55515a", "#726d77", "#918c95", "#b3afb6")
LEATHER = hexramp("#1e0f0c", "#3e1f17", "#5c2e20", "#7d4430", "#9c5d42", "#bd8064")
CROWN_VIOLET = ramp(0.78, 0.8, 0.52)
WHITE = hexramp("#5a6a88", "#9aaecc", "#c8d6ea", "#e6eef8", "#f6fbff", "#ffffff")


class Canvas:
    """A texture drawn in a coordinate space of `size` units across, rendered at `pixels` pixels across.

    Item icons are laid out in 32 units (the coordinates every item function uses) and rendered at 16 pixels, Minecraft's
    own item size: every mask is tested at the pixel centres, given in units, so shapes keep their proportions.
    """

    def __init__(self, size=32, pixels=None):
        n = pixels if pixels is not None else (ICON_PIXELS if size == 32 else size)
        self.n = n
        self.k = n / size  # pixels per unit
        self.mat = np.full((n, n), -1, dtype=int)
        self.lvl = np.zeros((n, n), dtype=int)
        self.mats = []
        self.no_outline = np.zeros((n, n), dtype=bool)
        ys, xs = np.mgrid[0:n, 0:n]
        self.cx = (xs + 0.5) / self.k
        self.cy = (ys + 0.5) / self.k

    def material(self, r):
        for i, m in enumerate(self.mats):
            if m is r:
                return i
        self.mats.append(r)
        return len(self.mats) - 1

    # ------------------------------------------------------------------ masks
    def poly_mask(self, pts):
        """The pixels whose centres are inside the polygon. A centre exactly on an edge counts as inside whichever side
        the edge is on (tested a hair to each side), so a shape mirrored about the canvas's middle stays mirrored."""
        e = 1e-4
        return (self._poly(pts, -e, -e) | self._poly(pts, e, -e) | self._poly(pts, -e, e) | self._poly(pts, e, e))

    def _poly(self, pts, dx, dy):
        x, y = self.cx + dx, self.cy + dy
        inside = np.zeros_like(x, dtype=bool)
        n = len(pts)
        for i in range(n):
            x1, y1 = pts[i]
            x2, y2 = pts[(i + 1) % n]
            cond = ((y1 > y) != (y2 > y))
            with np.errstate(divide="ignore", invalid="ignore"):
                xin = (x2 - x1) * (y - y1) / ((y2 - y1) if y2 != y1 else 1e-9) + x1
            inside ^= cond & (x < xin)
        return inside

    def grid(self, rows, legend):
        """Draws pixel by pixel from rows of characters, one per pixel: each character's (material, level) from the legend;
        anything not in it is left as it is."""
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch in legend:
                    mat, level = legend[ch]
                    self.pixel(x, y, mat, level)

    def ellipse_mask(self, cx, cy, rx, ry):
        return ((self.cx - cx) / rx) ** 2 + ((self.cy - cy) / ry) ** 2 <= 1.0

    def paint(self, mask, mat, level):
        m = self.material(mat)
        self.mat[mask] = m
        if callable(level):
            self.lvl[mask] = level(self.cx, self.cy)[mask]
        else:
            self.lvl[mask] = level

    def px(self, x, y, mat, level):
        """One pixel, at a point given in units."""
        self.pixel(int(math.floor(x * self.k)), int(math.floor(y * self.k)), mat, level)

    def pixel(self, x, y, mat, level):
        """One pixel, at a point given in pixels."""
        if 0 <= x < self.n and 0 <= y < self.n:
            self.mat[y, x] = self.material(mat)
            self.lvl[y, x] = level

    def shade(self, mask, level):
        self.lvl[mask & (self.mat >= 0)] = level

    def filled(self):
        return self.mat >= 0

    # ------------------------------------------------------------------ faceted gems
    def facets(self, outer, inner, mat, table_level=4, bias=0.0, table_fn=None):
        """Quads between an outer silhouette and an inner table, each shaded by its facing vs the light."""
        n = len(outer)
        ccx = sum(p[0] for p in inner) / n
        ccy = sum(p[1] for p in inner) / n
        for i in range(n):
            a, b = outer[i], outer[(i + 1) % n]
            c, d = inner[(i + 1) % n], inner[i]
            mx = (a[0] + b[0] + c[0] + d[0]) / 4 - ccx
            my = (a[1] + b[1] + c[1] + d[1]) / 4 - ccy
            ln = math.hypot(mx, my) or 1
            dot = (mx * LIGHT[0] + my * LIGHT[1]) / ln + bias
            level = 5 if dot > 0.62 else 4 if dot > 0.2 else 3 if dot > -0.25 else 2 if dot > -0.7 else 1
            self.paint(self.poly_mask([a, b, c, d]), mat, level)
        self.paint(self.poly_mask(inner), mat, table_fn if table_fn else table_level)

    def dome(self, mask, mat, cx, cy, rx, ry, lo=1, hi=5):
        """Smooth sphere shading inside a mask (cabochons, orbs)."""
        nx = (self.cx - cx) / rx
        ny = (self.cy - cy) / ry
        nz = np.sqrt(np.clip(1 - nx * nx - ny * ny, 0, 1))
        lx, ly, lz = LIGHT[0] * 0.7, LIGHT[1] * 0.7, 0.55
        d = nx * lx + ny * ly + nz * lz
        lv = np.clip(np.round(lo + (d + 0.35) / 1.3 * (hi - lo)), lo, hi).astype(int)
        m = self.material(mat)
        self.mat[mask] = m
        self.lvl[mask] = lv[mask]

    # ------------------------------------------------------------------ output
    def render(self, outline=True, inner_edges=True):
        n = self.n
        img = np.zeros((n, n, 4), dtype=np.uint8)
        filled = self.filled()
        for y in range(n):
            for x in range(n):
                m = self.mat[y, x]
                if m >= 0:
                    img[y, x] = self.mats[m][self.lvl[y, x]]
        if inner_edges:
            # Where two materials meet, darken the lower/right side by one step so parts stay readable.
            for y in range(n):
                for x in range(n):
                    m = self.mat[y, x]
                    if m < 0:
                        continue
                    for dx, dy in ((-1, 0), (0, -1)):
                        xx, yy = x + dx, y + dy
                        if 0 <= xx < n and 0 <= yy < n and self.mat[yy, xx] >= 0 and self.mat[yy, xx] != m \
                                and self.edge_rank(self.mat[yy, xx]) > self.edge_rank(m):
                            img[y, x] = self.mats[m][max(1, self.lvl[y, x] - 1)]
        if outline:
            out = img.copy()
            for y in range(n):
                for x in range(n):
                    if filled[y, x]:
                        continue
                    # The darkest outline of the materials beside it, so a highlight at the edge never pales it.
                    best = None
                    for dx, dy in ((0, -1), (-1, 0), (1, 0), (0, 1)):
                        xx, yy = x + dx, y + dy
                        if 0 <= xx < n and 0 <= yy < n and filled[yy, xx] and not self.no_outline[yy, xx]:
                            m = self.mat[yy, xx]
                            if best is None or sum(self.mats[m][OUTLINE][:3]) < sum(self.mats[best][OUTLINE][:3]):
                                best = m
                    if best is not None:
                        out[y, x] = self.mats[best][OUTLINE]
            img = out
        return Image.fromarray(img, "RGBA").copy()

    edge_order = None

    def edge_rank(self, m):
        if self.edge_order is None:
            return 0
        mat = self.mats[m]
        for i, e in enumerate(self.edge_order):
            if e is mat:
                return i
        return 0


def sparkle(c, x, y, size=2, mat=WHITE):
    """Four-point star used as the shared 'glint' across gems and enhanced items (its arms halve with the pixels)."""
    X, Y = int(math.floor(x * c.k)), int(math.floor(y * c.k))
    arms = size if c.k >= 1 else 1  # a five-pixel star: a lone pixel would read as a stray one
    # On the item, it stays inside its outline; off it (a glint floating beside it), it is drawn whole.
    on_item = 0 <= X < c.n and 0 <= Y < c.n and c.mat[Y, X] >= 0
    c.pixel(X, Y, mat, 5)
    for i in range(1, arms + 1):
        lv = 4 if i == 1 else 3
        for dx, dy in ((i, 0), (-i, 0), (0, i), (0, -i)):
            x, y = X + dx, Y + dy
            if on_item and not (0 <= x < c.n and 0 <= y < c.n and c.mat[y, x] >= 0):
                continue
            c.pixel(x, y, mat, lv)


def scale_pts(pts, s, cx=16, cy=16, ox=0, oy=0):
    return [((x - cx) * s + cx + ox, (y - cy) * s + cy + oy) for x, y in pts]


def regular(n, cx, cy, rx, ry, rot=0.0):
    return [(cx + rx * math.cos(rot + i * 2 * math.pi / n), cy + ry * math.sin(rot + i * 2 * math.pi / n)) for i in range(n)]
