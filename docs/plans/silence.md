# The Silence (2026-12-22)

The memory-proof Silents: creatures you forget the moment you look away. Slices 1 to 4 (all of "What is built") are in
`tardis/`, package `creature/silence`. Everything is ours: code, model, textures and sounds.

## The idea in one line
A Minecraft player can't really be made to forget, so the game takes the moment away: look at a Silent and you wake up
somewhere else near by, later and hungrier. You never get to see one; you only notice that you keep coming round where
you shouldn't be. Evidence you prepared beforehand tells you why, and a photograph in your hand lets you see them.

## The loop
1. **Something is off.** You were in the hall and now you stand at the furnace, it is an hour later and you are hungry.
   Doors stand open, candles are out, you drop your sword for no reason. No Silent is announced anywhere.
2. **Evidence.** A nano recorder, carried, tells you after the fact that you met them, how near they came and what they
   told you. A trap camera, left where you keep losing time, catches one.
3. **Remembering.** The photograph, held in either hand, keeps the memory: now you can see them. They notice, and stop
   being polite. Later an eye drive (needs a filter shard) does it with both hands free.
4. **The nest.** Break its perception filter core and the haunting round it ends.
5. **The broadcast.** Record a wounded one's own words, play them on a transmitter, and everyone in reach kills them on
   sight.
6. **Their leader.** Put that transmitter on the air *inside* a nest, and the Confessor comes to stop it.
7. **Their ship.** A lonely house calls to you. It has a floor more than you remember, and what is up there wants a
   pilot who longs to be elsewhere. Someone who has made a home near by is what stops it.

## What is built
| System | Rules | Code |
|---|---|---|
| Seeing | Server side: within `sight.range`, `sight.view_angle` of where you look, clear line (glass doesn't hide) | `Perception` |
| Lost time | Look at one for `wake.glimpse_ticks` with no way of remembering it, and everything goes dark for `wake.dark_ticks`. You come round `wake.min_distance` to `max_distance` blocks off, with `wake.lost` ticks gone: hunger (never below `food_floor`), and the world's clock if you are alone on the server (or `clock_for_all`). A calm one near by may plant its suggestion meanwhile (`whisper_chance`), an attacking one strikes you, never below `spare` of your health. Nothing can hurt you in the dark. The Silents you saw let you be and leave. Riding, you stay in the saddle. Not in reach of a broadcast, nor from the Confessor alone | `LostTime`, `client/Amnesia` |
| Where you come round | Only where you could have walked: a search over floors, stairs and ladders and through doors hands can open (block tag `silence/walks_through`). Of those places the likeliest: in front of something people stand at (block tag `silence/stops_at`), where you were a few minutes ago, on along your way, under a roof if you were under one, in the light (`wake.weights`), out of sight of every Silent and with no monster within `wake.apart`. You face what you stand at, or the way you would have come. Shut in with it, you come round facing away | `WakeSpots` |
| Trap camera | On a tripod, looks where you looked when you put it down. Load it with paper (`camera.film`). Whatever Silent comes within `camera.range` and `camera.angle` of its lens is photographed with a flash, seen or not, and goes. The picture hangs out of its front until taken; a comparator reads 15 | `block/TrapCamera*` |
| Photograph | In either hand: nothing forgotten, no time lost, no suggestion taken. In a pocket it does nothing. Silents that see you see them attack, and each discharge that hits you singes it (5, then it is gone) | `item/PhotographItem` |
| Forgetting by looking away | What is left when no time is lost (a broadcast, `wake.enabled` off): `sight.forget_ticks` after the last one leaves your view: its words vanish, a skip in sound and picture, the health bar shows the health you *remember* until something else hurts you, you are badly hurt, or 20 s pass | `Perception.forget`, `client/Amnesia` |
| Suggestions | Planted in the time you lose, within `whisper.range` (or, where no time is lost, by looking at it for `whisper.ticks`). Obeyed after a delay, with only a thought in grey. Files in `tardis/silence_suggestion/`, eight shipped: put that down, leave, go home, open doors, put out lights, no hand raised, sleep, work | `Suggestion`, `SuggestionAction`, `Suggestions` |
| Behaviour | Stands behind people when unseen, stops and stares when seen, puts out lights and opens doors, leaves after being stared at, vanishes unseen. Fights only when hurt, woken, or seen by someone who will remember | `SilentGoals` |
| Discharge | Draws lit blocks dark for a few seconds, then lightning that jumps on to others. One hard blow (`discharge.flinch`) breaks the charge. Keep your back turned long enough and it lets you go | `SilentGoals.Discharge`, `Pranks` |
| Other mobs | Forget too: they drop a Silent they can't see and can't set out after one | `Silence.targeted`, `SilentEntity` |
| Nano recorder | Records every encounter while carried, blinks when unheard. Playing it opens a screen that speaks each one out, the words as they come (sneak: from the first). Hearing a suggestion back frees you of it | `item/NanoRecorderItem`, `Playback`, `client/PlaybackScreen` |
| Eye drive | Nothing forgotten, no suggestion takes, wears only while in use. Silents that see you see them attack; their lightning goes through it into you. Mended with copper. With Curios installed it also fits an eye slot of its own, beside a helmet | `item/EyeDriveItem` |
| Transmitter | Needs a recorded order and redstone. In reach: mobs that can fight and aren't monsters attack Silents, more damage to them, "no hand raised" fails, none come | `Broadcasts`, `block/Transmitter*` |
| Haunting | No natural spawns. Each player has *attention* (0-100): grows with time played, faster near a nest and three times faster in the past; an encounter uses some up. More attention, more often and more of them, in the dark, out of view. New players get 48,000 ticks of grace | `Haunting` |
| Nest | Buried hall with a shaft and an old hatch above. Silents hang from its dome; sneak and they sleep. Its core refills it and draws attention within 128 blocks; breaking it wakes them all and ends that | `Nests`, `world/NestStructure`, `block/FilterCore*` |
| Confession | Sneak and hold out an empty hand to a calm one: (with a photograph in the other, or you lose the time) costs 3 levels, takes half your paradox instability | `Confession` |
| Stowaways | A Silent near a TARDIS with its doors open and nobody looking walks in and stays; the TARDIS keeps only how many (`aboard.max`). Now and then one steps out near a player and goes back into hiding. Each makes landings likelier to go astray (`aboard.tamper_chance`), sometimes towards a nest, with only "This isn't where you set the controls for. Is it?". Inside a TARDIS the haunting can only come through its doors | `Stowaways`, `SilentGoals.Board` |
| Meddling | With crew aboard and nobody looking at the console, a stowaway now and then turns a control (`aboard.meddle_chance`, `aboard.meddle_with`: coordinates, facing, landing, the handbrake; never the take-off lever) | `Stowaways.meddle` |
| Hiding places | Stowaways hide under one grating of the service ducts (`aboard.lair_ticks`, then another; not saved). Within `aboard.lair_hear` blocks a player hears breathing and sees dust stir over it. Lift a grating within `aboard.lair_find` of it and one is standing there; the rest move on. No duct, no hiding place: they only step out as before | `Stowaways.lair`, `listen`, `found` |
| Life signs | The monitor's ship side counts everyone aboard, stowaways too, and says nothing about it | `Stowaways.lifeSigns` |
| Clearing them out | Kill the ones that show themselves, or put a transmitter on the air aboard: every one comes out of hiding, one each 5 s | `Stowaways.tick` |
| Tally wall | A tally marker draws on walls too, up to 20 a block. Doesn't wash off. Whoever carries a marker adds one to the nearest (5 blocks) at each encounter. Comparators read it, observers see each new mark: an alarm for something nobody remembers | `block/TallyWallBlock` |
| The Order | People who serve them, remembering by their own eye drives. Two guard each nest. With enough attention, a squad of three comes for whoever carries a recording or a photograph. They take aim, then fire a weak bolt that slows; at 35% health you are searched instead of killed: recordings wiped, photographs taken, and they leave. An agent badly hurt near a Silent has its drive burnt out from afar, so good drives come from agents fought alone. A broadcast turns them on their masters | `OrderAgent`, `Order`, `item/SidearmItem` |
| Agents under cover | A Ring Realms colony (`cover.people` colonists or more) visited by somebody with enough attention gets one agent who looks like a newcomer of one of its peoples, with a name, and talks almost like a colonist, but opens no card and is on no list. While one is near, attention grows faster. Come within `cover.watch_range` with a recording or a photograph and it stops and stares for `cover.watch_ticks`; get out of its sight or it drops its cover and comes for you. A working eye drive shows who it is; a broadcast or a blow ends the disguise. Without Ring Realms there are none (villagers aren't used: Kayla, 2026-12-23) | `Order.plant`, `OrderAgent.keepWatch`, `client/OrderAgentRenderer`; the API's `Providers.town`, `stranger` |
| The Confessor | 180 health, once per nest, called by a broadcast within 24 blocks of the core. Its boss bar is only there while you look at it. Unseen for 1.5 s, it steps up behind you. Watched, it speaks for 2 s, and whoever still looks at the end drops what they hold and can hardly move (an eye drive protects). At two thirds and one third health it calls others | `Confessor` |
| The Confessor's eye drive | Its drop: never wears, no lightning finds it, and Silents don't mind you wearing it | `EyeDriveItem.unnoticed` |
| Their time ship | A small house standing alone in the Overworld, its upper floor a stranded ship. It calls passers-by within `ship.call_range`; leave the upper floor and you are told it was a house with one floor. Touch the controls and they hold and burn you for `ship.hold_ticks`, then throw you off and call Silents. If your bed or respawn point is within `ship.home_range` (or you are in creative mode) it shuts down instead. While one player is held, another who has a home near can touch the controls and free them. Live, the controls can't be broken | `block/ShipConsole*`, `world/HouseStructure` |
| Ship's rotor | What a stopped ship gives up: time energy (`ship.rotor_tier`, `ship.rotor_energy`) that time travel can spend | `Silence.SHIP_ROTOR` |
| Ring Realms | Data only, read if it is installed: the policy *The Quiet Hand* (little crime, few quarrels, nobody has a new idea, everyone feels something is missing), colonists born with the trait *Keeps count*, and what both say | `data/tardis_rb/ringrealms/` |
| `/silence` | `status`, `attention`, `haunt`, `agents`, `cover`, `confessor`, `aboard`, `wake` (lose some time now), `suggest`, `play`, `ship`, `free`; skips every requirement | `SilenceCommand` |

Numbers: `data/tardis_rb/tardis/silence/settings.json` (`SilenceTuning`; `/reload` applies them).

## Adding to it
- A suggestion: a file in `tardis/silence_suggestion/` and two lang keys. Action types: `drop_held`, `walk`,
  `open_doors`, `douse`, `ignore`, `effects`, `function` (runs a datapack function). A new kind:
  `SuggestionAction.register(id, codec)`.
- Another place to wear an eye drive: `EyeDriveItem.addPlace` (Curios does it in `compat/curios`; dev runs load Curios
  with `-Pcurios`).
- Another way to remember them: `Perception.rememberIf(predicate)`. Someone who forgets but isn't moved:
  `LostTime.unless(predicate)`. Another reason for a place to be likely: `WakeSpots.prefer(taste)`.
- Lights they can draw dark: block tag `tardis_rb:silence/lights`. Who obeys a broadcast: entity tags
  `tardis_rb:silence/obeys` and `silence/deaf`.
- Where nests are: biome tag `tardis_rb:has_silence_nest`, `worldgen/structure_set/silence_nest.json`. Houses: the same with
  `silence_house`.
- Where agents hide: whatever a mod answers `Providers.town` and `stranger` with (Ring Realms does); `cover.keys` is the
  saved data that makes a look. Try the two mods together with `-Pringrealms`.
- Art and sound: edit and run `tardis/tools/silence_art.py` (it writes the model's Java too) and
  `tools/silence_nest.py`, `tools/silence_house.py`. Lang and sounds are in their own asset namespace, `tardis_rb_silence`.

## Decisions
- **Coming round is computed, not stored** (2026-12-23): the place comes from a search at that moment (about 6 ms
  over a 50 x 50 hall). Only a rough trail of the last few minutes is kept, in memory.
- **No tally marks on skin** (2026-12-23: too much for the flavour). They were built and are gone; walls keep
  theirs.
- **What a player remembers is a small state**, not a log: two counts and the pending suggestions.
  Encounters in progress are never saved.
- **Nobody is killed by a lie.** The remembered health bar gives way below 35% health or at the next hurt, and
  sleepwalking always sneaks, so it can't walk you off a ledge. Both screen effects can be turned off
  (Mods > Config, client file).
- **The discharge is heard by everyone**; all their other sounds only by those who see them.
- **Stowaways are a number on the TARDIS record**, not hidden entities: one is made when it shows itself.
- **The nest's hatch needs open, fairly level ground** (`max_slope` in the structure file, at or above sea level): the
  first one found in a real world had opened at the bottom of a sinkhole.
- **The Order robs, it doesn't kill**: the threat to a player who has learnt something is losing what they know.
- They never go for the player's things: a dropped item lies at your feet, lights drawn dark come back.

## Next
- Ring Realms: the Quiet Hand turning up by itself in a colony with a nest near, tally marks on its walls.
- The ship's rotor as a part in the TARDIS repair tree (today it is only time energy).
- The colony itself: an agent under cover who does harm there (rules, quarrels), and a policy to look for them.
- History: ask the recorder who opened that door.
