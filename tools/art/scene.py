"""Renders the launcher's voxel landscapes with Blender (Cycles).

    blender -b --python tools/art/scene.py -- <scene|all> <outdir> [width height samples]

Scenes: meadow, dusk, night, cherry, snow, autumn, nether. World, textures and light are all
generated here, so the art is ours to ship.
"""
import math
import os
import sys

import bpy
import numpy as np
from mathutils import Vector

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import blocks  # noqa: E402

argv = sys.argv[sys.argv.index('--') + 1:]
WHICH, OUT = argv[0], argv[1]
RW, RH, SPP = (int(a) for a in (argv[2:5] if len(argv) > 4 else (2000, 800, 96)))

W, D, H = 260, 230, 74
CX = W // 2
SEA = 18

# block id -> (top, side, bottom)
B = {
    'grass': ('grass_top', 'grass_side', 'dirt'), 'dirt': ('dirt',) * 3, 'stone': ('stone',) * 3, 'cobble': ('cobble',) * 3, 'sand': ('sand',) * 3,
    'snow': ('snow', 'snow_side', 'dirt'), 'snowblock': ('snow',) * 3, 'log': ('log_top', 'log', 'log_top'), 'leaves': ('leaves',) * 3, 'planks': ('planks',) * 3,
    'dark': ('dark_planks',) * 3, 'cleaves': ('cherry_leaves',) * 3, 'clog': ('log_top', 'cherry_log', 'log_top'), 'sleaves': ('spruce_leaves',) * 3,
    'aleaves': ('autumn_leaves',) * 3, 'blog': ('log_top', 'birch_log', 'log_top'), 'netherrack': ('netherrack',) * 3, 'obsidian': ('obsidian',) * 3,
    'glow': ('glowstone',) * 3, 'lava': ('lava',) * 3, 'water': ('water',) * 3, 'pumpkin': ('pumpkin_top', 'pumpkin_face', 'pumpkin_top'), 'ice': ('ice',) * 3,
    'diamond': ('diamond_ore',) * 3, 'gold': ('gold_ore',) * 3, 'window': ('glowstone',) * 3, 'bricks': ('bricks',) * 3,
}
IDS = {n: i + 1 for i, n in enumerate(B)}
TILES = sorted({t for v in B.values() for t in v})
TI = {t: i for i, t in enumerate(TILES)}
EMIT = {'glow': 14, 'lava': 9, 'window': 16}


def noise(shape, cell, seed):
    r = np.random.default_rng(seed)
    gw, gd = shape[0] // cell + 3, shape[1] // cell + 3
    g = r.random((gw, gd))
    x, y = np.meshgrid(np.arange(shape[0]) / cell, np.arange(shape[1]) / cell, indexing='ij')
    x0, y0 = x.astype(int), y.astype(int)
    tx, ty = x - x0, y - y0
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    return (g[x0, y0] * (1 - tx) + g[x0 + 1, y0] * tx) * (1 - ty) + (g[x0, y0 + 1] * (1 - tx) + g[x0 + 1, y0 + 1] * tx) * ty


def fbm(shape, cell, seed, octs=4):
    out, amp, tot = 0, 1.0, 0
    for o in range(octs):
        out = out + noise(shape, max(2, cell >> o), seed + o * 17) * amp
        tot += amp
        amp *= 0.5
    return out / tot


class World:
    def __init__(self, seed):
        self.v = np.zeros((W, D, H), np.uint8)
        self.r = np.random.default_rng(seed)

    def put(self, x, y, z, b, over=True):
        if 0 <= x < W and 0 <= y < D and 0 <= z < H and (over or self.v[x, y, z] == 0):
            self.v[x, y, z] = IDS[b]

    def box(self, x0, y0, z0, x1, y1, z1, b):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    if b is None:
                        self.v[x, y, z] = 0
                    else:
                        self.put(x, y, z, b)

    def top(self, x, y):
        col = np.nonzero(self.v[x, y])[0]
        return int(col[-1]) if len(col) else 0

    def tree(self, x, y, kind='oak', size=0):
        r, z = self.r, self.top(x, y) + 1
        if kind == 'spruce':
            h = 9 + int(r.integers(0, 5)) + size
            for k in range(h):
                self.put(x, y, z + k, 'log')
            rad = 3.4
            for k in range(3, h + 2):
                t = (k - 3) / (h - 2)
                q = rad * (1 - t) * (1.0 if k % 2 else 0.66) + 0.35
                for dx in range(-4, 5):
                    for dy in range(-4, 5):
                        if dx * dx + dy * dy <= q * q + 0.3:
                            self.put(x + dx, y + dy, z + k, 'sleaves', False)
            return
        log, leaf = {'oak': ('log', 'leaves'), 'cherry': ('clog', 'cleaves'), 'autumn': ('blog', 'aleaves')}[kind]
        h = 5 + int(r.integers(0, 3)) + size
        for k in range(h):
            self.put(x, y, z + k, log)
        q = (3.4 if kind == 'cherry' else 2.7) + size * 0.35 + r.random() * 0.5
        flat = 0.62 if kind == 'cherry' else 0.85
        for dx in range(-6, 7):
            for dy in range(-6, 7):
                for dz in range(-4, 6):
                    d = math.sqrt(dx * dx + dy * dy + (dz / flat) ** 2)
                    if d <= q - r.random() * 0.8:
                        self.put(x + dx, y + dy, z + h - 1 + dz, leaf, False)

    def cabin(self, x, y, wall='planks', post='log', roof='dark'):
        """A little house facing the camera (-y), door lit from inside."""
        w, d, h = 10, 8, 5
        z = min(self.top(x + i, y + j) for i in (0, w) for j in (0, d))
        self.box(x - 1, y - 2, z + 1, x + w + 1, y + d + 1, min(H - 1, z + 22), None)
        self.box(x, y, z - 3, x + w, y + d, z, 'cobble')
        self.box(x, y, z + 1, x + w, y + d, z + h, wall)
        self.box(x + 1, y + 1, z + 1, x + w - 1, y + d - 1, z + h, None)
        self.box(x + 1, y + 1, z + h, x + w - 1, y + d - 1, z + h, wall)
        for px, py in ((x, y), (x + w, y), (x, y + d), (x + w, y + d)):
            self.box(px, py, z + 1, px, py, z + h, post)
        for i in range(0, 7):                                     # stepped gable roof, ridge along y
            for yy in range(y - 1, y + d + 2):
                for zz in (z + h + i,):
                    self.put(x - 1 + i, yy, zz, roof)
                    self.put(x + w + 1 - i, yy, zz, roof)
            if i:
                for yy in (y, y + d):
                    self.box(x + i, yy, z + h + i, x + w - i, yy, z + h + i, wall)
        self.box(x + w // 2, y, z + 1, x + w // 2, y, z + 2, None)  # door
        self.box(x + w // 2, y + 1, z + 1, x + w // 2, y + 1, z + 2, 'window')
        for wx in (x + 2, x + w - 2):
            self.box(wx, y, z + 3, wx, y, z + 3, 'window')
            self.box(wx, y, z + 2, wx, y, z + 2, 'window')
        self.box(x + 5, y, z + h + 2, x + 5, y, z + h + 2, 'window')
        for yy in (y + 3, y + 5):
            self.box(x, yy, z + 2, x, yy, z + 3, 'window')
        self.box(x + w - 2, y + d - 2, z + h, x + w - 2, y + d - 2, z + h + 8, 'bricks')
        return z


def land(seed, surface='grass', snowline=46, amp=1.0):
    w = World(seed)
    x, y = np.meshgrid(np.arange(W), np.arange(D), indexing='ij')
    far = np.clip((y - 104) / 84, 0, 1) ** 1.35                      # mountains rise towards the back
    mid = 24 * np.sin(y / 27 + 0.5) * np.clip(1.15 - y / 170, 0.25, 1)
    river = np.abs((x - CX) - mid - 2)
    hills = SEA + 3.5 + fbm((W, D), 44, seed, 3) * 15 - 3
    # broad steps with flat grass between them, the way the game's plains look
    step = 3.0
    q = hills / step
    f = q - np.floor(q)
    hills = (np.floor(q) + np.clip((f - 0.62) / 0.38, 0, 1)) * step
    ridge = 1 - np.abs(fbm((W, D), 58, seed + 5, 4) * 2 - 1)
    spread = 0.62 + 0.38 * np.clip(np.abs(x - CX - 8) / 70, 0, 1)   # lower in the middle: a pass with sky in it
    h = hills + far * (ridge ** 2.2 * 44 * amp * spread + 2)
    width = 11 + y * 0.045
    valley = np.clip(1.5 - river / width, 0, 1) * np.clip(1 - (y - 120) / 40, 0, 1)
    valley = valley * valley * (3 - 2 * valley)
    h = h * (1 - valley) + (SEA - 4) * valley
    h = np.clip(h, 3, H - 4).astype(int)
    peak = fbm((W, D), 16, seed + 9, 3)
    gx = np.abs(np.diff(h, axis=0, append=h[-1:]))
    gy = np.abs(np.diff(h, axis=1, append=h[:, -1:]))
    steepm = np.maximum(gx, gy)
    for i in range(W):
        for j in range(D):
            t, steep = int(h[i, j]), int(steepm[i, j])
            w.v[i, j, :t] = IDS['stone']
            w.v[i, j, max(0, t - 3):t] = IDS['dirt']
            sl = snowline + int(peak[i, j] * 9) - 4
            if t <= SEA:
                w.v[i, j, max(0, t - 2):t + 1] = IDS['sand']
            elif t >= sl:
                w.v[i, j, max(0, t - 2):t + 1] = IDS['snowblock']
                if steep > 2:
                    w.v[i, j, t] = IDS['stone']
            elif steep > 3 or t > sl - 9 - int(peak[i, j] * 7):
                w.v[i, j, max(0, t - 3):t + 1] = IDS['stone']
            else:
                w.v[i, j, t] = IDS[surface]
            if t < SEA:
                w.v[i, j, t + 1:SEA + 1] = IDS['water']
    w.h = h
    return w


def plants(w, flowers, seed, n=9000, tall=0.8):
    """Tall grass and flowers: two crossed sheets of pixels each, coloured per pixel."""
    r = np.random.default_rng(seed)
    grass = ['4f8a34', '5a9a3b', '66a844', '74b84e', '86c95c']
    vs, cols = [], []
    patch = fbm((W, D), 14, seed + 2, 2)
    for _ in range(n):
        x, y = int(r.integers(2, W - 2)), int(min(D - 3, 1 + abs(r.normal(0, 60))))
        t = w.h[x, y]
        if w.v[x, y, t] not in (IDS['grass'], IDS['snow']) or t + 1 >= H or w.v[x, y, t + 1] != 0:
            continue
        flower = r.random() < (0.55 if patch[x, y] > 0.55 else 0.04) and len(flowers)
        if not flower and (r.random() > tall or w.v[x, y, t] == IDS['snow']):
            continue
        px = {}
        if flower:
            c = flowers[int(patch[x, y] * 37 + r.integers(0, 2)) % len(flowers)]
            hgt = int(r.integers(5, 9))
            for k in range(hgt):
                px[(7, k)] = grass[1]
            px[(6, 2)] = px[(8, 3)] = grass[2]
            for dx, dy in ((-1, 0), (1, 0), (0, 1), (0, -1), (-1, 1), (1, 1)):
                px[(7 + dx, hgt + dy)] = c
            px[(7, hgt)] = 'ffe27a'
        else:
            for c in range(1, 15, 2):
                lean, hh = int(r.integers(-1, 2)), int(r.integers(4, 13))
                for k in range(hh):
                    px[(c + (lean if k > hh // 2 else 0), k)] = grass[min(4, 1 + k * 4 // 13)]
        ox, oy = r.uniform(-0.15, 0.15, 2)
        for a in (0.785, 2.356):
            ca, sa = math.cos(a), math.sin(a)
            for (u, k), c in px.items():
                a0, a1, z0, z1 = u / 16 - 0.5, (u + 1) / 16 - 0.5, t + 1 + k / 16, t + 1 + (k + 1) / 16
                bx, by = x + 0.5 + ox - W / 2, y + 0.5 + oy
                vs += [(bx + a0 * ca, by + a0 * sa, z0), (bx + a1 * ca, by + a1 * sa, z0), (bx + a1 * ca, by + a1 * sa, z1), (bx + a0 * ca, by + a0 * sa, z1)]
                cols.append(c)
    if not vs:
        return
    vs = np.array(vs)
    n = len(vs) // 4
    me = bpy.data.meshes.new('plants')
    me.vertices.add(len(vs))
    me.vertices.foreach_set('co', vs.ravel())
    me.loops.add(len(vs))
    me.loops.foreach_set('vertex_index', np.arange(len(vs)))
    me.polygons.add(n)
    me.polygons.foreach_set('loop_start', np.arange(0, len(vs), 4))
    me.polygons.foreach_set('loop_total', np.full(n, 4))
    lut = {c: [*(blocks.rgb(c) ** 2.2), 1] for c in set(cols)}
    me.color_attributes.new('c', 'FLOAT_COLOR', 'CORNER').data.foreach_set('color', np.repeat(np.array([lut[c] for c in cols]), 4, 0).ravel())
    m = bpy.data.materials.new('plants')
    m.use_nodes = True
    nt = m.node_tree
    at = nt.nodes.new('ShaderNodeVertexColor')
    at.layer_name = 'c'
    nt.links.new(at.outputs[0], nt.nodes['Principled BSDF'].inputs['Base Color'])
    nt.nodes['Principled BSDF'].inputs['Roughness'].default_value = 1
    nt.nodes['Principled BSDF'].inputs['Specular IOR Level'].default_value = 0
    me.materials.append(m)
    me.update()
    bpy.context.collection.objects.link(bpy.data.objects.new('plants', me))


def forest(w, kinds, n, density_seed, clear):
    """Trees in clumps, kept out of the water, off steep ground and out of the `clear` boxes."""
    r = w.r
    patch = fbm((W, D), 24, density_seed, 2)
    spots = []
    tries = 0
    while len(spots) < n and tries < n * 60:
        tries += 1
        x, y = int(r.integers(4, W - 5)), int(r.integers(6, D - 6))
        t = w.h[x, y]
        if patch[x, y] < 0.42 or t <= SEA + 2 or w.v[x, y, t] not in (IDS['grass'], IDS['snow']):
            continue
        if any(a <= x <= c and b <= y <= d for a, b, c, d in clear):
            continue
        if any(abs(x - a) < 4 and abs(y - b) < 4 for a, b in spots):
            continue
        spots.append((x, y))
        w.tree(x, y, kinds[int(r.integers(0, len(kinds)))], int(r.integers(0, 2)))


# ------------------------------------------------------------------------- blender side

def atlas():
    n = len(TILES)
    img = np.ones((16, 16 * n, 4), np.float32)
    for i, t in enumerate(TILES):
        img[:, i * 16:i * 16 + 16, :3] = blocks.tex(t)[::-1]
    im = bpy.data.images.new('atlas', 16 * n, 16, alpha=False)
    im.colorspace_settings.name = 'sRGB'
    im.pixels = img.ravel().tolist()
    im.pack()
    return im


FACES = [((1, 0, 0), ((1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1)), 1), ((-1, 0, 0), ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)), 1),
         ((0, 1, 0), ((1, 1, 0), (0, 1, 0), (0, 1, 1), (1, 1, 1)), 1), ((0, -1, 0), ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)), 1),
         ((0, 0, 1), ((0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1)), 0), ((0, 0, -1), ((0, 1, 0), (1, 1, 0), (1, 0, 0), (0, 0, 0)), 2)]


def mesh_of(v, names, label, mat, sink=0.0):
    ids = [IDS[n] for n in names]
    mine = np.isin(v, ids)
    clear = np.isin(v, [0, IDS['water']]) if label != 'water' else v == 0
    pad = np.pad(clear, 1, constant_values=False)
    pad[:, :, -1] = True
    tile = np.zeros((256, 3), int)
    for n, i in IDS.items():
        tile[i] = [TI[t] for t in B[n]]
    vs, uvs = [], []
    nt = len(TILES)
    for (dx, dy, dz), quad, slot in FACES:
        if label == 'water' and dz != 1:
            continue
        open_ = pad[1 + dx:pad.shape[0] - 1 + dx, 1 + dy:pad.shape[1] - 1 + dy, 1 + dz:pad.shape[2] - 1 + dz]
        cells = np.argwhere(mine & open_)
        if not len(cells):
            continue
        q = np.array(quad, float)
        vs.append((cells[:, None, :] + q[None] - np.array([W / 2, 0, sink])).reshape(-1, 3))
        t = tile[v[cells[:, 0], cells[:, 1], cells[:, 2]], slot]
        e = 0.02 / nt
        u0, u1 = t / nt + e, (t + 1) / nt - e
        uv = np.stack([np.stack([u0, np.full_like(u0, 0.01)], 1), np.stack([u1, np.full_like(u0, 0.01)], 1), np.stack([u1, np.full_like(u0, 0.99)], 1), np.stack([u0, np.full_like(u0, 0.99)], 1)], 1)
        uvs.append(uv.reshape(-1, 2))
    if not vs:
        return
    vs, uvs = np.concatenate(vs), np.concatenate(uvs)
    n = len(vs) // 4
    me = bpy.data.meshes.new(label)
    me.vertices.add(len(vs))
    me.vertices.foreach_set('co', vs.ravel())
    me.loops.add(len(vs))
    me.loops.foreach_set('vertex_index', np.arange(len(vs)))
    me.polygons.add(n)
    me.polygons.foreach_set('loop_start', np.arange(0, len(vs), 4))
    me.polygons.foreach_set('loop_total', np.full(n, 4))
    me.uv_layers.new(name='uv').data.foreach_set('uv', uvs.ravel())
    me.materials.append(mat)
    me.update()
    ob = bpy.data.objects.new(label, me)
    bpy.context.collection.objects.link(ob)


def material(name, im, rough=0.95, emit=0.0, water=False, trans=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    bsdf = nt.nodes['Principled BSDF']
    tx = nt.nodes.new('ShaderNodeTexImage')
    tx.image = im
    tx.interpolation = 'Closest'
    nt.links.new(tx.outputs['Color'], bsdf.inputs['Base Color'])
    bsdf.inputs['Roughness'].default_value = rough
    bsdf.inputs['Specular IOR Level'].default_value = 0.5 if water else 0.12
    if emit:
        nt.links.new(tx.outputs['Color'], bsdf.inputs['Emission Color'])
        bsdf.inputs['Emission Strength'].default_value = emit
    if water:
        bump = nt.nodes.new('ShaderNodeBump')
        ns = nt.nodes.new('ShaderNodeTexNoise')
        ns.inputs['Scale'].default_value = 26
        bump.inputs['Strength'].default_value = 0.10
        nt.links.new(ns.outputs['Fac'], bump.inputs['Height'])
        co = nt.nodes.new('ShaderNodeTexCoord')
        nt.links.new(co.outputs['Object'], ns.inputs['Vector'])
        ns.inputs['Scale'].default_value = 0.5
        nt.links.new(bump.outputs['Normal'], bsdf.inputs['Normal'])
    return m


def sky(kind):
    world = bpy.data.worlds.new('w')
    bpy.context.scene.world = world
    world.use_nodes = True
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new('ShaderNodeOutputWorld')
    bg = nt.nodes.new('ShaderNodeBackground')
    nt.links.new(bg.outputs[0], out.inputs[0])
    co = nt.nodes.new('ShaderNodeTexCoord')
    sep = nt.nodes.new('ShaderNodeSeparateXYZ')
    nt.links.new(co.outputs['Generated'], sep.inputs[0])
    ramp = nt.nodes.new('ShaderNodeValToRGB')
    nt.links.new(sep.outputs['Z'], ramp.inputs['Fac'])
    stops, strength = kind
    el = ramp.color_ramp.elements
    lin = lambda h: [((c / 12.92) if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4) for c in blocks.rgb(h)] + [1]
    el[0].position, el[0].color = stops[0][0], lin(stops[0][1])
    el[1].position, el[1].color = stops[-1][0], lin(stops[-1][1])
    for p, c in stops[1:-1]:
        e = el.new(p)
        e.color = lin(c)
    nt.links.new(ramp.outputs[0], bg.inputs[0])
    bg.inputs[1].default_value = strength


def cube_sprites(cubes, colour, strength, label):
    """Clouds, stars and the sun: plain blocks of light, like the game draws them."""
    m = bpy.data.materials.new(label)
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    out = nt.nodes.new('ShaderNodeOutputMaterial')
    em = nt.nodes.new('ShaderNodeEmission')
    em.inputs[0].default_value = (*[c ** 2.2 for c in blocks.rgb(colour)], 1)
    em.inputs[1].default_value = strength
    nt.links.new(em.outputs[0], out.inputs[0])
    vs, fs = [], []
    for (x, y, z, sx, sy, sz) in cubes:
        b = len(vs)
        for c in ((0, 0, 0), (1, 0, 0), (1, 1, 0), (0, 1, 0), (0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1)):
            vs.append((x + c[0] * sx, y + c[1] * sy, z + c[2] * sz))
        fs += [(b, b + 3, b + 2, b + 1), (b + 4, b + 5, b + 6, b + 7), (b, b + 1, b + 5, b + 4), (b + 1, b + 2, b + 6, b + 5), (b + 2, b + 3, b + 7, b + 6), (b + 3, b, b + 4, b + 7)]
    me = bpy.data.meshes.new(label)
    me.from_pydata(vs, [], fs)
    me.materials.append(m)
    ob = bpy.data.objects.new(label, me)
    ob.visible_diffuse = ob.visible_glossy = ob.visible_shadow = False
    bpy.context.collection.objects.link(ob)


def clouds(seed, colour, strength, z=122, n=34):
    r = np.random.default_rng(seed)
    out = []
    for _ in range(n):
        x, y = r.uniform(-420, 420), r.uniform(330, 760)
        for _ in range(int(r.integers(2, 6))):
            sx, sy = int(r.integers(2, 6)) * 8, int(r.integers(1, 4)) * 8
            out.append((x + int(r.integers(-3, 4)) * 8, y + int(r.integers(-2, 3)) * 8, z + 0.01 * len(out), sx, sy, 6))
    cube_sprites(out, colour, strength, 'clouds')


SCENES = {
    # sky stops by view height, strength; sun (elevation, azimuth from the view direction, strength, colour); fog colour
    'meadow': dict(seed=21, kinds=['oak'], trees=230, sky=([(0.0, 'cfe6ff'), (0.16, '8fc3ff'), (0.6, '3f86e8')], 0.85), sun=(38, 128, 4.2, 'fff1d0'), fog=('bcdcff', 0.0008), flowers=['ffffff', 'f2d23c', 'e0483e', '6f8cf0'], clouds=('ffffff', 1.0)),
    'dusk': dict(seed=33, kinds=['oak', 'spruce'], trees=230, sky=([(0.0, 'ffc27a'), (0.08, 'ff9a68'), (0.24, 'b56a9c'), (0.6, '46508f')], 1.15), sun=(15, 78, 5.0, 'ffab6a'), grade=(2, 1), gain=(1.02, 1.0, 1.0), fog=('e98d78', 0.0010), flowers=['ffffff', 'f2a23c'], clouds=('ff9f7d', 0.85)),
    'night': dict(seed=21, kinds=['spruce', 'oak'], trees=230, sky=([(0.0, '4a78b4'), (0.2, '2a4a86'), (0.7, '16265a')], 0.75), sun=(40, 128, 1.7, 'a9c6ff'), grade=(3, 0), gain=(1, 1, 1.04), fog=('3d689f', 0.0010), clouds=('6c89bd', 0.45), stars=True),
    'cherry': dict(seed=47, kinds=['cherry'], trees=210, sky=([(0.0, 'ffe3ec'), (0.18, 'bcd6ff'), (0.6, '6ea3ee')], 0.85), sun=(32, 122, 4.2, 'ffe6cc'), fog=('ffdfe9', 0.0014), flowers=['f8b6d2', 'ffffff', 'e889b4'], clouds=('ffffff', 1.0)),
    'snow': dict(seed=58, kinds=['spruce'], trees=260, surface='snow', snowline=40, sky=([(0.0, 'e6f0fb'), (0.18, 'a9ccf2'), (0.6, '5f97dc')], 0.8), sun=(24, 112, 4.0, 'ffe9d2'), fog=('dcebfb', 0.0026), clouds=('ffffff', 1.0)),
    'autumn': dict(seed=64, kinds=['autumn', 'autumn', 'oak'], trees=240, sky=([(0.0, 'ffe9c4'), (0.16, 'a9cdf0'), (0.6, '5088cf')], 0.8), sun=(26, 124, 4.6, 'ffdca6'), fog=('ffe3bd', 0.0015), flowers=['f2d23c', 'ffffff'], clouds=('fff6e8', 1.0)),
}


def nether():
    """A lava sea between netherrack cliffs, glowstone overhead."""
    w = World(5)
    a, b = fbm((W, D), 40, 5, 4), fbm((W, D), 26, 15, 4)
    x, y = np.meshgrid(np.arange(W), np.arange(D), indexing='ij')
    river = np.abs((x - CX) - 20 * np.sin(y / 21))
    floor = np.clip(4 + a * 14 + np.clip((river - 16) / 40, 0, 1) * 22 * (0.3 + b), 4, 52).astype(int)
    roof = np.clip(H - 4 - b * 24 - np.clip((river - 24) / 40, 0, 1) * 8, 40, H - 2).astype(int)
    for i in range(W):
        for j in range(D):
            w.v[i, j, :floor[i, j] + 1] = IDS['netherrack']
            if floor[i, j] < 17:
                w.v[i, j, floor[i, j] + 1:18] = IDS['lava']
            w.v[i, j, roof[i, j]:] = IDS['netherrack']
    r = w.r
    for _ in range(120):
        i, j = int(r.integers(8, W - 8)), int(r.integers(24, D - 6))
        for _ in range(26):
            w.put(i + int(r.integers(-2, 3)), j + int(r.integers(-2, 3)), roof[i, j] - int(r.integers(0, 4)), 'glow')
    for _ in range(12):
        i, j = int(r.integers(CX - 70, CX + 70)), int(r.integers(70, D - 20))
        w.box(i, j, 17, i, j + 1, roof[i, j], 'lava')
    cx, cy = CX + 23, 40                                                     # a portal on the bank
    z = int(max(floor[cx:cx + 5, cy])) + 1
    w.box(cx - 2, cy - 2, z - 2, cx + 6, cy + 3, z - 1, 'obsidian')
    w.box(cx, cy, z, cx + 4, cy, z + 6, 'obsidian')
    w.box(cx + 1, cy, z + 1, cx + 3, cy, z + 5, None)
    w.portal = (cx + 1, cy, z + 1)
    return w


def render(name):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    im = atlas()
    if name == 'nether':
        w = nether()
        s = dict(sky=([(0.0, 'b04a34'), (1.0, '7a3026')], 1.0), fog=('9a3a24', 0.0050), grade=(4, 0), gain=(1, 1, 1))
    else:
        s = SCENES[name]
        w = land(s['seed'], s.get('surface', 'grass'), s.get('snowline', 50))
        hx, hy = CX + s.get('cabin', (25, 58))[0], s.get('cabin', (25, 58))[1]
        while min(w.h[hx, hy], w.h[hx + 10, hy], w.h[hx, hy + 8]) <= SEA + 1 and hx < CX + 60:
            hx += 1
        w.cabin(hx, hy)
        forest(w, s['kinds'], s['trees'], s['seed'] + 3, [(hx - 9, hy - 34, hx + 15, hy + 12), (CX - 26, 0, CX + 34, 42)])
        plants(w, s.get('flowers', []), s['seed'] + 40)
        for _ in range(14 if name == 'autumn' else 0):
            x, y = int(w.r.integers(CX - 30, CX + 60)), int(w.r.integers(12, 60))
            t = w.top(x, y)
            if w.v[x, y, t] == IDS['grass']:
                w.put(x, y, t + 1, 'pumpkin')
    solid = [n for n in B if n not in ('water', *EMIT)]
    mesh_of(w.v, solid, 'solid', material('solid', im))
    mesh_of(w.v, ['water'], 'water', material('water', im, rough=0.08, water=True), 0.12)
    for n, e in EMIT.items():
        mesh_of(w.v, [n], n, material(n, im, emit=e * (0.45 if name in ('meadow', 'cherry', 'snow', 'autumn') else 0.35 if name == 'nether' else 1)))
    if hasattr(w, 'portal'):
        x, y, z = w.portal
        cube_sprites([(x - W / 2, y + 0.3, z, 3, 0.4, 5)], 'a24bff', 5, 'portal')
        bpy.data.objects['portal'].visible_diffuse = True
    sky(s['sky'])
    if 'sun' in s:
        el, az, power, col = s['sun']
        sun = bpy.data.lights.new('sun', 'SUN')
        sun.energy, sun.angle = power, 0.02
        sun.color = blocks.rgb(col) ** 2.2
        ob = bpy.data.objects.new('sun', sun)
        e, a = math.radians(el), math.radians(az)
        d = Vector((math.sin(a) * math.cos(e), math.cos(a) * math.cos(e), math.sin(e)))
        ob.rotation_euler = d.to_track_quat('Z', 'Y').to_euler()
        bpy.context.collection.objects.link(ob)
    if 'clouds' in s:
        clouds(s['seed'], *s['clouds'])
    if s.get('stars'):
        r = np.random.default_rng(3)
        st = []
        for _ in range(420):
            a, e = r.uniform(-1.1, 1.1), r.uniform(0.02, 0.8)
            q = r.choice([1.1, 1.6, 2.3], p=[0.6, 0.3, 0.1])
            st.append((math.sin(a) * 700, math.cos(a) * 700, 40 + math.tan(e) * 700, q, q, q))
        cube_sprites(st, 'dfeaff', 2.4, 'stars')
        cube_sprites([(-150, 640, 270, 44, 1, 44)], 'eef4ff', 2.0, 'moon')
    # fog: a big scattering box would be slow, so depth is mixed in afterwards
    cam = bpy.data.cameras.new('cam')
    cam.lens = 30
    cam.clip_end = 3000
    co = bpy.data.objects.new('cam', cam)
    eye = (0 if name != 'nether' else -4, -15, SEA + (17 if name != 'nether' else 17))
    co.location = eye
    look = Vector((7, 70, SEA + (19 if name != 'nether' else 14)))
    co.rotation_euler = (look - co.location).to_track_quat('-Z', 'Y').to_euler()
    bpy.context.collection.objects.link(co)
    sc.camera = co

    sc.render.engine = 'CYCLES'
    sc.cycles.device = 'CPU'
    sc.cycles.samples = SPP
    sc.cycles.use_adaptive_sampling = True
    sc.cycles.adaptive_threshold = 0.03
    sc.cycles.use_denoising = True
    sc.cycles.denoiser = 'OPENIMAGEDENOISE'
    sc.cycles.max_bounces = 5
    sc.cycles.sample_clamp_indirect = 6
    sc.render.resolution_x, sc.render.resolution_y = RW, RH
    sc.view_settings.view_transform = 'Standard'
    sc.view_settings.look = 'None'
    vl = bpy.context.view_layer
    vl.use_pass_z = True
    sc.use_nodes = True
    nt = sc.node_tree
    nt.nodes.clear()
    rl = nt.nodes.new('CompositorNodeRLayers')
    fogc, dens = s['fog']
    mth = nt.nodes.new('CompositorNodeMath')
    mth.operation = 'MULTIPLY'
    mth.inputs[1].default_value = -dens
    nt.links.new(rl.outputs['Depth'], mth.inputs[0])
    ex = nt.nodes.new('CompositorNodeMath')
    ex.operation = 'EXPONENT'
    nt.links.new(mth.outputs[0], ex.inputs[0])
    inv = nt.nodes.new('CompositorNodeMath')
    inv.operation = 'SUBTRACT'
    inv.inputs[0].default_value = 1
    nt.links.new(ex.outputs[0], inv.inputs[1])
    cap = nt.nodes.new('CompositorNodeMath')                    # the sky itself keeps its colours
    cap.operation = 'LESS_THAN'
    cap.inputs[1].default_value = 2000 if name == 'nether' else 330
    nt.links.new(rl.outputs['Depth'], cap.inputs[0])
    amt = nt.nodes.new('CompositorNodeMath')
    amt.operation = 'MULTIPLY'
    nt.links.new(inv.outputs[0], amt.inputs[0])
    nt.links.new(cap.outputs[0], amt.inputs[1])
    mixn = nt.nodes.new('CompositorNodeMixRGB')
    mixn.inputs[2].default_value = (*(blocks.rgb(fogc) ** 2.2), 1)
    nt.links.new(amt.outputs[0], mixn.inputs[0])
    nt.links.new(rl.outputs['Image'], mixn.inputs[1])
    glare = nt.nodes.new('CompositorNodeGlare')
    glare.glare_type = 'FOG_GLOW'
    glare.quality = 'HIGH'
    glare.threshold = 1.1
    glare.size = 7
    glare.mix = -0.55
    nt.links.new(mixn.outputs[0], glare.inputs[0])
    grade = nt.nodes.new('CompositorNodeBrightContrast')
    grade.inputs['Bright'].default_value, grade.inputs['Contrast'].default_value = s.get('grade', (-1, 7))
    nt.links.new(glare.outputs[0], grade.inputs[0])
    hue = nt.nodes.new('CompositorNodeColorBalance')
    hue.gain = s.get('gain', (1.05, 1.0, 0.95))
    nt.links.new(grade.outputs[0], hue.inputs[1])
    comp = nt.nodes.new('CompositorNodeComposite')
    nt.links.new(hue.outputs[0], comp.inputs[0])
    sc.render.image_settings.file_format = 'PNG'
    sc.render.filepath = os.path.join(OUT, name + '.png')
    bpy.ops.render.render(write_still=True)


for n in ([*SCENES, 'nether'] if WHICH == 'all' else WHICH.split(',')):
    render(n)
