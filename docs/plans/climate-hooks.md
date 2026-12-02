# Climate hooks: what the weather and the seasons reach (2026-12-02)

Nora (2026-12-02): "Expand this, look for things that should be hooked into climate, weather, and insulation. Look
into all the biomes, research LOTR weather, armor sets, etc etc". The design principle still holds: weather gates
progress and is deadly only in the danger zones (the Misty Mountains, the Harad deserts, Mount Doom;
`lotr/docs/temperature.md`).

## Research: Middle-earth's weather in the books

| What | Source | Hook |
|---|---|---|
| The Fell Winter (TA 2911): the Brandywine froze, white wolves crossed into the Eastfarthing | Appendix B; [Tolkien Gateway](https://tolkiengateway.net/wiki/Fell_Winter_(Third_Age)), [White Wolves](https://tolkiengateway.net/wiki/White_Wolves) | Hard winters (built): rivers freeze by the model's temperature. White wolves: not yet (no wolf NPC) |
| The Long Winter (TA 2758-59): snow for five months, thousands of hobbits died, the Days of Dearth after | Appendix A/B; [Tolkien Gateway](https://tolkiengateway.net/wiki/Long_Winter) | Hard winters (built); a famine (crops stand still in the cold, built) |
| Caradhras the Cruel: the snowstorm on the Redhorn Gate turned the Fellowship back | FotR II 3 | Misty Mountains blizzard boost and danger zone (built) |
| Miruvor, "fragrant and warm", kept the hobbits from the snow's deadly drowsiness | FotR II 3; [readifyai summary](https://readifyai.com/en/books/The%20Lord%20of%20the%20Rings/wiki/Miruvor) | Miruvor warms the body at once and for minutes (built) |
| Lórien's cloaks: light, "warm enough or cool enough at need", hiding their wearers | FotR II 8; [Tolkien Gateway](https://tolkiengateway.net/wiki/Elven_cloak) | Galadhrim cloak set: 5 cold, 5 heat, keeps off 80% of the rain (built) |
| The Lossoth of Forochel: snow houses, bone skates, fear of the Witch-king's frost | Appendix A; [Tolkien Gateway](https://tolkiengateway.net/wiki/Lossoth) | Snow shelters (not yet); Forodwaith blizzards (built) |
| Fangorn's "stuffy" air; Mirkwood's still, dark, close air (The Hobbit) | TT III 4; Hobbit 8 | Still air under the great forests (built: `biome_weather` wind) |
| The Dead Marshes' mists and the Barrow-downs' fog | TT IV 2; FotR I 8 | Fog over the marshes and the downs (built: `biome_weather` fog) |
| The wind over Rohan's plains | TT | Rohan, the Wold, the Eastemnet: windier (built) |
| Thunder-battles of stone-giants in the Misty Mountains | Hobbit 4 | Summer thunderstorms over high ground (model); giants not yet |
| The Darkness out of Mordor; the great wind after Sauron's fall | RotK | The Darkness (built); the wind (not yet) |
| Longbottom leaf, grown in the warm Southfarthing | Prologue | Pipeweed wants warmth (built: crops) |

## Armour sets

Every one of the mod's 64 armour sets now has its own insulation (`temperature/insulation.json`; a GameTest fails if
a set is added without one). Reasons by kind: fur and the northern sets (Angmar, Gundabad) warm and hot in summer;
heavy plate (Gondor, Uruk, Black Uruk, Morgul, Black Númenórean) a little warm and worse in heat, bronze worst;
quilted and woollen sets of the hill folk (Lamedon, Pinnath Gelin, Rhûn) warm without the heat penalty; the
southern sets (Umbar, the Gulf, Harnennor, the Corsairs) cool. Waterproofing (`rain`) for oiled leather, the
rangers' cloaks and Lórien's.

## Races

What a race bears without gear (`races` in `insulation.json`): Elves 3 cold, 2 heat (Legolas walked on the snow of
Caradhras); Dwarves 2 cold, 3 heat (forges and deep halls); Hobbits 1 cold (hardy, hairy-footed); Men none; Orcs
and goblins at home in the cold of their mountains, worse in heat; Uruks bred to bear the sun.

## Hooks built

- **Food and drink** (`temperature/consumables.json`): miruvor, hot stews and soups warm; melon soup, the waterskin
  and water cool; ale, mead, cider and wine feel warm while the body loses heat faster (real: alcohol widens the
  skin's vessels).
- **Lights and fires** (`heat_sources.json`): the beacons of Gondor, torches of every people, chandeliers (by
  pattern), candles; Minas Morgul's pale lights chill.
- **Crops** (`season/crops.json`): each crop grows between its base and its limit temperature, fully in its best
  band, by the weather model at the crop; greenhouses and fires help.
- **Hard winters** (`weather/settings.json`): a Fell Winter (6% of winters, 9 C colder at midwinter, more northward)
  or a hard one (20%, 4 C), the same for the same world, so time travel sees the same winters.
- **The lands' own weather** (`biome_weather`): still forest air, marsh and barrow fog, windy plains; and climates
  set right where the biomes' vanilla temperature was wrong (`biome_temperature`: Mordor, the Dead Marshes, the
  Field of Celebrant, the Old Forest, Eriador, Dunland).

## 2026-12-02, second round
Rivers and lakes freeze by a frost index (the Brandywine only in hard winters), a rare extreme winter that kills in
the cold anywhere, and rooms by flood fill with leak detection (research and numbers: `lotr/docs/temperature.md`,
`lotr/docs/seasons.md`). Wolves wait (Nora: "wait on wolves").

## Next

- White wolves (and wargs) out of the north in a Fell Winter, over frozen rivers.
- Colonists and NPCs feeling the cold: colonies need fuel and warm houses in winter, rations by season
  (`colonist_ration`), sleep near a hearth.
- Tents and bedrolls warming a camp (snow houses work now: snow blocks insulate a room).
- Rooms for crops (greenhouses by the room, not only the roof) and for colony houses.
- Mounts: horses slowed by deep snow, camels bearing Harad's heat.
- Rohan's rain shadow (`lotr/docs/weather.md`).
- The great wind after the Ring's fall; the stone-giants' thunder-battle.
- A Serene Seasons bridge so other mods read our season.
