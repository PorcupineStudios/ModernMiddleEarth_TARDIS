<p align="center">
  <img src="docs/assets/banner.svg" alt="TARDIS: Ring Bearer" width="100%">
</p>

<p align="center">
  <a href="https://github.com/PorcupineStudios/ModernMiddleEarth_TARDIS/actions/workflows/build.yml"><img alt="Build" src="https://github.com/PorcupineStudios/ModernMiddleEarth_TARDIS/actions/workflows/build.yml/badge.svg"></a>
  <img alt="Minecraft 1.21.1" src="https://img.shields.io/badge/Minecraft-1.21.1-62B47A?logo=minecraft&logoColor=white">
  <img alt="NeoForge 21.1" src="https://img.shields.io/badge/NeoForge-21.1-D9822B">
  <img alt="Java 21" src="https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white">
  <a href="LICENSE"><img alt="License: All Rights Reserved" src="https://img.shields.io/badge/license-All%20Rights%20Reserved-B22222"></a>
</p>

<p align="center">
  <b>A wrecked time machine. A world at the end of its Third Age. Kingdoms you build yourself.</b><br>
  The mods behind the <i>TARDIS: Ring Bearer</i> modpack, by PorcupineStudios.
</p>

---

> **Work in progress.** Everything here is under active development: features change and saves from early builds may
> not carry over. There are no public releases yet.

## The mods

| | Mod | What it is |
|---|---|---|
| 🟦 | **TARDIS: Ring Bearer** (`tardis/`) | A wrecked TARDIS has crash-landed in Middle-earth. Salvage parts, repair it stage by stage, rebuild its interior room by room, then fly it: through the time vortex, into the past, out to other worlds and into space. |
| 💍 | **LOTR Port** (`lotr/`) | The Lord of the Rings Mod (1.7.10) rebuilt from scratch for Minecraft 1.21.1: a full-size Middle-earth with its lands, peoples and landmarks, in modern code. |
| 🏰 | **Ring Realms** (`ringrealms/`) | Colonies and kingdoms: colonists of many races with needs and moods, policies and rule blocks, real work in the world, research, markets, caravans and justice. |
| 🐴 | **Ring Bearer: Harness** (`harness/`) | Hitch horses and other animals to Create: Aeronautics vehicles: wagons, carts and sleighs they really pull. |
| ⚙️ | **TARDIS Engine** (`engine/`) | Build an engine from tanks, pipes, valves and sensors: every part is simulated, so heat, pressure and flow decide what happens. First playable version. |
| ⚙️ | **Ring Bearer API** (`api/`) | The shared core: world history log, block and entity recorders, time layers, paradox, ages, mob variants, conditions and providers. |

Each folder has its own README and CHANGELOG. More documentation: [`docs/`](docs/README.md).

### Highlights

- **Repair a dead TARDIS.** A gutted console, a torn hull and a repair tree that unlocks flight, rooms and upgrades as
  you go. Rooms are real places you can rearrange with the Architect.
- **Real time travel.** The world keeps a history from its first tick, so the past is the present turned back. Visit
  it, change it, and watch the paradox meter.
- **Middle-earth, full size.** Generated from the map, with mountain ranges, rivers, roads, Rivendell's hidden valley
  and much more.
- **Living colonies.** Colonists farm, quarry, herd, trade and judge crimes whether you watch them or not, and watching
  changes nothing.
- **Built for pack makers.** Tuning lives in data files that reload live with `/reload` and KubeJS, and every setting
  is editable from the Mods menu.

## Requirements

Minecraft **1.21.1** with **NeoForge 21.1**. Other mods each part needs:

| Mod | Needed by | Why |
|---|---|---|
| [Create](https://www.curseforge.com/minecraft/mc-mods/create) | TARDIS, Harness (optional for LOTR) | the winder, Create-made repair parts, vehicles |
| [Immersive Portals](https://www.curseforge.com/minecraft/mc-mods/immersive-portals-mod) (+ Cloth Config) | TARDIS | the see-through door, seamless space |
| [Curios API](https://www.curseforge.com/minecraft/mc-mods/curios) 9.5+ | LOTR, Harness | the ring slot, the harness slot |
| Create: Aeronautics 1.3.2+ and Sable 2.0.6+ | Harness (Sable optional for TARDIS) | vehicles the animals pull |
| The Lord of the Rings Mod: Legacy (1.7.10 jar, in `mods/`) | LOTR | LOTR's original textures and sounds are read from your own copy; this project does not ship them |

Optional: JEI, Jade, Iris (the region looks and the Ring's look draw over any shader pack).

## Building from source

You need **JDK 21**.

```bash
./gradlew build
```

Jars land in `*/build/libs/`. To run one mod in a development client:

```bash
./gradlew :tardis:runClient
```

GameTests run with `./gradlew :<mod>:runGameTestServer`. Building is allowed for personal use and for contributing;
see the [license](LICENSE) for what you may do with the result.

## Repository layout

```
api/          Ring Bearer API (shared by every mod)
tardis/       TARDIS: Ring Bearer
lotr/         LOTR Port
ringrealms/   Ring Realms
harness/      Ring Bearer: Harness
engine/       TARDIS Engine
converter/    tools that turn LOTR 1.7.10 data into the port's generated resources
tools/        build and content scripts
docs/plans/   design documents and roadmaps
```

## Contributing

Bug reports and ideas are welcome in [Issues](../../issues); questions and chat in [Discussions](../../discussions).
Pull requests are welcome too; please read [CONTRIBUTING.md](CONTRIBUTING.md) first, because contributions are accepted
under this project's license terms. Everyone taking part follows the [code of conduct](CODE_OF_CONDUCT.md).

## License

**Copyright © 2026 PorcupineStudios. All rights reserved.**

This is **not** open-source software. The source is published so you can read it, report bugs and contribute. You may
not copy, re-upload, redistribute, sell or reuse any part of it (code, art, models, data) in other projects without
written permission. Full terms: [LICENSE](LICENSE).

Third-party names and works (Minecraft, *The Lord of the Rings*, *Doctor Who* and the TARDIS, and the original LOTR mod)
belong to their owners; see [NOTICE.md](NOTICE.md). This is a fan project, not affiliated with or endorsed by any of
them.
