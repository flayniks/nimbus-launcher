"""Instance icons: isometric blocks drawn from the same textures as the landscapes.

    python3 tools/art/icons.py src/renderer/img/blocks
"""
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from blocks import tex  # noqa: E402

# name -> top, left side, right side
ICONS = {
    'grass': ('grass_top', 'grass_side', 'grass_side'), 'dirt': ('dirt',) * 3, 'stone': ('stone',) * 3, 'cobble': ('cobble',) * 3, 'sand': ('sand',) * 3,
    'snow': ('snow', 'snow_side', 'snow_side'), 'log': ('log_top', 'log', 'log'), 'planks': ('planks',) * 3, 'bricks': ('bricks',) * 3, 'bookshelf': ('planks', 'bookshelf', 'bookshelf'),
    'crafting': ('crafting_top', 'crafting_side', 'crafting_side'), 'furnace': ('cobble', 'furnace', 'cobble'), 'chest': ('chest_side', 'chest_front', 'chest_side'),
    'tnt': ('tnt_top', 'tnt_side', 'tnt_side'), 'pumpkin': ('pumpkin_top', 'pumpkin_face', 'pumpkin_side'), 'melon': ('melon',) * 3, 'cherry': ('cherry_leaves',) * 3, 'leaves': ('leaves',) * 3,
    'diamond_ore': ('diamond_ore',) * 3, 'gold_ore': ('gold_ore',) * 3, 'redstone_ore': ('redstone_ore',) * 3, 'emerald_ore': ('emerald_ore',) * 3, 'lapis_ore': ('lapis_ore',) * 3,
    'iron_ore': ('iron_ore',) * 3, 'diamond': ('diamond_block',) * 3, 'gold': ('gold_block',) * 3, 'emerald': ('emerald_block',) * 3, 'iron': ('iron_block',) * 3, 'copper': ('copper',) * 3,
    'netherrack': ('netherrack',) * 3, 'obsidian': ('obsidian',) * 3, 'glowstone': ('glowstone',) * 3, 'amethyst': ('amethyst',) * 3, 'ice': ('ice',) * 3, 'slime': ('slime',) * 3, 'deepslate': ('deepslate',) * 3,
}


def draw(top, left, right, size=128, ss=4):
    """Every pixel looked up on the face it belongs to, then averaged down."""
    n = size * ss
    y, x = np.mgrid[0:n, 0:n] + 0.5
    s = n * 0.462                                                    # half width of the block
    cx, cy = n / 2, n * 0.5
    ux, uy = (x - cx) / s, (y - cy) / s
    out = np.zeros((n, n, 4))
    k = 0.5                                                          # 2:1 isometric
    hgt = 1.13
    top_y = -(2 * k + hgt) / 2
    # top face: rhombus centred at (0, top_y + k)
    a = (ux + (uy - top_y) / k) / 2                                  # along the right edge
    b = ((uy - top_y) / k - ux) / 2                                  # along the left edge
    def put(mask, u, v, name, light):
        t = tex(name)
        ui, vi = np.clip((u * 16).astype(int), 0, 15), np.clip((v * 16).astype(int), 0, 15)
        c = np.clip(t[vi, ui] * light, 0, 1)
        out[mask, :3] = c[mask]
        out[mask, 3] = 1
    m = (a >= 0) & (a < 1) & (b >= 0) & (b < 1)
    put(m, a, b, top, 1.10)
    mid = top_y + 2 * k
    u, v = ux + 1, (uy - (mid - k + k * (ux + 1))) / hgt
    m = (ux >= -1) & (ux < 0) & (v >= 0) & (v < 1)
    put(m, u, v, left, 0.86)
    u, v = ux, (uy - (mid - k * ux)) / hgt
    m = (ux >= 0) & (ux < 1) & (v >= 0) & (v < 1)
    put(m, u, v, right, 0.62)
    a4 = out.reshape(size, ss, size, ss, 4)
    al = a4[..., 3:].mean((1, 3))
    rgb = (a4[..., :3] * a4[..., 3:]).sum((1, 3)) / np.maximum(a4[..., 3:].sum((1, 3)), 1e-6)
    return Image.fromarray((np.concatenate([rgb, al], 2) * 255 + 0.5).astype(np.uint8), 'RGBA')


if __name__ == '__main__':
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    for name, faces in ICONS.items():
        draw(*faces).save(os.path.join(out, name + '.png'), optimize=True)
    # flat tiles for the interface itself
    for name in ('dirt', 'grass_side', 'grass_top'):
        Image.fromarray((tex(name) * 255).astype(np.uint8)).save(os.path.join(out, f'tile_{name}.png'), optimize=True)
    print(len(ICONS), 'icons')
