"""The rest of the player models: Quaternius' monsters and animals, and bodies built from scratch."""
import math

import numpy as np

import monsters
from characters import *
from characters import CAST, FIST, HERE, kk, orbiters, resample, zig
from props import *
from rig import *
from shapes import *


def qu(name, file, height, bind='^Idle$', budget=4600, **kw):
    m = Model(name, height)
    m.load(file if '/' in file else os.path.join(QU, file + '.glb'), bind=bind, budget=budget, **kw)
    return m


def spread(p, *w):
    return dict(w)


# ---------------------------------------------------------------- monsters

@character
def robot():
    m = qu('robot', ROBOT, 34, budget=None, centre='^Hips$')
    m.map({'ca9337': 'ffb629', 'a5a49d': 'd9dde2', '3d3d3d': '2b2f38'}, tol=0.06)
    # a screen across the front of its head instead of the two painted eyes
    for p in m.get('^Head'):
        light = np.repeat(np.abs(p.rgb.reshape(-1, 3, 3).mean(1) - hexrgb('2b2f38')).max(1) > 0.05, 3)
        for f in ('pos', 'nor', 'rgb', 'joints', 'weights'):
            setattr(p, f, getattr(p, f)[light])
    m.pieces = [p for p in m.pieces if len(p.pos)]
    lo, hi = m.box('^Head')
    y0, r = (lo[1] + hi[1]) / 2 - 0.6, hi[2] - 0.2
    face = np.concatenate([p.pos for p in m.get('^Head')])

    # its front, as a smooth surface over left-right and up-down
    f = face[(face[:, 2] > 2) & (np.abs(face[:, 1] - y0) < 7)]
    terms = lambda x, y: np.stack([np.ones_like(x), x ** 2, x ** 4, y, y ** 2, x ** 2 * y], -1)
    k = np.linalg.lstsq(terms(f[:, 0] / 10, (f[:, 1] - y0) / 10), f[:, 2], rcond=None)[0]
    out = float((f[:, 2] - terms(f[:, 0] / 10, (f[:, 1] - y0) / 10) @ k).max())
    at = lambda x, y, d=0.6: (x, y0 + y, float(terms(np.float64(x / 10), np.float64(y / 10)) @ k) + d + out * 0.7)
    pill = lambda w, h: [(math.copysign(abs(math.cos(t)) ** 0.5, math.cos(t)) * w, math.copysign(abs(math.sin(t)) ** 0.5, math.sin(t)) * h) for t in np.linspace(0, 2 * math.pi, 36, endpoint=False)]
    m.add(patch(pill(8.2, 4.9), lambda x, y: at(x, y, 0.35), 'eef1f5'), 'Head')
    m.add(patch(pill(7.5, 4.2), at, '151a26'), 'Head')
    line = lambda pts, w=0.5, c='ffffff': tube([at(x, y, 0.75) for x, y in pts], [w] * len(pts), c, 6)
    on_screen = lambda s, x, y: move(rot(s, 'y', math.degrees(math.atan((at(x - 1, y)[2] - at(x + 1, y)[2]) / 2))), *at(x, y, 1.0))
    smile = lambda c, up=1: line([(-2.2, -1.6), (-1.2, -1.6 - 0.95 * up), (0, -1.6 - 1.25 * up), (1.2, -1.6 - 0.95 * up), (2.2, -1.6)], 0.42, c)
    looks = [
        (lambda c: join(both(line([(2.6, 0.5), (3.5, 1.9), (4.4, 2.1), (5.3, 1.9), (6.2, 0.5)], 0.55, c)), smile(c)), '58e6ff'),  # Happy
        (lambda c: join(both(ball(at(4.4, 0.6, 0.7), (1.2, 1.5, 0.4), c, 12)), both(line([(2.7, 3.2), (5.9, 2.3)], 0.4, c)), smile(c, -1)), '6ab0ff'),  # Sad
        (lambda c: join(both(ball(at(4.3, 0.5, 0.7), (1.5, 1.3, 0.4), c, 12)), both(line([(2.3, 2.1), (6.3, 3.3)], 0.6, c)), line([(-2.4, -2.6), (2.4, -2.6)], 0.42, c)), 'ff5340'),  # Angry
        (lambda c: join(both(on_screen(heart(2.1, c), 4.3, 0.9)), smile(c)), 'ff6fb0'),  # Love
        (lambda c: join(both(line([(2.9, -0.4), (5.9, 2.8)], 0.55, c)), both(line([(5.9, -0.4), (2.9, 2.8)], 0.55, c)), line([(-2.6, -2.2), (-1.6, -3.0), (-0.5, -2.2), (0.6, -3.0), (1.6, -2.2), (2.6, -3.0)], 0.35, c)), 'ff3b3b'),  # Error
        (lambda c: join(*[ball(at(x, 0.2, 0.7), (1.15, 1.15, 0.4), c, 12) for x in (-4.2, 0, 4.2)]), 'ffe05a'),  # Thinking
    ]
    for i, (look, c) in enumerate(looks):
        m.add(look(c), 'Head', name=f'look{i}', when=(-1, i, -1), flags=GLOW)
    monsters.big(m, walk='^Walking$', run='^Running$', fall='^Jump$', fallpart=(0.45, 0.55), hit='^No$', attack='^Punch$')
    m.write(OUT)


@character
def astronaut():
    m = qu('astronaut', 'astronaut', 32, keep='Finn', centre='^Hips$')
    m.cut_bones('^(Head|Neck)')
    m.map({'a19da9': 'f3f5f8', '323232': '4a505c', '4c7c26': 'ff7a2f', '5a5a5a': '7c8492', '202124': '2f343e', '1f1f1f': '2b2f38', '575757': '6d7582'}, tol=0.03)
    t = m.box('.')[1][1]
    c = (float(m.at('Head')[0]), t + 4.0, float(m.at('Head')[2]) + 0.8)
    m.add(join(ball(c, (8.6, 8.0, 8.2), 'f3f5f8', 20), ring((c[0], t - 1.8, c[2] - 0.4), 6.2, 1.1, 'ff7a2f', 22)), 'Head')
    m.add(fade(ball((c[0], c[1] + 0.2, c[2] + 2.6), (6.9, 5.6, 6.5), '1a2444', 18), '3b2a7a', '0f1a38'), 'Head')
    m.add(rot(ball((c[0] + 2.4, c[1] + 2.6, c[2] + 7.9), (1.9, 0.75, 0.4), 'dff2ff', 10), 'z', -24, (c[0] + 2.4, c[1] + 2.6, 0)), 'Head', flags=GLOW)
    m.add(both_at(join(rot(lathe((c[0] + 8.4, c[1], c[2] - 0.5), [(2.2, -0.8), (2.2, 0.8)], 'ff7a2f', 14), 'z', 90, (c[0] + 8.4, c[1], 0)), tube([(c[0] + 8.8, c[1] + 1, c[2] - 1), (c[0] + 9.2, c[1] + 6.5, c[2] - 2)], [0.35, 0.25], '7c8492', 6), ball((c[0] + 9.2, c[1] + 7, c[2] - 2.1), 0.7, 'ff4a4a', 8)), c[0]), 'Head')
    lo, hi = m.box('Finn')
    b = m.at('Torso')
    z = b[2] - 6.2
    pack = join(brick((b[0], b[1] + 0.5, z), (9.5, 11, 4.4), 'd8dde6', 0.16), both_at(move(lathe((0, 0, 0), [(1.6, -5), (1.9, -4), (1.9, 3.4), (1.1, 4.6)], 'ff7a2f', 12), b[0] + 2.7, b[1], z - 2.6), b[0]), both_at(move(lathe((0, 0, 0), [(1.7, -1.6), (1.0, 0)], '4a505c', 12), b[0] + 2.7, b[1] - 5, z - 2.6), b[0]))
    m.add(pack, 'Torso')
    for s in (-1, 1):
        n = f'jet{s}'
        at = (b[0] + 2.7 * s, b[1] - 6.4, z - 2.6)
        m.bone(n, 'Torso', at, 0.35, lambda k: [('z', 5 * sin(360 * k)), (0, 0.6 * cos(360 * k), 0)])
        f = flame((0, 0, 0), 1.7, 8, ('ffd86a', 'ff5a1f'))
        m.add(move(scale(f, (1, -1, 1)), *at), n, when=(-1, -1, 1), flags=GLOW)
    monsters.big(m)
    m.write(OUT)


@character
def demon():
    m = qu('demon', 'demon', 33, centre='^Hips$', budget=4400)
    m.map({'67161f': 'cf2430', '1d1f1e': '2c2730', '818490': 'ffe9a8', '1b1b1e': '1a1118'})
    m.split('Demon', lambda q, p: HUE(0.1, 0.18, 0.2)(q) & (q[:, 2] > 0.95) & (p[:, 1] > m.at('Head')[1] - 1), 'eye0', when=(-1, -1, 0), flags=GLOW)
    m.copy('^eye0$', 'eye1', when=(-1, -1, 1), flags=GLOW, colour='fffbd0', grow=0.1)
    m.copy('Trident', 'hot', when=(-1, -1, 1), flags=GLOW, colour='ff8a1f', grow=0.12)
    h = m.at('Head')
    for i, (x, z, r, hh) in enumerate(((0, 0, 2.4, 9), (2.6, -0.6, 1.8, 6.5), (-2.6, -0.6, 1.8, 6.5), (1.2, -3, 1.8, 7), (-1.4, -3, 1.7, 6))):
        n = f'fire{i}'
        top = m.box('Demon')[1][1]
        at = (h[0] + x, top - 5.2 - abs(x) * 0.5, h[2] + z)
        m.bone(n, 'Head', at, 0.5 + 0.09 * i, lambda k, i=i: [('z', 9 * sin(360 * k + 80 * i)), ('x', 7 * cos(360 * k + 50 * i))])
        m.add(flame(at, r, hh), n, when=(-1, -1, 1), flags=GLOW)
    monsters.big(m, attack='^Weapon$', arate=1.5)
    m.write(OUT)


@character
def alien():
    m = qu('alien', 'alien_big', 33, centre='^Hips$')
    m.map({'4b245a': '53c94f', '476d2f': 'a24fe0', '818490': 'f6f8ff', '522f42': 'd84f8a', '1b1b1e': '141018'})
    white = lambda q, p: (q[:, 1] < 0.08) & (q[:, 2] > 0.9) & (p[:, 1] > m.at('Head')[1] - 1.5)
    m.split('^Alien$', white, 'white')
    m.split('^Alien$', lambda q, p: (q[:, 2] < 0.12), 'pupil')
    lids = []
    for s in (-1, 1):
        w = np.concatenate([p.pos for p in m.get('^white$')])
        w = w[(w[:, 0] - np.median(w[:, 0])) * s > 0]
        lids.append(((w.min(0) + w.max(0)) / 2, (w.max(0) - w.min(0)) / 2))
    w, pu = m.get('^white$')[0], m.get('^pupil$')[0]
    m.pieces = [p for p in m.pieces if p not in (w, pu)]
    dupe = lambda p, when, flags=0, colour=None: m.pieces.append(Piece('look', p.pos, p.nor, p.rgb if colour is None else np.tile(hexrgb(colour), (len(p.pos), 1)), p.joints, p.weights, when, flags))
    dupe(w, (-1, 0, -1)), dupe(pu, (-1, 0, -1))
    dupe(w, (-1, 1, -1), GLOW, '8dfff0'), dupe(pu, (-1, 1, -1), 0, '0d5a63')
    for c, r in lids:
        m.add(join(ball(c, r * 1.35, 'f6f8ff', 14), ball(c + HERE([0, 0, r[2] * 1.25]), (0.55, 0.55, 0.3), '141018', 8)), 'Head', when=(-1, 2, -1))
    dupe(w, (-1, 3, -1)), dupe(pu, (-1, 3, -1))
    c, r = lids[1]
    m.add(ball(c, r * 1.12, '44ad42', 14), 'Head', when=(-1, 3, -1))
    m.add(tube([(c[0] - r[0] * 0.95, c[1], c[2] + r[2] * 0.75), (c[0], c[1] - r[1] * 0.3, c[2] + r[2] * 1.14), (c[0] + r[0] * 0.95, c[1], c[2] + r[2] * 0.75)], 0.28, '1f5a22', 6), 'Head', when=(-1, 3, -1))
    monsters.big(m)
    m.write(OUT)


@character
def werewolf():
    m = kk('werewolf', 'Rogue', drop='Crossbow|Throwable|Knife|Cape')
    m.dye('Body|Arm', 'b2382f', HUE(0.3, 0.55), 0.9).dye('Body|Arm', '5a3a28', BROWN, 0.8).dye('Leg', '3d5278', lambda q: ~SKIN(q), 0.8)
    m.dye('_Head$', '4a3226', BROWN, 0.8)
    b = Head(m, 'Body')
    m.add(ring((0, b.hi[1] - 0.2, b.z), b.w * 0.56, 0.35, 'c9ced8', 20), 'chest')
    m.add(move(star(1.0, 'e8edf5', 0.5, 5, 0.6), 0, b.hi[1] - 2.6, b.hi[2] - 0.1), 'chest')
    done(m, idle='^Idle$', **FIST)


@character
def werewolf_wolf():
    head = grab('wolf.glb', 'Head|Ear\\d', 32, '^Idle$', {'6b6d67': '4b4a57', '93958d': '8d8a99', '292929': '17151d', '141414': '0f0d14'}, centre='^Torso$')
    m = qu('werewolf_wolf', 'yeti', 36, centre='^Hips$', budget=3600)
    at = m.at('Head')
    m.cut_bones('^Head')
    m.map({'929391': '4b4a57', '3f717f': '6e6a7d', 'af9578': 'efe6d6', '818490': '4b4a57', '522f42': '35323f', '1b1b1e': '17151d'})
    lo, hi = head[0].min(0), head[0].max(0)
    k = 15.5 / (hi[2] - lo[2])
    s = scale(move(head, -(lo[0] + hi[0]) / 2, -lo[1], -lo[2]), k)
    s = rot(s, 'x', 10)
    m.add(move(s, at[0], at[1] - 3.5, at[2] - 3.2), 'Head', name='head')
    m.split('^head$', lambda q, p: q[:, 2] < 0.085, 'eyes', flags=GLOW, colour='ffc81f')
    neck = join(*[tube([(at[0] + sin(a) * 4.5, at[1] + 2.0, at[2] - 0.6 + cos(a) * 4.0), (at[0] + sin(a) * 7.4, at[1] - 1.6, at[2] - 0.8 + cos(a) * 6.6), (at[0] + sin(a) * 7.8, at[1] - 5.8, at[2] - 0.8 + cos(a) * 7.0)], [1.6, 2.2, 0.1], '5a5868' if i % 2 else '4b4a57', 6) for i, a in enumerate(range(0, 360, 30))])
    m.add(neck, 'Torso')
    h = m.at('Hips')
    m.bone('tail', 'Hips', (h[0], h[1] + 1, h[2] - 4), 1.3, lambda k: [('y', 16 * sin(360 * k)), ('x', 6 * cos(360 * k))])
    m.add(tube([(h[0], h[1] + 1, h[2] - 3.5), (h[0], h[1] - 1.5, h[2] - 8), (h[0], h[1] - 2, h[2] - 12.5), (h[0], h[1] + 0.8, h[2] - 16)], [1.6, 2.6, 2.6, 0.2], '4b4a57', 8), 'tail')
    monsters.big(m)
    m.write(OUT)


@character
def zombie_king():
    m = qu('zombie_king', 'zombie', 29, centre='^Hips$', budget=4300)
    m.map({'769751': '7fb04a', '979770': 'd8dba6', '3f5363': '3a4f78'})
    top = m.box('Zombie')[1][1]
    hd = m.at('Head')
    m.add(crown((hd[0], top - 2.4, hd[2] + 0.4), 5.2, tall=1.1), 'Head')
    cape(m, 'Torso', m.at('Torso'), 13, 14, '8f1230', 'c21f45', back=-5.0, y=1.6)
    monsters.big(m, attack='^Punch$', run='^Run_Arms$')
    m.write(OUT)


def cape(m, bone, at, w, h, inner, outer, back=-5.0, y=2.0, trim='f3e9d8'):
    """A cloak in three hinged pieces, so it swings."""
    x, yy, z = at
    prev = bone
    for i in range(3):
        n = f'cape{i}'
        top = (x, yy + y - h / 3 * i, z + back - 0.5 * i)
        m.bone(n, prev, top, 1.8, lambda k, i=i: [('x', (8 if i == 0 else 5) + 6 * sin(360 * k - 70 * i))])
        a, b = w * (0.66 + 0.17 * i) / 2, w * (0.66 + 0.17 * (i + 1)) / 2
        s = slab([(-b, -h / 3 - 0.4), (b, -h / 3 - 0.4), (a, 0.3), (-a, 0.3)], 0.7, outer)
        m.add(move(s, *top), n)
        if i == 2:
            m.add(move(brick((0, -h / 3 - 0.4, 0), (2 * b + 0.8, 1.7, 1.5), trim, 0.3), *top), n)
        prev = n
    m.add(join(*[ball((x + sin(a) * w * 0.36, yy + y + 0.5, z + back * 0.18 + cos(a) * abs(back) * 0.92), (1.9, 1.5, 1.7), trim, 8) for a in range(0, 360, 30)]), bone)


@character
def pirate():
    m = qu('pirate', 'pirate', 34, centre='^Hips$', measure='Captain', budget=5000, bright=1.12)
    monsters.big(m, attack='^Sword$', arate=1.7)
    m.write(OUT)


@character
def fire_spirit():
    m = qu('fire_spirit', 'ghost', 30, bind='^Flying_Idle$', centre='^Torso$')
    m.map({'818490': 'fffbe0', '1b1b1e': '5a1200'})

    def burn(q, p):
        k = q[:, 1] * 0 == 0
        dark = (np.abs(to_rgb(q) - hexrgb('250d2a')).max(1) < 0.05)
        t = np.clip(p[:, 1] / 30, 0, 1)[:, None]
        grad = hexrgb('ff3b0a') * (1 - t) + hexrgb('ffc02e') * t
        out = q.copy()
        out[dark] = to_hsv(grad)[dark]
        return out
    m.paint('.', burn)
    m.flag('.', GLOW)
    h = m.at('Head')
    top = m.box('Ghost')[1][1]
    for i, (x, y, z, r, hh) in enumerate(((0, -8, 0, 3.4, 13), (3.2, -9.5, -0.6, 2.6, 9), (-3.2, -9.5, -0.6, 2.6, 9), (1.4, -9, -3, 2.6, 10), (-1.6, -9, -3, 2.4, 8.5))):
        at = (h[0] + x, top + y, h[2] + z)
        n = f'fire{i}'
        m.bone(n, 'Head', at, 0.55 + 0.1 * i, lambda k, i=i: [('z', 10 * sin(360 * k + 80 * i)), ('x', 8 * cos(360 * k + 50 * i))])
        m.add(flame(at, r, hh, ('ff7a14', 'ffe36a')), n, flags=GLOW)
    orbiters(m, 'ff8a1f', 'orb', y=14, r=15, n=6, period=2.6, size=1.3)
    monsters.flyer(m, attack='^Punch$')
    m.write(OUT)


@character
def mini_dragon():
    m = qu('mini_dragon', 'dragon', 30, bind='^Flying_Idle$', centre='^Torso$', budget=5000)
    m.map({'87491d': '2fae5d', '818490': 'fff6dc', '522f42': 'ffb63d', '1b1b1e': '10160f'})
    monsters.flyer(m, attack='^Headbutt$')
    m.write(OUT)


def walker(m, drop=1.2):
    m.head = None
    m.clip('idle', '^Idle$', fps=12)
    m.clip('walk', '^Walk$', fps=20)
    m.clip('run', '^Run$', fps=24)
    m.clip('jump', '^Jump_NoHeight$', loop=False, rate=1.4, end=0.55)
    m.clip('fall', '^Jump_NoHeight$', fps=12, start=0.45, end=0.55)
    m.clip('sneak', '^Idle$', fps=8, rate=0.7, edit=lambda k, p: p.move(0, -drop, 0, 'Body'))
    m.clip('attack', '^Shoot_Big$', loop=False, fps=24, rate=1.5)
    m.clip('hit', '^HitRecieve_1$', loop=False, fps=20, rate=1.4)
    return m.settle()


def boosters(m, x, y, z):
    for s in (-1, 1):
        n = f'boost{s}'
        at = (s * x, y, z)
        m.bone(n, 'Body', at, 0.35, lambda k: [('x', 5 * sin(360 * k)), (0, 0.6 * cos(360 * k), 0)])
        m.add(move(join(lathe((0, 0, 0), [(2.6, -2.2), (1.7, 0.5), (1.7, 3)], '4d5566', 12)), *at), 'Body', when=(-1, -1, 1))
        m.add(move(scale(flame((0, 0, 0), 2.3, 12, ('bff2ff', '2f8cff')), (1, -1, 1)), at[0], at[1] - 1.8, at[2]), n, when=(-1, -1, 1), flags=GLOW)


@character
def mech():
    m = qu('mech', 'mech', 33, centre='z', budget=5000)
    m.map({'446532': '4f8f3f', '426332': '4f8f3f', 'bf6e22': 'ff9a2e', 'bd6c26': 'ff9a2e', '5a5a5a': '6c7480', '585858': '6c7480', '747474': '98a2b0', '727272': '98a2b0', 'cfcfcf': 'ffffff', 'cdcdcd': 'ffffff'}, tol=0.02)
    lo, hi = m.box()
    boosters(m, 7, m.height * 0.6, lo[2] - 0.5)
    walker(m)
    m.write(OUT)


@character
def mech_battle():
    m = qu('mech_battle', 'mech_heavy', 36, centre='z', budget=5000)
    m.map({'b4609b': 'c8283a', 'b36099': 'c8283a', '766c6b': '3a3f4c', '3f3f3f': '262a34', 'cfcfcf': 'e6ebf2', 'cdcdcd': 'e6ebf2', 'e688be': 'ff9ed2', 'e488bd': 'ff9ed2'}, tol=0.03)
    lo, hi = m.box()
    boosters(m, 7, m.height * 0.6, lo[2] - 0.5)
    walker(m)
    m.write(OUT)


# ---------------------------------------------------------------- animals

@character
def wolf():
    m = qu('wolf', 'wolf', 25, budget=None, centre='z')
    m.map({'6b6d67': '7d838f', '93958d': 'dfe3ea', '292929': '23252d', '141414': '15161b'})
    monsters.beast(m, neck='Neck1')
    m.write(OUT)


@character
def fox():
    m = qu('fox', 'fox', 23, budget=None, centre='z')
    m.map({'a5673c': 'e8762c', '4f4f4f': '3a2c2a', '93958d': 'fff4e6', '292929': '1d1a1c'})
    monsters.beast(m, neck='Neck1')
    m.write(OUT)


@character
def black_cat():
    m = qu('black_cat', 'cat', 24, budget=None, centre='z')
    for p in m.pieces:
        h = to_hsv(p.rgb)
        p.rgb = np.where(((h[:, 1] < 0.12) & (h[:, 2] > 0.35))[:, None], hexrgb('26242e') * (0.75 + 0.55 * h[:, 2:3]), p.rgb)
    # the eyes: dark patches on the front of the head
    hd = m.at('Head')
    front = m.box()[1][2]
    m.split('.', lambda q, p: (q[:, 1] < 0.12) & (q[:, 2] < 0.25) & (p[:, 2] > front - 9) & (np.abs(p[:, 0]) > 1.6), 'eyes', flags=GLOW, colour='ffd21f')
    lo, hi = m.box('^eyes$') if m.get('^eyes$') else (hd, hd)
    trunk = np.concatenate([p.pos[p.joints[:, 0] == 'Body'] for p in m.pieces])
    lo, hi = trunk.min(0), trunk.max(0)
    m.add(brick(((lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, hi[2] - 1.2), (hi[0] - lo[0] + 0.9, hi[1] - lo[1] + 0.9, 1.5), 'd8263a', 0.1), 'Body')
    m.add(ball(((lo[0] + hi[0]) / 2, lo[1] - 0.7, hi[2] - 0.8), 1.3, 'ffcf3f', 9), 'Body')
    monsters.beast(m, idle='^Idle$', run='^Run$', jump='^Jump_Loop$', attack='^Headbutt$', hit=None, rspeed=4.6)
    m.write(OUT)


@character
def unicorn():
    m = qu('unicorn', 'deer', 38, budget=None, centre='z', bright=1.0)
    for p in m.pieces:
        h = to_hsv(p.rgb)
        v = h[:, 2:3]
        p.rgb = np.where(v > 0.25, hexrgb('fbf7ff') * np.clip(0.86 + 0.16 * v, 0, 1), np.where((p.pos[:, 1] < 4)[:, None], hexrgb('f2b83c'), hexrgb('3a2a4a')))
        p.rgb = np.where((p.pos[:, 1] < 2.6)[:, None], hexrgb('f2b83c'), p.rgb)
    hd = m.at('Head')
    top = m.box()[1][1]
    m.add(tw(hd, top), 'Head')
    every = np.concatenate([p.pos for p in m.pieces])
    joints = np.concatenate([p.joints[:, 0] for p in m.pieces])
    hues = ('ff6fb5', 'ffa14f', 'ffe05a', '6fe08a', '5ab8ff', 'b07cff')
    withers = m.at('Torso2')[2]
    zs = np.linspace(hd[2] + 0.6, withers + 0.5, 11)
    for i, z in enumerate(zs):
        near = np.nonzero((np.abs(every[:, 2] - z) < 1.6) & (np.abs(every[:, 0]) < 1.8))[0]
        v = near[np.argmax(every[near, 1])]
        q = HERE([0, every[v, 1] - (3.4 if i == 0 else 0.6), z])
        d = -1 if i % 2 else 1
        lock = tube([(q[0], q[1] + 0.2, q[2] + 0.6), (q[0] + d * 0.5, q[1] + 2.4, q[2] - 0.6), (q[0] + d * 2.5, q[1] + 1.6, q[2] - 1.8), (q[0] + d * 3.4, q[1] - 2.0, q[2] - 2.4), (q[0] + d * 3.1, q[1] - 5.6, q[2] - 2.0)], [1.0, 1.7, 1.75, 1.4, 0.1], hues[i % 6], 7)
        m.add(lock, joints[v])
    t = m.at('Tail1')
    m.bone('tail', 'Tail1', tuple(t), 1.6, lambda k: [('z', 14 * sin(360 * k)), ('x', 5 * cos(360 * k))])
    for i, c in enumerate(hues):
        a = 60 * i
        o = HERE([sin(a) * 1.0, 0, cos(a) * 0.8])
        m.add(tube([t + o * 0.6, t + o * 1.6 + HERE([0, 0.6, -3.2]), t + o * 2.0 + HERE([0, -4, -5.4]), t + o * 1.4 + HERE([0, -9.5, -5.0]), t + HERE([0, -13, -6.2])], [0.8, 1.15, 1.25, 0.95, 0.05], c, 6), 'tail')
    arcs = join(*[tube([(cos(a) * (13 + i), 8 + sin(a) * (13 + i), -8) for a in range(0, 181, 12)], 0.52, c, 6) for i, c in enumerate(reversed(hues))])
    m.add(arcs, 'Body' if 'Body' in m.rest else m.order[0], when=(-1, -1, 1), flags=GLOW | SEE, alpha=200)
    monsters.beast(m, idle='^Idle$', attack='^Attack_Headbutt$', neck='Neck1')
    m.write(OUT)


def tw(hd, top):
    """The horn, with a groove winding up it."""
    c = HERE([hd[0], top - 5.2, hd[2] + 2.2])
    horn_ = fade(cone(c, 1.35, 11, 'ffd36a', 10), 'f0a92e', 'fff1b8')
    groove = tube([c + HERE([sin(a) * 1.35 * (1 - a / 1700), a / 1440 * 10, cos(a) * 1.35 * (1 - a / 1700)]) for a in range(0, 1300, 40)], 0.2, 'd98a1e', 5)
    return rot(join(horn_, groove), 'x', 24, c)


@character
def trex():
    m = qu('trex', 'trex', 29, bind='^TRex_Idle$', budget=None, centre='z')
    m.map({'454b42': '5c9a3f', 'ba945f': 'f0cf86', '873c43': 'd8455a', '868264': 'fff4d8', '0e0e0e': '15130f'})
    monsters.beast(m, walk='^TRex_Walk$', run='^TRex_Run$', idle='^TRex_Idle$', jump='^TRex_Jump$', attack='^TRex_Attack$', hit=None)
    m.write(OUT)


# ---------------------------------------------------------------- bodies built on KayKit's skeleton (32 high; joints as in the T-pose)

L = {'hips': (0, 5.9), 'spine': (0, 8.7), 'chest': (0, 14.2), 'arm': (3.1, 16.2), 'fore': (6.6, 16.2), 'hand': (11.6, 16.2), 'head': (0, 18.2), 'thigh': (2.5, 7.6), 'shin': (2.5, 4.3), 'foot': (2.5, 2.1)}
SIDES = ((1, 'l'), (-1, 'r'))


def plush(m, fur, belly, paw, limb=2.6, body=(6.4, 6.6, 5.4)):
    m.add(ball((0, 10.8, 0), body, fur, 18), 'spine')
    m.add(ball((0, 10.4, 1.5), (body[0] * 0.72, body[1] * 0.76, body[2] * 0.86), belly, 16), 'spine')
    for s, n in SIDES:
        m.add(ball((s * 6.0, 15.2, 0), (3.6, limb, limb), fur, 12), f'upperarm.{n}')
        m.add(ball((s * 9.6, 15.2, 0), (3.6, limb * 0.98, limb * 0.98), fur, 12), f'lowerarm.{n}')
        m.add(ball((s * 12.0, 15.0, 0.2), (2.5, limb * 1.05, limb * 1.05), paw, 12), f'hand.{n}')
        m.add(ball((s * 2.9, 5.8, 0), (limb * 1.12, 3.2, limb * 1.12), fur, 12), f'upperleg.{n}')
        m.add(ball((s * 2.9, 3.4, 0.1), (limb, 2.4, limb), fur, 12), f'lowerleg.{n}')
        m.add(ball((s * 2.9, 1.9, 1.0), (2.6, 1.9, 3.6), paw, 12), f'foot.{n}')


def cute_eyes(m, y, x, z, r=1.05, colour='1b1620', bone='head'):
    for s in (-1, 1):
        m.add(ball((s * x, y, z), (r, r * 1.15, r * 0.6), colour, 12), bone)
        m.add(ball((s * x + r * 0.32, y + r * 0.45, z + r * 0.5), r * 0.32, 'ffffff', 7), bone, flags=GLOW)


@character
def teddy():
    m = plain('teddy')
    fur, light = 'b5763f', 'e8c08a'
    plush(m, fur, light, '9a602f')
    m.add(ball((0, 24.2, 0), (8.6, 7.8, 7.6), fur, 20), 'head')
    m.add(both(ball((6.6, 30.6, -0.4), (3.2, 3.2, 1.8), fur, 14)), 'head')
    m.add(both(ball((6.6, 30.5, 0.7), (2.0, 2.0, 1.1), light, 12)), 'head')
    m.add(ball((0, 22.2, 6.0), (4.0, 3.1, 2.9), light, 16), 'head')
    m.add(ball((0, 23.6, 8.6), (1.5, 1.05, 0.8), '2b1a14', 12), 'head')
    m.add(tube([(-1.5, 21.2, 8.45), (-0.7, 20.6, 8.7), (0, 21.2, 8.95), (0.7, 20.6, 8.7), (1.5, 21.2, 8.45)], 0.24, '2b1a14', 5), 'head')
    cute_eyes(m, 25.6, 3.5, 6.85)
    bow = join(both(move(slab([(0.4, 0), (4.2, 2.4), (4.6, 0), (4.2, -2.4)], 1.6, 'd8263a', 0.3), 0, 16.6, 5.6)), ball((0, 16.6, 6.0), (1.2, 1.3, 1.0), 'a81628', 10))
    m.add(bow, 'chest')
    m.add(move(heart(2.2, 'd8263a', 0.7), 0, 10.8, 6.35), 'spine')
    m.bone('love', 'root', (0, 16, 0), 4, lambda k: [('y', 360 * k), (0, 1.4 * sin(720 * k), 0)])
    for i in range(5):
        m.add(rot(move(heart(1.9, 'ff5f8f', 0.7), 0, 16 + 5 * sin(140 * i), 14), 'y', 72 * i), 'love', when=(-1, -1, 1), flags=GLOW)
    done(m, idle='^Idle$', **FIST)


@character
def bunny():
    m = plain('bunny')
    fur, light = 'f6f0ec', 'ffd3de'
    plush(m, fur, 'ffffff', 'ece2dd', body=(6.0, 6.4, 5.2))
    m.add(ball((0, 23.8, 0), (8.2, 7.4, 7.3), fur, 20), 'head')
    for s in (-1, 1):
        n = f'ear{s}'
        at = (s * 3.4, 29.6, -0.6)
        m.bone(n, 'head', at, 2.1, lambda k, s=s: [('z', -s * (6 + 5 * sin(360 * k))), ('x', -6 + 5 * cos(360 * k))])
        ear = ball((s * 3.6, 35.6, -0.6), (2.3, 7.4, 1.4), fur, 14)
        m.add(ear, n)
        m.add(ball((s * 3.6, 35.4, 0.2), (1.35, 5.7, 0.9), light, 12), n)
    m.add(both(ball((1.5, 21.6, 6.4), (1.9, 1.6, 1.4), 'ffffff', 12)), 'head')
    m.add(ball((0, 23.2, 7.4), (0.95, 0.7, 0.6), 'ff7f9f', 10), 'head')
    m.add(brick((0, 19.9, 6.7), (1.7, 1.7, 0.6), 'ffffff', 0.2), 'head')
    m.add(both(ball((5.2, 21.8, 5.3), (1.5, 0.9, 0.6), 'ffb3c6', 10)), 'head')
    cute_eyes(m, 25.0, 3.5, 6.6, 1.15)
    m.add(ball((0, 7.6, -5.4), 2.7, 'ffffff', 12), 'hips')
    x, y, z = m.at('handslot.r')
    m.add(move(rot(join(lathe((0, 0, 0), [(0.1, -7.5), (1.0, -4), (1.9, 1.4), (1.6, 3.2), (0.3, 4.0)], 'ff8a24', 10), *[flame((dx, 3.6, dz), 0.75, 4.5, ('3f9f3a', '7ed957'), 6, dx * 0.4) for dx, dz in ((0, 0), (0.8, 0.3), (-0.8, -0.2))]), 'x', -90), x, y, z + 3), 'handslot.r')
    done(m, idle='^Idle$', attack='^1H_Melee_Attack_Chop$')


@character
def panda():
    m = plain('panda')
    w, b = 'f7f6f2', '24222a'
    plush(m, w, 'ffffff', b, body=(6.9, 6.8, 5.8))
    m.map({w: b}, tol=0.02)
    for p in m.pieces[:2]:
        p.rgb[:] = hexrgb(w)
    m.add(ball((0, 14.9, -0.1), (6.6, 2.7, 5.5), b, 24), 'chest')
    m.add(ball((0, 24.2, 0), (9.0, 7.8, 7.6), w, 20), 'head')
    m.add(both(ball((6.9, 30.4, -0.6), (3.0, 3.0, 1.9), b, 14)), 'head')
    m.add(both(rot(ball((3.7, 24.8, 5.9), (2.2, 2.9, 1.5), b, 14), 'z', -22, (3.7, 24.8, 0))), 'head')
    m.add(ball((0, 21.6, 6.1), (3.3, 2.5, 2.2), 'ffffff', 14), 'head')
    m.add(ball((0, 22.9, 8.0), (1.35, 0.9, 0.7), b, 12), 'head')
    for s in (-1, 1):
        m.add(ball((s * 3.5, 25.2, 7.2), (0.95, 1.05, 0.5), '5a4636', 10), 'head')
        m.add(ball((s * 3.5 + 0.35, 25.7, 7.6), 0.38, 'ffffff', 7), 'head', flags=GLOW)
    x, y, z = m.at('handslot.r')
    m.add(join(*[lathe_z((x, y, z - 6 + 4 * i), 0.95, 3.7, '7fbf4a' if i % 2 else '93d158', 9) for i in range(5)], *[move(rot(slab([(0, -0.5), (2.6, -0.9), (4.6, 0.4), (2.4, 0.9), (0, 0.5)], 0.25, '5fa836'), 'y', a), x, y + 0.6, z + zz) for a, zz in ((-40, 9.5), (200, 6), (-70, 13.6), (240, 13))]), 'handslot.r')
    done(m, idle='^Idle$', **FIST)


@character
def penguin():
    m = plain('penguin')
    b, w, o = '26303f', 'fbfbf7', 'ff9d2b'
    m.add(ball((0, 11.6, 0), (7.6, 9.4, 6.8), b, 28), 'spine')
    m.add(ball((0, 10.9, 1.9), (6.0, 7.9, 5.9), w, 28), 'spine')
    m.add(ball((0, 24.0, 0), (7.6, 7.2, 7.0), b, 26), 'head')
    m.add(both(ball((2.7, 23.6, 2.8), (3.6, 4.4, 4.9), w, 22)), 'head')
    cute_eyes(m, 24.6, 3.0, 7.0, 1.1)
    m.add(both(ball((5.0, 21.6, 5.0), (1.4, 0.8, 0.8), 'ffb7b0', 9)), 'head')
    m.add(move(scale(rot(lathe((0, 0, 0), [(2.1, 0), (1.5, 1.6), (0.1, 3.8)], o, 12), 'x', 90), (1.1, 0.62, 1)), 0, 22.4, 6.6), 'head')
    for s, n in SIDES:
        m.add(ball((s * 8.4, 15.4, 0), (5.6, 1.15, 2.9), b, 14), f'upperarm.{n}')
        m.add(join(*[ball((s * 2.9 + dx, 0.9, 2.3 + dz), (1.25, 0.9, 3.0), o, 9) for dx, dz in ((0, 0.7), (1.5, 0), (-1.5, 0))]), f'foot.{n}')
        m.add(ball((s * 2.9, 3.2, 0), (1.5, 2.6, 1.5), o, 9), f'lowerleg.{n}')
    m.add(both(move(slab([(0.3, 0), (3.2, 1.7), (3.5, 0), (3.2, -1.7)], 1.2, 'e23b4e', 0.3), 0, 17.4, 6.4)), 'chest')
    m.add(ball((0, 17.4, 6.7), 0.95, 'b5243a', 9), 'chest')
    m.add(ball((0, 5.4, -6.0), (2.2, 1.0, 2.6), b, 10), 'hips')
    hat = join(lathe((0, 30.0, 0), [(3.6, 0), (0.1, 8.6)], 'ff5fa2', 14), ball((0, 38.8, 0), 1.3, 'ffe05a', 9), *[ring((0, 31.6 + 2.4 * i, 0), 2.95 - 1.0 * i, 0.32, 'ffe05a', 14) for i in range(3)])
    m.add(rot(hat, 'z', -10, (0, 30, 0)), 'head', when=(-1, -1, 1))
    done(m, idle='^Idle$', **FIST)


@character
def snowman():
    m = plain('snowman')
    s0, s1 = 'fbfdff', 'e4eefb'
    m.add(fade(ball((0, 6.6, 0), (8.0, 6.6, 8.0), s0, 20), 'd5e4f7', s0), 'hips')
    m.add(ball((0, 14.8, 0), (6.4, 5.8, 6.2), s0, 18), 'chest')
    m.add(ball((0, 24.0, 0), (6.6, 6.2, 6.4), s0, 18), 'head')
    cute_eyes(m, 25.6, 2.5, 5.7, 0.95, '17181d')
    m.add(move(rot(lathe((0, 0, 0), [(1.15, 0), (0.75, 3), (0.08, 6.4)], 'ff8a24', 9), 'x', 84), 0, 23.8, 5.9), 'head')
    m.add(join(*[ball((x, 21.5 + abs(x) ** 1.6 * 0.16, 5.75 - abs(x) * 0.22), 0.48, '17181d', 7) for x in (-2.6, -1.35, 0, 1.35, 2.6)]), 'head')
    m.add(join(*[ball((0, y, z), 0.72, '17181d', 8) for y, z in ((17.4, 5.7), (14.8, 6.2), (12.2, 5.7))]), 'chest')
    hat = join(lathe((0, 28.6, 0), [(6.6, 0), (6.6, 0.8)], '22242d', 22), lathe((0, 29.2, 0), [(4.4, 0), (4.7, 7.2)], '22242d', 20), lathe((0, 29.3, 0), [(4.55, 0), (4.6, 1.7)], 'd8263a', 20, cap=False))
    m.add(rot(hat, 'z', -7, (0, 28, 0)), 'head')
    m.add(ring((0, 19.4, 0), 4.9, 1.35, 'd8263a', 18), 'chest')
    m.bone('scarf', 'chest', (3.2, 19.2, 4.2), 1.5, lambda k: [('x', -5 + 8 * sin(360 * k)), ('z', 6 * cos(360 * k))])
    m.add(tube([(3.2, 19.2, 4.4), (3.9, 15.6, 6.4), (4.2, 11.6, 7.2)], [1.4, 1.6, 1.5], 'd8263a', 8, flat=0.45), 'scarf')
    for s, n in SIDES:
        m.add(tube([(s * 4.6, 15.6, 0), (s * 7.4, 16.6, 0.2)], [0.7, 0.62], '6b4a30', 7), f'upperarm.{n}')
        m.add(join(tube([(s * 7.0, 16.4, 0.2), (s * 11.4, 16.2, 0), (s * 14.6, 17.6, 0)], [0.62, 0.55, 0.2], '6b4a30', 7), tube([(s * 11.2, 16.2, 0), (s * 14.4, 15.0, 1.2)], [0.45, 0.15], '6b4a30', 6), tube([(s * 11.6, 16.3, 0), (s * 13.4, 18.8, -1.0)], [0.42, 0.12], '6b4a30', 6)), f'lowerarm.{n}')
        m.add(ball((s * 3.2, 1.7, 1.6), (2.9, 1.9, 3.6), s1, 12), f'foot.{n}')
    orbiters(m, 'bfe6ff', 'orb', y=18, r=13, n=7, size=0.8, period=4)
    done(m, idle='^Idle$', **FIST)


@character
def diver():
    m = qu('diver', 'astronaut', 32, keep='Finn', centre='^Hips$')
    m.cut_bones('^(Head|Neck)')
    m.map({'a19da9': 'c98f4e', '323232': '5b3d28', '4c7c26': 'd8b04a', '5a5a5a': '8a6a3c', '202124': '3d2a1e', '1f1f1f': '3d2a1e', '575757': '7a5a34'}, tol=0.03)
    t = m.box('.')[1][1]
    c = HERE([float(m.at('Head')[0]), t + 4.2, float(m.at('Head')[2]) + 0.6])
    brass, dark = 'e0a040', '9a6420'
    window = lambda r: join(lathe((0, 0, 0), [(r * 1.3, -1.2), (r * 1.3, 0.5), (r * 0.95, 0.9)], dark, 18), move(lathe((0, 0, 0), [(r * 0.98, 0), (r * 0.98, 0.7), (r * 0.5, 1.2), (0.05, 1.3)], '7fe0ff', 18), 0, 0, 0), *[ball((sin(a) * r * 1.13, 0.75, cos(a) * r * 1.13), 0.36, brass, 6) for a in range(0, 360, 60)], brick((0, 1.4, 0), (r * 2, 0.4, 0.5), dark, 0.2), brick((0, 1.4, 0), (0.5, 0.4, r * 2), dark, 0.2))
    m.add(join(ball(c, (8.4, 8.0, 8.2), brass, 22), ring((c[0], t - 1.4, c[2] - 0.3), 6.6, 1.3, dark, 22), move(rot(window(4.3), 'x', 90), c[0], c[1] + 0.2, c[2] + 7.3), *[move(rot(window(2.5), 'z', -90 * s), c[0] + s * 7.6, c[1] + 0.6, c[2]) for s in (-1, 1)], move(window(2.0), c[0], c[1] + 7.3, c[2])), 'Head')
    b = m.at('Torso')
    m.add(join(both_at(move(lathe((0, 0, 0), [(1.2, -6), (2.6, -5), (2.6, 4.2), (1.3, 5.6), (0.8, 6.6)], 'd8433a', 14), b[0] + 2.9, b[1] + 0.6, b[2] - 6.6), b[0]), tube([(b[0], b[1] + 6.4, b[2] - 6.8), (b[0], b[1] + 9.5, b[2] - 9.0), (c[0], c[1] - 2, c[2] - 9.6), (c[0], c[1], c[2] - 7.6)], 0.75, '3d2a1e', 7)), 'Torso')
    m.add(join(brick((b[0], b[1] - 1.4, b[2] + 6.0), (6.4, 4.4, 1.4), 'a7adb8', 0.2)), 'Torso')
    orbiters(m, '9fe8ff', 'orb', y=17, r=13.5, n=8, size=1.1, period=3.4)
    monsters.big(m)
    m.write(OUT)


def golem(name, height, chunk, head, fist=1.25, arms=1.0):
    """Big rock bodies: chunk(bone, centre, size) puts one together."""
    m = plain(name, height)
    k = height / 32
    P = lambda *v: tuple(np.array(v, dtype=float) * k)
    chunk(m, 'chest', P(0, 15.0, 0), P(8.4, 6.0, 5.6), 1)
    chunk(m, 'spine', P(0, 9.4, 0), P(5.2, 3.4, 4.0), 2)
    chunk(m, 'hips', P(0, 6.4, 0), P(5.0, 2.6, 3.9), 3)
    for i, (s, n) in enumerate(SIDES):
        chunk(m, f'upperarm.{n}', P(s * 8.6, 17.4, 0), P(3.9, 3.7, 3.9), 4 + i)
        chunk(m, f'lowerarm.{n}', P(s * 12.4, 16.2, 0), P(3.4 * arms, 2.9, 2.9), 6 + i)
        chunk(m, f'hand.{n}', P(s * 16.4, 15.8, 0.3), P(3.0 * fist, 2.9 * fist, 2.9 * fist), 8 + i)
        chunk(m, f'upperleg.{n}', P(s * 3.5, 5.6, 0), P(2.5, 2.4, 2.6), 10 + i)
        chunk(m, f'lowerleg.{n}', P(s * 3.6, 3.4, 0.1), P(2.7, 2.2, 2.7), 12 + i)
        chunk(m, f'foot.{n}', P(s * 3.7, 1.5, 1.0), P(3.0, 1.5, 3.9), 14 + i)
    head(m, k)
    # wide shoulders: the arms hang a little out from the body
    return m


def out_arms(deg):
    def fn(k, p):
        for s, n in SIDES:
            p.turn(f'upperarm.{n}', 'z', s * deg)
    return fn


def heavy(m, **kw):
    """KayKit's clips with the arms held away from a wide body."""
    kaykit.clips(m, **kw)
    m.clips = [(c[0], m.edit(c[1], out_arms(20)) if c[0] not in ('swim', 'glide', 'sleep') else c[1], *c[2:]) for c in m.clips]
    m.write(OUT)


@character
def iron_giant():
    iron, dark, rust = 'b3bac4', '6c7582', 'b98a5e'

    def chunk(m, bone, c, r, seed):
        size = np.array(r) * 2
        if 'arm' in bone:
            m.add(move(rot(lathe((0, 0, 0), [(r[1] * 0.9, -r[0]), (r[1] * 1.05, -r[0] * 0.72), (r[1] * 1.05, r[0] * 0.72), (r[1] * 0.9, r[0])], iron, 12), 'z', 90), *c), bone)
            m.add(move(rot(join(*[ring((0, y, 0), r[1] * 1.04, r[1] * 0.12, dark, 14) for y in (-r[0] * 0.6, r[0] * 0.6)]), 'z', 90), *c), bone)
        else:
            m.add(move(brick((0, 0, 0), size, iron if 'spine' not in bone else dark, 0.2), *c), bone)
        if bone in ('chest', 'hips'):
            rv = [(sx * r[0] * 0.72, sy * r[1] * 0.68, r[2] * 1.0) for sx in (-1, 1) for sy in (-1, 1)]
            m.add(move(join(*[ball(q, r[0] * 0.085, dark, 7) for q in rv]), *c), bone)

    def head(m, k):
        m.add(join(brick((0, 24.2 * k, 0.6 * k), (9.4 * k, 9.6 * k, 8.8 * k), iron, 0.2), brick((0, 27.4 * k, 1.2 * k), (10.2 * k, 1.7 * k, 9.0 * k), dark, 0.2), brick((0, 22.8 * k, 5.6 * k), (2.3 * k, 4.4 * k, 2.4 * k), rust, 0.25), both(lathe_z((5.0 * k, 24 * k, 0), 0.1, 0.1, dark))), 'head')
        for s in (-1, 1):
            m.add(brick((s * 2.5 * k, 25.0 * k, 4.95 * k), (2.0 * k, 1.35 * k, 0.6 * k), 'ff4a3a', 0.2), 'head', flags=GLOW)
        c = (0, 15.6 * k, 5.5 * k)
        m.add(lathe_z(c, 2.6 * k, 0.8 * k, dark, 18), 'chest')
        m.add(lathe_z((c[0], c[1], c[2] + 0.35 * k), 1.8 * k, 0.8 * k, '6fe6ff', 16), 'chest', flags=GLOW)
        vine = resample([(6.5 * k, 20.6 * k, 4 * k), (4.0 * k, 17.6 * k, 5.9 * k), (5.4 * k, 13.4 * k, 5.9 * k), (3.0 * k, 10.4 * k, 5.3 * k)], 14)
        m.add(join(tube(vine, 0.35 * k, '4f8a35', 6), *[ball(vine[i] + HERE([0.6 * k * (-1) ** i, 0, 0.3 * k]), (0.95 * k, 0.55 * k, 0.4 * k), '6fb548', 7) for i in range(1, 14, 2)], ball(vine[6] + HERE([0, 0, 0.8 * k]), 0.8 * k, 'e2433f', 8)), 'chest')
    heavy(golem('iron_giant', 44, chunk, head), idle='^Idle$', **FIST)


@character
def lava_golem():
    def chunk(m, bone, c, r, seed):
        m.add(ball(c, np.array(r) * 0.9, 'ff7a14', 10, smooth=False), bone, flags=GLOW)
        rng = np.random.default_rng(seed)
        d = fib(9 if bone != 'chest' else 15)
        for i, v in enumerate(d):
            at = np.array(c) + v * np.array(r) * 0.74
            m.add(rock(at, np.array(r) * (0.5 if bone != 'chest' else 0.4) * rng.uniform(0.85, 1.1), ('3a2f35', '4a3a3e', '2d252b')[i % 3], seed * 31 + i, 6, 0.18), bone)

    def head(m, k):
        chunk(m, 'head', (0, 24 * k, 0.4 * k), (5.2 * k, 5.0 * k, 5.0 * k), 21)
        m.add(brick((0, 26.6 * k, 4.6 * k), (9.4 * k, 1.9 * k, 2.6 * k), '2d252b', 0.25), 'head')
        for s in (-1, 1):
            m.add(rot(ball((s * 2.3 * k, 24.8 * k, 5.6 * k), (1.45 * k, 0.85 * k, 0.8 * k), 'fff0a0', 10), 'z', s * 16, (s * 2.3 * k, 24.8 * k, 0)), 'head', flags=GLOW)
        m.add(move(slab(zig(3.0 * k, 0.9 * k, -0.5 * k), 1.2 * k, 'ffd23a'), 0, 21.4 * k, 5.4 * k), 'head', flags=GLOW)
        for i, (x, z, r, hh) in enumerate(((0, 0, 2.6, 9), (2.8, -0.6, 1.9, 6.6), (-2.8, -0.6, 1.9, 6.6))):
            at = (x * k, 28 * k, z * k)
            m.bone(f'fire{i}', 'head', at, 0.5 + 0.08 * i, lambda q, i=i: [('z', 9 * sin(360 * q + 90 * i)), ('x', 7 * cos(360 * q))])
            m.add(flame(at, r * k, hh * k), f'fire{i}', when=(-1, -1, 1), flags=GLOW)
    heavy(golem('lava_golem', 42, chunk, head), idle='^Idle$', **FIST)


def fib(n):
    i = np.arange(n) + 0.5
    y = 1 - 2 * i / n
    a = math.pi * (1 + 5 ** 0.5) * i
    r = np.sqrt(1 - y * y)
    return np.stack([np.cos(a) * r, y, np.sin(a) * r], 1)


@character
def crystal_golem():
    def chunk(m, bone, c, r, seed):
        rng = np.random.default_rng(seed)
        m.add(rock(c, np.array(r) * 1.02, '5b5a78', seed, 9, 0.14), bone)
        n = {'chest': 9, 'hand.l': 4, 'hand.r': 4, 'upperarm.l': 5, 'upperarm.r': 5}.get(bone, 2)
        for i in range(n):
            v = np.array([rng.uniform(-1, 1), rng.uniform(0.15 if bone == 'chest' else -0.2, 1), rng.uniform(-1, 0.55 if bone == 'chest' else 1)])
            v /= np.linalg.norm(v)
            s = crystal((0, 0, 0), rng.uniform(0.9, 1.7) * r[1] * 0.26, rng.uniform(1.0, 1.7) * r[1] * 0.95, ('9b5cff', '5cc8ff', 'ff6fd0')[(seed + i) % 3], 'ffffff', 6)
            ax = np.degrees(np.arctan2(np.hypot(v[0], v[2]), v[1]))
            s = rot(rot(s, 'x', ax), 'y', np.degrees(np.arctan2(v[0], v[2])))
            m.add(move(s, *(np.array(c) + v * np.array(r) * 0.72)), bone, flags=0)

    def head(m, k):
        m.add(rock((0, 24 * k, 0.4 * k), (5.0 * k, 4.9 * k, 4.8 * k), '5b5a78', 21, 9, 0.12), 'head')
        for s in (-1, 1):
            m.add(rot(ball((s * 2.1 * k, 24.6 * k, 4.75 * k), (1.35 * k, 0.8 * k, 0.8 * k), '8ff4ff', 10), 'z', s * 14, (s * 2.1 * k, 24.6 * k, 0)), 'head', flags=GLOW)
        for i, (x, z, r, hh, a) in enumerate(((0, -0.5, 1.5, 8.5, 0), (2.5, -0.6, 1.25, 6.6, -20), (-2.5, -0.6, 1.25, 6.6, 20), (1.2, -2.6, 1.1, 5.6, -8), (-1.3, -2.6, 1.1, 5.2, 10))):
            m.add(move(rot(crystal((0, 0, 0), r * k, hh * k, ('9b5cff', '5cc8ff', 'ff6fd0')[i % 3]), 'z', a), x * k, 27.6 * k, z * k), 'head')
    m = golem('crystal_golem', 42, chunk, head)
    orbiters(m, 'b98cff', 'shard', y=22, r=20, n=7, period=5, size=1.7)
    heavy(m, idle='^Idle$', **FIST)


# ---------------------------------------------------------------- bodies with a skeleton of their own

def hop(k, height):
    """One hop: squash, up, down. Gives (y, stretch)."""
    if k < 0.18:
        q = k / 0.18
        return 0, 1 - 0.24 * math.sin(q * math.pi / 2)
    if k < 0.8:
        q = (k - 0.18) / 0.62
        return height * 4 * q * (1 - q), 1 + 0.2 * math.cos(q * math.pi) ** 2 * (1 if q < 0.5 else 0.6)
    q = (k - 0.8) / 0.2
    return 0, 1 - 0.26 * math.sin(math.pi * q) * (1 - q * 0.4)


def bouncer(m, body='body', height=9, secs=0.62):
    def pose(y, s, tilt=0):
        w = s ** -0.5
        return lambda p: (p.size(body, w, s, w), p.turn(body, 'x', tilt), p.move(0, y, 0))

    def jumps(h):
        def fn(k, p):
            y, s = hop(k, h)
            pose(y, s, 10 * math.sin(2 * math.pi * k))(p)
        return fn
    m.head = None
    m.act('idle', 2.0, lambda k, p: pose(0, 1 + 0.05 * sin(360 * k))(p), fps=12)
    m.act('walk', secs, jumps(height * 0.7), fps=24)
    m.act('run', secs * 0.82, jumps(height), fps=28)
    m.act('jump', 0.4, lambda k, p: pose(0, 0.78 + 0.5 * min(1, k * 2.2) - 0.1 * k)(p), loop=False, fps=24)
    m.act('fall', 0.8, lambda k, p: pose(0, 1.16 + 0.04 * sin(360 * k))(p), fps=12)
    m.act('sneak', 1.8, lambda k, p: pose(0, 0.72 + 0.03 * sin(360 * k))(p), fps=10)
    m.act('sneakwalk', 0.8, lambda k, p: (pose(0, 0.72 + 0.1 * sin(360 * k), 8 * cos(360 * k))(p)), fps=16)
    m.act('attack', 0.45, lambda k, p: (pose(0, 1 + 0.25 * sin(180 * k) - 0.2 * sin(360 * k), 34 * sin(180 * k))(p), p.move(0, 0, 5 * sin(180 * k))), loop=False, fps=24)
    m.act('hit', 0.35, lambda k, p: pose(0, 1 - 0.3 * sin(180 * k), -14 * sin(180 * k))(p), loop=False, fps=24)
    m.act('sleep', 3.0, lambda k, p: pose(0, 0.62 + 0.04 * sin(360 * k))(p), fps=8)
    m.act('swim', 1.2, lambda k, p: (pose(2, 1 + 0.12 * sin(360 * k), 20)(p)), fps=14)
    m.act('glide', 1.2, lambda k, p: (pose(3, 0.86 + 0.05 * sin(360 * k), 24)(p)), fps=14)
    return m


def jelly(r, h, colour, n=26):
    prof = [(0.02, 0.0), (0.86, 0.0), (0.97, 0.05), (1.0, 0.16), (0.985, 0.34), (0.93, 0.54), (0.81, 0.73), (0.62, 0.88), (0.36, 0.97), (0.02, 1.0)]
    s = lathe((0, 0, 0), [(a * r, b * h) for a, b in prof], colour, n, cap=False)
    return smooth(s)


def smooth(s, near=0.02):
    """Rounds off a faceted shape by sharing normals between corners that touch."""
    key = np.round(s[0] / near).astype(int)
    _, inv = np.unique(key, axis=0, return_inverse=True)
    inv = inv.reshape(-1)
    n = np.zeros((inv.max() + 1, 3))
    np.add.at(n, inv, s[1])
    n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)
    return s[0], n[inv], s[2]


def on(r, h, x, y):
    """The front of a jelly at x, y."""
    t = y / h
    rr = r * float(np.interp(t, [0, 0.05, 0.16, 0.34, 0.54, 0.73, 0.88, 0.97, 1], [0.9, 0.97, 1, 0.985, 0.93, 0.81, 0.62, 0.36, 0.02]))
    return math.sqrt(max(0.01, rr * rr - x * x))


@character
def slime():
    m = Model('slime', 20).make({'root': (None, (0, 0, 0)), 'body': ('root', (0, 0, 0)), 'core': ('body', (0, 7.5, 0))})
    r, h = 11.5, 18.5
    m.add(fade(jelly(r, h, '5fd23f'), '3aa628', '9cf070'), 'body', flags=SEE, alpha=175)
    m.add(fade(smooth(jelly(r * 0.66, h * 0.62, '3f9e2c')), '2c7d22', '4fbf38'), 'body')
    m.add(join(ball((-5.4, 14.6, 5.4), (2.0, 1.0, 0.8), 'ffffff', 10), ball((-7.6, 11.6, 6.0), (0.8, 0.8, 0.5), 'ffffff', 8)), 'body', flags=GLOW | SEE, alpha=200)
    m.add(join(*[ball((x, y, z), q, 'c4ff9e', 8) for x, y, z, q in ((5, 5, -4, 0.8), (-6, 7, -3, 0.6), (3, 13.5, 2, 0.6), (7, 8.5, 2, 0.5))]), 'body', flags=GLOW | SEE, alpha=150)
    at = lambda x, y, d=0.25: (x, y, on(r, h, x, y) + d)
    ink = '14260f'
    look = []
    look.append(join(both(ball(at(4.0, 9.4), (1.5, 2.1, 0.6), ink, 14)), tube([at(-2.0, 6.6), at(-1.0, 5.6), at(0, 5.3), at(1.0, 5.6), at(2.0, 6.6)], 0.38, ink, 6)))
    look.append(join(both(ball(at(4.0, 9.0), (1.5, 1.7, 0.6), ink, 14)), both(tube([at(1.8, 10.7, 0.5), at(6.0, 12.6, 0.4)], [0.65, 0.5], ink, 6)), tube([at(-2.0, 5.0), at(-1.0, 6.0), at(0, 6.3), at(1.0, 6.0), at(2.0, 5.0)], 0.38, ink, 6)))
    look.append(join(both(tube([at(2.4, 9.4), at(4.0, 8.6), at(5.6, 9.4)], 0.42, ink, 6)), ball(at(0, 5.8), (0.9, 1.1, 0.5), ink, 10)))
    for i, s in enumerate(look):
        m.add(s, 'body', when=(-1, i, -1))
        if i < 2:
            m.add(both(ball((3.4, 10.4 - i * 0.6, on(r, h, 3.4, 10.4) + 0.75), 0.5, 'ffffff', 8)), 'body', when=(-1, i, -1), flags=GLOW)
    m.add(both(ball(at(6.6, 7.0, 0.1), (1.4, 0.8, 0.4), 'ff9f9f', 10)), 'body', flags=SEE, alpha=190)
    bouncer(m).write(OUT)


@character
def magma_cube():
    m = Model('magma_cube', 21).make({'root': (None, (0, 0, 0)), 'body': ('root', (0, 0, 0))})
    m.add(brick((0, 9.5, 0), (17.6, 17.4, 17.6), 'ff7a14', 0.1), 'body', flags=GLOW)
    rng = np.random.default_rng(5)
    for f in range(6):
        for i in range(3):
            for j in range(3):
                x, y = (i - 1) * 6.25, (j - 1) * 6.25
                if f == 0 and ((i in (0, 2) and j == 1) or (j == 0 and i == 1)):
                    continue
                sz = rng.uniform(5.2, 5.75, 2)
                q = brick((x + rng.uniform(-0.2, 0.2), y + rng.uniform(-0.2, 0.2), 9.0), (sz[0], sz[1], rng.uniform(1.6, 2.6)), ('3b2330', '4a2a34', '2e1b28', '54303a')[rng.integers(4)], 0.2)
                q = rot(q, 'y', 90 * f) if f < 4 else rot(q, 'x', 90 if f == 4 else -90)
                m.add(move(q, 0, 9.7, 0), 'body')
    for s in (-1, 1):
        m.add(rot(brick((s * 5.0, 11.0, 9.6), (4.2, 3.6, 1.4), 'fff08a', 0.2), 'z', s * 10, (s * 5, 11, 0)), 'body', flags=GLOW)
        m.add(brick((s * 4.4, 10.8, 10.4), (1.2, 2.4, 0.6), 'a81a00', 0.2), 'body')
        m.add(rot(brick((s * 5.0, 13.6, 10.1), (5.6, 1.7, 2.2), '2e1b28', 0.2), 'z', s * 14, (s * 5, 13.6, 0)), 'body')
    m.add(move(slab(zig(4.6, 1.5, 0.8), 1.2, 'ffe05a'), 0, 4.6, 9.6), 'body', flags=GLOW)
    for i, (x, z, r, hh) in enumerate(((0, 0, 3.2, 12), (4.4, 2, 2.3, 8), (-4.4, 1.6, 2.3, 8.6), (2.6, -4, 2.2, 7.6), (-2.8, -4, 2.2, 7))):
        at = (x, 17.4, z)
        m.bone(f'fire{i}', 'body', at, 0.5 + 0.08 * i, lambda k, i=i: [('z', 9 * sin(360 * k + 90 * i)), ('x', 8 * cos(360 * k + 40 * i))])
        m.add(flame(at, r, hh), f'fire{i}', when=(-1, -1, 1), flags=GLOW)
    bouncer(m, height=8).write(OUT)


def floater(m, body='body', lift=4, tail=(), arms=True):
    """Things that hang in the air and trail behind."""
    def pose(p, y, tilt, wave, k, laps=1, amp=1.0, raise_=0):
        for i, t in enumerate(tail):
            p.turn(t, 'z', amp * 7 * sin(360 * k * laps - 60 * i))
            p.turn(t, 'x', wave * (0.6 + 0.4 * i) + amp * 5 * cos(360 * k * laps - 60 * i))
        if arms:
            for s, n in SIDES:
                p.turn(f'arm.{n}', 'z', s * (raise_ + 9 * sin(360 * k * laps)))
                p.turn(f'arm.{n}', 'x', -wave * 0.8)
        p.turn(body, 'x', tilt)
        p.move(0, lift + y, 0)
    m.act('idle', 2.4, lambda k, p: pose(p, 1.2 * sin(360 * k), 0, 4, k), fps=12)
    m.act('walk', 1.2, lambda k, p: pose(p, 0.9 * sin(360 * k), 12, 16, k), fps=14)
    m.act('run', 0.8, lambda k, p: pose(p, 0.7 * sin(360 * k), 24, 24, k, 1, 1.3), fps=18)
    m.act('jump', 0.4, lambda k, p: pose(p, 0, -8 * k, -8 * k, k, 1, 1, 40 * k), loop=False)
    m.act('fall', 0.9, lambda k, p: pose(p, 0, 0, -14, k, 1, 1.2, 55), fps=14)
    m.act('sneak', 2.0, lambda k, p: pose(p, -lift * 0.8 + 0.4 * sin(360 * k), 14, 6, k), fps=12)
    m.act('swim', 0.9, lambda k, p: pose(p, 0.5 * sin(360 * k), 52, 20, k), fps=16)
    m.act('glide', 0.9, lambda k, p: pose(p, 0.5 * sin(360 * k), 60, 14, k, 1, 0.7, 40), fps=16)
    m.act('attack', 0.45, lambda k, p: (pose(p, 0, 30 * sin(180 * k), 10, k, 1, 1, 70 * sin(180 * k)), p.move(0, 0, 5 * sin(180 * k))), loop=False, fps=24)
    m.act('hit', 0.35, lambda k, p: pose(p, 0, -22 * sin(180 * k), -10 * sin(180 * k), k), loop=False, fps=24)
    m.act('sleep', 3.2, lambda k, p: pose(p, -lift * 0.7 + 0.5 * sin(360 * k), 10, 3, k, 1, 0.5), fps=8)
    return m


@character
def ghost():
    m = Model('ghost', 30).make({'root': (None, (0, 0, 0)), 'body': ('root', (0, 15, 0)), 'head': ('body', (0, 18, 0)), 't1': ('body', (0, 11, 0)), 't2': ('t1', (0, 7, 0)), 't3': ('t2', (0, 3.5, 0)), 'arm.l': ('body', (7, 14.5, 1)), 'arm.r': ('body', (-7, 14.5, 1))})
    m.head = 'head'
    prof = [(9.6, 0.4), (9.3, 2.4), (8.9, 5), (8.6, 8), (8.5, 11), (8.7, 14), (9.1, 17), (9.3, 20), (9.0, 23), (7.9, 25.8), (5.9, 28.1), (3.2, 29.5), (0.05, 30)]
    sheet = lathe((0, 0, 0), prof, 'ffffff', 32, cap=False)
    a = np.arctan2(sheet[0][:, 0], sheet[0][:, 2])
    low = np.clip(1 - sheet[0][:, 1] / 9, 0, 1)
    k = 1 + 0.1 * low * np.cos(a * 8)
    p = sheet[0] * np.stack([k, np.ones(len(k)), k], 1)
    p[:, 1] += low ** 2 * 1.9 * np.cos(a * 8)
    p[:, 1] = np.maximum(p[:, 1], 0)
    from shapes import _out
    s = smooth(fade((*_out(p.reshape(-1, 3, 3), 'ffffff')[:2], np.ones((len(p), 3))), 'b9d3ff', 'ffffff', 0, 14))

    def bind(q):
        ys = [('body', 14.5), ('t1', 9), ('t2', 5.2), ('t3', 1.5)]
        if q[1] >= 14.5:
            return {'body': 1.0} if q[1] < 17 else {'head': 1.0} if q[1] > 20 else {'head': (q[1] - 17) / 3, 'body': 1 - (q[1] - 17) / 3}
        for (a_, ya), (b_, yb) in zip(ys, ys[1:]):
            if q[1] >= yb:
                t = (ya - q[1]) / (ya - yb)
                return {a_: 1 - t, b_: t}
        return {'t3': 1.0}
    m.skin(s, bind, when=(-1, -1, 0))
    m.skin(s, bind, when=(-1, -1, 1), flags=SEE, alpha=105)
    for sd, n in SIDES:
        arm = ball((sd * 9.8, 14.2, 2.0), (3.6, 2.3, 2.4), 'ffffff', 14)
        m.add(arm, f'arm.{n}', when=(-1, -1, 0))
        m.add(arm, f'arm.{n}', when=(-1, -1, 1), flags=SEE, alpha=105)
    ink = '1c2036'
    f = lambda x, y, d=0.1: (x, y, math.sqrt(max(0.1, float(np.interp(y, [17, 20, 23, 25.8], [9.1, 9.3, 9.0, 7.9])) ** 2 - x * x)) + d)
    eye = lambda rx, ry, y=22: both(ball(f(3.3, y), (rx, ry, 0.7), ink, 16))
    shine = lambda y=23.2, r=0.55: both(ball(f(2.8, y, 0.75), r, 'ffffff', 8))
    looks = [
        (join(eye(1.7, 2.4), ball(f(0, 17.6), (2.3, 2.7, 0.8), ink, 16)), shine()),
        (join(eye(1.5, 2.1), tube([f(-2.4, 18.9), f(-1.3, 17.7, 0.2), f(0, 17.3, 0.2), f(1.3, 17.7, 0.2), f(2.4, 18.9)], 0.45, ink, 6)), shine(23)),
        (join(eye(2.2, 2.6), tube([f(-2.6, 17.6), f(-1.3, 18.5, 0.2), f(0, 17.6, 0.2), f(1.3, 18.5, 0.2), f(2.6, 17.6)], 0.42, ink, 6)), join(shine(23.4, 0.8), shine(21.2, 0.4))),
        (join(both(tube([f(1.7, 21.9, 0.2), f(3.3, 21.0, 0.2), f(4.9, 21.9, 0.2)], 0.48, ink, 6)), ball(f(0, 17.8), (1.0, 1.2, 0.6), ink, 12)), None),
    ]
    for i, (s, g) in enumerate(looks):
        m.add(s, 'head', when=(-1, i, -1))
        if g:
            m.add(g, 'head', when=(-1, i, -1), flags=GLOW)
    m.add(both(ball(f(5.7, 19.0, -0.1), (1.4, 0.85, 0.5), 'ffb0c4', 10)), 'head')
    floater(m, tail=('t1', 't2', 't3')).write(OUT)


@character
def storm_cloud():
    m = Model('storm_cloud', 26).make({'root': (None, (0, 0, 0)), 'body': ('root', (0, 14, 0)), 'bolt': ('body', (0, 9, 0)), 'arm.l': ('body', (11, 13, 1)), 'arm.r': ('body', (-11, 13, 1))})
    puffs = [(0, 15, 0, 8.6), (7.4, 13.4, 0.4, 6.4), (-7.4, 13.4, 0.4, 6.4), (3.8, 19.6, -0.6, 6.2), (-4.4, 19.0, -0.4, 5.8), (0, 12.6, -4.6, 6.2), (11.6, 12.0, -0.6, 3.9), (-11.6, 12.0, -0.6, 3.9), (4.2, 12.0, 4.0, 5.0), (-4.2, 12.0, 4.0, 5.0), (0.2, 22.4, -1.2, 4.2)]
    for p, lo, hi in ((0, '6f7f9c', 'dfe8f6'), (1, '2b2f45', '7c86a8')):
        m.add(fade(join(*[ball((x, y, z), r, 'ffffff', 16) for x, y, z, r in puffs]), lo, hi, 7, 25), 'body', when=(-1, -1, p))
    for s, n in SIDES:
        for p, c in ((0, 'c9d5e8'), (1, '5a6284')):
            m.add(join(ball((s * 13.6, 9.6, 2.4), 2.5, c, 12)), f'arm.{n}', when=(-1, -1, p))
    ink = '1a1d2e'
    m.add(both(ball((3.6, 15.4, 8.0), (1.45, 1.9, 0.8), ink, 14)), 'body')
    for p, c in ((0, 'ffffff'), (1, 'ffe34a')):
        m.add(both(ball((3.1, 16.2, 8.75), 0.55, c, 8)), 'body', when=(-1, -1, p), flags=GLOW)
    m.add(both(tube([(1.8, 17.7, 8.6), (5.4, 19.2, 7.4)], [0.65, 0.5], ink, 6)), 'body', when=(-1, -1, 1))
    m.add(tube([(-1.8, 12.9, 8.75), (-0.9, 12.1, 9.0), (0, 11.8, 9.1), (0.9, 12.1, 9.0), (1.8, 12.9, 8.75)], 0.42, ink, 6), 'body', when=(-1, -1, 0))
    m.add(ball((0, 12.2, 8.8), (1.5, 1.3, 0.7), ink, 12), 'body', when=(-1, -1, 1))
    zap = [(0.6, 0), (3.4, 0), (1.6, -4), (3.8, -4), (-1.6, -11.5), (0.2, -5.6), (-2.0, -5.6)]
    zap = slab([tuple(q) for q in zap[::-1]], 1.2, 'ffd92e', 0.2)
    for x, y, z, k, p in ((0, 8.6, 2, 0.8, -1), (7.5, 8.0, 0, 0.75, 1), (-7.5, 8.0, 0, 0.75, 1), (3.5, 8.0, -4, 0.6, 1), (-3.5, 8.0, -4, 0.6, 1)):
        m.add(move(scale(zap, k), x, y, z), 'bolt', when=(-1, -1, p), flags=GLOW)
    m.head = None
    floater(m, lift=3).write(OUT)
