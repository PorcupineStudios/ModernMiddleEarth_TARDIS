# Weeping Angels (`creature/angel`)

Plan: `../docs/plans/weeping-angels.md`. Numbers: `data/tardis_rb/tardis/angel/settings.json` (`AngelTuning`, `/reload`).
Names and texts: `assets/tardis_angels/lang/` (its own namespace, so creature branches don't fight over `en_us.json`).
Everything is registered in `AngelContent`; `TardisRB` only calls `AngelContent.register(modBus)`.

## Seeing (`AngelSight`, `AngelNet`)
- Only line of sight. The client sends `View` when it changes: the tangents of its real field of view (zoom and window
  shape count). A player who has sent nothing gets a default view.
- `AngelSight.sees(player, entity or box, range)`: inside the frustum, with a clear ray to some part of the body. No
  blinking and no light level, on purpose. Spectators see nothing.
- `WeepingAngel.look` asks this first thing each tick. Seen, or in front of a kin whose eyes are uncovered
  (`AngelPose.eyesOpen`), it is locked: no movement, no turning, no new pose. The client never interpolates its
  position, or a glance back would show it gliding. It casts no shadow, as the statue blocks don't.

## Statues (`AngelFaceBlock`, `AngelStatueBlock`, `AngelStatueBlockEntity`)
- The face on a cross of `#tardis_rb:angel_stone` (golem shape) raises a statue: two blocks, with pose, wear and energy in
  the lower one's block entity. `AngelStatueRenderer` uses the angel's own model and skins, so the two look the same.
- Energy is counted in tier 1 cell units; `statue.energy` wakes it once nobody sees it, never in Peaceful. In: `statue.dust`
  per quantum dust, `statue.pour` per click with a charged cell, `statue.soak_per_second` from a TARDIS's stores. An angel at
  `tricks.wake_statues_at` fills one outright for `tricks.wake_statue_cost` of its own.
- Its visual shape is empty so that a sight line to its own middle isn't stopped by itself.

## The touch (`AngelTouch`, `AngelVictim`)
- With a past to go to: `TimeTransit.begin` to a moment some days back (`touch.days` by how fed it is) through
  `WatchTravel.destination`. Else the neck snaps (`damage_type/weeping_angel`).
- `touch.grace` ticks after coming through time nothing can take you, or the angel that waited would do it again.
- Home: a Time Watch, dying, or the slow path (`touch.slow_path`): the nights to sleep are kept on the player.

## Escaping and beating one (`WeepingAngel.findPrey`, `starve`)
- `hurt` lets through only commands, the void and a creative player's hand. On purpose nothing beats an angel on the spot
  but another angel: no weapons, drains or wearing it down. The unprepared escape.
- `findPrey` needs a clear line to them. Without one it goes to `lastSeen`, never to where they really are, and after
  `body.forget` ticks they are lost. One drawn at night (`scenting`) finds them without eyes until it first sees them.
- `starve` takes the daily loss (`hunger.decay_per_day`, awake or held by kin; in `tick`, because a held mob has no AI
  step). At 0 it becomes a statue block where it stands, or beside it, or the item where there is no room, and
  drops its loot table.

## Hunger and tricks (`AngelTricks`)
`fed` 0-1 sets speed, reach of its hunt, the days it throws you and its texture (eroded, weathered,
whole). Fed by victims, charged cells (`TimeCharge`), a TARDIS's energies and `#angel_prey`. Unseen and
hunting it puts out `#angels_put_out`, knocks down `#angels_knock_down`, speaks in the voice of whoever it killed, and
at `wake_statues_at` wakes a statue near it. At night `hunts` sends one after players with charged cells or
near a TARDIS.

## Other mobs (entity type tags)
- `tardis_rb:angel_touch`: its blows send players into the past instead of hurting them.
- `tardis_rb:timey_wimey`: the detector dings for it.

A data pack can add any mod's mob; the code names none.

## Items, garden
Carved face, Timey-Wimey Detector, sketchbook, quantum dust (a starved angel leaves it). `AngelGarden` is the ruined garden
feature, biomes `#has_angel_garden`, rarity in its placed feature; its harmless ones are statue blocks.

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
textures, the carved face and the icons; change it there. `AngelModel` reads the json as a jar resource. **Never put
such a file in `assets/<ns>/geo/`**: GeckoLib loads everything in there, and one it can't read stops the client.

## Checking
- `AngelTests` (batches `angel_*`): locked while seen, moves unseen, kin holding each other and starving, nothing breaking one, losing one, the touch and the way home,
  the formation and waking of a statue, the drawing, the garden, the maze.
- `tools/angel_shots.py <out dir> [first step] [last step]`: the headless client; line-ups, a statue raised and woken,
  drawings, a night among waking angels.
