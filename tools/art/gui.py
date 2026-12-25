"""Pictures for Nimbus Core's loading screen and menus (mod/common/.../textures/gui):
the launcher's grass block turning, in 24 steps, and its landscapes as PNGs.

    python3 tools/art/gui.py

The wordmark beside them is tools/art/wordmark.mjs.
"""
import math
import os

import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), '..', '..')
OUT = os.path.join(ROOT, 'mod/common/src/main/resources/assets/nimbus/textures/gui')
IMG = os.path.join(ROOT, 'src/renderer/img')
FRAMES, ACROSS = 24, 6


def tile(name):
    return np.asarray(Image.open(os.path.join(IMG, 'blocks', f'tile_{name}.png')).convert('RGB'), float) / 255


SIDE, TOP = tile('grass_side'), tile('grass_top')


def frame(size, turn, ss=4):
    """The block seen from above at 28 degrees, `turn` radians round, as RGBA 0..1."""
    n = size * ss
    tilt = math.radians(28)
    cy, sy, cx, sx = math.cos(turn), math.sin(turn), math.cos(tilt), math.sin(tilt)
    # a unit cube, a little perspective so it looks solid
    v, u = np.mgrid[0:n, 0:n]
    px = (u + 0.5) / n * 2 - 1
    py = 1 - (v + 0.5) / n * 2
    eye = 6.0
    half = 0.94 / 0.88
    ox, oy, oz = np.zeros((n, n)), np.zeros((n, n)), np.full((n, n), eye)
    dx, dy, dz = px * half / eye, py * half / eye, -np.ones((n, n))

    def turned(x, y, z):  # camera space to the block's
        y, z = y * cx + z * sx, -y * sx + z * cx
        return x * cy - z * sy, y, x * sy + z * cy
    o, d = turned(ox, oy, oz), turned(dx, dy, dz)
    out = np.zeros((n, n, 4))
    best = np.full((n, n), 1e9)
    h = 0.62
    # where the light comes from, fixed to the screen
    lx, ly, lz = turned(-0.45, 0.75, 0.55)
    for axis in range(3):
        for s in (-1, 1):
            with np.errstate(divide='ignore', invalid='ignore'):
                t = (s * h - o[axis]) / d[axis]
            p = [o[i] + d[i] * t for i in range(3)]
            a, b = [i for i in range(3) if i != axis]
            hit = (np.abs(p[a]) <= h) & (np.abs(p[b]) <= h) & (t > 0) & (t < best) & (d[axis] * s < 0)
            if not hit.any():
                continue
            if axis == 1:
                tu, tv, tex = p[0], p[2], TOP if s > 0 else TOP * 0.4
            elif axis == 0:
                tu, tv, tex = p[2] * -s, -p[1], SIDE
            else:
                tu, tv, tex = p[0] * s, -p[1], SIDE
            iu = np.clip(((tu / h + 1) * 8).astype(int), 0, 15)
            iv = np.clip(((tv / h + 1) * 8).astype(int), 0, 15)
            shine = max(0.0, (lx, ly, lz)[axis] * s)
            shade = 1.08 if axis == 1 else 0.5 + 0.62 * shine
            col = np.clip(tex[iv, iu] * shade, 0, 1)
            out[hit, :3] = col[hit]
            out[hit, 3] = 1
            best = np.where(hit, t, best)
    out[..., :3] *= out[..., 3:]
    small = out.reshape(size, ss, size, ss, 4).mean((1, 3))
    a = small[..., 3:]
    small[..., :3] = np.where(a > 0, small[..., :3] / np.maximum(a, 1e-6), 0)
    return small


def sheet(size, name):
    rows = FRAMES // ACROSS
    im = np.zeros((rows * size, ACROSS * size, 4))
    for i in range(FRAMES):
        y, x = divmod(i, ACROSS)
        # a quarter turn looks like none, so 24 steps of it go round for ever; frame 0 stands on its corner
        im[y * size:(y + 1) * size, x * size:(x + 1) * size] = frame(size, math.radians(45 + 90 * i / FRAMES))
    img = Image.fromarray((np.clip(im, 0, 1) * 255 + 0.5).astype('uint8'), 'RGBA')
    img = img.quantize(255, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE) if size > 64 else img
    img.save(os.path.join(OUT, name + '.png'), optimize=True)


def scenes():
    for name in ('meadow', 'cherry', 'autumn', 'snow', 'dusk', 'night', 'nether'):
        im = Image.open(os.path.join(IMG, 'scenes', name + '.webp')).convert('RGB')
        w, h = im.size
        cut = h * 2
        x = round((w - cut) * 0.72)
        im = im.crop((x, 0, x + cut, h)).resize((1280, 640), Image.LANCZOS)
        im.quantize(256, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.FLOYDSTEINBERG).save(os.path.join(OUT, f'scene_{name}.png'), optimize=True)


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    sheet(144, 'block')
    sheet(48, 'block_small')
    scenes()
