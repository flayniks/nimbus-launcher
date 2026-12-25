"""Shapes for extra pieces (crowns, horns, wings...): each is (pos, normals, rgb), one row per triangle corner,
in game pixels. Faceted ones suit the characters' low-poly look; smooth=True rounds them off."""
import math

import numpy as np

from rig import hexrgb


def _out(quads_or_tris, colour, smooth_n=None):
    pos = np.array([p for t in quads_or_tris for p in t], dtype=float).reshape(-1, 3)
    if smooth_n is None:
        t = pos.reshape(-1, 3, 3)
        n = np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0])
        keep = np.linalg.norm(n, axis=1) > 1e-9
        t, n = t[keep], n[keep]
        n /= np.linalg.norm(n, axis=1, keepdims=True)
        pos, nor = t.reshape(-1, 3), np.repeat(n, 3, 0)
    else:
        nor = np.array(smooth_n, dtype=float).reshape(-1, 3)
        nor /= np.maximum(np.linalg.norm(nor, axis=1, keepdims=True), 1e-9)
    return pos, nor, np.tile(hexrgb(colour), (len(pos), 1))


def join(*shapes):
    return tuple(np.concatenate([s[i] for s in shapes]) for i in range(3))


def rot(shape, axis, deg, about=(0, 0, 0)):
    a, about = math.radians(deg), np.array(about, dtype=float)
    c, s = math.cos(a), math.sin(a)
    m = {'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]], 'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis]
    m = np.array(m)
    return (shape[0] - about) @ m.T + about, shape[1] @ m.T, shape[2]


def move(shape, *d):
    return shape[0] + np.array(d, dtype=float), shape[1], shape[2]


def scale(shape, k, about=(0, 0, 0)):
    k, about = np.broadcast_to(np.array(k, dtype=float), (3,)), np.array(about, dtype=float)
    n = shape[1] / k
    pos = (shape[0] - about) * k + about
    if np.prod(k) < 0:  # mirrored: turn the triangles round again
        i = np.arange(len(pos)).reshape(-1, 3)[:, ::-1].reshape(-1)
        pos, n, c = pos[i], n[i], shape[2][i]
    else:
        c = shape[2]
    return pos, n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9), c


def mirror(shape):
    return scale(shape, (-1, 1, 1))


def both(shape):
    return join(shape, mirror(shape))


def fade(shape, bottom, top, lo=None, hi=None, axis=1):
    """Colours a shape from bottom to top along an axis."""
    v = shape[0][:, axis]
    lo, hi = v.min() if lo is None else lo, v.max() if hi is None else hi
    k = np.clip((v - lo) / max(1e-6, hi - lo), 0, 1)[:, None]
    return shape[0], shape[1], hexrgb(bottom) * (1 - k) + hexrgb(top) * k


def ball(c, r, colour, n=12, smooth=True, top=0.0, bottom=1.0):
    """top..bottom: how much of it, 0 at the top pole to 1 at the bottom."""
    r = np.broadcast_to(np.array(r, dtype=float), (3,))
    rings = max(3, int(n * 0.6))
    def v(i, j):
        th = math.pi * (top + (bottom - top) * i / rings)
        ph = 2 * math.pi * j / n
        return np.array([math.sin(th) * math.sin(ph), math.cos(th), math.sin(th) * math.cos(ph)])
    tris, nor = [], []
    for i in range(rings):
        for j in range(n):
            a, b, d, e = v(i, j), v(i + 1, j), v(i + 1, j + 1), v(i, j + 1)
            for t in ((a, b, d), (a, d, e)):
                if np.linalg.norm(np.cross(t[1] - t[0], t[2] - t[0])) < 1e-9:
                    continue
                tris.append([np.array(c) + p * r for p in t])
                nor.append([p / r for p in t])
    return _out(tris, colour, nor if smooth else None)


def lathe(c, profile, colour, n=12, cap=True, wave=None):
    """Turns [(radius, height), ...] (bottom to top) round the y axis. wave(angle) scales the radius."""
    k = wave or (lambda a: 1.0)
    tris = []
    def v(i, j):
        a = 2 * math.pi * j / n
        r, h = profile[i]
        return np.array(c) + np.array([math.sin(a) * r * k(a), h, math.cos(a) * r * k(a)])
    for i in range(len(profile) - 1):
        for j in range(n):
            a, b, d, e = v(i, j), v(i, j + 1), v(i + 1, j + 1), v(i + 1, j)
            tris += [[a, b, d], [a, d, e]]
    if cap:
        for i, flip in ((0, True), (len(profile) - 1, False)):
            m = np.array(c) + np.array([0, profile[i][1], 0])
            for j in range(n):
                a, b = v(i, j), v(i, j + 1)
                tris.append([m, b, a] if flip else [m, a, b])
    return _out(tris, colour)


def tube(path, radii, colour, n=8, flat=1.0, cap=True):
    """A bent tube through points, with a radius at each (a horn, a branch, a tail)."""
    path = np.array(path, dtype=float)
    radii = np.broadcast_to(np.array(radii, dtype=float), (len(path),))
    d = np.gradient(path, axis=0)
    d /= np.maximum(np.linalg.norm(d, axis=1, keepdims=True), 1e-9)
    up = np.array([0, 0, 1.0]) if abs(d[0][2]) < 0.9 else np.array([1.0, 0, 0])
    rings = []
    for p, t, r in zip(path, d, radii):
        u = np.cross(up, t)
        u /= np.linalg.norm(u)
        w = np.cross(t, u)
        up = w
        rings.append([p + (u * math.cos(a) + w * math.sin(a) * flat) * r for a in (2 * math.pi * j / n for j in range(n))])
    tris = []
    for a, b in zip(rings, rings[1:]):
        for j in range(n):
            k = (j + 1) % n
            tris += [[a[j], a[k], b[k]], [a[j], b[k], b[j]]]
    if cap:
        for ring, m, flip in ((rings[0], path[0], True), (rings[-1], path[-1], False)):
            for j in range(n):
                a, b = ring[j], ring[(j + 1) % n]
                tris.append([m, b, a] if flip else [m, a, b])
    return _out(tris, colour)


def slab(outline, depth, colour, bevel=0.0):
    """A flat outline [(x, y), ...] (counter-clockwise from the front) with thickness, around z = 0."""
    o = np.array(outline, dtype=float)
    if np.sum(o[:, 0] * np.roll(o[:, 1], -1) - np.roll(o[:, 0], -1) * o[:, 1]) < 0:
        o = o[::-1]
    mid = o.mean(0)
    f = [np.array([x, y, depth / 2]) for x, y in (mid + (o - mid) * (1 - bevel))]
    b = [np.array([x, y, -depth / 2]) for x, y in (mid + (o - mid) * (1 - bevel))]
    e = [np.array([x, y, 0.0]) for x, y in o]
    tris = []
    n = len(o)
    for i in range(n):
        k = (i + 1) % n
        if bevel:
            tris += [[f[i], e[i], e[k]], [f[i], e[k], f[k]], [e[i], b[i], b[k]], [e[i], b[k], e[k]]]
        else:
            tris += [[f[i], b[i], b[k]], [f[i], b[k], f[k]]]
    for t in _ears([tuple(p) for p in o]):
        tris.append([f[i] for i in t])
        tris.append([b[i] for i in t[::-1]])
    return _out(tris, colour)


def patch(outline, at, colour, rings=5):
    """A round-ish outline [(x, y), ...] laid on a curved surface: at(x, y) -> (x, y, z)."""
    n, tris = len(outline), []
    p = lambda i, j: at(outline[j % n][0] * i / rings, outline[j % n][1] * i / rings)
    for i in range(rings):
        for j in range(n):
            tris.append([p(i, j), p(i + 1, j), p(i + 1, j + 1)])
            if i:
                tris.append([p(i, j), p(i + 1, j + 1), p(i, j + 1)])
    return _out(tris, colour)


def _ears(pts):
    idx, out = list(range(len(pts))), []
    area = lambda a, b, c: (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
    guard = 0
    while len(idx) > 3 and guard < 999:
        guard += 1
        for i in range(len(idx)):
            a, b, c = idx[i - 1], idx[i], idx[(i + 1) % len(idx)]
            if area(pts[a], pts[b], pts[c]) <= 1e-12:
                continue
            if any(area(pts[a], pts[b], pts[p]) >= 0 and area(pts[b], pts[c], pts[p]) >= 0 and area(pts[c], pts[a], pts[p]) >= 0 for p in idx if p not in (a, b, c)):
                continue
            out.append([a, b, c])
            idx.pop(i)
            break
        else:
            break
    if len(idx) == 3:
        out.append(idx)
    return out


def brick(c, size, colour, bevel=0.12):
    """A block with cut edges."""
    x, y, z = (np.array(size, dtype=float) / 2)
    b = bevel * 2 * min(x, y, z)
    pts = {}
    for sx in (-1, 1):
        for sy in (-1, 1):
            for sz in (-1, 1):
                pts[sx, sy, sz, 'x'] = np.array([sx * x, sy * (y - b), sz * (z - b)])
                pts[sx, sy, sz, 'y'] = np.array([sx * (x - b), sy * y, sz * (z - b)])
                pts[sx, sy, sz, 'z'] = np.array([sx * (x - b), sy * (y - b), sz * z])
    faces = []
    for ax, (u, v) in (('x', (1, 2)), ('y', (0, 2)), ('z', (0, 1))):
        a = 'xyz'.index(ax)
        for s in (-1, 1):
            quad = []
            for su, sv in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                k = [0, 0, 0]
                k[a], k[u], k[v] = s, su, sv
                quad.append(pts[(*k, ax)])
            faces.append(quad)
    for a, bb, cax in (('x', 'y', 2), ('y', 'z', 0), ('x', 'z', 1)):
        i, j = 'xyz'.index(a), 'xyz'.index(bb)
        for s1 in (-1, 1):
            for s2 in (-1, 1):
                def k(s3, ax):
                    q = [0, 0, 0]
                    q[i], q[j], q[cax] = s1, s2, s3
                    return pts[(*q, ax)]
                faces.append([k(-1, a), k(1, a), k(1, bb), k(-1, bb)])
    tris = []
    for q in faces:
        tris += [[q[0], q[1], q[2]], [q[0], q[2], q[3]]]
    for sx in (-1, 1):
        for sy in (-1, 1):
            for sz in (-1, 1):
                tris.append([pts[sx, sy, sz, 'x'], pts[sx, sy, sz, 'y'], pts[sx, sy, sz, 'z']])
    # every face outwards
    fixed = []
    for t in tris:
        t = [np.array(p) for p in t]
        if np.dot(np.cross(t[1] - t[0], t[2] - t[0]), t[0] + t[1] + t[2]) < 0:
            t = [t[0], t[2], t[1]]
        fixed.append([p + np.array(c, dtype=float) for p in t])
    return _out(fixed, colour)


def rock(c, r, colour, seed=1, n=8, rough=0.22):
    """A faceted boulder."""
    rng = np.random.default_rng(seed)
    s = ball((0, 0, 0), 1, colour, n=n, smooth=False)
    pos = s[0].copy()
    key = np.round(pos * 1000).astype(int)
    uniq, inv = np.unique(key, axis=0, return_inverse=True)
    k = 1 + rng.uniform(-rough, rough, len(uniq))
    pos = pos * k[inv.reshape(-1)][:, None] * np.broadcast_to(np.array(r, dtype=float), (3,)) + np.array(c, dtype=float)
    out = _out(pos.reshape(-1, 3, 3), colour)
    shade = np.repeat(rng.uniform(0.86, 1.08, len(out[0]) // 3), 3)[:, None]
    return out[0], out[1], np.clip(out[2] * shade, 0, 1)
