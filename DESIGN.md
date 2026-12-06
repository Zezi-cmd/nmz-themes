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

### 3. Magical meadow (idea)
- Grassy, flowery arena
- Boss reskins with old random event monsters, for example the tree spirit or the evil chicken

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
