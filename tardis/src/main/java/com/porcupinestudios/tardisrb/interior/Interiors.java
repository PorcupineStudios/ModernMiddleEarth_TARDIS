package com.porcupinestudios.tardisrb.interior;

import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.Exteriors;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.door.Doors;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.InteriorVersion;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Interiors: every TARDIS gets a plot in one shared void dimension ({@code tardis_rb:interior}), spaced
 * {@code plot_spacing} blocks apart along x. The console room (Aaron 2026-11-04: the Capaldi room) is a structure
 * template from the tuning file, placed when the plot is handed out. A block's TARDIS is found from its plot.
 */
public final class Interiors {
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, TardisRB.id("interior"));

    private Interiors() {}

    /** Where a TARDIS keeps which console room version it has ({@code version}: an {@link InteriorVersion} id). */
    public static final String MODULE = "tardis_rb:interior";

    /** The console room versions, in the Regenerator's order (tuning {@code interior.versions}). */
    public static java.util.List<InteriorVersion> versions() {
        return TardisContent.tuning().interior().versions();
    }

    public static Optional<InteriorVersion> version(String id) {
        return versions().stream().filter(v -> v.id().equals(id)).findFirst();
    }

    /**
     * The version a TARDIS's console room is: the one it was last regenerated into, else the one built from the
     * tuning's {@code interior.room} (a TARDIS from before versions), else none.
     */
    public static Optional<InteriorVersion> version(TardisRecord tardis) {
        String id = tardis.moduleData(MODULE).getString("version");
        Optional<InteriorVersion> set = version(id);
        if (set.isPresent()) {
            return set;
        }
        ResourceLocation room = TardisContent.tuning().interior().room();
        return versions().stream().filter(v -> v.room().equals(room)).findFirst();
    }

    public static void setVersion(TardisRecord tardis, String id) {
        net.minecraft.nbt.CompoundTag tag = tardis.moduleData(MODULE);
        tag.putString("version", id);
        tardis.setModuleData(MODULE, tag);
    }

    /** The console room structure of a TARDIS (its version's, else the tuning's). */
    public static ResourceLocation room(TardisRecord tardis) {
        return version(tardis).map(InteriorVersion::room).orElse(TardisContent.tuning().interior().room());
    }

    /** Whether a TARDIS's console draws its own arches (its version's {@code console_shell}). */
    public static boolean consoleShell(TardisRecord tardis) {
        return version(tardis).map(InteriorVersion::consoleShell)
                .orElse(TardisContent.tuning().interior().consoleShell());
    }

    public static Optional<ServerLevel> level(MinecraftServer server) {
        return Optional.ofNullable(server.getLevel(DIMENSION));
    }

    public static BlockPos origin(int plot) {
        Tuning.Interior t = TardisContent.tuning().interior();
        return new BlockPos(plot * t.plotSpacing(), t.floorY(), 0);
    }

    /** The plot a position in the interior dimension belongs to. */
    public static int plotAt(BlockPos pos) {
        int spacing = TardisContent.tuning().interior().plotSpacing();
        return Math.floorDiv(pos.getX() + spacing / 2, spacing);
    }

    /** Finders for interiors another mod's TARDIS keeps in its own dimensions (compat/cyberman). */
    private static final List<BiFunction<ServerLevel, BlockPos, Optional<TardisRecord>>> LOCATORS =
            new CopyOnWriteArrayList<>();

    /** Lets {@link #at} find our TARDIS record for a position in another mod's TARDIS interior. */
    public static void addLocator(BiFunction<ServerLevel, BlockPos, Optional<TardisRecord>> locator) {
        LOCATORS.add(locator);
    }

    /** The TARDIS whose interior this position is in: one of our plots, or another mod's interior linked to a record. */
    public static Optional<TardisRecord> at(ServerLevel level, BlockPos pos) {
        if (!level.dimension().equals(DIMENSION)) {
            for (BiFunction<ServerLevel, BlockPos, Optional<TardisRecord>> locator : LOCATORS) {
                Optional<TardisRecord> found = locator.apply(level, pos);
                if (found.isPresent()) {
                    return found;
                }
            }
            return Optional.empty();
        }
        return TardisManager.get(level.getServer()).byPlot(plotAt(pos));
    }

    /**
     * Where a TARDIS's interior is: the level, the origin our room code builds from (the floor in front of the
     * console) and where a player arrives. One of our plots, or another mod's interior dimension (compat/cyberman:
     * The Cyberman Mod's, with our console room built in it), and the console room's template.
     */
    public record Home(ServerLevel level, BlockPos origin, BlockPos spawn, ResourceLocation room) {}

    private static final List<BiFunction<MinecraftServer, TardisRecord, Optional<Home>>> HOMES =
            new CopyOnWriteArrayList<>();

    /** Lets another mod's TARDIS say where a record's interior is. */
    public static void addHome(BiFunction<MinecraftServer, TardisRecord, Optional<Home>> finder) {
        HOMES.add(finder);
    }

    private static Optional<Home> otherHome(MinecraftServer server, TardisRecord tardis) {
        for (BiFunction<MinecraftServer, TardisRecord, Optional<Home>> finder : HOMES) {
            Optional<Home> found = finder.apply(server, tardis);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    /** Where a player steps in: a level, a spot and the way they face. */
    public record Entrance(ServerLevel level, net.minecraft.world.phys.Vec3 at, float yaw) {}

    private static final List<BiFunction<MinecraftServer, TardisRecord, Optional<Entrance>>> ENTRANCES =
            new CopyOnWriteArrayList<>();
    private static final List<java.util.function.BiPredicate<MinecraftServer, TardisRecord>> FOREIGN =
            new CopyOnWriteArrayList<>();

    /**
     * Lets another mod's TARDIS say where a player steps into a record's interior, whether or not that interior is
     * one our rooms can be built in (The Cyberman Mod's own interiors are not; {@code /tardis enter} still goes in).
     */
    public static void addEntrance(BiFunction<MinecraftServer, TardisRecord, Optional<Entrance>> finder) {
        ENTRANCES.add(finder);
    }

    /**
     * Lets another mod claim a record's interior: such a TARDIS never gets one of our plots (its interior is the other
     * mod's, found by {@link #addHome} when it is one of our rooms and by {@link #addEntrance} always).
     */
    public static void addForeign(java.util.function.BiPredicate<MinecraftServer, TardisRecord> test) {
        FOREIGN.add(test);
    }

    /** Whether another mod keeps this TARDIS's interior ({@link #addForeign}): no plot of ours is ever built for it. */
    public static boolean foreign(MinecraftServer server, TardisRecord tardis) {
        for (java.util.function.BiPredicate<MinecraftServer, TardisRecord> test : FOREIGN) {
            if (test.test(server, tardis)) {
                return true;
            }
        }
        return false;
    }

    /** The interior of {@code tardis} as it stands (empty if it has none yet). */
    public static Optional<Home> home(MinecraftServer server, TardisRecord tardis) {
        Optional<Home> other = otherHome(server, tardis);
        if (other.isPresent() || tardis.plot() < 0) {
            return other;
        }
        return level(server).map(l -> new Home(l, origin(tardis.plot()), spawn(tardis),
                TardisContent.tuning().interior().room()));
    }

    /** {@link #home}, building our first console room in a plot if the TARDIS has no interior anywhere yet. */
    public static Optional<Home> ensureHome(MinecraftServer server, TardisRecord tardis) {
        Optional<Home> other = otherHome(server, tardis);
        if (other.isPresent()) {
            return other;
        }
        return ensure(server, tardis) ? home(server, tardis) : Optional.empty();
    }

    /** Players standing in the interior of {@code tardis}. */
    public static List<ServerPlayer> aboard(MinecraftServer server, TardisRecord tardis) {
        Optional<Home> h = home(server, tardis);
        if (h.isEmpty()) {
            return List.of();
        }
        List<ServerPlayer> out = new java.util.ArrayList<>();
        for (ServerPlayer p : h.get().level().players()) {
            if (at(h.get().level(), p.blockPosition()).filter(t -> t.id().equals(tardis.id())).isPresent()) {
                out.add(p);
            }
        }
        return out;
    }

    /** Hands out a plot and builds the first console room, once. Returns false if it couldn't be built. */
    public static boolean ensure(MinecraftServer server, TardisRecord tardis) {
        if (tardis.plot() >= 0) {
            return true;
        }
        if (foreign(server, tardis)) {
            return false; // another mod's interior (compat/cyberman): never one of our plots as well
        }
        Optional<ServerLevel> level = level(server);
        if (level.isEmpty()) {
            TardisRB.LOG.error("[interior] dimension {} is missing", DIMENSION.location());
            return false;
        }
        Tuning.Interior t = TardisContent.tuning().interior();
        Optional<StructureTemplate> room = level.get().getStructureManager().get(room(tardis));
        if (room.isEmpty()) {
            TardisRB.LOG.error("[interior] room template {} is missing", room(tardis));
            return false;
        }
        int plot = TardisManager.get(server).assignPlot(tardis);
        build(level.get(), origin(plot), room.get());
        return true;
    }

    /**
     * Builds the console room with its origin at {@code origin} (the floor in front of the console). Game tests build
     * one anywhere.
     */
    public static void build(ServerLevel level, BlockPos origin, StructureTemplate room) {
        BlockPos corner = origin.offset(offset(room));
        room.placeInWorld(level, corner, corner, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
    }

    /**
     * Moves a TARDIS into a fresh plot with a newly built console room and its rooms rebuilt on the current layout
     * (for interiors made before a layout change). The old plot is left as it is. Players inside are moved along.
     */
    public static boolean rebuild(MinecraftServer server, TardisRecord tardis) {
        if (foreign(server, tardis)) {
            return false; // another mod's interior: the Regenerator rebuilds ours in place there
        }
        Optional<ServerLevel> level = level(server);
        Optional<StructureTemplate> room = level.flatMap(l -> l.getStructureManager().get(room(tardis)));
        if (level.isEmpty() || room.isEmpty()) {
            return false;
        }
        Doors.close(server, tardis);
        int old = tardis.plot();
        int plot = TardisManager.get(server).newPlot(tardis);
        build(level.get(), origin(plot), room.get());
        Rooms.rebuild(level.get(), origin(plot), tardis);
        if (old >= 0) {
            for (ServerPlayer p : level.get().players()) {
                if (plotAt(p.blockPosition()) == old) {
                    BlockPos at = spawn(tardis);
                    p.teleportTo(level.get(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180F, 0F);
                }
            }
        }
        TardisRB.LOG.info("[interior] {} rebuilt in plot {} (was {})", tardis.name(), plot, old);
        return true;
    }

    /**
     * Where a console room's template corner goes from the plot origin: the template's own console block lands on
     * {@code interior.console} (so a room may reach as deep or as wide as it likes, 2026-12-09: the Create room's
     * engine pit); a template without a console uses {@code interior.room_offset}.
     */
    public static BlockPos offset(StructureTemplate room) {
        Tuning.Interior t = TardisContent.tuning().interior();
        return room.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), TardisBlocks.CONSOLE.get()).stream()
                .findFirst().map(b -> t.console().subtract(b.pos())).orElse(t.roomOffset());
    }

    /** {@link #offset(StructureTemplate)} for the console room in use now. */
    public static BlockPos roomOffset(MinecraftServer server) {
        return roomOffset(server, TardisContent.tuning().interior().room());
    }

    /** {@link #offset(StructureTemplate)} for console room {@code room}. */
    public static BlockPos roomOffset(MinecraftServer server, ResourceLocation room) {
        Tuning.Interior t = TardisContent.tuning().interior();
        return server.getStructureManager().get(room).map(Interiors::offset).orElse(t.roomOffset());
    }

    /** Where a player appears inside. */
    public static BlockPos spawn(TardisRecord tardis) {
        return origin(tardis.plot()).offset(TardisContent.tuning().interior().spawn());
    }

    public static boolean enter(ServerPlayer player, TardisRecord tardis) {
        for (BiFunction<MinecraftServer, TardisRecord, Optional<Entrance>> finder : ENTRANCES) {
            Optional<Entrance> in = finder.apply(player.server, tardis);
            if (in.isPresent()) {
                player.teleportTo(in.get().level(), in.get().at().x, in.get().at().y, in.get().at().z, in.get().yaw(),
                        0F);
                return true;
            }
        }
        Optional<Home> home = ensureHome(player.server, tardis);
        if (home.isEmpty()) {
            return false;
        }
        ServerLevel level = home.get().level();
        BlockPos at = home.get().spawn();
        // the spawn is just inside the main doors, looking at the console
        player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180F, 0F);
        return true;
    }

    /** Walks the player out in front of the exterior; false when the TARDIS isn't standing anywhere. */
    public static boolean exit(ServerPlayer player, TardisRecord tardis) {
        Optional<GlobalPos> where = tardis.location();
        if (where.isEmpty()) {
            return false;
        }
        ServerLevel level = player.server.getLevel(where.get().dimension());
        if (level == null) {
            return false;
        }
        Direction facing = Exteriors.facing(level, where.get().pos());
        BlockPos out = where.get().pos().relative(facing);
        player.teleportTo(level, out.getX() + 0.5, out.getY(), out.getZ() + 0.5, facing.toYRot(), 0F);
        return true;
    }
}
