# Nature spren (biome refinement loop, pass 21, 2026-12-21)

Roshar's small spren drawn to the world itself, as glowing particles round the player (client only; no entities).

| Spren | Canon (Coppermind, paraphrased) | Here |
|---|---|---|
| Lifespren | tiny glowing green specks drifting round living plants, zigzagging up and falling | green motes over or beside any plant in tag `lifespren_plants` (Roshar's plants and every leaf block), day and night, bobbing and rising |
| Windspren | usually streams or ribbons of light riding the wind; can change shape; gather at a highstorm's front | pale rippling ribbons streaking along the wind under open sky once it blows 6 m/s or more, commoner the stronger it blows |
| Rainspren | glowing blue, candle-like, ankle-high, a single eye near the top; stand still in the rain, often in puddles | blue candles standing on open ground in rain |

Code: `spren/NatureSpren` (particle types, the pure `pick` rule), `client/NatureSprenFx` (sampling and drawing). Numbers:
`assets/stormlight_archive/spren/nature.json` (client resource pack, so `F3+T` reloads it). GameTest
natureSprenChooseTheirPlaces. Shots: devscripts/nature_spren_shots.txt.

Not built yet: windspren crowding a highstorm's front and other shapes (leaves, small figures); rainspren preferring puddles
and their melting look; lifespren gathering after a highstorm and thinning in towns; other nature spren (flamespren in
fires, rotspren on wounds and rot, gloryspren, creationspren, painspren, fearspren) belong with combat and crafting.
