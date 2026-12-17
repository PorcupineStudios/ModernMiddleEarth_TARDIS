package com.porcupinestudios.tardisrb.compat.cyberman;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.block.Exteriors;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisCollision;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisCollisionBlockEntity;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorBlockEntity;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorContent;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisManualFlight;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisMaterialisation;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisService;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisTravel;

/**
 * Every TARDIS stands as The Cyberman Mod's (Kayla 2026-12-11: "get rid of our Tardis as a block. everything should
 * use their Tardis (exterior)"). Our flight code still decides where a box goes ({@code Exteriors.place/lift}); this
 * shell makes that their exterior block, bound to the machine linked to our record (made the first time, with one of
 * our console rooms inside, data {@code tardis/cyberman_rooms}), and lands it with their rematerialisation. Lifted, the
 * machine is held in their IN_FLIGHT phase (a manual flight with no landing asked for), so their systems treat it as
 * flying until our flight sets it down again.
 */
final class CybermanShell implements Exteriors.Shell {

    private static volatile Rooms rooms = new Rooms(TardisRB.id("capaldi_console_room"),
            CybermanCrashSite.WRECK_ROOM);

    /** Which of our console rooms (their interior registry ids) a new TARDIS gets: a claimed one's, or a wreck's. */
    record Rooms(ResourceLocation claimed, ResourceLocation unclaimed) {}

    static void register() {
        Exteriors.setShell(new CybermanShell());
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new Loader()));
    }

    @Override
    public void place(ServerLevel level, BlockPos base, Direction facing, TardisRecord tardis) {
        MinecraftServer server = level.getServer();
        Optional<TardisSavedData.Machine> linked = CybermanLink.machine(server, tardis);
        if (linked.isEmpty()) {
            create(level, base, facing, tardis);
            return;
        }
        TardisSavedData.Machine m = linked.get();
        if (!(level.dimension().equals(m.dimension) && base.equals(m.exterior))) {
            removeExterior(server, m); // a box of it still standing somewhere else
        }
        if (m.manualEntity != null) {
            TardisManualFlight.finishPilot(server, m); // their own flying box gives way to ours landing
        }
        level.setBlock(base, TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState(), 3);
        if (!(level.getBlockEntity(base) instanceof TardisExteriorBlockEntity ext)) {
            TardisRB.LOG.error("[cyberman] their exterior could not be placed at {}", base);
            return;
        }
        ext.bindTardis(m.id);
        ext.setExterior(m.model);
        ext.setOpen(false);
        turn(ext, facing);
        m.dimension = level.dimension();
        m.exterior = base.immutable();
        m.heading = ext.headingDegrees();
        m.procedure.reset();
        m.manualFlight = false;
        m.landingRequested = false;
        m.surfaceLanding = false;
        m.sourceDimension = m.dimension;
        m.sourcePos = m.exterior;
        m.sourceHeading = m.heading;
        m.targetDimension = m.dimension;
        m.targetPos = m.exterior;
        m.targetHeading = m.heading;
        TardisCollision.install(level, ext);
        // their fade-in and sound; their tick turns it LANDED when it's done
        TardisTravel.phase(server, m, TardisMaterialisation.Phase.REMATERIALISING);
        TardisSavedData.get(server).setDirty();
    }

    /** Their exterior and machine for a record that has none yet, with one of our console rooms inside. */
    static Optional<TardisSavedData.Machine> create(ServerLevel level, BlockPos base, Direction facing,
            TardisRecord tardis) {
        level.setBlock(base, TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState(), 3);
        ResourceLocation room = tardis.claimed() ? rooms.claimed() : rooms.unclaimed();
        try {
            TardisSavedData.Machine m = TardisService.create(level, base, tardis.owner()
                    .orElse(CybermanCrashSite.NOBODY), facing.toYRot(), room);
            if (level.getBlockEntity(base) instanceof TardisExteriorBlockEntity ext) {
                turn(ext, facing);
                m.heading = ext.headingDegrees();
            }
            CybermanLink.link(tardis, m);
            // the Regenerator's "current version" is the one whose room this interior was grown from
            com.sapphic.zetaverse.cybus.mod.tardis.TardisInteriors.find(level.registryAccess(), room)
                    .map(d -> d.template().resolvedLocation())
                    .flatMap(at -> Interiors.versions().stream().filter(v -> v.room().equals(at)).findFirst())
                    .ifPresent(v -> Interiors.setVersion(tardis, v.id()));
            TardisRB.LOG.info("[cyberman] {} stands as their TARDIS {} with our room {}", tardis.name(), m.id, room);
            return Optional.of(m);
        } catch (Exception e) {
            TardisRB.LOG.error("[cyberman] couldn't make {} a Cyberman Mod TARDIS", tardis.name(), e);
            if (level.getBlockState(base).is(TardisExteriorContent.EXTERIOR_BLOCK.get())) {
                level.removeBlock(base, false);
            }
            return Optional.empty();
        }
    }

    @Override
    public Optional<Direction> lift(ServerLevel level, BlockPos base) {
        Optional<TardisExteriorBlockEntity> ext = exterior(level, base);
        if (ext.isEmpty()) {
            return Optional.empty();
        }
        Direction facing = doors(ext.get());
        MinecraftServer server = level.getServer();
        Optional<TardisSavedData.Machine> m = ext.get().tardisId().map(TardisSavedData.get(server).machines::get);
        if (m.isPresent()) {
            if (m.get().open) {
                TardisService.open(server, m.get(), false);
            }
            fly(server, m.get());
        }
        TardisCollision.remove(level, base);
        level.setBlock(base, Blocks.AIR.defaultBlockState(), 3);
        return Optional.of(facing);
    }

    /**
     * Holds the machine in flight with no landing asked for (their tick then leaves it be) while our flight carries
     * the box: the vortex, a loose body, a wormhole.
     */
    static void fly(MinecraftServer server, TardisSavedData.Machine m) {
        if (m.sourcePos == null) {
            m.sourceDimension = m.dimension;
            m.sourcePos = m.exterior;
            m.sourceHeading = m.heading;
        }
        if (m.targetPos == null) {
            m.targetDimension = m.dimension;
            m.targetPos = m.exterior;
            m.targetHeading = m.heading;
        }
        m.manualFlight = true;
        m.landingRequested = false;
        TardisTravel.manualPhase(server, m, TardisMaterialisation.Phase.IN_FLIGHT);
    }

    @Override
    public Optional<Direction> facing(ServerLevel level, BlockPos base) {
        return exterior(level, base).map(CybermanShell::doors);
    }

    @Override
    public Optional<TardisRecord> tardisAt(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        BlockPos anchor = level.getBlockEntity(pos) instanceof TardisCollisionBlockEntity c && c.anchor() != null
                ? c.anchor() : pos;
        return exterior(level, anchor)
                .flatMap(TardisExteriorBlockEntity::tardisId)
                .map(TardisSavedData.get(server).machines::get)
                .map(m -> CybermanLink.record(server, m));
    }

    @Override
    public Optional<String> look(MinecraftServer server, TardisRecord tardis) {
        return CybermanLink.machine(server, tardis).map(m -> m.model).map(ResourceLocation::toString);
    }

    private static Optional<TardisExteriorBlockEntity> exterior(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TardisExteriorBlockEntity ext ? Optional.of(ext) : Optional.empty();
    }

    private static void removeExterior(MinecraftServer server, TardisSavedData.Machine m) {
        ServerLevel at = m.dimension == null ? null : server.getLevel(m.dimension);
        if (at != null && m.exterior != null && exterior(at, m.exterior).flatMap(TardisExteriorBlockEntity::tardisId)
                .filter(m.id::equals).isPresent()) {
            TardisCollision.remove(at, m.exterior);
            at.setBlock(m.exterior, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    /** The way the doors of their box face: out through its doorway. */
    static Direction doors(TardisExteriorBlockEntity ext) {
        Vec3 n = ext.portalFrame().normal();
        return Direction.getNearest(n.x, 0, n.z);
    }

    /** Turns their box so its doors face {@code facing} (their heading is the model's turn, not the doors'). */
    static void turn(TardisExteriorBlockEntity ext, Direction facing) {
        ext.setHeading(facing.toYRot());
        Direction now = doors(ext);
        if (now != facing) {
            ext.setHeading(TardisMaterialisation.heading(ext.headingDegrees() + facing.toYRot() - now.toYRot()));
        }
    }

    private static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new Gson(), "tardis/cyberman_rooms");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller p) {
            files.forEach((file, json) -> {
                try {
                    var obj = GsonHelper.convertToJsonObject(json, file.toString());
                    rooms = new Rooms(ResourceLocation.parse(GsonHelper.getAsString(obj, "claimed")),
                            ResourceLocation.parse(GsonHelper.getAsString(obj, "unclaimed")));
                } catch (RuntimeException e) {
                    TardisRB.LOG.warn("Bad Cyberman rooms file {}: {}", file, e.getMessage());
                }
            });
        }
    }
}
