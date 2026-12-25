// Player models with real skeletons: reads the .rig files tools/cosmetics/rigs makes and moves them.
// Nimbus Core does the same sums in Rig.java, so a model looks the same in the launcher and in game.

const LOCAL = 10; // tx ty tz, qx qy qz qw, sx sy sz per bone

/** Reads an unpacked .rig (see write() in tools/cosmetics/rigs/rig.py for the layout). */
export function parseRig(buffer) {
  const d = new DataView(buffer);
  if (d.getUint32(0, false) !== 0x4e524731) throw new Error('not a rig'); // NRG1
  let o = 4;
  const u8 = () => d.getUint8(o++);
  const f32 = () => { o += 4; return d.getFloat32(o - 4, true); };
  const nb = u8(); const nc = u8(); const ng = u8(); const head = u8();
  const nv = d.getUint32(o, true); const nt = d.getUint32(o + 4, true); o += 8;
  const height = f32();
  const parent = new Int16Array(nb); const upper = new Uint8Array(nb); const inv = new Float32Array(nb * 12);
  for (let b = 0; b < nb; b++) {
    const p = u8();
    parent[b] = p === 255 ? -1 : p;
    upper[b] = u8() & 1;
    for (let k = 0; k < 12; k++) inv[b * 12 + k] = f32();
  }
  const groups = [];
  for (let g = 0; g < ng; g++) {
    groups.push({ start: d.getUint32(o, true), count: d.getUint32(o + 4, true), w: [d.getInt8(o + 8), d.getInt8(o + 9), d.getInt8(o + 10)], flags: d.getUint8(o + 11), alpha: d.getUint8(o + 12) });
    o += 13;
  }
  const pos = new Float32Array(nv * 3); const nor = new Float32Array(nv * 3); const rgb = new Uint8Array(nv * 3);
  const joint = new Uint8Array(nv * 3); const weight = new Float32Array(nv * 3);
  for (let i = 0; i < nv * 3; i++, o += 2) pos[i] = d.getInt16(o, true) / 256;
  for (let i = 0; i < nv * 3; i++) nor[i] = d.getInt8(o++) / 127;
  for (let i = 0; i < nv * 3; i++) rgb[i] = u8();
  for (let i = 0; i < nv * 3; i++) joint[i] = u8();
  for (let i = 0; i < nv; i++) {
    weight[i * 3] = u8() / 255;
    weight[i * 3 + 1] = u8() / 255;
    weight[i * 3 + 2] = Math.max(0, 1 - weight[i * 3] - weight[i * 3 + 1]);
  }
  const tri = new Uint16Array(nt * 3);
  for (let i = 0; i < nt * 3; i++, o += 2) tri[i] = d.getUint16(o, true);
  const clips = new Map();
  for (let c = 0; c < nc; c++) {
    let name = '';
    for (let n = u8(); n > 0; n--) name += String.fromCharCode(u8());
    const dur = f32(); const frames = d.getUint16(o, true); o += 2;
    const loop = u8() === 1; const speed = f32();
    const data = new Float32Array(frames * nb * LOCAL);
    for (let b = 0; b < nb; b++) {
      const mask = u8();
      for (const [bit, at, size, div] of [[1, 3, 4, 32767], [2, 0, 3, 256], [4, 7, 3, 4096]]) {
        const n = mask & bit ? frames : 1;
        for (let f = 0; f < frames; f++) {
          const from = o + (n === 1 ? 0 : f) * size * 2;
          for (let k = 0; k < size; k++) data[(f * nb + b) * LOCAL + at + k] = d.getInt16(from + k * 2, true) / div;
        }
        o += n * size * 2;
      }
    }
    clips.set(name, { name, dur, frames, loop, speed, data });
  }
  return { nb, nv, nt, head: head === 255 ? -1 : head, height, parent, upper, inv, groups, pos, nor, rgb, joint, weight, tri, clips };
}

/** What a model without some clip plays instead. */
const INSTEAD = { sneakwalk: 'walk', sneak: 'idle', run: 'walk', walk: 'idle', jump: 'fall', fall: 'idle', swim: 'run', glide: 'fall', sit: 'idle', sleep: 'idle' };

export function clipOf(rig, name) {
  for (let n = name; n; n = INSTEAD[n]) if (rig.clips.has(n)) return rig.clips.get(n);
  return rig.clips.values().next().value;
}

const FADE = 0.16; // seconds from one clip to the next

/** One player's model in motion. */
export class RigMotion {
  constructor(rig) {
    this.rig = rig;
    this.clip = null;
    this.time = 0;
    this.fade = 1;
    this.air = 0;
    this.over = null; // a swing or a flinch on top: { clip, t }
    this.swung = 0;
    this.flinched = false;
    this.pose = new Float32Array(rig.nb * LOCAL);
    this.from = new Float32Array(rig.nb * LOCAL);
    this.tmp = new Float32Array(rig.nb * LOCAL);
    this.world = new Float32Array(rig.nb * 12);
    this.skin = new Float32Array(rig.nb * 12);
    this.outPos = new Float32Array(rig.nv * 3);
    this.outNor = new Float32Array(rig.nv * 3);
  }

  /** Which clip fits what the player is doing. */
  static state(s, air) {
    if (s.sleep) return 'sleep';
    if (s.glide) return 'glide';
    if (s.swim) return 'swim';
    if (s.sit) return 'sit';
    if (s.air && (s.vy > 0.1 || air > 0.12)) return s.vy > 0 ? 'jump' : 'fall';
    const moving = s.move > 0.25;
    if (s.crouch) return moving ? 'sneakwalk' : 'sneak';
    return moving ? 'walk' : 'idle';
  }

  /** Walk or run: whichever clip has to be sped up or slowed down least to keep the feet from sliding. */
  gait(move) {
    const walk = clipOf(this.rig, 'walk'); const run = clipOf(this.rig, 'run');
    if (!walk.speed || !run.speed) return move > 5 ? 'run' : 'walk';
    const off = (c) => Math.abs(Math.log(move / c.speed)) * (this.clip === c ? 0.85 : 1);
    return off(run) < off(walk) ? 'run' : 'walk';
  }

  /**
   * Moves on by dt seconds. s: { move: blocks a second along the ground, back: whether that's backwards, vy,
   * air, crouch, swim, glide, sit, sleep, attack: 0..1 of a swing, hurt, yaw, pitch: where the head looks
   * against the body (degrees) }.
   */
  step(s, dt) {
    const { rig } = this;
    this.air = s.air ? this.air + dt : 0;
    let want = RigMotion.state(s, this.air);
    if (want === 'walk') want = this.gait(s.move);
    // once off the ground the leap plays out before the fall takes over
    if (want === 'fall' && this.clip?.name === 'jump' && this.time < this.clip.dur) want = 'jump';
    const clip = clipOf(rig, want);
    if (clip !== this.clip) {
      const first = !this.clip;
      this.from.set(this.pose);
      // walking into running keeps the feet where they are in the step
      this.time = this.clip && this.clip.speed && clip.speed ? (this.time / this.clip.dur) * clip.dur : 0;
      this.clip = clip;
      this.fade = first ? 1 : 0;
    }
    this.time += dt * (clip.speed > 0 ? Math.max(0.5, Math.min(2.2, s.move / clip.speed)) * (s.back ? -1 : 1) : 1);
    if (clip.loop) this.time = ((this.time % clip.dur) + clip.dur) % clip.dur;
    else this.time = Math.min(this.time, clip.dur);
    this.fade = Math.min(1, this.fade + dt / FADE);
    sample(rig, clip, this.time, this.pose);
    if (this.fade < 1) blend(rig, this.from, this.pose, smooth(this.fade), this.pose, null);

    if (s.attack > 0 && (this.swung === 0 || s.attack < this.swung) && (!this.over || this.over.clip.name !== 'attack' || this.over.t > this.over.clip.dur * 0.55)) {
      if (rig.clips.has('attack')) this.over = { clip: rig.clips.get('attack'), t: 0 };
    } else if (s.hurt && !this.flinched && rig.clips.has('hit') && !this.over) this.over = { clip: rig.clips.get('hit'), t: 0 };
    this.swung = s.attack;
    this.flinched = !!s.hurt;
    if (this.over) {
      const { over } = this;
      over.t += dt;
      if (over.t >= over.clip.dur) this.over = null;
      else {
        sample(rig, over.clip, over.t, this.tmp);
        const k = Math.min(1, over.t / 0.07, (over.clip.dur - over.t) / 0.16);
        // standing still the whole body goes with it; otherwise the legs carry on
        blend(rig, this.pose, this.tmp, smooth(Math.max(0, k)), this.pose, this.clip.name === 'idle' ? null : rig.upper);
      }
    }
    this.place(s.yaw || 0, s.pitch || 0);
  }

  /** The bone that moves the skin nearest to a point of the resting model (what a spark or a flame sits on). */
  static boneAt(rig, [x, y, z]) {
    let best = 1e9; let bone = 0;
    for (let i = 0; i < rig.nv * 3; i += 3) {
      const d = (rig.pos[i] - x) ** 2 + (rig.pos[i + 1] - y) ** 2 + (rig.pos[i + 2] - z) ** 2;
      if (d < best) { best = d; bone = rig.joint[i]; }
    }
    return bone;
  }

  /** Local poses to one matrix per bone, with the head turned to where the player looks. */
  place(yaw, pitch) {
    const { rig, pose, world, skin } = this;
    const m = new Float32Array(12);
    for (let b = 0; b < rig.nb; b++) {
      const p = b * LOCAL;
      const x = pose[p + 3]; const y = pose[p + 4]; const z = pose[p + 5]; const w = pose[p + 6];
      const sx = pose[p + 7]; const sy = pose[p + 8]; const sz = pose[p + 9];
      m[0] = (1 - 2 * (y * y + z * z)) * sx; m[1] = 2 * (x * y - z * w) * sy; m[2] = 2 * (x * z + y * w) * sz; m[3] = pose[p];
      m[4] = 2 * (x * y + z * w) * sx; m[5] = (1 - 2 * (x * x + z * z)) * sy; m[6] = 2 * (y * z - x * w) * sz; m[7] = pose[p + 1];
      m[8] = 2 * (x * z - y * w) * sx; m[9] = 2 * (y * z + x * w) * sy; m[10] = (1 - 2 * (x * x + y * y)) * sz; m[11] = pose[p + 2];
      if (rig.parent[b] < 0) world.set(m, b * 12);
      else mul(world, rig.parent[b] * 12, m, 0, world, b * 12);
      if (b === rig.head && (yaw || pitch)) turn(world, b * 12, Math.max(-70, Math.min(70, yaw)) * 0.85, Math.max(-60, Math.min(60, pitch)) * 0.8);
      mul(world, b * 12, rig.inv, b * 12, skin, b * 12);
    }
  }

  /** The skin over the bones: positions and normals of every vertex, in pixels. */
  deform() {
    const { rig, skin, outPos, outNor } = this;
    const m = new Float32Array(12);
    for (let v = 0; v < rig.nv; v++) {
      const i = v * 3;
      const a = rig.joint[i] * 12; const b = rig.joint[i + 1] * 12; const c = rig.joint[i + 2] * 12;
      const wa = rig.weight[i]; const wb = rig.weight[i + 1]; const wc = rig.weight[i + 2];
      if (wa > 0.996) for (let k = 0; k < 12; k++) m[k] = skin[a + k];
      else for (let k = 0; k < 12; k++) m[k] = skin[a + k] * wa + skin[b + k] * wb + skin[c + k] * wc;
      const x = rig.pos[i]; const y = rig.pos[i + 1]; const z = rig.pos[i + 2];
      outPos[i] = m[0] * x + m[1] * y + m[2] * z + m[3];
      outPos[i + 1] = m[4] * x + m[5] * y + m[6] * z + m[7];
      outPos[i + 2] = m[8] * x + m[9] * y + m[10] * z + m[11];
      const nx = rig.nor[i]; const ny = rig.nor[i + 1]; const nz = rig.nor[i + 2];
      const ox = m[0] * nx + m[1] * ny + m[2] * nz;
      const oy = m[4] * nx + m[5] * ny + m[6] * nz;
      const oz = m[8] * nx + m[9] * ny + m[10] * nz;
      const l = Math.sqrt(ox * ox + oy * oy + oz * oz) || 1;
      outNor[i] = ox / l; outNor[i + 1] = oy / l; outNor[i + 2] = oz / l;
    }
  }
}

const smooth = (k) => k * k * (3 - 2 * k);

/** A clip's pose at a time, between its frames. */
function sample(rig, clip, time, out) {
  const n = rig.nb * LOCAL;
  const f = Math.max(0, Math.min(1, time / clip.dur)) * (clip.frames - 1);
  const a = Math.floor(f);
  const b = Math.min(clip.frames - 1, a + 1);
  mix(clip.data, a * n, clip.data, b * n, f - a, out, rig.nb, null);
}

function blend(rig, a, b, k, out, only) {
  mix(a, 0, b, 0, k, out, rig.nb, only);
}

function mix(a, ao, b, bo, k, out, nb, only) {
  for (let i = 0; i < nb; i++) {
    const o = i * LOCAL;
    const t = only && !only[i] ? 0 : k;
    const p = ao + o; const q = bo + o;
    const dot = a[p + 3] * b[q + 3] + a[p + 4] * b[q + 4] + a[p + 5] * b[q + 5] + a[p + 6] * b[q + 6];
    const s = dot < 0 ? -t : t;
    const x = a[p + 3] * (1 - t) + b[q + 3] * s; const y = a[p + 4] * (1 - t) + b[q + 4] * s;
    const z = a[p + 5] * (1 - t) + b[q + 5] * s; const w = a[p + 6] * (1 - t) + b[q + 6] * s;
    const l = Math.sqrt(x * x + y * y + z * z + w * w) || 1;
    for (let c = 0; c < 3; c++) out[o + c] = a[p + c] * (1 - t) + b[q + c] * t;
    out[o + 3] = x / l; out[o + 4] = y / l; out[o + 5] = z / l; out[o + 6] = w / l;
    for (let c = 7; c < 10; c++) out[o + c] = a[p + c] * (1 - t) + b[q + c] * t;
  }
}

/** out = a x b for 3x4 matrices kept in rows. */
function mul(a, i, b, j, out, o) {
  for (let r = 0; r < 12; r += 4) {
    const x = a[i + r]; const y = a[i + r + 1]; const z = a[i + r + 2]; const w = a[i + r + 3];
    out[o + r] = x * b[j] + y * b[j + 4] + z * b[j + 8];
    out[o + r + 1] = x * b[j + 1] + y * b[j + 5] + z * b[j + 9];
    out[o + r + 2] = x * b[j + 2] + y * b[j + 6] + z * b[j + 10];
    out[o + r + 3] = x * b[j + 3] + y * b[j + 7] + z * b[j + 11] + w;
  }
}

/** Turns a bone where it stands: yaw about the model's up, then pitch about its side. */
function turn(m, o, yaw, pitch) {
  const cy = Math.cos((yaw * Math.PI) / 180); const sy = Math.sin((yaw * Math.PI) / 180);
  const cp = Math.cos((pitch * Math.PI) / 180); const sp = Math.sin((pitch * Math.PI) / 180);
  for (let c = 0; c < 3; c++) {
    const x = m[o + c]; const y = m[o + 4 + c]; const z = m[o + 8 + c];
    const y1 = cp * y - sp * z; const z1 = sp * y + cp * z;
    m[o + c] = cy * x + sy * z1;
    m[o + 4 + c] = y1;
    m[o + 8 + c] = -sy * x + cy * z1;
  }
}
