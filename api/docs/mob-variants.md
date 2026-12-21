# Mob variants (`api/variant`, `api/client/variant`)

A variant is a version of every mob: Cyber first (`tardis` data). It is a mark on any living entity, not a new
entity type, so vanilla, LOTR and other mods' mobs all get one with no art and no code. Plan and reasons:
`docs/plans/cybermen.md`.

## Adding a variant
1. `data/<ns>/ringbearer/mob_variants/<id>.json` (`MobVariant`): `stats` (attribute modifiers, transient, worked out
   again on every load), `behaviour` (`fearless`, `hostile`, `attack_damage`, `attack_per_health`,
   `converts_on_kill`, `frozen`), `immune_to` (damage type tag), `weakness` (item tag + multiplier), `applies_to` (entity
   type tag), `natural_chance` (0 = never). Reloads with `/reload`.
2. `assets/<ns>/ringbearer/variant_skins/<id>.json` (`SkinRecipe`): `passes` run in order over the mob's own texture,
   `parts` are 3D boxes added to the head.
3. Lang `variant.<ns>.<id>`, with `%s` for the mob's name ("Cyber-%s").

## Frozen variants (2026-12-21, Roshar's crystal-shelled whitespine)
`behaviour.frozen: true` holds a marked mob still: `MobVariants.apply` sets NoAI, stops its path and target and zeroes
its motion; `clear` gives the AI back (it also clears a NoAI the mob had before). The mark carries `frozen` to clients,
where the pose is held as it was when the mark arrived: vanilla models get the same `setupAnim` inputs every frame
(`client/variant/VariantFreeze`, wrapped in `LivingEntityRendererVariantMixin`), rigs stop their clock
(`RigDriver.frozen()`: no walking, sways, chains or actions move). Example: `stormlight_archive:crystal`.

## Skin passes (`variant/skin`, pure Java, unit tested)
`tint` (brightness onto a 3-colour ramp, `head_contrast` flattens the head into a helmet), `wear` (brushed streaks,
grime low on side faces), `plates` (seams on big non-head faces), `tubes` (cables down long thin side faces),
`bevel` (9-slice frame that grows with the face), `rivets` (corners, rows on wide faces; never on the head),
`face` (eyes, teardrops, mouth on the head's biggest front face that isn't a snout, anchored by fractions),
`facets` (crystal: each face cut into seeded cells, lit or shaded, pale seams, a few glinting). New kinds:
`SkinPasses.register("modid:name", codec)`. New 3D part kinds: `VariantParts.register(kind, builder)` (client).
Preview without a game: `SkinPreviewTest` with `VARIANT_PREVIEW_OUT`, `VARIANT_PREVIEW_JAR` (a jar with vanilla
assets, e.g. `api/build/moddev/artifacts/*client-extra*.jar`) and `VARIANT_PREVIEW_RECIPE` set.

## How the client paints a skin
`LivingEntityRendererVariantMixin` (body), `RenderLayerVariantMixin` (layers drawn with
`renderColoredCutoutModel`: villager clothes, sheep wool) and `HumanoidArmorLayerVariantMixin` (armour) swap the texture for `VariantSkins.skinFor(model, entity,
texture)`. The first time a (variant, texture, model class) is drawn, `ModelCapture` renders the posed model into a
fake `VertexConsumer` to get each quad's UV rectangle and normal; the head (`ModelHeads`: `HeadedModel`, a `head`
field, or a `head` part under a `HierarchicalModel` root) is captured again unrotated to mark its faces and front.
The texture is read from the resource manager, painted and registered as a `DynamicTexture`; cleared on resource
reload.

## Pitfalls
- Textures that aren't resource files (downloaded skins, textures built at runtime) can't be painted: the mob keeps
  its own texture (logged once).
- Renderers that don't draw through a `Model` call `VariantSkins.skinFor(entity, texture, key, draw, head)` with a
  callback that draws their body into the capture (LOTR's `RigRenderer` does). LOTR's creature and mount models
  (lion, giraffe) go through the normal path; `ModelHeads` finds their head in the model's name map.
- Snouts: `ModelCapture` keeps each head face's 3D bounds (`UvFace.Placement`). A smaller head front face standing out
  in front of another is a snout (pig, wolf, horse mouth, villager nose): it gets a vent grille, and the eyes go on
  the skull above it, or on the skull's sides when the snout hides the whole front (horses). Before this the eyes
  could land on noses (Kayla, 2026-12-10).
- `sheds_armour` and `sheds_held` (behaviour): worn armour (horse and wolf armour too) and held items drop when
  marked, and the mob stops picking up loot (Cyber: both on; Kayla 2026-12-10).
  Armour a Cyber mob picks up later is still plated by the mixin below. The cleared slots are broadcast at once:
  a mob marked in its spawn tick was already paired with its armour, and its own change check sees no change.
- Armour is plated too (`HumanoidArmorLayerVariantMixin`: the layer's render keeps the wearer for the draw call).
- Names hook `Entity.getName` (not `getTypeName`): LOTR's NPCs override the type name without calling up.
- Open (2026-12-10): LOTR bears and trolls are marked and named but their skin isn't swapped: their draw never reaches
  `getRenderType` or `RigRenderer`; not traced yet.
- Goals aren't saved, so `MobVariants` puts them back on `EntityJoinLevelEvent`; "fearless" goal removal comes back
  only when the mob reloads after `clear`.
- Players, armour stands and bosses: `#ringbearer_api:variant_immune`.
- Seeing it on LOTR mobs in a dev client (2026-12-10): `lotr:runClient` doesn't load `tardis`, so put the Cyber data
  in the save as a datapack and the skin recipe and lang in `lotr/run/resourcepacks` (listed in `options.txt`), with
  the LOTR jar in `lotr/run/mods` and `showLoadWarnings = false` in `config/neoforge-client.toml`. Trolls turn to stone
  in daylight: shoot at night with night vision.
