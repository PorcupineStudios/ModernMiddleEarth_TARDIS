package com.porcupinestudios.lotrport.world;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.world.map.MapBiomeSource;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import com.porcupinestudios.lotrport.world.map.Roads;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringbearer.api.world.Worlds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * CI check for a new world: started with {@code -Dlotr_port.worldcheck=true} on a dedicated server with a normal world.
 * Checks the Overworld stayed vanilla, Middle-earth is the start world, and its spawn and the TARDIS crash site are there,
 * generates a chunk in every biome on the map and on a road, prints WORLDCHECK PASSED or WORLDCHECK FAILED, and stops
 * the JVM without saving (the check world is thrown away).
 */
final class WorldCheck {
    /** Holds the biome chunks so they generate side by side; never removed (the check world is thrown away). */
    private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> CHECK =
            net.minecraft.server.level.TicketType.create("lotr_port_worldcheck",
                    java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong));

    private WorldCheck() {}

    /**
     * CI runs the check as parts side by side on separate machines (-Dlotr_port.worldcheck.part=i/n, ci.sh): the biome
     * chunks (about 6 minutes in one JVM) are shared out among every part but the last, and the last does the rest.
     * Every part checks the spawn. Without the property the whole check runs.
     */
    private static final int[] PART = part(System.getProperty("lotr_port.worldcheck.part", "0/1"));

    private static int[] part(String spec) {
        String[] p = spec.split("/");
        int n = Math.max(1, Integer.parseInt(p[1].trim()));
        return new int[] {Math.floorMod(Integer.parseInt(p[0].trim()), n), n};
    }

    /** Whether this part generates the biome sample with this index. */
    private static boolean myBiome(int index) {
        return PART[1] == 1 || (PART[0] < PART[1] - 1 && index % (PART[1] - 1) == PART[0]);
    }

    static void runIfAsked(MinecraftServer server) {
        if (!Boolean.getBoolean("lotr_port.worldcheck")) {
            return;
        }
        String problem = null;
        try {
            ServerLevel me = LotrDimensions.middleEarth(server);
            if (me == null) {
                throw new IllegalStateException("no Middle-earth dimension (" + LotrDimensions.MIDDLE_EARTH.location() + ")");
            }
            BlockPos spawn = Worlds.spawn(me);
            String biome = me.getBiome(spawn).unwrapKey().map(k -> k.location().toString()).orElse("?");
            LotrPort.LOG.info("[worldcheck] seed {}, part {} of {}", me.getSeed(), PART[0] + 1, PART[1]);
            LotrPort.LOG.info("[worldcheck] start world: {}, Overworld vanilla: {}, Middle-earth spawn {} in {}",
                    Worlds.start(server).location(), !(server.overworld().getChunkSource().getGenerator()
                            .getBiomeSource() instanceof MapBiomeSource), spawn.toShortString(), biome);
            if (!(me.getChunkSource().getGenerator().getBiomeSource() instanceof MapBiomeSource)) {
                problem = "Middle-earth is not generated from the map";
            } else if (server.overworld().getChunkSource().getGenerator().getBiomeSource() instanceof MapBiomeSource) {
                problem = "the Overworld is generated from the Middle-earth map; it must stay vanilla";
            } else if (!LotrDimensions.startsInMiddleEarth(server)) {
                problem = "the start world is " + Worlds.start(server).location() + ", not Middle-earth";
            } else if (biome.contains("ocean")) {
                problem = "the world spawns in the ocean";
            } else if (spawn.getY() < me.getSeaLevel()) {
                problem = "the spawn is below sea level at y " + spawn.getY();
            } else if (Providers.startDimension(server) != LotrDimensions.MIDDLE_EARTH) {
                problem = "the TARDIS would crash in " + Providers.startDimension(server).location()
                        + ", not at the Middle-earth spawn";
            } else {
                // a player with no bed respawns at Middle-earth's spawn, not the Overworld's (api PlayerRespawnMixin)
                var t = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(server.overworld())
                        .findRespawnPositionAndUseSpawnBlock(false,
                                net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING);
                LotrPort.LOG.info("[worldcheck] bedless respawn: {} at {}", t.newLevel().dimension().location(),
                        t.pos());
                if (t.newLevel() != me || !BlockPos.containing(t.pos()).equals(spawn)) {
                    problem = "a player without a bed respawns in " + t.newLevel().dimension().location() + " at "
                            + t.pos() + ", not at Middle-earth's spawn " + spawn.toShortString();
                }
            }
            if (problem == null && PART[1] > 1 && PART[0] < PART[1] - 1) {
                problem = everyBiomeGenerates(me);
                finish(problem); // a biome part: the last part does the rest
                return;
            }
            if (problem == null && PART[1] == 1) {
                problem = everyBiomeGenerates(me);
            }
            if (problem == null) {
                problem = roadsAreLaid(me);
            }
            if (problem == null) {
                problem = keptRoadsAreBare(me);
            }
            if (problem == null) {
                problem = enclosuresAreBuilt(me);
            }
            if (problem == null) {
                problem = spiderNestIsBuilt(me);
            }
            if (problem == null) {
                problem = rivendellIsBuilt(me);
            }
            if (problem == null) {
                problem = moriaIsBuilt(me);
            }
            if (problem == null) {
                problem = goblinTownIsBuilt(me);
            }
            if (problem == null) {
                problem = oresGenerate(me);
            }
            if (problem == null) {
                problem = TreeCheck.start(me);
            }
            if (problem == null) {
                problem = StructureCheck.start(server);
                if (problem == null) {
                    return; // finishes on a later tick, once structure NPCs are in the world
                }
            }
        } catch (RuntimeException e) {
            LotrPort.LOG.error("[worldcheck] crashed", e);
            problem = e.toString();
        }
        finish(problem);
    }

    /** Prints the result and stops the JVM without saving. */
    static void finish(String problem) {
        LotrPort.LOG.info(problem == null ? "WORLDCHECK PASSED" : "WORLDCHECK FAILED: " + problem);
        // The check world is thrown away. Saving ~200 far-apart chunks on a normal stop runs the CI server out of
        // memory, so flush the log and stop the JVM without saving.
        org.apache.logging.log4j.LogManager.shutdown();
        Runtime.getRuntime().halt(0);
    }

    /**
     * Moria (the {@code lotr_port:moria} delve): its plan joins the gates, and the real chunk at the West-gate holds
     * the ithildin doors in their doorway with the passage open behind them.
     */
    private static String moriaIsBuilt(ServerLevel level) {
        var config = com.porcupinestudios.lotrport.world.delve.DelveFeature.config(level.getServer(),
                LotrPort.id("moria"));
        if (config.isEmpty()) {
            return "no configured feature lotr_port:moria";
        }
        var plan = com.porcupinestudios.lotrport.world.delve.DelveFeature.plan(level.getServer(), config.get(),
                level.getSeed());
        if (!plan.routeComplete()) {
            return "Moria's route from gate to gate is broken";
        }
        int[] door = plan.doorway("west_gate");
        level.getChunk(door[0] >> 4, door[2] >> 4);
        BlockPos at = new BlockPos(door[0], door[1] + 1, door[2]);
        String block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(at).getBlock())
                .toString();
        int in = (door[3] + 2) % 4;
        // head height three blocks in (rubble may lie on the floor)
        BlockPos behind = at.offset(com.porcupinestudios.lotrport.world.delve.DelveSpec.DX[in] * 3, 2,
                com.porcupinestudios.lotrport.world.delve.DelveSpec.DZ[in] * 3);
        level.getChunk(behind.getX() >> 4, behind.getZ() >> 4);
        boolean open = level.getBlockState(behind).isAir();
        LotrPort.LOG.info("[worldcheck] Moria: {} nodes, West-gate doorway {} holds {}, passage behind open: {}",
                plan.nodeCount(), at.toShortString(), block, open);
        if (!block.equals("lotr_port:ithildin_dwarven_door")) {
            return "the West-gate's doorway " + at.toShortString() + " holds " + block;
        }
        return open ? null : "the West-gate's passage is blocked at " + behind.toShortString();
    }

    /**
     * Goblin Town (the {@code lotr_port:goblin_town} delve): the real chunk at the Front Porch holds porch floor over
     * the open chute, and the landing at the chute's foot has its straw.
     */
    private static String goblinTownIsBuilt(ServerLevel level) {
        var config = com.porcupinestudios.lotrport.world.delve.DelveFeature.config(level.getServer(),
                LotrPort.id("goblin_town"));
        if (config.isEmpty()) {
            return "no configured feature lotr_port:goblin_town";
        }
        var plan = com.porcupinestudios.lotrport.world.delve.DelveFeature.plan(level.getServer(), config.get(),
                level.getSeed());
        int[] porch = plan.doorway("front_porch");
        int[] landing = plan.doorway("landing");
        if (porch == null || landing == null) {
            return "Goblin Town has no Front Porch or landing:\n" + plan.summary;
        }
        // the landing sits under the trap floor's middle; the floor is one block under the porch's floor level
        level.getChunk(landing[0] >> 4, landing[2] >> 4);
        BlockPos floor = new BlockPos(landing[0], porch[1] - 1, landing[2]);
        String block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(floor).getBlock())
                .toString();
        boolean armed = com.porcupinestudios.lotrport.content.goblin.GoblinTraps.armed(level, floor, 4);
        int straw = 0;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int y = landing[1]; y <= landing[1] + 3; y++) {
                    if (level.getBlockState(new BlockPos(landing[0] + dx, y, landing[2] + dz)).getBlock()
                            == com.porcupinestudios.lotrport.content.goblin.GoblinBlocks.GOBLIN_STRAW.get()) {
                        straw++;
                    }
                }
            }
        }
        LotrPort.LOG.info("[worldcheck] Goblin Town: porch floor {} holds {} (armed {}), {} straw at the landing y {}",
                floor.toShortString(), block, armed, straw, landing[1]);
        if (!block.equals("lotr_port:porch_floor")) {
            return "the Front Porch's trap floor " + floor.toShortString() + " holds " + block;
        }
        if (!armed) {
            return "the Front Porch's floor at " + floor.toShortString() + " isn't over the chute";
        }
        return straw > 0 ? null : "no straw at the chute's foot " + landing[0] + " " + landing[1] + " " + landing[2];
    }

    /** The columns {@link #everyBiomeGenerates} generated a chunk at, one per biome. */
    private static final List<int[]> BIOME_COLUMNS = new ArrayList<>();
    /** An ore placed in at least this many of the biome chunks must turn up in them at least once. */
    private static final int ORE_MIN_BIOMES = 20;

    /**
     * Counts every ore block the biomes' ore features place (rock salt, sulfur, niter, tin, silver, the gems...) in the
     * biome chunks {@link #everyBiomeGenerates} made, logs the counts, and fails on a LOTR or vanilla ore that at least
     * {@link #ORE_MIN_BIOMES} of those biomes place but none of their chunks hold (LOTR's decorator gave every biome
     * the same ores, so something that common going missing is a broken feature, target or height).
     */
    private static String oresGenerate(ServerLevel level) {
        java.util.Map<net.minecraft.world.level.block.Block, Integer> placedBy = new java.util.HashMap<>();
        // LOTR's ores (converter's ore/* features) and vanilla's must turn up; others (the half-life ores, rare by
        // design) are only logged
        java.util.Set<net.minecraft.world.level.block.Block> checked = new java.util.HashSet<>();
        for (int[] at : BIOME_COLUMNS) {
            var biome = level.getChunk(at[0] >> 4, at[1] >> 4).getNoiseBiome(at[0] >> 2,
                    LotrDimensions.surface(level, at[0], at[1]).getY() >> 2, at[1] >> 2);
            java.util.Set<net.minecraft.world.level.block.Block> here = new java.util.HashSet<>();
            for (var step : biome.value().getGenerationSettings().features()) {
                for (var placed : step) {
                    boolean lotrOrVanilla = placed.unwrapKey().map(k -> k.location().getNamespace().equals("minecraft")
                            || k.location().getPath().startsWith("ore/")).orElse(false);
                    placed.value().getFeatures().forEach(cf -> {
                        if (cf.config() instanceof net.minecraft.world.level.levelgen.feature.configurations
                                .OreConfiguration ore) {
                            ore.targetStates.forEach(t -> {
                                here.add(t.state.getBlock());
                                if (lotrOrVanilla) {
                                    checked.add(t.state.getBlock());
                                }
                            });
                        }
                    });
                }
            }
            here.forEach(b -> placedBy.merge(b, 1, Integer::sum));
        }
        java.util.Map<net.minecraft.world.level.block.Block, Long> found = new java.util.HashMap<>();
        for (var b : placedBy.keySet()) {
            found.put(b, 0L);
        }
        for (int[] at : BIOME_COLUMNS) {
            var chunk = level.getChunk(at[0] >> 4, at[1] >> 4);
            for (var section : chunk.getSections()) {
                if (section.hasOnlyAir()) {
                    continue;
                }
                section.getStates().count((state, n) -> found.computeIfPresent(state.getBlock(), (k, v) -> v + n));
            }
        }
        List<String> missing = new ArrayList<>();
        StringBuilder counts = new StringBuilder();
        placedBy.entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByKey(java.util.Comparator.comparing(
                        b -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).toString())))
                .forEach(e -> {
                    String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(e.getKey()).toString();
                    long n = found.get(e.getKey());
                    counts.append(' ').append(id).append('=').append(n).append('/').append(e.getValue());
                    if (n == 0 && e.getValue() >= ORE_MIN_BIOMES && checked.contains(e.getKey())) {
                        missing.add(id + " (placed in " + e.getValue() + " biomes)");
                    }
                });
        LotrPort.LOG.info("[worldcheck] ores in {} biome chunks (blocks found / biomes placing it):{}",
                BIOME_COLUMNS.size(), counts);
        return missing.isEmpty() ? null : "ores placed by the biomes but missing from their chunks: " + missing;
    }

    /** Generates one chunk inside every biome on the map and checks the biome is there. */
    private static String everyBiomeGenerates(ServerLevel level) {
        MapBiomeSource source = (MapBiomeSource) level.getChunkSource().getGenerator().getBiomeSource();
        MiddleEarthMap map = source.map();
        int[][] samples = map.samplePositions();
        List<String> missing = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        List<int[]> columns = new ArrayList<>();
        long start = System.nanoTime();
        for (int i = 0; i < samples.length; i++) {
            String id = map.biomes().get(i).id();
            if (samples[i] == null) {
                LotrPort.LOG.info("[worldcheck] {} is not on the map", id);
                continue;
            }
            if (!myBiome(i)) {
                continue; // another part's
            }
            // the map pixel is 128 blocks wide; rivers and border wobble can cover its centre, so look for a
            // column inside it where the biome source itself answers this biome
            int[] at = columnWithBiome(map, i, samples[i][0], samples[i][1]);
            // a biome on few pixels can have its chosen one covered (2026-11-14: moving the rivers covered wold's):
            // it only has to be found in one of its pixels
            for (int[] c : at == null ? map.pixelCentres(i, 40) : List.<int[]>of()) {
                at = columnWithBiome(map, i, c[0], c[1]);
                if (at != null) {
                    break;
                }
            }
            if (at == null) {
                missing.add(id + " (rivers or borders cover its whole pixel at " + samples[i][0] + ","
                        + samples[i][1] + ")");
                continue;
            }
            ids.add(id);
            columns.add(at);
        }
        // A ticket on every chunk first, so the world-gen workers make them all at once (one getChunk after another
        // generated them one at a time on one core: 205 chunks in 481 s on CI, 2026-11-28)
        var cache = level.getChunkSource();
        for (int[] at : columns) {
            var pos = new net.minecraft.world.level.ChunkPos(at[0] >> 4, at[1] >> 4);
            cache.addRegionTicket(CHECK, pos, 0, pos);
        }
        BIOME_COLUMNS.clear();
        BIOME_COLUMNS.addAll(columns);
        for (int c = 0; c < columns.size(); c++) {
            String id = ids.get(c);
            int x = columns.get(c)[0];
            int z = columns.get(c)[1];
            var chunk = level.getChunk(x >> 4, z >> 4);
            BlockPos pos = LotrDimensions.surface(level, x, z);
            // the chunk's stored biome, not level.getBiome, which blurs biome borders by a few blocks
            // sea pixels are a sea biome by latitude (converter/waters.py): expect the one the biome source gives there
            String want = source.biomeAtBlock(x, z).unwrapKey().map(k -> k.location().toString())
                    .filter(b -> id.equals("lotr_port:ocean") && b.endsWith("_ocean")).orElse(id);
            boolean found = chunk.getNoiseBiome(x >> 2, pos.getY() >> 2, z >> 2).unwrapKey()
                    .map(k -> k.location().toString().equals(want)).orElse(false);
            if (!found) {
                missing.add(id + " at " + x + "," + z);
            }
        }
        LotrPort.LOG.info("[worldcheck] generated {} biome chunks in {} s, missing: {}", columns.size(),
                (System.nanoTime() - start) / 1_000_000_000L, missing);
        return missing.isEmpty() ? null : "biomes not found where the map has them: " + missing;
    }

    /** A column within the sample's map pixel (searched outward from its centre) where the map gives the biome. */
    private static int[] columnWithBiome(MiddleEarthMap map, int biome, int cx, int cz) {
        int half = map.blocksPerPixel() / 2;
        for (int r = 0; r <= half; r += 8) {
            for (int dx = -r; dx <= r; dx += 8) {
                for (int dz = -r; dz <= r; dz += 8) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    int x = (cx + dx) & ~3; // biomes are stored per 4x4 column
                    int z = (cz + dz) & ~3;
                    if (map.biomeIndexAt(x, z) == biome) {
                        return new int[] { x, z };
                    }
                }
            }
        }
        return null;
    }

    /**
     * Builds the nearest enclosure of each kind to the spawn (the Shire's fenced orchards and corn fields) and checks
     * them: a fence, hedge, gate or post on 80% of the fence's dry columns, trees in orchards, corn on a third of the plot (rows).
     */
    private static String enclosuresAreBuilt(ServerLevel level) {
        MiddleEarthMap map = ((MapBiomeSource) level.getChunkSource().getGenerator().getBiomeSource()).map();
        java.util.Map<String, com.porcupinestudios.lotrport.world.map.Enclosures.Enclosure> nearest =
                new java.util.LinkedHashMap<>();
        for (int r = 0; r <= 24 && nearest.size() < 3; r++) {
            for (int i = -r; i <= r; i++) {
                for (int k = -r; k <= r; k++) {
                    if (Math.max(Math.abs(i), Math.abs(k)) != r) {
                        continue;
                    }
                    var e = map.enclosureInCellOf(i * 128, k * 128);
                    if (e != null) {
                        nearest.putIfAbsent(e.kind().name(), e);
                    }
                }
            }
        }
        if (nearest.isEmpty()) {
            return "no enclosure within 3000 blocks of the Shire's middle";
        }
        for (var e : nearest.values()) {
            for (int cx = e.minX() >> 4; cx <= e.maxX() >> 4; cx++) {
                for (int cz = e.minZ() >> 4; cz <= e.maxZ() >> 4; cz++) {
                    level.getChunk(cx, cz);
                }
            }
            int fenceColumns = 0;
            int fenced = 0;
            int inside = 0;
            int corn = 0;
            int logs = 0;
            for (int x = e.minX(); x <= e.maxX(); x++) {
                for (int z = e.minZ(); z <= e.maxZ(); z++) {
                    BlockPos top = LotrDimensions.surface(level, x, z);
                    if (e.onFence(x, z)) {
                        BlockPos ground = top.below();
                        if (!level.getBlockState(ground).getFluidState().isEmpty()) {
                            continue;
                        }
                        fenceColumns++;
                        for (int dy = -3; dy <= 3; dy++) {
                            BlockState b = level.getBlockState(top.above(dy));
                            if (b.getBlock() instanceof net.minecraft.world.level.block.FenceBlock
                                    || b.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock
                                    || b.is(net.minecraft.tags.BlockTags.LEAVES) || b.is(Blocks.OAK_LOG)) {
                                fenced++;
                                break;
                            }
                        }
                        continue;
                    }
                    inside++;
                    for (int dy = -12; dy <= 2; dy++) {
                        BlockState b = level.getBlockState(top.above(dy));
                        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
                        if (id.equals("corn_stalks")) {
                            corn++;
                            break;
                        }
                        if (b.is(net.minecraft.tags.BlockTags.LOGS)) {
                            logs++;
                            break;
                        }
                    }
                }
            }
            LotrPort.LOG.info("[worldcheck] enclosure {} at {},{} ({}x{}, level {}): fence {}/{}, corn {}/{}, "
                    + "columns with logs {}", e.kind().name(), e.minX(), e.minZ(), e.sizeX(), e.sizeZ(), e.level(),
                    fenced, fenceColumns, corn, inside, logs);
            if (fenceColumns > 0 && fenced < fenceColumns * 0.8) {
                return "enclosure " + e.kind().name() + " at " + e.minX() + "," + e.minZ() + " is fenced on only "
                        + fenced + " of " + fenceColumns + " columns";
            }
            // rows every other column (row_spacing 2) and the headland: a little under half the columns hold corn
            if (e.kind().name().contains("corn") && corn < inside / 3) {
                return "corn field at " + e.minX() + "," + e.minZ() + " has corn on " + corn + " of " + inside;
            }
            if (e.kind().name().contains("orchard") && logs == 0) {
                return "orchard at " + e.minX() + "," + e.minZ() + " has no trees";
            }
        }
        return null;
    }

    /**
     * Builds the spider nest nearest the Forest Gate (lairs are seeded: it is somewhere else in every world) and checks
     * its core: webs, at least as many egg sacs as kill it, and the nest biome round it.
     */
    /**
     * Rivendell (docs/plans/rivendell.md) in real chunks: the Last Homely House's arcaded bridge stands over the
     * terrace stream, the stream holds water, and the first fall off the rim pours a column of water 15 or more high.
     */
    private static String rivendellIsBuilt(ServerLevel level) {
        MiddleEarthMap map = ((MapBiomeSource) level.getChunkSource().getGenerator().getBiomeSource()).map();
        var l = map.landmarks().named("rivendell");
        var site = com.porcupinestudios.lotrport.world.structure.LandmarkSite.site("rivendell", "homely_house");
        if (l == null || site == null) {
            return "no Rivendell landmark or Last Homely House site in map.json";
        }
        double[] bridge = com.porcupinestudios.lotrport.world.structure.LandmarkSite.frame(l, site, 0, 14);
        int bx = (int) Math.floor(bridge[0]);
        int bz = (int) Math.floor(bridge[1]);
        for (int cx = (bx >> 4) - 2; cx <= (bx >> 4) + 2; cx++) {
            for (int cz = (bz >> 4) - 2; cz <= (bz >> 4) + 2; cz++) {
                level.getChunk(cx, cz);
            }
        }
        int elven = 0;
        BlockPos top = LotrDimensions.surface(level, bx, bz);
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = -4; dy <= 8; dy++) {
                    var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                            .getKey(level.getBlockState(top.offset(dx, dy, dz)).getBlock());
                    elven += id.getPath().contains("high_elven") ? 1 : 0;
                }
            }
        }
        double[] stream = com.porcupinestudios.lotrport.world.structure.LandmarkSite.frame(l, site, 0, 32);
        int water = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                water += level.getBlockState(new BlockPos((int) Math.floor(stream[0]) + dx, l.terraceWaterY(),
                        (int) Math.floor(stream[1]) + dz)).getFluidState().isEmpty() ? 0 : 1;
            }
        }
        var falls = l.falls((x, z) -> (int) Math.floor(map.mapHeightAt(x, z)));
        var fall = falls.stream().filter(f -> f.kind() == com.porcupinestudios.lotrport.world.map.Landmarks.FallKind.RIM)
                .findFirst().orElse(null);
        if (fall == null) {
            return "Rivendell has no falls";
        }
        double[] lip = fall.lip();
        int lx = (int) Math.floor(lip[0]);
        int lz = (int) Math.floor(lip[1]);
        for (int cx = (lx >> 4) - 2; cx <= (lx >> 4) + 2; cx++) {
            for (int cz = (lz >> 4) - 2; cz <= (lz >> 4) + 2; cz++) {
                level.getChunk(cx, cz);
            }
        }
        int column = 0;
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                int run = 0;
                for (int y = level.getMaxBuildHeight() - 400; y > 40; y--) {
                    boolean wet = !level.getBlockState(new BlockPos(lx + dx, y, lz + dz)).getFluidState().isEmpty();
                    run = wet ? run + 1 : 0;
                    column = Math.max(column, run);
                }
            }
        }
        LotrPort.LOG.info("[worldcheck] Rivendell: {} high-elven blocks round the bridge at {},{}; {} of 25 terrace "
                + "stream columns wet; the fall at {},{} pours {} high", elven, bx, bz, water, lx, lz, column);
        if (elven < 20) {
            return "no Last Homely House bridge at " + bx + "," + bz + " (" + elven + " high-elven blocks)";
        }
        if (water < 5) {
            return "the terrace stream at " + (int) stream[0] + "," + (int) stream[1] + " is dry";
        }
        return column >= 15 ? null : "the fall at " + lx + "," + lz + " pours only " + column + " high";
    }

    private static String spiderNestIsBuilt(ServerLevel level) {
        MiddleEarthMap map = ((MapBiomeSource) level.getChunkSource().getGenerator().getBiomeSource()).map();
        BlockPos gate = map.blockOfPixel(1310, 655);
        com.porcupinestudios.lotrport.world.map.Lairs.Lair best = null;
        for (int dx = -6000; dx <= 6000; dx += 256) {
            for (int dz = -6000; dz <= 6000; dz += 256) {
                for (var l : map.lairsInCellsOf(gate.getX() + dx, gate.getZ() + dz)) {
                    if (best == null || l.distance(gate.getX(), gate.getZ()) < best.distance(gate.getX(), gate.getZ())) {
                        best = l;
                    }
                }
            }
        }
        if (best == null) {
            return "no spider nest within 6000 blocks of the Forest Gate";
        }
        int core = best.kind().core();
        for (int cx = (best.x() - core) >> 4; cx <= (best.x() + core) >> 4; cx++) {
            for (int cz = (best.z() - core) >> 4; cz <= (best.z() + core) >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
        int webs = 0;
        int sacs = 0;
        for (int x = best.x() - core; x <= best.x() + core; x++) {
            for (int z = best.z() - core; z <= best.z() + core; z++) {
                BlockPos top = LotrDimensions.surface(level, x, z);
                for (int dy = -24; dy <= 12; dy++) {
                    BlockState b = level.getBlockState(top.above(dy));
                    webs += b.is(Blocks.COBWEB) ? 1 : 0;
                    sacs += b.is(com.porcupinestudios.lotrport.lair.EggSacBlock.BLOCK.get()) ? 1 : 0;
                }
            }
        }
        String biome = level.getBiome(LotrDimensions.surface(level, best.x(), best.z())).unwrapKey()
                .map(k -> k.location().toString()).orElse("?");
        LotrPort.LOG.info("[worldcheck] spider nest at {},{}: {} webs, {} egg sacs, biome {}", best.x(), best.z(), webs,
                sacs, biome);
        int deadAt = com.porcupinestudios.lotrport.lair.LairLife.settings(best.kind()).deadAt();
        if (webs < 30 || sacs < deadAt) {
            return "spider nest at " + best.x() + "," + best.z() + " has " + webs + " webs and " + sacs + " egg sacs";
        }
        if (!biome.equals("lotr_port:mirkwood_spider_nests")) {
            return "spider nest at " + best.x() + "," + best.z() + " stands in " + biome;
        }
        return null;
    }

    /** Generates chunks on the first few roads and checks road blocks were laid. */
    private static String roadsAreLaid(ServerLevel level) {
        Roads roads = Roads.get();
        LotrPort.LOG.info("[worldcheck] {} road segments", roads.segmentCount());
        int tried = 0;
        for (Roads.Segment s : roads.segments()) {
            if (tried++ >= 40) {
                break;
            }
            int x = (int) Math.floor((s.x1() + s.x2()) / 2);
            int z = (int) Math.floor((s.z1() + s.z2()) / 2);
            level.getChunk(x >> 4, z >> 4);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos top = LotrDimensions.surface(level, x + dx, z + dz).below();
                    BlockState state = level.getBlockState(top);
                    Roads.Style style = roads.style(level.getBiome(top).unwrapKey()
                            .map(k -> k.location().toString()).orElse(""));
                    String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                    if (style != null && (style.top().stream().anyMatch(p -> p.block().equals(id))
                            || style.slab().stream().anyMatch(p -> p.block().equals(id))
                            || id.equals(style.deck()) || id.equals(style.edge()))) {
                        LotrPort.LOG.info("[worldcheck] road found at {}", top.toShortString());
                        return null;
                    }
                }
            }
        }
        return "no road blocks found on " + tried + " road segments";
    }

    /**
     * Roads LOTR kept in repair (repair 1) hold no plants: the vegetation's grass and flowers are cleared off them by
     * {@code lotr_port:road_verge}. Checks the road columns round the middle of the first 40 segments.
     */
    private static String keptRoadsAreBare(ServerLevel level) {
        Roads roads = Roads.get();
        int tried = 0;
        int columns = 0;
        for (Roads.Segment s : roads.segments()) {
            if (tried++ >= 40) {
                break;
            }
            int x = (int) Math.floor((s.x1() + s.x2()) / 2);
            int z = (int) Math.floor((s.z1() + s.z2()) / 2);
            level.getChunk(x >> 4, z >> 4);
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    int cx = x + dx;
                    int cz = z + dz;
                    if (!com.porcupinestudios.lotrport.world.feature.RoadFeature.onRoad(roads, cx, cz)) {
                        continue;
                    }
                    BlockPos at = new BlockPos(cx, level.getHeight(
                            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz), cz);
                    BlockState ground = level.getBlockState(at.below());
                    Roads.Style style = roads.style(level.getBiome(at.below()).unwrapKey()
                            .map(k -> k.location().toString()).orElse(""));
                    if (style == null || style.repair() < 1 || !ground.getFluidState().isEmpty()) {
                        continue;
                    }
                    columns++;
                    BlockState above = level.getBlockState(at);
                    if (above.getBlock() instanceof net.minecraft.world.level.block.BushBlock
                            || above.is(net.minecraft.tags.BlockTags.FLOWERS)) {
                        return "a plant (" + above + ") stands on a kept road at " + at.toShortString();
                    }
                }
            }
        }
        LotrPort.LOG.info("[worldcheck] {} kept road columns are bare", columns);
        return null;
    }
}
