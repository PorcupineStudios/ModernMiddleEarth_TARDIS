# The Great Library: a Vashta Nerada place to explore (2026-12-22)

A domed hall in an old dark forest, and under it three floors of rooms, all of them books, all of them dark. Every
book was printed on paper from one forest, and the forest's hunters hatched between the pages. This is the place where
everything the Vashta Nerada do (`vashta-nerada.md`) matters at once. It uses the creatures and they don't know about
it, so either can be taken without changing the other's rules: the Library needs the creatures, not the other way
round. Names, words, art and layout are our own.

## What it plays like
1. **Find it.** Dark forests and old growth taiga hold them. A *reader's ticket* (paper, spores, amethyst) finds the
   nearest branch and says how far and which way.
2. **Go down.** Stairs wind down a shaft of books under the glass dome. Every doorway has a sign: which room is next
   (`2-B4`: floor 2, column B, row 4) and what it is.
3. **Ask the faces.** Courtesy nodes know the building: which books are missing and where, where the lights and the
   stairs are, which door to take, and how many shadows on this floor belong to nobody.
4. **Buy time with light.** Each floor has a lighting desk, far from where you arrive. Throw it and light walks out room
   by room. It fails again in a few minutes, beginning beside the floor's nest, and the hive minds each time.
5. **Bring back the index.** One volume a floor is overdue, on a marked shelf in the far stacks. The returns desk on the
   lowest floor takes them, and only that opens the vault. Its walls can't be broken.
6. **Meet the last expedition.** A camp on each floor: their things, their log, and one of them, still walking.
7. **Be saved.** The core behind the vault door catches readers who die in the Library, while it has room. Books make
   more room. It also lends an enchanted book for levels and a blank one: three titles a day, the same for everyone.
8. **Decide.** Once, and for good:
   - *Turn every light back on.* It takes three minutes, the light climbs from the core, and every shadow comes for you.
     Somebody living must stay inside. Then the Library is lit and safe for ever.
   - *Leave it to them.* No lamp will burn there again. The swarms never touch the people who stood there, and hunt what
     else comes in. Others can ask to be known later.

## How it is made
- `LibraryPlan` works the layout out from a seed: a maze on each floor with some loops, one door to the vault, desks and
  shelves as far off as the floor allows. It knows no Minecraft and is tested on 2,000 seeds.
- Rooms are one chunk each. A piece saves only which library and which room; `LibraryRooms` builds it again from that.
- Lamps aren't tracked: whether one is lit is a function of when the desk was thrown, how far the room is from the desk
  and from the nest, and the time (`LibraryLights`). Lamps near players are put right twice a second.
- `LibraryMemory` saves per library: phase, volumes returned, room to save, and when each floor's lights went on. An
  untouched library saves nothing.
- Numbers and the expedition's words are data (`data/<ns>/tardis/great_library/settings.json`). Size, floors, blocks
  (`palette`), biomes and spacing are in the structure's own files.

## Later
- Data ghosts of the saved, who can be talked to and sent on errands.
- A TARDIS destination for the nearest branch; the Library in its past, lit and full of readers.
- Colonies: a lit Library as a research building.
- A Middle-earth place of the same kind in its own style. It is not in Middle-earth's biomes now, on purpose.
