# Player models

Every player model except Verity is a character with a skeleton: `mod/common/src/main/resources/assets/nimbus/rigs/<name>.rig`.
The launcher (`src/renderer/js/rig.js`) and Nimbus Core (`Rig.java`) play the same files with the same maths, so what you see
in the shop is what you get in game.

They start from free character packs, which are then repainted, given new parts, faces, forms and powers, and made to move
in everything a Minecraft player does (stand, walk, run, jump, fall, sneak, swim, glide, sit, sleep, hit, get hurt).

## Where they come from

All of it is [CC0](https://creativecommons.org/publicdomain/zero/1.0/) (public domain). Thank you!

- **KayKit** [Adventurers](https://github.com/KayKit-Game-Assets/KayKit-Character-Pack-Adventures-1.0) and [Skeletons](https://github.com/KayKit-Game-Assets/KayKit-Character-Pack-Skeletons-1.0) by Kay Lousberg
- **[Quaternius](https://quaternius.com)**: animated monsters, animals, mechs and people
- **RobotExpressive** by Tomás Laulhé (Quaternius), changes by Don McCurdy, from the three.js examples

## Building them

Needs Blender 4.2 (`numpy` comes with it).

1. Clone the two KayKit packs into one folder.
2. Get the Quaternius files as .glb (npm's `@netforge/asset-library-files` has them) and unpack them with
   `node decode.mjs <out folder> <in.glb>...`. It also needs `@gltf-transform/core`, `/extensions`, `/functions` and `meshoptimizer`.
3. `build.sh <blender> <out> <kaykit folder> <decoded folder> <RobotExpressive.glb> [names...]`
4. Copy the .rig files to `mod/common/src/main/resources/assets/nimbus/rigs/`, then `node tools/cosmetics/build.mjs`.
5. Faces shown in the menus: `node tools/cosmetics/rigs/faces.cjs robot,6 ghost,4 ...`, then `build.mjs` again.

- `characters.py`, `characters2.py`: the characters, one function each
- `rig.py`: loads, repaints, adds parts, collects clips, writes the file (its format is at the end of it)
- `shapes.py`: balls, tubes, slabs and the like for new parts; `props.py`: crowns, hats and other extras
- `kaykit.py`, `monsters.py`: which clip is used for what, per family of skeletons
