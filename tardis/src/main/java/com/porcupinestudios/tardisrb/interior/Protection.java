package com.porcupinestudios.tardisrb.interior;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.Room;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * The blocks a TARDIS interior was built with can't be broken (Kayla, 2026-12-09: "the Tardis blocks should be
 * unbreakable, to avoid looting"): our own room blocks are unbreakable anyway, and this covers the rest, such as the
 * Create room's Create blocks. A block is protected while it is the block the console room's or an added room's
 * template put there; what players place themselves stays theirs to break. Players in creative mode can still break
 * them (to build and fix rooms). Explosions leave them standing. On while tuning {@code interior.protect_built}.
 * Empty shells (2026-12-10): only their hull, the spur corridors and the service ducts' walls are protected, inside is
 * the players' own. Blocks in the tag {@code tardis_rb:unprotected} (the duct grating, which players lift to lay lines)
 * never are.
 */
public final class Protection {
    /** Each template's blocks by local position (air and structure voids left out), read once. */
    public static final TagKey<Block> UNPROTECTED = TagKey.create(Registries.BLOCK, TardisRB.id("unprotected"));
    private static final Map<ResourceLocation, Map<BlockPos, Block>> TEMPLATES = new HashMap<>();

    private Protection() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Protection::onBreak);
        NeoForge.EVENT_BUS.addListener(Protection::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(Protection::onExplosion);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> TEMPLATES.clear());
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && guarded(event.getPlayer())
                && built(level, event.getPos(), event.getState().getBlock())) {
            event.setCanceled(true);
        }
    }

    private static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Optional<BlockPos> pos = event.getPosition();
        if (pos.isPresent() && event.getEntity().level() instanceof ServerLevel level && guarded(event.getEntity())
                && built(level, pos.get(), event.getState().getBlock())) {
            event.setCanceled(true);
        }
    }

    private static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(Interiors.DIMENSION)) {
            event.getAffectedBlocks().removeIf(p -> built(level, p, level.getBlockState(p).getBlock()));
        }
    }

    private static boolean guarded(Player player) {
        return player == null || !player.isCreative();
    }

    /** Whether {@code block} at {@code pos} is one a room of the TARDIS there was built with. */
    public static boolean built(ServerLevel level, BlockPos pos, Block block) {
        Tuning.Interior t = TardisContent.tuning().interior();
        if (!t.protectBuilt() || block == Blocks.AIR || block.builtInRegistryHolder().is(UNPROTECTED)) {
            return false;
        }
        Optional<TardisRecord> tardis = Interiors.at(level, pos);
        Optional<Interiors.Home> home = tardis.flatMap(r -> Interiors.home(level.getServer(), r))
                .filter(h -> h.level() == level);
        if (home.isEmpty()) {
            return false;
        }
        return built(level, home.get().origin(), tardis.get(), pos, block);
    }

    /** {@link #built(ServerLevel, BlockPos, Block)} for the interior of {@code tardis} at {@code origin}. */
    public static boolean built(ServerLevel level, BlockPos origin, TardisRecord tardis, BlockPos pos, Block block) {
        Tuning.Interior t = TardisContent.tuning().interior();
        if (block.builtInRegistryHolder().is(UNPROTECTED)) {
            return false;
        }
        ResourceLocation consoleRoom = Interiors.room(tardis);
        if (block == blocks(level, consoleRoom).get(pos.subtract(origin.offset(Interiors.roomOffset(level.getServer(),
                consoleRoom))))) {
            return true;
        }
        for (TardisRecord.PlacedRoom placed : tardis.rooms()) {
            Optional<Room> room = TardisContent.room(placed.room());
            Optional<Rooms.Placement> at = Rooms.placement(level.getServer(), origin, placed);
            if (room.isEmpty() || at.isEmpty()) {
                continue;
            }
            BlockPos local = at.get().local(pos);
            // as built in the room's theme (interior/Themes)
            Themes.Applied theme = Themes.applied(Themes.built(placed));
            java.util.Set<Block> hull = Rooms.hull(room.get(), theme).blocks();
            if (hull.contains(block)
                    && at.get().hullCell(room.get().shell().isPresent(), local.getX(), local.getY(), local.getZ())) {
                return true;
            }
            if (room.get().template().isPresent()) {
                net.minecraft.world.level.block.state.BlockState mine = theme.expected(level.getServer(),
                        placed.room(), room.get()).get(local);
                if (mine != null && block == mine.getBlock()) {
                    return true;
                }
            }
            // the duct under a room on the Architect's grid (built with the corridors)
            if (placed.grid().isPresent() && local.getY() < 0 && local.getY() >= -Rooms.DUCT_DEPTH
                    && Architect.corridorHull(tardis).blocks().contains(block)) {
                return true;
            }
        }
        return corridor(origin, tardis, pos, block);
    }

    /** Whether a block is part of an Architect corridor's hull (walls, floor, ceiling, lights, duct walls). */
    private static boolean corridor(BlockPos origin, TardisRecord tardis, BlockPos pos, Block block) {
        if (tardis.corridors().isEmpty() || !Architect.corridorHull(tardis).blocks().contains(block)) {
            return false;
        }
        Grid.Geo g = Grid.geo(origin);
        if (pos.getY() < g.floorY() - Rooms.DUCT_DEPTH || pos.getY() > g.floorY() + g.height() + 1) {
            return false;
        }
        if (tardis.corridors().contains(g.cellAt(pos.getX(), pos.getZ()))) {
            return true;
        }
        // a hallway's stub out to its port
        return Grid.ports(g, Grid.reserved(g, Grid.consoleBox(ServerLifecycleHooks.getCurrentServer(), origin,
                Interiors.room(tardis))))
                .stream().anyMatch(p -> p.stub().stream().anyMatch(c -> Math.abs(c[0] - pos.getX()) <= 1
                        && Math.abs(c[1] - pos.getZ()) <= 1));
    }

    static Map<BlockPos, Block> blocks(ServerLevel level, ResourceLocation id) {
        return TEMPLATES.computeIfAbsent(id, k -> {
            Map<BlockPos, Block> out = new HashMap<>();
            level.getServer().getStructureManager().get(k).ifPresent(s -> {
                CompoundTag tag = s.save(new CompoundTag());
                ListTag palette = tag.getList("palette", Tag.TAG_COMPOUND);
                Block[] byIndex = new Block[palette.size()];
                for (int i = 0; i < palette.size(); i++) {
                    byIndex[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(i))
                            .getBlock();
                }
                for (Tag b : tag.getList("blocks", Tag.TAG_COMPOUND)) {
                    CompoundTag c = (CompoundTag) b;
                    ListTag p = c.getList("pos", Tag.TAG_INT);
                    Block block = byIndex[c.getInt("state")];
                    if (block != Blocks.AIR && block != Blocks.STRUCTURE_VOID) {
                        out.put(new BlockPos(p.getInt(0), p.getInt(1), p.getInt(2)), block);
                    }
                }
            });
            return out;
        });
    }
}
