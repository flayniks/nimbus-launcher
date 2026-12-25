// The landscapes Nimbus shows: on Home, behind the pages and on the launch splash.

/** The pictures at the top of Home. All rendered for Nimbus, see tools/art/scene.py. */
export const SCENES = [
  ['meadow', 'Meadow'], ['cherry', 'Cherry grove'], ['autumn', 'Autumn'], ['snow', 'Snow'], ['dusk', 'Sunset'], ['night', 'Night'], ['nether', 'Nether'],
];

export const sceneUrl = (id) => `img/scenes/${id}.webp`;

/** The picked landscape, or one that fits: the time of day first, then the season. */
export function sceneFor(pick, now = new Date()) {
  if (SCENES.some(([id]) => id === pick)) return pick;
  const hour = now.getHours();
  if (hour >= 21 || hour < 6) return 'night';
  if (hour >= 17) return 'dusk';
  const month = now.getMonth();
  if (month === 11 || month < 2) return 'snow';
  if (month < 5) return 'cherry';
  return month < 8 ? 'meadow' : 'autumn';
}
