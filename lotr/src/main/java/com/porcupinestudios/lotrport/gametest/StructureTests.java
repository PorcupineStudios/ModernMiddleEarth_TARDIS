package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.world.structure.LotrStructure;
import com.porcupinestudios.lotrport.world.structure.LotrStructurePiece;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * LOTR structures are placed as LOTR's decorator placed them and never stand in each other: every LOTR structure is
 * planned over a square of Shire chunks (off the axes, where LOTR builds nothing), without generating them. Logs, per
 * structure, how many stood against how many LOTR would have built there (its rolls times the share that stood in
 * LOTR, {@link LotrStructure#expected}).
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StructureTests {
    /** Chunks from the map origin (in the Shire) to the square's corner, and its side. */
    private static final int FROM = 3;
    private static final int SIDE = 32;
    private static final long SEED = 12345L;

    private StructureTests() {}

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void lotrStructuresNeverOverlap(GameTestHelper helper) {
        MiddleEarthTests.Terrain terrain = MiddleEarthTests.middleEarth(helper);
        MinecraftServer server = helper.getLevel().getServer();
        Map<LotrStructure, String> lotr = new LinkedHashMap<>();
        for (Map.Entry<ResourceKey<Structure>, Structure> e : server.registryAccess()
                .registryOrThrow(Registries.STRUCTURE).entrySet()) {
            if (e.getValue() instanceof LotrStructure l) {
                lotr.put(l, e.getKey().location().getPath());
            }
        }
        helper.assertTrue(!lotr.isEmpty(), "no LOTR structures are registered");
        List<LotrStructure.Placed> placed = new ArrayList<>();
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, Double> expected = new TreeMap<>();
        long t0 = System.nanoTime();
        for (int cx = FROM; cx < FROM + SIDE; cx++) {
            for (int cz = FROM; cz < FROM + SIDE; cz++) {
                Structure.GenerationContext ctx = new Structure.GenerationContext(server.registryAccess(),
                        terrain.generator(), terrain.source(), terrain.random(), server.getStructureManager(), SEED,
                        new ChunkPos(cx, cz), terrain.heights(), b -> true);
                for (Map.Entry<LotrStructure, String> s : lotr.entrySet()) {
                    double e = s.getKey().expected(ctx);
                    if (e > 0) {
                        expected.merge(s.getValue(), e, Double::sum);
                    }
                    LotrStructure.Placed p = s.getKey().place(ctx);
                    if (p != null) {
                        placed.add(p);
                        counts.merge(s.getValue(), 1, Integer::sum);
                    }
                }
            }
        }
        LotrPort.LOG.info("[structures] {} placed in {} Shire chunks in {} ms, LOTR {}", placed.size(), SIDE * SIDE,
                (System.nanoTime() - t0) / 1_000_000,
                String.format("%.1f", expected.values().stream().mapToDouble(Double::doubleValue).sum()));
        for (String id : new TreeSet<>(lotr.values())) {
            if (counts.containsKey(id) || expected.containsKey(id)) {
                LotrPort.LOG.info("[structures]   {}: placed {}, LOTR {}", id, counts.getOrDefault(id, 0),
                        String.format("%.1f", expected.getOrDefault(id, 0.0)));
            }
        }
        helper.assertTrue(!placed.isEmpty(), "no LOTR structure in " + SIDE * SIDE + " Shire chunks");
        for (int i = 0; i < placed.size(); i++) {
            for (int j = i + 1; j < placed.size(); j++) {
                LotrStructure.Plan a = placed.get(i).plan();
                LotrStructure.Plan b = placed.get(j).plan();
                helper.assertTrue(!a.overlaps(b, 0), a.template() + " at " + a.x() + ", " + a.z() + " overlaps "
                        + b.template() + " at " + b.x() + ", " + b.z());
            }
        }
        helper.succeed();
    }

    /**
     * A template's own air stays air: the Hobbit inn's cellar and its stairwell aren't filled by the foundations
     * (#91: the stairwell's open ground-layer spot got grass and the dirt under it, the cellar dirt).
     */
    /**
     * No LOTR structure template has a part floating over its build: over the ground layer, three or more layers with
     * nothing built and blocks above them (small stone ruin layout 1 had a floor with skulls and chests 12 blocks
     * over the ruin, 2026-11-30; converter/structures.py drops such layouts). Gaps under the ground (cellars, wells)
     * are fine.
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void templatesHaveNoFloatingParts(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var manager = level.getStructureManager();
        List<String> bad = new ArrayList<>();
        int checked = 0;
        for (Structure s : level.registryAccess().registryOrThrow(Registries.STRUCTURE)) {
            if (!(s instanceof LotrStructure lotr)) {
                continue;
            }
            for (var id : lotr.templates()) {
                var template = manager.get(id);
                if (template.isEmpty()) {
                    bad.add(id + " missing");
                    continue;
                }
                checked++;
                net.minecraft.nbt.CompoundTag tag = template.get().save(new net.minecraft.nbt.CompoundTag());
                var palette = tag.getList("palette", net.minecraft.nbt.Tag.TAG_COMPOUND);
                java.util.Set<Integer> built = new TreeSet<>();
                var blocks = tag.getList("blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
                for (int i = 0; i < blocks.size(); i++) {
                    var b = blocks.getCompound(i);
                    String name = palette.getCompound(b.getInt("state")).getString("Name");
                    int y = b.getList("pos", net.minecraft.nbt.Tag.TAG_INT).getInt(1);
                    if (y > lotr.ground() && !name.equals("minecraft:air") && !name.equals("minecraft:cave_air")) {
                        built.add(y);
                    }
                }
                int run = 0;
                int top = built.isEmpty() ? lotr.ground() : ((TreeSet<Integer>) built).last();
                for (int y = lotr.ground() + 1; y <= top; y++) {
                    if (built.contains(y)) {
                        if (run >= 3) {
                            bad.add(id + " (layers " + (y - run) + "-" + (y - 1) + " empty, built above)");
                            break;
                        }
                        run = 0;
                    } else {
                        run++;
                    }
                }
            }
        }
        helper.assertTrue(checked > 100, "only " + checked + " LOTR templates found");
        helper.assertTrue(bad.isEmpty(), "templates with a floating part: " + String.join(", ", new TreeSet<>(bad)));
        helper.succeed();
    }

    /**
     * Every biome a LOTR structure may start in also has LOTR's rolls for it: a chunk whose biome has no rolls builds
     * nothing (2026-11-30: the sub-biome patches and the seas by latitude were in the tags but not the rolls, so no
     * Moredain village stood in the Baobab Savanna, no Rohan village in the Eastemnet's tall grass...).
     */
    @GameTest(template = "empty")
    public static void everyTaggedBiomeRollsItsStructures(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> missing = new ArrayList<>();
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var entry : structures.entrySet()) {
            if (!(entry.getValue() instanceof LotrStructure lotr)) {
                continue;
            }
            for (var biome : lotr.biomes()) {
                biome.unwrapKey().ifPresent(key -> {
                    if (!lotr.rolledBiomes().contains(key.location())) {
                        missing.add(entry.getKey().location().getPath() + " in " + key.location().getPath());
                    }
                });
            }
        }
        helper.assertTrue(missing.isEmpty(), missing.size() + " structure/biome pairs never roll: "
                + String.join(", ", missing.subList(0, Math.min(20, missing.size()))));
        helper.succeed();
    }

    /** #141: placed templates get fences joined, torches on a wall and pots planted. */
    @GameTest(template = "empty")
    public static void placedTemplatesAreTidied(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos o = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlock(o, net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState(), 2);
        level.setBlock(o.east(), net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState(), 2);
        level.setBlock(o.south(2), net.minecraft.world.level.block.Blocks.FLOWER_POT.defaultBlockState(), 2);
        level.setBlock(o.north(2), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(o.north(2).above(), net.minecraft.world.level.block.Blocks.WALL_TORCH.defaultBlockState()
                .setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, net.minecraft.core.Direction.WEST), 2);
        BoundingBox all = new BoundingBox(o.getX() - 1, o.getY() - 1, o.getZ() - 3, o.getX() + 2, o.getY() + 2,
                o.getZ() + 3);
        LotrStructurePiece.tidy(level, all, all);
        helper.assertTrue(level.getBlockState(o).getValue(net.minecraft.world.level.block.FenceBlock.EAST),
                "fence doesn't join its neighbour");
        helper.assertTrue(!level.getBlockState(o.south(2)).is(net.minecraft.world.level.block.Blocks.FLOWER_POT),
                "pot is still empty");
        helper.assertTrue(level.getBlockState(o.north(2).above()).getValue(
                net.minecraft.world.level.block.WallTorchBlock.FACING) == net.minecraft.core.Direction.SOUTH,
                "torch not on the stone");
        helper.succeed();
    }

    /** #178: a building raised above the land gets a slope round it, not a flat pad with straight walls. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void raisedPadHasSlopingSkirt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(BlockPos.ZERO).offset(0, 0, -600);
        int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()) - 1;
        int ground = 4;
        int pad = surface + 6;
        LotrStructurePiece piece = new LotrStructurePiece(level.getStructureManager(), LotrPort.id("hobbit_tavern/0"),
                at.atY(pad - ground), Rotation.NONE, ground, 16, 12);
        BoundingBox mine = piece.getBoundingBox();
        BoundingBox all = new BoundingBox(mine.minX() - 16, level.getMinBuildHeight(), mine.minZ() - 16,
                mine.maxX() + 16, mine.maxY(), mine.maxZ() + 16);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.random, all,
                new ChunkPos(at), at);
        int z = (mine.minZ() + mine.maxZ()) / 2;
        int previous = Integer.MAX_VALUE;
        for (int d = 1; d <= 12; d++) {
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, mine.minX() - d, z) - 1;
            helper.assertTrue(top >= pad - LotrStructurePiece.allowed(d) - LotrStructurePiece.WOBBLE,
                    "d " + d + ": top " + top + " is under the slope");
            helper.assertTrue(previous - top <= 1 + LotrStructurePiece.WOBBLE, "d " + d + ": a step of " + (previous - top));
            previous = top;
        }
        helper.succeed();
    }

    /**
     * #178: the slope reaches chunks the building's own box doesn't touch (placement only post-processes a piece in
     * the chunks its box reaches; the structure's afterPlace slopes the rest).
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void skirtReachesChunksPastTheFootprint(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(BlockPos.ZERO).offset(0, 0, -700);
        int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()) - 1;
        int ground = 4;
        int pad = surface + 6;
        LotrStructurePiece piece = new LotrStructurePiece(level.getStructureManager(), LotrPort.id("hobbit_tavern/0"),
                at.atY(pad - ground), Rotation.NONE, ground, 16, 12);
        int off = piece.getBoundingBox().minX() & 15;
        if (off != 2) { // the footprint starts 2 blocks into its chunk: the chunk west of it is within the skirt
            piece = new LotrStructurePiece(level.getStructureManager(), LotrPort.id("hobbit_tavern/0"),
                    at.offset(2 - off, 0, 0).atY(pad - ground), Rotation.NONE, ground, 16, 12);
        }
        BoundingBox mine = piece.getBoundingBox();
        // the chunk column just west of the footprint's westmost chunk
        int chunkX = (mine.minX() >> 4) - 1;
        BoundingBox chunkBox = new BoundingBox(chunkX << 4, level.getMinBuildHeight(), mine.minZ(),
                (chunkX << 4) + 15, level.getMaxBuildHeight() - 1, mine.maxZ());
        helper.assertTrue(!mine.intersects(chunkBox), "the test chunk overlaps the footprint");
        var structure = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .stream().filter(s -> s instanceof com.porcupinestudios.lotrport.world.structure.LotrStructure)
                .findFirst().orElseThrow();
        structure.afterPlace(level, level.structureManager(), level.getChunkSource().getGenerator(), level.random,
                chunkBox, new ChunkPos(at), new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(
                        java.util.List.of(piece)));
        int z = (mine.minZ() + mine.maxZ()) / 2;
        int d = mine.minX() - ((chunkX << 4) + 15);
        {
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, (chunkX << 4) + 15, z) - 1;
            helper.assertTrue(top >= pad - LotrStructurePiece.allowed(d) - LotrStructurePiece.WOBBLE,
                    "d " + d + ": top " + top + " is under the slope past the footprint's chunk");
        }
        helper.succeed();
    }

    /** #176: template skulls (all at rotation 0 from the export) are turned by their position when tidied. */
    @GameTest(template = "empty")
    public static void templateSkullsFaceEveryWay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos a = helper.absolutePos(new BlockPos(0, 1, 0));
        BlockPos b = helper.absolutePos(new BlockPos(15, 1, 0));
        java.util.Set<Integer> turns = new java.util.HashSet<>();
        for (int x = 0; x <= 15; x++) {
            helper.setBlock(new BlockPos(x, 1, 0), net.minecraft.world.level.block.Blocks.SKELETON_SKULL);
        }
        BoundingBox all = BoundingBox.fromCorners(a, b);
        LotrStructurePiece.tidy(level, all, all);
        for (int x = 0; x <= 15; x++) {
            turns.add(helper.getBlockState(new BlockPos(x, 1, 0))
                    .getValue(net.minecraft.world.level.block.SkullBlock.ROTATION));
        }
        helper.assertTrue(turns.size() > 4, "skulls face only " + turns);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void foundationsLeaveCellarsEmpty(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // away from the test grid, on the flat test world's surface
        BlockPos at = helper.absolutePos(BlockPos.ZERO).offset(0, 0, -300);
        int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()) - 1;
        int ground = 4;
        LotrStructurePiece piece = new LotrStructurePiece(level.getStructureManager(), LotrPort.id("hobbit_tavern/0"),
                at.atY(surface - ground), Rotation.NONE, ground, 8);
        BoundingBox box = piece.getBoundingBox(); // from over the ground layer up (terrain adaptation's)
        helper.assertTrue(box.minY() == surface + 1, "terrain adaptation's ground is " + box.minY() + ", want "
                + (surface + 1));
        BoundingBox all = new BoundingBox(box.minX(), level.getMinBuildHeight(), box.minZ(), box.maxX(), box.maxY(),
                box.maxZ());
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.random, all,
                new ChunkPos(at), at);
        BlockPos corner = new BlockPos(box.minX(), surface - ground, box.minZ());
        // template coordinates: the stairwell at x 20, z 23, y 3 and 4; the cellar below
        for (BlockPos rel : new BlockPos[] {new BlockPos(20, 4, 23), new BlockPos(20, 3, 23),
                new BlockPos(17, 2, 25), new BlockPos(18, 1, 26)}) {
            BlockPos p = corner.offset(rel);
            helper.assertTrue(level.getBlockState(p).isAir(), "cellar " + rel + " holds " + level.getBlockState(p));
        }
        helper.succeed();
    }
}
