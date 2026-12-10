# Mob variants (`api/variant`, `api/client/variant`)

A variant is a version of every mob: Cyber first (`tardis` data). It is a mark on any living entity, not a new
entity type, so vanilla, LOTR and other mods' mobs all get one with no art and no code. Plan and reasons:
`docs/plans/cybermen.md`.

## Adding a variant
1. `data/<ns>/ringbearer/mob_variants/<id>.json` (`MobVariant`): `stats` (attribute modifiers, transient, worked out
   again on every load), `behaviour` (`fearless`, `hostile`, `attack_damage`, `attack_per_health`,
   `converts_on_kill`), `immune_to` (damage type tag), `weakness` (item tag + multiplier), `applies_to` (entity
   type tag), `natural_chance` (0 = never). Reloads with `/reload`.
2. `assets/<ns>/ringbearer/variant_skins/<id>.json` (`SkinRecipe`): `passes` run in order over the mob's own texture,
   `parts` are 3D boxes added to the head.
3. Lang `variant.<ns>.<id>`, with `%s` for the mob's name ("Cyber-%s").

## Skin passes (`variant/skin`, pure Java, unit tested)
`tint` (brightness onto a 3-colour ramp, `head_contrast` flattens the head into a helmet), `wear` (brushed streaks,
grime low on side faces), `plates` (seams on big non-head faces), `tubes` (cables down long thin side faces),
`bevel` (9-slice frame that grows with the face), `rivets` (corners, rows on wide faces; never on the head),
`face` (eyes, teardrops, mouth on the head's biggest front face, anchored by fractions). New kinds:
`SkinPasses.register("modid:name", codec)`. New 3D part kinds: `VariantParts.register(kind, builder)` (client).
Preview without a game: `SkinPreviewTest` with `VARIANT_PREVIEW_OUT`, `VARIANT_PREVIEW_JAR` (a jar with vanilla
assets, e.g. `api/build/moddev/artifacts/*client-extra*.jar`) and `VARIANT_PREVIEW_RECIPE` set.

## How the client paints a skin
`LivingEntityRendererVariantMixin` (body) and `RenderLayerVariantMixin` (layers drawn with
`renderColoredCutoutModel`: villager clothes, sheep wool) swap the texture for `VariantSkins.skinFor(model, entity,
texture)`. The first time a (variant, texture, model class) is drawn, `ModelCapture` renders the posed model into a
fake `VertexConsumer` to get each quad's UV rectangle and normal; the head (`ModelHeads`: `HeadedModel`, a `head`
field, or a `head` part under a `HierarchicalModel` root) is captured again unrotated to mark its faces and front.
The texture is read from the resource manager, painted and registered as a `DynamicTexture`; cleared on resource
reload.

## Pitfalls
- Textures that aren't resource files (downloaded skins, textures built at runtime) can't be painted: the mob keeps
  its own texture (logged once).
- Renderers that don't go through `LivingEntityRenderer.getRenderType` keep their texture: LOTR's `RigRenderer`
  (rigged NPCs) and `CreatureRenderer` need a call to `VariantSkins.skinFor` with their own faces (not done yet).
- Armour layers aren't converted (they don't use `renderColoredCutoutModel`); deliberate for now.
- Goals aren't saved, so `MobVariants` puts them back on `EntityJoinLevelEvent`; "fearless" goal removal comes back
  only when the mob reloads after `clear`.
- Players, armour stands and bosses: `#ringbearer_api:variant_immune`.
