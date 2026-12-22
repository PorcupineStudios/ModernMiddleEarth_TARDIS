# Weeping Angels (`creature/angel`)

Plan: `../docs/plans/weeping-angels.md`. Numbers: `data/tardis_rb/tardis/angel/settings.json` (`AngelTuning`, `/reload`).
Names and texts: `assets/tardis_angels/lang/` (its own namespace, so creature branches don't fight over `en_us.json`).
Everything is registered in `AngelContent`; `TardisRB` only calls `AngelContent.register(modBus)`.

## Seeing (`AngelSight`, `AngelNet`)
- The client sends `Eyes` when it changes: which eyes are shut and the tangents of its real field of view (zoom and
  window shape count). A player who has sent nothing gets a default view.
- `AngelSight.sees(player, entity, range)`: not blinking or blind, inside the frustum (one shut eye takes that half
  away), a clear ray to some part of its body, and enough light where it stands (`sight.dark_light`), unless within
  `dark_reach` or with night vision. Spectators see nothing.
- `WeepingAngel.look` asks this first thing each tick. Seen, or in front of a kin whose eyes are uncovered
  (`AngelPose.eyesOpen`), it is locked: no movement, no turning, no new pose. The client never interpolates its
  position, or a blink would show it gliding.
- A real angel and a statue are one entity type, so nothing on the client gives it away. The `Statue` flag stays on
  the server; never sync it.

## Eyes (`AngelGaze`, `client/`)
- Eyes dry while an angel is in sight (`eyes.dry_ticks`) and at 0 the server makes them blink. Keys: V left eye, B both,
  N right eye. Both shut wets them fast, one shut slowly, looking away in between.
- The angel in the eye: `AngelVictim.image` 0-1 while eyes meet, 1-2 the countdown (said in chat to everyone near), 2 it
  climbs out. Both eyes shut starves it.
- `AngelHud`: eyelids and stone go under the crosshair layer, the eye icon over it.

## The touch (`AngelTouch`, `AngelVictim`)
- With a past to go to: `TimeTransit.begin` to a moment some days back (`touch.days` by how fed it is) through
  `WatchTravel.destination`. Else the neck snaps (`damage_type/weeping_angel`).
- `touch.grace` ticks after coming through time nothing can take you, or the angel that waited would do it again.
- Home: a Time Watch, dying, or the slow path (`touch.slow_path`): the nights to sleep are kept on the player.

## Hunger and tricks (`AngelTricks`)
`fed` 0-1 sets speed, health, reach of its hunt, the days it throws you and its texture (eroded, weathered, whole;
hurt wears it down too). Fed by victims, charged cells (`TimeCharge`), a TARDIS's energies and `#angel_prey`. Unseen and
hunting it puts out `#angels_put_out`, knocks down `#angels_knock_down`, speaks in the voice of whoever it killed, and
at `wake_statues_at` turns statues near it into angels. At night `hunts` sends one after players with charged cells or
near a TARDIS.

## Other mobs (entity type tags)
- `tardis_rb:weeping_angels`: looking at it dries the eyes.
- `tardis_rb:angel_touch`: its blows send players into the past instead of hurting them.
- `tardis_rb:timey_wimey`: the detector dings for it.

A data pack can add any mod's mob; the code names none.

## Items, garden
Statue (places a harmless one, pose chosen by where you click), Timey-Wimey Detector, mirror (held up, it shows an angel
itself: it holds one without eyes, but wears), quantum dust. `AngelGarden` is the ruined garden feature, biomes
`#has_angel_garden`, rarity in its placed feature.

## Drawings (`SketchbookItem`, `AngelDrawing`, `Likeness`)
The stack keeps only how far the angel had come and since when nobody has looked (game time), so a drawing in a chest
needs no ticking: it is worked out when it is next in a frame, a pack or on the ground, and there the angel comes out.
The drawing's four looks are the item property `tardis_rb:grown`.

## The Maze of the Dead (`AngelMaze`, `AngelMazePiece`)
Structure type `tardis_rb:angel_maze`; its numbers are in `worldgen/structure/angel_maze.json`, how often in
`structure_set/angel_mazes.json`, the chests in `loot_table/chests/angel_maze.json`. One piece saves only a corner and a
seed; passages, stones and angels are worked out again for each chunk, so everything random must come from
`at(x, y, z)`, never from the `random` that `postProcess` is given.

## Model and textures
`tools/weeping_angel.py [--preview out.png]` writes the model (`assets/tardis_rb/creature_models/weeping_angel.json`), its three
textures, the HUD and the icons; change it there. `AngelModel` reads the json as a jar resource. **Never put
such a file in `assets/<ns>/geo/`**: GeckoLib loads everything in there, and one it can't read stops the client.

## Checking
- `AngelTests` (batches `angel_*`): locked while seen, moves unseen, light, kin holding each other, the touch and the
  way home, the image, the drawing, the garden, the maze.
- `tools/angel_shots.py <out dir> [first step]`: the headless client; line-ups, a night among waking angels, eyelids.
