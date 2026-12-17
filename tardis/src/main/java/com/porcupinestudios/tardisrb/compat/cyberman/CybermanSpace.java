package com.porcupinestudios.tardisrb.compat.cyberman;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.space.SpaceTravel;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisFlightEntity;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Their flying TARDIS through our space (Kayla 2026-12-11: "their Tardis needs to be able to go through space").
 * Their manual flight is an entity the pilot rides ({@link TardisFlightEntity}); our sky carries it, pilot and all,
 * up into a planet's orbit layer, round the globe, on to the solar system and back down ({@link SpaceTravel}). Their
 * box can't climb past the world's build height, so it goes up a little below that (data
 * {@code tardis/cyberman_space}: {@code below_top}). Their flight lives in one dimension at a time (it calls the
 * flight off when the box is anywhere else), so each move tells their machine where the box is now.
 */
final class CybermanSpace {
    private static volatile double belowTop = 6;

    private CybermanSpace() {}

    static void register() {
        SpaceTravel.addCarrier(new SpaceTravel.Carrier() {
            @Override
            public boolean carries(Entity vehicle) {
                return vehicle instanceof TardisFlightEntity f && f.machineId() != null;
            }

            @Override
            public double ceiling(Entity vehicle, ServerLevel world) {
                return world.getMaxBuildHeight() - belowTop;
            }
        });
        SpaceTravel.onMoved(CybermanSpace::moved);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new Loader()));
    }

    /** The box went to another place: their machine follows it, so their flight carries on there. */
    static void moved(Entity old, Entity now) {
        if (!(now instanceof TardisFlightEntity f) || f.machineId() == null || now.getServer() == null) {
            return;
        }
        TardisSavedData data = TardisSavedData.get(now.getServer());
        TardisSavedData.Machine m = data.machines.get(f.machineId());
        if (m == null) {
            return;
        }
        m.sourceDimension = now.level().dimension();
        m.targetDimension = now.level().dimension();
        m.manualEntity = now.getUUID();
        m.manualPosition = now.position();
        data.setDirty();
        TardisRB.LOG.debug("[cyberman] {} flew to {} at {}", m.id, now.level().dimension().location(),
                now.blockPosition());
    }

    private static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new Gson(), "tardis/cyberman_space");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller p) {
            files.forEach((file, json) -> {
                try {
                    belowTop = GsonHelper.getAsDouble(GsonHelper.convertToJsonObject(json, file.toString()),
                            "below_top");
                } catch (RuntimeException e) {
                    TardisRB.LOG.warn("Bad Cyberman space file {}: {}", file, e.getMessage());
                }
            });
        }
    }
}
