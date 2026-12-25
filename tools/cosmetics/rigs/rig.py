"""Turns rigged characters (glTF) into Nimbus player models: assets/nimbus/rigs/<name>.rig.

Runs inside Blender (see README.md). A Model loads a character, can drop or repaint its pieces, takes
extra pieces built from shapes.py on any bone, collects its clips, and writes one gzipped file that the
launcher (src/renderer/js/rig.js) and Nimbus Core (Rig.java) both read. Units are pixels, 16 to a
block; y is up, the character faces +z, its left hand is at +x.
"""
import gzip
import json
import math
import os
import re
import struct

import bpy
import numpy as np
from mathutils import Matrix, Vector

GLOW, SEE, RAINBOW, FLICKER = 1, 2, 4, 8
AXES = Matrix(((1, 0, 0, 0), (0, 0, 1, 0), (0, -1, 0, 0), (0, 0, 0, 1)))  # Blender's z-up to the game's y-up


def srgb(c):
    c = np.clip(np.asarray(c, dtype=float), 0, 1)
    return np.where(c <= 0.0031308, c * 12.92, 1.055 * np.power(c, 1 / 2.4) - 0.055)


def hexrgb(h):
    if isinstance(h, str):
        h = int(h.lstrip('#'), 16)
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], dtype=float) / 255


def to_hsv(rgb):
    mx, mn = rgb.max(1), rgb.min(1)
    d = mx - mn
    h = np.zeros(len(rgb))
    ok = d > 1e-6
    r, g, b = rgb[:, 0], rgb[:, 1], rgb[:, 2]
    dd = np.where(ok, d, 1)
    h = np.where(ok & (mx == r), ((g - b) / dd) % 6, h)
    h = np.where(ok & (mx == g) & (mx != r), (b - r) / dd + 2, h)
    h = np.where(ok & (mx == b) & (mx != r) & (mx != g), (r - g) / dd + 4, h)
    return np.stack([h / 6, np.where(mx > 0, d / np.where(mx > 0, mx, 1), 0), mx], 1)


def to_rgb(hsv):
    h, s, v = (hsv[:, 0] % 1) * 6, np.clip(hsv[:, 1], 0, 1), np.clip(hsv[:, 2], 0, 1)
    i = np.floor(h).astype(int) % 6
    f = h - np.floor(h)
    p, q, t = v * (1 - s), v * (1 - f * s), v * (1 - (1 - f) * s)
    return np.stack([np.choose(i, [v, q, p, p, t, v]), np.choose(i, [t, v, v, q, p, p]), np.choose(i, [p, p, t, v, v, q])], 1)


GREY = lambda h: h[:, 1] < 0.2
SKIN = lambda h: (h[:, 0] > 0.03) & (h[:, 0] < 0.11) & (h[:, 2] > 0.84) & (h[:, 1] > 0.12) & (h[:, 1] < 0.62)
BROWN = lambda h: (h[:, 0] > 0.0) & (h[:, 0] < 0.12) & (h[:, 1] >= 0.2) & (h[:, 2] <= 0.84)
NOT = lambda f: (lambda h: ~f(h))
HUE = lambda a, b, s=0.2: (lambda h: (h[:, 0] >= a) & (h[:, 0] <= b) & (h[:, 1] >= s) if a <= b else ((h[:, 0] >= a) | (h[:, 0] <= b)) & (h[:, 1] >= s))


class Piece:
    """Part of a model: corners (one per triangle corner) with everything a vertex carries."""

    def __init__(self, name, pos, nor, rgb, joints, weights, when=(-1, -1, -1), flags=0, alpha=255):
        self.name, self.pos, self.nor, self.rgb = name, pos, nor, rgb
        self.joints, self.weights = joints, weights  # bone names per corner: object array (n, 3), floats (n, 3)
        self.when, self.flags, self.alpha = when, flags, alpha


class Model:
    def __init__(self, name, height):
        self.name, self.height = name, height
        self.pieces, self.clips = [], []
        self.bones, self.rest, self.order, self.parent = [], {}, [], {}
        self.arm = None
        self.head = None
        self.extra = {}
        self.upper = None

    # ---------------------------------------------------------------- loading

    def load(self, path, keep=None, drop=None, measure=None, budget=4600, lift=0.0, turn=0.0, bind=None, centre='z', bright=1.0):
        """keep/drop: regexes on piece names. measure: the pieces the height is taken from. bind: the clip whose
        first frame is the shape to start from (some files' own rest pose is a heap of parts); extra pieces go on
        that pose. centre: a bone regex to stand on the middle, or 'z' for the middle of the whole thing."""
        bpy.ops.wm.read_factory_settings(use_empty=True)
        bpy.ops.import_scene.gltf(filepath=path)
        self._pictures = {}
        self.arm = next(o for o in bpy.data.objects if o.type == 'ARMATURE')
        # Blender names an action <clip>_<armature>, and some clips came as <armature>|<clip>
        self.actions = [(re.sub(r'^.*\|', '', re.sub(f'_{re.escape(self.arm.name)}$', '', a.name)), a) for a in bpy.data.actions]
        # what a clip leaves alone stays as the file has it
        self.basis = {pb.name: pb.matrix_basis.copy() for pb in self.arm.pose.bones}
        ad = self.arm.animation_data
        if ad:
            for tr in list(ad.nla_tracks):
                ad.nla_tracks.remove(tr)
            ad.action = None
        for pb in self.arm.pose.bones:
            pb.custom_shape = None
        self._seat(path)
        self.bind = bind
        self._bind()
        hidden = {o.name for c in bpy.data.collections if c.name.startswith('glTF_not') for o in c.objects}
        meshes = [o for o in bpy.data.objects if o.type == 'MESH' and o.name not in hidden]
        self.found = [o.name for o in meshes]
        used = [o for o in meshes if (not keep or re.search(keep, o.name)) and not (drop and re.search(drop, o.name))]
        tris = sum(sum(len(p.vertices) - 2 for p in o.data.polygons) for o in used)
        if budget and tris > budget:
            for o in used:
                d = o.modifiers.new('d', 'DECIMATE')
                d.ratio = budget / tris
                o.modifiers.move(len(o.modifiers) - 1, 0)
        pts = np.concatenate([self._points(o) for o in used if not measure or re.search(measure, o.name)])
        pts = pts @ np.array(Matrix.Rotation(math.radians(turn), 3, 'Y') @ AXES.to_3x3()).T
        lo, hi = pts.min(0), pts.max(0)
        self.scale = self.height / (hi[1] - lo[1])
        self.to_game = Matrix.Scale(self.scale, 4) @ Matrix.Rotation(math.radians(turn), 4, 'Y') @ AXES
        mid = (lo + hi) / 2 * self.scale
        if centre != 'z':
            b = next(b for b in self.arm.pose.bones if re.search(centre, b.name, re.I))
            mid[2] = (self.to_game @ self.arm.matrix_world @ b.matrix).to_translation()[2]
        self.to_game = Matrix.Translation((-mid[0], -lo[1] * self.scale + lift, -mid[2])) @ self.to_game
        self.from_game = self.to_game.inverted()
        self.bright = bright
        self.order = [b.name for b in self.arm.data.bones]  # parents come first
        self.parent = {b.name: b.parent.name if b.parent else None for b in self.arm.data.bones}
        self.norm = {}
        for b in self.arm.pose.bones:
            w = self.to_game @ self.arm.matrix_world @ b.matrix
            w = w @ self.from_game.to_3x3().to_4x4()
            s = w.to_scale()
            self.norm[b.name] = Matrix.Diagonal((1 / s.x, 1 / s.y, 1 / s.z, 1))
            self.rest[b.name] = w @ self.norm[b.name]
        for o in used:
            self.pieces.append(self._piece(o))
        for o in meshes:
            o.hide_viewport = True
            for md in list(o.modifiers):
                o.modifiers.remove(md)
        self.arm.data.pose_position = 'POSE'
        return self

    def _seat(self, path):
        """Parts that hang on a bone: Blender moves them back by the bone's length, but where bones are tiny it
        then gives the bone another length and the part ends up beside it. Puts them where the file has them."""
        with open(path, 'rb') as f:
            head = f.read(20)
            nodes = json.loads(f.read(struct.unpack('<I', head[12:16])[0]) if head[:4] == b'glTF' else head + f.read())['nodes']
        there = {n['name']: n.get('translation', (0, 0, 0)) for n in nodes if 'mesh' in n and 'name' in n}
        for o in bpy.data.objects:
            if o.type == 'MESH' and o.parent_type == 'BONE' and o.parent == self.arm and o.name in there:
                x, y, z = there[o.name]
                to = Vector((x, y - self.arm.data.bones[o.parent_bone].length, z))
                if (to - o.location).length > 1e-6:
                    print('RIG seated', self.name, o.name, tuple(round(v * 100, 2) for v in to - o.location))
                    o.location = to

    def _bind(self):
        """Puts the skeleton in the pose the model is built on."""
        self.arm.data.pose_position = 'POSE' if self.bind else 'REST'
        if self.bind:
            a = self._action(self.bind)
            for pb in self.arm.pose.bones:
                pb.matrix_basis = self.basis[pb.name]
            (self.arm.animation_data or self.arm.animation_data_create()).action = a
            bpy.context.scene.frame_set(int(a.frame_range[0]))
        bpy.context.view_layer.update()

    @staticmethod
    def _points(o):
        ev = o.evaluated_get(bpy.context.evaluated_depsgraph_get())
        me = ev.to_mesh()
        co = np.empty(len(me.vertices) * 3)
        me.vertices.foreach_get('co', co)
        co = co.reshape(-1, 3)
        ev.to_mesh_clear()
        m = np.array(o.matrix_world)
        return co @ m[:3, :3].T + m[:3, 3]

    def _colours(self, me, faces, uv):
        """An sRGB colour per corner: the material's colour, its picture and painted vertices."""
        out = np.ones((len(faces) * 3, 3))
        mats = [self._material(m) for m in me.materials] or [(np.ones(3), None)]
        idx = np.repeat([t.material_index for t in faces], 3)
        for i, (col, img) in enumerate(mats):
            sel = idx == i
            if not sel.any():
                continue
            c = np.tile(col, (sel.sum(), 1))
            if img is not None and uv is not None:
                h, w = img.shape[:2]
                x = np.clip((uv[sel, 0] % 1.0) * w, 0, w - 1).astype(int)
                y = np.clip((uv[sel, 1] % 1.0) * h, 0, h - 1).astype(int)
                c = c * img[y, x, :3]
            out[sel] = c
        return out

    def _material(self, m):
        if not m or not m.use_nodes:
            return np.ones(3), None
        b = next((n for n in m.node_tree.nodes if n.type == 'BSDF_PRINCIPLED'), None)
        if not b:
            em = next((n for n in m.node_tree.nodes if n.type in ('EMISSION', 'BACKGROUND')), None)
            sock = em.inputs['Color'] if em else None
        else:
            sock = b.inputs['Base Color']
        if sock is None:
            return np.ones(3), None
        col, img, todo = srgb(sock.default_value[:3]), None, [sock]
        if sock.is_linked:
            col = np.ones(3)
        while todo:
            s = todo.pop()
            for ln in s.links:
                n = ln.from_node
                if n.type == 'TEX_IMAGE' and n.image:
                    if n.image.name not in self._pictures:
                        w, h = n.image.size
                        self._pictures[n.image.name] = np.array(n.image.pixels[:]).reshape(h, w, -1)
                    img = self._pictures[n.image.name]
                else:
                    for i in n.inputs:
                        if i.is_linked:
                            todo.append(i)
                        elif n.type == 'MIX' and i.type == 'RGBA' and tuple(i.default_value[:3]) != (0.5, 0.5, 0.5) and n.blend_type == 'MULTIPLY':
                            col = col * srgb(i.default_value[:3])
        return col, img

    def _piece(self, o):
        self._bind()
        dg = bpy.context.evaluated_depsgraph_get()
        ev = o.evaluated_get(dg)
        me = ev.to_mesh()
        me.calc_loop_triangles()
        tri = me.loop_triangles
        loops = np.array([t.loops[:] for t in tri]).reshape(-1)
        vid = np.array([t.vertices[:] for t in tri]).reshape(-1)
        co = np.empty(len(me.vertices) * 3)
        me.vertices.foreach_get('co', co)
        co = co.reshape(-1, 3)[vid]
        nn = np.empty(len(me.loops) * 3)
        me.corner_normals.foreach_get('vector', nn)
        nn = nn.reshape(-1, 3)[loops]
        uv = None
        if me.uv_layers.active:
            uv = np.empty(len(me.loops) * 2)
            me.uv_layers.active.data.foreach_get('uv', uv)
            uv = uv.reshape(-1, 2)[loops]
        rgb = np.clip(self._colours(me, tri, uv) * self.bright, 0, 1)
        m = np.array(self.to_game @ o.matrix_world)
        pos = co @ m[:3, :3].T + m[:3, 3]
        nor = nn @ np.linalg.inv(m[:3, :3])
        nor /= np.maximum(np.linalg.norm(nor, axis=1, keepdims=True), 1e-9)
        if o.parent_type == 'BONE':
            j = np.array([[o.parent_bone] * 3] * len(pos), dtype=object)
            w = np.tile([1.0, 0, 0], (len(pos), 1))
        else:
            names = [g.name for g in o.vertex_groups]
            top_j, top_w = [], []
            for v in me.vertices:
                gs = sorted(((g.weight, names[g.group]) for g in v.groups if g.group < len(names) and names[g.group] in self.parent), reverse=True)[:3]
                gs += [(0.0, gs[0][1] if gs else self.order[0])] * (3 - len(gs))
                t = sum(g[0] for g in gs) or 1
                if gs[0][0] == 0:
                    gs[0] = (1.0, gs[0][1])
                    t = 1
                top_j.append([g[1] for g in gs])
                top_w.append([g[0] / t for g in gs])
            j = np.array(top_j, dtype=object)[vid]
            w = np.array(top_w)[vid]
        ev.to_mesh_clear()
        return Piece(o.name, pos, nor, rgb, j, w)

    def expression(self, name, keys, when):
        """A copy of a piece with some of its shape keys set (a face)."""
        o = bpy.data.objects[name]
        for k in o.data.shape_keys.key_blocks:
            k.value = 0
        for k, v in keys.items():
            o.data.shape_keys.key_blocks[k].value = v
        o.hide_viewport = False
        bpy.context.view_layer.update()
        p = self._piece(o)
        p.when = when
        self.arm.data.pose_position = 'POSE'
        self.pieces.append(p)
        return p

    # ---------------------------------------------------------------- pieces

    def get(self, rx):
        return [p for p in self.pieces if re.search(rx, p.name)]

    def remove(self, rx):
        self.pieces = [p for p in self.pieces if not re.search(rx, p.name)]
        return self

    def paint(self, rx, fn):
        """fn(hsv, pos) -> hsv for the pieces matching rx; both arrays, one row per corner."""
        for p in self.get(rx):
            p.rgb = np.clip(to_rgb(fn(to_hsv(p.rgb), p.pos)), 0, 1)
        return self

    def dye(self, rx, colour, where=None, depth=0.7):
        """Repaints pieces in one colour, keeping their light and dark. where(hsv) -> which corners (see GREY, SKIN...)."""
        t = to_hsv(hexrgb(colour)[None])[0]
        found = self.get(rx)
        if not found:
            raise KeyError(f'{self.name}: no piece like {rx}: {[p.name for p in self.pieces]}')
        every = np.concatenate([to_hsv(p.rgb) for p in found])
        m = np.ones(len(every), bool) if where is None else where(every)
        mid = np.median(every[m, 2]) if m.any() else 1

        def fn(h, _):
            k = np.ones(len(h), bool) if where is None else where(h)
            out = h.copy()
            rel = h[:, 2] / max(mid, 1e-3)
            out[k, 0], out[k, 1] = t[0], t[1]
            out[k, 2] = np.clip(t[2] * (1 - depth + depth * rel[k]), 0, 1)
            return out
        return self.paint(rx, fn)

    def map(self, table, rx='.', tol=0.03):
        """Swaps flat colours one for one."""
        for p in self.get(rx):
            src = p.rgb.copy()
            for a, b in table.items():
                p.rgb[np.abs(src - hexrgb(a)).max(1) < tol] = hexrgb(b)
        return self

    def split(self, rx, test, name, when=(-1, -1, -1), flags=0, alpha=255, colour=None):
        """Moves the triangles that pass test(hsv, middle) to a piece of their own."""
        for p in self.get(rx):
            mid = p.pos.reshape(-1, 3, 3).mean(1)
            k = np.repeat(test(to_hsv(p.rgb.reshape(-1, 3, 3).mean(1)), mid), 3)
            if k.any():
                rgb = p.rgb[k] if colour is None else np.tile(hexrgb(colour), (k.sum(), 1))
                self.pieces.append(Piece(name, p.pos[k], p.nor[k], rgb, p.joints[k], p.weights[k], when, flags, alpha))
                for f in ('pos', 'nor', 'rgb', 'joints', 'weights'):
                    setattr(p, f, getattr(p, f)[~k])
        return self

    def copy(self, rx, name, when=(-1, -1, -1), flags=0, alpha=255, colour=None, grow=0.0):
        """A second skin of some pieces: grow pushes it out along the normals."""
        for p in list(self.get(rx)):
            rgb = p.rgb.copy() if colour is None else np.tile(hexrgb(colour), (len(p.pos), 1))
            self.pieces.append(Piece(name, p.pos + p.nor * grow, p.nor, rgb, p.joints, p.weights, when, flags, alpha))
        return self

    def only(self, rx, when):
        for p in self.get(rx):
            p.when = when
        return self

    def flag(self, rx, flags):
        for p in self.get(rx):
            p.flags = flags
        return self

    def bone(self, name, parent, at, period, fn):
        """A bone that moves by itself, for flapping wings, orbiting stones and the like: fn(k) with k going 0..1
        every period seconds gives a list of ('x'|'y'|'z', degrees) turns or (dx, dy, dz) shifts."""
        self.order.append(name)
        self.parent[name] = parent
        self.rest[name] = Matrix.Translation(at)
        self.extra[name] = (period, fn)
        return self

    def swap(self, rx, frm, to, tol=0.06, smin=0.15):
        """Moves one hue to another colour: frm is a hue (0..1), to a colour."""
        t = to_hsv(hexrgb(to)[None])[0]

        def fn(h, _):
            d = np.abs((h[:, 0] - frm + 0.5) % 1 - 0.5)
            hit = (d < tol) & (h[:, 1] > smin)
            out = h.copy()
            out[hit, 0] = t[0]
            out[hit, 1] = t[1] * (0.6 + 0.4 * h[hit, 1] / max(1e-3, h[hit, 1].max()))
            out[hit, 2] = np.clip(t[2] * (0.35 + 0.65 * h[hit, 2] / max(1e-3, h[hit, 2].max())), 0, 1)
            return out
        return self.paint(rx, fn)

    def add(self, shape, bone, name='extra', when=(-1, -1, -1), flags=0, alpha=255):
        """Puts a shape (from shapes.py, in game pixels, placed on the rest pose) on a bone."""
        pos, nor, rgb = shape
        j = np.array([[bone] * 3] * len(pos), dtype=object)
        self.pieces.append(Piece(name, pos, nor, rgb, j, np.tile([1.0, 0, 0], (len(pos), 1)), when, flags, alpha))
        return self

    def cut_bones(self, rx, piece='.'):
        """Removes what hangs mostly on the bones matching rx."""
        for p in self.get(piece):
            hit = np.vectorize(lambda j: bool(re.search(rx, j)))(p.joints[:, 0].astype(str)).reshape(-1, 3).sum(1) >= 2
            k = np.repeat(~hit, 3)
            for f in ('pos', 'nor', 'rgb', 'joints', 'weights'):
                setattr(p, f, getattr(p, f)[k])
        return self

    def skin(self, shape, fn, name='skin', when=(-1, -1, -1), flags=0, alpha=255):
        """Like add, but fn(point) gives {bone: weight} for every corner, for things that bend."""
        pos, nor, rgb = shape
        js, ws = [], []
        for q in pos:
            g = sorted(fn(q).items(), key=lambda kv: -kv[1])[:3]
            g += [(g[0][0], 0.0)] * (3 - len(g))
            t = sum(w for _, w in g)
            js.append([b for b, _ in g]), ws.append([w / t for _, w in g])
        self.pieces.append(Piece(name, pos, nor, rgb, np.array(js, dtype=object), np.array(ws), when, flags, alpha))
        return self

    def make(self, bones):
        """A skeleton from nothing: {name: (parent, (x, y, z))}, parents first."""
        for n, (parent, at) in bones.items():
            self.order.append(n)
            self.parent[n] = parent
            self.rest[n] = Matrix.Translation(at)
        return self

    def act(self, name, secs, fn, loop=True, fps=16):
        """A clip by hand: fn(k, pose), k from 0 to 1."""
        return self.put(name, self.edit(self.still(int(secs * fps) + 1), fn), secs, loop, 0.0)

    def at(self, bone):
        return np.array(self.rest[bone].to_translation())

    def box(self, rx='.'):
        p = np.concatenate([x.pos for x in self.get(rx)])
        return p.min(0), p.max(0)

    def cut(self, rx, test):
        """Removes the triangles whose middle passes test(middle) (arrays of points)."""
        for p in self.get(rx):
            mid = p.pos.reshape(-1, 3, 3).mean(1)
            k = np.repeat(~test(mid), 3)
            for f in ('pos', 'nor', 'rgb', 'joints', 'weights'):
                setattr(p, f, getattr(p, f)[k])
        return self

    # ---------------------------------------------------------------- clips

    def _action(self, rx):
        hits = [a for n, a in self.actions if re.search(rx, n, re.I)]
        if not hits:
            raise KeyError(f'{self.name}: no clip like {rx}; there are {sorted({n for n, _ in self.actions})}')
        return max(hits, key=lambda a: a.frame_range[1] - a.frame_range[0])

    def sample(self, rx, fps=15, start=0.0, end=1.0, hold=False):
        """[{bone: world matrix}] of an action, and its length in seconds."""
        a = self._action(rx)
        ad = self.arm.animation_data or self.arm.animation_data_create()
        for pb in self.arm.pose.bones:
            pb.matrix_basis = self.basis[pb.name]
        ad.action = a
        sc = bpy.context.scene
        f0, f1 = a.frame_range
        f0, f1 = f0 + (f1 - f0) * start, f0 + (f1 - f0) * end
        dur = max(0.05, (f1 - f0) / sc.render.fps)
        n = 1 if hold else max(2, min(48, int(round(dur * fps)) + 1))
        fix = self.from_game.to_3x3().to_4x4()
        out = []
        for k in range(n):
            f = f0 + (f1 - f0) * (k / max(1, n - 1))
            sc.frame_set(int(math.floor(f)), subframe=f - math.floor(f))
            aw = self.to_game @ self.arm.matrix_world
            out.append({b: aw @ self.arm.pose.bones[b].matrix @ fix @ self.norm[b] for b in self.order if b not in self.extra})
        return out, dur

    def clip(self, name, rx, loop=True, speed=None, fps=15, start=0.0, end=1.0, rate=1.0, hold=False, edit=None):
        frames, dur = self.sample(rx, fps, start, end, hold)
        if edit:
            frames = self.edit(frames, edit)
        return self.put(name, frames, dur / rate, loop, speed)

    def put(self, name, frames, dur, loop=True, speed=None):
        if speed is None and name in ('walk', 'run', 'sneakwalk'):
            speed = self.stride(frames, dur)
        self.clips = [c for c in self.clips if c[0] != name] + [(name, frames, dur, loop, speed or 0.0)]
        return self

    def edit(self, frames, fn):
        """Poses frames by hand: fn(k 0..1, pose) with pose.turn(bone, axis, degrees) and pose.move(x, y, z)."""
        out = []
        for i, fr in enumerate(frames):
            p = Pose(self, fr)
            fn(i / max(1, len(frames) - 1), p)
            out.append(p.world)
        return out

    def still(self, n):
        return [{b: self.rest[b] for b in self.order if b not in self.extra} for _ in range(n)]

    def stride(self, frames, dur):
        """How fast (blocks a second) the ground passes under the planted foot: the clip's own speed."""
        best = []
        for b in self.order:
            if not re.search(r'^(?!.*(ik|control|ctrl|pole)).*(foot|toe|ankle)', b, re.I):
                continue
            p = np.array([f[b].to_translation() for f in frames])
            y, z = p[:, 1], p[:, 2]
            v = -np.diff(z) / (dur / (len(frames) - 1))
            low = (y[:-1] < y.min() + 0.3 * (np.ptp(y) + 1e-6)) & (v > 0)
            if low.sum() >= 2:
                best.append(np.median(v[low]))
        if best:
            return float(np.median(best)) / 16
        if all(p.flags & GLOW for p in self.pieces):
            return 0.0  # nothing solid that could stand
        # animals without a bone they call a foot: whatever touches the ground
        ps = np.array([self.corners(f) for f in frames])
        y, z = ps[:, :, 1], ps[:, :, 2]
        planted = (y < y.min() + 0.022 * self.height)
        v = -np.diff(z, axis=0) / (dur / (len(frames) - 1))
        on = planted[:-1] & planted[1:]
        # one figure per moment, so a big foot counts as much as a small one
        each = [np.median(v[i][on[i]]) for i in range(len(v)) if on[i].any()]
        return max(0.0, float(np.median(each)) / 16) if each else 0.0

    def corners(self, frame):
        """Where every fourth corner of the model is in a frame (what glows or moves by itself aside)."""
        if not hasattr(self, '_low'):
            ps = [p for p in self.pieces if not p.flags & GLOW and len(p.pos) and not set(np.unique(p.joints.astype(str))) & self.extra.keys()]
            self._low = [np.concatenate([getattr(p, f)[::4] for p in ps]) for f in ('pos', 'joints', 'weights')]
        pos, js, ws = self._low
        out = np.zeros((len(pos), 3))
        for i in range(3):
            for b in np.unique(js[:, i].astype(str)):
                k = (js[:, i] == b) & (ws[:, i] > 0)
                if k.any():
                    m = np.array(frame[b] @ self.rest[b].inverted())
                    out[k] += ws[k, i][:, None] * (pos[k] @ m[:3, :3].T + m[:3, 3])
        return out

    def lowest(self, frame):
        """How low the model reaches in a frame."""
        return self.corners(frame)[:, 1].min()

    def settle(self):
        """Puts every clip on the ground. The game itself lifts a jumping player, so leaps stay down here too."""
        out = []
        for name, frames, dur, loop, speed in self.clips:
            low = [self.lowest(f) for f in frames]
            each = name in ('jump', 'fall')
            up = low if each else [min(low)] * len(frames)
            out.append((name, [Pose(self, f).move(0, -u, 0).world for f, u in zip(frames, up)], dur, loop, speed))
        self.clips = out
        return self

    # ---------------------------------------------------------------- writing

    def write(self, out):
        need = {b for p in self.pieces for b in np.unique(p.joints.astype(str))}
        if self.head:
            need.add(self.head)
        for b in list(need):
            q = self.parent[b]
            while q:
                need.add(q)
                q = self.parent[q]
        bones = [b for b in self.order if b in need]
        at = {b: i for i, b in enumerate(bones)}
        assert len(bones) < 255, 'too many bones'
        upper = self.upper or r'spine|chest|torso|abdomen|body|neck|head'

        def is_upper(b):
            while b:
                if re.search(r'leg|foot|hip|thigh|knee|root|tail', b, re.I):
                    return False
                if re.search(upper, b, re.I):
                    return True
                b = self.parent[b]
            return False

        rows, groups, tris = [], [], 0
        keyed = {}
        for p in self.pieces:
            if len(p.pos):
                keyed.setdefault((tuple(p.when), p.flags, p.alpha), []).append(p)
        for (when, flags, alpha), ps in sorted(keyed.items(), key=lambda kv: (kv[0][1] & SEE, kv[0])):
            n = 0
            for p in ps:
                w = np.round(p.weights * 255).astype(int)
                rows.append(np.column_stack([
                    np.round(np.clip(p.pos * 256, -32767, 32767)).astype(int), np.round(p.nor * 127).astype(int), np.round(np.clip(p.rgb, 0, 1) * 255).astype(int),
                    np.vectorize(at.get)(p.joints), w[:, :2]]))
                n += len(p.pos) // 3
            groups.append((tris, n, *when, flags, alpha))
            tris += n
        corners = np.concatenate(rows)
        verts, index = np.unique(corners, axis=0, return_inverse=True)
        index = index.reshape(-1)
        assert len(verts) < 65536, 'too many vertices'
        lo, hi = self.box()

        b = bytearray(b'NRG1')
        b += struct.pack('<BBBBIIf', len(bones), len(self.clips), len(groups), at[self.head] if self.head else 255, len(verts), tris, float(self.height))
        for name in bones:
            p = self.parent[name]
            inv = self.rest[name].inverted()
            b += struct.pack('<BB12f', at[p] if p else 255, 1 if is_upper(name) else 0, *[inv[r][c] for r in range(3) for c in range(4)])
        for g in groups:
            b += struct.pack('<IIbbbBB', *g)
        for cols, t in (((0, 3), '<i2'), ((3, 6), 'i1'), ((6, 9), 'u1'), ((9, 12), 'u1'), ((12, 14), 'u1')):
            b += verts[:, cols[0]:cols[1]].astype(t).tobytes()
        b += index.astype('<u2').tobytes()
        for name, frames, dur, loop, speed in self.clips:
            for e in [e for e in bones if e in self.extra]:
                period, fn = self.extra[e]
                laps = max(1, round(dur / period)) if loop else dur / period
                for i, f in enumerate(frames):
                    m = Matrix.Translation(self.rest[e].to_translation())
                    for a, *v in fn((laps * i / max(1, len(frames) - 1)) % 1):
                        m = m @ (Matrix.Rotation(math.radians(v[0]), 4, a.upper()) if isinstance(a, str) else Matrix.Translation((a, *v)))
                    q = self.parent[e]
                    f[e] = f[q] @ self.rest[q].inverted() @ m if q else m
            b += struct.pack('<B', len(name)) + name.encode() + struct.pack('<fHBf', dur, len(frames), 1 if loop else 0, speed)
            for bone in bones:
                p = self.parent[bone]
                loc, rot, scl = [], [], []
                for f in frames:
                    m = f[p].inverted() @ f[bone] if p else f[bone]
                    l, q, s = m.decompose()
                    if rot and q.dot(rot[-1]) < 0:
                        q.negate()
                    loc.append(l[:]), rot.append(q.copy()), scl.append(s[:])
                loc = np.round(np.clip(np.array(loc) * 256, -32767, 32767)).astype('<i2')
                rq = np.round(np.array([(q.x, q.y, q.z, q.w) for q in rot]) * 32767).astype('<i2')
                scl = np.round(np.clip(np.array(scl) * 4096, -32767, 32767)).astype('<i2')
                mask = (1 if np.ptp(rq.astype(int), axis=0).max() > 24 else 0) | (2 if np.ptp(loc.astype(int), axis=0).max() > 5 else 0) | (4 if np.ptp(scl.astype(int), axis=0).max() > 16 else 0)
                b += struct.pack('<B', mask)
                b += (rq if mask & 1 else rq[:1]).tobytes() + (loc if mask & 2 else loc[:1]).tobytes() + (scl if mask & 4 else scl[:1]).tobytes()
        os.makedirs(out, exist_ok=True)
        z = gzip.compress(bytes(b), 9, mtime=0)
        with open(os.path.join(out, self.name + '.rig'), 'wb') as f:
            f.write(z)
        print(f'RIG {self.name}: {tris} tris, {len(verts)} verts, {len(bones)} bones, {len(z) // 1024} KB, top {hi[1]:.1f}, ' +
              ' '.join(f'{c[0]}({len(c[1])}f {c[2]:.2f}s{f" {c[4]:.1f}b/s" if c[4] else ""})' for c in self.clips), flush=True)


class Pose:
    def __init__(self, model, world):
        self.model = model
        self.world = {b: m.copy() for b, m in world.items()}

    def _below(self, bone):
        out = {bone}
        for b in self.model.order:
            if self.model.parent[b] in out:
                out.add(b)
        return out

    def turn(self, bone, axis, deg, *also):
        """Turns a bone and everything on it about its own joint, around one of the model's axes."""
        if bone not in self.world:
            raise KeyError(f'{self.model.name}: no bone {bone}')
        p = self.world[bone].to_translation()
        r = Matrix.Translation(p) @ Matrix.Rotation(math.radians(deg), 4, axis.upper()) @ Matrix.Translation(-p)
        for b in self._below(bone).union(*[self._below(a) for a in also]) & self.world.keys():
            self.world[b] = r @ self.world[b]
        return self

    def size(self, bone, x, y, z):
        """Stretches a bone and what hangs on it, from its joint."""
        p = self.world[bone].to_translation()
        r = Matrix.Translation(p) @ Matrix.Diagonal((x, y, z, 1)) @ Matrix.Translation(-p)
        for b in self._below(bone) & self.world.keys():
            self.world[b] = r @ self.world[b]
        return self

    def move(self, x, y, z, bone=None):
        t = Matrix.Translation((x, y, z))
        for b in (self._below(bone) & self.world.keys() if bone else self.world):
            self.world[b] = t @ self.world[b]
        return self

    def tip(self, axis, deg, lift=0.0, back=0.0):
        """Lays the whole model over."""
        r = Matrix.Translation((0, lift, back)) @ Matrix.Rotation(math.radians(deg), 4, axis.upper())
        for b in self.world:
            self.world[b] = r @ self.world[b]
        return self

    def y(self, bone):
        return self.world[bone].to_translation().y
