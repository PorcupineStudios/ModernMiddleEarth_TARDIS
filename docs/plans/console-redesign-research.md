# Console redesign research: hard but learnable controls (2026-12-08)

How other games and real control rooms make complex controls difficult at first but learnable, and what that means
for `console-redesign.md`. Written from known designs of these games; the web search tools were off in this session,
so nothing here was re-checked online.

## What the games do

| Game / source | What it does | The lesson |
|---|---|---|
| **Iron Lung** (submarine horror) | No window: you steer a tiny sub by X/Y coordinate readouts against a paper map and take still photos to see. | Difficulty from **limited information**, not fiddly controls. The controls are simple; reading the world through them is the skill. |
| **Barotrauma** (co-op submarine) | One job per station (helm with sonar, reactor, pumps/ballast, weapons). The reactor can run on manual (balance fission rate and turbine output by hand) or automatic. Active sonar shows more but gives you away. | **Stations with clear readouts**; **automation as a crutch** you can switch on; **trade-offs** instead of free information. |
| **Silent Hunter** (WWII subs) | Manual targeting (work out range, speed, angle with tools) or automatic targeting; a realism setting raises the score. | Let **easy modes exist but reward the hard way**, so veterans keep doing it by hand. |
| **Kerbal Space Program** | Stability assist modes unlock with pilot experience / probe cores: first just "hold steady", later "point prograde" and more. Failure is spectacular and funny. | **Automation unlocked by progression**; **failure is a story**, not a game over. |
| **DCS World** (clickable cockpits) | Cold starts follow real procedures: power, then fuel, then ignition, each step with a light, sound or gauge to confirm. | A long procedure is learnable when **each step follows from the last** and **answers back**. |
| **Keep Talking and Nobody Explodes** | The bomb's controls are simple; the knowledge is in a manual someone else reads. | Knowledge can be the challenge, and it **makes players talk**. |
| **Spaceteam** | Each player's panel holds controls others are told to use; instructions are shouted. | Spreading controls across a crew creates **co-op chaos** that is fun even when it fails. |
| **Artemis Bridge Simulator** | Helm, weapons, engineering, science, comms on separate screens; the captain has none. | **One station per role** suits groups; solo it's busier but still possible. |
| **Papers, Please** | One new rule per day on top of the old ones. | **Layer one new thing at a time**. |
| **FTL** | A few systems, each fed power from one shared pool. | **Few controls, deep choices**: depth from how they interact. |

## Real control rooms
- **Shape coding** (aircraft): the landing gear lever ends in a wheel-shaped knob, the flaps lever in a wing-shaped one,
  so a hand knows them without looking. A control's silhouette says its job.
- **Submarine "Christmas tree"**: the board of hull-opening lamps must show all green before diving ("rig for dive").
  The board tells you what is still open.
- **Dark cockpit** (Airbus): lamps are off when all is well; only what needs you lights up.

## What this means for our console
Chosen 2026-12-08: all but 3 (the launch board was turned down); 6 (automation earned, manual still pays) is the
favourite. They are folded into `console-redesign.md`, section 3a.

1. **Hard means less information, not awkward clicking.** Tier 1 WHERE (Iron Lung): only rough coordinate readouts,
   and you plot against a map yourself. Click boxes stay big and clean at every tier.
2. **Shape coding across styles.** Each control kind keeps a silhouette in every style (a handbrake always ends in a
   grip, the dimension dial is always the biggest wheel); a style changes material and detail, not the shape code.
3. **A launch board (Christmas tree) on GO.** A row of lamps: doors shut, handbrake off, primed, regulated,
   destination set. Dark-cockpit rule: a lamp lights only when that item still needs you. All clear = the
   Dematerialise lever unlocks. The ritual explains itself.
4. **Steps with a skill, not just an order** (DCS). Regulate becomes "bring the needle into the green band", where the
   band depends on distance and charge, so a long jump is harder to regulate than a hop.
5. **Automation is earned** (Barotrauma, KSP). Tier 2 and 3 controls are automation, and they arrive with repairs.
6. **Manual stays worth it** (Silent Hunter). At higher tiers the manual way still works and pays a little: e.g. a
   hand-regulated jump costs less charge or lands closer. Numbers in data.
7. **One new control per repair** (Papers, Please). Each repair that adds a control shows it once on the monitor with
   a one-line hint, then never again.
8. **Trade-offs instead of free info** (Barotrauma sonar). E.g. a scanner ping in the vortex shows arcs ahead but
   draws wormholes.
9. **Crew play** (Spaceteam, Artemis). Stations and the rim corners let a crew split the work; in-flight unstable
   controls can light on any station, so a crew has to call them out.
10. **Failure is a story** (KSP). A badly regulated jump drifts or crash-lands (the vortex already has this); it
    never just says "no".
