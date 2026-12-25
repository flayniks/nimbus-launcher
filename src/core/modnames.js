'use strict';
const AdmZip = require('adm-zip');

/**
 * Nimbus Core for 1.20 to 1.21.11 is built once, with Fabric's neutral names (class_1234, method_1234, field_1234).
 * NeoForge and Forge run the same game under other names, so its classes are translated here: every name a class
 * uses sits in its constant pool, as text, and each neutral name means one thing only. names.json (made by
 * mod/tools/names.mjs) says what each one is called in each version.
 */

/** Forge's own names were used up to 1.20.4, by NeoForge's first releases too (up to 1.20.1). */
function namesFor(table, mcVersion) {
  const upTo = (diffs) => {
    if (!diffs[mcVersion]) return null;
    const out = {};
    for (const [v, diff] of Object.entries(diffs)) {
      Object.assign(out, diff);
      if (v === mcVersion) break;
    }
    for (const k of Object.keys(out)) if (out[k] == null) delete out[k];
    return out;
  };
  return { mojang: upTo(table.mojang), forge: upTo(table.forge) };
}

/** The names for a loader's instance: classes are always Mojang's, members Forge's where the loader kept those. */
function pickNames(table, loader, mcVersion, srg) {
  const { mojang, forge } = namesFor(table, mcVersion);
  if (!mojang) return null;
  if (!srg || !forge) return mojang;
  const out = {};
  for (const [k, v] of Object.entries(mojang)) out[k] = /^(method|field|comp)_/.test(k) ? forge[k] || v : v;
  for (const k of Object.keys(forge)) if (k.startsWith('=')) out[k] = forge[k];
  return out;
}

const TOKEN = /(net[/.]minecraft[/.])(class_\d+(?:\$class_\d+)*)|\b(method_\d+|field_\d+|comp_\d+)\b/g;

function translate(text, names) {
  // a few names were never scrambled, so they read the same everywhere but in Forge's: listed as "=name"
  if (names[`=${text}`]) return names[`=${text}`];
  return text.replace(TOKEN, (all, pkg, cls, member) => {
    if (member) return names[member] || all;
    // a class (or, when only its outer class is known, that one's new name)
    let to = names[cls];
    for (let rest = '', c = cls; !to && c.includes('$');) {
      rest = c.slice(c.lastIndexOf('$')) + rest;
      c = c.slice(0, c.lastIndexOf('$'));
      if (names[c]) to = names[c] + rest;
    }
    if (!to) return all;
    return pkg.includes('.') ? to.replace(/\//g, '.') : to;
  });
}

/** One class file with its names translated. */
function translateClass(buf, names) {
  const parts = [buf.subarray(0, 10)];
  const count = buf.readUInt16BE(8);
  let p = 10;
  for (let i = 1; i < count; i++) {
    const tag = buf[p];
    if (tag === 1) {
      const len = buf.readUInt16BE(p + 1);
      const raw = buf.subarray(p + 3, p + 3 + len);
      const text = raw.toString('latin1');
      const next = translate(text, names);
      if (next === text) parts.push(buf.subarray(p, p + 3 + len));
      else {
        const body = Buffer.from(next, 'latin1');
        const head = Buffer.alloc(3);
        head[0] = 1;
        head.writeUInt16BE(body.length, 1);
        parts.push(head, body);
      }
      p += 3 + len;
    } else {
      // the sizes of the other kinds of constant
      const size = { 3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 9: 5, 10: 5, 11: 5, 12: 5, 15: 4, 16: 3, 17: 5, 18: 5, 19: 3, 20: 3 }[tag];
      if (!size) throw new Error(`Unknown constant ${tag} in a class file`);
      parts.push(buf.subarray(p, p + size));
      p += size;
      if (tag === 5 || tag === 6) i++;
    }
  }
  parts.push(buf.subarray(p));
  return Buffer.concat(parts);
}

/** Forge up to 1.20.4 complains about a mod without one of these. */
const PACK = JSON.stringify({ pack: { description: 'Nimbus Core', pack_format: 15, supported_formats: [15, 999], min_format: 15, max_format: 999 } });

/** The whole jar, translated (and without Fabric's description of it). */
function translateJar(jar, names) {
  const zip = new AdmZip(jar);
  for (const e of zip.getEntries()) {
    if (e.entryName.endsWith('.class')) e.setData(translateClass(e.getData(), names));
  }
  zip.deleteFile('fabric.mod.json');
  zip.addFile('pack.mcmeta', Buffer.from(PACK));
  return zip.toBuffer();
}

module.exports = { pickNames, translate, translateClass, translateJar };
