// The launcher's wordmark as a picture, for Nimbus Core: "Nimbus" in Jersey 15 with its shadow.
//   node tools/art/wordmark.mjs   (needs playwright)
import { createRequire } from 'node:module';
import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { execSync } from 'node:child_process';

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const require = createRequire(import.meta.url);
let playwright;
try { playwright = require('playwright'); } catch { playwright = require(path.join(execSync('npm root -g').toString().trim(), 'playwright')); }
const font = (await readFile(path.join(root, 'src/renderer/fonts/jersey-15-latin-400-normal.woff2'))).toString('base64');
const browser = await playwright.chromium.launch();
const page = await browser.newPage({ deviceScaleFactor: 1 });
for (const [file, size] of [['wordmark', 150], ['wordmark_small', 45]]) {
  await page.setContent(`<style>@font-face{font-family:J;src:url(data:font/woff2;base64,${font})}
    body{margin:0;background:transparent}b{display:inline-block;font:400 ${size}px/0.72 J;letter-spacing:${size / 50}px;color:#fff;padding:${size * 0.04}px 0 ${size * 0.11}px ${size * 0.04}px;text-shadow:0 ${size / 15}px 0 rgba(0,0,0,.55)}</style><b>Nimbus</b>`);
  await page.evaluate(() => document.fonts.ready);
  await page.locator('b').screenshot({ path: path.join(root, `mod/common/src/main/resources/assets/nimbus/textures/gui/${file}.png`), omitBackground: true });
}
await browser.close();
