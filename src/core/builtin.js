'use strict';
const fsp = require('fs').promises;
const path = require('path');
const { downloadFile } = require('./http');
const { sha1File, exists } = require('./util');
const { joinZips } = require('./joinzip');
const { pickNames, translateJar } = require('./modnames');

/**
 * Nimbus Core, the mod that ships inside the launcher (see launcher/mod/). It is put into
 * every modded instance it supports before each launch, turned back on if someone disabled
 * it, and restored if someone deleted it.
 */
const PREFIX = 'nimbus-core-';
const TITLE = 'Nimbus Core';

function isBuiltinFile(name) {
  return path.basename(name).startsWith(PREFIX);
}

/** The jar family for an instance, or null. Snapshots and pre-releases are left alone. */
function familyFor(instance) {
  const loader = instance.loader;
  if (!loader || loader === 'vanilla') return null;
  const v = instance.mcVersion || '';
  // year-numbered releases: 26.1, 26.3, 27.2.1 ... One jar does every loader: the game keeps Mojang's names.
  if (/^(\d{2})\.\d+(\.\d+)?$/.test(v) && Number(v.split('.')[0]) >= 26) return '26';
  if (/^1\.2[01](\.\d+)?$/.test(v)) return '1.20-1.21';
  if (loader === 'neoforge') return null; // began with 1.20.1
  if (loader === 'forge') {
    // before 1.14 the jars are Forge's own kind (see mod/ancient)
    if (v === '1.13.2') return '1.13';
    if (/^1\.6\.[1-4]$/.test(v)) return '1.6';
    const old = /^1\.7\.(2|10)$/.test(v) ? 7 : Number(v.match(/^1\.(8|9|1[0-2])(\.\d+)?$/)?.[1] || 0);
    if (old) return old === 7 ? '1.7.10' : old === 8 ? '1.8' : old < 11 ? '1.9' : '1.11';
  }
  if (/^1\.19\.[34]$/.test(v)) return v;
  return v.match(/^(1\.1[4-9])(\.\d+)?$/)?.[1] || null;
}

/**
 * Nimbus Core hooks into the game with Mixin. Forge brings that along since 1.15.2; before, this mod does
 * (MixinBootstrap by LX_Gaming, Apache 2.0), as it does for many others.
 */
const MIXIN = {
  name: `${PREFIX}mixin-1.1.0.jar`,
  title: 'MixinBootstrap',
  url: 'https://cdn.modrinth.com/data/6a16628x/versions/hOGSWOX8/_MixinBootstrap-1.1.0.jar',
  sha1: 'f9173708d3d2850ab8df778b9594b81cb94b1df8',
};
function needsMixin({ loader, mcVersion }) {
  return loader === 'forge' && /^1\.(14(\.\d+)?|15(\.1)?)$/.test(mcVersion);
}

/** Whether the loader runs the game with Forge's own member names: Forge up to 1.20.4, NeoForge's first releases too. */
function forgeNames(loader, mcVersion) {
  const [, minor, patch = 0] = mcVersion.split('.').map(Number);
  return loader === 'forge' ? minor < 20 || (minor === 20 && patch <= 4) : minor === 20 && patch <= 1;
}

/** The families made for one loader, in the names it uses: nothing to translate. */
const ANCIENT = ['1.6', '1.7.10', '1.8', '1.9', '1.11', '1.13'];

function versionOf(file) {
  const m = file.match(/-(\d+\.\d+\.\d+)\.jar$/);
  return m ? m[1] : null;
}

/**
 * Forge and NeoForge open a window of their own first, with their own loading screen, and never show the game's.
 * Switched off (their own setting for it) the game's loading screen is back, and with it the Nimbus one.
 */
async function plainLoading(gameDir) {
  const file = path.join(gameDir, 'config', 'fml.toml');
  const text = await fsp.readFile(file, 'utf8').catch(() => '');
  const line = /^([ \t]*earlyWindowControl[ \t]*=[ \t]*)(\S+)/m;
  const next = line.test(text) ? text.replace(line, '$1false') : `earlyWindowControl = false\n${text}`;
  if (next === text) return;
  await fsp.mkdir(path.dirname(file), { recursive: true });
  await fsp.writeFile(file, next);
}

/**
 * Forge 1.14–1.20 mends its settings file whenever something in it is missing or unknown, while another thread reads
 * the file again after each change. Now and then that crashes the game right at the start. Forge's own file for a new
 * instance needs mending already, so one that doesn't is put there first. (These versions don't know
 * `earlyWindowControl`, which older launchers wrote there.)
 */
const mendsSettings = ({ loader, mcVersion }) => loader === 'forge' && /^1\.(1[4-9](\.\d+)?|20)$/.test(mcVersion);
async function wholeSettings(gameDir, mcVersion) {
  const file = path.join(gameDir, 'config', 'fml.toml');
  const text = await fsp.readFile(file, 'utf8').catch(() => '');
  const has = (key) => new RegExp(`^[ \\t]*${key}[ \\t]*=`, 'm').test(text);
  if (!has('earlyWindowControl') && ['splashscreen', 'maxThreads', 'versionCheck'].every(has)) return;
  const all = { splashscreen: 'true', maxThreads: '-1', versionCheck: 'true', defaultConfigPath: '"defaultconfigs"' };
  if (/^1\.(19|20)/.test(mcVersion)) all.disableOptimizedDFU = 'true';
  const missing = Object.entries(all).filter(([key]) => !has(key)).map(([key, value]) => `${key} = ${value}\n`);
  await fsp.mkdir(path.dirname(file), { recursive: true });
  await fsp.writeFile(file, missing.join('') + text.replace(/^[ \t]*earlyWindowControl[ \t]*=.*(\r?\n|$)/gm, ''));
}

class Builtin {
  constructor(dir) {
    this.dir = dir;
  }

  async jars() {
    try {
      return (await fsp.readdir(this.dir)).filter((f) => f.startsWith(PREFIX) && f.endsWith('.jar'));
    } catch {
      return [];
    }
  }

  /** The jar for an instance: { name, file }, or null. `cache` is where translated ones are kept. */
  async jarFor(instance, cache) {
    const family = familyFor(instance);
    if (!family) return null;
    const { loader, mcVersion } = instance;
    const base = (await this.jars()).find((f) => f.startsWith(`${PREFIX}${family}-`));
    if (!base) return null;
    const file = path.join(this.dir, base);
    // the pictures and models are the same for every jar, so they're shipped once and added here
    const assets = (await fsp.readdir(this.dir)).find((f) => /^assets-.*\.zip$/.test(f));
    const own = family === '26' || loader === 'fabric' || loader === 'quilt' || ANCIENT.includes(family);
    if (own && !assets) return { name: base, file };
    let names = null;
    let name = base;
    if (!own) {
      // Forge and NeoForge know the same game by other names
      const table = JSON.parse(await fsp.readFile(path.join(this.dir, 'names.json'), 'utf8'));
      const srg = forgeNames(loader, mcVersion);
      names = pickNames(table, family, mcVersion, srg);
      if (!names) return null;
      name = `${PREFIX}${mcVersion}-${srg ? 'forge' : 'neoforge'}-${versionOf(base)}.jar`;
    }
    const made = (await Promise.all([file, assets && path.join(this.dir, assets)].filter(Boolean).map(sha1File))).map((h) => h.slice(0, 8)).join('');
    const kept = path.join(cache, `${made}-${name}`);
    if (!(await exists(kept))) {
      await fsp.mkdir(cache, { recursive: true });
      // ones from older launchers aren't needed any more
      const kind = (f) => f.replace(/^[0-9a-f]+-/, '').replace(/\d+\.\d+\.\d+\.jar(\.part)?$/, '');
      for (const old of await fsp.readdir(cache)) if (kind(old) === kind(name)) await fsp.rm(path.join(cache, old), { force: true });
      let jar = await fsp.readFile(file);
      if (names) jar = translateJar(jar, names, family);
      if (assets) jar = joinZips(jar, await fsp.readFile(path.join(this.dir, assets)));
      await fsp.writeFile(`${kept}.part`, jar);
      await fsp.rename(`${kept}.part`, kept);
    }
    return { name, file: kept };
  }

  /** Mixin for the Forge versions without it, unless the player has it already. */
  async mixinFor(instance, cache, modsDir) {
    if (!needsMixin(instance)) return null;
    if ((await fsp.readdir(modsDir)).some((f) => /mixinbootstrap.*\.jar$/i.test(f))) return null;
    const file = path.join(cache, MIXIN.name);
    if (!(await exists(file))) await downloadFile(MIXIN.url, file, { sha1: MIXIN.sha1 });
    return { ...MIXIN, file };
  }

  /** Puts the right Nimbus Core jar in place (and nothing else of ours). Returns its file name or null. */
  async ensure(paths, instances, instance, { loading = true } = {}) {
    const cache = path.join(paths.cache || paths.root, 'nimbus-core');
    const jar = await this.jarFor(instance, cache);
    const want = jar?.name || null;
    const modsDir = path.join(paths.gameDir(instance.id), 'mods');
    await fsp.mkdir(modsDir, { recursive: true });
    const jars = jar ? [{ ...jar, title: TITLE }] : [];
    // offline the game still starts, just without Nimbus in it
    const mixin = jar && await this.mixinFor(instance, cache, modsDir).catch(() => null);
    if (mixin) jars.push(mixin);

    const manifest = await instances.contentManifest(instance.id);
    let dirty = false;
    for (const name of await fsp.readdir(modsDir)) {
      if (!isBuiltinFile(name) || jars.some((j) => j.name === name)) continue;
      // older versions, other families, and disabled copies all go
      await fsp.rm(path.join(modsDir, name), { force: true, recursive: true });
      const rel = `mods/${name.replace(/\.disabled$/, '')}`;
      if (manifest[rel] && !jars.some((j) => rel === `mods/${j.name}`)) { delete manifest[rel]; dirty = true; }
    }

    for (const { name, file, title } of jars) {
      const dest = path.join(modsDir, name);
      if (!(await exists(dest)) || (await sha1File(dest)) !== (await sha1File(file))) await fsp.copyFile(file, dest);
      const rel = `mods/${name}`;
      if (!manifest[rel]?.builtin) {
        manifest[rel] = { builtin: true, title, versionNumber: versionOf(name), type: 'mod', icon: null, projectId: null };
        dirty = true;
      }
    }
    for (const [rel, meta] of Object.entries(manifest)) {
      if (meta.builtin && !jars.some((j) => rel === `mods/${j.name}`)) { delete manifest[rel]; dirty = true; }
    }
    if (dirty) await instances.saveContentManifest(instance.id, manifest);
    const gameDir = paths.gameDir(instance.id);
    if (mendsSettings(instance)) await wholeSettings(gameDir, instance.mcVersion).catch(() => {});
    else if (want && loading && (instance.loader === 'forge' || instance.loader === 'neoforge') && !ANCIENT.includes(familyFor(instance))) await plainLoading(gameDir).catch(() => {});
    return want;
  }
}

module.exports = { Builtin, PREFIX, TITLE, isBuiltinFile, familyFor, forgeNames };
