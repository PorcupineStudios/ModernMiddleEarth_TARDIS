package com.porcupinestudios.lotrport.world.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import com.porcupinestudios.lotrport.content.LotrTorchBlock;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * One LOTR structure's template, turned about its middle, with LOTR's foundations: under every block of the ground
 * layer, open space (air, water, plants) is filled down to solid ground, with dirt under grass and dirt and a copy
 * of the block above otherwise (stone under stone, cobble under cobble), as LOTR's generators filled downwards.
 */
public final class LotrStructurePiece extends TemplateStructurePiece {
    /** Foundation blocks under the ground layer that are dirt; deeper ones are stone. */
    private static final int SOIL_DEPTH = 4;
    private final int ground;
    private final int maxFoundation;
    /** Blocks round the footprint over which the land slopes to the pad (0: none), see {@link #skirt}. */
    private final int skirt;
    /** The template's air in world positions, set at the start of each {@link #postProcess}. */
    private it.unimi.dsi.fastutil.longs.LongSet cleared = it.unimi.dsi.fastutil.longs.LongSets.EMPTY_SET;

    public LotrStructurePiece(StructureTemplateManager manager, ResourceLocation id, BlockPos middle,
            Rotation rotation, int ground, int maxFoundation) {
        this(manager, id, middle, rotation, ground, maxFoundation, 0);
    }

    public LotrStructurePiece(StructureTemplateManager manager, ResourceLocation id, BlockPos middle,
            Rotation rotation, int ground, int maxFoundation, int skirt) {
        super(LotrStructures.PIECE.get(), 0, manager, id, id.toString(), settings(manager, id, rotation),
                corner(manager, id, middle));
        this.ground = ground;
        this.maxFoundation = maxFoundation;
        this.skirt = skirt;
    }

    public LotrStructurePiece(StructureTemplateManager manager, CompoundTag tag) {
        super(LotrStructures.PIECE.get(), tag, manager,
                id -> settings(manager, id, Rotation.valueOf(tag.getString("Rot"))));
        this.ground = tag.getInt("Ground");
        this.maxFoundation = tag.getInt("MaxFoundation");
        this.skirt = tag.getInt("Skirt");
    }

    private static StructurePlaceSettings settings(StructureTemplateManager manager, ResourceLocation id,
            Rotation rotation) {
        Vec3i size = manager.getOrCreate(id).getSize();
        return new StructurePlaceSettings().setRotation(rotation)
                .setRotationPivot(new BlockPos(size.getX() / 2, 0, size.getZ() / 2));
    }

    private static BlockPos corner(StructureTemplateManager manager, ResourceLocation id, BlockPos middle) {
        Vec3i size = manager.getOrCreate(id).getSize();
        return middle.offset(-size.getX() / 2, 0, -size.getZ() / 2);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", placeSettings.getRotation().name());
        tag.putInt("Ground", ground);
        tag.putInt("MaxFoundation", maxFoundation);
        tag.putInt("Skirt", skirt);
    }

    /**
     * The box from just over the ground layer up: what terrain adaptation (beard_thin, the Beardifier) takes for the
     * piece, whose ground it takes as the box's bottom, so the hill round the building is carved down to the ground
     * layer and the ground under its edges built up (#92: on hills, cliffs and dirt walls round a flat pad). With the
     * whole template's box the cellar's floor was taken for the ground: a ditch round the building, or the building
     * left floating (2026-11-04). Placement keeps the whole template (the {@code boundingBox} field).
     */
    @Override
    public BoundingBox getBoundingBox() {
        BoundingBox all = boundingBox;
        int above = templatePosition.getY() + ground + 1;
        return above <= all.minY() || above > all.maxY() ? all
                : new BoundingBox(all.minX(), above, all.minZ(), all.maxX(), all.maxY(), all.maxZ());
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random,
            BoundingBox box) {
        // LOTR's templates carry no data markers
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
            RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        super.postProcess(level, structures, generator, random, box, chunk, pivot);
        // the template's own air is space LOTR cleared (cellars, stairwells, rooms): foundations never fill it
        // (2026-11-27, #91: the Hobbit inn's cellar was filled with dirt through its stairwell)
        cleared = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (var info : template.filterBlocks(templatePosition, placeSettings, Blocks.AIR)) {
            cleared.add(info.pos().asLong());
        }
        int y = templatePosition.getY() + ground;
        BoundingBox mine = boundingBox; // the whole template, cellars too
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = Math.max(mine.minX(), box.minX()); x <= Math.min(mine.maxX(), box.maxX()); x++) {
            for (int z = Math.max(mine.minZ(), box.minZ()); z <= Math.min(mine.maxZ(), box.maxZ()); z++) {
                BlockState top = level.getBlockState(at.set(x, y, z));
                if (top.isAir() && (cleared.contains(at.asLong()) || levelGround(level, at, x, y, z))) {
                    continue;
                }
                // paths and farmland (porches, garden beds) aren't full blocks but stand on dirt all the same
                boolean soil = top.is(Blocks.DIRT_PATH) || top.is(Blocks.FARMLAND);
                if (top.isAir() || !soil && !top.isCollisionShapeFullBlock(level, at)) {
                    continue;
                }
                BlockState fill = soil || top.is(BlockTags.DIRT) ? Blocks.DIRT.defaultBlockState() : top;
                for (int d = 1; d <= maxFoundation && y - d > level.getMinBuildHeight(); d++) {
                    BlockState below = level.getBlockState(at.set(x, y - d, z));
                    if (!open(below) || cleared.contains(at.asLong())) {
                        break;
                    }
                    // ground scans don't see caves, so a cave mouth under the footprint can be deep: dirt for the
                    // top blocks, stone below, all the way down (a building never hangs over a pit)
                    level.setBlock(at, d > SOIL_DEPTH && fill.is(Blocks.DIRT) ? Blocks.STONE.defaultBlockState() : fill, 2);
                }
            }
        }
        skirt(level, mine, box, y);
        compactDoubleChests(level, mine, box);
        tidy(level, mine, box);
    }

    /** How far the land round the pad may stand above or below it, {@code d} blocks out: a slope of 1 in 2. */
    public static int allowed(int d) {
        return (d + 1) / 2;
    }

    /** Most blocks {@link #wobble} adds to {@link #allowed}. */
    public static final int WOBBLE = 2;
    private static final net.minecraft.world.level.levelgen.synth.SimplexNoise NOISE =
            new net.minecraft.world.level.levelgen.synth.SimplexNoise(
                    new net.minecraft.world.level.levelgen.LegacyRandomSource(0x534B495254L));

    /**
     * Extra slack for the slope at a column, 0 to {@link #WOBBLE}, from slow noise and growing with the distance
     * {@code d}: the skirt's edge wanders like land, not a cone round the pad (#178: "natural random looking").
     */
    public static int wobble(int x, int z, int d) {
        double n = (NOISE.getValue(x / 11.0, z / 11.0) + 1) / 2; // 0..1
        return (int) Math.round(n * WOBBLE * Math.min(1.0, d / 6.0));
    }

    /**
     * The land round the footprint slopes to the pad: a column {@code d} blocks out (up to {@code skirt}) is raised
     * with dirt, or cut down, until it is within {@link #allowed} of the pad's height. The Beardifier only blends the
     * terrain density, so on hills and in hollows the pad still stood on a flat-topped plateau with straight dirt
     * walls (#178). Every column's result depends only on its distance and its own terrain, so chunks agree.
     */
    /**
     * The skirt's part in {@code box}, for a chunk the footprint doesn't reach: placement only post-processes a piece
     * in chunks its box touches, so {@link LotrStructure#afterPlace} calls this for the chunks round it (without it
     * the slope stopped in a straight cliff at the footprint's chunk border).
     */
    void skirtOnly(WorldGenLevel level, BoundingBox box) {
        skirt(level, boundingBox, box, templatePosition.getY() + ground);
    }

    /** Blocks round the footprint the slope reaches. */
    int skirt() {
        return skirt;
    }

    private void skirt(WorldGenLevel level, BoundingBox mine, BoundingBox box, int y) {
        if (skirt <= 0) {
            return;
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = Math.max(mine.minX() - skirt, box.minX()); x <= Math.min(mine.maxX() + skirt, box.maxX()); x++) {
            for (int z = Math.max(mine.minZ() - skirt, box.minZ()); z <= Math.min(mine.maxZ() + skirt, box.maxZ()); z++) {
                int dx = Math.max(Math.max(mine.minX() - x, x - mine.maxX()), 0);
                int dz = Math.max(Math.max(mine.minZ() - z, z - mine.maxZ()), 0);
                int d = (int) Math.ceil(Math.sqrt((double) dx * dx + (double) dz * dz));
                if (d < 1 || d > skirt) {
                    continue;
                }
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                while (top > level.getMinBuildHeight() && isCover(level.getBlockState(at.set(x, top, z)))) {
                    top--;
                }
                if (!level.getBlockState(at.set(x, top + 1, z)).getFluidState().isEmpty()) {
                    continue; // lakes and rivers stay
                }
                BlockState surface = level.getBlockState(at.set(x, top, z));
                int slack = allowed(d) + wobble(x, z, d);
                int lo = y - slack;
                int hi = y + slack;
                // a mountain stays a mountain and a ravine a ravine: only land within the skirt's own reach of the
                // slope is moved
                if (top < lo - skirt || top > hi + skirt) {
                    continue;
                }
                if (top < lo) {
                    for (int yy = top + 1; yy <= lo; yy++) {
                        level.setBlock(at.set(x, yy, z), (lo - yy < SOIL_DEPTH ? Blocks.DIRT : Blocks.STONE)
                                .defaultBlockState(), 2);
                    }
                    level.setBlock(at.set(x, lo, z), surface.is(BlockTags.DIRT) ? surface
                            : Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                } else if (top > hi && solid(level, at, x, z, hi, top)) {
                    int sky = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z),
                            level.getMaxBuildHeight() - 1);
                    for (int yy = hi + 1; yy <= sky; yy++) {
                        level.setBlock(at.set(x, yy, z), Blocks.AIR.defaultBlockState(), 2);
                    }
                    level.setBlock(at.set(x, hi, z), surface, 2);
                }
            }
        }
    }

    /**
     * Whether the column is solid ground from {@code from} up to {@code to}: land cut down must hold no cave, tunnel
     * or room (Moria's West-gate passage was cut open and floored, 2026-12-08).
     */
    private static boolean solid(WorldGenLevel level, BlockPos.MutableBlockPos at, int x, int z, int from, int to) {
        for (int yy = from; yy <= to; yy++) {
            BlockState s = level.getBlockState(at.set(x, yy, z));
            if (!s.getFluidState().isEmpty() || isCover(s) && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS)) {
                return false;
            }
        }
        return true;
    }

    /** Trees, plants and the like stand on the land but aren't it. */
    private static boolean isCover(BlockState state) {
        return state.isAir() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || !state.blocksMotion();
    }

    /** The plants LOTR's houses fill pots with (a tag); picked from the position, the same every run. */
    public static final TagKey<Block> POT_PLANTS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("lotr_port", "pot_plants"));

    /**
     * Templates are placed without block updates, so what the template left unset showed raw (Lothlorien, #141):
     * fences, walls and panes as lone posts, torches hung on air, empty flower pots. Sets the sides of fences, walls
     * and panes from their neighbours, turns a torch to a side that holds it, and plants the pots.
     */
    public static void tidy(WorldGenLevel level, BoundingBox mine, BoundingBox box) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = Math.max(mine.minX(), box.minX()); x <= Math.min(mine.maxX(), box.maxX()); x++) {
            for (int z = Math.max(mine.minZ(), box.minZ()); z <= Math.min(mine.maxZ(), box.maxZ()); z++) {
                for (int y = Math.max(mine.minY(), level.getMinBuildHeight());
                        y <= Math.min(mine.maxY(), level.getMaxBuildHeight() - 1); y++) {
                    BlockState state = level.getBlockState(at.set(x, y, z));
                    Block block = state.getBlock();
                    BlockState now = state;
                    if (block instanceof FenceBlock || block instanceof WallBlock || block instanceof IronBarsBlock) {
                        now = Block.updateFromNeighbourShapes(state, level, at);
                    } else if (block instanceof LotrTorchBlock || block instanceof WallTorchBlock) {
                        now = heldTorch(state, level, at);
                    } else if (state.is(Blocks.FLOWER_POT)) {
                        now = potted(at);
                    } else if (block instanceof net.minecraft.world.level.block.SkullBlock
                            && state.getValue(net.minecraft.world.level.block.SkullBlock.ROTATION) == 0) {
                        now = skullTurned(state, at);
                    }
                    if (now != state) {
                        level.setBlock(at, now, 2);
                    }
                }
            }
        }
    }

    /**
     * A floor skull or head turned by its position (#176): LOTR kept a skull's turn in its tile entity, which the
     * export doesn't carry, so every template skull came out at rotation 0, all facing the same way. Same every run.
     */
    static BlockState skullTurned(BlockState state, BlockPos pos) {
        int turn = (int) Math.floorMod(net.minecraft.util.Mth.getSeed(pos.getX(), pos.getY(), pos.getZ()) >> 8, 16L);
        return state.setValue(net.minecraft.world.level.block.SkullBlock.ROTATION, turn);
    }

    private static BlockState potted(BlockPos pos) {
        List<Block> plants = BuiltInRegistries.BLOCK.getTag(POT_PLANTS)
                .map(set -> set.stream().map(Holder::value)
                        .sorted(Comparator.comparing(b -> BuiltInRegistries.BLOCK.getKey(b).toString())).toList())
                .orElse(List.of());
        if (plants.isEmpty()) {
            return Blocks.FLOWER_POT.defaultBlockState();
        }
        int pick = Math.floorMod((int) ((pos.asLong() * 0x9E3779B97F4A7C15L) >>> 40), plants.size());
        return plants.get(pick).defaultBlockState();
    }

    /** A torch whose side holds it stays; otherwise it turns to a side that does, or stands, or stays as it was. */
    private static BlockState heldTorch(BlockState state, WorldGenLevel level, BlockPos pos) {
        if (state.canSurvive(level, pos)) {
            return state;
        }
        boolean lotr = state.getBlock() instanceof LotrTorchBlock;
        DirectionProperty prop = lotr ? LotrTorchBlock.FACING : WallTorchBlock.FACING;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState turned = state.setValue(prop, d);
            if (turned.canSurvive(level, pos)) {
                return turned;
            }
        }
        if (lotr) {
            BlockState standing = state.setValue(prop, Direction.UP);
            if (standing.canSurvive(level, pos)) {
                return standing;
            }
        }
        return state;
    }

    /**
     * The template leaves the ground layer out where LOTR's flat export world still had its own grass (gardens, yards,
     * between fences), so on lower ground those spots kept the natural surface a block or more down: pits around the
     * house (Aaron 2026-11-16). LOTR's generators levelled their whole footprint, so an open ground-layer spot with open
     * space under it gets grass, and dirt under that down to the ground, as far as the foundation may go.
     */
    private boolean levelGround(WorldGenLevel level, BlockPos.MutableBlockPos at, int x, int y, int z) {
        int depth = 1;
        while (depth <= maxFoundation && y - depth > level.getMinBuildHeight()
                && open(level.getBlockState(at.set(x, y - depth, z))) && !cleared.contains(at.asLong())) {
            depth++;
        }
        if (depth == 1 || depth > maxFoundation) {
            return false;
        }
        level.setBlock(at.set(x, y, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        for (int d = 1; d < depth; d++) {
            level.setBlock(at.set(x, y - d, z),
                    (d > SOIL_DEPTH ? Blocks.STONE : Blocks.DIRT).defaultBlockState(), 2);
        }
        return true;
    }

    /**
     * LOTR filled each half of a double chest on its own, so opened it showed the first half's items, empty rows,
     * then the second's (Aaron 2026-11-15: "double chests shouldn't have an item gap"). Packs a pair's items, in their
     * order, into the half shown on top (vanilla's FIRST: type RIGHT) and then the other. A pair whose halves are in
     * two chunks is packed when the second of them is built (the first's half isn't a chest yet when it runs).
     */
    private static void compactDoubleChests(WorldGenLevel level, BoundingBox mine, BoundingBox box) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = Math.max(mine.minX(), box.minX()); x <= Math.min(mine.maxX(), box.maxX()); x++) {
            for (int z = Math.max(mine.minZ(), box.minZ()); z <= Math.min(mine.maxZ(), box.maxZ()); z++) {
                for (int y = mine.minY(); y <= mine.maxY(); y++) {
                    BlockState state = level.getBlockState(at.set(x, y, z));
                    if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
                        continue;
                    }
                    BlockPos other = at.relative(ChestBlock.getConnectedDirection(state));
                    BlockState otherState = level.getBlockState(other);
                    if (otherState.getBlock() != state.getBlock()
                            || otherState.getValue(ChestBlock.TYPE) != state.getValue(ChestBlock.TYPE).getOpposite()) {
                        continue;
                    }
                    boolean first = state.getValue(ChestBlock.TYPE) == ChestType.RIGHT;
                    if (level.getBlockEntity(first ? at : other) instanceof ChestBlockEntity top
                            && level.getBlockEntity(first ? other : at) instanceof ChestBlockEntity bottom) {
                        pack(top, bottom);
                    }
                }
            }
        }
    }

    private static void pack(ChestBlockEntity top, ChestBlockEntity bottom) {
        java.util.List<ItemStack> items = new java.util.ArrayList<>();
        for (ChestBlockEntity half : new ChestBlockEntity[] {top, bottom}) {
            for (int i = 0; i < half.getContainerSize(); i++) {
                if (!half.getItem(i).isEmpty()) {
                    items.add(half.getItem(i));
                }
                half.setItem(i, ItemStack.EMPTY);
            }
        }
        int n = 0;
        for (ChestBlockEntity half : new ChestBlockEntity[] {top, bottom}) {
            for (int i = 0; i < half.getContainerSize() && n < items.size(); i++) {
                half.setItem(i, items.get(n++));
            }
            half.setChanged();
        }
    }

    private static boolean open(BlockState state) {
        return state.isAir() || state.canBeReplaced() || !state.getFluidState().isEmpty()
                || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS);
    }
}
