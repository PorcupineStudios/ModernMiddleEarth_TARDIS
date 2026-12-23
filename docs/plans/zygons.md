# Zygons (2026-12-22)

Shape-shifters who take people and live their lives. The point of the race is **not knowing**: a colonist you talk
to may be a Zygon, and the real one is alive in a pod somewhere. Every system below either hides them, gives them
away, or lets the player do the same thing back.

Code: `tardis/.../tardisrb/creature/zygon`. Tuning: `data/<ns>/tardis/zygon/{caste,rules}/*.json` (live with
`/reload`). Language: `assets/tardis_rb_zygon/lang`. Art: `tardis/tools/zygons.py`. How it works in detail:
`tardis/docs/zygons.md`.

## What the show gives us, and what it becomes
| In the show | In the game |
|---|---|
| Body prints: the original must be kept alive, in a pod, and the print renewed every couple of hours | A Zygon in someone's form must go back to the pod before the print runs out. Follow it home and you find the pod |
| The copy is perfect to look at, not to talk to | Tells: it makes excuses instead of trading, animals growl and back away, it shies from fire, a stale print flickers |
| A sting in the palm that stuns, maims or kills | The sting stuns (that is how they take people); later stings poison |
| Hands that fire electricity and leave a ball of hair | Warriors and commanders charge up and discharge; what dies that way leaves a hair ball |
| Fear of fire | They keep away from fire and from anyone holding it, and burn worse |
| Hatchlings are pale, mute and fast; warrior engineers the top rank | Castes as data: hatchling, Zygon, warrior engineer, commander. Hatchlings grow up |
| Organic technology, a ship under Loch Ness | A living ship buried in the bed of lakes, rivers and seas: pods, a vat, a commander |
| They live on the Skarasen's milk; poisoning the supply kills them | They drink at the ship's vat to heal. Poison the vat and all who drink suffer |
| The Skarasen: a huge armoured cyborg that homes on a trilanic activator | A lake monster, calm until something carries the signal. The commander marks you; you can mark others |
| The Osgood boxes: two boxes, two buttons each, nobody knows which does what | Two boxes with unlabelled outcomes, and the third choice: close both, make peace |

## The parts
1. **Zygons and castes.** Sting, discharge, fear of fire, growing up.
2. **Infiltration.** Sting a lone victim, carry it home, seal it in a pod, take its form, go and live where it lived,
   come back to renew. Interrupt it at any step: a Zygon that is hit drops what it carries. Breaking a pod frees who is
   in it and strips the form from whoever wears it, wherever they are. Rescued colonists walk home and remember it; a ship's
   sleeper has nowhere to go and asks to join the rescuer's colony.
3. **The player's side.** The body-print receptor takes a print from somebody stunned or in a pod and wears it by the
   same rules: the original must stay alive in a pod and the print runs down. The scanner shows the true body of
   disguised Zygons to whoever holds it.
4. **The Osgood boxes.** Blue: one button unmasks every Zygon, the other makes their forms permanent. Red: one button
   kills every Zygon, the other blows up. Which is which is decided when the box is placed and never shown. Closing both
   boxes beside a commander makes a treaty: Zygons stop attacking, except for a splinter group, and commanders trade.
   Attack a Zygon under the treaty and it ends for you alone.
5. **The Skarasen.** Milk, the signal, the fight.
6. **The ship.**

## Choices made (easy to change)
- Who can be taken is a tag (`#tardis_rb:zygon_specimens`): Ring Realms' colonists and LOTR's NPCs. Villagers
  aren't relevant to the pack (2026-12-23): they only stand in (`#tardis_rb:zygon_stand_ins`) where no mod has people.
- A colony doesn't know that one of its own was replaced. The clues: they do no work, their housemates and workmates
  say odd things, they put you off when talked to, animals growl. Once the impostor is unmasked or dies, the colonist
  is shown as missing, and their job goes to someone else until they are found.
- Players are stung and hunted but never sealed in a pod.
- The bang from the red box follows `mobGriefing` and its size is data.
- The disguise itself (copying a look) is the shared `api/disguise`, built with the Teselecta.

## Later
- **Zygons as colonists** (decided 2026-12-22). They come through the
  treaty: settlers who live openly or in a borrowed form, need Skarasen milk (the vat) instead of ordinary food, and
  may hide splinter Zygons among them. Built on the shared colony hook the Ood branch adds, not on one of our own.
- A cell that works its way up to a colony's leader.
- Shape-shifting duels between Zygon warlords.
- Zygons recorded and rewound by time travel (the treaty's state is not a time layer yet).
