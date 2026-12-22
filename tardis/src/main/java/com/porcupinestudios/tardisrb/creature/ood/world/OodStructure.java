package com.porcupinestudios.tardisrb.creature.ood.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.ood.Condition;
import com.porcupinestudios.tardisrb.creature.ood.Ood;
import com.porcupinestudios.tardisrb.creature.ood.OodContent;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * What stands on the Ood Sphere, built in code: a song circle (ice stones round a fire, wild Ood and an elder) or an Ood
 * Operations compound (a walled yard of crates and captives round the Ood Brain and its ring of dampers).
 */
public final class OodStructure extends Structure {
    /** Which of the two, with half its width. */
    public enum Kind implements StringRepresentable {
        CIRCLE("circle", 8), COMPOUND("compound", 22);

        static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
        final String name;
        final int half;

        Kind(String name, int half) {
            this.name = name;
            this.half = half;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final MapCodec<OodStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            settingsCodec(i), Kind.CODEC.fieldOf("kind").forGetter(s -> s.kind),
            Codec.INT.optionalFieldOf("max_slope", 8).forGetter(s -> s.maxSlope))
            .apply(i, OodStructure::new));

    private final Kind kind;
    private final int maxSlope;

    public OodStructure(StructureSettings settings, Kind kind, int maxSlope) {
        super(settings);
        this.kind = kind;
        this.maxSlope = maxSlope;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        // this is steep country: the nearest level ground within two chunks will do
        int cx = ctx.chunkPos().getMiddleBlockX(), cz = ctx.chunkPos().getMiddleBlockZ();
        for (int ring = 0; ring <= 2; ring++) {
            for (int i = -ring; i <= ring; i++) {
                for (int j = -ring; j <= ring; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) == ring) {
                        int x = cx + i * 16, z = cz + j * 16;
                        OptionalInt y = level(ctx, x, z);
                        if (y.isPresent()) {
                            BlockPos at = new BlockPos(x, y.getAsInt(), z);
                            return Optional.of(new GenerationStub(at, b -> b.addPiece(new Piece(kind, at))));
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }

    /** The height to build at, if the ground here is level enough. The frozen sea counts. */
    private OptionalInt level(GenerationContext ctx, int x, int z) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE, sum = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int y = ctx.chunkGenerator().getFirstOccupiedHeight(x + dx * kind.half, z + dz * kind.half,
                        Heightmap.Types.WORLD_SURFACE_WG, ctx.heightAccessor(), ctx.randomState());
                lo = Math.min(lo, y);
                hi = Math.max(hi, y);
                sum += y;
                if (hi - lo > maxSlope) {
                    return OptionalInt.empty();
                }
            }
        }
        return OptionalInt.of(Math.round(sum / 9f));
    }

    @Override
    public StructureType<?> type() {
        return OodContent.STRUCTURE.get();
    }

    /** The whole of one: {@code y = 0} is its floor. Built chunk by chunk, so every roll comes from the place alone. */
    public static final class Piece extends StructurePiece {
        private static final BlockState SNOW = Blocks.SNOW_BLOCK.defaultBlockState();
        private static final BlockState PANEL = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
        private static final BlockState FRAME = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        private final Kind kind;
        private final BlockPos center;

        Piece(Kind kind, BlockPos center) {
            super(OodContent.PIECE.get(), 0, new BoundingBox(center.getX() - kind.half, center.getY() - 14,
                    center.getZ() - kind.half, center.getX() + kind.half, center.getY() + 14, center.getZ() + kind.half));
            this.kind = kind;
            this.center = center;
        }

        public Piece(CompoundTag tag) {
            super(OodContent.PIECE.get(), tag);
            kind = Kind.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("Kind")).result().orElse(Kind.CIRCLE);
            center = BlockPos.of(tag.getLong("Center"));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putString("Kind", kind.getSerializedName());
            tag.putLong("Center", center.asLong());
        }

        /** One chunk's worth of building: everything below writes through it, so nothing lands outside the chunk. */
        private record Site(WorldGenLevel level, BoundingBox box, BlockPos o) {
            void set(int x, int y, int z, BlockState s) {
                BlockPos p = o.offset(x, y, z);
                if (box.isInside(p)) {
                    level.setBlock(p, s, 2);
                }
            }

            void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
                for (int x = x0; x <= x1; x++) {
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            set(x, y, z, s);
                        }
                    }
                }
            }

            /** Level ground: solid down to what is there already, open above. */
            void ground(int x, int z, BlockState top, int clear) {
                if (!box.isInside(o.offset(x, 0, z))) {
                    return;
                }
                set(x, 0, z, top);
                for (int y = -1; y >= -12 && !level.getBlockState(o.offset(x, y, z)).isSolid(); y--) {
                    set(x, y, z, Blocks.PACKED_ICE.defaultBlockState());
                }
                for (int y = 1; y <= clear; y++) {
                    set(x, y, z, Blocks.AIR.defaultBlockState());
                }
            }

            void ood(double x, double z, Condition condition, String role) {
                BlockPos p = BlockPos.containing(o.getX() + x, o.getY() + 1, o.getZ() + z);
                if (!box.isInside(p)) {
                    return;
                }
                Ood ood = OodContent.OOD.get().create(level.getLevel());
                if (ood != null) {
                    ood.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, (float) Mth.atan2(-z, -x) * Mth.RAD_TO_DEG - 90, 0);
                    ood.finalizeSpawn(level, level.getCurrentDifficultyAt(p), MobSpawnType.STRUCTURE, null);
                    ood.setRole(TardisRB.id(role));
                    ood.setCondition(condition);
                    level.addFreshEntityWithPassengers(ood);
                }
            }

            void chest(int x, int y, int z, Direction facing, String table) {
                BlockPos p = o.offset(x, y, z);
                if (box.isInside(p)) {
                    level.setBlock(p, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, facing), 2);
                    ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE,
                            ResourceLocation.fromNamespaceAndPath(TardisRB.MOD_ID, table));
                    net.minecraft.world.RandomizableContainer.setBlockEntityLootTable(level, RandomSource.create(
                            p.asLong() ^ level.getSeed()), p, key);
                }
            }
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pos) {
            Site site = new Site(level, box, center);
            RandomSource fixed = RandomSource.create(center.asLong() ^ level.getSeed());
            if (kind == Kind.CIRCLE) {
                circle(site, fixed);
            } else {
                compound(site, fixed);
            }
        }

        private static void circle(Site s, RandomSource r) {
            for (int x = -8; x <= 8; x++) {
                for (int z = -8; z <= 8; z++) {
                    double d = Math.sqrt(x * x + z * z);
                    if (d <= 8.2) {
                        s.ground(x, z, d < 5.5 ? Blocks.PACKED_ICE.defaultBlockState() : SNOW, 7);
                    }
                }
            }
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * i / 4;
                int x = (int) Math.round(Math.cos(a) * 7), z = (int) Math.round(Math.sin(a) * 7);
                int h = 3 + r.nextInt(3);
                s.fill(x, 0, z, x, h, z, Blocks.BLUE_ICE.defaultBlockState());
                s.set(x, h, z, Blocks.PACKED_ICE.defaultBlockState());
                if (i % 2 == 0) { // every other pair of stones carries a lintel's stub
                    s.set(x - Integer.signum(x), h, z - Integer.signum(z), Blocks.PACKED_ICE.defaultBlockState());
                }
            }
            s.set(0, 0, 0, Blocks.SOUL_SOIL.defaultBlockState());
            s.set(0, 1, 0, Blocks.SOUL_CAMPFIRE.defaultBlockState());
            for (int i = 0; i < 4; i++) {
                double a = Math.PI * (i + 0.5) / 2;
                s.ood(Math.cos(a) * 3.5, Math.sin(a) * 3.5, Condition.WILD, "worker");
            }
            s.ood(0, -3, Condition.WILD, "elder");
        }

        private static void compound(Site s, RandomSource r) {
            int w = 22;
            for (int x = -w; x <= w; x++) {
                for (int z = -w; z <= w; z++) {
                    double d = Math.sqrt(x * x + z * z);
                    boolean path = Math.abs(x) <= 1 && z > 0 || d < 9.5;
                    s.ground(x, z, path ? Blocks.POLISHED_ANDESITE.defaultBlockState()
                            : Math.floorMod(Mth.getSeed(x, 0, z) >> 16, 9) == 0 ? Blocks.GRAVEL.defaultBlockState() : SNOW, 13);
                }
            }
            // the wall, a gate to the south
            for (int i = -w; i <= w; i++) {
                for (int side = 0; side < 4; side++) {
                    int x = side == 0 ? -w : side == 1 ? w : i, z = side == 2 ? -w : side == 3 ? w : i;
                    if (side == 3 && Math.abs(i) <= 2) {
                        continue;
                    }
                    boolean post = Math.floorMod(i, 6) == 4 || Math.abs(i) == w;
                    s.fill(x, 0, z, x, 4, z, post ? FRAME : PANEL);
                    s.set(x, 2, z, post ? FRAME : Blocks.GRAY_CONCRETE.defaultBlockState());
                    if (post) {
                        s.set(x, 5, z, Blocks.SEA_LANTERN.defaultBlockState());
                    } else {
                        s.set(x, 5, z, Blocks.IRON_BARS.defaultBlockState()
                                .setValue(BlockStateProperties.EAST, side >= 2).setValue(BlockStateProperties.WEST, side >= 2)
                                .setValue(BlockStateProperties.NORTH, side < 2).setValue(BlockStateProperties.SOUTH, side < 2));
                    }
                }
            }
            s.fill(-3, 0, w, -3, 6, w, FRAME);
            s.fill(3, 0, w, 3, 6, w, FRAME);
            s.fill(-3, 6, w, 3, 6, w, FRAME);
            brain(s);
            // six crates of captives, doors to the yard
            for (int i = 0; i < 3; i++) {
                crate(s, r, -18, -14 + i * 11, true, i == 1);
                crate(s, r, 11, -14 + i * 11, false, false);
            }
        }

        /** The Ood Brain in its pit of light, a ring of eight dampers round it. */
        private static void brain(Site s) {
            for (int x = -4; x <= 4; x++) {
                for (int y = 0; y <= 4; y++) {
                    for (int z = -4; z <= 4; z++) {
                        double fold = Math.abs(x) == 0 && y > 2 ? 0.5 : 0; // the cleft between its halves
                        double d = Math.sqrt(x * x / 9.5 + (y - 1) * (y - 1) / 7.5 + z * z / 14.0) + fold * 0.45;
                        if (d <= 1.12) {
                            s.set(x, y, z, OodContent.BRAIN.get().defaultBlockState());
                        }
                    }
                }
            }
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * i / 4;
                int x = (int) Math.round(Math.cos(a) * 8), z = (int) Math.round(Math.sin(a) * 8);
                s.set(x, 0, z, FRAME);
                s.set(x, 1, z, OodContent.DAMPER.get().defaultBlockState());
                // each has its own switch behind it
                boolean ew = Math.abs(x) > Math.abs(z);
                s.set(ew ? x + Integer.signum(x) : x, 1, ew ? z : z + Integer.signum(z), Blocks.LEVER.defaultBlockState()
                        .setValue(BlockStateProperties.ATTACH_FACE, net.minecraft.world.level.block.state.properties
                                .AttachFace.FLOOR));
            }
        }

        /** A shipping crate, 8 long, open towards the yard: captives in a row, or stores and tools in the office one. */
        private static void crate(Site s, RandomSource r, int x0, int z0, boolean west, boolean office) {
            int x1 = x0 + 7, z1 = z0 + 5;
            BlockState hull = (office ? Blocks.CYAN_TERRACOTTA : r.nextBoolean() ? Blocks.GRAY_CONCRETE
                    : Blocks.BROWN_TERRACOTTA).defaultBlockState();
            s.fill(x0, 0, z0, x1, 0, z1, FRAME);
            s.fill(x0, 1, z0, x1, 4, z1, hull);
            s.fill(x0 + 1, 1, z0 + 1, x1 - 1, 3, z1 - 1, Blocks.AIR.defaultBlockState());
            int open = west ? x1 : x0;
            s.fill(open, 1, z0 + 1, open, 3, z1 - 1, Blocks.AIR.defaultBlockState());
            for (int[] c : new int[][] {{x0, z0}, {x0, z1}, {x1, z0}, {x1, z1}}) {
                s.fill(c[0], 1, c[1], c[0], 4, c[1], FRAME);
            }
            s.set(x0 + 3, 4, z0 + 2, Blocks.SEA_LANTERN.defaultBlockState());
            if (office) {
                s.chest(x0 + 1, 1, z0 + 1, Direction.UP, "chests/ood_operations");
                s.chest(x0 + 1, 1, z1 - 1, Direction.UP, "chests/ood_operations");
                s.set(x0 + 1, 1, z0 + 2, Blocks.SMITHING_TABLE.defaultBlockState());
                s.set(x0 + 1, 1, z0 + 3, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
                return;
            }
            for (int i = 0; i < 3; i++) {
                s.ood(x0 + 2 + i * 1.6, z0 + 2 + i % 2, Condition.CAPTIVE, "worker");
            }
        }
    }
}
