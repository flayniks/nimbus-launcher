// Turns packed character files into plain ones Blender can read: node decode.mjs <out folder> <in.glb>...
// Needs @gltf-transform/core, /extensions, /functions and meshoptimizer next to it (see README.md).
import path from 'path';
import { NodeIO } from '@gltf-transform/core';
import { ALL_EXTENSIONS } from '@gltf-transform/extensions';
import { dequantize } from '@gltf-transform/functions';
import { MeshoptDecoder } from 'meshoptimizer';

await MeshoptDecoder.ready;
const io = new NodeIO().registerExtensions(ALL_EXTENSIONS).registerDependencies({ 'meshopt.decoder': MeshoptDecoder });
const [out, ...files] = process.argv.slice(2);
for (const f of files) {
  const d = await io.read(f);
  const root = d.getRoot();
  await d.transform(dequantize({ pattern: /^(?!JOINTS_)/ }));
  const buffer = root.listBuffers()[0];
  const joints = [...new Set(root.listSkins().flatMap((s) => s.listJoints()))];
  const zero = d.createAccessor().setType('SCALAR').setArray(new Float32Array([0])).setBuffer(buffer);
  for (const a of root.listAnimations()) {
    // some were exported as Armature|Armature|Walk
    a.setName(a.getName().split('|').find((n) => !/Armature$/.test(n)) || a.getName());
    // joints a clip leaves alone stay where the file has them: say so, or Blender keeps the last clip's pose
    const has = new Set(a.listChannels().map((c) => `${joints.indexOf(c.getTargetNode())}:${c.getTargetPath()}`));
    joints.forEach((n, i) => {
      for (const [p, type, v] of [['translation', 'VEC3', n.getTranslation()], ['rotation', 'VEC4', n.getRotation()], ['scale', 'VEC3', n.getScale()]]) {
        if (has.has(`${i}:${p}`)) continue;
        const s = d.createAnimationSampler().setInput(zero).setOutput(d.createAccessor().setType(type).setArray(new Float32Array(v)).setBuffer(buffer)).setInterpolation('LINEAR');
        a.addSampler(s).addChannel(d.createAnimationChannel().setTargetNode(n).setTargetPath(p).setSampler(s));
      }
    });
  }
  for (const e of root.listExtensionsUsed()) if (/meshopt|quantization/.test(e.extensionName)) e.dispose();
  await io.write(path.join(out, path.basename(f)), d);
}
