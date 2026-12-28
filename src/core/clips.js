'use strict';
// Replay clips: while a game with Nimbus Core runs, a hidden window (src/renderer/js/clip.js)
// keeps the last seconds of the game's window; F8 in game, through the bridge in lan.js, saves
// them as an MP4. One recorder per running game, each on the window of its own game's process.
const fsp = require('fs').promises;
const path = require('path');
const { windowsOf, pickWindow } = require('./gamewindow');
const { clipName } = require('./gallery');

const SAVE_TIME = 120_000;
/** How long F8 waits for the first picture when the recorder is only just starting. */
const WAIT = 40_000;

const pause = (ms) => new Promise((r) => { setTimeout(r, ms).unref?.(); });

class Recorder {
  constructor(owner, run) {
    this.owner = owner;
    this.run = run;
    this.state = 'looking'; // looking for the window | recording
    this.error = null;
    this.waiting = new Map();
    this.seq = 0;
    this.closed = false;
    this.search = 0;
    // whatever is open before the game has a window isn't the game
    this.before = this.sources().then((list) => new Set(list.map((s) => s.id)));
    this.open();
  }

  sources() {
    return this.owner.electron.desktopCapturer.getSources({ types: ['window'], thumbnailSize: { width: 0, height: 0 } }).catch(() => []);
  }

  open() {
    const { BrowserWindow } = this.owner.electron;
    this.win = new BrowserWindow({
      show: false, width: 320, height: 240,
      webPreferences: { preload: path.join(__dirname, '..', '..', 'clip-preload.js'), contextIsolation: true, sandbox: true, backgroundThrottling: false },
    });
    const wc = this.win.webContents;
    this.ready = new Promise((resolve) => { this.onReady = resolve; });
    // the page went down (a graphics driver restart, say): a new one goes on
    wc.on('render-process-gone', () => {
      for (const w of this.waiting.values()) w.reject(new Error('The recorder had to start again, so that moment is lost. It\'s recording again now.'));
      this.waiting.clear();
      if (this.closed) return;
      this.error = 'the recorder had to start again';
      const old = this.win;
      this.open();
      old.destroy();
    });
    this.win.loadFile(path.join(__dirname, '..', 'renderer', 'clip.html'));
    this.ready.then(() => {
      this.settings();
      this.find().catch(() => {});
    });
  }

  event(msg) {
    if (msg.type === 'ready') this.onReady();
    if (msg.type === 'recording') {
      this.state = 'recording';
      this.error = null;
    }
    if (msg.type === 'ended') {
      // that window is gone; the game may have another (going full screen makes a new one before 1.13)
      this.state = 'looking';
      if (msg.error) this.error = msg.error;
      this.find(msg.error ? 3000 : 700).catch(() => {});
    }
    if (msg.type === 'error' && !msg.id) this.error = msg.error;
    const w = msg.id && this.waiting.get(msg.id);
    if (!w) return;
    this.waiting.delete(msg.id);
    if (msg.type === 'saved') w.resolve(msg);
    else w.reject(new Error(msg.error || 'The clip could not be made.'));
  }

  send(msg) {
    if (!this.win.isDestroyed()) this.win.webContents.send('clip:cmd', msg);
  }

  settings() {
    const st = this.owner.launcher.settings;
    this.send({ type: 'settings', settings: { quality: st.clipQuality || 'normal', seconds: Number(st.clipSeconds) || 30, audio: st.clipAudio !== false } });
  }

  /** Looks for the game's window for as long as the game runs: a big modpack takes minutes to open one. */
  async find(delay = 0) {
    const mine = ++this.search;
    const before = await this.before;
    if (delay) await pause(delay);
    while (!this.closed && mine === this.search) {
      const numbers = await this.owner.windowsOf(this.run.pid);
      const game = pickWindow(await this.sources(), { numbers, before, mc: this.run.mc });
      if (this.closed || mine !== this.search) return;
      if (game) {
        this.window = game;
        this.send({ type: 'start', sourceId: game.id });
        return;
      }
      await pause(numbers?.length ? 2500 : 1500);
    }
  }

  async save() {
    const id = String(++this.seq);
    await this.ready;
    const seconds = Number(this.owner.launcher.settings.clipSeconds) || 30;
    const film = await new Promise((resolve, reject) => {
      this.waiting.set(id, { resolve, reject });
      this.send({ type: 'save', id, seconds, wait: WAIT });
      setTimeout(() => { if (this.waiting.delete(id)) reject(new Error('Saving the clip took too long.')); }, SAVE_TIME).unref?.();
    });
    return this.owner.write(film, this.run.name);
  }

  close() {
    this.closed = true;
    this.search++;
    if (!this.win.isDestroyed()) this.win.destroy();
  }
}

class Clips {
  /**
   * @param {object} opts
   * @param {object} opts.launcher settings, and setSettings to switch recording on
   * @param {object} opts.electron BrowserWindow, desktopCapturer, ipcMain
   * @param {string} opts.dir where clips go
   * @param {string} opts.spareDir where they go when that can't be written to
   * @param {(clip: object) => void} [opts.onSaved]
   */
  constructor({ launcher, electron, dir, spareDir, onSaved = () => {}, windows = windowsOf }) {
    Object.assign(this, { launcher, electron, dir, spareDir, onSaved, windowsOf: windows });
    this.games = new Map(); // instance id -> { id, pid, name, mc }
    this.recorders = new Map(); // instance id -> Recorder
    this.saving = new Set();
    electron.ipcMain.on('clip:event', (e, msg) => {
      for (const r of this.recorders.values()) if (!r.win.isDestroyed() && r.win.webContents === e.sender) r.event(msg);
    });
  }

  /** A game started: { id, pid, name, mc }. */
  start(game) {
    this.games.set(game.id, game);
    if (this.launcher.settings.replayClips) this.record(game);
  }

  record(game) {
    if (!this.recorders.has(game.id)) this.recorders.set(game.id, new Recorder(this, game));
  }

  /** A game closed. A clip on its way is finished first. */
  async stop(id) {
    this.games.delete(id);
    const r = this.recorders.get(id);
    if (!r) return;
    r.closed = true; // no more looking for windows
    await Promise.allSettled([...this.saving]);
    this.recorders.delete(id);
    r.close();
  }

  /** The settings changed while playing. */
  changed() {
    if (!this.launcher.settings.replayClips) {
      for (const [id, r] of this.recorders) {
        this.recorders.delete(id);
        r.close();
      }
      return;
    }
    for (const g of this.games.values()) this.record(g);
    for (const r of this.recorders.values()) r.settings();
  }

  /** Whether a clip is being saved: not the moment to quit. */
  busy() {
    return this.saving.size > 0;
  }

  idle() {
    return Promise.allSettled([...this.saving]);
  }

  state() {
    const all = [...this.recorders.values()];
    return { state: all.some((r) => r.state === 'recording') ? 'recording' : all.length ? 'looking' : 'off', error: all.find((r) => r.error)?.error || null };
  }

  /** F8: saves the last seconds of a game (of the only one, when it doesn't say which). Resolves {seconds, name, file}. */
  save(id = null) {
    const work = this.saveNow(id);
    this.saving.add(work);
    const done = () => this.saving.delete(work);
    work.then(done, done);
    return work;
  }

  async saveNow(id) {
    const game = this.games.get(id) || [...this.games.values()].pop();
    if (!game) throw new Error('Start the game from the Nimbus Launcher to save clips.');
    if (!this.launcher.settings.replayClips) {
      // F8 means clips are wanted
      await this.launcher.setSettings({ replayClips: true });
      this.changed();
      throw new Error(`Replay clips were off. They're on now: F8 saves the last ${Number(this.launcher.settings.clipSeconds) || 30} seconds from here on.`);
    }
    this.record(game);
    return this.recorders.get(game.id).save();
  }

  /** Writes the clip next to its name first, so there's never half a clip; and somewhere else when the folder is no good. */
  async write(film, instance) {
    const name = clipName(new Date(), instance);
    let problem = null;
    for (const dir of new Set([this.dir, this.spareDir])) {
      try {
        await fsp.mkdir(dir, { recursive: true });
        let file = path.join(dir, name);
        for (let n = 2; await fsp.stat(file).then(() => true, () => false); n++) file = path.join(dir, name.replace(/\.mp4$/, ` ${n}.mp4`));
        const data = Buffer.from(film.data);
        await fsp.writeFile(`${file}.part`, data);
        await fsp.rename(`${file}.part`, file);
        if (film.poster) await fsp.writeFile(file.replace(/\.mp4$/, '.jpg'), Buffer.from(film.poster)).catch(() => {});
        const clip = { seconds: film.seconds, sound: film.sound, name: path.basename(file), file };
        this.onSaved(clip);
        return clip;
      } catch (err) {
        problem = err;
      }
    }
    throw new Error(problem.code === 'ENOSPC' ? 'Your disk is full, so the clip could not be saved.' : `The clip could not be written: ${problem.message}`);
  }
}

module.exports = { Clips };
