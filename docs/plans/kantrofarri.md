# Kantrofarri, the dream crabs (2026-12-22)

From "Last Christmas" (2014): blind, deaf, hand-shaped parasites that hunt by feeling the picture of themselves in
somebody's mind, wrap round a face, and feed on the brain while its owner dreams that nothing is wrong. How it works
in code and how to extend it: `tardis/docs/kantrofarri.md`.

## The idea in one line
**Being caught looks like getting away.** The player tears the crab off and carries on, in a copy of the place they
were standing in, while their real body lies asleep with the crab on its face. Working that out is the fight.

## What the show gives us, and what we do with it
| In the show | In the game |
|---|---|
| Blind and deaf; they sense themselves being seen or thought of | Each player has a *thought* level. Looking at a crab (or a sleeper) raises it, and so does naming it in chat or carrying one. It fades, faster while busy (mining, fighting, crafting). A crab knows where you are only while you think of it |
| Dormant for centuries | It hangs curled on a ceiling or sits on a floor, and costs almost nothing until somebody thinks of it |
| Drops from above, wraps round the face | It crawls floors, walls and ceilings, drops, leaps. A grab can be fought off for a moment; a helmet helps |
| A dream so real the victim thinks they woke | On a lost struggle the screen says the same thing as on a won one |
| Dreams inside dreams | Each waking is into another dream until the layers run out |
| "It's a long story" | What people in the dream answer |
| The book test: every copy opens at the same page and reads differently | The Dreamer's Manual: a page's word never changes awake, and always changes asleep |
| Pain in the right temple | Grows with how much is eaten |
| Santa, the mind fighting back | Father Christmas comes when a dreamer is losing or has begun to doubt, and sends sleepers back to bed |
| Sleepers are doubles of the dreamers | In the dream they wear the dreamer's own skin |
| Shared dreams | Players caught close together share one, and wake together if they stand together. A friend can go in after a sleeper |
| The crab dies to ash when its victim wakes | Same; the ash is an ingredient |
| The tangerine on the windowsill | Sometimes there is one in your pocket after the last waking |

## Where they come from
Only the Doctor Who worlds (settings `worlds`), never the Overworld, Middle-earth or Roshar. Every sleep there has a
chance of a crab in the night: the sleeper wakes, everything looks the same, and a few things aren't.

## The dream
- **A place**: dimension `tardis_rb:dream`, empty. The blocks round the sleeper are copied into it a budget a tick
  while their eyes are shut, at the same coordinates (moved over only if another dream is already there). Machines and
  portals the crab can't picture come out as haze. Nothing is stored but the seed, the place and the layer.
- **Tells**: what is wrong with this dream. Each is a registered type and a data file picks which can turn up at which
  layer: swapped materials, the whole place mirrored, tangerines in every chest, a stopped sun, signs and people
  that give the same non-answer, the edge that leads back in, the manual. Noticing one raises *lucidity*.
- **The cost is wasted time**: whatever is built, mined or earned in a dream is gone on waking, and nobody dies of
  staying asleep. As the crab feeds (*memory*, 1 to 0) the dream gets harder to believe in.
- **Waking**: once lucid, stand still with eyes shut (hold sneak) until it takes. Sleepers come to break it.
  Dying in a dream drops you a layer deeper and costs memory.
- **Nothing gets out**: the player as they were is put back whole on waking, so dream items, experience and ender
  chests can't be carried home and real ones can't be lost.

## In the real world
- The body lies there as a *sleeper* that anyone can see, guard, hurt or help. If it dies, so does the player.
- A friend can shake a sleeper (they hear it: lucidity), use waking salts (a layer less), cut at the crab (risky: some
  of every blow reaches the host) or take the sleeper's hand and dream with them.
- Mobs in the `tardis_rb:dream_hosts` tag can be caught too. They become sleepers that get up and walk when someone
  thinks of them; killing the crab gives the mob back as it was. A crab that finishes a meal buds.

## Items
Crab jar (catch a dormant one, throw or drink it in), telepathic gland, crab ash, blank band (hides most of your
thoughts), waking salts, Dreamer's Manual, tangerine.

## Later
- Nightmare set pieces built by data (the Arctic base), crabs that follow a memory to a friend across worlds.
- Porcian training dreams: a tame crab as a safe simulator for practising fights.
- Colony use through Ring Realms: an outbreak among colonists.
