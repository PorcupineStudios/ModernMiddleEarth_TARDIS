# Weeping Angels (2026-12-22)

The Weeping Angels as a creature with its own rules, built on the mod's time travel. Code `tardis`
`creature/angel`, numbers `data/tardis_rb/tardis/angel/settings.json` (`/reload`), notes for whoever changes it
`tardis/docs/weeping-angels.md`.

## What makes them play differently
You can't fight one by hitting it. You fight it with where you look, who watches your back, and where
the angels themselves are looking. Losing doesn't kill you: it strands you in the past, which is a real place here.

## Mechanics
1. **Quantum lock.** Seen by anyone, an angel is stone: it can't move, and nothing breaks it, then or ever. Only line
   of sight counts: it is in a player's real field of view (the client sends it) with a clear line to some part of it.
   Players never blink, and darkness hides nothing. Unseen, it is fast. Several players watching in turns can hold an
   angel for ever.
2. **They cover their own eyes.** An angel seen by another angel is stone too. They hide their faces near each other
   and uncover them only to take someone, so prey that slips out from between two angels leaves both locked for good.
3. **The touch.** A caught player is thrown into the past (a real past world made from the block recorder), days
   before. Ways home: a Time Watch with fuel; dying; or the slow path, sleeping night after night until the present
   comes round. Things built in the past are still there in the present, so the stranded can leave their friends
   messages. Where there is no past to go to (inside a TARDIS, in the vortex, a world too young), it breaks necks.
4. **Hunger.** Angels live on time energy: the days a victim never lived, charged cells people carry, a TARDIS's artron
   and rift energy. A starved angel is an eroded lump, slow and weak; a fed one is whole, fast and throws people
   further back.
5. **Escaping and beating one.** No weapon, tool or explosion does anything to an angel, and nothing a player carries
   beats one on the spot. Caught unprepared, the answer is to get away:
   - *Lose it.* It has to see its prey. Out of its sight, it goes to where it last saw them; if they aren't in sight from
     there within five seconds, it has lost them, and after a minute it stands still again. So: watch it, back away to a
     corner or a door, and be somewhere else by the time it gets there.
   - *Face two at each other.* Step out from between them and they hold each other.
   - *Starve it*, with planning. Awake with nothing to eat, or held by another angel, it runs dry in about 20 days from
     full, and is a plain statue again.
6. **Statues.** Built like a golem: two stone blocks upright, one either side of the upper one, a carved face on top
   (cut from smooth stone or chiseled stone bricks). That makes a statue, which is only blocks and does nothing. It becomes
   an angel once it holds enough time energy and nobody sees it:
   - a fully fed angel near it gives it some of its own;
   - quantum dust, or charged half-life cells, used on it by hand;
   - a TARDIS parked beside it, which it soaks slowly.
   A comparator reads how near it is to waking. An empty hand changes its pose. It looks exactly like an angel, and ruined
   gardens hold both kinds. The Timey-Wimey Detector goes ding near the real ones, faster the closer they are.
7. **Drawn to time.** Carrying charged cells or parking a TARDIS brings a hungry angel after you at night.
8. **Stolen light and voices.** Unseen angels near prey put out lamps, candles and campfires and knock down torches, for
   the fright of it. One that has killed someone speaks with their name to lure others.
9. **Images.** Whatever holds the image of an angel becomes an angel. A sketchbook held up to one makes a drawing. While
   nobody sees it the figure lowers its hands, reaches out and climbs out of the page, in a frame, a pack or a chest.
   Tear it up or burn it in time. A drawing of a statue never changes, which tells the two apart; a drawing hung where
   someone will look away is a trap.
10. **The Maze of the Dead.** Catacombs under a broken stair in the grass. Every statue in them is an angel, left to starve:
   slow and weak, until it has fed on you. Dead ends always hold one, and a ring of them stands round the chests in the
   middle. No other monster lives there.

Status: all of it is built (`creature/angel`). What is tested and how: `tardis/docs/weeping-angels.md`.

Taken out on 2026-12-22 as not fitting: drying eyes, blinking and winking, the need for light, the angel in your eye, the
mirror. Later the same day: breaking one with a pickaxe or a blast, a Time Siphon that drained one, and wearing one down
by baiting it. Don't bring them back.

## Later
- Photographs instead of drawings: a camera whose pictures of an angel come alive the same way.
- Winter Quay (a hotel that feeds on the same people for ever).
- Two-headed Aplan statues, cherubs that put lights out and giggle.
- Rescue: a TARDIS landing in the past a stranded friend is in (each crew's past is its own world today).
