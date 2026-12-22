package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.porcupinestudios.tardisrb.creature.vashta.SwarmSuit;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaContent;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Cell;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Room;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Side;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;

/** Builds the rooms: block by block from the plan, in room coordinates (0 to 15, y 0 the floor, y 7 the ceiling). */
final class LibraryRooms {
    private static final int TOP = LibraryPlan.HEIGHT - 1;

    private final Library library;
    private final LibraryPlan plan;
    private final LibraryPalette palette;
    private final WorldGenLevel level;
    private final BoundingBox box;
    private final LibraryPiece.Put put;
    private RandomSource random;
    private BlockPos corner;

    LibraryRooms(Library library, LibraryPalette palette, WorldGenLevel level, BoundingBox box, LibraryPiece.Put put) {
        this.library = library;
        this.plan = library.plan();
        this.palette = palette;
        this.level = level;
        this.box = box;
        this.put = put;
    }

    void build(Cell c) {
        if (c == null) {
            corner = library.corner(plan.middle(0));
            random = RandomSource.create(plan.seed() ^ 0x4A11);
            hall();
            return;
        }
        corner = library.corner(c);
        random = RandomSource.create(plan.seed(c));
        Room room = plan.room(c);
        shell(c, room);
        switch (room) {
            case ATRIUM -> atrium(c);
            case VAULT -> vault();
            case RETURNS -> returns();
            case STAIRS -> stairsDown();
            case LANDING -> landing();
            case STACKS -> stacks();
            case READING -> reading();
            case NODE -> node();
            case LIGHTS -> lights();
            case CAMP -> camp(c);
            case ARCHIVE -> archive();
            case NEST -> nest();
        }
        for (BlockPos lamp : library.lamps(c)) {
            put.put(level, LibraryContent.LAMP.get().defaultBlockState().setValue(BlockStateProperties.HANGING,
                    room != Room.ATRIUM), lamp, box);
        }
        for (Side s : Side.values()) {
            if (plan.door(c, s) && room != Room.VAULT) {
                sign(c, s);
            }
        }
    }

    // ------------------------------------------------------------------ tools

    private void set(int x, int y, int z, BlockState state) {
        put.put(level, state, corner.offset(x, y, z), box);
    }

    private void set(int x, int y, int z, Block block) {
        set(x, y, z, block.defaultBlockState());
    }

    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    set(x, y, z, block);
                }
            }
        }
    }

    private BlockState stair(Block block, Direction up) {
        return block.defaultBlockState().setValue(StairBlock.FACING, up);
    }

    private Block wall() {
        return random.nextInt(6) == 0 ? palette.worn() : palette.wall();
    }

    private void chest(int x, int y, int z, Direction facing, String table) {
        set(x, y, z, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing));
        ResourceKey<LootTable> key = LibraryContent.loot(table);
        BlockPos at = corner.offset(x, y, z);
        if (box.isInside(at)) {
            net.minecraft.world.RandomizableContainer.setBlockEntityLootTable(level, random, at, key);
        }
    }

    /** Over each doorway, on the inside: where it leads. */
    private void sign(Cell c, Side s) {
        Cell to = c.to(s);
        int x = s.dx > 0 ? 14 : s.dx < 0 ? 1 : 7, z = s.dz > 0 ? 14 : s.dz < 0 ? 1 : 7;
        BlockPos at = corner.offset(x, 4, z);
        if (!box.isInside(at) || !level.getBlockState(at).isAir()) {
            return;
        }
        set(x, 4, z, Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING,
                Library.direction(s).getOpposite()));
        if (level.getBlockEntity(at) instanceof SignBlockEntity sign) {
            SignText text = new SignText().setMessage(1, Component.literal(to.number())).setMessage(2,
                    LibraryContent.roomName(plan.room(to))).setColor(net.minecraft.world.item.DyeColor.LIGHT_GRAY)
                    .setHasGlowingText(true);
            // read in as if saved: setText tells the sign's level, and while the world is being made it has none
            var registries = level.registryAccess();
            CompoundTag tag = sign.saveWithoutMetadata(registries);
            SignText.DIRECT_CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), text)
                    .ifSuccess(t -> tag.put("front_text", t));
            tag.putBoolean("is_waxed", true);
            sign.loadWithComponents(tag, registries);
        }
    }

    // ------------------------------------------------------------------ every room

    /** Floor, walls lined with books, ceiling and doorways. */
    private void shell(Cell c, Room room) {
        boolean open = room == Room.ATRIUM;
        boolean vault = room == Room.VAULT;
        Block plate = LibraryContent.PLATING.get();
        for (int x = 0; x <= 15; x++) {
            for (int z = 0; z <= 15; z++) {
                boolean edge = x == 0 || z == 0 || x == 15 || z == 15;
                boolean ring = x == 1 || z == 1 || x == 14 || z == 14;
                set(x, 0, z, vault ? plate : edge || ring ? palette.border() : palette.floor());
                for (int y = 1; y <= TOP; y++) {
                    if (!edge) {
                        set(x, y, z, y < TOP || open && c.floor() == 0 ? Blocks.AIR : vault ? plate : palette.ceiling());
                    } else if (vault) {
                        set(x, y, z, plate);
                    } else {
                        int along = x == 0 || x == 15 ? z : x;
                        boolean post = along % 5 == 0 || along == 0 || along == 15;
                        boolean corners = (x == 0 || x == 15) && (z == 0 || z == 15);
                        set(x, y, z, corners || y >= 6 ? wall() : post ? palette.pillar()
                                : y <= 4 && random.nextInt(14) != 0 ? palette.shelf() : wall());
                    }
                }
            }
        }
        for (Side s : Side.values()) {
            if (!plan.door(c, s) || vault) {
                continue;
            }
            int wall = s == Side.EAST || s == Side.SOUTH ? 15 : 0;
            for (int i = 6; i <= 9; i++) {
                for (int y = 1; y <= 4; y++) {
                    boolean gap = i >= 7 && i <= 8 && y <= 3;
                    Block b = gap ? Blocks.AIR : y == 4 ? palette.border() : palette.pillar();
                    set(s.dx != 0 ? wall : i, y, s.dx != 0 ? i : wall, b);
                }
            }
        }
        if (vault) {
            library.door().forEach(p -> put.put(level, LibraryContent.DOOR.get().defaultBlockState(), p, box));
        }
    }

    // ------------------------------------------------------------------ the rooms

    private void stacks() {
        boolean across = random.nextBoolean();
        int height = 3 + random.nextInt(3);
        for (int row : new int[] {3, 5, 10, 12}) {
            boolean marked = row == 3 || row == 12;
            for (int i = 3; i <= 12; i++) {
                if (i == 7 || i == 8 || !marked && !across && random.nextInt(4) == 0) {
                    continue;
                }
                int fallen = random.nextInt(5) == 0 && !marked ? random.nextInt(height) : height;
                for (int y = 1; y <= fallen; y++) {
                    set(i, y, row, random.nextInt(16) == 0 && y > 2 ? Blocks.AIR : palette.shelf());
                }
                if (fallen < height && random.nextBoolean()) {
                    set(i, fallen + 1, row, Blocks.COBWEB);
                }
            }
        }
        for (int[] m : Library.marked()) {
            set(m[0], 1, m[1], palette.shelf());
            set(m[0], 2, m[1], LibraryContent.SHELF.get());
        }
        if (random.nextInt(3) == 0) {
            set(random.nextBoolean() ? 2 : 13, 1, 7, stair(palette.seat(), Direction.NORTH));
        }
    }

    private void reading() {
        fill(3, 1, 3, 12, 1, 12, palette.carpet());
        for (int x : new int[] {4, 10}) {
            for (int z : new int[] {4, 10}) {
                for (int dx = 0; dx <= 1; dx++) {
                    for (int dz = 0; dz <= 1; dz++) {
                        set(x + dx, 1, z + dz, palette.table().defaultBlockState().setValue(
                                BlockStateProperties.SLAB_TYPE, SlabType.TOP));
                    }
                    set(x + dx, 1, z - 1, stair(palette.seat(), Direction.NORTH));
                    set(x + dx, 1, z + 2, stair(palette.seat(), Direction.SOUTH));
                }
                if (random.nextInt(3) == 0) {
                    set(x, 2, z, Blocks.CANDLE);
                }
            }
        }
        set(7, 1, 7, palette.shelf());
        set(8, 1, 7, palette.shelf());
        set(7, 2, 7, Blocks.LECTERN);
    }

    private void node() {
        fill(6, 1, 6, 9, 1, 9, palette.carpet());
        set(7, 1, 7, palette.border());
        set(7, 2, 7, LibraryContent.NODE.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                Direction.SOUTH));
        for (int i : new int[] {3, 12}) {
            for (int k = 5; k <= 10; k++) {
                if (k != 7 && k != 8) {
                    set(i, 1, k, stair(palette.seat(), i == 3 ? Direction.WEST : Direction.EAST));
                }
            }
        }
        pillars(3, 12);
    }

    private void pillars(int a, int b) {
        for (int x : new int[] {a, b}) {
            for (int z : new int[] {a, b}) {
                for (int y = 1; y <= 5; y++) {
                    set(x, y, z, palette.pillar());
                }
            }
        }
    }

    private void lights() {
        for (int x : new int[] {5, 10}) {
            for (int z : new int[] {5, 10}) {
                fill(x, 1, z, x, 3, z, Blocks.CUT_COPPER);
                set(x, 4, z, Blocks.LIGHTNING_ROD);
            }
        }
        fill(6, 1, 7, 9, 1, 8, Blocks.CUT_COPPER);
        set(7, 2, 8, LibraryContent.BREAKER.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                Direction.SOUTH));
    }

    private void atrium(Cell c) {
        for (int x = 4; x <= 11; x++) {
            for (int z = 4; z <= 11; z++) {
                boolean rim = x == 4 || x == 11 || z == 4 || z == 11;
                if (rim) {
                    set(x, 0, z, palette.border());
                    set(x, 1, z, palette.rail());
                } else {
                    set(x, 0, z, Blocks.AIR);
                }
            }
        }
        if (c.floor() > 0) {
            fill(5, TOP, 5, 10, TOP, 10, Blocks.AIR);
        }
    }

    private void vault() {
        Block plate = LibraryContent.PLATING.get();
        for (int x : new int[] {3, 12}) {
            for (int z : new int[] {3, 12}) {
                fill(x, 1, z, x, 4, z, plate);
                set(x, 5, z, Blocks.AMETHYST_BLOCK);
            }
        }
        fill(6, 1, 6, 10, 1, 10, Blocks.CUT_COPPER_SLAB);
        put.put(level, LibraryContent.CORE.get().defaultBlockState(), library.core(), box);
        chest(2, 1, 8, Direction.EAST, "vault");
        chest(13, 1, 7, Direction.WEST, "vault");
    }

    /** The desk stands beside the vault's door, on this side of the wall. */
    private void returns() {
        Side toVault = plan.vaultDoor().opposite();
        fill(3, 1, 3, 12, 1, 12, palette.carpet());
        for (int i : new int[] {5, 10}) {
            int x = toVault.dx > 0 ? 13 : toVault.dx < 0 ? 2 : i, z = toVault.dz > 0 ? 13 : toVault.dz < 0 ? 2 : i;
            set(x, 1, z, LibraryContent.DESK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                    Library.direction(toVault).getOpposite()));
        }
    }

    private void stairsDown() {
        for (int z = 4; z <= 10; z++) {
            for (int x = 6; x <= 9; x++) {
                set(x, 0, z, Blocks.AIR);
            }
            set(5, 1, z, palette.rail());
            set(10, 1, z, palette.rail());
        }
        for (int x = 5; x <= 10; x++) {
            set(x, 1, 11, palette.rail());
        }
    }

    private void landing() {
        for (int x = 6; x <= 9; x++) {
            for (int i = 0; i < 7; i++) {
                int z = 4 + i, y = 7 - i;
                set(x, y, z, stair(palette.stairs(), Direction.NORTH));
                for (int under = 1; under < y; under++) {
                    set(x, under, z, x == 6 || x == 9 ? palette.shelf() : palette.wall());
                }
                for (int over = y + 1; over <= TOP; over++) {
                    set(x, over, z, Blocks.AIR);
                }
            }
        }
    }

    private void archive() {
        for (int x : new int[] {2, 13}) {
            for (int z = 2; z <= 13; z++) {
                if (z != 7 && z != 8) {
                    fill(x, 1, z, x, 3 + random.nextInt(2), z, palette.shelf());
                }
            }
        }
        chest(7, 1, 7, Direction.SOUTH, "archive");
        chest(8, 1, 8, Direction.NORTH, "archive");
        for (int n = 0; n < 5; n++) {
            set(4 + random.nextInt(8), 5, 4 + random.nextInt(8), Blocks.COBWEB);
        }
    }

    /** Books that have grown back into what they were. */
    private void nest() {
        for (int x = 2; x <= 13; x++) {
            for (int z = 2; z <= 13; z++) {
                if (random.nextInt(5) != 0) {
                    set(x, 0, z, random.nextInt(3) == 0 ? Blocks.ROOTED_DIRT : Blocks.PODZOL);
                }
            }
        }
        for (int[] tree : new int[][] {{4, 4}, {11, 5}, {5, 11}, {11, 11}}) {
            fill(tree[0], 1, tree[1], tree[0], 6, tree[1], Blocks.DARK_OAK_LOG);
            for (int n = 0; n < 7; n++) {
                set(tree[0] - 1 + random.nextInt(3), 4 + random.nextInt(2), tree[1] - 1 + random.nextInt(3),
                        random.nextBoolean() ? palette.shelf() : Blocks.DARK_OAK_WOOD);
            }
            fill(tree[0], 1, tree[1], tree[0], 6, tree[1], Blocks.DARK_OAK_LOG);
        }
        set(7, 1, 8, Blocks.BONE_BLOCK);
        chest(8, 1, 8, Direction.SOUTH, "nest");
    }

    /** Where the last expedition stopped: a dead lamp, their things, and one of them. */
    private void camp(Cell c) {
        set(6, 1, 6, VashtaContent.SUNLAMP.get());
        set(9, 1, 6, VashtaContent.SUNLAMP.get());
        chest(7, 1, 5, Direction.SOUTH, "camp");
        set(4, 1, 9, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false));
        List<LibraryTuning.Crew> crew = LibraryTuning.get().crew();
        if (crew.isEmpty()) {
            return;
        }
        LibraryTuning.Crew who = crew.get(Math.floorMod(plan.seed() + c.floor(), crew.size()));
        BlockPos desk = corner.offset(10, 1, 9);
        set(10, 1, 9, Blocks.BARREL);
        if (box.isInside(desk) && level.getBlockEntity(desk)
                instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity barrel) {
            barrel.setItem(13, who.log());
        }
        BlockPos stands = corner.offset(7, 1, 10);
        if (box.isInside(stands)) {
            level.addFreshEntity(SwarmSuit.expedition(level.getLevel(), stands, who.name(),
                    who.words().stream().map(Component::getString).toList(), library.id()));
        }
    }

    // ------------------------------------------------------------------ above

    /** The shaft, the stairs round it, and the domed hall on the ground. */
    private void hall() {
        int floor = library.surface() - corner.getY();
        for (int y = LibraryPlan.HEIGHT; y <= floor; y++) {
            for (int x = 0; x <= 15; x++) {
                for (int z = 0; z <= 15; z++) {
                    boolean edge = x == 0 || z == 0 || x == 15 || z == 15;
                    boolean hole = x > 4 && x < 11 && z > 4 && z < 11;
                    int along = x == 0 || x == 15 ? z : x;
                    // books all the way down
                    Block lining = y % 5 == 0 ? palette.border() : along % 5 == 0 ? palette.pillar()
                            : y < floor && random.nextInt(14) != 0 ? palette.shelf() : wall();
                    set(x, y, z, edge ? lining
                            : y == floor && !hole ? palette.floor() : Blocks.AIR);
                }
            }
        }
        rotunda(floor);
        // the first flight goes down along the north wall, from the north-west corner
        fill(3, floor, 1, 12, floor, 2, Blocks.AIR);
        for (int x = 3; x <= 13; x++) {
            set(x, floor + 1, 3, palette.rail());
        }
        set(13, floor + 1, 1, palette.rail());
        set(13, floor + 1, 2, palette.rail());
        for (int i = 4; i <= 11; i++) {
            set(i, floor + 1, 4, palette.rail());
            set(i, floor + 1, 11, palette.rail());
            set(4, floor + 1, i, palette.rail());
            set(11, floor + 1, i, palette.rail());
        }
        flights(floor);
        steps(floor);
    }

    /** Ten steps along a wall, a landing in the corner, and round again, until the atrium's floor. */
    private void flights(int floor) {
        Direction[] way = {Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH};
        int[][] start = {{3, 1}, {13, 3}, {12, 13}, {1, 12}};
        int[][] landing = {{13, 1}, {13, 13}, {1, 13}, {1, 1}};
        int y = floor;
        for (int turn = 0; y > 0; turn = (turn + 1) % 4) {
            Direction d = way[turn];
            for (int i = 0; i < LibraryStructure.FLIGHT; i++, y--) {
                for (int w = 0; w < 2; w++) {
                    int x = start[turn][0] + d.getStepX() * i + (d.getStepX() == 0 ? w : 0);
                    int z = start[turn][1] + d.getStepZ() * i + (d.getStepZ() == 0 ? w : 0);
                    set(x, y, z, stair(palette.stairs(), d.getOpposite()));
                    if (y > 1) {
                        set(x, y - 1, z, palette.stairs().defaultBlockState().setValue(StairBlock.FACING, d)
                                .setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
                    }
                }
            }
            if (y > 0) {
                fill(landing[turn][0], y, landing[turn][1], landing[turn][0] + 1, y, landing[turn][1] + 1,
                        palette.border());
            }
        }
    }

    private void rotunda(int floor) {
        for (int x = 0; x <= 15; x++) {
            for (int z = 0; z <= 15; z++) {
                boolean edge = x == 0 || z == 0 || x == 15 || z == 15;
                for (int y = floor + 1; y <= floor + LibraryPiece.HALL; y++) {
                    int up = y - floor;
                    if (up <= 5 && edge) {
                        int along = x == 0 || x == 15 ? z : x;
                        boolean window = up >= 2 && up <= 4 && along % 5 != 0 && along != 7 && along != 8;
                        set(x, y, z, window ? palette.glass() : along % 5 == 0 ? palette.pillar() : wall());
                    } else if (up == 6) {
                        double r = Math.hypot(x - 7.5, z - 7.5);
                        set(x, y, z, edge || r > 7.6 ? palette.border() : Blocks.AIR);
                    } else if (up > 6) {
                        // half a ball of glass on copper ribs
                        double r = Math.sqrt((x - 7.5) * (x - 7.5) + (z - 7.5) * (z - 7.5) + (up - 6) * (up - 6));
                        boolean rib = x == 7 || x == 8 || z == 7 || z == 8 || up == 7;
                        if (r <= 7.9) {
                            set(x, y, z, r > 6.9 ? rib ? palette.rib() : palette.glass() : Blocks.AIR);
                        }
                    } else {
                        set(x, y, z, Blocks.AIR);
                    }
                }
            }
        }
        for (int i : new int[] {7, 8}) {
            fill(i, floor + 1, 15, i, floor + 3, 15, Blocks.AIR);
            fill(0, floor + 1, i, 0, floor + 3, i, Blocks.AIR);
        }
    }

    /** Out of the south and west doors: steps down to whatever the ground is, on footings. */
    private void steps(int floor) {
        for (int out = 1; out <= LibraryPiece.APRON; out++) {
            for (int i = 5; i <= 10; i++) {
                step(i, 15 + out, floor, out, Direction.NORTH);
                step(-out, i, floor, out, Direction.EAST);
            }
        }
    }

    private void step(int x, int z, int floor, int out, Direction up) {
        int y = floor + 1 - out;
        set(x, y, z, out == 1 ? palette.border().defaultBlockState() : stair(palette.stairs(), up));
        for (int over = y + 1; over <= floor + 4; over++) {
            set(x, over, z, Blocks.AIR);
        }
        for (int under = y - 1; under >= LibraryPlan.HEIGHT; under--) {
            BlockPos at = corner.offset(x, under, z);
            if (!box.isInside(at) || level.getBlockState(at).isSolidRender(level, at)) {
                break;
            }
            set(x, under, z, palette.wall());
        }
    }
}
