# Ring Realms: screens and buildings without a wiki (proposal)

Aaron, 2026-12-06: "Okay lets see how we can change or rework things to be better. Im not in love with how we access
UIs and i kind of want to streamline how buildings work and make things intuitive without needing a wiki".

Status (2026-12-07): Aaron chose to build "Ledger, key and auto-measure" first. Built: the Steward's Ledger and the
colony key (H), auto-measure (the Measure button is gone), plaque labels and problem marks (`AccessTests`).

Status (2026-12-08), slices 1 to 5 built (`UxTests`, `MarketTests.clickMerchantToTrade`): the colony screen's
sidebar (Overview, People, Buildings, Work, Goods, Laws, Research, Justice, Caravans) with rows that link through
(Open plaque from anywhere, Show me, a colonist's Card and Find); every requirement and lock says how to fix it, with
red sparks at a gap; planned plaques (right-click the air, a live checklist while held, register themselves when
ready; an unregistered plaque's screen can plan too); plain right-click colonists, merchants open the market; the
first-steps list on the Overview, from data. Left out: the room-fill outline drawn as blocks (sparks mark the gap
instead), machine post labels, item tooltips for the Town Hall and machine post. None of it has been seen in a
client yet.

This was a proposal. It keeps Aaron's earlier decisions: buildings are registered with the Building
Plaque, never separate markers, and the player chooses a building's type, never auto-detected (2026-12-03). Where an
idea bends one of those, it says so.

## How it works today (from the code)

| To do this | The player must |
|---|---|
| Open the colony | Right-click the Town Hall block (or type `/ringrealms colony open`) |
| Register a building | Craft a plaque (sign + paper), hang it inside the room or on the fence, right-click it, pick a category tab, pick a type, read its requirements, fix what's missing, press Measure, pick again |
| Know what a building needs | Open its plaque and read the list; nothing shows in the world |
| Notice a broken building | Open the colony screen or the plaque; nothing shows in the world |
| Trade | Find the market's plaque and press Trade |
| See a colonist | Shift-right-click them (a plain right-click does nothing) |
| Order a building from a schematic | Right-click the Town Hall holding a Create schematic |
| Check a machine post | Right-click it for a chat line |
| Write rules, research, judge cases, run caravans | Tabs inside the colony screen |

The problems:
- **Everything starts at a block.** You walk back to the Hall to see anything. Plaques must be found and clicked one by
  one.
- **Building is guess-and-check.** You build first, then learn what the type wanted. The room fill's limits (a closed
  room, a door, a fence that closes, an area range) show only as a failed line on a list.
- **Measure is a chore.** A change isn't seen until you press Measure.
- **The world tells you nothing.** Not which buildings are which, what they need, or what's wrong with them.
- **Hidden gestures.** Shift-right-click, schematic on the Hall, and Trade on a plaque are all things you must be told.

## The proposal

### 1. One way in: the Steward's Ledger (and a key)
- **A Ledger item** every colony owner gets when founding (and can craft). Right-click it anywhere in your colony's
  land to open the colony screen. The Town Hall still opens it too.
- **A key** (CLIENT setting, default `K`) does the same while you stand in the colony. Works for the owner, and read-only
  for others where policy allows.
- **The colony screen becomes the hub**, with a sidebar instead of eight tabs in a row: Overview, People, Buildings,
  Work, Goods (stores and market), Laws (policies and rules), Research, Justice, Caravans. Each list row links to the
  thing it names (a colonist row opens their card; a building row opens its plaque screen remotely and can ping it in
  the world).

### 2. Plan the building first, then build it ("blueprint mode")
- **Pick the type before building.** Holding a plaque, right-click the air (or use the Ledger's Buildings page,
  "Plan a building") to choose a type from the same tabbed list. The plaque item now remembers it ("Building Plaque:
  House"). This is still the player choosing, only earlier.
- **While you hold a planned plaque, the world shows what the type wants.** A side panel lists the requirements
  and ticks them live as you build: "Closed room ✓, Floor 12/9 ✓, Beds 1/2 ✗, Door ✓". The room fill around where
  you look is outlined, green when closed, with the leak shown in red where it isn't (the gap in a wall, the missing
  fence post).
- **Place it, and it's registered** if it fits. If it doesn't, it hangs as "Planned: House" and registers itself the
  moment the last requirement is met. No Measure button.
- An unplanned plaque still works the old way (right-click to choose), so nothing is lost.

### 3. Buildings watch themselves
- **Auto-measure.** A block placed or broken inside a registered building's bounds (or its fence line) re-measures
  that building on the next step. The Measure button goes; "Forget" stays.
- **In-world labels.** Looking at a plaque shows its name, type, workers or residents, and any problem, with no
  click (a small floating label, like a name tag). A building with a problem shows a red mark over its plaque
  visible from a distance, so broken things are found by walking past.
- **The Buildings page** in the Ledger lists every building with its state, and a "Show" button that outlines it
  in the world for a few seconds.

### 4. Talk to people, not blocks
- **Plain right-click a colonist** opens their card (no shift). Shift is free for later (giving items, orders).
- **Right-click a merchant at work** opens the market. The plaque's Trade button stays as a second way in.
- **The machine post** shows its state on its label instead of a chat line.

### 5. Teach in the game
- **A first-steps list** on the Ledger's Overview, built from the colony's state, which ticks itself off: "Your
  settlers have nowhere to sleep. Plan a House: hold a Building Plaque and right-click the air." (From the audit,
  `ring-realms-player-audit.md`, A3.)
- **Every lock and requirement says how to fix it**, not only what's missing: "Beds 1/2: place another bed inside",
  "Not closed: a gap at 12, 64, -30 (shown in red)", "Locked: research Stonecraft (Research page)".
- **Tooltips on items and blocks**: the plaque, Ledger, Town Hall and machine post each say what they do in one line.

## What this changes in Aaron's earlier rules
- Plaques stay the only way to register a building, and types are still chosen. The type can now be chosen before
  placing, as well as after.
- The Town Hall stays the colony's heart, but it is no longer the only door to the screen.

## Rough order (each a slice with its own GameTests)
1. Ledger item and key; the colony screen with a sidebar and rows that link through.
2. Auto-measure; in-world plaque labels and problem marks; requirement lines that say how to fix.
3. Planned plaques with the live requirements panel and the room-fill outline.
4. Plain right-click colonist cards, merchant trading, machine post labels.
5. The self-ticking first-steps list.
