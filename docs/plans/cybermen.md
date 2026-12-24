# Cybermen: a Cyber version of every mob (2026-12-10)

Kayla (2026-12-10): "there is a cybernetic version of every Mob and NPC. eg. Cyber-Hobbits. Cyber-Cows. Cyber-Orcs.
The model and texture will be constructed from reading mob models and then retexturing using a combination of
tinting and doing something akin to Unity's UI scaler where we can add details along model borders."

## The idea in one line
"Cyber" is not a set of new entities. It is a **mob variant**: a mark on any living entity (vanilla, LOTR port, any
other mod) that changes how it looks, what it is called and how it behaves. The look is generated at runtime from the
mob's own model and texture, so a mob added by any mod gets a Cyber version with no art and no code.

## Why a variant, not new entity types
- Entity types can't be registered at runtime, and one type per mob per mod would be thousands of registrations.
- A variant keeps everything the mob already is: its model and animations, its NBT (an LOTR NPC keeps its name,
  faction and inventory when upgraded), its sounds and loot. Conversion is just adding the mark.
- Memory first (Kayla's preference): the mark is two values (variant id, seed). Everything else, including the
  texture, is computed from them.
- Future-proof: Cyber is the first variant; the same system does any other "version of every mob" later (petrified,
  wraith-touched, Dalek-mutated, Ringwraith-corrupted...) as a data file plus a skin recipe.

## Where it lives
The framework is in the shared API (`api/variant`), because it must work on every mod's mobs and both mods may add
variants. The Cyber variant itself is Doctor Who content, so its data, skin recipe, tags and names are in `tardis`
(`data/tardis_rb/ringbearer/mob_variants/cyber.json`, `assets/tardis_rb/ringbearer/variant_skins/cyber.json`).

| Piece | What it does | Side |
|---|---|---|
| `MobVariant` (data `ringbearer/mob_variants/*.json`, reloads on `/reload`) | Name pattern ("Cyber-%s"), stats, fearless/hostile behaviour, conversion on kill, weakness, immunities, which mobs it may apply to | server |
| `VariantMark` attachment (id + seed), synced to clients | The only stored state | both |
| `MobVariants` | `apply`, `clear`, `get`; goals, targeting, damage, conversion; `/variant` command | server |
| `SkinRecipe` (assets `ringbearer/variant_skins/*.json`) | A list of **skin passes**, each a registered type with its own codec | client data |
| `SkinPainter` + passes | Pure image code: source texture + the model's UV faces -> new texture | pure Java |
| `ModelCapture` | Renders the mob's model once into a capturing `VertexConsumer` to read every face's UV rectangle and facing | client |
| `VariantSkins` | Cache (variant, texture, model class) -> generated `DynamicTexture`; cleared on resource reload | client |
| Renderer mixin | `LivingEntityRenderer.getRenderType` uses the generated texture for marked mobs | client |
| `VariantPartsLayer` | 3D parts added to every living renderer (Cyber: the head "handles" and a chest unit), sized from the captured head and body boxes | client |

## How a skin is generated (the "UI scaler" part)
1. **Read the model.** Rendering a model writes 4 vertices per face. `ModelCapture` is a `VertexConsumer` that keeps
   those UVs (and normals), so every face of every part becomes a rectangle on the texture with a facing (top, bottom,
   side, front) and a "head" flag (the head part of `HeadedModel`s is captured on its own, unrotated). This works for
   any model that renders through `ModelPart` or plain quads, not only vanilla ones.
2. **Paint each face like a 9-slice UI panel.** A face rectangle is split into corners, edges and centre, and details
   are placed by the rectangle's size instead of being stretched: a 1-pixel bevel lit from above on every edge,
   rivets in the corners only when the face is big enough, plate seams in the centre spaced by the face's size (a
   2x2 face is only bevelled; a 16x12 chest gets plates, rivets and seams). Small faces stay clean, big faces get
   detail, so it scales to any part size.
3. **Tint, don't replace.** The source pixel's brightness is mapped onto a steel ramp, with a little of its hue kept,
   so a Cyber-Cow still shows its patches as darker plates and a Cyber-Hobbit's clothes read as panels.
4. **Faces.** On a head's front face the eyes (the darkest/most different pixels) become sockets with the teardrop
   trail, and a mouth slot is cut below them.
5. **Variety without repetition.** Seam positions and wear are seeded from the face's position on the texture, so
   two faces never get the same pattern, and the same mob always gets the same one.

Passes are data: `{"type": "tint"}`, `"bevel"`, `"plates"`, `"rivets"`, `"face"`, `"wear"`, each with its own numbers.
A new kind of detail is a new pass type registered in code, then used by any recipe.

## Behaviour (starting design, Kayla to confirm)
- Fearless and hostile to everything that isn't Cyber, players included. Passive mobs lose panic/breed/tempt goals
  and get a melee attack whose damage comes from data (scaled by the mob's size).
- Cyber mobs never target each other.
- **Conversion**: a mob or NPC killed by a Cyber mob gets back up as its Cyber version (players never).
- Stats from data: armour, knockback resistance, speed; immune to drowning and poison (damage type tag).
- Weakness: gold (item tag `tardis_rb:cyber_weakness`), as in the show.
- Armour and weapons: worn armour and held items fall off on conversion; only the built-in plating (+6) protects
  them (Kayla, 2026-12-10).
- Faces: snouts get a vent grille, the eyes sit on the skull above the snout or on the head's sides (horses).
- Spawning: only from Cyber sources (the `/variant` command now; outposts or events later); a natural spawn chance
  exists in data and is 0. Kayla's choice decides this (decision asked 2026-12-10).
- Bosses and players can't be marked (entity tag `ringbearer_api:variant_immune`).

## Phases
1. **Built first (this branch):** the framework, the Cyber data, the generated skin, head handles, `/variant`, the
   behaviour above, a unit test for the painter and GameTests for marking, naming, targeting and conversion.
2. Layers: skins for the mob's own render layers (sheep wool, LOTR armour and overlays), glowing eyes (emissive
   layer), Cyber sounds.
3. Sources: Cyber outposts or a Cyber ship event, conversion units, Cybermats.
4. More variants on the same system.

## Status (2026-12-10)
Phase 1 is built on branch `claude/project-thread-e2n5vy`: 5 GameTests (`tardis` `CyberTests`) and unit tests for the
painter pass; in-game screenshots of 16 vanilla mobs are in the project files (`cybermen/v1/`). Layers drawn with
`renderColoredCutoutModel` (villager clothes, sheep wool) are converted too. How to use and extend:
`api/docs/mob-variants.md`.

## Not done / open
- LOTR (2026-12-10, screenshots in `cybermen/v1-lotr/`): hobbits, orcs and their armour, elves, dwarves, men, lions,
  crocodiles, giraffes, zebras and rhinos convert. Bears, trolls, wargs and the other creatures do since 2026-12-24.
  What still doesn't: `api/docs/mob-variants.md`, last section. Rigs, odd heads, young animals, GeckoLib mobs and glows were done the same day, with masks labelled by hand where
  automatic ones fail (Kayla: one masking step, automatic by default, manual where needed).
- GeckoLib models and renderers that replace `getRenderType` likewise.
- Cyber mobs that burn in daylight (zombies, skeletons) still burn.
- Player skins are not converted (players can't be Cyber).
