# Kantrofarri (dream crabs)
Read when: touching `creature/kantrofarri/`, its data (`tardis/kantrofarri/`), or anything that moves players between
dimensions (dreams keep them in). Why it is like this: `docs/plans/kantrofarri.md`.

- **Registration**: `Kantrofarri` holds the entities, items, haze block and tags, and is the only line in `TardisRB`.
  The client half (`client/DreamClient`) is its own `@Mod` class for the client, so nothing else names it. Names are
  in `assets/kantrofarri/lang/` (its own namespace, so branches don't fight over `en_us.json`).
- **Thoughts** (`Thoughts`, memory only): 0 to 1 per player. Raised by looking at `#tardis_rb:thought_of`, carrying a
  full jar, and the `mind.words` in chat; `#tardis_rb:hides_thoughts` on the head cuts gains. Crabs and sleepers find
  players by this alone. Creative and spectator players are left alone.
- **The crab** (`DreamCrab`): DORMANT, WAKING, HUNTING, GRIPPING. `onCeiling` is synced and turns gravity off; it crawls
  the ceiling itself (no pathfinding up there) and drops when over its prey or out of ceiling. It rides the face it
  grabs; the ridden player is told by hand (`tellRider`), because the tracker only tells other players.
- **Sleepers** (`Sleeper`): HOST (a mob, saved whole inside as NBT, given back by `free()`), BODY (a player's), DOUBLE
  (in dreams, the dreamer's skin). Blows aimed at the face hit the crab, `feeding.shared` of them the host too.
- **Dreams** (`dream/Dreams`, saved `tardis_rb_dreams`, `dataVersion` 1): `fallAsleep` makes a `Dream` and shuts the
  player's eyes; when `DreamPlaces` has copied the place, `enter` saves the whole player (`saveWithoutId`), leaves a
  body and moves them. Every waking (`rise`) first puts that save back, then goes to the next dream or to the body.
  So nothing gained or lost in a dream counts, other mods' attachments included.
- **Places** (`DreamPlaces`): dimension `tardis_rb:dream`, real coordinates unless another dream is there (then 1024
  blocks east). Biomes are copied for the colours. Blocks with block entities from other mods, and
  `#tardis_rb:undreamable`, become haze; what containers hold is copied (it can't get out), and so are the machines in
  `#tardis_rb:dream_copied`. Empty dreams are cleared every 5 s.
- **Nights** (`NightCrabs`): in the settings' `worlds` (dimension ids or `namespace:*`), a full sleep ends with a crab
  `night.chance` of the time: `Dreams.caughtInBed` makes the same dream but says nothing, so they wake as on any morning.
  Wild crabs spawn only in `worlds` too. Beds are allowed there (vanilla refuses in a dimension that isn't `natural`),
  and sleeping in one with a fixed time leaves the world's clock alone.
- **What it costs**: time. Staying asleep never kills; every waking says how long it has been and how many blocks were
  placed or broken for nothing. The dream wears thin as `feeding.ticks` pass (ache, then Father Christmas), and sleepers
  leave a dreamer alone until they doubt it or think of crabs.
- **Tells** (`dream/Tells`, data `tell/*.json`): `type`, `lucidity`, `chance`, `min_layer`, `max_layer`, `swaps`, `share`
  (of the matching blocks). Tells
  with chance 1 from layer 0 must add up to 1 or more (GameTest `dreamDataLoads`). A new kind: a `Type`, its effect in
  `DreamPlaces` or `Dreams.sync`, where it is noticed in `DreamEvents`, and two lang lines (`notice.`, `hint.`).
- **Doubting**: sneak + use with an empty hand. The client sends `DreamNet.Doubt`; the server compares the block with the
  real one. Answered only while dreaming, for ten minutes after, or with a manual in the pack.
- **Leaving**: `DreamEvents` cancels every dimension change out of a dream except our own and those in the tick a command
  ran; a command's teleport wakes the player where it sent them.
- **Commands** (ops): `/dream sleep|night|wake|lucid|where [player]`, `/dream think <amount>`.
- **Art**: `tools/kantrofarri.py` writes the models (`assets/tardis_rb/creature/*.json`, read by `client/JsonModel`) and
  textures together. Change it there, not in the files.

## Pitfalls
- `ServerPlayer.hurt` does nothing right after a dimension change (`isChangingDimension`), so `Dreams.die` sets the
  health and calls `die` itself.
- A dream nobody is in is out of date (the place has changed since): `fallAsleep` only shares one somebody is in.
- A chunk is unloaded, creatures and all, before its dream is cleared. Everything in a dream is marked with the dream's
  id, and whatever is left of an old one is refused when it loads (`Dreams.belongs`).
- The loading screen would give a dream away: `DreamClient.Dark` replaces it with black, both ways.
- Tests: each is its own batch, because players caught within `dream.shared` blocks share a dream.
- The dream dimension's own light and sky are the Overworld's; `client/DreamSky` shows those of the place dreamt of.
