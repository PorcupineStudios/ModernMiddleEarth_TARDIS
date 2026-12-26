# Vortex current tuner: build spec

2026-12-26. The tool is not built yet. This file is the whole brief for building it.

## What to build

Build a program that runs outside Minecraft and draws the vortex’s currents as a map, where changing any number redraws the map and re-measures it straight away. It works like the inspector panel in a game engine. The designer tunes by hand and saves one settings file that the mod reads.

The reader is assumed to know nothing about the mod. Build only the tool, not the mod.

### Background

The mod is TARDIS: Ring Bearer, for Minecraft 1.21.1 on NeoForge. The early TARDIS flies blind through the vortex above a world while currents push it off course. The player plans a route on a chart of the currents, then flies it without seeing outside. Good currents become trade routes and influence where players put their bases.

### What the currents must feel like

These are the designer’s decisions. Judge every feature of the tool by whether it helps reach them.

- Currents are large and overarching. They don’t change block by block.
- They are fixed for each world, so routes can be learned. They are not weather, not wind, and not tied to the time of day.
- They exist everywhere, including the plain Overworld.
- A good lane has a current going out and a current coming back: a **loop**.
- Loops are pretty common but not guaranteed. They are not trivial to find, not all huge, and not every base location has one.
- Luck plays almost no part. The first trip somewhere is slightly luck, and charting removes that.
- Charting reveals a circle around the ship, like the fog of war in Don’t Starve Together.

Do not make currents depend on how lived-in an area is. That idea was turned down. Seasonal changes were considered and are not wanted for now.

### Out of scope

- Playing the flight, 3D views, terrain, and vertical movement between floors.
- Automatic tuning. The tool measures, and the designer decides.
- Accounts, servers, or anything that needs the internet.

## The current model

The tool must compute exactly what the mod computes, or tuning in it means nothing. The code below is a JavaScript copy of the mod’s maths. It matched Minecraft 1.21.1’s own noise class to six decimals at all 16 points in the check table.

The mod’s version is `Currents.java` in `tardis/src/main/java/com/porcupinestudios/tardisrb/flight/blind/`, in the [ModernMiddleEarth_TARDIS repository](https://github.com/PorcupineStudios/ModernMiddleEarth_TARDIS). It was unfinished on 2026-12-26 ([PR 300](https://github.com/PorcupineStudios/ModernMiddleEarth_TARDIS/pull/300), commit 6623fbc3e). If the two differ when you build this, the mod is right: update the code and recompute the check table.

### How it works

1. Each **layer** is smooth noise. The current runs along the noise’s contour lines (its curl), so it closes into rings. With layers alone, almost every spot has a loop.
2. The layers are added together. A layer’s strength is roughly its average push in blocks per second.
3. In **broken patches** the flow is turned by up to 90 degrees. There it runs toward or away from points, so rings that cross a patch don’t close. This is what makes loops not guaranteed.
4. Nothing is random at run time and nothing is stored. The same seed, dimension, position and settings always give the same current.

X is east and Z is south, as in Minecraft, so north is up on the map when Z grows downward.

### Reference code

```javascript
// ---- Minecraft's noise, exactly as the mod uses it ----
const MASK48 = (1n << 48n) - 1n;

class LegacyRandom {                       // java.util.Random's generator
  constructor(seed) { this.s = (BigInt.asUintN(64, seed) ^ 0x5DEECE66Dn) & MASK48; }
  next(bits) {
    this.s = (this.s * 0x5DEECE66Dn + 0xBn) & MASK48;
    return Number(BigInt.asIntN(32, this.s >> BigInt(48 - bits)));
  }
  nextDouble() { return (this.next(26) * 2 ** 27 + this.next(27)) * 2 ** -53; }
  nextInt(bound) {
    if ((bound & (bound - 1)) === 0) return Number((BigInt(bound) * BigInt(this.next(31))) >> 31n);
    let bits, value;
    do { bits = this.next(31); value = bits % bound; } while (((bits - value + (bound - 1)) | 0) < 0);
    return value;
  }
}

const GRADIENT_X = [1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0];
const GRADIENT_Y = [1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1];
const F2 = 0.5 * (Math.sqrt(3) - 1), G2 = (3 - Math.sqrt(3)) / 6;

class SimplexNoise {
  constructor(seed) {
    const random = new LegacyRandom(seed);
    this.xo = random.nextDouble() * 256;                    // each noise's own shift, added by the field below
    this.yo = random.nextDouble() * 256;
    random.nextDouble();                                    // a third shift, unused: draw it all the same
    const p = this.p = new Uint8Array(256);
    for (let i = 0; i < 256; i++) p[i] = i;
    for (let i = 0; i < 256; i++) {
      const j = i + random.nextInt(256 - i), t = p[i];
      p[i] = p[j]; p[j] = t;
    }
  }
  corner(g, x, y) {
    let t = 0.5 - x * x - y * y;
    if (t < 0) return 0;
    t *= t;
    return t * t * (GRADIENT_X[g] * x + GRADIENT_Y[g] * y);
  }
  value(x, y) {
    const p = this.p, s = (x + y) * F2, i = Math.floor(x + s), j = Math.floor(y + s);
    const t = (i + j) * G2, x0 = x - (i - t), y0 = y - (j - t);
    const a = x0 > y0 ? 1 : 0, b = 1 - a, ii = i & 255, jj = j & 255;
    const g0 = p[(ii + p[jj]) & 255] % 12;
    const g1 = p[(ii + a + p[(jj + b) & 255]) & 255] % 12;
    const g2 = p[(ii + 1 + p[(jj + 1) & 255]) & 255] % 12;
    return 70 * (this.corner(g0, x0, y0)
      + this.corner(g1, x0 - a + G2, y0 - b + G2)
      + this.corner(g2, x0 - 1 + 2 * G2, y0 - 1 + 2 * G2));
  }
}

// ---- The current field ----
const SLOPE = 2.98, STEP = 1e-3;
const clamp01 = (t) => Math.min(1, Math.max(0, t));
const ease = (t) => t * t * t * (t * (t * 6 - 15) + 10);      // Minecraft's Mth.smoothstep

function textHash(text) {                                      // Java's String.hashCode()
  let h = 0;
  for (let i = 0; i < text.length; i++) h = (Math.imul(h, 31) + text.charCodeAt(i)) | 0;
  return h;
}
// worldSeed is a BigInt. Read it from the seed box as text; a JS number loses digits.
const fieldSeed = (worldSeed, dimension) => BigInt.asIntN(64, worldSeed * 31n + BigInt(textHash(dimension)));

// Returns a function (x, z) -> [east, south, broken]: blocks a second, and 0..1.
function makeField(settings, seed) {
  const layers = settings.layers.map((l, i) => ({ ...l, noise: new SimplexNoise(seed + BigInt(i) * 7919n) }));
  const b = settings.broken, patches = new SimplexNoise(seed - 104729n);
  return (x, z) => {
    let vx = 0, vz = 0;
    for (const l of layers) {
      const u = x / l.scale + l.noise.xo, v = z / l.scale + l.noise.yo, k = l.strength / SLOPE / (2 * STEP);
      vx += (l.noise.value(u, v + STEP) - l.noise.value(u, v - STEP)) * k;
      vz -= (l.noise.value(u + STEP, v) - l.noise.value(u - STEP, v)) * k;
    }
    const broken = b.strength <= 0 ? 0
      : b.strength * ease(clamp01((patches.value(x / b.scale + patches.xo, z / b.scale + patches.yo) - b.above) / b.edge));
    const turn = broken * Math.PI / 2, c = Math.cos(turn), s = Math.sin(turn);
    return [vx * c - vz * s, vx * s + vz * c, broken];
  };
}
```

### Check table

Use the starting settings from the next section. Every value must match to within 0.00001. These came from running Minecraft 1.21.1’s own `SimplexNoise` class.

| World seed | Dimension | X | Z | East | South | Broken |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | `minecraft:overworld` | 0 | 0 | 4.733761 | 1.690998 | 0.291454 |
| 1 | `minecraft:overworld` | 1234.5 | -987.25 | -0.018923 | -0.539341 | 0 |
| 1 | `minecraft:overworld` | -250000 | 81000 | 5.317845 | -0.083119 | 0.831328 |
| 1 | `minecraft:overworld` | 5000 | 5000 | 2.274074 | 3.943107 | 0 |
| 1 | `lotr_port:middle_earth` | 0 | 0 | 1.403860 | 2.626364 | 1 |
| 1 | `lotr_port:middle_earth` | 1234.5 | -987.25 | -0.727608 | 8.560109 | 0 |
| 1 | `lotr_port:middle_earth` | -250000 | 81000 | 1.735116 | -2.778571 | 0 |
| 1 | `lotr_port:middle_earth` | 5000 | 5000 | -6.345413 | 0.983012 | 0 |
| -4172144997902289642 | `minecraft:overworld` | 0 | 0 | 0.969411 | -1.639397 | 0 |
| -4172144997902289642 | `minecraft:overworld` | 1234.5 | -987.25 | -6.009146 | -5.054129 | 0.999831 |
| -4172144997902289642 | `minecraft:overworld` | -250000 | 81000 | -1.336907 | 3.222105 | 0 |
| -4172144997902289642 | `minecraft:overworld` | 5000 | 5000 | 2.457655 | 0.268190 | 0 |
| -4172144997902289642 | `lotr_port:middle_earth` | 0 | 0 | 1.978475 | 7.340870 | 1 |
| -4172144997902289642 | `lotr_port:middle_earth` | 1234.5 | -987.25 | 2.520079 | 2.723556 | 0 |
| -4172144997902289642 | `lotr_port:middle_earth` | -250000 | 81000 | 6.027426 | 5.612718 | 0 |
| -4172144997902289642 | `lotr_port:middle_earth` | 5000 | 5000 | -0.533303 | 2.935376 | 0.530110 |

### Two traps when copying the maths

- **Keep each noise’s own shift (`xo`, `yo`).** Without it, this noise is always 0 at block 0, 0 with its steepest slope, so the middle of every world has unusually strong currents and never a broken patch.
- **Layer order matters.** Each layer’s pattern depends on its position in the list. Removing or reordering layers changes the others. To switch a layer off, set its strength to 0.

## Values that can be tweaked

Every value gets a slider and a number box. The slider covers the everyday range. The number box accepts anything the mod accepts.

### Currents (saved in the mod’s file)

The starting values are the mod’s first guesses, not tuned numbers.

| Setting | Start | Slider | Mod accepts | What it does |
| --- | --- | --- | --- | --- |
| `layers[0].scale` | 1600 blocks | 200–20000 | 16–1048576 | Size of the big currents |
| `layers[0].strength` | 4 blocks/s | 0–20 | any number | Push of the big currents |
| `layers[1].scale` | 700 blocks | 100–8000 | 16–1048576 | Size of the medium currents |
| `layers[1].strength` | 3 blocks/s | 0–20 | any number | Push of the medium currents |
| `layers[2].scale` | 280 blocks | 50–3000 | 16–1048576 | Size of the small currents |
| `layers[2].strength` | 1.5 blocks/s | 0–20 | any number | Push of the small currents |
| `charted_only`, per layer | off, on, on | checkbox | on or off | On: the player’s chart shows this layer only where they have flown |
| `broken.scale` | 1500 blocks | 200–20000 | 16–1048576 | Size of the broken patches |
| `broken.above` | 0.3 | -1–1 | any number | How rare patches are; higher is rarer. 0.3 touches about 30% of the map |
| `broken.edge` | 0.2 | 0.01–1 | 0.001–2 | How gradually a patch begins |
| `broken.strength` | 1 | 0–1 | 0–1 | How fully loops are broken; 0 turns patches off |
| `wander` | 0.3 blocks/s | 0–3 | any number | A small push that differs each flight. Not part of the map |
| `wander_seconds` | 25 s | 1–300 | 0.1–1048576 | How quickly that small push changes |

Size sliders move on a logarithmic scale. The layer list can grow: “Add layer” appends one at the end.

### What counts as a good loop (saved with the tool’s own project)

These only change what the tool measures. The numbers are proposals to start from, not the designer’s decisions.

| Setting | Start | Slider | Meaning |
| --- | --- | --- | --- |
| `nearBase` | 200 blocks | 50–2000 | How far from the base the player will go to join or leave the current |
| `minReach` | 600 blocks | 100–10000 | How far from the base the loop must get to be worth using |
| `maxLength` | 12000 blocks | 1000–100000 | Longest loop that still counts |
| `usefulPush` | 2 blocks/s | 0–20 | Weakest push that counts as helping |
| `usefulShare` | 0.7 | 0–1 | Share of the loop that must have at least that push |
| `shipSpeed` | 30 blocks/s | 5–100 | The ship’s own speed, for time saved |
| `chartRadius` | 256 blocks | 32–4000 | Circle that a flight charts around the ship |

`shipSpeed` and `chartRadius` start at the values in the mod’s `tardis/blind_flight/settings.json` (`full_speed` and `chart_radius`). The tool never writes that file. It shows a “copy value” button beside them instead.

### What the main settings do to loops

Measured with the reference code and the starting test above: 1,000 random spots over four seeds, one change at a time, give or take about 3 points.

| Change | Spots with a loop | Typical loop length |
| --- | --- | --- |
| Starting values | 28% | 1,800 blocks |
| `broken.above` 0 | 14% | 1,640 blocks |
| `broken.above` 0.5 | 52% | 2,000 blocks |
| `broken.above` 0.7 | 83% | 2,160 blocks |
| Patches off | 97% | 2,200 blocks |
| `broken.scale` 4000 | 56% | 2,080 blocks |
| Every size doubled | 28% | 2,280 blocks |
| Small layer off | 28% | 1,760 blocks |
| `nearBase` 100 | 14% | 2,120 blocks |
| `nearBase` 400 | 66% | 1,240 blocks |

How rare and how big the broken patches are matters most. The small layer adds texture and barely changes the loops. Across eight single seeds of 500 spots each, the starting values gave between 27% and 32%.

## Finding and measuring loops

A base has a **usable loop** when a ship could join the current near it, be carried somewhere worth going, and be carried back. The tool tests this by following the current from the base and from 16 points around it.

```javascript
// Follows the current from (x, z). Returns the loop it makes back to the base at (bx, bz), or null.
function followLoop(flow, test, bx, bz, x, z) {
  const h = test.step, max = Math.floor(test.maxLength / h), path = [[x, z]];
  let reach = 0, strong = 0;
  for (let n = 1; n <= max; n++) {
    const a = flow(x, z), am = Math.hypot(a[0], a[1]);
    if (am < 1e-3) return null;
    const b = flow(x + a[0] / am * h / 2, z + a[1] / am * h / 2), bm = Math.hypot(b[0], b[1]);
    if (bm < 1e-3) return null;
    x += b[0] / bm * h; z += b[1] / bm * h;
    path.push([x, z]);
    if (bm >= test.usefulPush) strong++;
    const away = Math.hypot(x - bx, z - bz);
    reach = Math.max(reach, away);
    if (reach >= test.minReach && away <= test.nearBase)
      return strong / n >= test.usefulShare ? { reach, length: n * h, path } : null;
  }
  return null;
}
// The shortest loop you can join within nearBase blocks of a base, or null.
function bestLoop(flow, test, bx, bz) {
  let best = null;
  for (const [ring, count] of [[0, 1], [0.5, 6], [0.95, 10]])
    for (let i = 0; i < count; i++) {
      const a = 2 * Math.PI * i / count, r = ring * test.nearBase;
      const loop = followLoop(flow, test, bx, bz, bx + Math.cos(a) * r, bz + Math.sin(a) * r);
      if (loop && (!best || loop.length < best.length)) best = loop;
    }
  return best;
}
```

Set `step` to one seventh of the smallest `scale` among layers with strength above 0, but no more than a fifth of `nearBase`. That gives 40 blocks at the starting values. Halving it to 20 barely changed the result (27% instead of 28%), but doubling it to 80 gave false loops (31% instead of 28%).

### The live measurement

- Test 1,000 random base spots, spread evenly over four seeds: the one on screen and the next three. Pick the spots from a 60,000 by 60,000 block area centred on 0, 0.
- Keep the same spots when a setting changes. Otherwise the number jumps around by itself and hides the effect of the change.
- Show a first answer after 200 spots, then refine it. Show the margin of error beside it: 2 × √(p × (1 − p) ÷ spots).
- A “Measure carefully” button tests 10,000 spots over ten seeds.

### What to show

| Readout | How |
| --- | --- |
| Share of spots with a usable loop | Large number with its margin and the change since the last edit |
| Loop length and reach | Small histogram, with the 10th, 50th and 90th percentiles |
| Time saved by riding the loop | 1 − (time at `shipSpeed` + push along the loop) ÷ (time at `shipSpeed` alone) |
| Push | Average, and the 10th and 90th percentiles over the map |
| Broken share | Share of the map where broken is above 0 |

The designer has not chosen a target share. “Pretty common but not guaranteed” is the only guidance. Offer an optional target band that starts empty and tints the number when it falls inside.

## The tool’s screen

Make it one HTML file that opens by double-clicking, with no install, no build step and no internet. Put it at `tardis/tools/current-tuner/index.html`. Settings sit on the right like an inspector, the map fills the rest, and the readouts run along the bottom.

### Map

- **Size:** boxes for width and height in blocks, from 500 to 200,000 each, and a centre X and Z. Start at 8,000 by 8,000 centred on 0, 0.
- **World:** a seed box that takes a number, plus a “random seed” button. Text seeds work as in Minecraft: `textHash` of the text. A dimension box offers `minecraft:overworld`, `lotr_port:middle_earth` and `stormlight_archive:roshar`, and accepts any other id.
- **Moving around:** drag to pan, scroll to zoom at the pointer, and a “fit” button. Show a scale bar and the pointer’s X and Z.
- **Hover:** show the push in blocks per second, its compass direction, and how broken the spot is.
- **Click:** place a base. Draw its best loop, or say that it has none, with the loop’s length, reach and time saved. Draw the `nearBase` circle.

| Map layer | Starts | Looks like |
| --- | --- | --- |
| Push strength | on | Dark for weak, bright for strong, with a legend in blocks/s |
| Flow lines | on | Short lines along the current with arrowheads; evenly spaced at every zoom |
| Broken patches | on | A reddish tint |
| Tested bases | on | Green dot: usable loop. Red ring: none. Shape differs as well as colour |
| Moving dots | off | Dots drifting with the current |
| Player’s chart | off | Hides `charted_only` layers except within `chartRadius` of a path the designer draws |
| Single layer | off | Shows one layer alone, picked in the inspector |

For the player’s chart, uncharted areas use the field computed without the `charted_only` layers. Keep each layer’s original position in the list when working out its seed.

### Inspector

- Group the values: one fold-out per layer, then Broken patches, Per-flight wander, Good loop test, Ship.
- Each value has a slider, a number box, its unit, a one-line explanation and a reset arrow. The arrow shows only when the value differs from the start.
- Dragging a slider updates the map continuously, not on release.
- Undo and redo (Ctrl+Z, Ctrl+Y) cover every setting. One drag is one step.
- **Compare:** store settings as A and B, flip between them with one key, and show both sets of readouts.
- **Presets:** save the current settings under a name, and load or delete them.
- **Effect sweep:** pick one value and a range, and plot the loop share across ten steps.

### Speed

- The first rough map appears within 100 milliseconds of a change. The sharp map and the first loop number follow within a second on an ordinary PC.
- Draw a coarse map first (one sample per 8 pixels), then refine to 4 and 2. Drop unfinished work as soon as a setting changes.
- Run the field and loop maths in Web Workers, one per CPU core minus one. Start them from a Blob URL, because browsers block worker files on pages opened from disk.
- For reference, plain JavaScript on one core of a small cloud machine computed about 800,000 positions a second and tested 1,000 bases in about 7 seconds. Use WebGL only if this proves too slow, and only for the picture: its lower precision must never feed the measurements.
- When a pixel covers more blocks than a quarter of a layer’s scale, average several samples per pixel and show “zoomed out: small currents are blurred”.

## The settings file

The tool opens and saves the mod’s own file, so there is nothing to retype: `tardis/src/main/resources/data/tardis_rb/tardis/currents/vortex.json`. In a running game, a data pack can replace it at `data/tardis_rb/tardis/currents/vortex.json`, and `/reload` applies it without a restart.

```json
{
  "_comment": "Everything that shapes the currents...",
  "layers": [
    { "scale": 1600, "strength": 4 },
    { "scale": 700, "strength": 3, "charted_only": true },
    { "scale": 280, "strength": 1.5, "charted_only": true }
  ],
  "broken": { "scale": 1500, "above": 0.3, "edge": 0.2, "strength": 1 },
  "wander": 0.3,
  "wander_seconds": 25
}
```

- **Open:** by file picker, by dropping the file on the page, or by pasting text. Missing optional values take the starting values, and a missing `charted_only` means false. Report a bad value by name and keep the current settings.
- **Save:** write back to the opened file where the browser allows it, and otherwise download `vortex.json`. Also offer “Copy as text”.
- **Keep what the tool doesn’t know.** Unknown keys and `_comment` go back into the file unchanged, because the mod will gain settings the tool hasn’t heard of. Show unknown numbers in an “Other values” group so they can still be edited.
- **Export data pack:** a zip holding that one file and a `pack.mcmeta` with `pack_format` 48 (Minecraft 1.21.1).
- **Project file:** the good-loop test, ship values, seed, view, presets, and A and B go in a separate `current-tuner-project.json`, never in the mod’s file. Keep a copy in the browser’s local storage so closing the page loses nothing.

### Room to grow

What bends the currents around places is undecided. The mod already has a hook for it, `Currents.addSource`, where a source adds its own push at a position. Mirror that: keep a list of source functions `(x, z) -> [east, south]` added after the layers and patches, and describe each group of settings as data (name, unit, range, help text) that the inspector draws. A new source must then need one function and one settings description, with no changes elsewhere.

## Build order and checks

1. **Maths first.** Compare the reference code with `Currents.java` as it is now. Put the check table in a test that runs on a button in the page and in Node.
2. **Map:** push strength, flow lines, patches, pan and zoom.
3. **Inspector and files:** every value live, then open, save, undo.
4. **Loops:** click a base, then the live measurement.
5. **Comparison tools:** A and B, presets, sweep, player’s chart, data pack.

The tool is finished when all of these pass:

- [ ] All 16 rows of the check table match to within 0.00001.
- [ ] With seed 1, `minecraft:overworld` and the starting values, bases at X and Z of -4500, -3500, … 4500 (a 10 by 10 grid) give exactly 31 usable loops.
- [ ] In that same world, the base at -4500, -4500 has a loop 1,760 blocks long that reaches 858.1 blocks away.
- [ ] The live measurement at the starting values lands between 23% and 34%, and patches off gives more than 90%.
- [ ] Opening `vortex.json` and saving it without edits changes no value and drops no key.
- [ ] The seed -4172144997902289642 survives typing, saving and reopening without losing digits.
- [ ] Dragging any slider keeps the map moving, with no freeze longer than 100 milliseconds.
- [ ] The page works opened from disk with the network off, in Chrome, Edge and Firefox.
- [ ] A saved file loads in the game with `/reload`, and the current at three positions matches the tool.

## Open questions

None of these block the build.

- What share of bases should have a loop? The tool exists to find out.
- What should bend currents around places: old ruins, seams between regions, storms, or nothing?
- Are the good-loop numbers right? They are proposals and should be checked against real flights.
- Should currents be stronger? At the starting values the average push is about 15% of the ship’s speed, so riding a lane saves only a little time. That may be too weak to feel like a trade route.
