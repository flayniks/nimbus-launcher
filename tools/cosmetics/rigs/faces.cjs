// Pictures of the characters' faces for the Powers menu, in tools/cosmetics/art/face: one per face.
// NODE_PATH=<where playwright is> node tools/cosmetics/rigs/faces.cjs id,faces id,faces... (pumpkin_king,4)
const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');

const root = path.resolve(__dirname, '../../..');
const PAGE = `<!doctype html><script type="module">
import * as T from '/src/renderer/vendor/three/three.module.min.js';
import { parseRig, RigMotion } from '/src/renderer/js/rig.js';
const lin = (c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4);
window.shot = async (id, face) => {
  const res = await fetch('/mod/common/src/main/resources/assets/nimbus/rigs/' + id + '.rig');
  const rig = parseRig(await new Response(res.body.pipeThrough(new DecompressionStream('gzip'))).arrayBuffer());
  const mo = new RigMotion(rig); mo.step({ move: 0, vy: 0, attack: 0 }, 0.01); mo.deform();
  const canvas = document.createElement('canvas'); canvas.width = canvas.height = 384;
  const r = new T.WebGLRenderer({ canvas, antialias: true, alpha: true, preserveDrawingBuffer: true });
  const sc = new T.Scene(); sc.add(new T.AmbientLight(0xffffff, 1.7)); const d = new T.DirectionalLight(0xffffff, 1.8); d.position.set(10, 40, 60); sc.add(d);
  const col = Float32Array.from(rig.rgb, (c) => lin(c / 255));
  const box = new T.Box3(); const all = new T.Box3(); const v = new T.Vector3();
  for (const g of rig.groups) {
    if (g.w[2] === 1 || (g.w[1] >= 0 && g.w[1] !== face)) continue;
    const idx = rig.tri.slice(g.start * 3, (g.start + g.count) * 3);
    for (const i of idx) { v.set(mo.outPos[i * 3], mo.outPos[i * 3 + 1], mo.outPos[i * 3 + 2]); all.expandByPoint(v); if (g.w[1] === face) box.expandByPoint(v); }
    const geo = new T.BufferGeometry();
    geo.setAttribute('position', new T.BufferAttribute(mo.outPos, 3)); geo.setAttribute('normal', new T.BufferAttribute(mo.outNor, 3)); geo.setAttribute('color', new T.BufferAttribute(col, 3));
    geo.setIndex(new T.BufferAttribute(idx, 1));
    const see = (g.flags & 2) !== 0;
    const o = { vertexColors: true, transparent: see, opacity: see ? g.alpha / 255 : 1, depthWrite: !see };
    sc.add(new T.Mesh(geo, g.flags & 1 ? new T.MeshBasicMaterial(o) : new T.MeshLambertMaterial(o)));
  }
  const c = box.getCenter(new T.Vector3()); const s = box.getSize(new T.Vector3());
  const half = Math.max(s.x, s.y) * 0.5 + 3.5;
  const cam = new T.OrthographicCamera(-half, half, half, -half, -200, 200); cam.position.set(c.x, c.y + 4, c.z + 50); cam.lookAt(c.x, c.y, c.z);
  r.render(sc, cam);
  // drawn big and made smaller, so the edges are smooth
  const out = document.createElement('canvas'); out.width = out.height = 96; const g2 = out.getContext('2d'); g2.imageSmoothingQuality = 'high'; g2.drawImage(canvas, 0, 0, 96, 96);
  return out.toDataURL('image/png');
};
document.title = 'ready';
</script>`;

(async () => {
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const page = await browser.newPage();
  page.on('pageerror', (e) => console.error(e.message));
  await page.route('http://nimbus.test/**', (route) => {
    const p = new URL(route.request().url()).pathname;
    if (p === '/') return route.fulfill({ contentType: 'text/html', body: PAGE });
    return route.fulfill({ contentType: p.endsWith('.js') ? 'text/javascript' : 'application/octet-stream', body: fs.readFileSync(path.join(root, p)) });
  });
  await page.goto('http://nimbus.test/');
  await page.waitForFunction(() => document.title === 'ready');
  const dir = path.join(root, 'tools/cosmetics/art/face');
  fs.mkdirSync(dir, { recursive: true });
  for (const arg of process.argv.slice(2)) {
    const [id, n] = arg.split(',');
    for (let i = 0; i < Number(n); i++) {
      const url = await page.evaluate(([a, b]) => window.shot(a, b), [id, i]);
      fs.writeFileSync(path.join(dir, `${id}_${i}.png`), Buffer.from(url.split(',')[1], 'base64'));
    }
    console.log(id, n);
  }
  await browser.close();
})();
