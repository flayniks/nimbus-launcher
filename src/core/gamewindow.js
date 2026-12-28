'use strict';
// Which window on the screen is the game's. Asked by process, never by title alone: a browser tab
// called "Minecraft ..." is not Minecraft.
const { execFile } = require('child_process');
const path = require('path');

/** "window:1234:0" (desktopCapturer) -> 1234. */
function windowNumber(sourceId) {
  const m = /^window:(\d+):/.exec(String(sourceId));
  return m ? Number(m[1]) : null;
}

function run(file, args, timeout) {
  return new Promise((resolve, reject) => {
    execFile(file, args, { windowsHide: true, timeout, maxBuffer: 1 << 20 }, (err, stdout) => {
      if (err && !stdout) reject(err);
      else resolve(String(stdout));
    });
  });
}

/**
 * Windows: the main window of the game's process, or of a Java it started (some Javas are only a
 * starter for the real one). `rounds` looks, a second apart, end with the first window found.
 */
function windowsScript(pid, rounds) {
  return [
    "$ErrorActionPreference='SilentlyContinue'",
    `$root=${Number(pid)}`,
    `for($i=0;$i -lt ${Number(rounds)};$i++){`,
    '$ids=@($root)+@(Get-CimInstance Win32_Process -Filter "ParentProcessId=$root" | Where-Object {$_.Name -like "java*"} | ForEach-Object {$_.ProcessId})',
    '$all=@(Get-Process -Id $ids)',
    "if($all.Count -eq 0){'gone';exit}",
    '$found=@($all | Where-Object {$_.MainWindowHandle -ne 0} | ForEach-Object {$_.MainWindowHandle.ToInt64()})',
    "if($found.Count -gt 0){'windows '+($found -join ' ');exit}",
    'Start-Sleep -Milliseconds 1000',
    '}',
    "'none'",
  ].join('\n');
}

/** Linux: Minecraft before 1.13 doesn't write on its window whose it is. Only windows with the game's own title that say nothing about it. */
async function unclaimed() {
  const found = await run('xdotool', ['search', '--onlyvisible', '--name', '^Minecraft'], 5000).catch(() => '');
  const mine = [];
  for (const w of found.split('\n').filter(Boolean)) {
    const claimed = await run('xdotool', ['getwindowpid', w], 5000).then((o) => Number(o) > 0, () => false);
    if (!claimed && gameTitle((await run('xdotool', ['getwindowname', w], 5000).catch(() => '')).trim())) mine.push(Number(w));
  }
  return mine;
}

/**
 * The numbers of the windows a process has open: [] when it has none (yet), null when this
 * computer has no way to tell.
 */
async function windowsOf(pid, { platform = process.platform, rounds = 20 } = {}) {
  if (!pid) return null;
  if (platform === 'win32') {
    const shell = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'WindowsPowerShell', 'v1.0', 'powershell.exe');
    try {
      const out = await run(shell, ['-NoProfile', '-NonInteractive', '-Command', windowsScript(pid, rounds)], (rounds + 25) * 1000);
      const m = /windows ([\d ]+)/.exec(out);
      if (m) return m[1].trim().split(' ').map(Number);
      return /none|gone/.test(out) ? [] : null;
    } catch {
      return null;
    }
  }
  if (platform === 'linux') {
    try {
      const out = await run('xdotool', ['search', '--onlyvisible', '--pid', String(pid)], 5000);
      return out.split('\n').filter(Boolean).map(Number);
    } catch (err) {
      if (err.code === 'ENOENT') return null;
      return unclaimed(); // xdotool gives an error when it finds nothing
    }
  }
  return null;
}

/** Windows of programs that show other people's titles: never the game, whatever they're called. */
const OTHERS = /(Claude|ChatGPT|Google Chrome|Chromium|Mozilla Firefox|Microsoft.? ?Edge|Opera|Brave|Vivaldi|Safari|Discord|YouTube|Twitch|OBS|Notepad|Visual Studio|Explorer|Launcher|Nimbus)/i;

/** Whether a title is one the game gives its own window: "Minecraft 1.21.1", "Minecraft* 1.20.1 - Singleplayer". */
function gameTitle(title, mc = null) {
  const m = /^Minecraft(?: NeoForge| Forge)?\*?:? (\d+\.\d+(?:\.\d+)?)(?:$| - )/.exec(String(title));
  return Boolean(m) && !OTHERS.test(title) && (!mc || m[1] === mc);
}

/**
 * The game's window among desktopCapturer's sources, or null.
 * @param {number[]|null} numbers what windowsOf() said
 * @param {Set<string>} before windows that were open before the game was started: can't be the game's
 */
function pickWindow(sources, { numbers, before = new Set(), mc = null }) {
  if (numbers) return sources.find((s) => numbers.includes(windowNumber(s.id))) || null;
  return sources.find((s) => !before.has(s.id) && gameTitle(s.name, mc)) || null;
}

module.exports = { windowsOf, pickWindow, gameTitle, windowNumber, windowsScript };
