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
`face` (eyes, teardrops, mouth, a grille on a snout: where they go comes from the mob's masks, below). New kinds:
`SkinPasses.register("modid:name", codec)`. New 3D part kinds: `VariantParts.register(kind, builder)` (client).
Preview without a game: `SkinPreviewTest` with `VARIANT_PREVIEW_OUT`, `VARIANT_PREVIEW_JAR` (a jar with vanilla
assets, e.g. `api/build/moddev/artifacts/*client-extra*.jar`) and `VARIANT_PREVIEW_RECIPE` set.

## Masks: where the eyes, mouth and head are (2026-12-24)
Kayla's design: one masking step for every variant, automatic by default, with a hand-made label for each mob that needs
one. Passes ask for marks (`FaceMarks`: eyes, mouths, vents) and never care which mode they came from.
- **Automatic** (`AutoMasks`, `ModelHeads`): the head is a part called `head` (else `skull`, else `body`: a ghast is all
  body); eyes and mouth go on its biggest front that isn't a snout or a neck, by fractions.
- **By hand**: `assets/<ns>/ringbearer/variant_masks/<mob>.json` (`VariantMasks`), one file a mob, any mod or resource
  pack. What a file leaves out stays automatic. Labelled so far: horses, llamas, bees, slimes, magma cubes, tadpoles,
  silverfish and endermites (`api`), ents, stone giants, butterflies, fish, midges (`lotr`), Marat discs (`stormlight`).
```json
{
  "for": ["lotr_port:ent"],
  "head": {"part": "trunk", "with": [], "box": [-8, -48, -6, 8, -32, 6]},
  "texture_size": [128, 128],
  "masks": {"eyes": [[15, 23, 3, 2], [22, 23, 3, 2]], "mouth": [], "head": []}
}
```
- `for`: model class names (subclasses count), a LOTR creature model's id, a renderer class (GeckoLib and such), or a
  texture (`ns:textures/entity/x.png`; rigs use this). A texture's label wins over the model's.
- `head.part`: a path of part names from the model's root, or starting at a `ModelPart` field; a rig's bone. `with`: other
  parts of the face (a horse's muzzle). `box`: the skull in that part's frame, where 3D pieces hang.
- `masks`: rectangles `[x, y, width, height]` in texture pixels, measured on `texture_size` and scaled to a finer pack.
  Known names: `eyes`, `mouth`, `vents` (a grille), `head` (faces to treat as the head). Any of the first three turns the
  automatic face off. A new pass can ask for any name (`canvas.masks.get("...")`).

## How the client paints a skin
`LivingEntityRendererVariantMixin` (body), `RenderLayerVariantMixin` (layers drawn with `renderColoredCutoutModel`:
villager clothes, sheep wool) and `HumanoidArmorLayerVariantMixin` (armour) swap the texture for
`VariantSkins.skinFor(model, entity, texture)`. The first time a (variant, texture, model) is drawn, `ModelCapture`
renders the posed model into a fake `VertexConsumer` to get each quad's UV rectangle and normal; the head is captured
again unrotated to mark its faces and front. The texture is read from the resource manager, or from the graphics card if
it has no file (a downloaded player skin), painted and registered as a `DynamicTexture`; cleared on resource reload.

**Everything else** goes through `VariantBuffers`: `EntityRenderDispatcherVariantMixin` gives a marked mob's renderer its
own buffer source, which swaps any entity texture nobody painted, whatever drew it (a slime's jelly, saddles, GeckoLib).
Such a texture's faces are read from the vertices of the first frame, so it is painted from the second. It also drops a
glow layer (`eyes`, emissive) from a body that was given a new face.

3D parts are built round a `Skull`: the head's biggest box, and points through all else on the head. The handles slide
along the head to where they touch the fewest of them (aurochs horns, antlers, ears). `HeadProbe` renders a model into
nothing to learn where it really puts its head (young animals, rabbits, llamas).

## Pitfalls
- Renderers that don't draw through a `Model` are painted anyway, without a face or 3D parts. For those, call `VariantSkins.skinFor(entity, texture, key, draw, head)` with a
  callback that draws their body into the capture, and `VariantClient.drawParts` in the head's frame (`RigRenderer`
  does both). LOTR's creature and mount models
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
- A renderer that overrides `getRenderType` and names its own texture skips the mixin: it must ask
  `VariantSkins.skinFor(model, entity, texture)` itself to get a face. That was why LOTR's bears, trolls, wargs and most other
  creatures kept their skin until 2026-12-24 (`CreatureRenderer` draws any body with a colour as translucent). So must
  every extra pass (troll outfits and weapons, horse markings, saddles). A renderer held inside another isn't
  registered, so it adds the 3D parts with `VariantClient.addParts`.
- Skins are kept per model class. A class that draws many bodies (LOTR's `CreatureModel`), or that moves or doubles its
  head in its own way (two-headed trolls), implements `VariantBody`: the body's name, its head, and where each head is.
- Goals aren't saved, so `MobVariants` puts them back on `EntityJoinLevelEvent`; "fearless" goal removal comes back
  only when the mob reloads after `clear`.
- Players, armour stands and bosses: `#ringbearer_api:variant_immune`.
- Seeing it on LOTR mobs in a dev client (2026-12-10): `lotr:runClient` doesn't load `tardis`, so put the Cyber data
  in the save as a datapack and the skin recipe and lang in `lotr/run/resourcepacks` (listed in `options.txt`), with
  the LOTR jar in `lotr/run/mods` and `showLoadWarnings = false` in `config/neoforge-client.toml`. Trolls turn to stone
  in daylight: shoot at night with night vision.

- Rigged LOTR creatures only show their rig as `lotr_port:rigged_npc` (`/summon`); as `lotr_port:npc` they fall back to a
  plain model. Film them all: `lotr/devscripts/variant_families.txt` and `variant_creatures.txt`.

## What is still missing (every living entity drawn as Cyber in a dev client, 2026-12-24)
- **Huorns**: the trunk and leaves are real blocks, so only the face changes.
- **The Cyberman Mod's mobs** (GeckoLib): painted, but no face or 3D parts; Daleks have no head to put them on.
- **Not run together with this**: mobs on branches not merged yet. Painting needs nothing from them; a head called
  something else needs a label file.
- The ender dragon, wither, warden and elder guardian are immune.
- A gas mask needs the mouth's place in 3D: a mouth mask lies on a `UvFace`, whose `Placement` says where that is.
