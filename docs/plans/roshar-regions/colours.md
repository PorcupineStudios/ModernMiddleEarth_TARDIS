# Roshar's colours: the rules

2026-12-24. Up to pass 192 each biome's ground was picked by eye and by lore, one biome at a time. Scored together, 123 of
169 land biomes broke at least one rule below. The common faults:

- **One crem for every land.** The same mauve-brown lay on yellow sandstone, white diorite and blue shale, 30 to 41
  steps of lightness away from them.
- **Hard blotches.** White calcite on grey stone, cream sand on brick red, dark mud on sandstone, each with a sharp edge.
- **Loud ground.** Yellow, orange and red terracotta and red sand, some of vanilla's strongest colours, over a fifth to
  a third of the floor. Strong colour works on small things (a flower, a shell) and tires the eye on large ones.
- **Loud plants everywhere.** Orange stormlichen covered about a third of the ground in several grey highlands.
- **Patches that weren't there.** Gravel on stone, tuff on tuff, granite on granite, smooth sandstone on sandstone.

## The rules
`stormlight_archive/tools/biome_colours.py` reads the finished surface rules, biome files and textures. Colours are CIE
Lab; differences are CIEDE2000. The limits sit where the approved Shattered Plains palette passes.

| Rule | Limit | Why |
|---|---|---|
| Ground step | touching grounds at most 22 apart in lightness (snow and ice excepted) | more reads as a blotch |
| Ground hue | touching grounds at most 21 apart in hue difference (delta H) | rust on tan is fine, rust on lichen green is not |
| Ground clash | touching grounds at most 21 apart overall (CIEDE2000) | too many differences at once |
| Orange earth | brown earth over 20 in strength never touches a clean grey | the grey makes the eye see it as orange; put dripstone between them |
| Ground blend | touching grounds at least 4 apart | a patch nobody can see is wasted |
| Loud ground | ground over a tenth of the floor at most 31 in strength (chroma) | strong colour is for accents |
| Loud plants | plants over 45 in strength on at most 8% of the floor | the accent of a 60-30-10 palette |
| Lost plants, grass | a plant or stonegrass at least 8 from the main ground | it has to be seen |
| Twins | map neighbours at least 3 apart over the whole palette; sub-biomes too, unless trees, rocks or buildings differ | a border should show |

The script measures the floor, stonegrass and plant patches. It doesn't measure trees, towns, sky or fog: look at those
in the portraits.

## How to fix a clash
- **Step it.** `GROUND_PATCH` and `VARIANT_PATCH` take a list from the patch's middle outwards, so calcite meets andesite
  through a ring of diorite, and Azir's sand meets its red stone through loess and granite.
- **Pick the crem.** `CREM_KIND` says how crem lies in a land: worked into loess on the sandstone, in Marat, in Steen and
  round the Purelake, washed into clay in Kharbranth and Thaylenah, broken into gravel by the Frostlands' cold,
  ground to tuff on the Storm Barrens and the Reshi isles, fresh elsewhere. Hardened crem met the numbers on pale and grey rock but looked pink there, so it stays on the Plains and
  in a few sub-biomes.
- **Use loess.** `loess` is new: crem dust and sand carried and laid down by the wind, tan and soft. The block is ours;
  real loess forms the same way, and Roshar has the wind for it.
- **Mute the plant, keep its hue.** Change its ramp in `RAMPS`: stormlichen is now ochre, goldgrass a dry gold.
- **Leave vanilla's moss out.** Its lime green is louder than anything in Roshar. Use `rock_moss` and the thin
  `rock_moss_carpet`.
- **Look at it afterwards.** Brown earth passed the lightness rule on clean grey stone and still looked orange in the
  game; that is how the orange earth rule came about. Shoot the biome with `devscripts/biome_portraits_*.txt`.
