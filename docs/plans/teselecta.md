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
Get in (use it) or take the helm on its bridge. You see through its eyes, in a visor, and it walks, jumps, swims,
opens, trades and hits as you do. Mobs believe the shape. Nothing hurts the pilot until the hull is gone.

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

## Inside (`Fleet`, dimension `tardis_rb:teselecta`)
One plot per machine, built from a structure (`tools/teselecta.py`): the receiving bay where people arrive and leave,
security, the reactor, records, the wardrobe and the bridge, whose two windows are its eyes (`EyeWindows`: portals that
follow the head, scaled so the world outside is giant).
- **Wristbands** are the whole of its security. Without one the antibodies warn you, then kill you, and the receiver
  won't let you out. Officers carry one: earn it, lift it from behind while sneaking, or take it.
- **The crew work their posts**: each officer has one, walks to it, faces its desk and works, and takes a break now and
  then. Their work counts for the ship: the engineer makes power and mends the hull, the gunner and tailor save
  power on the beam and shape changes, the archivist halves the time a scan takes, the guard keeps one more antibody. An officer lost is that work lost.
  Any desk shows how the ship is and who mans what.
- **Quiet ways to beat a crew**: an officer at a desk has their back to you, so that is when a wristband can be lifted,
  unless another officer sees it and raises the alarm. With the engineer away from the reactor, sneak and use it bare
  handed to let out a quarter of the power; at nothing the ship shuts down and everyone aboard is put out beside it.
- **A crew of your own**: aboard your own ship, use a wristband on a villager or wandering trader to hire them into the
  first free post. They keep their looks and name. Use them to move them on to the next post; sneaking, to let them go,
  as they were and with the band back. Antibodies leave someone you could hire alone while you are beside them.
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
`war_criminals`, `not_miniaturised`, `teselecta_recruits` (who can be hired). All reload with `/reload`.

## Not in this slice
Copying vehicles (the show's motorbike), other TARDIS mod races' own crimes.
