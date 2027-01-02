# TARDIS engine: different ways to make power, and sub-systems to mix

There are five completely different ways to make power, and every other sub-system has several methods that fit any of them. In simulation every way of making power is best at something, and odd mixes can be good too.

Status: design and simulation, 2026-12-29. Nothing is built or played. Every number is invented, so only comparisons count.

Continues `tardis-engine-loop.md` and `tardis-engine-startup.md`, whose engines all burn fuel in a chamber.
Readable copy: the "Engine families" tab of https://claude.ai/artifact/Xtq3avkMUQH4AF4rUo8R9u (change both).

## What the owner asked for (2026-12-29)
- "Everything affects everything else": each fuel and part, optional or not, has its own needs and outputs, and variations of a part behave completely differently.
- Engines can differ slightly, like a V8 and a V6, or completely, like electric and gas engines.
- Sub-systems (fuel storage, energy production, cooling, damage detection and others) can be mixed freely, each with several methods that can be understood. "Customization is everything."

The parts, names, rules and numbers below are suggestions.

## The idea
Every part takes some things in and gives some things out: **fuel, heat, spin, charge, shaking and stray charge**. What one part gives off, its neighbours have to live with. There is no "electric engine" block. An engine is electric because its power comes from plates, and nothing stops a player from adding a chamber next to them.

- **As different as a V8 and a V6**: the same way of making power, with another kind of chamber, plate, core, wheel or ring.
- **As different as electric and gas**: another way of making power.

## Five ways to make power

| | Needs | Gives | Trouble | Like in real life |
|---|---|---|---|---|
| **Chamber** | Fuel, warmth, cooling | Lots of spin, at once | Loud, hot, shakes | A petrol engine |
| **Plates** | Clean fuel, a steady cool temperature | Charge, almost silently | Slow to come up, thick fuel chokes them | [Fuel cells](https://www.energy.gov/sites/prod/files/2015/11/f27/fcto_fuel_cells_fact_sheet.pdf): up to 60% efficient, fewer moving parts, several kinds dislike dirty fuel |
| **Ember** | A core of decaying ore, a turbine | Steady heat, no fuel tank | Can't be switched off, so it can't hide | [Decay generators](https://en.wikipedia.org/wiki/Radiothermal), whose heat can't be shut off |
| **Vortex wheel** | Speed, and vortex running past | Spin for no fuel | Weak when slow or in still places, sticks out where it gets hit | [Ramjets](https://en.wikipedia.org/wiki/Ramjet), which give no thrust standing still and need something to start them |
| **Ring** | Charge from a little fuel, cold, calm | Lots of power once it hums, and one big burst | Takes minutes to build up, a jolt sets it back | [Superconducting coils](https://en.wikipedia.org/wiki/SMES): almost no loss, but always cooled |

Each has three kinds. For the chamber, `tardis-engine-chamber.md` replaces them with an engine you build and tune yourself:

| | Kinds |
|---|---|
| Chamber | **Pot** burns anything. **Sealed** is strong and hot, and wants clean fuel. **Twin** is smooth and small |
| Plates | **Thin** are strong and fussy. **Thick** take dirty fuel and give less. **Hot** ones only work next to something hot, so they live off another engine's heat |
| Core | **Steady**. **Quick** is much hotter and used up sooner. **Slow** is weak and lasts |
| Wheel | **Narrow** is for speed. **Broad** turns even when you stand still, but gets hit more. **Caged** is safer and weaker |
| Ring | **Even**. **Wide** holds a bigger burst and fills slowly. **Tight** fills fast and leaks stray charge |

## Sub-systems to mix

| Sub-system | Methods |
|---|---|
| **Fuel** | **Plain** suits anything. **Bright** is strong, but knocks in a hot chamber, upsets plates, and fills a ring fast. **Thick** lasts, but chokes plates and slips in a screw pump. **Cool** is weak, runs cold, and suits thin plates |
| **Fuel storage** | **Raised tank** does half the pump's work, but slops when shaken. **Pressure tank** needs no pump and pushes anything, but holds less and bursts when hit. **Bladder** feeds smoothly, but melts near heat. **Frozen** holds the most and soaks up heat, but something warm must melt it |
| **Moving it** | **Piston** pushes thick fuel, but knocks. **Screw** is smooth, but slips on thick fuel. **Wick** needs no power, but carries little |
| **Cooling** | **Blades** always work. **Wax** soaks up bursts and is best for keeping cold things cold. **Glow panels** do nothing until they are very hot, then a lot. **Spray** is the strongest, but throws coolant overboard and hisses |
| **Pipes** | **Metal** shares heat with its neighbours, wanted or not. **Clay** keeps heat in, but cracks when shaken. **Rubber** soaks up shaking, but melts early |
| **Finding damage** | **Looking** finds everything, late. **Gauges** find leaks in the chamber, pipes and tank. **Heat strips** find what runs hot. **Hum wire** finds broken circuits, but stray charge blinds it. **Listening** finds moving parts, but shaking deafens it |

Two ways of finding damage can be used together. A method's weakness is often another part's side effect: listening suits quiet plates and is wasted beside a big chamber.

## What the simulation found
These seven rounds came before thrust and turning were split off (`tardis-moving.md`). Breed engines for ten jobs, look for what is useless or always best, change the rules, repeat. Then again from another random start.

| Job | Best, first run | Best, second run |
|---|---|---|
| Fast | Ember with chamber | Chamber with ember |
| Little fuel | Wheel | Wheel |
| Calm, few repairs on a long trip | Ember | Ember |
| Rough places | Chamber with ember | Ember |
| Smallest | Chamber | Plates |
| Burst | Wheel with ring | Ring |
| Quiet | Plates | Plates |
| Winding routes | Chamber | Chamber |
| Quick from cold | Ember | Ember |
| Go silent, then wake up | Chamber with ember | Chamber with ember |

- **Mixes work.** Every pair of power sources, forced together and tuned, came within 81% of a record or better. Chamber with ember is the best at starting from cold. A small chamber beside a big wheel solves the wheel's problem of getting started.
- **Methods fit freely.** We forced each method onto each way of making power, 115 combinations. All but one reached at least 80% of some record. The exception is frozen fuel with plates, 58%, because cool plates can't melt it.
- **But they are not the same.** Swapping one method on a finished engine, without retuning, often costs 20 to 100 points at its job and sometimes gains 20 at another. On one plate engine, listening for damage gained 30 points in rough places.
- **Hot plates and slow cores are the weakest kinds**, at 77% and 83% of a record.

## Starting each one
Every way of making power asks for another skill. `families_startup_test.py` tried a new player, a practised one and circuits, on all three kinds.

| | Skill | What you do | New player | Practised | Circuit with your own numbers |
|---|---|---|---|---|---|
| **Plates** | Patience | Fill them until the air is out. Take a little charge so they warm themselves, never more than they can give | 86 to 169 s, about half fail | 97 to 133 s | 78 to 109 s |
| **Ember** | Thinking ahead | It is always hot. Lifting the covers shows up seconds later, the pump runs on a battery until the turbine turns, and a cold turbine cracks | 59 to 109 s, but a quick core nearly always overheats | 55 to 107 s | 33 to 64 s |
| **Wheel** | Timing | One short push gets the ship moving. Stand the blades steep, flatten them as the wheel speeds up, let go in a gust | 26 to 30 s | 21 to 25 s | 20 to 24 s |
| **Ring** | Listening | Push in time with its tone, which drops as it fills. You hear how far off you are, but not on which side | 45 to 134 s | 24 to 83 s | 17 to 49 s |

- Another kind's numbers often fail: they flood plates, overheat an ember, or never get a ring going.
- No single circuit starts all three kinds of plates. On a wheel, a practised person beats the circuit that suits every kind.
- **On a ring, a circuit that just listens beats a practised person**, 28 s against 41 s, without knowing any numbers. That is too easy to automate.

## What is still wrong
- One ember engine is nearly best at both calm and rough places. Fast and winding were too alike as well; `tardis-moving.md` pulls them apart.
- An ember and a wheel don't care which fuel you use, because they don't burn any. An ember's core does the job of fuel: which ore it is decides how it behaves.
- A wheel hardly cares how fuel is stored, so on it those choices are free.
- The searches are short, so better engines than these exist. "Record" means the best found, not the best possible.
- Refining and quality grades were tested on chambers only.

Progression test, scored by the plan's own author: 2 2 2 2 2 2 1 1 = 14.

## Running it
In `tardis-engine/`: `families_test.py` breeds the engines of the last round (about a minute; `7 11 0` and `7 11 1` are the two runs above), then `families_test.py matters` changes one method at a time, and
`families_test.py mix pairs`, `mix kinds`, `mix first` and `mix second` force combinations (up to 2 minutes each). `hand` flies engines designed by hand. A round's number replays older rules.
