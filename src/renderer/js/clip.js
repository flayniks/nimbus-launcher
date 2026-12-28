// Replay clips: records the Minecraft window into a rolling buffer of encoded video (WebCodecs,
// on the graphics card where it can), and when asked turns the last N seconds into an MP4.
// Nothing touches the disk until a clip is saved, so recording costs no writes, only a little
// encoding work.
//
// The buffer outlives everything that can happen to a window: when it's minimised, resized, put
// full screen (a new window, before Minecraft 1.13) or the encoder gives up, recording goes on in
// a new piece, and a clip that needs several pieces has them joined.
import { Muxer, ArrayBufferTarget } from '../vendor/mp4-muxer/mp4-muxer.mjs';

const QUALITY = {
  normal: { maxWidth: 1280, maxHeight: 720, fps: 30, bitrate: 6_000_000 },
  high: { maxWidth: 1920, maxHeight: 1080, fps: 60, bitrate: 14_000_000 },
};
const SEC = 1_000_000;
const KEY_EVERY = 2 * SEC; // a keyframe every 2 seconds, so a clip can start almost anywhere
const SPARE = 3 * SEC; // kept beyond the clip's length
const GAP = 3 * SEC; // nothing recorded for longer than this (minimised, say) is left out of the clip...
const GAP_SHOWN = SEC / 2; // ...but for this much
const SETTLE = SEC * 0.3; // a window being resized is left to come to rest first
const SMALLEST = 64; // Windows hands out a 1 by 1 picture of a minimised window

let opts = { quality: 'normal', seconds: 30, audio: false };
/** What's recorded, oldest first: { chunks: [{data, type, wall, pt}], config, mux, width, height }. */
const pieces = [];
let live = null; // the window being captured
let sound = null;
let poster = null;
let posterAt = 0;
let lastWall = 0; // when the newest picture was taken...
let lastPt = 0; // ...and its place in the film, which has no long gaps
let badEncoders = 0; // how many of the encoders below have let us down

const now = () => Math.round(performance.now() * 1000);
const pause = (ms) => new Promise((r) => { setTimeout(r, ms); });
const even = (n) => Math.max(2, Math.floor(n / 2) * 2);
const quality = () => QUALITY[opts.quality] || QUALITY.normal;

// -------------------------------------------------------------------- encoders

/** The best encoder this computer has: H.264 on the graphics card, then any H.264, then VP9 and VP8. */
async function pickEncoder(width, height, skip = 0) {
  const q = quality();
  const bitrate = Math.round(q.bitrate * Math.min(1, (width * height) / (q.maxWidth * q.maxHeight) + 0.2));
  const level = width * height > 1280 * 720 || q.fps > 30 ? '2a' : '1f';
  const tries = [
    { codec: `avc1.6400${level}`, mux: 'avc', hardwareAcceleration: 'prefer-hardware', avc: { format: 'avc' } },
    { codec: `avc1.4d00${level}`, mux: 'avc', hardwareAcceleration: 'no-preference', avc: { format: 'avc' } },
    { codec: `avc1.4200${level}`, mux: 'avc', hardwareAcceleration: 'prefer-software', avc: { format: 'avc' } },
    { codec: 'vp09.00.40.08', mux: 'vp9', hardwareAcceleration: 'no-preference' },
  ];
  const good = [];
  for (const { mux, ...t } of tries) {
    const config = { ...t, width, height, bitrate, framerate: q.fps, latencyMode: 'realtime', bitrateMode: 'variable' };
    try {
      if ((await VideoEncoder.isConfigSupported(config)).supported) good.push({ config, mux });
    } catch { /* try the next one */ }
  }
  if (!good.length) throw new Error('This computer can\'t encode video for clips.');
  return good[skip % good.length];
}

async function pickAudioEncoder() {
  const config = { codec: 'opus', sampleRate: 48000, numberOfChannels: 2, bitrate: 128_000 };
  try {
    return (await AudioEncoder.isConfigSupported(config)).supported ? config : null;
  } catch {
    return null;
  }
}

function bytes(chunk) {
  const data = new Uint8Array(chunk.byteLength);
  chunk.copyTo(data);
  return data;
}

// -------------------------------------------------------------------- recording

/** Starts on a window. What's in the buffer already stays. */
async function start({ sourceId }) {
  stopCapture();
  const q = quality();
  const stream = await navigator.mediaDevices.getUserMedia({
    audio: false,
    video: { mandatory: { chromeMediaSource: 'desktop', chromeMediaSourceId: sourceId, maxWidth: q.maxWidth, maxHeight: q.maxHeight, maxFrameRate: q.fps } },
  });
  record(stream.getVideoTracks()[0], sourceId);
  if (opts.audio && !sound && window.clip.platform === 'win32') systemSound().catch(() => {});
}

function record(track, sourceId = null) {
  const cap = { track, sourceId, stopped: false, piece: null, size: '', sizeAt: 0 };
  live = cap;
  // the window closed: the main process looks whether the game has another
  const over = () => {
    if (live !== cap) return;
    stopCapture();
    window.clip.send('ended');
  };
  track.addEventListener('ended', over);
  pump(new MediaStreamTrackProcessor({ track }).readable.getReader(), (frame) => take(cap, frame), cap).then(over);
}

/** A picture of the window. */
async function take(cap, frame) {
  const w = even(frame.displayWidth);
  const h = even(frame.displayHeight);
  if (w < SMALLEST || h < SMALLEST) return;
  const at = now();
  let p = cap.piece;
  const dead = p && (p.broken || p.encoder.state === 'closed');
  if (!p || dead || p.width !== w || p.height !== h) {
    if (p && !dead) {
      const size = `${w}x${h}`;
      if (cap.size !== size) {
        cap.size = size;
        cap.sizeAt = at;
      }
      if (at - cap.sizeAt < SETTLE) return;
    } else if (p && at - p.brokenAt < SEC / 2) {
      return;
    }
    p = await openPiece(cap, w, h);
  }
  cap.size = '';
  if (p.encoder.state !== 'configured' || p.encoder.encodeQueueSize > 4) return; // falling behind: skip a frame
  p.offset = Math.min(p.offset, at - frame.timestamp);
  const key = frame.timestamp - p.lastKey >= KEY_EVERY;
  if (key) p.lastKey = frame.timestamp;
  p.encoder.encode(frame, { keyFrame: key });
  // a small picture of the latest moment, for the clip's poster
  if (at - posterAt > 3 * SEC) {
    posterAt = at;
    createImageBitmap(frame, { resizeWidth: 480, resizeHeight: Math.round(480 * h / w) }).then((b) => { poster?.close?.(); poster = b; }).catch(() => {});
  }
}

async function openPiece(cap, width, height) {
  closePiece(cap.piece);
  const { config, mux } = await pickEncoder(width, height, badEncoders);
  const p = { chunks: [], config: null, mux, width, height, lastKey: -Infinity, offset: Infinity, broken: false, brokenAt: 0, encoder: null };
  p.encoder = new VideoEncoder({
    output: (chunk, meta) => {
      if (meta?.decoderConfig) p.config ||= meta.decoderConfig;
      add(p, chunk);
    },
    error: (err) => {
      // the next picture opens a new piece, with the next encoder
      p.broken = true;
      p.brokenAt = now();
      badEncoders++;
      window.clip.send('error', { error: String(err?.message || err) });
    },
  });
  p.encoder.configure(config);
  cap.piece = p;
  window.clip.send('encoder', { codec: config.codec, width, height });
  return p;
}

function closePiece(p) {
  if (!p) return;
  const { encoder } = p;
  if (encoder.state !== 'configured') return;
  // the last few pictures are still on their way
  encoder.flush().catch(() => {}).finally(() => { try { encoder.close(); } catch { /* closed */ } });
}

function add(p, chunk) {
  if (!p.chunks.length) {
    if (chunk.type !== 'key') return;
    pieces.push(p);
    window.clip.send('recording');
  }
  if (pieces[pieces.length - 1] !== p) return; // a straggler: the next piece has begun
  const wall = Math.max(lastWall + 1, chunk.timestamp + p.offset);
  const since = lastWall ? wall - lastWall : 0;
  lastPt += since > GAP ? GAP_SHOWN : since;
  lastWall = wall;
  p.chunks.push({ data: bytes(chunk), type: chunk.type, wall, pt: lastPt });
  trim();
}

/** Keeps a little more than the clip length, starting on a keyframe. */
function trim() {
  const cutoff = lastPt - opts.seconds * SEC - SPARE;
  while (pieces.length > 1 && pieces[0].chunks[pieces[0].chunks.length - 1].pt < cutoff) pieces.shift();
  const v = pieces[0].chunks;
  let drop = 0;
  for (let i = 0; i < v.length && v[i].pt <= cutoff; i++) if (v[i].type === 'key') drop = i;
  if (drop > 0) v.splice(0, drop);
  if (!sound) return;
  const a = sound.chunks;
  let k = 0;
  while (k < a.length && a[k].wall < v[0].wall - SEC) k++;
  if (k) a.splice(0, k);
}

async function pump(reader, fn, owner) {
  for (;;) {
    const { value, done } = await reader.read().catch(() => ({ done: true }));
    if (done || owner.stopped) {
      value?.close?.();
      reader.cancel().catch(() => {});
      return;
    }
    try {
      await fn(value);
    } catch (err) {
      window.clip.send('error', { error: String(err?.message || err) });
      await pause(500);
    } finally {
      value.close();
    }
  }
}

function stopCapture() {
  const cap = live;
  if (!cap) return;
  live = null;
  cap.stopped = true;
  closePiece(cap.piece);
  cap.track.stop();
}

// -------------------------------------------------------------------- sound

/** Game sound (Windows): the system's own output, as the video's soundtrack. */
async function systemSound() {
  const s = await navigator.mediaDevices.getUserMedia({ audio: { mandatory: { chromeMediaSource: 'desktop' } }, video: { mandatory: { chromeMediaSource: 'desktop', maxWidth: 16, maxHeight: 16, maxFrameRate: 1 } } });
  for (const t of s.getVideoTracks()) t.stop();
  if (s.getAudioTracks()[0]) await listen(s.getAudioTracks()[0]);
}

async function listen(track) {
  const config = await pickAudioEncoder();
  if (!config || sound) {
    track.stop();
    return;
  }
  const me = { track, config, chunks: [], meta: null, offset: Infinity, stopped: false };
  sound = me;
  const over = () => {
    me.stopped = true;
    track.stop();
    if (sound === me && !me.chunks.length) sound = null;
  };
  const encoder = new AudioEncoder({
    output: (chunk, meta) => {
      if (meta?.decoderConfig) me.meta = meta;
      me.chunks.push({ data: bytes(chunk), wall: chunk.timestamp + me.offset, duration: chunk.duration || 20_000 });
    },
    error: over,
  });
  encoder.configure(config);
  track.addEventListener('ended', over);
  await pump(new MediaStreamTrackProcessor({ track }).readable.getReader(), async (data) => {
    // the sound's clock isn't the pictures': both are set by when things arrive
    me.offset = Math.min(me.offset, now() - data.timestamp);
    // nothing to go with (minimised): not kept
    if (encoder.state === 'configured' && encoder.encodeQueueSize < 20 && now() - lastWall < 5 * SEC) encoder.encode(data);
  }, me);
  over();
}

// -------------------------------------------------------------------- saving

function recorded() {
  return pieces.length ? lastPt - pieces[0].chunks[0].pt : 0;
}

/** What the last `seconds` are made of: [{ ...piece, chunks }]. */
function lastSeconds(seconds) {
  const from = lastPt - seconds * SEC;
  const out = [];
  for (const p of pieces) {
    const v = p.chunks;
    if (!p.config || !v.length || v[v.length - 1].pt < from) continue;
    let first = 0;
    for (let i = 0; i < v.length && v[i].pt <= from; i++) if (v[i].type === 'key') first = i;
    out.push({ mux: p.mux, width: p.width, height: p.height, config: p.config, chunks: v.slice(first) });
  }
  return out;
}

const lengthOf = (p) => p.chunks[p.chunks.length - 1].pt - p.chunks[0].pt;

function sameStream(a, b) {
  if (a.mux !== b.mux || a.width !== b.width || a.height !== b.height || a.config.codec !== b.config.codec) return false;
  const [x, y] = [a, b].map((p) => (p.config.description ? new Uint8Array(ArrayBuffer.isView(p.config.description) ? p.config.description.buffer : p.config.description) : new Uint8Array(0)));
  return x.length === y.length && x.every((v, i) => v === y[i]);
}

/** Several pieces as one. When they differ (the window's size changed) they're encoded again, at the size of the biggest. */
async function join(parts) {
  if (parts.every((p) => sameStream(p, parts[0]))) return { ...parts[0], chunks: parts.flatMap((p) => p.chunks) };
  const big = parts.reduce((a, b) => (b.width * b.height > a.width * a.height ? b : a));
  const { width, height } = big;
  const { config, mux } = await pickEncoder(width, height, badEncoders);
  const walls = new Map(parts.flatMap((p) => p.chunks.map((c) => [c.pt, c.wall])));
  const out = { mux, width, height, config: null, chunks: [] };
  let failed = null;
  const encoder = new VideoEncoder({
    output: (chunk, meta) => {
      if (meta?.decoderConfig) out.config ||= meta.decoderConfig;
      out.chunks.push({ data: bytes(chunk), type: chunk.type, pt: chunk.timestamp, wall: walls.get(chunk.timestamp) ?? 0 });
    },
    error: (err) => { failed = err; },
  });
  encoder.configure({ ...config, latencyMode: 'quality' });
  const canvas = new OffscreenCanvas(width, height);
  const ctx = canvas.getContext('2d', { alpha: false });
  let lastKey = -Infinity;
  try {
    for (const p of parts) {
      const decoder = new VideoDecoder({
        output: (frame) => {
          const k = Math.min(width / frame.displayWidth, height / frame.displayHeight);
          const [w, h] = [frame.displayWidth * k, frame.displayHeight * k];
          ctx.fillStyle = '#000';
          ctx.fillRect(0, 0, width, height);
          ctx.drawImage(frame, (width - w) / 2, (height - h) / 2, w, h);
          const fitted = new VideoFrame(canvas, { timestamp: frame.timestamp });
          frame.close();
          const keyFrame = fitted.timestamp - lastKey >= KEY_EVERY;
          if (keyFrame) lastKey = fitted.timestamp;
          if (encoder.state === 'configured') encoder.encode(fitted, { keyFrame });
          fitted.close();
        },
        error: (err) => { failed = err; },
      });
      decoder.configure(p.config);
      for (const c of p.chunks) {
        while (!failed && (decoder.decodeQueueSize > 6 || encoder.encodeQueueSize > 6)) await pause(2);
        if (failed) throw failed;
        decoder.decode(new EncodedVideoChunk({ type: c.type, timestamp: c.pt, data: c.data }));
      }
      await decoder.flush();
      decoder.close();
    }
    await encoder.flush();
  } finally {
    if (encoder.state !== 'closed') encoder.close();
  }
  if (failed) throw failed;
  return out;
}

/** The sound that goes with these pictures, on their clock. */
function soundFor(chunks) {
  if (!sound?.meta) return [];
  const out = [];
  let i = 0;
  for (const a of sound.chunks) {
    if (a.wall < chunks[0].wall) continue;
    while (i + 1 < chunks.length && chunks[i + 1].wall <= a.wall) i++;
    const after = a.wall - chunks[i].wall;
    const next = chunks[i + 1];
    if (after > (next ? next.pt - chunks[i].pt : SEC / 20)) continue; // in a gap, or after the end
    out.push({ data: a.data, duration: a.duration, pt: chunks[i].pt + after });
  }
  return out;
}

function mux({ mux: codec, width, height, config, chunks }, audio) {
  const muxer = new Muxer({
    target: new ArrayBufferTarget(),
    // no frameRate: captured frames don't arrive on an exact grid, and rounding them onto one
    // can put two frames on the same tick
    video: { codec, width, height },
    ...(audio.length ? { audio: { codec: 'opus', numberOfChannels: sound.config.numberOfChannels, sampleRate: sound.config.sampleRate } } : {}),
    fastStart: 'in-memory',
    firstTimestampBehavior: audio.length ? 'cross-track-offset' : 'offset',
  });
  const t0 = chunks[0].pt;
  chunks.forEach((c, i) => {
    const next = chunks[i + 1];
    const duration = next ? next.pt - c.pt : Math.round(SEC / quality().fps);
    muxer.addVideoChunkRaw(c.data, c.type, c.pt - t0, Math.max(1, duration), i === 0 ? { decoderConfig: config } : undefined);
  });
  audio.forEach((a, i) => muxer.addAudioChunkRaw(a.data, 'key', a.pt - t0, a.duration, i === 0 ? sound.meta : undefined));
  muxer.finalize();
  return muxer.target.buffer;
}

/** The last `seconds` as an MP4, and a JPEG poster. Gives what it can: rather a shorter clip or a silent one than none. */
async function save(seconds, wait) {
  const until = performance.now() + wait;
  while (recorded() < SEC && performance.now() < until) await pause(100);
  const parts = lastSeconds(seconds);
  if (!parts.length) throw new Error('Nimbus hasn\'t seen the Minecraft window yet, so there is nothing to save.');
  const longest = parts.reduce((a, b) => (lengthOf(b) > lengthOf(a) ? b : a));
  let film = null;
  let audio = [];
  let data = null;
  let problem = null;
  for (const attempt of [() => join(parts), () => longest]) {
    for (const withSound of [true, false]) {
      try {
        film = await attempt();
        audio = withSound ? soundFor(film.chunks) : [];
        data = mux(film, audio);
        break;
      } catch (err) {
        problem = err;
      }
    }
    if (data) break;
  }
  if (!data) throw problem;
  let picture = null;
  try {
    const c = new OffscreenCanvas(poster.width, poster.height);
    c.getContext('2d').drawImage(poster, 0, 0);
    picture = await (await c.convertToBlob({ type: 'image/jpeg', quality: 0.82 })).arrayBuffer();
  } catch { /* the gallery does without */ }
  return { data, poster: picture, seconds: Math.max(1, Math.round(lengthOf(film) / SEC)), sound: audio.length > 0, codec: film.mux, width: film.width, height: film.height, pieces: parts.length };
}

async function change(settings) {
  const was = opts;
  opts = { ...opts, ...settings };
  if (!opts.audio && sound) {
    sound.stopped = true;
    sound = null;
  }
  // another quality: the same window again, at its new size
  if (live?.sourceId && (was.quality !== opts.quality || (opts.audio && !was.audio))) await start({ sourceId: live.sourceId });
}

window.clip.on(async (msg) => {
  try {
    if (msg.type === 'settings') await change(msg.settings);
    else if (msg.type === 'start') await start(msg);
    else if (msg.type === 'save') window.clip.send('saved', { id: msg.id, ...(await save(msg.seconds || opts.seconds, msg.wait || 0)) });
  } catch (err) {
    window.clip.send(msg.type === 'start' ? 'ended' : 'error', { id: msg.id, error: String(err?.message || err) });
  }
});
window.nimbusClip = { record, listen }; // for the tests
window.clip.send('ready');
