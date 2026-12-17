# Quality presets

The first time the game reaches the title screen, a **Graphics Quality** screen asks the player to pick a preset:
Potato, Low, Medium, High or Ultra, a **Recommended** button that picks the one this computer can best handle, or
**Keep My Current Settings**. One click sets every mod in the pack to match. The player can choose again any time from
the **Quality Presets...** button at the top left of Options.

Code: `api/src/main/java/com/porcupinestudios/ringbearer/api/client/quality/`. Client only.

## When the screen shows

Whenever the title screen opens while `quality.chosenPreset` (in `config/ringbearer_api-quality-client.toml`) is empty.
Choosing a preset writes its id there; Keep (or Esc) writes `keep`. Other mods' first-launch screens (Distant
Horizons' update prompt, Immersive Portals' welcome pages) can come first: the screen shows when the player is back
on the title screen.

For the pack: **ship that file with `chosenPreset = ""`** (or don't ship it), or new players never see the screen.
`quality.askOnFirstLaunch = false` turns the screen off; `quality.optionsButton = false` hides the Options button.

## Presets (data)

`assets/<namespace>/quality/presets/<file>.json`, client resources: a resource pack or KubeJS assets can change them,
F3+T reloads them.

```json
{
  "id": "high",
  "order": 3,
  "settings": [
    {"target": "minecraft", "values": {"renderDistance": 12, "graphicsMode": "fancy"}},
    {"target": "neoforge_config", "mod": "create", "values": {"fanParticleDensity": 0.5}}
  ]
}
```

Files with the same `id` in different namespaces are **merged** (settings joined), so each mod ships its own config's
settings next to the API's: LOTR's are in `lotr/src/main/resources/assets/lotr_port/quality/presets/`. A resource pack
replaces one file by shipping the same path. `order` (from the API's file) sorts the buttons. The button name and
tooltip are the lang keys `gui.ringbearer_api.quality.preset.<id>` and `.desc`.

Settings whose mod isn't installed are skipped, so the presets can name every mod the pack might have.

### Targets

Data gives only values: each target is an adapter in `PresetApplier`, so a resource pack can't make the game call
arbitrary code. Every value is checked; one that can't be set is logged (`[quality]`) and counted in the summary.

| Target | Mod | Keys | Saved to |
|---|---|---|---|
| `minecraft` | | options.txt names: `renderDistance`, `simulationDistance`, `graphicsMode` (fast/fancy/fabulous), `renderClouds` (off/fast/fancy), `particles` (all/decreased/minimal), `entityShadows`, `mipmapLevels`, `biomeBlendRadius`, `ao`, `entityDistanceScaling`, `maxFps`, `enableVsync`, `prioritizeChunkUpdates` (none/player_affected/nearby) | options.txt |
| `neoforge_config` | `"mod"` (required), `"type"` client (default)/common/startup, optional `"file"` | config path (`vfx.particles`), or only its end when that is unique (`fanParticleDensity`) | the mod's .toml; values marked "needs restart" say so in the summary |
| `distanthorizons` | distanthorizons | Distant Horizons' config entries by path under its `Config` class: `Client.quickEnableRendering`, `Client.qualityPresetSetting` (MINIMUM...EXTREME, DH's own preset), `Client.threadPresetSetting` (MINIMAL_IMPACT...I_PAID_FOR_THE_WHOLE_CPU), `Client.Advanced.Graphics.Quality.lodChunkRenderDistanceRadius`, ... Put the DH presets first: setting one rewrites the values under it | DistantHorizons.toml, as its own menu does (not the API's in-memory overrides) |
| `sodium` | sodium | Sodium's option fields: `quality.weatherQuality` (DEFAULT/FANCY/FAST), `quality.leavesQuality`, `performance.useEntityCulling`, ... | sodium-options.json |
| `iris` | iris | `shaders`: false turns shaders off; true turns them on only if the player has chosen a shader pack | iris.properties |
| `immersive_portals` | immersive_portals_core | IPConfig fields: `maxPortalLayer`, `portalRenderLimit`, `reducedPortalRendering`, ... | immersive_portals.json |

Any mod that uses NeoForge's config works through `neoforge_config` with no code. A mod with its own config system
(like the last four) needs an adapter in `PresetApplier`.

## Recommended (data)

`assets/ringbearer_api/quality/detection.json`. Each signal allows a highest tier; the **lowest wins** (the bottleneck),
and the screen says what held it back ("memory given to Minecraft (4 GB)", with a hint to raise it in the launcher).

- `gpuClasses`: tried in order against the OpenGL renderer and vendor strings (regexes, any case); the first match
  caps the tier (`max`): software renderers Potato, old Intel HD/UHD Low, newer integrated (Iris Xe, Radeon 780M,
  Apple M) Medium. `unknownVram` is the tier when the driver doesn't report video memory; `ignoreVram` ignores what
  it reports (Mesa and integrated chips report shared system memory).
- `limits`: `[[min, tier], ...]` steps for `vramMb` (NVIDIA's and AMD's GL extensions; Intel and Apple don't say),
  `heapMb` (-Xmx, what Distant Horizons cares about most), `systemRamMb` and CPU `threads`.

Checked by `QualityPresetsTest` (sample computers: RTX 4090 Ultra, RTX 3060 with 8 GB High, GTX 1650 Medium, UHD 620
Low, llvmpipe Potato...).

## Verified (2026-12-17)

Headless client (Xvfb, llvmpipe), clicks by xdotool: `:lotr:runClient -Pdh` (first launch after DH's update prompt,
Recommended = Potato, then High and Potato from Options: options.txt, DistantHorizons.toml and lotr_port-client.toml
changed), `-Pdh -Piris` (Low: sodium-options.json FAST, iris.properties enableShaders=false) and `:tardis:runClient`
(after Immersive Portals' welcome pages: immersive_portals.json and create-client.toml changed).
