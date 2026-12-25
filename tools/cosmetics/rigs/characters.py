"""Every Nimbus player model with a skeleton. In Blender: see README.md; build.sh runs this for all of them."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kaykit
import monsters
from props import *
from rig import *
from shapes import *

args = sys.argv[sys.argv.index('--') + 1:]
OUT, KK, QU, ROBOT = args[:4]
ALL = {}
HERE = np.array


def character(fn):
    ALL[fn.__name__] = fn
    return fn


# ---------------------------------------------------------------- the ones with KayKit's skeleton

def kk(name, file, drop=None, height=32, budget=4600, extra=0, **kw):
    """A KayKit character without the props in drop; the height is without hat and weapons."""
    m = Model(name, height)
    path = os.path.join(KK, kaykit.SKE if file.startswith('Skeleton') else kaykit.ADV, file + '.glb')
    m.load(path, drop=drop or r'^(1H|2H|Knife|Throwable|Mug|Spell|.*Shield)', measure=kw.pop('measure', r'_(Head|Head_Hooded|Skull|Body|Leg)'), budget=None, **kw)
    return m


def plain(name, height=32, file='Rogue'):
    """Only the skeleton, for bodies built from scratch."""
    m = kk(name, file, height=height)
    m.pieces = []
    return m


def done(m, **kw):
    kaykit.clips(m, **kw)
    m.write(OUT)


TWO = dict(idle='^2H_Melee_Idle$', attack='^2H_Melee_Attack_Chop$', arate=1.9)
FIST = dict(attack='^Unarmed_Melee_Attack_Punch_A$', arate=1.6)
CAST = dict(attack='^Spellcast_Shoot$', arate=1.7)


def eyes_of(m, rx):
    """KayKit eyes are near-black patches on the front of the face."""
    h = Head(m, rx)
    return lambda q, p: (q[:, 2] < 0.2) & (p[:, 2] > h.z + h.d * 0.6) & (np.abs(np.abs(p[:, 0]) - 2.6) < 1.5) & (p[:, 1] < h.y - h.h * 0.02) & (p[:, 1] > h.lo[1] + h.h * 0.4)


@character
def knight():
    m = kk('knight', 'Knight', drop='Offhand|2H_Sword|Round|Rectangle|Spike')
    m.dye('Cape', '2b62d9').dye('Helmet|Arm|Leg|Body', 'aab6c4', GREY, 0.8)
    h = Head(m, 'Helmet')
    plume = join(*[tube([(0, h.top - 2.2, h.z + 3.2 - i * 0.9), (0, h.top + 1.6 - i * 0.22, h.z + 1.2 - i * 1.5), (0, h.top + 0.6 - i * 1.25, h.z - 2.6 - i * 1.7)], [0.75, 1.15, 0.12], '2b62d9', 7) for i in range(5)])
    m.add(fade(plume, '1d469f', '4b86ff'), 'head')
    done(m)


@character
def dark_knight():
    m = kk('dark_knight', 'Knight', drop='1H_Sword|Shield', extra=300)
    m.dye('Helmet|Arm|Leg|Body', '34343f', GREY, 0.9).dye('Arm|Leg|Body', '7c1420', BROWN).dye('Cape', '8c0f1e').dye('2H_Sword', '24242c', GREY, 0.9)
    h = Head(m, 'Helmet')
    m.add(both(horn((h.w * 0.62, h.y + h.h * 0.35, h.z), 5.2, 7.5, -1.5, 1.7, '1c1c22', '55555f')), 'head')
    face = Head(m, '_Head$')
    m.remove('Knight_Head')
    m.add(ball((0, face.y - face.h * 0.1, face.z - 0.4), (face.w * 0.9, face.h * 0.72, face.d * 0.86), '08080c', 14), 'head')
    for x in (-1, 1):
        for p, c in ((0, 'ff3b30'), (1, 'ffd0a0')):
            m.add(rot(ball((x * 2.3, face.y - face.h * 0.27, face.z + face.d * 0.9), (1.45, 0.72, 0.6), c, 10), 'z', x * 14, (x * 2.3, face.y - face.h * 0.27, 0)), 'head', when=(-1, -1, p), flags=GLOW)
    m.copy('2H_Sword', 'aura', when=(-1, -1, 1), flags=GLOW | SEE, alpha=120, colour='ff2a2a', grow=0.5)
    done(m, **TWO)


@character
def samurai():
    m = kk('samurai', 'Knight', drop='1H_Sword|Shield|Cape|Helmet|2H', extra=900)
    m.dye('Arm|Leg|Body', 'b3202c', GREY, 0.8).dye('Arm|Leg|Body', '2a2430', BROWN)
    h = Head(m, '_Head$')
    y = h.y + h.h * 0.12
    m.cut('_Head$', lambda p: p[:, 1] > y + 1)
    helmet = [dome((0, y, h.z - 0.3), (h.w * 1.1, h.h * 0.98, h.d * 1.08), '26222c', 18, 0.52)]
    for i in range(4):  # the neck guard, plate under plate
        r = 1.12 + 0.11 * i
        g = lathe((0, y - 1.6 - 1.7 * i, h.z - 0.3), [(h.w * (r + 0.13), 0), (h.w * r, 1.9)], 'b3202c' if i % 2 == 0 else '26222c', 24, cap=False)
        helmet.append(cut_front(g, h.z + h.d * 0.18))
    helmet.append(rot(lathe((0, y - 0.2, h.z), [(h.w * 1.32, -0.5), (h.w * 1.08, 0.7)], 'e0a52e', 24, cap=False), 'x', 4, (0, y, h.z)))
    helmet.append(both(tube([(0.6, y + 2.0, h.z + h.d * 1.04), (3.4, y + 4.6, h.z + h.d * 1.12), (5.6, y + 9.4, h.z + h.d * 1.1), (6.3, y + 13, h.z + h.d * 1.02)], [1.0, 1.25, 0.8, 0.05], 'f2b52c', 6, flat=0.4)))
    helmet.append(ball((0, y + 2.4, h.z + h.d * 1.08), (1.1, 1.1, 0.6), 'd8263a', 10))
    m.add(join(*helmet), 'head')
    b = Head(m, 'Body')
    for s in (-1, 1):
        for i in range(3):
            m.add(move(brick((0, 0, 0), (4.6, 1.5, 5.6), 'b3202c' if i % 2 == 0 else '26222c', 0.2), s * (b.w * 0.86 + 1.4 + i * 0.35), b.hi[1] - 1.6 - i * 1.5, b.z), f'upperarm.{"l" if s > 0 else "r"}')
    m.add(katana(m.at('handslot.r')), 'handslot.r')
    done(m, **TWO)


def cut_front(s, z):
    keep = np.repeat(s[0].reshape(-1, 3, 3).mean(1)[:, 2] < z, 3)
    return s[0][keep], s[1][keep], s[2][keep]


def katana(at, blade='dfe7ee', grip='26222c', guard='e0a52e', glow=None):
    x, y, z = at
    edge = tube([(x, y + 1.6 * t * t, z + 3 + 21 * t) for t in np.linspace(0, 1, 8)], [0.85] * 6 + [0.7, 0.05], blade, 4, flat=0.3)
    return join(edge, tube([(x, y, z - 4), (x, y, z + 2.6)], 0.62, grip, 8), lathe_z((x, y, z + 2.6), 1.7, 0.5, guard), *[lathe_z((x, y, z - 3.6 + i * 1.5), 0.72, 0.4, guard) for i in range(4)])


def lathe_z(c, r, t, colour, n=12):
    return move(rot(lathe((0, 0, 0), [(r, 0), (r, t)], colour, n), 'x', 90), *c)


@character
def ninja():
    m = kk('ninja', 'Rogue_Hooded', drop='Crossbow|Throwable|Offhand|Knife|Cape', extra=500)
    hd = Head(m, 'Head')
    m.dye('Rogue', '2b2b36', HUE(0.3, 0.55), 0.9).dye('Arm|Leg|Body', '3a3a48', BROWN)
    m.paint('Head', lambda q, p: veil(q, p, hd))
    m.add(ring((0, hd.lo[1] - 0.2, hd.z), hd.w * 0.56, 1.4, 'c8202e', 18), 'chest')
    for i, (n, d) in enumerate((('tailA', 1), ('tailB', -1))):
        at = (d * 1.6, hd.lo[1] + 1.4, hd.z - hd.d * 0.62)
        m.bone(n, 'chest', at, 1.1 + 0.2 * i, lambda k, d=d: [('x', 26 + 14 * sin(360 * k)), ('z', d * (10 + 8 * cos(360 * k)))])
        m.add(tube([at, (at[0] + d * 0.6, at[1] - 4, at[2] - 1.4), (at[0] + d * 1.6, at[1] - 8.5, at[2] - 1.0), (at[0] + d * 1.8, at[1] - 12, at[2] - 2.4)], [0.9, 1.3, 1.35, 0.7], 'c8202e', 8, flat=0.3), n)
    b = Head(m, 'Body')
    sheath = rot(join(tube([(0, -9, 0), (0, 6, 0)], 0.95, '1a1a22', 8, flat=0.6), tube([(0, 6.6, 0), (0, 11, 0)], 0.7, 'c8202e', 8), lathe((0, 6, 0), [(1.7, 0), (1.7, 0.5)], 'e0a52e', 12)), 'z', 34)
    m.add(move(sheath, 0, b.y + 1, b.lo[2] - 0.6), 'chest')
    m.add(katana(m.at('handslot.r')), 'handslot.r')
    done(m, idle='^Idle$', run='^Running_B$', attack='^1H_Melee_Attack_Slice_Horizontal$')


def veil(q, p, h):
    """A mask up to the eyes."""
    k = SKIN(q) & (p[:, 1] < h.y - h.h * 0.12)
    k |= BROWN(q) & (p[:, 1] < h.y - h.h * 0.1)
    out = q.copy()
    out[k] = (0.66, 0.2, 0.17)
    return out


@character
def viking():
    m = kk('viking', 'Barbarian', drop='1H_Axe|Mug|Hat', extra=900)
    h = Head(m, '_Head$')
    y = h.y + h.h * 0.16
    m.cut('_Head$', lambda p: p[:, 1] > y + 1.5)
    helm = [dome((0, y, h.z - 0.2), (h.w * 1.07, h.h * 0.95, h.d * 1.07), '8b97a3', 18, 0.52), ring((0, y, h.z - 0.2), h.w * 1.06, 0.85, 'd59a2e', 24),
            tube([(0, y + 0.4, h.z + h.d * 1.02), (0, y + h.h * 0.7, h.z + h.d * 0.72), (0, y + h.h * 0.97, h.z)], [0.9, 0.85, 0.8], 'd59a2e', 6),
            brick((0, y - 1.9, h.z + h.d * 1.1), (1.5, 3.6, 0.8), 'd59a2e', 0.2)]
    helm += [ball((sin(a) * h.w * 1.12, y, h.z - 0.2 + cos(a) * h.d * 1.12), 0.55, 'f3d28a', 7) for a in range(30, 360, 60)]
    m.add(join(*helm), 'head')
    m.add(both(horn((h.w * 0.92, y + 2.2, h.z), 6.6, 9.5, -1.0, 2.0, 'c9a77c', 'fff4dd', curl=1.4)), 'head')
    m.add(beard((0, h.lo[1] + 2.4, h.z + h.d * 0.78), 4.2, 8.5, 2.4, 'd9822b', 5, 'f0a545'), 'head')
    m.add(moustache((0, h.lo[1] + 3.6, h.z + h.d * 0.98), 4.6, 'e8953a', 1.6), 'head')
    m.remove('Round_Shield')
    done(m, **TWO)


@character
def cowboy():
    m = kk('cowboy', 'Rogue', drop='Crossbow|Throwable|Knife|Cape', extra=700)
    m.dye('Arm', 'd8d2c4', HUE(0.3, 0.55), 0.8).dye('Body', '7a4a2a', HUE(0.3, 0.55), 0.9).dye('Leg', '3d5a94', BROWN, 0.8).dye('Leg', '3d5a94', HUE(0.3, 0.55), 0.8)
    h = Head(m, '_Head$')
    y = h.y + h.h * 0.42
    hat = [lathe((0, y, h.z), [(h.w * 1.75, 0.3), (h.w * 1.8, 0.9), (h.w * 0.98, 0.8), (h.w * 0.95, 0.2)], '8a5530', 28, wave=None)]
    brim = hat[0][0]
    r = np.abs(brim[:, 0]) / (h.w * 1.8)
    brim[:, 1] += 4.6 * r ** 2.4
    hat.append(lathe((0, y + 0.4, h.z), [(h.w * 0.99, 0), (h.w * 0.96, 2.4), (h.w * 0.86, 6.2), (h.w * 0.6, 7.6), (h.w * 0.25, 6.8)], '96602f', 20))
    hat.append(lathe((0, y + 0.7, h.z), [(h.w * 1.03, 0), (h.w * 1.01, 1.7)], '3a2417', 24, cap=False))
    hat.append(move(star(1.1, 'f2c14a', 0.5), 0, y + 1.6, h.z + h.w * 1.02))
    m.add(join(*hat), 'head')
    m.add(ring((0, h.lo[1] + 0.8, h.z), h.w * 0.55, 1.25, 'd23b2f', 16), 'chest')
    m.add(rot(cone((0, h.lo[1] - 3.6, h.z + h.d * 0.5), 0.1, 4.2, 'd23b2f', 4, 30), 'x', -8, (0, h.lo[1], h.z)), 'chest')
    b = Head(m, 'Body')
    m.add(move(star(1.5, 'f7cd57', 0.6), b.w * 0.42, b.y + b.h * 0.25, b.hi[2] + 0.1), 'chest')
    m.add(revolver(m.at('handslot.r')), 'handslot.r')
    done(m, idle='^Idle$', attack='^1H_Ranged_Shoot$', arate=1.3)


def revolver(at):
    x, y, z = at
    return join(tube([(x, y + 1.4, z + 0.5), (x, y + 1.4, z + 8)], 0.55, '6f7a85', 8), lathe_z((x, y + 1.2, z + 0.8), 1.15, 2.4, '87929d', 10), brick((x, y + 1.1, z - 0.2), (1.1, 2.0, 2.6), '6f7a85', 0.2),
                rot(brick((x, y - 1.0, z - 0.6), (1.2, 3.8, 1.7), '7a4526', 0.25), 'x', 16, (x, y, z)))


@character
def chef():
    m = kk('chef', 'Barbarian', drop='Axe|Mug|Hat|Shield|Cape', extra=900)
    m.dye('Body|Arm', 'f4f4f0', lambda q: ~SKIN(q), 0.55).dye('Leg', '3b4252', lambda q: ~SKIN(q), 0.7)
    h = Head(m, '_Head$')
    y = h.y + h.h * 0.42
    hat = [lathe((0, y, h.z), [(h.w * 0.98, 0), (h.w * 0.96, 3.8)], 'ffffff', 24, cap=False)]
    for i in range(7):
        a = 360 * i / 7
        hat.append(ball((sin(a) * h.w * 0.62, y + 6.3, h.z + cos(a) * h.w * 0.62), (h.w * 0.58, 3.6, h.w * 0.58), 'ffffff' if i % 2 else 'f1f1ee', 10))
    hat.append(ball((0, y + 8, h.z), (h.w * 0.8, 3.2, h.w * 0.8), 'ffffff', 12))
    m.add(join(*hat), 'head')
    m.add(moustache((0, h.lo[1] + 4.3, h.z + h.d * 0.98), 5.0, '5a3420', 0.4), 'head')
    b = Head(m, 'Body')
    m.add(ring((0, b.hi[1] - 0.6, b.z), b.w * 0.5, 1.1, 'd8343a', 16), 'chest')
    m.add(join(*[ball((s * 1.8, b.y + 3.2 - i * 2.4, b.hi[2] - 0.2 - 0.1 * i), 0.5, '39414f', 7) for i in range(3) for s in (-1, 1)]), 'chest')
    x, yy, z = m.at('handslot.r')
    pan = join(tube([(x, yy, z - 3), (x, yy, z + 7)], 0.6, '3a2a20', 8), rot(lathe((x, yy, z + 11.8), [(4.1, -0.7), (5.0, 0.9), (4.6, 0.9), (3.9, -0.3), (0.05, -0.3)], '3c4048', 20), 'z', 0),
               ball((x + 0.4, yy + 0.05, z + 11.6), (2.6, 0.3, 2.3), 'fffdf4', 12), ball((x + 0.7, yy + 0.35, z + 11.4), (1.05, 0.5, 1.05), 'ffb91f', 10))
    m.add(pan, 'handslot.r')
    done(m, attack='^1H_Melee_Attack_Chop$')


@character
def wizard():
    m = kk('wizard', 'Mage', drop='Wand|Spell', extra=900)
    m.dye('Cape', '3a2a8c').dye('Hat|Arm|Leg|Body', '4a3bb5', HUE(0.6, 0.8), 0.9)
    h = Head(m, '_Head$')
    m.add(beard((0, h.lo[1] + 3.2, h.z + h.d * 0.76), 4.3, 14, 2.6, 'f3f5fa', 5, 'c9d2e6'), 'head')
    m.add(moustache((0, h.lo[1] + 4.2, h.z + h.d * 0.95), 5.2, 'ffffff', 2.2), 'head')
    orbiters(m, 'f9d64a', 'star')
    done(m, idle='^Idle$', attack='^Spellcast_Shoot$', arate=1.6)


def orbiters(m, colour, kind, y=17, r=15, n=5, bone='orbit', when=(-1, -1, 1), period=5.0, size=1.6, tip='ffffff'):
    """Powers: things circling the player."""
    m.bone(bone, m.order[0], (0, y, 0), period, lambda k: [('y', 360 * k)])
    for i in range(n):
        a = 360 * i / n
        up = 4 * sin(2 * a + 40)
        s = {'star': lambda: star(size, colour, 0.5), 'shard': lambda: move(crystal((0, 0, 0), size * 0.7, size * 4, colour, tip), 0, -size * 2, 0), 'orb': lambda: ball((0, 0, 0), size, colour, 10),
             'rune': lambda: ring((0, 0, 0), size, size * 0.22, colour, 12, 'z'), 'rock': lambda: rock((0, 0, 0), size, colour, i + 3)}[kind]()
        m.add(rot(move(s, 0, y + up, r), 'y', a, (0, 0, 0)), bone, when=when, flags=GLOW if kind != 'rock' else 0)


@character
def ice_queen():
    m = kk('ice_queen', 'Mage', drop='Wand|Spell|Hat', extra=1100)
    m.dye('Body|Arm|Leg', '3f9fdc', HUE(0.6, 0.8), 0.8).dye('Body|Arm|Leg', 'dff4ff', BROWN, 0.5).dye('Cape', 'a9e4ff')
    h = Head(m, '_Head$')
    m.paint('_Head$', lambda q, p: ice_hair(q, p, h))
    m.dye('2H_Staff', 'cfefff', None, 0.7)
    y = h.y + h.h * 0.62
    spikes = [ring((0, y - 0.4, h.z), h.w * 0.86, 0.6, 'bfeaff', 22)]
    for i in range(9):
        a = -80 + 20 * i
        spikes.append(rot(rot(crystal((0, y, h.z + h.w * 0.84), 0.95, 7.8 - abs(i - 4) * 1.15, '5cc4f7', 'f2fcff', 5), 'x', 10, (0, y, h.z + h.w * 0.84)), 'y', a, (0, y, h.z)))
    m.add(join(*spikes), 'head')
    orbiters(m, '8fdcff', 'shard', n=6, period=6)
    done(m, idle='^Idle$', attack='^Spellcast_Shoot$', arate=1.6)


def ice_hair(q, p, h):
    k = (q[:, 2] < 0.45) & ((p[:, 1] > h.y + h.h * 0.22) | (p[:, 2] < h.z + h.d * 0.4))
    out = q.copy()
    out[k, 0], out[k, 1], out[k, 2] = 0.55, 0.16, np.clip(0.66 + q[k, 2] * 1.6, 0, 1)
    s = SKIN(q)
    out[s, 0], out[s, 1] = 0.56, q[s, 1] * 0.45
    return out


@character
def angel():
    m = kk('angel', 'Rogue', drop='Crossbow|Throwable|Knife|Cape', extra=1700)
    m.dye('Body|Arm|Leg', 'fbfbff', HUE(0.3, 0.55), 0.5).dye('Body|Arm|Leg', 'efc24f', BROWN, 0.6).dye('_Head$', 'f6d67a', BROWN, 0.6)
    h, b = Head(m, '_Head$'), Head(m, 'Body')
    for p, c, r in ((0, 'ffd95a', 5.4), (1, 'fff3b8', 6.4)):
        m.bone(f'halo{p}', 'head', (0, h.top + 4, h.z), 3.2, lambda k: [(0, 0.7 * sin(360 * k), 0), ('x', -8)])
        m.add(ring((0, h.top + 4, h.z), r, 0.62 + 0.25 * p, c, 26), f'halo{p}', when=(-1, -1, p), flags=GLOW)
    feather_wings(m, b, 17, ('ffffff', 'cfe0fa'))
    rays = [rot(slab([(-0.5, 8), (0.5, 8), (1.6, 17), (-1.6, 17)], 0.2, 'fff0a8'), 'z', a) for a in range(0, 360, 30)]
    m.bone('rays', 'chest', (0, h.y, b.lo[2] - 3), 9, lambda k: [('z', 360 * k)])
    m.add(move(join(*rays), 0, h.y, b.lo[2] - 3), 'rays', when=(-1, -1, 1), flags=GLOW | SEE, alpha=110)
    done(m, **CAST)


def feather_wings(m, b, size, colours, period=2.4, y=0.55):
    for s, n in ((1, 'wing.l'), (-1, 'wing.r')):
        at = (s * 1.4, b.y + b.h * y, b.lo[2] + 0.4)
        m.bone(n, 'chest', at, period, lambda k, s=s: [('y', s * (26 + 16 * sin(360 * k))), ('z', s * (4 + 6 * cos(360 * k)))])
        w = move(wing(8, size, colours), 1.4, at[1], at[2])
        m.add(w if s > 0 else mirror(w), n)


@character
def vampire():
    m = kk('vampire', 'Rogue', drop='Crossbow|Throwable|Knife', extra=500)
    h, b = Head(m, '_Head$'), Head(m, 'Body')
    m.dye('Body|Arm', '1f1b26', HUE(0.3, 0.55), 0.9).dye('Body|Arm', '8f1526', BROWN, 0.7).dye('Leg', '1b1820', lambda q: ~SKIN(q), 0.9).dye('Cape', '8f0f22')
    m.paint('_Head$', lambda q, p: pale(q, p, h, (0.72, 0.3, 0.13)))
    collar = []
    for s in (-1, 1):
        o = slab([(0, 0), (4.4, -0.5), (7.2, 7.8), (4.4, 6.4), (1.2, 3.2)], 0.5, '1f1b26', 0.1)
        i = slab([(0.5, 0.4), (4.2, 0), (6.4, 6.6), (4.2, 5.4), (1.4, 2.8)], 0.7, 'b3142c', 0.1)
        c = rot(join(o, move(i, 0, 0, 0.1)), 'y', -32)
        collar.append(c if s > 0 else mirror(c))
    m.add(move(join(*collar), 0, b.hi[1] - 2.2, b.z - 1.6), 'chest')
    m.add(move(both(rot(cone((1.0, 0, 0), 0.42, 1.6, 'ffffff', 6), 'x', 180, (1.0, 0, 0))), 0, h.lo[1] + 3.3, h.z + h.d * 0.95), 'head')
    m.split('_Head$', eyes_of(m, '_Head$'), 'eyes', flags=GLOW, colour='ff2338')
    m.add(ball((0, b.hi[1] - 1.4, b.hi[2] - 0.2), (1.1, 1.3, 0.7), 'e01f3d', 10), 'chest')
    done(m, idle='^Idle$', **FIST)


def pale(q, p, h, hair):
    out = q.copy()
    s = SKIN(q)
    out[s, 0], out[s, 1], out[s, 2] = 0.72, q[s, 1] * 0.22, np.clip(q[s, 2] * 0.97, 0, 1)
    k = BROWN(q)
    out[k, 0], out[k, 1], out[k, 2] = hair[0], hair[1], np.clip(hair[2] * (0.4 + q[k, 2]), 0, 1)
    return out


@character
def vampire_bat():
    m = Model('vampire_bat', 20)
    m.load(os.path.join(QU, 'bat.glb'), bind='^Bat_Flying$', budget=3000, bright=1.35, centre='^Body$')
    m.map({'000000': 'ff2338'}, 'Eyes')
    m.flag('Eyes', GLOW)
    m.head = 'Head'
    up = lambda n, lift, tip=0: (lambda k, p: p.tip('x', tip, lift, 0))
    m.clip('idle', '^Bat_Flying$', fps=20, edit=up(0, 7))
    m.clip('walk', '^Bat_Flying$', fps=20, rate=1.15, edit=up(0, 7, 16))
    for n in ('run', 'swim', 'glide'):
        m.clip(n, '^Bat_Flying$', fps=24, rate=1.5, edit=up(0, 7, 34))
    m.clip('sneak', '^Bat_Flying$', fps=20, edit=up(0, 2, 8))
    m.clip('attack', '^Bat_Attack$', loop=False, fps=24, rate=1.4, edit=up(0, 7))
    m.clip('hit', '^Bat_Hit$', loop=False, fps=20, rate=1.4, edit=up(0, 7))
    m.clip('sleep', '^Bat_Flying$', fps=12, rate=0.4, edit=lambda k, p: p.tip('x', 180, 22, 0))
    m.clips = [(*c[:4], 0.0) for c in m.clips]
    m.write(OUT)


@character
def pharaoh():
    m = kk('pharaoh', 'Rogue', drop='Crossbow|Throwable|Knife|Cape', extra=1300)
    m.dye('Body|Arm|Leg', 'f7f1df', HUE(0.3, 0.55), 0.6).dye('Body|Arm|Leg', 'e3ab2f', BROWN, 0.6)
    h, b = Head(m, '_Head$'), Head(m, 'Body')
    m.paint('_Head$', lambda q, p: tan(q))
    y = h.y + h.h * 0.1
    m.cut('_Head$', lambda p: (p[:, 1] > y + 0.9) | ((np.abs(p[:, 0]) > h.w * 0.9) & (p[:, 1] < h.y - 2)))
    gold = ('e8b23a', '2c4fb0')
    m.add(banded(bowl((0, y, h.z - 0.4), (h.w * 1.1, h.h * 1.0, h.d * 1.08), 'e8b23a', 0.05, 24, 11), gold), 'head')
    m.add(lathe((0, y - 0.6, h.z - 0.35), [(h.w * 1.13, 0), (h.w * 1.13, 1.7)], 'f4c54a', 24, cap=False), 'head')
    lap = tube(resample([(h.w * 0.98, y + 1.5, h.z - 1.0), (h.w * 1.1, y - 5, h.z + 0.2), (h.w * 0.86, y - 11.5, h.z + 2.2)], 11), [2.0, 2.2, 2.45, 2.65, 2.8, 2.9, 2.9, 2.85, 2.8, 2.7, 2.6], 'e8b23a', 10, flat=0.55)
    m.add(both(banded(lap, gold, 1, 10)), 'head')
    back = tube(resample([(0, y + 1, h.z - h.d * 0.8), (0, y - 6, h.z - h.d * 0.95), (0, y - 11, h.z - h.d * 0.75)], 10), [h.w * k for k in (0.8, 0.82, 0.85, 0.86, 0.85, 0.8, 0.72, 0.62, 0.5, 0.4)], 'e8b23a', 12, flat=0.35)
    m.add(banded(back, gold, 1, 12), 'head')
    m.add(tube([(0, y + 0.6, h.z + h.d * 1.05), (0, y + 3.4, h.z + h.d * 1.35), (0, y + 5.4, h.z + h.d * 1.0), (0, y + 6.6, h.z + h.d * 1.45)], [0.8, 0.8, 1.15, 0.2], 'f4c54a', 8), 'head')
    m.add(tube([(0, h.lo[1] + 1.4, h.z + h.d * 0.92), (0, h.lo[1] - 3.6, h.z + h.d * 1.1)], [0.85, 0.6], '2c4fb0', 8), 'head')
    for i, c in enumerate(('2c4fb0', 'e8b23a', 'd8433a', 'e8b23a')):
        m.add(ring((0, b.hi[1] - 0.8 - 0.75 * i, b.z), b.w * (0.62 + 0.13 * i), 0.72, c, 22), 'chest')
    x, yy, z = m.at('handslot.r')
    hook = [(x, yy, z - 10), (x, yy, z + 14), (x, yy + 1.4, z + 17.4), (x, yy + 4.4, z + 17.6), (x, yy + 5.2, z + 14.6)]
    m.add(banded(tube(resample(hook, 22), 0.72, 'e8b23a', 8), gold, 1, 8), 'handslot.r')
    done(m, idle='^Idle$', attack='^1H_Melee_Attack_Chop$')


def resample(pts, n):
    pts = np.array(pts, float)
    d = np.r_[0, np.cumsum(np.linalg.norm(np.diff(pts, axis=0), axis=1))]
    t = np.linspace(0, d[-1], n)
    return np.stack([np.interp(t, d, pts[:, i]) for i in range(3)], 1)


def tan(q, hue=0.07, sat=0.55, v=0.78, hair=0.12):
    out = q.copy()
    s = SKIN(q)
    out[s, 0], out[s, 1], out[s, 2] = hue, sat, q[s, 2] * v
    k = BROWN(q)
    out[k, 2] *= hair / 0.4
    return out


@character
def mummy():
    m = kk('mummy', 'Rogue', drop='Crossbow|Throwable|Knife|Cape|_Head$', extra=1500, measure='_(Body|Leg)', height=16.3)
    m.height = 32
    b = Head(m, 'Body')
    r = np.random.default_rng(4)
    tone = lambda p, n=0: np.floor((p[:, 1] + 0.35 * np.abs(p[:, 0]) + 0.25 * p[:, 2] + 0.5 * np.sin(p[:, 0] * 1.3 + n)) / 1.15).astype(int)
    shades = r.uniform(0.72, 0.98, 64)

    def wrap(q, p):
        mid = np.repeat(p.reshape(-1, 3, 3).mean(1), 3, 0)
        v = shades[tone(mid) % 64]
        return np.stack([np.full(len(q), 0.115), np.full(len(q), 0.24), v * np.clip(0.75 + 0.35 * q[:, 2], 0, 1)], 1)
    m.paint('.', wrap)
    c = (0, b.hi[1] + 6.8, 0)
    hd = lathe(c, [(0.3, -7.6), (4.6, -7.0), (7.0, -4.6), (7.9, -1.2), (7.8, 2.4), (6.8, 5.4), (4.4, 7.6), (0.2, 8.3)], 'e4d6b0', 20)
    hd = (hd[0] * [1, 1, 0.94], hd[1], to_rgb(wrap(np.tile([0.1, 0.2, 0.8], (len(hd[0]), 1)), hd[0])))
    m.add(hd, 'head')
    for i, (y, t, a) in enumerate(((-4.2, 0.62, 7), (0.2, 0.6, -9), (3.7, 0.62, 5), (5.8, 0.55, -7), (-6.0, 0.55, -4))):
        rr = float(np.interp(y, [-7, -4.6, -1.2, 2.4, 5.4, 7.6], [4.6, 7.0, 7.9, 7.8, 6.8, 4.4]))
        m.add(move(rot(scale(ring((0, 0, 0), rr, t, 'f1e6c6' if i % 2 else 'd6c69c', 22), (1, 1.5, 0.95)), 'z', a), 0, c[1] + y, 0), 'head')
    m.add(move(ball((0, 0, 0), (5.4, 1.75, 1.2), '1d1712', 14), 0, c[1] + 1.6, 6.6), 'head')
    for x in (-2.4, 2.4):
        for p, col in ((0, 'ffc33d'), (1, '7dff5a')):
            m.add(ball((x, c[1] + 1.6, 7.5), (1.1, 1.1, 0.55), col, 10), 'head', when=(-1, -1, p), flags=GLOW)
    for i, (bone, at) in enumerate((('chest', (3.2, b.y + 1, b.lo[2])), ('head', (-3.2, c[1] - 4, -6.8)), ('lowerarm.l', tuple(m.at('lowerarm.l') + HERE([1.5, -1.2, 0]))), ('lowerarm.r', tuple(m.at('lowerarm.r') + HERE([-1.5, -1.2, 0]))))):
        n = f'rag{i}'
        m.bone(n, bone, at, 1.5 + 0.2 * i, lambda k, i=i: [('x', 12 + 14 * sin(360 * k + 70 * i)), ('z', 8 * cos(360 * k))])
        m.add(tube([at, (at[0] + 0.4, at[1] - 3, at[2] - 0.6), (at[0] - 0.2, at[1] - 6.5, at[2] - 0.2)], [1.0, 1.05, 0.7], 'e9dcb8', 6, flat=0.25), n)
    done(m, idle='^Idle$', walk='^Walking_C$', **FIST)


@character
def cyborg():
    m = kk('cyborg', 'Rogue', drop='Crossbow|Throwable|Knife|Cape', extra=900)
    h, b = Head(m, '_Head$'), Head(m, 'Body')
    m.dye('Body|ArmLeft|Leg', '262b36', HUE(0.3, 0.55), 0.9).dye('Body|ArmLeft|Leg', '4a5364', BROWN, 0.8).dye('ArmRight', 'aeb9c6', None, 0.8)
    # half of the face is metal
    m.split('_Head$', lambda q, p: (p[:, 0] < -0.4) & (p[:, 2] > h.z - 1) & (p[:, 1] < h.y + h.h * 0.55), 'plate')
    m.dye('plate', 'b4bfcc', None, 0.35)
    m.copy('^plate$', 'plate2', grow=0.25)
    e = h.y - h.h * 0.08
    m.add(join(lathe_z((-2.7, e, h.z + h.d * 0.86), 1.95, 0.9, '3a414e', 14), ), 'head')
    m.add(lathe_z((-2.7, e, h.z + h.d * 0.95), 1.2, 0.8, 'ff2b2b', 12), 'head', flags=GLOW)
    m.add(tube([(-h.w * 0.98, h.y + 2, h.z), (-h.w * 1.12, h.y + 6, h.z - 0.6), (-h.w * 1.05, h.y + 11, h.z - 1.4)], [0.8, 0.45, 0.3], '59657a', 7), 'head')
    m.add(ball((-h.w * 1.05, h.y + 11.4, h.z - 1.4), 0.8, 'ff2b2b', 8), 'head', flags=GLOW)
    m.add(lathe_z((0, b.y + 1.2, b.hi[2] - 0.5), 2.1, 0.9, '59657a', 16), 'chest')
    m.add(lathe_z((0, b.y + 1.2, b.hi[2] - 0.2), 1.45, 0.9, '3fd8ff', 14), 'chest', flags=GLOW)
    for bone, d in (('upperarm.r', 0), ('lowerarm.r', 0)):
        x, y, z = m.at(bone)
        m.add(move(rot(join(ring((0, 0, 0), 2.35, 0.55, '6c7889', 14), move(ring((0, 0, 0), 2.2, 0.3, '3fd8ff', 14), 0, 1.0, 0)), 'z', 90), x - 0.6, y, z), bone)
    pack = join(brick((0, b.y + 1.5, b.lo[2] - 1.2), (7, 8, 3), '4a5364', 0.16), both(tube([(2.2, b.y + 5.6, b.lo[2] - 1.4), (4.6, b.y + 7.8, b.lo[2] - 0.6), (5.0, b.y + 4, b.z)], 0.45, '2a2f3a', 6)))
    m.add(pack, 'chest')
    done(m, idle='^Idle$', **FIST)


@character
def clown():
    m = kk('clown', 'Rogue', drop='Crossbow|Throwable|Knife|Cape', extra=1500)
    h, b = Head(m, '_Head$'), Head(m, 'Body')
    m.dye('Body', 'ffd23f', HUE(0.3, 0.55), 0.6).dye('ArmLeft|LegRight', '2fa3ff', HUE(0.0, 0.55, 0.2), 0.7).dye('ArmRight|LegLeft', 'ff4a5e', HUE(0.0, 0.55, 0.2), 0.7).dye('Body', 'ff4a5e', BROWN, 0.7)
    m.paint('_Head$', lambda q, p: pale(q, p, h, (0.02, 0.85, 0.9)))
    m.dye('_Head$', 'fff6f0', lambda q: (q[:, 1] < 0.15) & (q[:, 2] > 0.7), 0.4)
    m.add(ball((0, h.y - h.h * 0.22, h.z + h.d * 1.06), 1.5, 'ff2a3c', 12), 'head')
    hair = [ball((s * (h.w * 0.92 + dx), h.y + dy, h.z + dz), rr, c, 9) for s in (-1, 1) for dx, dy, dz, rr, c in ((0.6, 2.2, 0, 3.6, 'ff7a1a'), (1.8, 5.2, -0.4, 3.0, 'ff8c2b'), (1.2, -0.8, -0.8, 2.8, 'ff8c2b'), (-0.8, 6.8, -1.2, 2.7, 'ff7a1a'), (0.2, 1.5, -3.6, 3.0, 'ff8c2b'))]
    m.add(join(*hair), 'head')
    hat = join(lathe((0, h.top - 1.6, h.z), [(2.9, 0), (2.9, 0.5), (0.1, 7.6)], '35c46a', 14), ball((0, h.top + 6.2, h.z), 1.2, 'ffffff', 9), *[ball((sin(a) * rr, h.top + y, h.z + cos(a) * rr), 0.55, 'ffd23f', 7) for a, y, rr in ((10, 0.4, 2.3), (75, 2.2, 1.6), (-60, 1.6, 1.8), (170, 1, 2.0), (-140, 2.8, 1.4))])
    m.add(rot(hat, 'z', -14, (0, h.top, h.z)), 'head')
    ruff = join(*[ball((sin(a) * b.w * 0.8, b.hi[1] - 0.3, b.z + cos(a) * b.w * 0.8), (1.9, 0.9, 1.9), 'ffffff' if i % 2 else 'ff9fb0', 8) for i, a in enumerate(range(0, 360, 30))])
    m.add(ruff, 'chest')
    m.add(join(*[ball((0, b.y + 3 - 2.8 * i, b.hi[2] - 0.1), 0.95, c, 9) for i, c in enumerate(('ff4a5e', '2fa3ff', '35c46a'))]), 'chest')
    done(m, idle='^Idle$', **FIST)


def tile(q, z0, z1, colour):
    """A square of a blocky head: a front and four sides."""
    from shapes import _out
    f, b = [np.array([*p, z1]) for p in q], [np.array([*p, z0]) for p in q]
    t = [[f[0], f[1], f[2]], [f[0], f[2], f[3]]]
    for i in range(4):
        k = (i + 1) % 4
        t += [[f[i], b[i], b[k]], [f[i], b[k], f[k]]]
    return _out(t, colour)


@character
def creeper_man():
    m = kk('creeper_man', 'Rogue', drop='Crossbow|Throwable|Knife|Cape|_Head$', extra=600, measure='_(Body|Leg)', height=16.3)
    m.height = 32
    b = Head(m, 'Body')
    greens = np.array([to_hsv(hexrgb(c)[None])[0] for c in ('3fae3a', '56c44e', '2f8f2f', '6fd666', '48b843')])

    def camo(q, p, s=2.6):
        mid = np.repeat(p.reshape(-1, 3, 3).mean(1), 3, 0)
        k = np.floor(mid / s).astype(int)
        i = (k[:, 0] * 7 + k[:, 1] * 13 + k[:, 2] * 5 + (k[:, 0] * k[:, 1]) % 3) % 5
        out = greens[i].copy()
        out[:, 2] *= np.clip(0.72 + 0.4 * q[:, 2], 0, 1.1)
        return out
    m.paint('.', camo)
    m.copy('.', 'charge', when=(-1, -1, 1), flags=GLOW | SEE, alpha=90, colour='45b6ff', grow=0.9)
    c = HERE([0, b.hi[1] + 7.2, 0])
    r = np.random.default_rng(8)
    n = 7
    s = 14.6 / n
    face = {(1, 4), (1, 5), (2, 4), (2, 5), (4, 4), (4, 5), (5, 4), (5, 5), (3, 3), (3, 2), (2, 2), (4, 2), (2, 1), (4, 1), (3, 1), (2, 0), (4, 0)}
    cells = []
    for f in range(6):
        for i in range(n):
            for j in range(n):
                if f == 0 and (i, j) in face:
                    continue
                x, y, d = (i - n / 2) * s, (j - n / 2) * s, 7.0 + 0.4 * r.random()
                g = 0.05
                a, b2, c2, e = ((x + g, y + g), (x + s - g, y + g), (x + s - g, y + s - g), (x + g, y + s - g))
                q = tile([a, b2, c2, e], 6.6, d + 0.3, ('3fae3a', '56c44e', '2f8f2f', '6fd666', '48b843', '7de073')[r.integers(6)])
                cells.append(rot(q, 'y', 90 * f) if f < 4 else rot(q, 'x', 90 if f == 4 else -90))
    m.add(move(join(*cells), *c), 'head')
    m.add(move(brick((0, 0, 0), (13.6, 13.6, 13.6), '0c120c', 0.03), *c), 'head')
    m.add(move(brick((0, 0, 0), (16.6, 16.6, 16.6), '45b6ff', 0.05), *c), 'head', name='charge', when=(-1, -1, 1), flags=GLOW | SEE, alpha=90)
    done(m, idle='^Idle$', **FIST)


@character
def void_walker():
    m = kk('void_walker', 'Rogue_Hooded', drop='Crossbow|Throwable|Knife', extra=900)
    h, b = Head(m, 'Head'), Head(m, 'Body')
    m.dye('.', '2a1550', HUE(0.3, 0.55), 1.0).dye('Arm|Leg|Body', '140b26', BROWN, 0.9)
    m.paint('Head', lambda q, p: np.where((SKIN(q) | BROWN(q) | (q[:, 2] < 0.25))[:, None], np.array([[0.75, 0.6, 0.05]]), q))
    for x in (-1, 1):
        m.add(rot(ball((x * 2.6, h.y - 1.2, h.z + h.d * 0.86), (1.35, 0.75, 0.7), 'c77dff', 10), 'z', x * 12, (x * 2.6, h.y - 1, 0)), 'head', flags=GLOW)
    r = np.random.default_rng(12)
    dust = []
    for p in m.get('Body|Arm|Leg|Cape|Head'):
        idx = r.choice(len(p.pos) // 3, 9, replace=False)
        for i in idx:
            at, n = p.pos[i * 3:i * 3 + 3].mean(0), p.nor[i * 3]
            dust.append((at + n * 0.12, p.joints[i * 3], p.weights[i * 3]))
    for at, j, w in dust:
        s = ball(at, r.uniform(0.16, 0.34), ('ffffff', 'b9a2ff', '7ef0ff')[r.integers(3)], 5)
        m.pieces.append(Piece('dust', *s, np.array([j] * len(s[0]), dtype=object), np.tile(w, (len(s[0]), 1)), flags=GLOW))
    m.bone('ring', 'root', (0, 15, 0), 4.0, lambda k: [('z', 18), ('y', 360 * k)])
    m.add(join(ring((0, 15, 0), 14, 0.35, '9d5cff', 30), *[ball((sin(a) * 14, 15, cos(a) * 14), 1.0, 'e0b8ff', 8) for a in range(0, 360, 60)]), 'ring', when=(-1, -1, 1), flags=GLOW)
    done(m, idle='^Idle$', **CAST)


@character
def frog_knight():
    head = grab('astronaut.glb', '^(Head|Neck)', 32, '^Idle$', {'818490': 'ffffff'}, lambda c, p: ~np.any([np.abs(c - hexrgb(x)).max(1) < 0.03 for x in ('a19da9', '5a5a5a', '575757', '323232')], 0))
    m = kk('frog_knight', 'Knight', drop='Offhand|2H_Sword|Badge|Rectangle|Spike|_Head$|Helmet', extra=1500, measure='_(Body|Leg)', height=16.3)
    m.height = 32
    b = Head(m, 'Body')
    lo, hi = head[0].min(0), head[0].max(0)
    k = 17.5 / (hi[0] - lo[0])
    s = move(scale(move(head, *(-(lo + hi) / 2)), k), 0, b.hi[1] + (hi[1] - lo[1]) * k * 0.42, 0.6)
    m.add((s[0], s[1], np.clip(s[2] * 1.55, 0, 1)), 'head')
    m.dye('Body|Arm|Leg', 'b9c6d3', GREY, 0.8).dye('Cape', '2f9e58')
    hh = s[0].max(0)
    m.add(crown((0, hh[1] - 1.6, -1.2), 4.6), 'head')
    done(m)


def grab(file, bones, height, bind, colours=None, test=None, **kw):
    """The part of another model that hangs on some bones, as a shape in that model's own place."""
    m = Model('part', height)
    m.load(os.path.join(QU, file), bind=bind, budget=0, **kw)
    m.map(colours or {}, tol=0.05)
    every = m.pieces
    for p in every:
        p.name = 'x'
    keep = '^(?!(?:' + bones.strip('^').strip('()') + '))'
    m.cut_bones(keep)
    pos, nor, rgb = (np.concatenate([getattr(x, f) for x in every]) for f in ('pos', 'nor', 'rgb'))
    if test:
        k = np.repeat(test(rgb[::3], pos.reshape(-1, 3, 3).mean(1)), 3)
        pos, nor, rgb = pos[k], nor[k], rgb[k]
    return pos, nor, rgb


# skeletons

@character
def skeleton_lord():
    m = kk('skeleton_lord', 'Skeleton_Warrior', drop='Helmet', extra=1100)
    h = Head(m, '_Head$')
    m.dye('Cloak', '5a2a9c').dye('Arm|Leg|Body', '4a4658', GREY, 0.9)
    m.remove('Eyes')
    eyes(m, h, (('4fd8ff', 0), ('6bff9a', 1)), 2.7, -0.12, 1.25)
    m.add(crown((0, h.top - 2.6, h.z - 0.2), h.w * 0.78, tall=1.15), 'head')
    x, y, z = m.at('handslot.r')
    m.add(greatsword((x, y, z), 'c9ced8', '5a2a9c', 'f2b52c'), 'handslot.r')
    for s in (-1, 1):
        for i, (dx, r, hh) in enumerate(((0, 1.8, 7), (1.9, 1.3, 5), (-1.7, 1.2, 4.6))):
            at = m.at('upperarm.l')
            m.add(flame((s * (at[0] + 0.6 + dx), at[1] + 1.4, at[2] + 0.5 * i), r, hh, ('1fbf6a', 'c8ffd9')), f'upperarm.{"l" if s > 0 else "r"}', when=(-1, -1, 1), flags=GLOW)
    done(m, idle='^Idle_Combat$', attack='^1H_Melee_Attack_Chop$')


def eyes(m, h, colours, x, y, r, z=0.86, bone='head'):
    for c, p in colours:
        for s in (-1, 1):
            m.add(ball((s * x, h.y + h.h * y, h.z + h.d * z), (r, r, r * 0.6), c, 10), bone, when=(-1, -1, p), flags=GLOW)


def greatsword(at, blade, grip, guard, glow=None):
    x, y, z = at
    b = rot(slab([(-1.5, 3), (1.5, 3), (1.7, 19), (0, 24), (-1.7, 19)], 0.9, blade, 0.35), 'x', 90)
    b = rot(b, 'z', 90)
    return move(join(b, brick((0, 0, 2.8), (1.6, 7.6, 1.5), guard, 0.25), tube([(0, 0, -4.2), (0, 0, 2.4)], 0.65, grip, 8), ball((0, 0, -4.8), 1.1, guard, 8)), x, y, z)


@character
def reaper():
    m = kk('reaper', 'Skeleton_Rogue', extra=900)
    h = Head(m, '_Head$')
    m.dye('Hood|Cape', '23222e').dye('Body|Arm|Leg', '1b1a24', BROWN, 0.9).dye('Body|Arm|Leg', '33313f', GREY, 0.9).dye('Body', '23222e', HUE(0.8, 0.98), 0.9)
    m.remove('Eyes')
    eyes(m, h, (('ff4242', 0), ('44c8ff', 1)), 2.7, -0.12, 1.2)
    x, y, z = m.at('handslot.r')
    blade = slab([(0, 0), (3.5, 1.4), (8, 1.2), (12.5, -1.2), (16, -6), (12, -3), (7.6, -1.6), (3.4, -1.8), (0, -2.2)], 0.6, 'd7dee6', 0.3)
    scythe = join(tube(resample([(x, y, z - 14), (x, y + 0.5, z), (x, y - 0.4, z + 12), (x, y, z + 21)], 12), 0.7, '4b3527', 8), move(rot(rot(blade, 'y', 90), 'x', 90), x, y + 0.6, z + 20.6), lathe_z((x, y, z + 19), 1.25, 2.6, '3a3a46', 10))
    m.add(scythe, 'handslot.r')
    done(m, **TWO)


@character
def pumpkin_king():
    m = kk('pumpkin_king', 'Skeleton_Mage', drop='Skull|Hat|Eyes|Jaw', extra=1900, measure='_(Body|Leg)', height=16.3)
    m.height = 32
    b = Head(m, 'Body')
    m.dye('Body|Arm|Leg', '3b2a55', HUE(0.8, 0.99), 0.9).dye('Body|Arm|Leg', '6f4a2a', BROWN, 0.8)
    c = (0, b.hi[1] + 6.6, 0)
    wave = lambda a: 0.93 + 0.09 * abs(math.cos(a * 5))
    shell = lathe(c, [(1.2, -6.6), (5.4, -7.0), (8.2, -5.0), (9.5, -1.2), (9.4, 2.4), (7.6, 5.4), (4.2, 6.8), (1.2, 6.1)], 'f07c17', 40, wave=wave)
    rr = np.hypot(shell[0][:, 0], shell[0][:, 2])
    shade = np.clip(0.7 + 0.3 * (np.array([wave(math.atan2(x, z)) for x, z in zip(shell[0][:, 0], shell[0][:, 2])]) - 0.93) / 0.09, 0.6, 1)[:, None]
    m.add((shell[0], shell[1], shell[2] * shade), 'head')
    m.add(tube([(0, c[1] + 5.8, 0), (0.4, c[1] + 8.6, -0.4), (2.0, c[1] + 10.6, -0.6)], [1.5, 0.95, 0.8], '5c7a2c', 7), 'head')
    m.add(crown((0, c[1] + 5.0, 0), 5.0), 'head')
    m.add(join(tube([(1, c[1] + 6.2, 1), (4.4, c[1] + 6.8, 2.6), (6.6, c[1] + 4.6, 4.0)], [0.4, 0.35, 0.2], '5c7a2c', 6)), 'head')
    tri = lambda w, hh, f=1: slab([(-w, 0), (w, 0), (0, hh)] if f > 0 else [(-w, hh), (0, 0), (w, hh)], 1.6, 'ffd23a')
    grin = lambda w, hh, up: slab(zig(w, hh, up), 1.6, 'ffd23a')
    faces = [
        [both_at(move(tri(1.7, 2.7), 3.4, 0.8, 0)), move(tri(0.8, 1.3), 0, -0.9, 0), move(grin(5.6, 1.6, 1.6), 0, -4.0, 0)],
        [both_at(move(rot(slab([(-2, 0), (2, 0), (2, 0.6), (-2, 3)], 1.6, 'ffd23a'), 'z', 0), 3.4, 0.6, 0)), move(grin(5.9, 2.4, 1.0), 0, -4.4, 0)],
        [both_at(move(disc(1.6, 1.6), 3.3, 1.7, 0)), move(disc(2.0, 1.6, 1.3), 0, -3.4, 0)],
        [both_at(move(slab([(-1.9, 0.5), (0, -0.3), (1.9, 0.5), (1.9, 1.1), (0, 0.4), (-1.9, 1.1)], 1.6, 'ffd23a'), 3.4, 1.0, 0)), move(disc(1.0, 1.6), 0, -3.2, 0)],
    ]
    for i, f in enumerate(faces):
        s = join(*f)
        z = np.sqrt(np.clip(1 - (s[0][:, 0] / 9.9) ** 2 - (s[0][:, 1] / 9.5) ** 2, 0.05, 1)) * 9.35
        s = (s[0] + np.stack([np.zeros(len(z)), np.full(len(z), c[1]), z - 0.55], 1), s[1], s[2])
        for p, col in ((0, 'ffc52e'), (1, 'fff2a0')):
            m.add((s[0], s[1], np.tile(hexrgb(col), (len(s[0]), 1))), 'head', when=(-1, i, p), flags=GLOW)
    x, y, z = m.at('handslot.r')
    done(m, **CAST)


def disc(r, d, sy=1.0, colour='ffd23a', n=14):
    return slab([(-math.sin(2 * math.pi * i / n) * r, math.cos(2 * math.pi * i / n) * r * sy) for i in range(n)], d, colour)


def zig(w, h, up, n=6):
    """A jagged grin, curving up at the ends."""
    bend = lambda x: up * (x / w) ** 2 * 1.5
    top = [(x, bend(x) + h * (0.55 if i % 2 else 0.05)) for i, x in enumerate(np.linspace(w, -w, 2 * n + 1))]
    bot = [(x, bend(x) - h * (0.75 if i % 2 == 0 else 0.25)) for i, x in enumerate(np.linspace(-w * 0.86, w * 0.86, 2 * n - 1))]
    return top + bot


