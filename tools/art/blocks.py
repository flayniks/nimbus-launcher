"""Original 16x16 block textures for the launcher's art. Nothing here comes from the game's
files: every texture is painted from noise and a small palette.

    tex('grass_top')  ->  16x16x3 float array, 0..1 sRGB
"""
import numpy as np

N = 16


def rng(name):
    seed = 7
    for ch in name:
        seed = (seed * 131 + ord(ch)) % (2 ** 31)
    return np.random.default_rng(seed)


def rgb(h):
    return np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)])


def smooth(r, cell):
    """Tiling value noise with the given cell size."""
    g = r.random((N // cell, N // cell))
    out = np.zeros((N, N))
    for y in range(N):
        for x in range(N):
            fx, fy = x / cell, y / cell
            x0, y0 = int(fx), int(fy)
            tx, ty = fx - x0, fy - y0
            tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
            w = g.shape[0]
            a = g[y0 % w, x0 % w] * (1 - tx) + g[y0 % w, (x0 + 1) % w] * tx
            b = g[(y0 + 1) % w, x0 % w] * (1 - tx) + g[(y0 + 1) % w, (x0 + 1) % w] * tx
            out[y, x] = a * (1 - ty) + b * ty
    return out


def palette(v, cols):
    """Maps 0..1 values to a stepped palette, which is what makes it read as pixel art."""
    cols = [rgb(c) for c in cols]
    i = np.clip((v * len(cols)).astype(int), 0, len(cols) - 1)
    return np.array(cols)[i]


def mix(r, coarse=0.5, cell=4):
    v = smooth(r, cell) * coarse + r.random((N, N)) * (1 - coarse)
    return (v - v.min()) / (v.max() - v.min())


def dirt(name='dirt'):
    r = rng(name)
    return palette(mix(r, 0.35), ['5d4030', '6d4c37', '7a5540', '866049', '94705a'])


def grass_top(cols=('4f8a34', '5a9a3b', '66a844', '74b84e', '86c95c')):
    return palette(mix(rng('grass_top'), 0.4), list(cols))


def side_with_top(top_cols, name, depth=(2, 5), base=None):
    r = rng(name)
    img = dirt() if base is None else base
    img = img.copy()
    edge = r.integers(depth[0], depth[1], N)
    top = palette(mix(r, 0.3), list(top_cols))
    for x in range(N):
        d = edge[x]
        img[:d, x] = top[:d, x]
        if d < N:
            img[d, x] = img[d, x] * 0.72
    return img


def stone(name='stone', cols=('6b6d72', '75777c', '7f8186', '898b90', '94969b')):
    r = rng(name)
    v = mix(r, 0.55)
    img = palette(v, list(cols))
    for _ in range(5):                        # short horizontal cracks
        y, x, n = r.integers(1, 15), r.integers(0, 12), r.integers(3, 6)
        img[y, x:x + n] *= 0.84
        img[y - 1, x:x + n] = np.clip(img[y - 1, x:x + n] * 1.08, 0, 1)
    return img


def cobble(name='cobble', cols=('55575c', '6b6d72', '82848a', '9a9ca2')):
    r = rng(name)
    pts = r.random((9, 2)) * N
    img = np.zeros((N, N, 3))
    c = [rgb(h) for h in cols]
    for y in range(N):
        for x in range(N):
            d = []
            for i, (px, py) in enumerate(pts):
                dx = min(abs(x - px), N - abs(x - px))
                dy = min(abs(y - py), N - abs(y - py))
                d.append((np.hypot(dx, dy), i))
            d.sort()
            gap = d[1][0] - d[0][0]
            k = c[1 + d[0][1] % 3]
            img[y, x] = c[0] if gap < 0.9 else k * (0.94 + 0.12 * r.random())
    return img


def ore(gems, name, base=None):
    r = rng(name)
    img = (stone() if base is None else base).copy()
    dark, mid, light = [rgb(h) for h in gems]
    for cx, cy in ((4, 3), (11, 5), (6, 9), (12, 12), (3, 13), (9, 2)):
        cx += r.integers(-1, 2)
        cy += r.integers(-1, 2)
        for dx, dy, col in ((0, 0, light), (1, 0, mid), (0, 1, mid), (1, 1, dark), (-1, 1, dark), (2, 0, dark), (-1, 0, mid)):
            x, y = (cx + dx) % N, (cy + dy) % N
            if r.random() > 0.12:
                img[y, x] = col
    return img


def planks(cols=('8a6538', '9c7443', 'a9804c', 'b88f58'), name='planks'):
    r = rng(name)
    img = np.zeros((N, N, 3))
    for row in range(4):
        tone = r.random(N) * 0.5 + r.random() * 0.4
        for yy in range(4):
            grain = np.clip(tone + r.random(N) * 0.28, 0, 0.99)
            img[row * 4 + yy] = palette(grain, list(cols))
        img[row * 4 + 3] = rgb(cols[0]) * 0.72
        img[row * 4:row * 4 + 3, (row * 7 + 3) % N] = rgb(cols[0]) * 0.8
    return img


def log_side(cols=('4a3621', '5a4329', '6b5133', '7b6040'), name='log'):
    r = rng(name)
    col = r.random(N)
    img = np.zeros((N, N, 3))
    for x in range(N):
        v = np.clip(col[x] * 0.7 + np.repeat(r.random(4), 4) * 0.3, 0, 0.99)
        img[:, x] = palette(v, list(cols))
    return img


def log_top(bark=('4a3621', '5a4329'), wood=('8a6538', 'b08a55', 'c49d66'), name='logtop'):
    img = np.zeros((N, N, 3))
    r = rng(name)
    for y in range(N):
        for x in range(N):
            d = max(abs(x - 7.5), abs(y - 7.5))
            if d > 6.6:
                img[y, x] = rgb(bark[r.integers(0, 2)])
            else:
                img[y, x] = rgb(wood[int(d) % len(wood)]) * (0.96 + 0.08 * r.random())
    return img


def leaves(cols=('2f5f1c', '3f7a26', '519232', '66aa40', '7fc252'), name='leaves'):
    return palette(np.clip(mix(rng(name), 0.2, 2), 0, 1), list(cols))


def sand():
    return palette(mix(rng('sand'), 0.4), ['d1bd84', 'dac891', 'e2d19d', 'ead9a8'])


def snow():
    return palette(mix(rng('snow'), 0.6), ['e2edf5', 'ebf3f9', 'f4f9fc', 'fcfeff'])


def water():
    r = rng('water')
    v = smooth(r, 4) * 0.7 + np.repeat(smooth(r, 2)[:, :1], N, 1) * 0.3
    return palette(v, ['2b5fb8', '3169c4', '3a76d0', '4686dc'])


def bricks(cols=('7d3b30', '8f473a', 'a05446', 'b06353'), mortar='b9aca0', name='bricks'):
    r = rng(name)
    img = np.zeros((N, N, 3))
    for y in range(N):
        for x in range(N):
            row = y // 4
            if y % 4 == 3 or (x + (row % 2) * 4) % 8 == 7:
                img[y, x] = rgb(mortar) * (0.9 + 0.1 * r.random())
            else:
                img[y, x] = rgb(cols[r.integers(0, 4)])
    return img


def netherrack():
    return palette(mix(rng('nether'), 0.45, 2), ['4a1a1a', '5e2222', '712b2a', '863836', '9a4a45'])


def obsidian():
    return palette(mix(rng('obsidian'), 0.6), ['0e0a18', '161026', '211738', '33244f'])


def glow(cols=('8a5a24', 'c98d3a', 'f2c265', 'ffe9a8'), name='glow'):
    return palette(mix(rng(name), 0.45, 2), list(cols))


def lava():
    return palette(mix(rng('lava'), 0.75), ['b8330a', 'd9530d', 'f27c1a', 'ffb03a'])


def amethyst():
    return palette(mix(rng('amethyst'), 0.35, 2), ['4c2f80', '6843a8', '8a5fce', 'b48df0', 'dcc5ff'])


def ice():
    r = rng('ice')
    img = palette(mix(r, 0.7), ['7fb0ee', '8fbdf4', '9ecaf8', 'b0d7fc'])
    for i in range(3):
        x, y = r.integers(1, 9), r.integers(2, 14)
        for k in range(5):
            img[(y - k) % N, x + k] = rgb('d6ecff')
    return img


def tnt_side():
    r = rng('tnt')
    img = palette(mix(r, 0.2, 2), ['a8261b', 'c03222', 'd4402c', 'de5a40'])
    img[:, ::4] *= 0.72
    img[5:11] = rgb('ece6da')
    img[5] = img[10] = rgb('c9c2b4')
    for x, y in ((2, 7), (3, 7), (4, 7), (3, 8), (3, 9), (6, 7), (6, 8), (6, 9), (7, 7), (8, 8), (9, 7), (9, 8), (9, 9), (11, 7), (12, 7), (13, 7), (12, 8), (12, 9)):
        img[y, x] = rgb('26201c')
    return img


def tnt_top():
    img = palette(mix(rng('tntt'), 0.2, 2), ['a8261b', 'c03222', 'd4402c'])
    for y in range(N):
        for x in range(N):
            if (x % 4 in (1, 2)) and (y % 4 in (1, 2)):
                img[y, x] = rgb('e6dcc8')
    img[6:10, 6:10] = rgb('4c4038')
    return img


def crafting_top():
    img = planks(name='ct')
    img[0] = img[15] = img[:, 0] = img[:, 15] = rgb('5b3f22')
    for i in (5, 10):
        img[2:14, i] = rgb('6b4a28')
        img[i, 2:14] = rgb('6b4a28')
    return img


def crafting_side():
    img = planks(name='cs')
    img[:3] = rgb('6b4a28')
    img[3] = rgb('4a3219')
    for y, x, c in ((6, 3, 'c8ccd4'), (6, 4, 'c8ccd4'), (6, 5, 'aeb3bd'), (7, 4, '6b4a28'), (8, 4, '6b4a28'), (9, 4, '6b4a28'), (10, 4, '6b4a28'),
                    (6, 10, 'c8ccd4'), (7, 11, 'c8ccd4'), (8, 12, 'aeb3bd'), (9, 11, '6b4a28'), (10, 10, '6b4a28'), (6, 11, 'c8ccd4'), (7, 12, 'c8ccd4')):
        img[y, x] = rgb(c)
    return img


def furnace():
    img = cobble('furn')
    img[0] = img[15] = rgb('55575c')
    img[8:14, 3:13] = rgb('26262a')
    img[7, 4:12] = rgb('3a3a40')
    r = rng('fire')
    for x in range(4, 12):
        h = r.integers(2, 5)
        img[14 - h:14, x] = rgb('f28a1e')
        img[13, x] = rgb('ffd257')
    img[3:5, 4:12] = rgb('3a3a40')
    return img


def bookshelf():
    img = planks(name='bs')
    r = rng('books')
    cols = ['a33a32', '3c6ea8', '4e8a45', 'b08a3a', '6a4a8c', '8a5a3a']
    for top in (2, 9):
        img[top:top + 5, 1:15] = rgb('2e2115')
        x = 1
        while x < 15:
            w = r.integers(1, 3)
            h = r.integers(0, 2)
            c = rgb(cols[r.integers(0, 6)])
            for i in range(x, min(15, x + w)):
                img[top + h:top + 5, i] = c * (0.85 + 0.15 * (i == x))
            x += w
    return img


def pumpkin_side(face=False):
    r = rng('pumpkin')
    img = palette(mix(r, 0.2, 2), ['c76a14', 'd87a1a', 'e58a24', 'ee9a36'])
    img[:, [2, 5, 10, 13]] *= 0.82
    if face:
        lit, edge = rgb('ffe27a'), rgb('6b3408')
        for y, x in ((5, 3), (5, 4), (4, 4), (6, 3), (6, 4), (6, 5), (5, 11), (5, 12), (4, 11), (6, 10), (6, 11), (6, 12), (10, 3), (10, 4), (11, 4), (11, 5), (11, 6), (10, 6), (11, 7), (11, 8), (10, 9), (11, 9), (11, 10), (11, 11), (10, 11), (10, 12), (12, 6), (12, 9)):
            img[y, x] = lit
        for x in (3, 4, 5, 10, 11, 12):
            img[7, x] = edge
    return img


def pumpkin_top():
    img = pumpkin_side()
    img[6:10, 6:10] = rgb('6f7a32')
    return img


def melon():
    r = rng('melon')
    img = palette(mix(r, 0.3, 2), ['4f7a1f', '5e8c26', '6f9f30', '86b53f'])
    img[:, [1, 2, 7, 8, 13]] = palette(r.random((N, 5)), ['a3b03a', 'b5c048', 'c4cd58'])
    return img


def metal(cols, name):
    r = rng(name)
    img = palette(np.clip(mix(r, 0.6) * 0.5 + np.linspace(0.45, 0, N)[:, None] + np.linspace(0.1, 0, N)[None], 0, 0.99), cols)
    img[0] = img[:, 0] = rgb(cols[-1])
    img[15] = img[:, 15] = rgb(cols[0]) * 0.85
    return img


def slime():
    img = palette(mix(rng('slime'), 0.6), ['5fae4e', '6fbe5c', '80cd6b', '93da7e'])
    img[0] = img[15] = img[:, 0] = img[:, 15] = rgb('4c9440')
    img[4:12, 4:12] *= 0.8
    return img


def chest(front=False):
    img = planks(('7a5020', '8f6028', 'a47132', 'b5813e'), 'chest')
    img[0] = img[15] = img[:, 0] = img[:, 15] = rgb('3b2610')
    img[5] = rgb('3b2610')
    if front:
        img[4:8, 7:9] = rgb('d9dce2')
        img[7, 7:9] = rgb('9ca1ab')
    return img


CHERRY = ('d67ba4', 'e592b6', 'f0a9c6', 'f8c0d6', 'ffd8e6')
SPRUCE = ('1f3f2c', '28503a', '326046', '3d7053', '4a8263')
AUTUMN = ('a8481a', 'c25f1e', 'd97a26', 'e89a35', 'f3b94c')

TEX = {
    'dirt': dirt, 'grass_top': grass_top, 'stone': stone, 'cobble': cobble, 'planks': planks, 'log': log_side, 'log_top': log_top, 'leaves': leaves,
    'grass_side': lambda: side_with_top(('4f8a34', '5a9a3b', '66a844', '74b84e'), 'grass_side'),
    'sand': sand, 'snow': snow, 'water': water, 'bricks': bricks, 'netherrack': netherrack, 'obsidian': obsidian, 'glowstone': glow, 'lava': lava,
    'snow_side': lambda: side_with_top(('e2edf5', 'ebf3f9', 'f4f9fc'), 'snow_side'),
    'cherry_leaves': lambda: leaves(CHERRY, 'cherry'), 'spruce_leaves': lambda: leaves(SPRUCE, 'spruce'), 'autumn_leaves': lambda: leaves(AUTUMN, 'autumn'),
    'cherry_log': lambda: log_side(('2e1a22', '3a222b', '472c36', '553742'), 'clog'), 'birch_log': lambda: log_side(('b9b5a8', 'd8d4c8', 'e6e2d6', 'efece2'), 'blog'),
    'dark_planks': lambda: planks(('3f2a17', '4a331d', '563d24', '64492d'), 'dplanks'), 'amethyst': amethyst, 'ice': ice,
    'tnt_side': tnt_side, 'tnt_top': tnt_top, 'crafting_top': crafting_top, 'crafting_side': crafting_side, 'furnace': furnace, 'bookshelf': bookshelf,
    'pumpkin_face': lambda: pumpkin_side(True), 'pumpkin_side': pumpkin_side, 'pumpkin_top': pumpkin_top, 'melon': melon, 'slime': slime,
    'chest_front': lambda: chest(True), 'chest_side': chest,
    'diamond_ore': lambda: ore(('2a9da8', '4fd6dc', 'b5fbf8'), 'dia'), 'gold_ore': lambda: ore(('b8861c', 'f0c33c', 'fff09a'), 'gold'),
    'redstone_ore': lambda: ore(('7a0c08', 'd81f14', 'ff7a66'), 'red'), 'emerald_ore': lambda: ore(('0c7a34', '1fc95c', 'a8ffc6'), 'eme'),
    'lapis_ore': lambda: ore(('1b3a8f', '2f5cc9', '86a8ff'), 'lap'), 'iron_ore': lambda: ore(('8f6a50', 'd3a583', 'f3d8c0'), 'iro'),
    'deepslate': lambda: stone('deep', ('303036', '38383f', '414149', '4b4b54', '565660')),
    'gold_block': lambda: metal(['c98f17', 'e6b325', 'f6d143', 'ffe778', 'fff6b8'], 'goldb'),
    'diamond_block': lambda: metal(['35a9ad', '55cfd0', '7be6e2', 'a5f5ef', 'd8fffb'], 'diab'),
    'emerald_block': lambda: metal(['128a3c', '1fb452', '3fd673', '74ee9b', 'baffcf'], 'emeb'),
    'copper': lambda: metal(['98482c', 'b4593a', 'c86f4d', 'd98a66', 'eba98a'], 'cop'),
    'iron_block': lambda: metal(['a9abb0', 'c3c5ca', 'd8dade', 'e8eaed', 'f8f9fb'], 'irob'),
}

_cache = {}


def tex(name):
    if name not in _cache:
        _cache[name] = np.clip(TEX[name](), 0, 1)
    return _cache[name]
