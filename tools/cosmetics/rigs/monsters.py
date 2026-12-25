"""Clips of Quaternius' monsters, flyers and animals, and what Nimbus adds to them."""


def big(m, attack='^Punch$', arate=1.5, idle='^Idle$', walk='^Walk$', run='^Run$', hit='^HitReact$', fall='^Jump_Idle$', jump='^Jump$', fallpart=(0.0, 1.0), sleep=None):
    """The big two-legged ones: their feet hang on the root, not on the legs."""
    m.head = 'Head'
    m.clip('idle', idle, fps=12)
    m.clip('walk', walk, fps=20)
    m.clip('run', run, fps=24)
    m.clip('jump', jump, loop=False, rate=1.5, end=0.6)
    m.clip('fall', fall, fps=12, start=fallpart[0], end=fallpart[1])

    def low(k, p):
        for b in ('Body', 'Hips'):
            if b in p.world and m.parent[b] in ('Root', None):
                for c in p._below(b) & p.world.keys():
                    p.world[c].translation.y -= m.height * 0.05
        p.turn('Abdomen', 'x', 24)
        p.turn('Head', 'x', -16)
    m.clip('sneak', idle, fps=8, edit=low)
    m.clip('sneakwalk', walk, fps=16, edit=low)
    m.clip('attack', attack, loop=False, fps=24, rate=arate)
    if hit:
        m.clip('hit', hit, loop=False, fps=20, rate=1.4)

    def seat(k, p):
        for s, d in (('L', 1), ('R', -1)):
            p.turn(f'UpperLeg.{s}', 'x', -82, f'Foot.{s}')
            p.turn(f'UpperLeg.{s}', 'y', 14 * d, f'Foot.{s}')
        p.move(0, 1.2 - p.y('UpperLeg.L') + m.height * 0.05, 0)
    m.clip('sit', idle, fps=8, edit=seat)
    m.clip('sleep', sleep or idle, fps=6, rate=0.7, edit=lambda k, p: p.tip('x', -88, m.height * 0.2, m.height * 0.45))

    def fly(k, p):
        p.turn('Head', 'x', -45)
        p.tip('x', 78, m.height * 0.3, -m.height * 0.45)
    m.clip('swim', run, fps=16, rate=0.7, edit=fly)

    def soar(k, p):
        for s, d in (('L', 1), ('R', -1)):
            p.turn(f'UpperArm.{s}', 'z', 42 * d)
        fly(k, p)
    m.clip('glide', fall, fps=10, start=fallpart[0], end=fallpart[1], edit=soar)
    return m.settle()


def flyer(m, attack='^Headbutt$', arate=1.4, lift=3.0):
    """Ghosts and dragons float; their own fast flight does for running, swimming and gliding."""
    m.head = 'Head'
    up = lambda k, p: p.move(0, lift, 0)
    m.clip('idle', '^Flying_Idle$', fps=14, edit=up)
    m.clip('walk', '^Flying_Idle$', fps=14, edit=lambda k, p: p.tip('x', 9, lift, 0))
    for n in ('run', 'swim', 'glide'):
        m.clip(n, '^Fast_Flying$', fps=20, edit=up)
    m.clip('jump', '^Fast_Flying$', fps=20, edit=lambda k, p: p.tip('x', -14, lift, 0))
    m.clip('fall', '^Flying_Idle$', fps=14, rate=1.6, edit=up)
    m.clip('sneak', '^Flying_Idle$', fps=12, edit=lambda k, p: p.tip('x', 14, 0.5, 0))
    m.clip('attack', attack, loop=False, fps=24, rate=arate, edit=up)
    m.clip('hit', '^HitReact$', loop=False, fps=20, rate=1.4, edit=up)
    m.clip('sleep', '^Flying_Idle$', fps=8, rate=0.5, edit=lambda k, p: p.move(0, 0.4, 0))
    # they hover instead of stepping, so their clips run at one speed
    m.clips = [(*c[:4], 0.0) for c in m.clips]
    return m


def beast(m, walk='^Walk', run='^Gallop$', idle='^Idle(_Animal.*)?$', jump='^Gallop_Jump$', attack='^Attack$', hit='^Idle_HitReact_Left$', head='Head', neck=None, wspeed=None, rspeed=None):
    """Animals on four legs."""
    m.head = head
    m.clip('idle', idle, fps=10)
    m.clip('walk', walk, fps=20, speed=wspeed)
    m.clip('run', run, fps=24, speed=rspeed)
    m.clip('jump', jump, loop=False, fps=20, start=0.15, end=0.5)
    m.clip('fall', jump, fps=12, start=0.45, end=0.5)
    down = lambda k, p: (p.turn(neck, 'x', 26) if neck else None, p.turn(head, 'x', -12), p.move(0, -m.height * 0.03, 0))
    m.clip('sneak', idle, fps=8, edit=down)
    m.clip('sneakwalk', walk, fps=16, edit=down, speed=wspeed)
    m.clip('attack', attack, loop=False, fps=24, rate=1.4)
    if hit:
        m.clip('hit', hit, loop=False, fps=20, rate=1.4)
    m.clip('sleep', idle, fps=6, rate=0.6, edit=lambda k, p: p.tip('z', 86, m.height * 0.2, 0).move(m.height * 0.4, 0, 0))
    m.clip('glide', jump, fps=8, start=0.45, end=0.5)
    m.settle()
    m.clip('swim', walk, fps=16, rate=1.3, edit=lambda k, p: (p.turn(neck, 'x', -22) if neck else None, p.move(0, -m.height * 0.12, 0)))
    m.clips = [(*c[:4], 0.0) if c[0] == 'swim' else c for c in m.clips]
    return m


def blob(m, idle, walk, attack, hit=None, jump=None, head='Head', wrate=1.0):
    """Slimes: they hop along."""
    m.head = head
    m.clip('idle', idle, fps=12)
    m.clip('walk', walk, fps=20, speed=0.0, rate=wrate)
    m.clip('run', walk, fps=24, speed=0.0, rate=wrate * 1.5)
    m.clips = [(*c[:4], 0.0) for c in m.clips]
    m.clip('sneak', idle, fps=8, edit=lambda k, p: squash(p, 0.82))
    m.clip('fall', idle, fps=10, rate=1.5, edit=lambda k, p: squash(p, 1.12))
    if jump:
        m.clip('jump', jump, loop=False, fps=20, rate=1.4, end=0.6)
    m.clip('attack', attack, loop=False, fps=24, rate=1.5)
    if hit:
        m.clip('hit', hit, loop=False, fps=20, rate=1.5)
    m.clip('sleep', idle, fps=8, rate=0.5, edit=lambda k, p: squash(p, 0.7))
    return m


def squash(p, k):
    from mathutils import Matrix
    w = 1 / k ** 0.5
    s = Matrix.Diagonal((w, k, w, 1))
    for b in p.world:
        p.world[b] = s @ p.world[b]
