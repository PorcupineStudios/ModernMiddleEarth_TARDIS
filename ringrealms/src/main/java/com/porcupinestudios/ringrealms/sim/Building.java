package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.state.BuildOrder;
import com.porcupinestudios.ringrealms.state.Colony;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Builders putting up blueprints, block by block, paying one item from the stores for each. A blueprint is a
 * structure file: a Create schematic ({@code file:<path under the world's server folder>}) or a structure template
 * ({@code structure:<id>}). Unseen builders earn placements that are put in place while the area is loaded; seen
 * builders place them with their own hands ({@code body/ColonistEntity}), one owed placement each, so watching
 * builds no faster.
 */
public final class Building {
    /** One block of a blueprint, in world space. */
    public record Piece(BlockPos pos, BlockState state) {}

    private static final Map<String, List<Piece>> CACHE = new ConcurrentHashMap<>();
    /** Most placements earned and not yet placed (builders don't bank more than this while waiting). */
    public static final double MAX_OWED = 2048;

    private Building() {}

    public static void earn(Colony colony, double placements) {
        if (colony.builds.isEmpty()) {
            return;
        }
        BuildOrder b = colony.builds.get(0);
        b.owed = Math.min(MAX_OWED, b.owed + placements);
    }

    private static String key(BuildOrder b) {
        return b.source + "|" + b.anchor.asLong() + "|" + b.rotation + "|" + b.mirror;
    }

    /** The blueprint's blocks, bottom layer first; empty when its file can't be read. */
    public static List<Piece> pieces(ServerLevel level, BuildOrder b) {
        return CACHE.computeIfAbsent(key(b), k -> load(level, b));
    }

    private static List<Piece> load(ServerLevel level, BuildOrder b) {
        Optional<CompoundTag> tag = read(level, b.source);
        if (tag.isEmpty()) {
            return List.of();
        }
        var blocks = level.holderLookup(Registries.BLOCK);
        List<BlockState> palette = new ArrayList<>();
        ListTag pal = tag.get().getList("palette", Tag.TAG_COMPOUND);
        if (pal.isEmpty() && tag.get().contains("palettes")) {
            pal = tag.get().getList("palettes", Tag.TAG_LIST).getList(0);
        }
        for (int i = 0; i < pal.size(); i++) {
            palette.add(NbtUtils.readBlockState(blocks, pal.getCompound(i)));
        }
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(rotation(b.rotation)).setMirror(mirror(b.mirror));
        List<Piece> out = new ArrayList<>();
        ListTag list = tag.get().getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag e = list.getCompound(i);
            int idx = e.getInt("state");
            if (idx < 0 || idx >= palette.size()) {
                continue;
            }
            BlockState state = palette.get(idx);
            if (state.isAir() || state.is(Blocks.STRUCTURE_VOID)) {
                continue;
            }
            var pos = e.getList("pos", Tag.TAG_INT);
            BlockPos rel = new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2));
            BlockPos world = StructureTemplate.calculateRelativePosition(settings, rel).offset(b.anchor);
            out.add(new Piece(world, state.mirror(settings.getMirror()).rotate(settings.getRotation())));
        }
        out.sort(Comparator.comparingInt((Piece p) -> p.pos().getY()).thenComparingInt(p -> p.pos().getX())
                .thenComparingInt(p -> p.pos().getZ()));
        return out;
    }

    private static Optional<CompoundTag> read(ServerLevel level, String source) {
        if (source.startsWith("structure:")) {
            ResourceLocation id = ResourceLocation.tryParse(source.substring("structure:".length()));
            if (id == null) {
                return Optional.empty();
            }
            return level.getStructureManager().get(id).map(t -> t.save(new CompoundTag()));
        }
        if (source.startsWith("file:")) {
            Path root = level.getServer().getServerDirectory().toAbsolutePath().normalize();
            Path file = root.resolve(source.substring("file:".length())).normalize();
            if (!file.startsWith(root) || !Files.isRegularFile(file)) {
                RingRealms.LOG.warn("Blueprint {} not found", file);
                return Optional.empty();
            }
            try {
                return Optional.of(NbtIo.readCompressed(file, NbtAccounter.create(64L << 20)));
            } catch (IOException e) {
                RingRealms.LOG.warn("Blueprint {} can't be read: {}", file, e.toString());
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    public static Rotation rotation(String s) {
        for (Rotation r : Rotation.values()) {
            if (r.getSerializedName().equals(s) || r.name().equalsIgnoreCase(s)) {
                return r;
            }
        }
        return Rotation.NONE;
    }

    public static Mirror mirror(String s) {
        for (Mirror m : Mirror.values()) {
            if (m.getSerializedName().equals(s) || m.name().equalsIgnoreCase(s)) {
                return m;
            }
        }
        return Mirror.NONE;
    }

    /**
     * The item a piece costs; AIR for pieces that come with another (a door's upper half, a bed's head, a tall
     * plant's top) or that no item places (water, fire): those are put up free with their partner, or skipped.
     */
    public static Item item(BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return Items.AIR;
        }
        if (state.hasProperty(BlockStateProperties.BED_PART)
                && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
            return Items.AIR;
        }
        return state.getBlock().asItem();
    }

    /** Whether a piece is up: its block stands there (its shape and connections are the world's business). */
    public static boolean standing(ServerLevel level, Piece p) {
        return level.getBlockState(p.pos()).is(p.state().getBlock());
    }

    /** The half put up free with a piece: a door's (or tall plant's) top, a bed's head. */
    static Optional<Piece> partner(Piece p) {
        BlockState s = p.state();
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            return Optional.of(new Piece(p.pos().above(),
                    s.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER)));
        }
        if (s.hasProperty(BlockStateProperties.BED_PART) && s.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT
                && s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return Optional.of(new Piece(p.pos().relative(s.getValue(BlockStateProperties.HORIZONTAL_FACING)),
                    s.setValue(BlockStateProperties.BED_PART, BedPart.HEAD)));
        }
        return Optional.empty();
    }

    /** Most pieces one look for the next piece checks (a big blueprint short of items mustn't stall a tick). */
    public static final int MAX_LOOK = 4096;

    /**
     * The next piece the builders can put up: not yet in the world, its item in the stores, its chunk loaded.
     * Moves {@code next} past pieces already standing; wraps around for skipped ones; finishes the order when every
     * piece stands.
     */
    public static Optional<Piece> nextPiece(ServerLevel level, Colony colony, BuildOrder b) {
        List<Piece> pieces = pieces(level, b);
        if (pieces.isEmpty()) {
            return Optional.empty();
        }
        int missing = 0;
        int look = Math.min(pieces.size(), MAX_LOOK);
        for (int tries = 0; tries < look; tries++) {
            if (b.next >= pieces.size()) {
                b.next = 0;
            }
            Piece p = pieces.get(b.next);
            if (!level.isLoaded(p.pos())) {
                return Optional.empty();
            }
            Item it = item(p.state());
            if (standing(level, p) || it == Items.AIR) {
                // up already, or comes free with its partner, or no item places it (skipped)
                b.next++;
                continue;
            }
            if (colony.stock.count(BuiltInRegistries.ITEM.getKey(it)) <= 0) {
                missing++;
                b.next++;
                continue;
            }
            b.missing = missing;
            return Optional.of(p);
        }
        b.missing = missing;
        if (missing == 0 && look == pieces.size()) {
            finish(level, colony, b);
        }
        return Optional.empty();
    }

    /** Puts one piece up, paying its item. */
    public static boolean place(ServerLevel level, Colony colony, BuildOrder b, Piece p) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item(p.state()));
        if (colony.stock.take(id, 1) != 1) {
            return false;
        }
        // known shape: neighbours don't reshape it (a lone door half would break), as a structure is placed
        level.setBlock(p.pos(), p.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        // the free half that goes with it (a door's top, a bed's head)
        partner(p).filter(q -> level.getBlockState(q.pos()).canBeReplaced())
                .ifPresent(q -> level.setBlock(q.pos(), q.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        b.next++;
        return true;
    }

    private static void finish(ServerLevel level, Colony colony, BuildOrder b) {
        colony.builds.remove(b);
        CACHE.remove(key(b));
        Events.log(level.getServer(), colony, Events.BUILT, null, b.source);
    }

    /** Places what unseen builders earned, while the blueprint's area is loaded. */
    public static void placeOwed(ServerLevel level, Colony colony) {
        placeOwed(level, colony, Integer.MAX_VALUE);
    }

    /** Places up to {@code most} of what builders earned. */
    public static void placeOwed(ServerLevel level, Colony colony, int most) {
        if (colony.builds.isEmpty()) {
            return;
        }
        BuildOrder b = colony.builds.get(0);
        for (int placed = 0; b.owed >= 1 && placed < most; placed++) {
            Optional<Piece> p = nextPiece(level, colony, b);
            if (p.isEmpty() || !place(level, colony, b, p.get())) {
                break;
            }
            b.owed -= 1;
        }
        if (!colony.builds.contains(b)) {
            return;
        }
        if (pieces(level, b).isEmpty()) {
            colony.builds.remove(b); // the file is gone: drop the order
        }
    }

    /** Whether all of a blueprint stands (for tests and screens). */
    public static boolean done(ServerLevel level, BuildOrder b) {
        for (Piece p : pieces(level, b)) {
            if (item(p.state()) != Items.AIR && !standing(level, p)) {
                return false;
            }
        }
        return true;
    }
}
