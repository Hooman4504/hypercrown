"""GUI panels for the Crown Forge and the Celestial Focusing Table (256x256 sheets, panel at 0,0 = 176x180).

Layout numbers here must match CrownForgeScreen / CelestialFocusingScreen and their menus' slot positions."""
import math
import os

from PIL import Image

from core import GOLD

W, H = 176, 180
INV_X, INV_Y, HOTBAR_Y = 8, 98, 156

C = {
    "outline": (20, 12, 28, 255),
    "panel_top": (36, 28, 58, 255),
    "panel_bot": (22, 17, 38, 255),
    "well": (14, 11, 24, 255),
    "well_dark": (7, 5, 13, 255),
    "well_light": (74, 62, 100, 255),
    "plate": (27, 21, 44, 255),
    "plate_hi": (58, 47, 84, 255),
    "plate_lo": (12, 9, 20, 255),
    "line": (98, 78, 132, 255),
}
G = [tuple(c) for c in GOLD]


class Sheet:
    def __init__(self):
        self.img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
        self.p = self.img.load()

    def rect(self, x0, y0, x1, y1, col):  # inclusive-exclusive
        for y in range(max(0, y0), min(256, y1)):
            for x in range(max(0, x0), min(256, x1)):
                self.p[x, y] = col

    def px(self, x, y, col):
        if 0 <= x < 256 and 0 <= y < 256:
            self.p[x, y] = col

    def bevel(self, x0, y0, x1, y1, fill, hi, lo):
        self.rect(x0, y0, x1, y1, fill)
        self.rect(x0, y0, x1 - 1, y0 + 1, hi)
        self.rect(x0, y0, x0 + 1, y1 - 1, hi)
        self.rect(x0 + 1, y1 - 1, x1, y1, lo)
        self.rect(x1 - 1, y0 + 1, x1, y1, lo)

    def well(self, x0, y0, w, h):
        """Recessed slot: dark top-left, light bottom-right (the vanilla slot convention)."""
        self.bevel(x0, y0, x0 + w, y0 + h, C["well"], C["well_dark"], C["well_light"])

    def slot(self, item_x, item_y):
        self.well(item_x - 1, item_y - 1, 18, 18)

    def big_slot(self, x0, y0, size=26):
        """Gold-framed output slot."""
        self.bevel(x0 - 1, y0 - 1, x0 + size + 1, y0 + size + 1, G[3], G[4], G[1])
        self.rect(x0 - 1, y0 - 1, x0, y0, C["outline"])
        self.rect(x0 + size, y0 - 1, x0 + size + 1, y0, C["outline"])
        self.rect(x0 - 1, y0 + size, x0, y0 + size + 1, C["outline"])
        self.rect(x0 + size, y0 + size, x0 + size + 1, y0 + size + 1, C["outline"])
        self.well(x0 + 1, y0 + 1, size - 2, size - 2)

    def plate(self, x0, y0, x1, y1):
        """Recessed work area with chamfered corners."""
        self.bevel(x0, y0, x1, y1, C["plate"], C["plate_lo"], C["plate_hi"])
        for x, y in ((x0, y0), (x1 - 1, y0), (x0, y1 - 1), (x1 - 1, y1 - 1)):
            self.p[x, y] = C["panel_top"] if y == y0 else C["panel_bot"]

    def panel(self):
        # vertical gradient body
        for y in range(H):
            t = y / (H - 1)
            col = tuple(round(a + (b - a) * t) for a, b in zip(C["panel_top"], C["panel_bot"]))
            self.rect(0, y, W, y + 1, col)
        # outline + two-pixel gold frame
        self.rect(0, 0, W, 1, C["outline"]); self.rect(0, H - 1, W, H, C["outline"])
        self.rect(0, 0, 1, H, C["outline"]); self.rect(W - 1, 0, W, H, C["outline"])
        self.rect(1, 1, W - 1, 2, G[4]); self.rect(1, 1, 2, H - 1, G[4])
        self.rect(1, H - 2, W - 1, H - 1, G[1]); self.rect(W - 2, 1, W - 1, H - 1, G[1])
        self.rect(2, 2, W - 2, 3, G[3]); self.rect(2, 2, 3, H - 2, G[3])
        self.rect(2, H - 3, W - 2, H - 2, G[2]); self.rect(W - 3, 2, W - 2, H - 2, G[2])
        self.rect(3, 3, W - 3, 4, C["outline"]); self.rect(3, 3, 4, H - 3, C["outline"])
        # transparent rounded outer corners
        for x, y in ((0, 0), (W - 1, 0), (0, H - 1), (W - 1, H - 1)):
            self.p[x, y] = (0, 0, 0, 0)
        # corner ornaments: small gold diamonds
        for cx, cy in ((6, 6), (W - 7, 6), (6, H - 7), (W - 7, H - 7)):
            for dx, dy, c in ((0, 0, G[5]), (1, 0, G[3]), (-1, 0, G[4]), (0, 1, G[2]), (0, -1, G[4])):
                self.px(cx + dx, cy + dy, c)

    def separator(self, y, x0=8, x1=W - 8):
        self.rect(x0, y, x1, y + 1, C["line"])
        self.rect(x0, y + 1, x1, y + 2, C["plate_lo"])
        mid = (x0 + x1) // 2
        for dx, c in ((0, G[5]), (-1, G[3]), (1, G[3]), (-2, G[2]), (2, G[2])):
            self.px(mid + dx, y, c)
        self.px(mid, y - 1, G[3]); self.px(mid, y + 1, G[2])

    def inventory(self):
        self.separator(83)
        for row in range(3):
            for col in range(9):
                self.slot(INV_X + col * 18, INV_Y + row * 18)
        for col in range(9):
            self.slot(INV_X + col * 18, HOTBAR_Y)

    def save(self, name):
        path = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "hypercrown",
                            "textures", "gui", name + ".png")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        self.img.save(path, optimize=True)
        return self.img


def ghost(sheet, ox, oy, mask_rows):
    col = (150, 136, 180, 110)
    for y, row in enumerate(mask_rows):
        for x, ch in enumerate(row):
            if ch == "#":
                sheet.px(ox + x, oy + y, col)


GEM_GHOST = [
    "................",
    "......####......",
    ".....######.....",
    "....##....##....",
    "...##......##...",
    "..##........##..",
    "..##........##..",
    "..##........##..",
    "..##........##..",
    "...##......##...",
    "....##....##....",
    ".....##..##.....",
    "......####......",
    ".......##.......",
    "................",
    "................",
]
SWORD_GHOST = [
    "..............##",
    ".............###",
    "............###.",
    "...........###..",
    "..........###...",
    ".........###....",
    "........###.....",
    ".......###......",
    "..##..###.......",
    "...####.........",
    "....###.........",
    "...##.##........",
    "..##...##.......",
    ".##.............",
    "##..............",
    "................",
]
CATALYST_GHOST = [
    "................",
    ".......##.......",
    ".......##.......",
    "......####......",
    "......####......",
    ".##############.",
    "..############..",
    "....########....",
    ".....######.....",
    "....###..###....",
    "....##....##....",
    "...##......##...",
    "...#........#...",
    "................",
    "................",
    "................",
]


def crown_forge():
    s = Sheet()
    s.panel()
    s.separator(18)
    # forge row: socket plate with three inputs joined by gold rails
    s.plate(21, 38, 91, 66)
    for x in (26, 48, 70):
        s.slot(x, 44)
    for x0 in (43, 65):
        s.rect(x0, 51, x0 + 4, 53, G[3]); s.rect(x0, 53, x0 + 4, 54, G[1])
    # arrow channel (recessed)
    arrow_pts = arrow_shape(99, 45)
    for x, y in arrow_pts:
        s.px(x, y, C["well"])
    for x, y in arrow_pts:
        if (x - 1, y) not in arrow_pts or (x, y - 1) not in arrow_pts:
            s.px(x, y, C["well_dark"])
        elif (x + 1, y) not in arrow_pts or (x, y + 1) not in arrow_pts:
            s.px(x, y, C["well_light"])
    s.big_slot(124, 39)
    s.inventory()
    # sprites: ghosts at (176,0..), arrow fill at (176,16)
    ghost(s, 176, 0, GEM_GHOST)
    ghost(s, 192, 0, SWORD_GHOST)
    ghost(s, 208, 0, CATALYST_GHOST)
    for x, y in arrow_shape(176, 16):
        edge = (x - 1, y) not in arrow_shape(176, 16) or (x, y - 1) not in arrow_shape(176, 16)
        s.px(x, y, (255, 255, 255, 255) if not edge else (230, 230, 230, 255))
    return s.save("crown_forge")


def arrow_shape(ox, oy):
    """24x15 arrow: shaft then head, tip pointing right. Returns a set of pixels."""
    pts = set()
    for y in range(15):
        for x in range(24):
            shaft = 0 <= x < 15 and 4 <= y <= 10
            head = x >= 15 and abs(y - 7) <= (23 - x)
            if shaft or head:
                pts.add((ox + x, oy + y))
    return pts


def celestial_focusing():
    s = Sheet()
    s.panel()
    s.separator(18)
    s.plate(25, 20, 88, 81)
    for r in range(3):
        for c in range(3):
            s.slot(30 + c * 18, 24 + r * 18)
    # focusing lens: gold ring with a dark centre
    cx, cy = 104, 51
    for y in range(cy - 13, cy + 14):
        for x in range(cx - 13, cx + 14):
            d = math.hypot(x + 0.5 - cx - 0.5, y + 0.5 - cy - 0.5)
            if d <= 11.5:
                if d > 9.5:
                    lit = (x - cx) + (y - cy) < 0
                    s.px(x, y, G[4] if lit else G[2])
                elif d > 8.5:
                    s.px(x, y, C["outline"])
                else:
                    s.px(x, y, C["well"] if d > 3 else C["plate"])
            elif d <= 12.5:
                s.px(x, y, C["outline"])
    for dx, dy in ((0, -12), (0, 12), (-12, 0), (12, 0)):
        s.px(cx + dx, cy + dy, G[5])
    # rails from grid to lens and lens to output
    s.rect(88, 50, 92, 52, G[3]); s.rect(88, 52, 92, 53, G[1])
    s.rect(116, 50, 119, 52, G[3]); s.rect(116, 52, 119, 53, G[1])
    s.big_slot(119, 37)
    # faint constellation on the right
    for x, y in ((156, 26), (162, 33), (158, 41), (165, 47), (157, 58), (163, 66), (159, 74)):
        s.px(x, y, (196, 180, 255, 255)); s.px(x + 1, y, (120, 100, 170, 255)); s.px(x, y + 1, (120, 100, 170, 255))
    s.inventory()
    # sprite: lens glow (white disc with soft edge) at (176,0) 18x18
    for y in range(18):
        for x in range(18):
            d = math.hypot(x + 0.5 - 9, y + 0.5 - 9)
            if d <= 9:
                a = int(255 * max(0.0, min(1.0, (9 - d) / 4.0)))
                s.px(176 + x, y, (255, 255, 255, a))
    return s.save("celestial_focusing")


if __name__ == "__main__":
    crown_forge()
    celestial_focusing()
