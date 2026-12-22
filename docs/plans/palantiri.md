# Palantíri: the seeing-stones (2026-12-01)

A new system, not in LOTR 1.7.10 (Aaron, 2026-12-01): "a dynamic multiplayer/singleplayer system where it's useful in
both. It needs to vaguely visually spy on other areas of the world and other players, but not directly UNLESS another
player wields one too; then you can fully spy on them or have to compete with their will in a battle." A stone shows
places and people; it never carries you there.

Code: the seeing itself (gazes, visions, battles of wills, the screen) is the shared API's since 2026-12-22, `scry/` and
`client/scry/ScryScreen` (`api/docs/scrying.md`). LOTR's part, `lotr/src/main/java/com/porcupinestudios/lotrport/palantir/`:
the stones, `PalantirArt` (who is linked, waypoints, the Eye, the words) and `PalantirSettings`.
Data: `data/lotr_port/palantir_stone/*.json` (the seven), `data/lotr_port/palantir/settings.json` (all tuning),
`data/lotr_port/recipe/own/palantir.json` (the recipe). All reload with `/reload`.
Tests: `gametest/PalantirTests.java`, the API's unit test `scry/WillBattleTest.java`.

## Decisions

- **Seven stones, plus crafted ones** (Aaron, 2026-12-01: "there's just 7 generated but you can make your own", "eventually
  a crafting recipe that is ultra expensive"). The seven are placed in the world once each; crafted stones are extra and
  unlimited. A crafted stone is unbound until first used, then becomes a stone of its own (`lotr_port:made/<random>`),
  named by its anvil name or "<maker>'s Palantír". Crafted stones are weaker (`crafted.will` 0.8) and draw the Eye more
  (`crafted.eye_chance` 1.5). Recipe (guess, data only): 4 netherite ingots, 2 diamond blocks, 2 eyes of ender and a
  nether star.

## How it works (first version)

**Gazing.** Use a stone: a screen opens with what it can look at: every waypoint (places), every online player, and
every other stone someone carries. Pick one and the stone shows a small turning model of the land there (columns with
the blocks' map colours) and the creatures and people on it.

**Vague or clear.** The server decides, and a vague vision never carries names or exact places:
- *Vague* (`vague_clarity` 0.35): places, and players who carry no stone. Coarse (`vague`: 32 blocks out, every 4th
  column), the land breathes and is washed with the stone's colour, mist swirls, figures are nameless smudges shifted up
  to two columns. A player's vision is centred up to `vague_offset` (24) blocks from them and labelled only "somewhere
  in <biome>". A player seen this way may feel watched (`sense_chance`).
- *Clear*: a player who carries a stone, or the holder of a stone you name. Fine (`full`: 24 blocks, every column),
  every figure named, with what it holds and its health, and the exact coordinates. The one seen is told which stone
  looks on them.

**Battle of wills.** A player who is being watched through a stone can use their own stone to resist. Both screens show
a balance bar and a ring that pulses with the stone (every `pulse_period` ticks); Space or a click on the stone pushes.
A push on the pulse moves the balance by `strong_push` x your will; off the pulse it costs you (`weak_push` is
negative), so keeping time beats mashing. Will = the stone's `will` x (1 + `level_bonus` per experience level, up to
`level_cap`). The balance drifts slowly toward the defender, and when `max_ticks` run out the side ahead wins (the
defender on a tie). While fighting, each sees the other as clearly as they are winning. Looking away, dropping the
stone or logging out loses.
- The winner sees the loser clearly for `win_view_ticks`, stone or no stone.
- The loser is cast out: `loser_effects` (darkness, slowness, nausea) and no stone for `lose_cooldown_ticks`.
- Each battle goes in the shared history log (`lotr_port:palantir_battle`).

**The Eye** (what makes stones worth using, and risky, alone). Any gaze may be seized (`eye.chance` x the stone's
`eye_chance`: the Ithil-stone 5x, Orthanc 2x, Elostirion never). It is a battle against the server, which pushes on
`eye.accuracy` of the pulses. Beat it and every vision is clear for `eye.clarity_ticks` (5 minutes), so a winning
player can see places and people sharply. Lose and you are cast out as above. Players pledged to `spared_factions`
(Mordor, Dol Guldur, Angmar) are never seized.

**The seven** (`palantir_stone/*.json`; name, will, eye_chance, colour; guesses from the books):
Orthanc 1.1, the Anor-stone 1.2, the Ithil-stone 1.0 (Eye 5x), the Master-stone of Osgiliath 1.5, Annúminas 1.2,
Amon Sûl 1.0, Elostirion 1.0 (Eye never).

## Not built yet

- **Placing the seven in the world.** The stones exist as items (`Palantiri.stack(id)`, or
  `/give @s lotr_port:palantir[lotr_port:palantir_stone="lotr_port:orthanc"]`), but no structure or loot table holds
  them yet: Orthanc, Minas Tirith, Minas Morgul, Osgiliath, Annúminas, Amon Sûl and Elostirion need their landmarks
  first (`lotr/docs/structures.md`). When they go in, keep one of each per world (a saved record of which were placed).
- Stones lying in chests or on the ground can't be looked at (only carried ones).
- A stone set on a stand (a block) to gaze from, and seeing other dimensions.
- Time travel: a gaze at another tick through `TimeProvider` (seeing the past).
- Marking what you saw on the map; armies and colonies as targets.
- Sessions and the Eye's blessing live in memory and end when the server stops.
- Not tried in a running client yet: the orb drawing (`ScryScreen`) is unverified by eye.
