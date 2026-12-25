// Nimbus Core is built with Fabric's neutral names (class_1234, method_1234). NeoForge and Forge run the game under
// other names: Mojang's own, which change from version to version, or Forge's (m_1234_, before 1.17 func_1234_a) up to
// 1.20.4. This writes the tables the launcher translates the jars with (src/core/modnames.js):
//   node mod/tools/names.mjs <folder to keep mappings in>
import fs from 'fs';
import path from 'path';
import AdmZip from 'adm-zip';

const [cache] = process.argv.slice(2);
const root = path.join(import.meta.dirname, '..', '..');
const mods = path.join(root, 'resources', 'mods');
const out = path.join(mods, 'names.json');
/** The jar families, with the versions Forge or NeoForge exist for. */
const FAMILIES = {
  1.14: ['1.14.2', '1.14.3', '1.14.4'],
  1.15: ['1.15', '1.15.1', '1.15.2'],
  1.16: ['1.16.1', '1.16.2', '1.16.3', '1.16.4', '1.16.5'],
  1.17: ['1.17.1'],
  1.18: ['1.18', '1.18.1', '1.18.2'],
  1.19: ['1.19', '1.19.1', '1.19.2'],
  '1.19.3': ['1.19.3'],
  '1.19.4': ['1.19.4'],
  '1.20-1.21': ['1.20', '1.20.1', '1.20.2', '1.20.3', '1.20.4', '1.20.5', '1.20.6', '1.21', '1.21.1', '1.21.2', '1.21.3', '1.21.4', '1.21.5', '1.21.6', '1.21.7', '1.21.8', '1.21.9', '1.21.10', '1.21.11'],
};
const minor = (v) => Number(v.split('.')[1]);
/** Up to here Forge (and the first NeoForges) ran with Forge's own member names, before 1.17 with its own classes too. */
const srgMembers = (v) => minor(v) < 20 || ['1.20', '1.20.1', '1.20.2', '1.20.3', '1.20.4'].includes(v);
const srgClasses = (v) => minor(v) < 17;

async function get(url, name) {
  const file = path.join(cache, name);
  if (!fs.existsSync(file)) {
    const res = await fetch(url);
    if (!res.ok) throw new Error(`${res.status} ${url}`);
    fs.writeFileSync(file, Buffer.from(await res.arrayBuffer()));
  }
  return fs.readFileSync(file);
}

/** Names of the game's that were never scrambled (interfaces' methods, mostly): "class_1234 name" (and what it takes, if that's known). Forge renames those too. */
function plainNames(buf, plain) {
  const c = [null];
  for (let i = 1, p = 10; i < buf.readUInt16BE(8); i++) {
    const tag = buf[p];
    if (tag === 1) { const len = buf.readUInt16BE(p + 1); c[i] = buf.toString('latin1', p + 3, p + 3 + len); p += 3 + len; continue; }
    c[i] = { tag, a: buf.readUInt16BE(p + 1), b: tag === 15 ? 0 : buf.readUInt16BE(p + 3) };
    p += { 3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 9: 5, 10: 5, 11: 5, 12: 5, 15: 4, 16: 3, 17: 5, 18: 5, 19: 3, 20: 3 }[tag];
    if (tag === 5 || tag === 6) i++;
  }
  for (const k of c) {
    if (!k || ![9, 10, 11, 18].includes(k.tag)) continue;
    const nt = c[k.b];
    const name = c[nt.a];
    // a lambda's interface is what its call site returns
    const owner = k.tag === 18 ? (c[nt.b].match(/\)Lnet\/minecraft\/(class_[\w$]+);$/) || [])[1] : (c[c[k.a].a].match(/^(?:net\/minecraft\/)?(class_[\w$]+|com\/mojang\/blaze3d\/.+)$/) || [])[1];
    if (owner && !/^(method|field|comp)_\d|^</.test(name)) plain.add(`${owner} ${name}${k.tag === 10 || k.tag === 11 ? ` ${c[nt.b]}` : ''}`);
  }
}

/** Every neutral name a jar mentions, and the ones that aren't neutral. */
function namesIn(jar) {
  const used = new Set();
  const plain = new Set();
  for (const e of new AdmZip(jar).getEntries()) {
    if (!e.entryName.endsWith('.class')) continue;
    plainNames(e.getData(), plain);
    for (const m of e.getData().toString('latin1').matchAll(/class_\d+(?:\$class_\d+)*|(?:method|field|comp)_\d+/g)) used.add(m[0]);
  }
  return { used, plain };
}

const PRIM = { void: 'V', int: 'I', long: 'J', boolean: 'Z', float: 'F', double: 'D', byte: 'B', char: 'C', short: 'S' };

async function namesFor(version, manifest, { used, plain }) {
  // Fabric: the game's scrambled names → neutral ones
  const tiny = new AdmZip(await get(`https://maven.fabricmc.net/net/fabricmc/intermediary/${version}/intermediary-${version}-v2.jar`, `intermediary-${version}.jar`))
    .readAsText('mappings/mappings.tiny').split('\n');
  // Mojang: their names → the scrambled ones
  const meta = await (await fetch(manifest.versions.find((v) => v.id === version).url)).json();
  // (published since 1.14.4)
  const pro = meta.downloads.client_mappings ? (await get(meta.downloads.client_mappings.url, `mojang-${version}.txt`)).toString().split('\n') : [];
  const classes = new Map(); // Mojang's → scrambled
  for (const l of pro) { const m = l.match(/^(\S+) -> (\S+):$/); if (m) classes.set(m[1], m[2]); }
  const desc = (t) => { const dims = (t.match(/\[\]/g) || []).length; const b = t.replace(/\[\]/g, ''); return '['.repeat(dims) + (PRIM[b] || `L${(classes.get(b) || b).replace(/\./g, '/')};`); };
  const mojClass = new Map(); // scrambled → Mojang's
  const member = new Map(); // "owner name desc" or "owner name" (fields) → Mojang's
  let owner = null;
  for (const l of pro) {
    let m = l.match(/^(\S+) -> (\S+):$/);
    if (m) { owner = m[2].replace(/\./g, '/'); mojClass.set(owner, m[1].replace(/\./g, '/')); continue; }
    if ((m = l.match(/^ +(?:\d+:\d+:)?(\S+) ([^\s(]+)\((.*)\)(?::\d+:\d+)? -> (\S+)$/))) member.set(`${owner} ${m[4]} (${m[3] ? m[3].split(',').map(desc).join('') : ''})${desc(m[1])}`, m[2]);
    else if ((m = l.match(/^ +(\S+) (\S+) -> (\S+)$/))) member.set(`${owner} ${m[3]}`, m[2]);
  }
  // Forge's: the scrambled names → m_1234_ and f_1234_
  const srg = new Map();
  if (srgMembers(version)) {
    const t = new AdmZip(await get(`https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/${version}/mcp_config-${version}.zip`, `srg-${version}.zip`)).readAsText('config/joined.tsrg').split('\n');
    let o = null;
    for (const l of t) {
      if (l.startsWith('tsrg2') || l.startsWith('\t\t') || !l.trim()) continue;
      const p = l.trim().split(' ');
      if (!l.startsWith('\t')) { o = p[0]; if (srgClasses(version)) mojClass.set(o, p[1]); }
      else if (p[1].startsWith('(')) srg.set(`${o} ${p[0]} ${p[1]}`, p[2]);
      else srg.set(`${o} ${p[0]}`, p[1]);
    }
  }
  const mojang = {};
  const forge = {};
  const scrambled = new Map(tiny.filter((l) => l.startsWith('c\t')).map((l) => [l.split('\t')[2].replace(/^net\/minecraft\//, ''), l.split('\t')[1]]));
  if (srg.size) for (const x of plain) {
    const [owner, name, takes] = x.split(' ');
    const key = `${scrambled.get(owner) || owner} ${name}`;
    const exact = takes && `${key} ${takes.replace(/L(?:net\/minecraft\/)(class_[\w$]+);/g, (_, k) => `L${scrambled.get(k)};`)}`;
    const to = new Set([...srg].filter(([k]) => (exact ? k === exact : k === key || k.startsWith(`${key} `))).map(([, v]) => v).filter((v) => v !== name));
    if (to.size > 1) throw new Error(`${x} is ${[...to]} in ${version}`);
    if (to.size) forge[`=${name}`] = [...to][0];
  }
  let c = null;
  for (const l of tiny) {
    const p = l.split('\t');
    if (p[0] === 'c') {
      c = p[1];
      const token = p[2].replace(/^net\/minecraft\//, '');
      if (used.has(token) && mojClass.get(c)) mojang[token] = mojClass.get(c);
    } else if (p[0] === '' && (p[1] === 'm' || p[1] === 'f') && used.has(p[4])) {
      const key = p[1] === 'm' ? `${c} ${p[3]} ${p[2]}` : `${c} ${p[3]}`;
      if (srg.has(key)) forge[p[4]] = srg.get(key);
      // before 1.20 there's only Forge, so Mojang's name matters only where Forge has none
      if (member.has(key) && (minor(version) >= 20 || !srg.has(key))) mojang[p[4]] = member.get(key);
    }
  }
  return { mojang, forge };
}

fs.mkdirSync(cache, { recursive: true });
const manifest = await (await fetch('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json')).json();
const tables = {};
for (const [family, versions] of Object.entries(FAMILIES)) {
  const jar = fs.readdirSync(mods).find((f) => f.startsWith(`nimbus-core-${family}-`) && /^\d+\.\d+\.\d+\.jar$/.test(f.slice(`nimbus-core-${family}-`.length)));
  if (!jar) throw new Error(`No jar for ${family}`);
  const names = namesIn(path.join(mods, jar));
  const all = await Promise.all(versions.map(async (v) => [v, await namesFor(v, manifest, names)]));
  // each version only lists what's different from the one before
  const table = { mojang: {}, forge: {} };
  for (const kind of ['mojang', 'forge']) {
    let last = {};
    for (const [v, n] of all) {
      const now = n[kind];
      const diff = {};
      for (const k of Object.keys(now)) if (now[k] !== last[k]) diff[k] = now[k];
      for (const k of Object.keys(last)) if (!(k in now)) diff[k] = null;
      if (kind === 'mojang' || srgMembers(v)) table[kind][v] = diff;
      last = now;
    }
  }
  tables[family] = table;
  console.log(`${family}: ${names.used.size} names; ${all.map(([v, n]) => `${v} ${Object.keys(n.mojang).length}+${Object.keys(n.forge).length}`).join(', ')}`);
}
fs.writeFileSync(out, JSON.stringify(tables));
console.log(`${path.relative(root, out)} ${(fs.statSync(out).size / 1024).toFixed(0)} KB`);
