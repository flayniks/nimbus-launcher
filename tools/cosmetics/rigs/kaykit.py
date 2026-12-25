"""Clips every KayKit character shares, and the ones Nimbus adds: sneaking, swimming, gliding, riding, sleeping."""
import math


def crouch(k, p, walk=False):
    before = min(p.y('foot.l'), p.y('foot.r'))
    for s in 'lr':
        p.turn(f'upperleg.{s}', 'x', -38)
        p.turn(f'lowerleg.{s}', 'x', 62)
        p.turn(f'foot.{s}', 'x', -24)
    p.turn('spine', 'x', 26)
    p.turn('head', 'x', -20)
    p.move(0, before - min(p.y('foot.l'), p.y('foot.r')), 0)


def swim(m):
    """A front crawl: arms round and round, legs kicking (the game lays the model flat)."""
    def fn(k, p):
        for s, off in (('l', 0.0), ('r', 0.5)):
            a = 360 * ((k + off) % 1)
            # from the T-pose: arms along the body, then round from the shoulder
            p.turn(f'upperarm.{s}', 'z', -78 if s == 'l' else 78)
            p.turn(f'upperarm.{s}', 'x', -a)
            p.turn(f'lowerarm.{s}', 'x', -25 - 25 * math.sin(math.radians(a)))
            kick = 22 * math.sin(2 * math.pi * (k * 3 + off))
            p.turn(f'upperleg.{s}', 'x', kick)
            p.turn(f'lowerleg.{s}', 'x', 14 + 12 * math.sin(2 * math.pi * (k * 3 + off) - 0.9))
            p.turn(f'foot.{s}', 'x', 40)
        p.turn('chest', 'y', 12 * math.sin(2 * math.pi * k))
        p.turn('head', 'x', -46)
        p.turn('head', 'y', -12 * math.sin(2 * math.pi * k))
        p.tip('x', 80, 9, -m.height * 0.45)
    m.put('swim', m.edit(m.still(25), fn), 1.25)


def glide(m):
    def fn(k, p):
        w = math.sin(2 * math.pi * k)
        for s, d in (('l', -1), ('r', 1)):
            p.turn(f'upperarm.{s}', 'z', d * (22 + 4 * w))
            p.turn(f'upperarm.{s}', 'y', d * -22)
            p.turn(f'lowerarm.{s}', 'y', d * -10)
            p.turn(f'upperleg.{s}', 'x', 6 + 3 * w * d)
            p.turn(f'lowerleg.{s}', 'x', 10)
            p.turn(f'foot.{s}', 'x', 45)
        p.turn('head', 'x', -50)
        p.tip('x', 80, 9, -m.height * 0.45)
    m.put('glide', m.edit(m.still(13), fn), 1.6)


def clips(m, idle='^Idle$', attack='^1H_Melee_Attack_Slice_Diagonal$', walk='^Walking_A$', run='^Running_A$', arate=1.7):
    m.head = 'head'
    m.clip('idle', idle, fps=12)
    m.clip('walk', walk, fps=20)
    m.clip('run', run, fps=24)
    m.clip('jump', '^Jump_Start$', loop=False, rate=1.4)
    m.clip('fall', '^Jump_Idle$', fps=12)
    m.clip('sneak', idle, fps=8, edit=crouch)
    m.clip('sneakwalk', walk, fps=16, edit=crouch)
    m.clip('sit', '^Sit_Floor_Idle$', fps=8)
    m.clip('sleep', '^Lie_Idle$', fps=6)
    m.clip('attack', attack, loop=False, fps=24, rate=arate)
    m.clip('hit', '^Hit_A$', loop=False, fps=20, rate=1.3)
    swim(m)
    glide(m)
    return m.settle()


ADV = 'kaykit-character-pack-adventures-1.0/addons/kaykit_character_pack_adventures/Characters/gltf/'
SKE = 'kaykit-character-pack-skeletons-1.0/addons/kaykit_character_pack_skeletons/Characters/gltf/'
