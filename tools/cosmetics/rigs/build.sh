#!/bin/sh
# Rebuilds the .rig files: build.sh <blender> <out> <kaykit-game-assets> <decoded quaternius glbs> <RobotExpressive.glb> [names...]
# Four at a time; with no names, all of them. See README.md for where the sources come from.
here=$(cd "$(dirname "$0")" && pwd)
blender=$1; out=$2; kk=$3; qu=$4; robot=$5; shift 5
names=${*:-$(cat "$here"/characters*.py | grep -A1 '^@character' | sed -n 's/^def \([a-z_]*\).*/\1/p')}
echo $names | tr ' ' '\n' | xargs -P 4 -n 4 "$blender" -b --python-exit-code 1 --python "$here/run.py" -- "$out" "$kk" "$qu" "$robot" 2>&1 | grep -E 'RIG |Error|error:|File .*rigs|^[A-Za-z]*Error|FAILED'
