"""
The ruin round Winter SMP's Forging Altar: a stone rotunda that has half fallen in, with a room hidden under it.

    python tools/structures/altar_ruin.py [preview.png]

Writes wintersmp/src/main/resources/data/wintersmp/structure/altar_ruin.nbt (needs nothing but Python; the preview needs
numpy and Pillow). The same every time. Positions are from the centre of the altar's base at ground level: x east, z south,
y 0 the ground. The altar's own platform (radius 5.5, built by Hypercrown) is left out.
"""
import gzip, math, os, struct, sys

HALF, LOW, HIGH = 14, -9, 23
RING = 10                       # the columns' circle; column i stands behind the altar's pillar i, 36 degrees apart
SHAFT = (0, -8)                 # the way down
LECTERN = (0, -7, 3)            # in the hidden room, past the stone from the way in
# How much of each column still stands (12 is whole). 2 and 3 flank the entrance, to the south.
HEIGHT = [12, 8, 12, 4, 6, 12, 12, 12, 12, 12]
COL = [(round(RING * math.cos(math.radians(36 * i))), round(RING * math.sin(math.radians(36 * i)))) for i in range(10)]
B = {}

def h(*a):
    v = 2166136261
    for n in a:
        v = ((v ^ (n & 0xffff)) * 16777619) & 0xffffffff
        v ^= v >> 13
    v = (v * 0x5bd1e995) & 0xffffffff
    return ((v ^ (v >> 15)) & 0xffffff) / 0x1000000

def smooth(x, y, z, s, seed):
    """Value noise, 0 to 1, in lumps about s blocks across."""
    fx, fy, fz = x / s, y / s, z / s
    ix, iy, iz = math.floor(fx), math.floor(fy), math.floor(fz)
    out = 0
    for a in (0, 1):
        for b in (0, 1):
            for c in (0, 1):
                w = 1
                for f, i, k in ((fx, ix, a), (fy, iy, b), (fz, iz, c)):
                    t = f - i
                    t = t * t * (3 - 2 * t)
                    w *= t if k else 1 - t
                out += w * h(ix + a, iy + b, iz + c, seed)
    return out

def put(x, y, z, name, **props):
    B[x, y, z] = (name, tuple(sorted((k, str(v).lower()) for k, v in props.items())))

def name(p): return B[p][0] if p in B else None

def stone(x, y, z):
    """Worn stone bricks: mossier near the ground and in patches."""
    moss = smooth(x, y, z, 4, 5) + (0.12 if y <= 2 else 0) - y * 0.006
    r = h(x, y, z, 1)
    if moss > 0.66 and r < 0.75: return 'mossy_stone_bricks' if r < 0.55 else 'mossy_cobblestone'
    if r < 0.17: return 'cracked_stone_bricks'
    if r < 0.24: return 'andesite'
    if r < 0.30: return 'tuff_bricks'
    if r < 0.33: return 'cobblestone'
    return 'stone_bricks'

def shaft(x, y, z):
    r = h(x, y, z, 2)
    if smooth(x, y, z, 4, 5) > 0.7 and r < 0.4: return 'mossy_stone_bricks'
    return 'polished_andesite' if r < 0.62 else 'andesite' if r < 0.84 else 'stone_bricks'

def angles():
    for x in range(-HALF, HALF + 1):
        for z in range(-HALF, HALF + 1):
            yield x, z, math.hypot(x, z), math.degrees(math.atan2(z, x)) % 360

def floor():
    for x, z, r, a in angles():
        if r <= 5.5 or r > 13.6: continue
        off = abs((a + 18) % 36 - 18) * math.pi / 180 * r    # blocks from the nearest column's line
        worn = smooth(x, 0, z, 5, 9) + max(0, r - 10.5) * 0.13
        n = h(x, z, 3)
        lane = abs(x) <= 1 and z > 0
        if worn > 0.72 and not (lane and r < 12):
            put(x, 0, z, 'grass_block' if n < 0.5 else 'moss_block' if n < 0.8 else 'coarse_dirt')
        elif worn > 0.62 and n < 0.5: put(x, 0, z, 'mossy_cobblestone' if n < 0.3 else 'cobblestone')
        elif off < 0.55 and r < 9: put(x, 0, z, 'polished_andesite')
        elif 7.4 < r <= 8.4: put(x, 0, z, 'polished_andesite' if n < 0.8 else 'andesite')
        elif 11.4 < r <= 12.4: put(x, 0, z, 'polished_tuff' if n < 0.7 else 'tuff')
        else: put(x, 0, z, stone(x, 0, z))
        put(x, -1, z, 'stone')

def columns():
    for i, (cx, cz) in enumerate(COL):
        top, whole = HEIGHT[i], HEIGHT[i] >= 12
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                corner = dx and dz
                x, z = cx + dx, cz + dz
                put(x, 0, z, 'stone_bricks'); put(x, -1, z, 'stone')
                put(x, 1, z, 'chiseled_stone_bricks' if not corner else stone(x, 1, z))
                if corner:
                    put(x, 2, z, 'stone_brick_slab', type='bottom', waterlogged=False)
                    if whole:
                        put(x, 11, z, stone(x, 11, z))
                        put(x, 10, z, 'stone_brick_slab', type='top', waterlogged=False)
                    continue
                for y in range(2, 11 if whole else top + 1):
                    # A snapped column ends in a jagged edge.
                    if not whole and (dx or dz) and y > top - 2 + 3 * h(x, z, 4): continue
                    put(x, y, z, shaft(x, y, z))
                if whole: put(x, 11, z, 'chiseled_stone_bricks')
        # The strip that wakes: chiseled tuff on the side facing the altar (nothing else here is chiseled tuff).
        sx, sz = (-(cx > 0) + (cx < 0), 0) if abs(cx) >= abs(cz) else (0, -(cz > 0) + (cz < 0))
        high = min(7, top - 1)
        for y in range(high - 2, high + 1):
            put(cx, y, cz, 'polished_andesite')
            put(cx + sx, y, cz + sz, 'chiseled_tuff')

def standing(a, spare=0.0):
    """Degrees from the nearest end of the half that still stands (column 5 round the north to column 0)."""
    return min(a - 180, 360 - a) + spare if a >= 180 else -min(180 - a, a) + spare

def arches():
    for x, z, r, a in angles():
        if not 9.0 <= r <= 11.9: continue
        t = standing(a)
        k = int(a // 36)
        u = (a - 36 * k - 18) / 18
        under = 7.4 + 3.3 * math.sqrt(max(0, 1 - u * u))
        ragged = 4 * h(x, z, 6)
        for y in range(8, 14):
            wide = 9.2 <= r <= 10.9 if y < 12 else 9.0 <= r <= 11.1 if y == 12 else True
            if not wide or y < under and y < 12: continue
            # Past the ends, a stub that breaks off sooner the lower it is.
            if t < 0 and -t > 4 + (y - 8) * 1.3 + ragged - (5 if y == 13 else 0): continue
            if (x, y, z) in B and y < 12: continue
            if y == 13 and r > 11.1:
                n = h(x, z, 7)
                if n < 0.16: continue
                put(x, y, z, 'oxidized_cut_copper_slab' if n < 0.55 else 'stone_brick_slab', type='bottom', waterlogged=False)
            elif y == 12: put(x, y, z, 'polished_tuff' if h(x, z, 8) < 0.55 else stone(x, y, z))
            else: put(x, y, z, stone(x, y, z))
    # The other column still whole keeps the start of its arches.
    cx, cz = COL[2]
    for dx, y in ((2, 11), (-2, 11), (2, 10), (3, 11)): put(cx + dx, y, cz, stone(cx + dx, y, cz))
    for dx in (-1, 0, 1, 2): put(cx + dx, 12, cz, 'polished_tuff')
    put(cx, 13, cz, 'oxidized_cut_copper_slab', type='bottom', waterlogged=False)

def dome():
    for x, z, r, a in angles():
        for y in range(13, HIGH):
            up = y - 12.5
            d = math.hypot(r / 10.6, up / 8.6)
            if not 0.895 <= d <= 1.0 or r < 3.7: continue
            t = standing(a)
            if t < 0 or up > 0.6 + t * 0.15 + (smooth(x, y, z, 3, 11) - 0.5) * 5: continue
            if smooth(x, y, z, 2.4, 12) > 0.80: continue      # holes
            rib = abs((a + 18) % 36 - 18) * math.pi / 180 * r < 0.6
            rim = r < 4.7
            put(x, y, z, 'oxidized_cut_copper' if rim and h(x, y, z, 13) < 0.6 else 'polished_andesite' if rib
                else 'tuff_bricks' if h(x, y, z, 14) < 0.2 else stone(x, y, z))

def fallen():
    # Column 3 came down across the grass by the entrance, and a drum of column 1 rolled in.
    def drum(xs, z):
        for x in xs:
            for dz, y in ((0, 0), (0, 1), (0, 2), (-1, 1), (1, 1)):
                if h(x, y, z + dz, 15) > 0.08: put(x, y, z + dz, shaft(x, y, z + dz))
    drum(range(-8, -4), 11); drum(range(5, 8), 9)
    put(-9, 1, 10, 'chiseled_stone_bricks')
    for x, z, r, a in angles():
        if not 6.6 < r < 13 or (x, 1, z) in B: continue
        if abs(x) <= 2 and z > 0 or abs(x) <= 2 and z < -9: continue
        n, lump = h(x, z, 16), smooth(x, 0, z, 3, 17)
        south = a < 180
        if n < (0.24 if south else 0.12) * (1.8 if lump > 0.6 else 0.6):
            kind = h(x, z, 18)
            if kind < 0.3: put(x, 1, z, 'mossy_cobblestone_slab' if kind < 0.15 else 'stone_brick_slab', type='bottom', waterlogged=False)
            elif kind < 0.55:
                put(x, 1, z, 'stone_brick_stairs', facing=('north', 'south', 'east', 'west')[int(h(x, z, 19) * 4)],
                    half='bottom', shape='straight', waterlogged=False)
            else:
                put(x, 1, z, stone(x, 1, z))
                if kind > 0.88: put(x, 2, z, 'cobblestone_slab', type='bottom', waterlogged=False)

def below():
    """A shaft behind the altar, in the lee of a heap of fallen dome, down to a round room under the altar."""
    air = []
    for x, z, r, a in angles():
        if r > 5.6: continue
        for y in range(-8, -2):
            if r <= 4.4 and -7 <= y <= -4: air.append((x, y, z)); continue
            put(x, y, z, stone(x, y + 40, z) if y > -8 else 'polished_tuff' if 2.4 < r < 3.5 else stone(x, 40, z))
    sx, sz = SHAFT
    for y in range(-8, 1):
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if (dx or dz) and (sx + dx, y, sz + dz) not in air: put(sx + dx, y, sz + dz, stone(sx + dx, y + 40, sz + dz))
        if y > -8: put(sx, y, sz, 'ladder', facing='south', waterlogged=False)
        else: put(sx, y, sz, 'stone_bricks')
    for z in range(sz + 1, -3):
        for y in (-7, -6): air.append((0, y, z))
        for x in (-1, 0, 1):
            for y in (-8, -7, -6, -5):
                if (x or y in (-8, -5)) and (x, y, z) not in air: put(x, y, z, stone(x, y + 40, z))
    for p in air:
        B.pop(p, None); put(*p, 'air')
    for x in (-3, 3):
        for z in (-2, 2):
            for y in range(-7, -3): put(x, y, z, 'chiseled_tuff_bricks' if y in (-7, -4) else 'polished_andesite')
    put(0, -7, 0, 'lodestone')
    put(0, -6, 0, 'amethyst_cluster', facing='up', waterlogged=False)
    for x, z in ((1, 1), (-1, 1), (1, -1), (-1, -1)): put(x, -8, z, 'calcite')
    for y in (-8,):
        for z in range(sz + 1, -1): put(0, y, z, 'calcite' if h(z, 20) < 0.7 else 'stone_bricks')
    for x, y, z, face in ((0, -6, 4, 'south'), (4, -5, 0, 'east'), (-4, -5, 0, 'west'), (-4, -6, 1, 'west'), (2, -5, -3, 'north'),
                          (-2, -6, -3, 'north'), (4, -6, 1, 'east'), (1, -4, 4, 'south'), (-1, -5, 4, 'south')):
        side = {'south': (0, 1), 'north': (0, -1), 'east': (1, 0), 'west': (-1, 0)}[face]
        if name((x, y, z)) == 'air' and name((x + side[0], y, z + side[1])) not in (None, 'air'):
            put(x, y, z, 'glow_lichen', **{f: f == face for f in ('north', 'south', 'east', 'west', 'up', 'down')}, waterlogged=False)
    # The heap: open only on the far side from the altar.
    for x in (-1, 0, 1):
        for z in (-9, -8, -7):
            for y in (1, 2, 3, 4):
                p = (x, y, z)
                B.pop(p, None)
                if x == 0 and z < -7 and y < 3: continue
                if y == 4 and (z != -8 or x == 1): continue
                if y == 3 and z == -9 and x == -1: continue
                put(*p, stone(*p) if y < 4 else 'mossy_cobblestone')
    for p in ((-2, 1, -8), (-2, 1, -7), (2, 1, -7), (-2, 2, -8), (2, 1, -8)):
        put(*p, stone(*p))
    # Pale stones lead round to it.
    for x, z in ((4, -5), (4, -6), (5, -7), (4, -8), (6, -4), (6, -2)):
        if math.hypot(x, z) > 5.6: put(x, 0, z, 'calcite')
    for x, z in ((2, -9), (1, -10), (0, -10), (0, -9)): put(x, 0, z, 'calcite')
    for x, z in ((0, -10), (0, -11), (1, -10), (-1, -10), (1, -11), (-1, -11)):
        for y in (1, 2): B.pop((x, y, z), None)

FULL = {'stone_bricks', 'cracked_stone_bricks', 'mossy_stone_bricks', 'andesite', 'polished_andesite', 'tuff_bricks', 'polished_tuff', 'tuff',
        'cobblestone', 'mossy_cobblestone', 'chiseled_stone_bricks', 'oxidized_cut_copper', 'grass_block', 'moss_block', 'chiseled_tuff', 'coarse_dirt'}

def settle():
    """Drops anything not joined to the ground through a face."""
    seen, todo = set(), [p for p in B if p[1] <= 0 and B[p][0] != 'air']
    seen.update(todo)
    while todo:
        x, y, z = todo.pop()
        for q in ((x+1,y,z),(x-1,y,z),(x,y+1,z),(x,y-1,z),(x,y,z+1),(x,y,z-1)):
            if q in B and q not in seen and B[q][0] != 'air': seen.add(q); todo.append(q)
    lost = [p for p in B if p not in seen and B[p][0] != 'air']
    for p in lost: del B[p]
    return len(lost)

def growth():
    solid = [p for p in B if B[p][0] in FULL]
    for x, y, z in sorted(solid):
        if y < 0: continue
        r = math.hypot(x, z)
        up = (x, y + 1, z)
        n = h(x, y, z, 21)
        lush = smooth(x, y, z, 4, 22)
        ground = B[x, y, z][0] in ('grass_block', 'moss_block')
        if up not in B and r > 5.6 and not (abs(x) <= 1 and y == 0 and (z > 0 or z < -6)):
            if ground:
                if n < 0.45: put(*up, 'short_grass')
                elif n < 0.55: put(*up, 'fern')
                elif n < 0.60: put(*up, 'oxeye_daisy')
                elif n < 0.63 : put(*up, 'azalea')
            elif lush > 0.58 and n < 0.42: put(*up, 'moss_carpet')
            elif y > 3 and lush > 0.64: put(*up, 'azalea_leaves', persistent=True, distance=7, waterlogged=False)
        # Ivy down the outside of what stands (leaves: true vines would creep over everything in time).
        if y >= 3 and lush > 0.66 and n < 0.5 and r > 8.5:
            q = (x + (x > 0) - (x < 0), y, z) if abs(x) > abs(z) else (x, y, z + (z > 0) - (z < 0))
            if q not in B and math.hypot(q[0], q[2]) <= HALF: put(*q, 'oak_leaves' if n < 0.2 else 'azalea_leaves', persistent=True, distance=7, waterlogged=False)
        # Hanging strands. Fully grown, so they get no longer.
        if y >= 9 and r > 3 and n > 0.86:
            length = 1 + int(h(x, y, z, 23) * 5)
            cells = [(x, y - k, z) for k in range(1, length + 1)]
            if not any(c in B or (x, y - length - k, z) in B for c in cells for k in (1, 2, 3)):
                for c in cells[:-1]: put(*c, 'cave_vines_plant', berries=False)
                put(*cells[-1], 'cave_vines', berries=False, age=25)

def build():
    floor(); columns(); arches(); dome(); fallen(); below()
    lost = settle(); growth()
    x, y, z = LECTERN
    put(x, y - 1, z, 'chiseled_stone_bricks'); put(x, y, z, 'lectern', facing='north', has_book=False, powered=False)
    for (a, b, c) in list(B):
        assert abs(a) <= HALF and abs(c) <= HALF and LOW <= b <= HIGH, (a, b, c)
        assert b < 1 or b > 10 or math.hypot(a, c) > 5.5, ('on the platform', a, b, c)
    return lost

# ---- the structure file ----
def s(v): v = v.encode(); return struct.pack('>H', len(v)) + v
def tag(t, n, body): return bytes([t]) + s(n) + body
def ints(v): return bytes([3]) + struct.pack('>i', len(v)) + b''.join(struct.pack('>i', i) for i in v)
def write(path):
    states, blocks = [], []
    for p in sorted(B, key=lambda p: (p[1], p[2], p[0])):
        if B[p] not in states: states.append(B[p])
        blocks.append(tag(9, 'pos', ints([p[0] + HALF, p[1] - LOW, p[2] + HALF])) + tag(3, 'state', struct.pack('>i', states.index(B[p]))) + b'\0')
    palette = [tag(8, 'Name', s('minecraft:' + n)) + (tag(10, 'Properties', b''.join(tag(8, k, s(v)) for k, v in ps) + b'\0') if ps else b'') + b'\0'
               for n, ps in states]
    lst = lambda items: bytes([10]) + struct.pack('>i', len(items)) + b''.join(items)
    body = (tag(3, 'DataVersion', struct.pack('>i', 3955)) + tag(9, 'size', ints([2 * HALF + 1, HIGH - LOW + 1, 2 * HALF + 1]))
            + tag(9, 'palette', lst(palette)) + tag(9, 'blocks', lst(blocks)) + tag(9, 'entities', lst([])) + b'\0')
    with open(path, 'wb') as f, gzip.GzipFile(filename='', mode='wb', fileobj=f, mtime=0) as g: g.write(b'\x0a\0\0' + body)

# ---- a rough picture of it ----
COLORS = {'grass_block': (110,150,70), 'moss_block': (90,110,45), 'moss_carpet': (95,115,48), 'coarse_dirt': (119,85,59), 'calcite': (223,224,220),
          'polished_andesite': (146,149,148), 'andesite': (136,136,137), 'tuff_bricks': (98,103,95), 'polished_tuff': (105,110,102), 'tuff': (108,109,102),
          'chiseled_tuff': (230,160,40), 'cracked_stone_bricks': (112,111,112), 'mossy_stone_bricks': (112,121,100), 'mossy_cobblestone': (104,118,88),
          'cobblestone': (120,120,120), 'oxidized_cut_copper': (80,153,126), 'oxidized_cut_copper_slab': (80,153,126), 'azalea_leaves': (90,115,44),
          'oak_leaves': (70,110,45), 'cave_vines': (90,109,41), 'cave_vines_plant': (90,109,41), 'lectern': (150,110,60), 'short_grass': (110,150,70),
          'fern': (100,140,65), 'azalea': (101,125,48), 'lodestone': (150,150,155), 'amethyst_cluster': (164,127,207), 'ladder': (125,97,55)}
def view(job):
    """One picture, stepping each unfinished ray from block to block."""
    import numpy as np
    g, eye, look = job
    W, H = 640, 480
    e = np.array(eye, float); f = np.array(look, float) - e; f /= np.linalg.norm(f)
    rt = np.cross(f, [0, 1, 0]); rt /= np.linalg.norm(rt); u = np.cross(rt, f)
    px, py = np.meshgrid((np.arange(W) - W / 2) / (H / 2) * 0.72, -(np.arange(H) - H / 2) / (H / 2) * 0.72)
    d = (f + px[..., None] * rt + py[..., None] * u).reshape(-1, 3)
    d[np.abs(d) < 1e-9] = 1e-9
    img = np.full((W * H, 3), (150, 185, 235), np.uint8)
    cell = np.tile(np.floor(e + 0.5), (W * H, 1)); step = np.sign(d)
    delta = np.abs(1 / d); side = (cell + step * 0.5 - e) / d
    idx = np.arange(W * H)
    for _ in range(170):
        ax = side.argmin(1); r = np.arange(len(ax))
        cell[r, ax] += step[r, ax]; side[r, ax] += delta[r, ax]
        i = (cell + (30, 1, 30)).astype(int)
        ok = (i >= 0).all(1) & (i[:, 0] < 61) & (i[:, 2] < 61) & (i[:, 1] < 30)
        c = np.zeros((len(ax), 3), np.uint8); c[ok] = g[i[ok, 0], i[ok, 1], i[ok, 2]]
        hit = c.any(1)
        img[idx[hit]] = np.clip(c[hit] * np.array([0.68, 1.05, 0.85])[ax[hit]][:, None], 0, 255)
        on = ~hit & ~((cell[:, 1] < -1) & (step[:, 1] < 0))
        cell, side, step, delta, idx = cell[on], side[on], step[on], delta[on], idx[on]
        if not len(idx): break
    return img.reshape(H, W, 3)

def preview(path):
    import numpy as np
    from concurrent.futures import ProcessPoolExecutor
    from PIL import Image
    g = np.zeros((61, 30, 61, 3), np.uint8)
    g[:, 1, :] = (100, 140, 65)
    for x, z, r, a in angles():
        if r <= 5.5: g[x + 30, 2, z + 30] = (125, 125, 126)
    for x, y, z in [(round(4.75*math.cos(math.radians(36*i))), y, round(4.75*math.sin(math.radians(36*i)))) for i in range(10) for y in (2, 3)] + [(0, 3, 0)]:
        g[x + 30, y + 1, z + 30] = (150, 148, 150)
    for (x, y, z), (nm, _) in B.items():
        if y >= 0 and nm != 'air': g[x + 30, y + 1, z + 30] = COLORS.get(nm, (122, 121, 122))
    jobs = [(g, *v) for v in (((6, 9, 34), (0, 9, 0)), ((-30, 16, 20), (0, 8, 0)), ((0, 2.7, 13), (0, 8, -6)), ((20, 30, -24), (0, 6, 0)))]
    with ProcessPoolExecutor(4) as pool: shots = list(pool.map(view, jobs))
    Image.fromarray(np.vstack([np.hstack(shots[:2]), np.hstack(shots[2:])])).save(path)

if __name__ == '__main__':
    lost = build()
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
    write(os.path.join(root, 'wintersmp/src/main/resources/data/wintersmp/structure/altar_ruin.nbt'))
    print(len(B), 'blocks,', lost, 'unsupported ones dropped')
    if len(sys.argv) > 1: preview(sys.argv[1])
