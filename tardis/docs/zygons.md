# Zygons (`creature/zygon`)

Read when touching Zygons, body prints, pods, the Osgood boxes, the Skarasen or the Zygon ship. Why it is like this:
`docs/plans/zygons.md`. Everything registers in `Zygons`; the look-alike part is the shared `api/disguise`.

| What | Where |
|---|---|
| Castes (health, sting, discharge, fear of fire, what they grow into) | data `tardis/zygon/caste/*.json` (`ZygonCaste`); texture `textures/entity/zygon/<caste>.png`; name lang `zygon.<ns>.<caste>` |
| Every other number, and the commander's trades | data `tardis/zygon/rules/default.json` (`ZygonRules`) |
| The creature, its form and tells | `Zygon`; what it does: `ZygonGoals` |
| Server-wide state: who is in which pod, treaty, what the boxes did | `ZygonWorld` (saved data `tardis_rb_zygons`) |
| Copies of people | `BodyPrint`; worn by players through `PrintReceptorItem` and `ZygonEvents` |
| Pods | `SpecimenPodBlock`, `SpecimenPodBlockEntity`, client `PodRenderer` |
| Art (models, textures, block models, items) | `tools/zygons.py`; models are JSON read by `client/BoxModels` |
| Language and sounds | their own namespace, `assets/tardis_rb_zygon` (sounds are vanilla's, pitched) |
| Tests | `ZygonTests`; with Ring Realms (`-PwithRingRealms`, as CI runs them) `ZygonColonistTests` |

Tags: `zygon_specimens` (who is taken), `zygon_stand_ins` (taken only where no mod has people), `senses_zygons` (animals that react), `zygons_fear` (held fire),
`poisons_zygon_vat`; biomes `has_zygon_ship`, `spawns_zygons`.

Commands (operators): `/zygon spawn <caste>`, `/zygon replace <who>`, `/zygon ship`, `/zygon status`,
`/zygon treaty`, `/zygon unmask`, `/zygon reset`.

## How taking somebody goes
`Abduct` (nearest specimen in reach, stops while a player can see) -> sting, victim rides the Zygon -> `CarryHome` ->
empty pod near home, or it grows one -> `SpecimenPodBlockEntity.seal` keeps the victim's whole saved self (of a colonist
only who they are) and lists it in `ZygonWorld` -> `SpecimenPodBlockEntity.print`, `Zygon.wear` -> `KeepPost` round where the victim was -> `RenewPrint` when the print
runs low. A hit at any step unmasks it and drops the victim.

A print's freshness is worked out from the clock (never counted down) and is 0 the moment its original is off the pod
list, so a form drops wherever its wearer is, with the pod's chunk loaded or not. The boxes store the time they were
pressed; a Zygon that loads later compares it with when it arrived or took its form.

## Colonists as victims
A colonist's life is their colony's data, not their body (`api/docs/people.md`): prints, pods and `ZygonWorld` go by
`People.idOf`, never `getUUID`. Sealing one holds them (`People.hold`): in secret when a Zygon takes their place, openly
when a player seals them. Unmasking or losing the impostor tells the colony (`Zygon.exposed`), opening the pod gives
them back. `ZygonWorld.inPod` is registered as a holder, so a lost pod can't cost a colonist. A ship's sleepers are
made-up strangers, rolled after the pod is in the world (`awaitStranger`) because world generation can't ask Ring Realms.

## Pitfalls
- Goals are asked only on ticks where age + id is even: test with `Zygon.every(n)`, never `tickCount % n`.
- A mob carrying a mob is driven by it in vanilla (its MOVE goals switch off): `getControllingPassenger` returns null.
- World generation runs off the server thread, so a pod it fills joins the list in `onLoad`, not when filled.
- The membrane has no collision, but `forceSolidOn` makes fluids treat it as a wall.
- The ship writes only its own chunk and those beside it (`inReach`); it centres itself in its chunk for that.
- On the server a disguised Zygon's `getName` is still "Zygon": show `Disguises.shownName` to players.
- Tests that press a box change the whole server: a batch each, and `ZygonWorld.reset()` after.

## Zygons as colonists
`data/tardis_rb/ringrealms/race/zygon.json` has weight 0: none arrive until colonists are turned on. The hook that lets the
treaty decide who comes is the Ood branch's `ColonistRaceProvider`; add the registration once it is in main.
