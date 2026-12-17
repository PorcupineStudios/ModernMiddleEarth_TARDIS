package com.porcupinestudios.tardisrb.flight;

import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.Exteriors;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * The one crash site per world: on the first server start, an unclaimed wrecked TARDIS lands a few blocks from the
 * spawn of the start dimension (Middle-earth in a Middle-earth world, via the shared API's {@code Providers}). The first
 * player to open its door claims it.
 */
public final class CrashSite {
    public static final ResourceLocation HISTORY = TardisRB.id("crash_site");

    private CrashSite() {}

    /**
     * Another mod's TARDIS standing in for our wreck's police box (compat/cyberman, Kayla 2026-12-11: their exterior
     * and door, our interior). True when it placed its own exterior at {@code spot} for {@code wreck}.
     */
    @FunctionalInterface
    public interface Placer {
        boolean place(ServerLevel level, BlockPos spot, Direction facing, TardisRecord wreck);
    }

    private static final List<Placer> PLACERS = new CopyOnWriteArrayList<>();

    public static void addPlacer(Placer placer) {
        PLACERS.add(placer);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> place(e.getServer()));
    }

    /** Makes the crash site if this world has none yet; returns the wreck. */
    public static Optional<TardisRecord> place(MinecraftServer server) {
        TardisManager manager = TardisManager.get(server);
        Tuning.CrashSite t = TardisContent.tuning().crashSite();
        if (manager.crashSitePlaced() || !t.enabled()) {
            return Optional.empty();
        }
        ServerLevel level = server.getLevel(Providers.startDimension(server));
        if (level == null) {
            level = server.overworld();
        }
        BlockPos spawn = com.porcupinestudios.ringbearer.api.world.Worlds.spawn(level).east(t.offset());
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn);
        Tuning.Hop hop = TardisContent.tuning().hop();
        BlockPos spot = Landing.find(level, top, hop.landingRadius(), hop.landingHeight()).orElse(top);
        TardisRecord wreck = manager.create(server, t.name(), Optional.empty());
        if (t.startCharge() > 0) {
            wreck.addCharge(t.startCharge());
        }
        ServerLevel at = level;
        if (PLACERS.stream().noneMatch(p -> p.place(at, spot, Direction.WEST, wreck))) {
            Exteriors.place(level, spot, Direction.WEST, wreck.id());
        }
        wreck.setLocation(Optional.of(GlobalPos.of(level.dimension(), spot)));
        manager.markCrashSitePlaced();
        CompoundTag tag = new CompoundTag();
        tag.putUUID("tardis", wreck.id());
        HistoryLog.get(server).append(new HistoryEntry(server.overworld().getGameTime(), HISTORY, level.dimension(),
                Optional.of(spot), tag));
        TardisRB.LOG.info("[crash site] the wreck landed at {} in {}", spot, level.dimension().location());
        return Optional.of(wreck);
    }
}
