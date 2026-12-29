# TARDIS power: sources, routing, damage and engines

The TARDIS runs on Artron. The player gathers it from Weeping Angels first, then from rifts, and late in the game from a
dying black hole that recharges itself. Power is shared between systems the player builds, and each kind of damage asks
for a different response.

Status: design from a voice call on 2026-12-26. Nothing here is built. Work starts with the standard TARDIS.
**Decided** is what the owner said. **Suggested** came from Claude and isn't agreed. All numbers are examples.

## Where power comes from

| Stage | Source | What the player does | The catch |
|---|---|---|---|
| Early | Weeping Angel farm | Feeds an angel, drains it into a battery | The angel must take someone first |
| Middle | Rifts | Finds one, drains it into the same batteries | Small rifts run out; permanent ones sit in unstable areas |
| Middle, on Roshar | Oathgates | Spends Stormlight there with the TARDIS beside it or going through | You live at the gate or travel to it |
| Late | Dying black hole | Uses it as a battery that recharges itself | Not designed yet |

Recharging should not be easy early on.

### How the need grows
Raised by the owner on 2026-12-29. The collectors are a "maybe", not settled:
- One Weeping Angel is enough at first. The player keeps adding more as the ship needs more.
- In time angels aren't enough, and the player has to go to rifts.
- At first only the TARDIS itself can collect from a rift.
- Later, maybe, the player builds multiblock collectors outside the TARDIS. They gather rift energy while it is away.
- Refining would add to the need (liked, not designed here): the more it is refined, the more efficient it is, and the more raw Artron is lost.

### Weeping Angel farms
Decided:
- An angel is fairly easy to "kill", which means draining it into a statue. A drained statue is closer to a block entity
  than a living thing.
- A drained statue never recovers by itself. Other angels can bring it back, or it can be fed time energy.
- Farms can be automated: read how much energy the angel holds, and drain it only after it has sent a mob away.
- Victims are worth different amounts. A colonist gives far more than a pig.
- A colonist who is touched may be gone for ever, or may come back to the colony dramatically aged.
- Now and then a gravestone shows a death date earlier than the birth date.

### Rifts
Decided:
- Rifts can't be seen without a way to view or open them. The player locates one, then drains it into batteries.
- Angel energy and rift energy are both simply Artron, in the same batteries, which then feed the ship.
- Small rifts are used up. Larger permanent rifts are not, and sit in generally unstable areas.
- A rift is a reason to choose where to live.
- Every dimension always has some rifts, so nobody gets stuck. Some worlds are littered with them, others have few.

### Roshar
Decided:
- The rifts between Roshar and Shadesmar count as rifts for the TARDIS.
- An Oathgate turns Stormlight into Artron. It works before the player can build a converter of their own.
- That conversion is **efficient** on purpose. The price is being there, as with a rift.
- Where rifts are few, converting the local energy is how you refuel.

Leaning towards: those crossings give a little Artron, and perhaps a little Stormlight.

What the books say, for fitting this in:
- Honor's Perpendicularity [refills the Stormlight of everyone nearby](https://reactormag.com/oathbringer-reread-chapter-one-hundred-nineteen/)
  and closes within minutes. Nothing found says [Cultivation's pool](https://coppermind.net/wiki/Cultivation%27s_Perpendicularity)
  gives Stormlight.
- [Oathgates](https://coppermind.net/wiki/Oathgates) use Stormlight, and the wiki doesn't mention them producing any. Working one takes a
  living Shardblade or an Honorblade. Turning Stormlight into Artron is our invention.

Suggested: Cultivation's pool as a permanent rift with a little Artron and no Stormlight; Honor's as a short, strong surge
of both.

### Not the first power source
- **Lightning**: turned down, too unreliable.
- **XP**: interesting, but perhaps not TARDIS enough.
- **Zeiton-7**: closer to transmission oil than fuel. Suggested: it is upkeep, and running low makes the transmission slip.

### Suggested extra sources
Small anomalies that fade, relics that slowly give off Artron, and paradoxes as a dangerous late source. Recapturing Artron
from the ship's own wake was also suggested, but it only saves power and doesn't gain any.

Suggested story: the dead TARDIS has lost its link to the Eye of Harmony, so the player scavenges until the link is repaired.

## Routing power
Decided: a mix of Star Trek's sliders and FTL's bars.
- A system's numbers scale smoothly with the power it gets.
- Notches along the way are thresholds. Reaching one unlocks an ability of that system.

Life support and gravity stay separate from the flight systems' limited power (decided earlier).

Example, the position fix: about one a jump, then any number for power each time, then always on while powered.

Suggested: dropping below a notch in flight loses that ability until the power is back.

## Damage

| Kind | What it does | How the player knows | Status |
|---|---|---|---|
| Leak | Negative power: at -2, 4 power gives 2 | Suggested: a hissing, sparking conduit and a low gauge | One of these two, or both: open |
| Break | Lowers the most power the system can take | Suggested: a part goes dark and cold | One of these two, or both: open |
| Ion | Offline for some seconds | Openly: the panel shows the countdown | Liked |
| Malfunction | Partly works, with added randomness | Only by using it; asking twice gives two different answers | Liked |
| Crosstalk | Powering one system disturbs another | Suggested: its lights pulse in time | Suggested |
| Latency | Responds late | Suggested: the ship lags the controls | Suggested |
| Strain | Wears down while run hot, then becomes another kind | Not discussed | Suggested |

With a leak, the player either abandons the system or pours power in. "Leak" and "break" are working names.

Liked: the ship itself shows the fault. The player finds it by sight and sound and repairs it there, instead of
pressing a button on a screen.

## Building the engine and systems
Decided:
- The player builds the engine from scratch.
- Systems are multiblocks that work by what connects to what, not by a fixed pattern. From the Depths is the model.
- The game is efficiency and how tightly it packs, against which parts must be exposed. Exposed parts break most.
- Systems need rooms, sometimes shared. A new TARDIS doesn't have those rooms, so it can't hold those systems.
- The TARDIS may break the full-block rule: several controls or wires in one block, as long as each is clearly visible.

Suggested parts, as a starting point: a chamber that holds the charge, conduits, a regulator, a heat sink, and the
Zeiton transmission between the engine and the flight systems. A found Artron cell could start the first engine.

How the parts connect is the next thing to design.

## Themes
Decided:
- Standard, Create, Roshar and Middle-earth differ in how their machines work, not only in looks. Each may have devices
  the others can't build.
- Each has its own fuel. Mixing themes early means keeping several supplies going at once.
- Adapters join themes. They are blocks in the world, and hard to use.
- Middle-earth's power should feel more magical and less like Create. It waits until later; song, the light of the Trees
  and an elven forge were offered and didn't land.

Suggested: every theme fills the same roles (source, conduit, regulator, heat, user) with its own physics, and adapters lose
energy, take up room or run hot.

## Where this differs from what exists

| Now | This design |
|---|---|
| Three energies: kinetic flies the ship, flying **makes** Artron, rift energy pays for the top tiers (`tardis-energy.md`, partly built) | Artron flies the ship, and rifts give Artron |
| Create's rotation powers every TARDIS | Rotation belongs to the Create engine |
| Rifts are a visible seam of light, rare, and drained by the ship parked beside them (planned; only the settings exist) | Hidden until viewed or opened, some in every world, drained into batteries |
| Nothing a player carries beats an angel; one starves in about 20 days (pull request 282) | An angel is fairly easy to drain |
| A parked TARDIS feeds the statues beside it and wakes them (pull request 282) | The TARDIS is fed from angels, so it must not refill a farm by accident |
| The position fix's three stages are upgrades (pull request 300) | They could be power notches instead |

Suggested reading for angels: meeting one unprepared stays as it is, where you escape and can't win. Draining needs a built
machine and an angel already held in place, such as by another angel's gaze.

For whoever builds it: `tardis` can't depend on `ringrealms` or `stormlight_archive`. Aged colonists and Oathgates need hooks in `api`.
Oathgates exist only as platforms in the cities so far, and don't carry anyone.

## Open questions
1. Does Artron also pay for repairs and rooms, or do kinetic and rift energy keep a job?
2. Leak, break, or both?
3. How is an angel drained, and does it have to be held first?
4. Are the position fix's stages upgrades, power notches, or notches that upgrades unlock?
5. Is a badly laid-out engine only inefficient, or dangerous?
6. Who can work an Oathgate: only a Radiant or Honorblade bearer, as in the books, or anyone with Stormlight?
7. How does the player view or open a rift?
8. Do collectors work on small rifts, which run out, or only on permanent ones? How does their Artron reach the ship?
