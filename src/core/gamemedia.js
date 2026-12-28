'use strict';
// The gallery inside the game. Nimbus Core draws it; everything that takes work happens here, so it's the same on
// every Minecraft version and costs the game little: pictures are read, scaled and handed over as plain pixels, and
// clips play in a hidden window (src/renderer/js/movie.js) whose pictures are passed on while the sound comes from
// the launcher. All of it goes over the local bridge in lan.js.
//
//   GET  gallery            { shots: [...], clips: [...] }
//   GET  picture?id&w&h     two numbers (width, height) and the pixels: red, green, blue, alpha
//   GET  head?uuid&size     the same for a player's head
//   GET  movie?id&w&h       a stream of records, see RECORD
//   POST movie-do           { play, seek, volume }
//   POST gallery-do         { id, what: 'delete' | 'show' | 'copy' }
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { Readable } = require('stream');

const fsp = fs.promises;
/** What gallery files are served to the launcher's own pages through; `corsEnabled` lets movie.js read its pictures. */
const MEDIA_SCHEME = { scheme: 'nimbus-media', privileges: { standard: true, secure: true, supportFetchAPI: true, stream: true, corsEnabled: true } };
const MEDIA_TYPES = { '.png': 'image/png', '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg', '.mp4': 'video/mp4', '.webm': 'video/webm' };

const LONGEST = 4096;
/** Films are passed on no bigger than this: past it, moving the pixels costs more than they add. */
const FILM = { w: 1280, h: 720 };
/** One record: width, height, flags (1 paused, 2 at the end, 4 trouble), time and length in ms; then the pixels, if any. */
const RECORD = 20;
const PAUSED = 1;
const ENDED = 2;
const TROUBLE = 4;

const size = (v, most = LONGEST) => Math.max(1, Math.min(most, Math.round(Number(v)) || 1));

/** Electron's bitmaps are blue, green, red, alpha. */
function toRGBA(bitmap) {
  const px = new Uint32Array(bitmap.buffer.slice(bitmap.byteOffset, bitmap.byteOffset + bitmap.length));
  for (let i = 0; i < px.length; i++) {
    const v = px[i];
    px[i] = (v & 0xff00ff00) | ((v & 0xff) << 16) | ((v >>> 16) & 0xff);
  }
  return Buffer.from(px.buffer);
}

function pixels(img) {
  const { width, height } = img.getSize();
  const head = Buffer.alloc(8);
  head.writeInt32BE(width, 0);
  head.writeInt32BE(height, 4);
  return Buffer.concat([head, toRGBA(img.toBitmap())]);
}

class GameMedia {
  /**
   * @param {object} opts
   * @param {import('./gallery').Gallery} opts.gallery
   * @param {object} opts.electron BrowserWindow, ipcMain, nativeImage
   * @param {string} opts.cache a folder for small copies
   * @param {object} opts.act { remove(file), show(file), copy(file) }
   * @param {typeof fetch} [opts.fetch]
   */
  constructor({ gallery, electron, cache, act, fetch: get = fetch }) {
    Object.assign(this, { gallery, electron, cache, act, get });
    this.movies = new Map(); // instance id -> Movie
    this.heads = new Map();
    electron.ipcMain.on('movie:event', (e, msg, data) => {
      for (const m of this.movies.values()) if (m.win?.webContents === e.sender) m.event(msg, data);
    });
  }

  /** What lan.js answers on the bridge. */
  actions() {
    return {
      gallery: () => this.list(),
      picture: ({ query, res }) => this.picture(query, res),
      head: ({ query, res }) => this.head(query, res),
      movie: ({ game, query, res }) => this.movie(game, query, res),
      'movie-do': ({ game, body }) => { this.movies.get(game)?.do(body); return { ok: true }; },
      'gallery-do': ({ body }) => this.do(body),
    };
  }

  // ------------------------------------------------------------------ what there is

  async list() {
    const [shots, clips] = await Promise.all([this.gallery.screenshots(), this.gallery.clips()]);
    return {
      shots: shots.slice(0, 3000).map((s) => ({ id: `shot/${encodeURIComponent(s.instanceId)}/${encodeURIComponent(s.name)}`, name: s.name.replace(/\.\w+$/, ''), from: s.instance, time: Math.round(s.time), size: s.size })),
      clips: clips.slice(0, 3000).map((c) => ({ id: `clip/${encodeURIComponent(c.name)}`, name: c.label, from: c.instance || '', time: Math.round(c.time), size: c.size })),
    };
  }

  /** The file behind one of those ids; only ever something in the gallery. */
  file(id, kind = null) {
    const [k, ...parts] = String(id || '').split('/');
    let file = null;
    try {
      file = ['shot', 'clip'].includes(k) ? this.gallery.resolve(kind && k === 'clip' ? kind : k, parts) : null;
    } catch { /* not one of ours */ }
    if (!file) throw new Error('That is not in the gallery.');
    return file;
  }

  /** Serves a gallery file to the launcher's pages, with byte ranges so clips can be scrubbed through. */
  async respond(req) {
    const u = new URL(req.url);
    const [kind, ...parts] = u.pathname.split('/').filter(Boolean);
    const file = this.gallery.resolve(kind, parts);
    if (!file) return new Response('Not found', { status: 404 });
    let st;
    try { st = await fsp.stat(file); } catch { return new Response('Not found', { status: 404 }); }
    if (kind === 'thumb') {
      const buf = await this.thumb(file);
      if (!buf) return new Response('Not an image', { status: 415 });
      return new Response(buf, { headers: { 'content-type': 'image/jpeg', 'cache-control': 'max-age=3600' } });
    }
    const common = { 'content-type': MEDIA_TYPES[path.extname(file).toLowerCase()] || 'application/octet-stream', 'accept-ranges': 'bytes', 'access-control-allow-origin': '*' };
    const range = /bytes=(\d*)-(\d*)/.exec(req.headers.get('range') || '');
    if (range && st.size) {
      const start = range[1] ? Number(range[1]) : Math.max(0, st.size - Number(range[2] || 0));
      const end = range[1] && range[2] ? Math.min(Number(range[2]), st.size - 1) : st.size - 1;
      if (start > end || start >= st.size) return new Response(null, { status: 416, headers: { 'content-range': `bytes */${st.size}` } });
      return new Response(Readable.toWeb(fs.createReadStream(file, { start, end })), {
        status: 206,
        headers: { ...common, 'content-length': String(end - start + 1), 'content-range': `bytes ${start}-${end}/${st.size}` },
      });
    }
    return new Response(Readable.toWeb(fs.createReadStream(file)), { headers: { ...common, 'content-length': String(st.size) } });
  }

  // ------------------------------------------------------------------ pictures

  /** A small copy of a screenshot, made once. */
  async thumb(file) {
    const st = await fsp.stat(file);
    const key = crypto.createHash('sha1').update(`${file}:${st.mtimeMs}`).digest('hex');
    const kept = path.join(this.cache, 'thumbs', `${key}.jpg`);
    let buf = await fsp.readFile(kept).catch(() => null);
    if (!buf) {
      const img = this.electron.nativeImage.createFromPath(file);
      if (img.isEmpty()) return null;
      buf = img.resize({ width: Math.min(480, img.getSize().width), quality: 'good' }).toJPEG(82);
      await fsp.mkdir(path.dirname(kept), { recursive: true });
      await fsp.writeFile(kept, buf).catch(() => {});
    }
    return buf;
  }

  /** `fill`: cut to fill w by h exactly. Otherwise as big as fits into it, and never bigger than it is. */
  scaled(img, w, h, fill) {
    const from = img.getSize();
    if (!from.width || !from.height) throw new Error('Could not read that picture.');
    let out = img;
    if (fill) {
      const k = Math.min(from.width / w, from.height / h);
      const cw = Math.max(1, Math.min(from.width, Math.round(w * k)));
      const ch = Math.max(1, Math.min(from.height, Math.round(h * k)));
      out = img.crop({ x: Math.floor((from.width - cw) / 2), y: Math.floor((from.height - ch) / 2), width: cw, height: ch });
      return out.resize({ width: w, height: h, quality: 'good' });
    }
    const k = Math.min(1, w / from.width, h / from.height);
    return k < 1 ? out.resize({ width: size(from.width * k), height: size(from.height * k), quality: 'best' }) : out;
  }

  async picture(query, res) {
    const { nativeImage } = this.electron;
    const w = size(query.get('w'));
    const h = size(query.get('h'));
    const fill = query.get('fill') === '1';
    const file = this.file(query.get('id'), 'poster');
    let img;
    if (w <= 480 && !file.endsWith('.jpg')) {
      const buf = await this.thumb(file);
      img = buf ? nativeImage.createFromBuffer(buf) : nativeImage.createEmpty();
    } else {
      img = nativeImage.createFromPath(file);
    }
    if (img.isEmpty()) return this.none(res);
    return this.give(res, pixels(this.scaled(img, w, h, fill)));
  }

  async head(query, res) {
    const uuid = String(query.get('uuid') || '').replace(/-/g, '');
    if (!/^[0-9a-f]{32}$/i.test(uuid)) return this.none(res);
    const px = size(query.get('size'), 256);
    if (!this.heads.has(uuid)) {
      // the same picture the Friends page shows
      this.heads.set(uuid, (async () => {
        const r = await this.get(`https://mc-heads.net/avatar/${uuid}/64`, { signal: AbortSignal.timeout(10_000) });
        if (!r.ok) throw new Error(`answered ${r.status}`);
        return this.electron.nativeImage.createFromBuffer(Buffer.from(await r.arrayBuffer()));
      })().catch(() => { setTimeout(() => this.heads.delete(uuid), 60_000).unref?.(); return null; }));
    }
    const img = await this.heads.get(uuid);
    if (!img || img.isEmpty()) return this.none(res);
    return this.give(res, pixels(img.resize({ width: px, height: px, quality: 'good' })));
  }

  give(res, body) {
    res.writeHead(200, { 'content-type': 'application/octet-stream', 'content-length': body.length });
    res.end(body);
  }

  none(res) {
    res.writeHead(404);
    res.end();
  }

  // ------------------------------------------------------------------ clips

  movie(game, query, res) {
    const file = this.file(query.get('id'));
    if (!String(query.get('id')).startsWith('clip/')) return this.none(res);
    this.movies.get(game)?.close();
    const m = new Movie(this, res, {
      url: `nimbus-media://media/clip/${encodeURIComponent(path.basename(file))}`,
      w: size(query.get('w'), FILM.w), h: size(query.get('h'), FILM.h), volume: Number(query.get('volume') ?? 1),
    });
    this.movies.set(game, m);
    m.gone = () => { if (this.movies.get(game) === m) this.movies.delete(game); };
    return undefined;
  }

  // ------------------------------------------------------------------ and doing something with them

  async do({ id, what }) {
    try {
      const file = this.file(id);
      if (what === 'delete') {
        for (const m of [...this.movies.values()]) m.close(); // Windows doesn't delete a file that's open
        await this.act.remove(file);
      } else if (what === 'show') await this.act.show(file);
      else if (what === 'copy') await this.act.copy(file);
      else throw new Error('No.');
      return { ok: true };
    } catch (err) {
      return { ok: false, error: err.message };
    }
  }
}

/** A clip playing for one game, for as long as the game keeps reading. */
class Movie {
  constructor(owner, res, film) {
    this.res = res;
    this.closed = false;
    res.writeHead(200, { 'content-type': 'application/octet-stream' });
    res.on('close', () => this.close());
    res.on('error', () => this.close());
    const { BrowserWindow } = owner.electron;
    this.win = new BrowserWindow({
      show: false, width: 320, height: 240,
      webPreferences: {
        preload: path.join(__dirname, '..', '..', 'movie-preload.js'), contextIsolation: true, sandbox: true,
        backgroundThrottling: false, autoplayPolicy: 'no-user-gesture-required',
      },
    });
    this.win.webContents.on('render-process-gone', () => this.fail());
    this.win.webContents.once('did-finish-load', () => this.send({ type: 'open', ...film }));
    this.win.loadFile(path.join(__dirname, '..', 'renderer', 'movie.html')).catch(() => this.fail());
  }

  send(msg) {
    if (this.win && !this.win.isDestroyed()) this.win.webContents.send('movie:cmd', msg);
  }

  /** One picture at a time: the page makes the next when this one is on its way, so a slow game skips some instead of falling behind. */
  event(msg, data) {
    if (this.closed) return;
    const head = Buffer.alloc(RECORD);
    const px = data ? Buffer.from(data.buffer, data.byteOffset, data.byteLength) : null;
    head.writeInt32BE(px ? msg.w : 0, 0);
    head.writeInt32BE(px ? msg.h : 0, 4);
    head.writeInt32BE((msg.paused ? PAUSED : 0) | (msg.ended ? ENDED : 0) | (msg.trouble ? TROUBLE : 0), 8);
    head.writeInt32BE(Math.round(msg.time * 1000) || 0, 12);
    head.writeInt32BE(Math.round(msg.length * 1000) || 0, 16);
    const next = () => this.send({ type: 'next' });
    if (px) this.res.write(head);
    this.res.write(px || head, next);
  }

  do({ play, seek, volume }) {
    if (typeof play === 'boolean') this.send({ type: play ? 'play' : 'pause' });
    if (Number.isFinite(seek)) this.send({ type: 'seek', to: Math.max(0, seek) });
    if (Number.isFinite(volume)) this.send({ type: 'volume', to: Math.max(0, Math.min(1, volume)) });
  }

  fail() {
    this.event({ trouble: true, time: 0, length: 0 });
    this.close();
  }

  close() {
    if (this.closed) return;
    this.closed = true;
    this.gone?.();
    this.res.end();
    if (this.win && !this.win.isDestroyed()) this.win.destroy();
    this.win = null;
  }
}

module.exports = { GameMedia, MEDIA_SCHEME, toRGBA, RECORD, PAUSED, ENDED, TROUBLE };
