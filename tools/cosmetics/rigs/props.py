"""Things characters wear and hold. Head pieces take a head box (lo, hi) and sit on it."""
import math

import numpy as np

from shapes import *

sin = lambda d: math.sin(math.radians(d))
cos = lambda d: math.cos(math.radians(d))


class Head:
    def __init__(self, m, rx, cut_top=0.0):
        lo, hi = m.box(rx)
        self.lo, self.hi = lo, hi
        self.x, self.y, self.z = (lo + hi) / 2
        self.w, self.h, self.d = (hi - lo) / 2
        self.top = hi[1] - cut_top


def crown(c, r, colour='f2b52c', gem='d8263a', n=6, tall=1.0, tilt=0):
    x, y, z = c
    band = lathe((x, y, z), [(r * 1.0, 0), (r * 1.04, r * 0.06), (r * 1.04, r * 0.34), (r * 0.94, r * 0.36), (r * 0.9, 0.02)], colour, 24, cap=False)
    parts = [band]
    for i in range(n):
        a = 360 * (i + 0.5) / n
        k = math.pi * r / n * 0.95
        spike = slab([(-k, 0), (k, 0), (k * 0.35, r * 0.34 * tall), (0, r * 0.72 * tall), (-k * 0.35, r * 0.34 * tall)], r * 0.13, colour, 0.12)
        parts.append(rot(move(spike, x, y + r * 0.3, z + r * 0.98), 'y', a, (x, y, z)))
        parts.append(rot(ball((x, y + r * 1.04 * tall, z + r * 0.98), r * 0.09, colour, 8), 'y', a, (x, y, z)))
        parts.append(rot(ball((x, y + r * 0.2, z + r * 1.03), (r * 0.12, r * 0.12, r * 0.07), gem if i % 2 == 0 else '3fa7f0', 8), 'y', 360 * i / n, (x, y, z)))
    return rot(join(*parts), 'x', tilt, c) if tilt else join(*parts)


def ring(c, r, t, colour, n=24, axis='y'):
    a = np.linspace(0, 2 * math.pi, n + 1)
    s = tube([(math.sin(q) * r, 0, math.cos(q) * r) for q in a], t, colour, 8, cap=False)
    s = s if axis == 'y' else rot(s, 'x' if axis == 'z' else 'z', 90)
    return move(s, *c)


def horn(root, out, up, back, r, colour, tip=None, n=8, curl=1.0):
    """One curved horn on the left side, from root going outwards then up."""
    x, y, z = root
    pts = [(x + out * math.sin(t * 1.5) , y + up * t ** (1 + 0.6 * curl), z - back * t * t) for t in np.linspace(0, 1, n)]
    s = tube(pts, [r * (1 - 0.92 * t ** 1.3) for t in np.linspace(0, 1, n)], colour, 9)
    return fade(s, colour, tip or colour)


def cone(c, r, h, colour, n=10, tip=0.0):
    return lathe(c, [(r, 0), (r * tip + 0.02, h)], colour, n)


def star(r, colour, depth=0.4, n=5, inner=0.45):
    return slab([(sin(180 * i / n) * -(r if i % 2 == 0 else r * inner), cos(180 * i / n) * (r if i % 2 == 0 else r * inner)) for i in range(2 * n)], depth, colour)


def heart(r, colour, depth=0.5):
    pts = [(16 * math.sin(t) ** 3 / 16 * -r, (13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)) / 16 * r) for t in np.linspace(0, 2 * math.pi, 22, endpoint=False)]
    return slab(pts, depth, colour)


def cross(r, t, colour, depth=0.5):
    b = brick((0, 0, 0), (2 * r, t, depth), colour, 0.1)
    return join(rot(b, 'z', 45), rot(b, 'z', -45))


def flame(c, r, h, colours=('ff5a12', 'ffd23a'), n=7, lean=0.0):
    x, y, z = c
    pts = [(x + lean * t * t * h, y + t * h, z + math.sin(t * 5) * r * 0.12) for t in np.linspace(0, 1, 7)]
    s = tube(pts, [r * k for k in (0.45, 0.95, 1.0, 0.78, 0.5, 0.24, 0.02)], colours[0], n)
    return fade(s, *colours)


def crystal(c, r, h, colour, tip='ffffff', n=6):
    return fade(lathe(c, [(r * 0.7, 0), (r, h * 0.25), (r * 0.82, h * 0.72), (0.02, h)], colour, n), colour, tip)


def wing(side_feathers=9, length=15, colours=('ffffff', 'dfe9f7')):
    """A feathered wing on the left, root at the origin, spread along +x and up."""
    parts = []
    for row, (cnt, ln, y0, z) in enumerate(((side_feathers, 1.0, 0, 0), (side_feathers - 1, 0.68, 0.8, 0.35), (side_feathers - 2, 0.42, 1.4, 0.65))):
        for i in range(cnt):
            t = i / max(1, cnt - 1)
            bx, by = length * 0.62 * t, y0 + length * 0.42 * math.sin(t * 2.2)
            a = -100 + 78 * t ** 1.4
            l = length * ln * (0.42 + 0.42 * math.sin(0.5 + t * 1.75))
            w = length * 0.075 * (1.15 - 0.2 * row)
            f = slab([(0, -w), (l * 0.75, -w), (l * 0.95, -w * 0.4), (l, 0), (l * 0.92, w * 0.55), (l * 0.7, w), (0, w)], 0.5, colours[0], 0.2)
            f = fade(f, colours[0], colours[1], axis=0)
            parts.append(move(rot(f, 'z', a), bx, by, z + 0.02 * i))
    arm = tube([(length * 0.62 * t, length * 0.42 * math.sin(t * 2.2) + 0.9, 0.5) for t in np.linspace(0, 1, 7)], [1.0, 1.1, 1.1, 1.0, 0.9, 0.75, 0.4], colours[0], 8)
    return join(arm, *parts)


def beard(c, w, h, d, colour, n=5, tip=None):
    """Locks of a beard hanging under a chin."""
    x, y, z = c
    parts = []
    for i in range(n):
        t = (i / (n - 1) - 0.5) * 2 if n > 1 else 0
        l = h * (1 - 0.45 * abs(t))
        parts.append(tube([(x + t * w, y + 0.6, z - abs(t) * d), (x + t * w * 1.05, y - l * 0.45, z + 0.7 - abs(t) * d), (x + t * w * 0.8, y - l, z + 0.3 - abs(t) * d)], [w * 0.36, w * 0.4, 0.1], colour, 7))
    return fade(join(*parts), tip or colour, colour)


def moustache(c, w, colour, droop=1.0):
    x, y, z = c
    return both_at(tube([(x + 0.1, y, z), (x + w * 0.4, y + 0.35, z - 0.05), (x + w * 0.8, y - 0.5 * droop, z - 0.35), (x + w, y - 1.0 * droop, z - 0.7)], [0.75, 0.85, 0.5, 0.08], colour, 7), x)


def both_at(s, x=0.0):
    return join(s, move(mirror(move(s, -x, 0, 0)), x, 0, 0))


def pole(at, colour='6b4630', back=10, front=20, r=0.55):
    """A stick held in a T-posed hand: weapons point to +z there."""
    x, y, z = at
    return tube([(x, y, z - back), (x, y, z + front)], r, colour, 8)


def dome(c, r, colour, n=14, cut=0.5):
    return ball(c, r, colour, n, bottom=cut)


def bowl(c, r, colour, bottom=0.0, n=24, rows=10):
    """A half ball in even rows (stripes come out straight on it): bottom is how far under the middle it goes."""
    r = np.broadcast_to(np.array(r, dtype=float), (3,))
    prof = [(math.cos(a), math.sin(a)) for a in np.linspace(-bottom, math.pi / 2 - 0.02, rows + 1)]
    s = lathe((0, 0, 0), prof, colour, n, cap=False)
    return move(scale(s, r), *c)


def banded(s, colours, per=1, n=24):
    """Colours a lathe, bowl or tube of n sides row by row."""
    q = len(s[0]) // 6
    k = (np.arange(q) // n // per) % len(colours)
    rgb = np.repeat(np.array([hexrgb(c) for c in colours])[k], 6, 0)
    out = s[2].copy()
    out[:len(rgb)] = rgb
    return s[0], s[1], out
