# The Teselecta (2026-12-22)

Asked for: the Teselecta, "including player pilot-able ones", with in-depth mechanics.

In the show it is Justice Department Vehicle 6018: a person-sized robot whose skin is thousands of tiles that turn
over to copy anyone, crewed by hundreds of miniaturised officers, with robot antibodies that destroy anyone aboard
without a wristband. It finds criminals near the end of their lives and "gives them hell".

## In one line
A person-sized ship. Outside it is a creature that can look like any other; inside it is a real place, with a bridge
that looks out through its eyes. You meet one as a hunter, get shrunk into one as a prisoner, and can end up flying one.

## The machine (`creature/teselecta/Teselecta`)
- **Shape**: any creature or player it has scanned (`api/disguise`), up to a size limit. The change is drawn tile by
  tile, from the feet up (`client/TileFlip`), on any mob's model. Damaged, its tiles misfire and show the metal.
- **Tells**, for a careful player: it never makes its shape's idle sounds unless told to, and now and then a few tiles
  turn over.
- **Power**: shape changes, the beam and the miniaturiser use it. Daylight while standing still, fuel (data table) and
  the reactor aboard fill it. Empty: the disguise drops and it can hardly walk.
- **Hull**: at nothing it doesn't die, it shuts down. Repair it and feed it and it starts again, for whoever did so.
  Hit further while shut down it comes apart into tiles.

## Piloting
Nobody becomes the machine: it is worked from its bridge, one person a station, looking out through its eyes. Using it
from outside beams you aboard. It opens, trades and hits like a player; mobs believe the shape, and nothing hurts those
inside until the hull is gone. The keys below are the systems panel's.

| Key | |
|---|---|
| R | scan what you look at: its record on the visor, its shape into memory; shows disguises for what they are |
| V | turn into the last scan, and back |
| X | the wardrobe: every remembered shape |
| B (hold) | give them hell: the beam, from the mouth |
| N | miniaturise: shrink the target and bring it aboard, to the antibodies |
| H | speak in the shape's voice |
| Shift | leave the controls |

Left alone it stands, follows its owner or wanders in its shape (autopilot, in the wardrobe).

## From empty to crewed
A new ship has nobody aboard, and getting in only takes you to its receiving bay. How it is flown depends on who is
there to fly it:
1. **Alone** (`PanelBlock`, `Stations`): five panels stand under the windows, and you can be at one. Take hold of its
   levers and your keys work that part of it, and nothing else:
   - **Neck**: cranks it left, right, up and down. It decides what the hands reach.
   - **Left hand**: the left mouse button. Strikes, breaks.
   - **Legs**: walk, turn, jump. The lever locks forward, so that one person can set it walking and run to the neck.
   - **Right hand**: the right mouse button. Uses what it looks at, with what you gave it to hold.
   - **Systems**: scan, shapes, beam, miniaturiser, voice; hull and power.
   The keys on each panel's front do one small thing a press (a step, square the feet up to the eyes, gather to the bay).
2. **With friends**: a station each. The thing it looks at is drawn round in the windows for everyone who aims.
3. **With a crew**: from the captain's chair you tell one station at a time what to do (mouse wheel or 1 to 5), and the
   officer there does it. A player at a station is their own master: talk to them.

In creative mode the chair's orders are carried out without a crew, still one station at a time.

## The beam (`TractorBeam`, `client/BeamView`)
Everyone who goes in or out rides it: lifted off their feet, shrunk, and drawn along a spiral of light into the
machine's eye. Others see them dwindle; their own view turns to the eye, which grows until tiles close over it and open
on the bay. Nobody can be hurt on it or get off, and a machine that dies half way lets go of them, full size.

## Inside (`Fleet`, dimension `tardis_rb:teselecta`)
One plot per machine, built from a structure (`tools/teselecta.py`): the receiving bay where people arrive and leave,
security, the reactor, records, the wardrobe and the bridge, whose two windows are its eyes (`EyeWindows`: portals that
follow the head, scaled so the world outside is giant and tipped down a little so that you see land from the floor).
- **Wristbands** are the whole of its security. Without one the antibodies warn you, then kill you, and the receiver
  won't let you out. Officers carry one: earn it, lift it from behind while sneaking, or take it.
- **The crew work their posts**: each officer has one, walks to it, faces its desk and works, and takes a break now and
  then. Their work counts for the ship: the engineer makes power and mends the hull, the gunner and tailor save
  power on the beam and shape changes, the archivist halves the time a scan takes, the guard keeps one more antibody. An officer lost is that work lost.
  Any desk shows how the ship is and who mans what.
- **Quiet ways to beat a crew**: an officer at a desk has their back to you, so that is when a wristband can be lifted,
  unless another officer sees it and raises the alarm. With the engineer away from the reactor, sneak and use it bare
  handed to let out a quarter of the power; at nothing the ship shuts down and everyone aboard is put out beside it.
- **A crew of your own** is your colony's people (Ring Realms' colonists, through the api's `People`): hold a wristband
  out to one of yours, aboard or within 24 blocks of the ship, and they are beamed up to the first free post. Their
  colony knows where they are and they do no work there meanwhile. A colonist good at a post's skill does it better
  (hauling at the legs, machining at the reactor). Use them to move them to the next post; sneaking, to send them home,
  with the band back. One who dies aboard is dead at home. Other leaders' people won't serve you.
- **Captives**: a colonist miniaturised against their will waits in the bay, and the antibodies don't know them. The
  ship's captain can let them out (sneak and use them) or, if they are their own people, give them a post.
- **Taking a ship**: aboard with a wristband and no officer left, the security post makes you its captain.

## Justice (`Justice`, `JusticeRecords`)
Everyone has a standing: crimes (data: `tardis/teselecta/crime/*.json`) raise it, bringing war criminals to justice
lowers it, time brings it back to nothing.
- **Wanted**: a Teselecta comes, shaped like something local, and watches from a distance. Then it walks up, turns into
  *you*, and carries out the sentence: the beam, or the inside of the ship. Dying of it settles the record. Beating it
  leaves you a broken Teselecta to repair.
- **Patrol**: it also comes for war criminals (entity tag) near you.
- **Commended**: a very good standing brings one that introduces itself and takes you aboard; its captain hands over a
  commission, a Teselecta of your own.

## Getting one
Earn the commission, salvage a beaten one, seize one from inside, or `/teselecta spawn`. Creative needs no power and no
wristband.

## Data
`data/tardis_rb/tardis/teselecta/tuning.json` (every number, fuel and repair tables), `crime/*.json`, entity tags
`war_criminals`, `not_miniaturised`, `civilians` (whose murder is a crime), `teselecta_recruits` (creatures a pack lets you
hire besides colonists; empty). All reload with `/reload`.

## Not in this slice
Copying vehicles (the show's motorbike), other TARDIS mod races' own crimes.
