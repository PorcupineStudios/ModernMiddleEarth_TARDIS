# TARDIS: room and corridor themes
Read when: the blocks added rooms, shells, corridors and ducts are built from per interior version, theme files
(`tardis/theme/`), restyling a built interior (`interior/Themes`, `interior/ThemeProcessor`, `progression/RoomTheme`).

- Kayla 2026-12-17: "each theme to have its own room and corridor theme included ... some blocks be analogous with
  each other so its a simple 1 for 1 swap rather than a complete custom design for each theme. with some overrides in
  place so we have the option to have fully custom room themes if we decide to build it later".
- **Slots**: the base theme (tuning `interior.base_theme`, `tardis_rb:standard`) names a block per slot (`wall`,
  `floor`, `floor_stairs`, `frame`, `frame_slab`, `frame_stairs`, `light`, `grating`, `grille`, `bars`, `lamp`,
  `wood_floor`, `wood_beam`, `stone_floor`, `stone_wall`). Room templates and the hull (`interior.hull`, a shell's own
  hull) are built in those blocks. Another theme's `blocks` gives its block for some slots; as anything is placed,
  each base block is swapped for that theme's block of its slot (template rooms through `ThemeProcessor`, the
  processor type `tardis_rb:room_theme`, usable in a pack's own structures). Properties (facing, half, waterlogged,
  a catwalk's sides) carry over where the new block has them and the theme's state doesn't set them
  (`"minecraft:waxed_copper_bulb[lit=true]"` keeps `lit`). Slots a theme leaves out stay as built. `parent` inherits.
  A new slot only needs adding to `standard.json`; a block may fill one base slot only (validator).
- **Overrides**: `rooms` (room id -> structure) is a theme's own design of one room, placed as it is, no swap; it
  must be the size of the room's template (else a warning and the swap is used), so rooms stay put when the theme
  changes. `hull` (a whole Hull) is used as given for the theme's corridors, shells and ducts.
- **Which theme**: asked per part (`Themes.room(id)`, `Themes.CORRIDORS`) like the console's styles: registered
  `Themes.Resolver`s first (a patchwork resolver can answer each room differently), else the console room version's
  `theme` (tuning `interior.versions`: original -> standard, broken -> wreck, create -> create), else the base theme.
- **Kept**: each placed room's `theme` (unset = base: rooms from before themes); the corridors' in module data
  `tardis_rb:themes` / `corridors`. `Themes.restyle` brings every part to the wanted theme in place: template cells
  whose block is still the old theme's become the new theme's (turned with the room), hull cells by part (wall to
  wall, light to light); player-placed or changed blocks stay. Runs before a room is added, before the Architect
  applies, and after the Regenerator applies a version. One go per change, no tick budget yet (a megastructure is
  ~1M cells to look at).
- Protection, the Architect's room-floor check and the Regenerator's "ours" all read blocks as built in the part's
  theme (`Themes.Applied.expected`, `hull`; `Themes.allHullBlocks`).
- Shipped: `standard`, `create` (Create room palette: weathered iron, industrial iron, cut andesite, brass bars, lit
  copper bulbs), `wreck` (standard with cracked stone, raw wood; placeholder). No custom rooms yet.
- Test: `gametest/ThemeTests` (Create version builds library + closet in Create blocks, protected; back to
  original restyles in place, a player's block stays).
