# Silurians: a sleeping city under the ground (2026-12-22)

Doctor Who's Homo reptilia, for the TARDIS mod: people who owned the planet first, asleep in shelters deep below it, who
wake when somebody digs too loudly. They are not a monster to farm. Every shelter is a small society that can be
crept past, woken, fought, frozen, bargained with or put back to sleep.

Code: `tardis/.../creature/silurian` (its own registers, client classes and tests, one line in `TardisRB`). Numbers:
`data/tardis_rb/tardis/silurian/`. Names: `assets/tardis_silurian/lang/`, so race branches don't fight over one file.

**Status (2026-12-22)**: everything below is built (notes: `tardis/docs/silurians.md`). Not built: Silurian colonists beyond
their race file, shelters in Middle-earth, Sea Devils.

## What the show gives us
- Cold-blooded hunters: fast when warm, sluggish when cold (tardis.fandom "Silurian").
- Shelters with hibernation units, dug to outlast a disaster that never came. Drilling woke one (The Hungry Earth).
- Warriors in masks with heat rays and a venomous tongue; scholars and elders, often with the third eye, which holds
  people still, revives and burns through walls.
- The earth swallows people whole; captives wake up strapped down in the city.
- An elder who wants to share the planet, a soldier who doesn't, and a way to put the city back to sleep (Cold Blood).
- Dinosaurs as guard animals, eggs, Silurian guards who changed sides (Vastra).

## One idea under everything: heat
A Silurian has a body temperature that follows the air (`Providers.temperature`, so LOTR's seasons count), nearby light
and fire, water, snow. It is one stored number; everything else is computed from it.
- **Vigour** (0 to 1) scales speed and damage. Warm: faster than a player. Cold: slow.
- **Torpid** below a threshold: it folds up and does nothing. It can be led away, or killed, or brought home.
- So snowballs, powder snow, water and winter are real weapons, and torches and deserts help them.
- Heat rays refill from warmth, mask sight shows warmth, raptor eggs hatch in warmth.

## The shelter
The **core** block is the shelter: it holds the noise it heard (a value and a tick, the decay is computed), who it
trusts, and which treaties stand. Put one down anywhere and it is a shelter.

| Phase | When | What happens |
|---|---|---|
| Dormant | little noise | pods shut, everyone asleep |
| Stirring | noise over the first line | tremors above, pods glow, a warning |
| Awake | noise over the second line | pods open, warriors come out, the ground starts taking people |
| Sleeping | an elder called the sleep | back to the pods, deaf for some days |

Noise comes from game events (block broken, explosion...), weighted by data, less with distance.

## Castes (data, `caste/*.json`)
- **Warrior**: masked, heat ray at range, tongue up close, warriors spread round a target instead of queueing. The mask
  breaks off at half health.
- **Scholar**: third eye. Look into it too long and you are held; look away to break it. Revives torpid Silurians.
- **Elder**: doesn't fight. The one you talk to.

## Venom
Three stages over a few minutes, the last one deadly to the weak. An antidote or an empty pod cures it. Outlive it
and it changes you: **Silurian blood**, strong in the heat, slow in the cold, until a pod undoes it.

## Taken by the ground
While a shelter is awake, people it doesn't trust standing on natural ground above are caught by a snare. Step out of it in time, or
be pulled out by a friend, or wake up in the cells.

## Talking
Standing per player and shelter, -100 to 100. Killing costs a lot, hitting some. Gifts, bringing torpid prisoners home and time help.
Hold a parley item (white banner) with no blood on your hands and warriors hold fire. The elder's screen: give a gift,
trade, ask for the sleep, make a treaty. A treaty opens barriers and the lift; at high standing a warrior will swear to
guard you. Kill one and it is over. Creative mode passes every requirement.

## Raptors
Shelter raptors guard the hatchery. An egg kept warm hatches, and the hatchling follows whoever hatched it.

## Structure
A code-built structure (seeded, no template): a domed hub with the core, four wings (barracks, laboratory with cells, hatchery, vault),
a gravity lift to a ring of blue grass and standing stones on the surface. Biome tag
`tardis_rb:has_structure/silurian_shelter` decides where.
