'use strict';
// Replay clips for real: electron test/clips/run.js
// Records a stand-in game while other windows with "Minecraft" in their title are open, does to its
// window what players do, looks at what's in the clips, and plays one the way the gallery inside the
// game does. Runs on Windows in the release workflow.
const electron = require('electron');
const assert = require('assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { spawn } = require('child_process');
const { pathToFileURL } = require('url');
const { Clips } = require('../../src/core/clips');
const { windowsOf } = require('../../src/core/gamewindow');
const { Gallery } = require('../../src/core/gallery');
const { GameMedia, MEDIA_SCHEME, RECORD, PAUSED, ENDED, TROUBLE } = require('../../src/core/gamemedia');
const { Lan } = require('../../src/core/lan');

const { app, BrowserWindow, desktopCapturer, ipcMain, nativeImage, protocol } = electron;
protocol.registerSchemesAsPrivileged([MEDIA_SCHEME]);
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'nimbus-clips-'));
app.setPath('userData', path.join(tmp, 'app'));
app.on('window-all-closed', () => {});
const sleep = (ms) => new Promise((r) => { setTimeout(r, ms); });
const only = process.argv.find((a) => a.startsWith('--only='))?.slice(7);

class Game {
  constructor() {
    this.child = spawn(process.execPath, [...(process.platform === 'linux' ? ['--no-sandbox'] : []), path.join(__dirname, 'game.js')], {
      stdio: ['ignore', 'ignore', 'ignore', 'ipc'], env: { ...process.env, FAKE_GAME_DATA: fs.mkdtempSync(path.join(tmp, 'game-')) },
    });
    this.pid = this.child.pid;
    this.up = this.answer();
  }

  answer() {
    return new Promise((resolve) => { this.child.once('message', resolve); });
  }

  async do(msg) {
    await this.up;
    const a = this.answer();
    this.child.send(msg);
    return a;
  }

  quit() {
    return new Promise((resolve) => { this.child.once('exit', resolve); this.child.send({ quit: true }); });
  }
}

let player = null;
let seenLast = '';
/** What's in a clip: its length, size, and the colour in the middle and near the top at several moments. */
async function look(file) {
  if (!player) {
    player = new BrowserWindow({ show: false, webPreferences: { webSecurity: false, backgroundThrottling: false } });
    await player.loadFile(path.join(__dirname, 'player.html'));
  }
  const seen = await player.webContents.executeJavaScript(`look(${JSON.stringify(pathToFileURL(file).href)})`);
  seenLast = JSON.stringify(seen);
  return seen;
}

/** On GitHub the results show on the run's page too. */
const note = (kind, text) => { if (process.env.GITHUB_ACTIONS) console.log(`::${kind} title=Replay clips on ${process.platform}::${text.replace(/%/g, '%25').replace(/\r?\n/g, '%0A')}`); };

const green = ([r, g, b]) => g > 150 && r < 90 && b < 90;

async function decoy(title) {
  const w = new BrowserWindow({ x: 700, y: 300, width: 600, height: 400, webPreferences: { backgroundThrottling: false } });
  w.on('page-title-updated', (e) => e.preventDefault());
  await w.loadURL('data:text/html,<body style="background:rgb(220,0,0)">');
  w.setTitle(title);
  return w;
}

function clipsWith(extra = {}) {
  const launcher = { settings: { replayClips: true, clipSeconds: 30, clipQuality: 'normal', clipAudio: true }, async setSettings(p) { Object.assign(this.settings, p); } };
  return new Clips({ launcher, electron: { BrowserWindow, desktopCapturer, ipcMain }, dir: path.join(tmp, 'clips'), spareDir: path.join(tmp, 'spare'), ...extra });
}

const tests = {
  async 'records the game, not a window that is only called Minecraft'() {
    const clips = clipsWith();
    const game = new Game();
    clips.start({ id: 'a', pid: game.pid, name: 'Survival', mc: '1.21.1' });
    // F8 before there is even a window: it waits
    const early = clips.save('a');
    await sleep(1500);
    await game.do({ open: 'Modded Survival 3' }); // some modpacks have their own title
    const first = await early;
    assert.ok(first.seconds >= 1);
    await sleep(4000);
    const clip = await clips.save('a');
    const seen = await look(clip.file);
    console.log('   ', clip, JSON.stringify(seen));
    assert.ok(seen.colours.every((c) => green(c)), 'every picture is the game');
    assert.ok(seen.duration >= 4 && clip.seconds >= 4, 'all of it');
    assert.ok(fs.existsSync(clip.file.replace('.mp4', '.jpg')), 'with a poster');
    const last = clips.save('a');
    const gone = game.quit().then(() => clips.stop('a')); // the game closes right after F8
    assert.ok((await last).seconds >= 5, 'still saved');
    await gone;
  },

  async 'without a way to ask for the process, only a real title of a new window will do'() {
    const clips = clipsWith({ windows: async () => null });
    const game = new Game();
    clips.start({ id: 'b', pid: game.pid, name: 'B', mc: '1.21.1' });
    await sleep(1500);
    const late = await decoy('Minecraft 1.21.1 redstone help - Claude - Google Chrome');
    await game.do({ open: 'Minecraft 1.21.1 - Singleplayer' });
    await sleep(3500);
    const clip = await clips.save('b');
    const seen = await look(clip.file);
    console.log('   ', JSON.stringify(seen));
    assert.ok(seen.colours.every((c) => green(c)));
    late.destroy();
    await game.quit();
    await clips.stop('b');
  },

  async 'goes on when the window is resized, minimised or replaced, and when the recorder crashes'() {
    const clips = clipsWith({ dir: path.join(__filename, 'nope') }); // a folder that can't be made: the spare one
    const game = new Game();
    await game.do({ open: 'Minecraft 1.8.9' });
    clips.start({ id: 'c', pid: game.pid, name: 'C', mc: '1.8.9' });
    await sleep(6000);
    await game.do({ size: [640, 400] });
    await sleep(3000);
    let clip = await clips.save('c');
    let seen = await look(clip.file);
    console.log('    resized', clip, JSON.stringify(seen));
    assert.ok(clip.file.startsWith(path.join(tmp, 'spare')));
    assert.ok(seen.duration >= 6, 'from before and after the change of size');
    assert.ok(seen.colours.every((c) => green(c)));
    assert.ok(seen.width >= 854 && seen.height >= 480 && seen.width < 1000, 'at the bigger size'); // Windows adds the title bar

    {
      await game.do({ minimise: true });
      await sleep(5000);
      clip = await clips.save('c');
      seen = await look(clip.file);
      console.log('    minimised', JSON.stringify(seen));
      assert.ok(seen.duration >= 6 && seen.colours.every((c) => green(c)));
      await game.do({ restore: true });
      await sleep(3000);
      clip = await clips.save('c');
      seen = await look(clip.file);
      console.log('    back', JSON.stringify(seen));
      assert.ok(seen.duration >= 8 && seen.duration < 25 && seen.colours.every((c) => green(c)));
    }

    // full screen before 1.13: another window
    const before = seen.duration;
    await game.do({ open: 'Minecraft 1.8.9', width: 854, height: 480 });
    await sleep(6000);
    clip = await clips.save('c');
    seen = await look(clip.file);
    console.log('    replaced', JSON.stringify(seen));
    assert.ok(seen.duration >= before + 2 && seen.colours.every((c) => green(c)));

    clips.recorders.get('c').win.webContents.forcefullyCrashRenderer();
    await sleep(5000);
    clip = await clips.save('c');
    seen = await look(clip.file);
    console.log('    after a crash', JSON.stringify(seen));
    assert.ok(seen.duration >= 1 && seen.colours.every((c) => green(c)));
    await game.quit();
    await clips.stop('c');
  },

  async 'F8 with replay clips off switches them on'() {
    const clips = clipsWith();
    clips.launcher.settings.replayClips = false;
    const game = new Game();
    await game.do({ open: 'Minecraft 1.20.1' });
    clips.start({ id: 'd', pid: game.pid, name: 'D', mc: '1.20.1' });
    assert.equal(clips.state().state, 'off');
    await assert.rejects(clips.save('d'), /on now/);
    assert.ok((await clips.save('d')).seconds >= 1);
    await game.quit();
    await clips.stop('d');
  },

  // tiny pictures, sound with another clock, an encoder that gives up: fed to the recorder's page directly
  async 'tiny pictures, sound and a broken encoder'() {
    const { film, events } = await fed();
    assert.ok(film.data, film.error);
    const file = path.join(tmp, 'fed.mp4');
    fs.writeFileSync(file, Buffer.from(film.data));
    const seen = await look(file);
    console.log('   ', { ...film, data: film.data.byteLength, poster: film.poster?.byteLength }, JSON.stringify(seen), [...new Set(events)].join(' | '));
    assert.ok(seen.duration > 5 && seen.duration < 8, 'the long pause is left out');
    assert.ok(film.sound && seen.loud > 0.01, 'the sound is there');
    assert.ok(seen.colours.every((c) => green(c)));
  },

  async 'a clip and pictures for the gallery inside the game'() {
    const home = path.join(tmp, 'media');
    const shots = path.join(home, 'instances', 'inst', 'screenshots');
    fs.mkdirSync(shots, { recursive: true });
    fs.mkdirSync(path.join(home, 'clips'), { recursive: true });
    const name = 'Nimbus clip 2026-12-28 12-00-00 (Survival).mp4';
    fs.writeFileSync(path.join(home, 'clips', name), Buffer.from((await fed()).film.data));
    // half red, half blue, so mixed up channels would show
    const wide = Buffer.alloc(1600 * 900 * 4);
    for (let i = 0; i < 1600 * 900; i++) wide.set(i % 1600 < 800 ? [0, 0, 255, 255] : [255, 0, 0, 255], i * 4);
    fs.writeFileSync(path.join(shots, '2026-12-28_12.00.00.png'), nativeImage.createFromBitmap(wide, { width: 1600, height: 900 }).toPNG());

    const did = [];
    const launcher = Object.assign(new (require('events'))(), {
      running: new Map(), instances: { list: async () => [{ id: 'inst', name: 'Survival', mcVersion: '1.21.1' }] },
      paths: { instances: path.join(home, 'instances'), gameDir: (id) => path.join(home, 'instances', id) },
    });
    const gallery = new Gallery(launcher, path.join(home, 'clips'));
    const media = new GameMedia({ gallery, electron: { BrowserWindow, ipcMain, nativeImage }, cache: path.join(home, 'cache'), act: { remove: async (f) => did.push(f), show() {}, async copy() {} } });
    protocol.handle('nimbus-media', (req) => media.respond(req));
    const lan = new Lan({ launcher, friends: Object.assign(new (require('events'))(), { state: {} }), netWindow: null });
    Object.assign(lan.actions, media.actions());
    const url = `${await lan.startBridge()}~inst`;
    const post = async (what, body) => (await fetch(`${url}/${what}`, { method: 'POST', body: JSON.stringify(body) })).json();

    const list = await (await fetch(`${url}/gallery`)).json();
    assert.equal(list.shots.length, 1);
    assert.equal(list.clips[0].from, 'Survival');
    const get = async (q) => Buffer.from(await (await fetch(`${url}/picture?${new URLSearchParams(q)}`)).arrayBuffer());
    const at = (b, x, y) => [...b.subarray(8 + (y * b.readInt32BE(0) + x) * 4, 12 + (y * b.readInt32BE(0) + x) * 4)];
    const small = await get({ id: list.shots[0].id, w: 200, h: 100, fill: 1 });
    assert.deepEqual([small.readInt32BE(0), small.readInt32BE(4), small.length], [200, 100, 8 + 200 * 100 * 4]);
    const big = await get({ id: list.shots[0].id, w: 1280, h: 1024 });
    assert.deepEqual([big.readInt32BE(0), big.readInt32BE(4)], [1280, 720]);
    assert.deepEqual([at(big, 10, 10), at(big, 1270, 700)], [[255, 0, 0, 255], [0, 0, 255, 255]]);
    assert.ok(at(small, 10, 10)[0] > 240 && at(small, 190, 90)[2] > 240);
    for (const id of ['shot/inst/..%2F..%2Fx.png', 'poster/x.mp4', 'clip/%2Fetc%2Fpasswd', '']) assert.notEqual((await fetch(`${url}/picture?${new URLSearchParams({ id, w: 9, h: 9 })}`)).status, 200);

    // the film: read it as the game does
    const res = await fetch(`${url}/movie?${new URLSearchParams({ id: list.clips[0].id, w: 640, h: 640 })}`);
    const seen = [];
    let buf = Buffer.alloc(0);
    let over = false;
    const reading = (async () => {
      for await (const part of res.body) {
        buf = Buffer.concat([buf, part]);
        while (buf.length >= RECORD) {
          const [w, h, flags, time, length] = [0, 4, 8, 12, 16].map((o) => buf.readInt32BE(o));
          if (buf.length < RECORD + w * h * 4) break;
          seen.push({ w, h, flags, time, length, at: Date.now(), c: w ? [...buf.subarray(RECORD + (h >> 1) * w * 4 + (w >> 1) * 4).subarray(0, 3)] : null });
          buf = buf.subarray(RECORD + w * h * 4);
        }
      }
      over = true;
    })();
    const until = async (what, fn) => {
      for (let i = 0; i < 200; i++) { if (fn()) return; await sleep(50); }
      throw new Error(`the film never ${what}: ${JSON.stringify(seen.slice(-3))}`);
    };
    await until('started', () => seen.some((r) => r.c));
    await sleep(2000);
    const playing = seen.filter((r) => r.c);
    const rate = playing.length / ((playing.at(-1).at - playing[0].at) / 1000);
    console.log('   ', playing.length, 'pictures,', rate.toFixed(1), 'a second', JSON.stringify(playing.at(-1)));
    assert.ok(playing.every((r) => green(r.c) && r.w <= 640 && !(r.flags & TROUBLE)));
    assert.ok(playing.at(-1).time > 1200 && playing.at(-1).length > 5000, 'it moves on');
    assert.ok(rate > 12, `only ${rate} pictures a second`);
    await post('movie-do', { play: false });
    await until('paused', () => seen.at(-1).flags & PAUSED);
    const still = seen.at(-1).time;
    await sleep(1500);
    assert.ok(Math.abs(seen.at(-1).time - still) < 80, 'stands still');
    await post('movie-do', { seek: 4.5, play: true });
    await until('jumped', () => seen.at(-1).time > 4500);
    await until('ended', () => seen.at(-1).flags & ENDED);
    await post('movie-do', { play: true });
    await until('started over', () => !(seen.at(-1).flags & ENDED) && seen.at(-1).time < 2000);
    assert.deepEqual(await post('gallery-do', { id: list.clips[0].id, what: 'delete' }), { ok: true });
    await reading;
    assert.ok(over && !media.movies.size, 'nothing keeps playing');
    assert.deepEqual(did, [path.join(home, 'clips', name)]);
    lan.server.close();
  },
};

let film = null;
/** A film from the recorder's own page, made once. */
function fed() {
  film ||= (async () => {
    const win = new BrowserWindow({ show: false, webPreferences: { preload: path.join(__dirname, '..', '..', 'clip-preload.js'), contextIsolation: true, sandbox: true, backgroundThrottling: false } });
    const events = [];
    const saved = new Promise((resolve) => {
      ipcMain.on('clip:event', (e, m) => {
        if (e.sender !== win.webContents) return;
        events.push(m.error ? `${m.type}: ${m.error}` : m.type);
        if (m.type === 'saved' || (m.type === 'error' && m.id)) resolve(m);
      });
    });
    await win.loadFile(path.join(__dirname, '..', '..', 'src', 'renderer', 'clip.html'));
    await win.webContents.executeJavaScript(fs.readFileSync(path.join(__dirname, 'feed.js'), 'utf8'));
    await win.webContents.executeJavaScript('feed()');
    win.webContents.send('clip:cmd', { type: 'save', id: 'x', seconds: 30 });
    const out = await saved;
    win.destroy();
    return { film: out, events };
  })();
  return film;
}

app.whenReady().then(async () => {
  let bad = 0;
  await decoy('Minecraft 1.21.1 mod making - Claude');
  await decoy('Minecraft 1.8.9');
  // the machine has to be able to say whose windows are whose
  const own = await windowsOf(process.pid);
  console.log('own windows:', own);
  if (!own?.length) {
    bad++;
    note('error', `no windows found for this process: ${JSON.stringify(own)}`);
  }
  for (const [name, fn] of Object.entries(tests)) {
    if (only && !name.includes(only)) continue;
    const t0 = Date.now();
    try {
      await fn();
      console.log(`ok - ${name} (${((Date.now() - t0) / 1000).toFixed(1)} s)`);
      note('notice', `ok - ${name}`);
    } catch (err) {
      bad++;
      console.log(`FAILED - ${name}\n${err.stack}`);
      note('error', `${name}\n${seenLast}\n${err.stack}`);
    }
  }
  try { fs.rmSync(tmp, { recursive: true, force: true }); } catch { /* still in use */ }
  app.exit(bad ? 1 : 0);
});
