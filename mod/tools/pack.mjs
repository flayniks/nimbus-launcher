// Puts the built Nimbus Core jars where the launcher ships them from. Every jar brings the same pictures and models
// (8 MB of them), so those go into one assets-<version>.zip and the launcher puts the two back together:
//   node mod/tools/pack.mjs
import fs from 'fs';
import path from 'path';
import AdmZip from 'adm-zip';

const root = path.join(import.meta.dirname, '..');
const out = path.join(root, '..', 'resources', 'mods');
const version = JSON.parse(fs.readFileSync(path.join(root, '..', 'package.json'))).version;

/** The newest build of every family: the Java 8 one where there is one. */
const jars = new Map();
const add = (dir) => {
  const name = fs.readdirSync(dir).filter((f) => f.startsWith('nimbus-core-') && (f.endsWith(`-${version}.jar`) || f.endsWith(`-${version}-java8.jar`))).sort((a, b) => b.length - a.length)[0];
  if (!name) throw new Error(`No ${version} jar in ${dir}`);
  jars.set(name.replace('-java8', ''), path.join(dir, name));
};
for (const d of ['fabric-1.21', 'fabric-26']) add(path.join(root, d, 'build', 'libs'));
for (const kind of ['legacy', 'ancient']) {
  const families = path.join(root, kind, 'build', 'families');
  for (const d of fs.readdirSync(families)) add(path.join(families, d, 'build', 'libs'));
}

const shared = new Map();
const slim = new Map();
for (const [name, file] of jars) {
  const own = new AdmZip();
  const seen = new Set();
  for (const e of new AdmZip(file).getEntries()) {
    if (e.isDirectory) continue;
    const data = e.getData();
    if (!e.entryName.startsWith('assets/')) { own.addFile(e.entryName, data); continue; }
    if (shared.size && !seen.size && !shared.has(e.entryName)) throw new Error(`${name}: ${e.entryName} is only here`);
    if (shared.has(e.entryName) && !shared.get(e.entryName).equals(data)) throw new Error(`${name}: ${e.entryName} differs`);
    shared.set(e.entryName, data);
    seen.add(e.entryName);
  }
  if (seen.size !== shared.size) throw new Error(`${name}: ${seen.size} of ${shared.size} assets`);
  slim.set(name, own);
}

for (const f of fs.readdirSync(out)) if (f.endsWith('.jar') || f.endsWith('.zip')) fs.rmSync(path.join(out, f));
const assets = new AdmZip();
for (const [name, data] of shared) assets.addFile(name, data);
slim.set(`assets-${version}.zip`, assets);
for (const [name, zip] of slim) {
  // the same date every time, so the same build gives the same file
  for (const e of zip.getEntries()) e.header.time = new Date(2026, 0, 1);
  zip.writeZip(path.join(out, name));
}
for (const f of fs.readdirSync(out)) console.log(`${(fs.statSync(path.join(out, f)).size / 1024).toFixed(0).padStart(6)} KB  ${f}`);
