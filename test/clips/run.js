'use strict';
// Replay clips for real: electron test/clips/run.js
// Records a stand-in game while other windows with "Minecraft" in their title are open, does to its
// window what players do, and looks at what's in the clips. Runs on Windows in the release workflow.
const electron = require('electron');
const assert = require('assert');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { spawn } = require('child_process');
const { pathToFileURL } = require('url');
const { Clips } = require('../../src/core/clips');
const { windowsOf } = require('../../src/core/gamewindow');

const { app, BrowserWindow, desktopCapturer, ipcMain } = electron;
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
    const film = await saved;
    assert.ok(film.data, film.error);
    const file = path.join(tmp, 'fed.mp4');
    fs.writeFileSync(file, Buffer.from(film.data));
    const seen = await look(file);
    console.log('   ', { ...film, data: film.data.byteLength, poster: film.poster?.byteLength }, JSON.stringify(seen), [...new Set(events)].join(' | '));
    assert.ok(seen.duration > 5 && seen.duration < 8, 'the long pause is left out');
    assert.ok(film.sound && seen.loud > 0.01, 'the sound is there');
    assert.ok(seen.colours.every((c) => green(c)));
    win.destroy();
  },
};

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
