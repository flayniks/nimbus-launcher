// Player models: they stand in for your skin. 50 of them, 50,000 coins each (Verity, with the most
// powers, costs more). Verity is made of parts (verity.mjs); the rest are characters with real
// skeletons and animations, made in Blender by tools/cosmetics/rigs: `rigs` names their files, one per form.
import { fx } from './kit.mjs';
import verity from './verity.mjs';

const PRICE = 50000;
const items = [...verity];

/** Adds a model. o: { rigs (its own id by default), forms, faces, power, effects }. */
function model(id, name, rarity, desc, { rigs = [id], forms, faces, power, effects = [] } = {}) {
  items.push({
    id: `model_${id}`, name, slot: 'model', rarity, price: PRICE, desc,
    m: { rigs, ...(forms ? { forms } : {}), ...(faces ? { faces } : {}), ...(power ? { power } : {}) },
    parts: [],
    fx: effects,
  });
}

/** Sparks, smoke and the like. When the power is on: on(kind, ...). Stuck to the body where they start: { body: true }. */
const on = (k, o) => fx(k, { ...o, when: { ...o.when, power: 1 } });

const FIRE = [0xffd35c, 0xff7a1a, 0xff3a10];
const SOUL = [0x5ff2ff, 0x2a7fff, 0xffffff];

// ------------------------------------------------------------------ people

model('knight', 'Knight', 'legendary', 'Steel plate from helm to boots, a blue plume, a sword in hand and a round shield on the arm.');
model('dark_knight', 'Dark Knight', 'mythic', 'Black horned armour trimmed in red, eyes burning in the visor, a greatsword over the shoulder. Its power: a dark aura, and the blade catches fire.', {
  power: 'Dark aura',
  effects: [
    on('smoke', { at: [0, 2, 0], rate: 26, v: [0, 5, 0], sp: -10, life: 1.4, c: [0x1a0a1a, 0x3a0a1a, 0x101014] }),
    on('ember', { at: [0, 4, 0], rate: 16, v: [0, 8, 0], sp: -9, life: 1, g: 3, c: [0xff2030, 0xc81e30] }),
  ],
});
model('samurai', 'Samurai', 'legendary', 'Red lacquered armour, a wide helmet with a golden crest, and a katana at the ready.');
model('ninja', 'Ninja', 'legendary', 'Hooded and masked in black, a red scarf behind and a blade in hand. Its power: a smoke bomb.', {
  power: 'Smoke bomb',
  effects: [on('smoke', { at: [0, 14, 0], rate: 45, v: [0, 2, 0], sp: -18, life: 1.4, c: [0x2a2d3a, 0x4a4d5a, 0x6b7080] })],
});
model('viking', 'Viking', 'legendary', 'A horned helm, a big ginger beard, furs over the shoulders and an axe that has seen things.');
model('cowboy', 'Cowboy', 'epic', "A wide-brimmed hat, a red bandana, a leather vest with a sheriff's star, and quick hands.");
model('chef', 'Chef', 'epic', 'A tall white hat, a proper moustache, a buttoned jacket and a trusty frying pan.');
model('wizard', 'Wizard', 'mythic', 'A great pointed hat, a long white beard and a staff with a green gem. Its power: magic that swirls round you.', {
  power: 'Magic',
  effects: [
    on('star', { at: [0, 18, 0], rate: 18, v: [0, 3, 0], sp: -14, life: 1.2, c: [0xffe27a, 0x7cf5ff, 0xc084fc] }),
    fx('spark', { at: [-12.8, 15.2, 10.2], rate: 7, v: [0, 5, 0], sp: 3, life: 0.8, c: [0x7cffb0, 0xffffff], body: true }),
  ],
});
model('ice_queen', 'Ice Queen', 'mythic', 'A crown of ice, frost-white hair, a blue winter coat and a staff of ice. Its power: a blizzard, with icicles circling you.', {
  power: 'Blizzard',
  effects: [
    on('snow', { at: [0, 34, 0], rate: 40, v: [0, -4, 0], sp: -18, life: 1.8, g: -2, c: [0xffffff, 0xd8f4ff, 0x9fe7ff] }),
    fx('spark', { at: [0, 34, 0], rate: 4, v: [0, 2, 0], sp: 5, life: 0.7, c: [0xbff6ff] }),
  ],
});
model('angel', 'Angel', 'mythic', 'White and gold, a halo above and feathered wings that beat slowly. Its power: heavenly light.', {
  power: 'Heavenly light',
  effects: [
    on('star', { at: [0, 20, 0], rate: 14, v: [0, 4, 0], sp: -16, life: 1.4, c: [0xffe27a, 0xffffff] }),
    fx('spark', { at: [0, 38, 0], rate: 4, v: [0, 2, 0], sp: 5, life: 0.8, c: [0xffe27a] }),
  ],
});
model('vampire', 'Vampire', 'mythic', 'Pale and red-eyed, black hair and a high collar lined with red. Its power: turn into a bat and back.', {
  rigs: ['vampire', 'vampire_bat'], forms: ['Vampire', 'Bat'],
  effects: [fx('smoke', { at: [0, 16, 0], rate: 6, v: [0, 1, 0], sp: -6, life: 1, c: [0x2a1a2a, 0x1a1020], when: { form: 1 } })],
});
model('werewolf', 'Werewolf', 'mythic', "A plain villager, until it isn't: a hulking grey wolf-man with glowing eyes. Its power: change between the two.", {
  rigs: ['werewolf', 'werewolf_wolf'], forms: ['Human', 'Wolf'],
});
model('pirate', 'Pirate Captain', 'legendary', 'A big red hat, a ginger beard, a wooden leg, a cutlass, and a parrot that never leaves.');
model('pharaoh', 'Pharaoh', 'legendary', 'A striped gold-and-blue headdress, a jewelled collar and a striped crook of office.');
model('mummy', 'Mummy', 'legendary', 'Wrapped head to toe in old bandages, green eyes glowing in the dark gap. Its power: an ancient curse.', {
  power: 'Curse',
  effects: [
    on('smoke', { at: [0, 14, 0], rate: 20, v: [0, 3, 0], sp: -13, life: 1.6, c: [0x3a6a2a, 0x5a9a3a, 0x2a4a1a] }),
    on('spark', { at: [0, 25, 8], rate: 8, v: [0, 2, 3], sp: 3, life: 0.7, c: [0x7cff5a], body: true }),
  ],
});
model('cyborg', 'Cyborg', 'legendary', 'Half human, half machine: a steel face plate, a red eye, an antenna and a glowing core.');
model('clown', 'Clown', 'epic', 'An orange wig, a red nose, a party hat and a suit in every colour there is.');
model('astronaut', 'Astronaut', 'legendary', 'A white spacesuit with a dark visor, a radio and a life-support pack. Its power: the jetpack fires.', {
  power: 'Jetpack',
  effects: [-2.7, 2.7].map((x) => on('ember', { at: [x, 7, -8.6], rate: 40, v: [0, -22, -2], sp: 3, life: 0.45, g: -10, c: [0xffd35c, 0xff7a1a, 0xffffff], body: true }))
    .concat(on('smoke', { at: [0, 6, -9], rate: 12, v: [0, -6, -3], sp: 4, life: 1.2, c: [0xc8ccd6, 0xe8ebf0], body: true })),
});
model('diver', 'Deep-sea Diver', 'legendary', 'An old brass diving helmet with glass portholes, a canvas suit and a red air tank. Its power: bubbles.', {
  power: 'Bubbles',
  effects: [
    fx('bubble', { at: [0, 36, 0], rate: 5, v: [0, 6, 0], sp: 4, life: 1.6, g: 3, c: [0xbff6ff, 0x7ad8ff, 0xffffff], body: true }),
    on('bubble', { at: [0, 18, 0], rate: 45, v: [0, 9, 0], sp: 9, life: 2.2, g: 4, c: [0xbff6ff, 0x7ad8ff, 0xffffff] }),
  ],
});

// ------------------------------------------------------------------ monsters

model('zombie_king', 'Zombie King', 'legendary', 'Green, hungry and royal: a golden crown, a red cape trimmed with fur, and only one shoe.');
model('skeleton_lord', 'Skeleton Lord', 'mythic', 'All bone, with a golden crown, a purple mantle and a sword. Its power: green soul fire.', {
  power: 'Soul fire',
  effects: [on('ember', { at: [0, 4, 0], rate: 30, v: [0, 9, 0], sp: -9, life: 0.9, g: 3, c: [0x7cffb4, 0x34d399, 0xffffff] })],
});
model('reaper', 'Reaper', 'mythic', 'A hooded black robe, a skull in the dark of the hood, and a great scythe. Its power: blue soul fire.', {
  power: 'Soul fire',
  effects: [
    fx('smoke', { at: [0, 3, 0], rate: 8, v: [0, 1, 0], sp: -8, life: 1.2, c: [0x101014, 0x1c1c24] }),
    on('ember', { at: [0, 5, 0], rate: 30, v: [0, 8, 0], sp: -9, life: 1, g: 3, c: SOUL }),
  ],
});
model('demon', 'Demon', 'mythic', 'Red all over, with curling black horns, bat wings and a trident. Its power: hellfire.', {
  power: 'Hellfire',
  effects: [
    on('ember', { at: [0, 2, 0], rate: 36, v: [0, 10, 0], sp: -11, life: 0.8, g: 4, c: [0xffb23f, 0xff5a1a, 0xff2a10] }),
    on('smoke', { at: [0, 4, 0], rate: 10, v: [0, 6, 0], sp: -9, life: 1.4, c: [0x2a1414, 0x3a2020] }),
  ],
});
model('pumpkin_king', 'Pumpkin King', 'mythic', 'A carved pumpkin for a head, lit from inside, with a golden crown and a ragged purple coat. Its powers: four carved faces, and candlelight.', {
  faces: ['Grin', 'Scary', 'Surprised', 'Sleepy'], power: 'Candlelight',
  effects: [
    on('ember', { at: [0, 21, 9], rate: 10, v: [0, 4, 2], sp: 3, life: 0.8, c: [0xffd35c, 0xff9a1a], body: true }),
    on('spark', { at: [0, 30, 0], rate: 6, v: [0, 6, 0], sp: 4, life: 1, c: [0xffd35c], body: true }),
  ],
});
model('creeper_man', 'Creeper Man', 'legendary', 'A creeper that learned to walk on two legs. Its power: charged, wrapped in blue lightning.', {
  power: 'Charged',
  effects: [on('spark', { at: [0, 16, 0], rate: 30, v: [0, 2, 0], sp: 13, life: 0.35, c: [0x5fc8ff, 0xffffff, 0x2a7fff] })],
});
model('void_walker', 'Void Walker', 'mythic', 'A dark hood full of stars, with violet eyes where a face should be. Its power: a portal ring and purple sparks.', {
  power: 'Teleport',
  effects: [
    fx('spark', { at: [0, 18, 0], rate: 5, v: [0, 1, 0], sp: 8, life: 0.8, c: [0xb57bff, 0xd58bff] }),
    on('star', { at: [0, 16, 0], rate: 36, v: [0, 0, 0], sp: 14, life: 0.6, c: [0xb57bff, 0xd58bff, 0xffffff] }),
  ],
});
model('alien', 'Alien', 'legendary', 'A bright green visitor with curly purple antennae and very big eyes. Its power: four faces, one of them glowing.', { faces: ['Calm', 'Glowing', 'Shocked', 'Wink'] });
model('ghost', 'Ghost', 'legendary', 'A little white sheet with tiny hands that floats wherever it goes. Four faces, and its power fades it almost away.', {
  faces: ['Boo', 'Happy', 'Scared', 'Sleepy'], power: 'Fade',
  effects: [on('spark', { at: [0, 12, 0], rate: 8, v: [0, 2, 0], sp: 9, life: 1, c: [0xc8d0ff, 0xffffff] })],
});
model('slime', 'Slime', 'legendary', 'A bouncy, wobbly blob you can see right through. It squashes and stretches as it goes. Its power: three faces.', { faces: ['Happy', 'Angry', 'Sleepy'] });
model('magma_cube', 'Magma Cube', 'legendary', 'Blocks of dark rock round a molten core, grinning as it bounces. Its power: an eruption.', {
  power: 'Eruption',
  effects: [
    fx('ember', { at: [0, 20, 0], rate: 5, v: [0, 6, 0], sp: 5, life: 0.8, g: 4, c: FIRE }),
    on('ember', { at: [0, 21, 0], rate: 60, v: [0, 16, 0], sp: 9, life: 1.2, g: 14, c: FIRE }),
    on('smoke', { at: [0, 24, 0], rate: 12, v: [0, 9, 0], sp: 4, life: 1.6, c: [0x2a1a1a, 0x4a3a3a] }),
  ],
});
model('fire_spirit', 'Fire Spirit', 'mythic', 'A living flame with a wild grin that floats over the ground and throws embers. Its power: an inferno.', {
  power: 'Inferno',
  effects: [
    fx('ember', { at: [0, 16, 0], rate: 12, v: [0, 8, 0], sp: -9, life: 0.9, g: 4, c: [0xffd35c, 0xff7a1a] }),
    on('ember', { at: [0, 4, 0], rate: 55, v: [0, 14, 0], sp: -13, life: 1, g: 6, c: [0xffd35c, 0xff5a1a, 0xffffff] }),
    on('smoke', { at: [0, 32, 0], rate: 10, v: [0, 8, 0], sp: 4, life: 1.4, c: [0x3a2a2a, 0x5a4a4a] }),
  ],
});
model('storm_cloud', 'Storm Cloud', 'mythic', 'A fluffy little cloud with a smile. Its power: it turns dark and angry, with rain and lightning.', {
  power: 'Storm',
  effects: [on('drop', { at: [0, 11, 0], rate: 55, v: [0, -14, 0], sp: -11, life: 0.7, g: -10, c: [0x7ad8ff, 0x3bb8ff] })],
});

// ------------------------------------------------------------------ machines and golems

model('robot', 'Robot', 'legendary', 'A round-headed robot in bright yellow who loves to dance about. Its power: six faces on its screen.', { faces: ['Happy', 'Sad', 'Angry', 'Love', 'Error', 'Thinking'] });
model('mech', 'Mech', 'mythic', 'A walking machine with a frog at the wheel. Its powers: switch to the red battle mech with its flamingo pilot, and fire up the boosters.', {
  rigs: ['mech', 'mech_battle'], forms: ['Mech', 'Battle'], power: 'Boosters',
  effects: [-7, 7].flatMap((x) => [
    on('ember', { at: [x, 9, -12], rate: 34, v: [0, -10, -6], sp: 4, life: 0.5, g: -4, c: [0x7ad8ff, 0xffffff, 0x3bb8ff], body: true }),
    on('smoke', { at: [x, 8, -12], rate: 7, v: [0, -4, -5], sp: 3, life: 1, c: [0x8a8a94, 0xc8c8d0], body: true }),
  ]),
});
model('iron_giant', 'Iron Giant', 'legendary', 'A towering golem of riveted iron with a glowing core, red eyes and vines growing over the plates.');
model('lava_golem', 'Lava Golem', 'mythic', 'A hulking golem of black rock with lava glowing through every crack. Its power: an eruption of embers.', {
  power: 'Eruption',
  effects: [
    fx('ember', { at: [0, 24, 0], rate: 8, v: [0, 6, 0], sp: 10, life: 0.8, g: 3, c: [0xffd35c, 0xff7a1a] }),
    on('ember', { at: [0, 42, 0], rate: 55, v: [0, 12, 0], sp: 12, life: 1.2, g: 8, c: [0xffd35c, 0xff5a1a, 0xffffff] }),
    on('smoke', { at: [0, 46, 0], rate: 12, v: [0, 6, 0], sp: 4, life: 1.6, c: [0x2a2a2a, 0x4a4a4a] }),
  ],
});
model('crystal_golem', 'Crystal Golem', 'mythic', 'A golem of dark stone with pink and blue crystals bursting from its back and arms. Its power: shine.', {
  power: 'Shine',
  effects: [
    fx('spark', { at: [0, 30, 0], rate: 5, v: [0, 2, 0], sp: 14, life: 0.8, c: [0xe0b8ff, 0xffffff] }),
    on('star', { at: [0, 24, 0], rate: 30, v: [0, 3, 0], sp: 16, life: 1, c: [0xe0b8ff, 0xff8ae8, 0xffffff] }),
  ],
});

// ------------------------------------------------------------------ animals and friends

model('frog_knight', 'Frog Knight', 'epic', 'A brave frog in shining armour, with a sword, a shield and a crown that is slightly too small.');
model('teddy', 'Teddy Bear', 'epic', 'A soft brown teddy with round ears, a red bow and a heart on its belly. Its power: hugs (hearts everywhere).', {
  power: 'Hugs',
  effects: [on('heart', { at: [0, 20, 5], rate: 7, v: [0, 5, 2], sp: 6, life: 1.4, c: [0xff3b5c, 0xff8ab0] })],
});
model('bunny', 'Bunny', 'epic', 'A white bunny with long ears, pink cheeks, a cotton tail and a carrot for later.');
model('panda', 'Panda', 'epic', 'Round, black and white, and never without a bamboo snack.');
model('penguin', 'Penguin', 'epic', 'A round penguin with an orange beak, pink cheeks and a bow tie. Its power: a party hat (and confetti).', {
  power: 'Party',
  effects: [on('confetti', { at: [0, 34, 0], rate: 20, v: [0, 8, 0], sp: 7, life: 1.6, g: 6, c: [0xff3b5c, 0xffd24a, 0x34d399, 0x3bb8ff, 0xb57bff] })],
});
model('snowman', 'Snowman', 'legendary', 'Three snowballs, a carrot nose, coal buttons, stick arms, a top hat and a red scarf. Its power: snowfall.', {
  power: 'Snowfall',
  effects: [on('snow', { at: [0, 38, 0], rate: 30, v: [0, -4, 0], sp: -16, life: 2, g: -2, c: [0xffffff, 0xe8f4ff] })],
});
model('wolf', 'Wolf', 'legendary', 'A grey wolf with a pale chest and a bushy tail. It walks, gallops and leaps on all fours.');
model('fox', 'Fox', 'legendary', 'A clever orange fox with black socks, big ears and a white-tipped tail. Its power: a sly trick (it vanishes in a puff).', {
  power: 'Trick',
  effects: [on('smoke', { at: [0, 10, 0], rate: 34, v: [0, 3, 0], sp: 13, life: 0.9, c: [0xf6f0e8, 0xe8782a, 0xffffff] })],
});
model('black_cat', 'Black Cat', 'legendary', 'A sleek black cat with glowing yellow eyes, a red collar and a bell. Lucky, or not.');
model('unicorn', 'Unicorn', 'mythic', 'A white horse with a golden horn, golden hooves and a mane in every colour. Its power: rainbow wings and a trail of stars.', {
  power: 'Rainbow',
  effects: [
    fx('star', { at: [0, 13, -20], rate: 4, v: [0, 2, -2], sp: 3, life: 1, c: [0xffd24a, 0xffffff], body: true }),
    on('star', { at: [0, 13, -20], rate: 36, v: [0, 2, -6], sp: 6, life: 1.6, c: [0xff3b5c, 0xffa23a, 0xffe14a, 0x34d399, 0x3bb8ff, 0xb57bff], body: true }),
  ],
});
model('mini_dragon', 'Mini Dragon', 'mythic', 'A green dragon with cream horns and orange wings that never quite lands. Its power: fire breath.', {
  power: 'Fire breath',
  effects: [on('ember', { at: [0, 18.8, 13], rate: 80, v: [0, 0, 20], sp: 4, life: 0.6, g: -2, c: [...FIRE, 0xffffff], body: true })],
});
model('trex', 'T-Rex', 'mythic', 'A big green tyrannosaurus with tiny arms, a mouth full of teeth and a long tail. Its power: a ground-shaking roar.', {
  power: 'Roar',
  effects: [
    on('smoke', { at: [0, 22, 29], rate: 30, v: [0, 2, 14], sp: 6, life: 0.7, c: [0xe6e4ea, 0xc8c8d0], body: true }),
    on('smoke', { at: [0, 0, 0], rate: 24, v: [0, 3, 0], sp: 14, life: 1, c: [0x8a7a5a, 0x6a5a3a] }),
  ],
});

export default items;
