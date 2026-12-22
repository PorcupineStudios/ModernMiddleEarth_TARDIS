# Weeping Angels (2026-12-22)

The Weeping Angels as a creature with its own rules, built on the mod's time travel. Code `tardis`
`creature/angel`, numbers `data/tardis_rb/tardis/angel/settings.json` (`/reload`), notes for whoever changes it
`tardis/docs/weeping-angels.md`.

## What makes them play differently
You can't fight one by hitting it. You fight it with where you look, how long you can keep looking, light, and where
the angels themselves are looking. Losing doesn't kill you: it strands you in the past, which is a real place here.

## Mechanics
1. **Quantum lock.** Seen by anyone, an angel is stone: it can't move, and only a pickaxe or a blast marks it. Seen
   means in a player's real field of view (the client sends it), with a clear line to some part of it, in enough light
   (or with night vision). Unseen, it is fast.
2. **Eyes.** Looking at an angel dries your eyes; when they are dry you blink, and it moves. B shuts both eyes when
   *you* choose. V and N shut one: they recover, but you are blind on that side. Several players
   watching in turns can hold an angel for ever.
3. **They cover their own eyes.** An angel seen by another angel is stone too. They hide their faces near each other
   and uncover them only to take someone, so prey that slips out from between two angels leaves both locked for good.
4. **The touch.** A caught player is thrown into the past (a real past world made from the block recorder), days
   before. Ways home: a Time Watch with fuel; dying; or the slow path, sleeping night after night until the present
   comes round. Things built in the past are still there in the present, so the stranded can leave their friends
   messages. Where there is no past to go to (inside a TARDIS, in the vortex, a world too young), it breaks necks.
5. **Hunger.** Angels live on time energy: the days a victim never lived, charged cells people carry, a TARDIS's artron
   and rift energy. A starved angel is an eroded lump, slow and weak; a fed one is whole, fast and throws people
   further back. A well-fed angel wakes ordinary statues near it as new angels.
6. **The angel in your eye.** Look one in the eyes from close by and its image gets into yours. You start counting
   down. At zero an angel climbs out. Shutting your eyes starves it, with the angel still in front of you.
7. **Stolen light.** Unseen angels near prey put out lamps, candles and campfires and knock down torches.
8. **Stolen voices.** An angel that has killed someone speaks with their name to lure others.
9. **Statues.** Harmless angel statues look exactly the same. Players can carve them; ruined gardens hold both kinds.
   The Timey-Wimey Detector goes ding near the real ones, faster the closer they are.
10. **Drawn to time.** Carrying charged cells or parking a TARDIS brings a hungry angel after you at night.
11. **A mirror.** Held up to an angel it shows the angel itself, which holds it without your eyes, but the glass wears.
    Made with the quantum dust a broken angel leaves.
12. **Images.** Whatever holds the image of an angel becomes an angel. A sketchbook held up to one makes a drawing. While
    nobody sees it the figure lowers its hands, reaches out and climbs out of the page, in a frame, a pack or a chest.
    Tear it up or burn it in time. A drawing of a statue never changes, which tells the two apart; a drawing hung where
    someone will look away is a trap.
13. **The Maze of the Dead.** Catacombs under a broken stair in the grass. Every statue in them is an angel, left to starve:
    slow and weak, until it has fed on you. Dead ends always hold one, and a ring of them stands round the chests in the
    middle. No other monster lives there.

Status: all of it is built (`creature/angel`). What is tested and how: `tardis/docs/weeping-angels.md`.

## Later
- Winter Quay (a hotel that feeds on the same people for ever).
- Two-headed Aplan statues, cherubs that put lights out and giggle.
- Rescue: a TARDIS landing in the past a stranded friend is in (each crew's past is its own world today).
