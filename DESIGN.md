# NMZ Themes - design notes

## Plan
Finish every mechanic of the Winter theme first, then reuse those same systems for the next themes. Each
new theme should mostly be new models, colors and IDs on top of systems that already work.

## Themes
### 1. Winter Wonderland (in progress)
- Snowy floor, frozen gray walls with snow on top, frozen lava (also in 117 HD)
- Wintumber tree in place of the stalagmite; some rocks become snowy present piles
- Green garlands along the walls
- Candy cane torches with flames
- Potion vial with a green crown and red glass
- Falling snow; snow piles up on a player who stands still, bursts when they leave or click it

### 2. Inferno (idea)
- Boss reskins with Inferno / Fight Caves monsters, for example TzTok-Jad and TzKal-Zuk
- To check: monster size (Zuk is very large and may not fit the arena), and that each monster has
  idle, walk, attack and death animations to map onto the boss's own

### 3. Magical Meadow (in progress, 2026-12-05)
- Look of the Enchanted Valley (fairy ring BKQ, region 12102). Its objects came from ::nmzscan there.
- The valley is built like the NMZ cave: cave wall faces (1459, models 782/783/784) and the valley's
  tree wall (16285, models 16144/16145/16146) use the same 3 model slots, and the cave top (1460) is
  the same model (834) as the valley's cliff top (16297) with another recolor
- Tree walls swapped in by matching each face's vertices to a cave model and turn; treetops (16159)
  on cave tops near the wall; cave tops recolored to the valley's tan (7329 -> 19909, RGB15)
- Tree walls moved in toward the arena center (default 40 units, ::nmzmeadow inset N) so the filled
  strip under them is hidden; a second row of the same trees stands at the old cave-wall spot to fill
  the gap behind them
- Floor: valley grass (16382-16385) and the little flowers: white daisies (16271, 16273, no recolor)
  and yellow (16272, 16274, recolored from blue); no pebble clumps (not in the meadow itself).
  Lilies (1175-1177) in the water,
  bullrushes (16276-16278) on the shore
- GOTCHA: the cache dump writes recolors as 15-bit RGB (5 bits each), not game HSL (flowerbed_red
  31808 = pure red). Convert with MeadowPalette.fromRgb15 and match with recolorRgb15
- Falling flower petals use real flower heads cut from the little flower models (Petals.java)
- No petal pile (dropped 2026-12-05): a mound of flower heads looked bad, and the snow pile shape
  with the game's cherry blossom texture (58) rendered as a plain pink mound
- Floor under the cave walls the game never draws (color 12345678) is filled with grass, because the
  tree walls don't cover it like the cave walls did
- The lever's wall (6628, model 5804) is swapped too, in the first slot
- Treetops along the wall (fairy2_forest_top, 16286) raised by the cave wall's height to close the
  gap at the wall tops; tune with ::nmzmeadow top N
- Lava becomes still water (texture 1); stalagmite becomes the large valley pine (16265)
- Still eyeballed: the grass floor color (tune with ::nmzmeadow; a rescan at BKQ records real colors)
- Not placed yet: plants, waterfall, centaurs

## Reusable systems (built for Winter)
- Floor, wall and object recolor palette (per theme)
- Floor texture swaps (lava to ice), plus 117 HD floor IDs
- Object swaps: replace a scenery object with another model (tree, presents)
- Decorations along the walls (garlands)
- Torch replacement (candy canes plus flame)
- Particles that follow the player (falling snow) and a pile that builds while standing still

## Tried and dropped
- Boss reskins (Santa / Anti-Santa over Trapped Soul / Count Draynor, 2026-12-05). Hiding the real
  boss and drawing another NPC's model in its place worked, including walk and attack animations, but
  RuneLite's Interact Highlight still outlines the hidden boss's real shape, and a plugin can't stop
  that. Making the boss model see-through in place corrupted other models. The Inferno and meadow
  boss ideas hit the same problem, so they need a different approach first.
