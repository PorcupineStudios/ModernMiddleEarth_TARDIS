# Body temperature, wind and the dangers of the weather (2026-12-02)

Nora (2026-12-02): "blizzards arent just snow, it should have massive gameplay ramifications such as wind blowing your
character (doing simplified cheap raycasts detecting if you're exposed to wind) research real blizzard dangers from
real mountains ... add player temperature and temperature effects. Add insulation properties to existing LOTR armor
where applicable (eg. Fur armor) add heat sources to blocks like campfires and lit furnaces. Research how other mods
handle temperature. I want a living dynamic middle-earth".

## Research
- **Other mods.** Tough As Nails: five temperature tiers (icy to hot), armour and thermoregulators. Cold Sweat: a
  world temperature from the biome adjusted for altitude, time, season, shade and water, a body temperature driven
  toward it, insulation per armour item, hearths; its addon Bed of Nails counts weather, water and nearby blocks and
  gives metal armour negative insulation. Built here the same way, but the air temperature is the weather model's.
- **Real blizzards.** Hypothermia (cold, wet and wind drain body heat, and it can end in unconsciousness and death);
  wind chill (the cooling of wind on skin: -19 C in an 18 m/s wind feels about -35 C by the index, and the 1996 Everest
  storm was estimated near -49 C); frostbite; whiteouts (people lost going short distances); avalanches, most common
  during and right after a storm; weather turning fast. On foot, walking is hard from about 17-20 m/s (Beaufort 8) and
  people are blown over from about 25 m/s.

## What is built (`survival/`)
- **Felt temperature** (`BodyTemperature.felt`, each second): the model's air temperature where the player stands
  (`season/Seasons.temperature`; outside Middle-earth the biome's, x22 - 3, with a day/night swing); +`sun` in full
  sun (less under cloud); under a roof pulled toward `shelter_temp` (`shelter_pull`), in caves toward `cave_temp` by
  depth; wind chill by the index (`windChill`, Environment Canada / NWS) on the wind times **exposure**
  (`WindExposure`: three short rays upwind from body and head, the share that reach open air); wet clothes
  (`wet_chill` x wetness: rain on an exposed player wets, water soaks, it dries over `wet_dry_seconds`, faster by a
  fire); in water, the water's temperature drawing heat `water_chill` times faster; plus **heat sources** near
  (`heat_sources.json`: campfire, fire, lava, magma, lit furnaces, smokers and blast furnaces, torches, lanterns,
  LOTR's hearth, hobbit oven, forges and fires; ice and packed snow chill a little; each `heat` C falling to 0 at
  `radius`, `lit` ones only while lit).
- **Insulation** (`insulation.json`): points for a full set by LOTR set (the longest set name the item id starts with,
  so `fur_hat`, `ranger_hood`, `harad_robe_shoes` count), shared by slot (`pieces`). Fur 9 cold / -3 heat; hides,
  rangers' and Dunlendings' cloaks and wool warm; Harad robes, kaftans, nomads' and Morwaith cool; elven gear a little
  of both; dwarven and other plate a little worse in heat (`default` 1 / -1); vanilla leather by item.
- **Body** (`Body` attachment: core C and wetness, saved with the player, reset on death): outside the comfort band
  (`comfort_low` - cold insulation x `insulation_degrees` to `comfort_high` + heat insulation x it) the core drifts
  by `cold_rate` / `heat_rate` per degree per second; inside it recovers (`recover_rate`, faster by a fire). Creative
  and spectator stay at 37.
- **Effects** (`levels`): under 36 shivering (food burns); under 35 hypothermia (slowness, mining fatigue); under 33
  severe (slowness II, weakness, vanilla's frost creeping over the screen); under 31.5 freezing damage. Over 37.8
  sweating; over 38.6 heat exhaustion (weakness, hunger); over 39.5 heat stroke (nausea, slowness); over 40.6 damage.
- **Deep snow** slows walking (`deep_snow_layers` layers at the feet, more on a full block of snow).
- **The wind's push** (`client/WindPush`, client config `survival.windPush`): above `from` (12) m/s the wind where you
  stand (the model's, with the ground's crests and passes: `weather/TerrainWind`) pushes you downwind by `k` x the
  excess squared (wind force goes with speed squared), times exposure and gusts; sneaking braces (`sneak`), in the
  air you are pushed more (`air`). Data `wind_push` in `storm_style.json`.
- **HUD** (`client/TemperatureHud`): a thermometer left of the hotbar (31-41 C, blue-white-red, a mark at 37, an arrow
  while the felt temperature is outside the comfort band, a blue bar for wetness), frost creeping in at the screen's
  edges as the body cools, a red haze as it overheats.
- `/lotr_temperature`: the body, what you feel and why (air, wind chill and wind, exposure, wetness, heat), your
  insulation. Common config `survival.temperature`.
- GameTests `SurvivalTests` (batch `survival`): the wind chill index (-19 C at 18 m/s is -35.5 C), fur and plate
  insulation (fur 9 cold, Gondorian plate -1 heat), a campfire's heat lit and out (+10.7 C at two blocks), a wall's
  shelter (exposure 1 in the open, 0 behind it), snow stacking past a full block, the thaw's rate.
- Seen headless: unprotected on the Misty Mountains' highest peak in a 28 m/s blizzard (-58 C air), the felt
  temperature -85 C (wind chill -31, 67% exposed), the body at 33.6 C after a minute, the thermometer and frost.

## Design principle (Nora, 2026-12-02)
"weather and temperature should be used as progression gates but not be unforgiving or actively dangerous in most
areas. Eg. The shire's winter shouldn't typically be deadly, maybe cold enough for hunger to go down faster due to
shivering, or a maximum HP penalty. The danger zones are misty mountains and harad desert and mount doom currently."
- **Danger zones** (`danger_zones` in `temperature/settings.json`: the Misty Mountains, the Harad deserts, Gorgoroth
  and Udûn round Mount Doom): only there do cold and heat slow, weaken, freeze and hurt, and avalanches strike at full
  force. Warm gear (fur) and cool gear (robes), and fire, are what open them up.
- **Everywhere else** the body stays between `safe_min` (35 C) and `safe_max` (38.5 C): shivering and sweating burn food,
  and a chilled (under 35.5) or overheated (over 38.3) body loses `cold_health` (4) or `heat_health` (2) maximum
  health until it warms or cools (an attribute modifier, removed again). No slowness, freezing or damage.
- **Mount Doom's heat**: `volcano_heat` (25 C) at the mountain, falling to nothing at `volcano_radius` (2500 blocks),
  added to what you feel.

## Avalanches (`survival/Avalanches`)
Most come during and just after a storm, when new snow lies deep on a steep slope, and most are set off by the people
on them. A player (not creative) on snow at least `avalanche_trigger_depth` (6) layers deep, where the ground drops at
least `avalanche_trigger_drop` (3) blocks within five downhill, may set one off: `avalanche_chance` (0.02) a second,
scaled by the depth and the drop, x `avalanche_fresh` (4) while it snows or thaws (above -1 C), x
`avalanche_safe_factor` (0.3) outside the danger zones. The slab within `avalanche_release_radius` (5) upslope breaks
away down to `avalanche_keep_layers` and runs down the steepest way (`downhill`: the lowest of 16 points round the
front, the course kept 60%), speeding up on steep ground and slowing where it levels out (`avalanche_friction`),
gathering two layers a column across `avalanche_width` (5); whoever it meets is carried off and struck (on first
contact, then every half second; `avalanche_damage` x its size, x the safe factor and never to death outside the
danger zones); snow dust and rumbling as it goes. Where it stops it lays what it carried as a mound, deepest in the
middle, burying whoever is there. Numbers in `data/<ns>/season/settings.json`; ops `/lotr_avalanche [layers]`.
GameTest `avalanchesRunDownAndBury` (batch `avalanche`: it builds a 22-block ramp beyond its own plot): 720 layers
broke away, ran 65 blocks in 81 ticks, hit the pig at the foot, laid 710 layers below. Set off in the headless client
on the Misty Mountains' highest peak (the shots faced uphill, so the run isn't seen in them).

## Gear, races, food and lights (2026-12-02; `docs/plans/climate-hooks.md`)
- Every armour set rated (GameTest `everyArmourSetIsRated`); `rain` in a set or item: the share of the rain a full
  set keeps off (wetting slows by it). Lórien's cloaks 5 cold and 5 heat, 80% of the rain.
- `races` in `insulation.json`: points a race bears without gear (`player/Races.of`).
- `consumables.json`: `warm` C felt for `seconds`, `core` at once (`toward_normal`: only toward 37), `loss` x the
  cold's pull on the body for `seconds` (alcohol). Saved on the body (`Body.warm`, `loss`; optional fields, old
  saves load). `/lotr_temperature` shows them. GameTest `miruvorWarmsAndAleDeceives`.
- Heat sources by pattern (`*` anywhere: `lotr_port:*_chandelier`); Morgul's lights chill. GameTest
  `lotrLightsWarmOrChill`.

## Not yet
Frostbite of the hands (slower work), shelter you build (snow houses, tents), NPCs and colonists feeling the cold, a
whiteout's disorientation beyond what the fog does.
