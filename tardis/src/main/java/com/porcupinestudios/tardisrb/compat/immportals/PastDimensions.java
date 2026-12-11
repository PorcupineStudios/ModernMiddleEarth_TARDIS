package com.porcupinestudios.tardisrb.compat.immportals;

import com.porcupinestudios.tardisrb.time.PastWorlds;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import qouteall.imm_ptl.core.portal.custom_portal_gen.CustomPortalGeneration;
import qouteall.q_misc_util.dimension.DimIntIdMap;
import qouteall.q_misc_util.dimension.DimensionIntId;

/**
 * Immersive Portals and past worlds. IP numbers every dimension for its packets and tells clients: a past opening or
 * closing renumbers ({@link #changed}), and IP lets go of a past's chunks and portals before it goes ({@link
 * #removing}). Its nether portals, lit in a past, lead to the past of the other side ({@link #inPast}, called by
 * {@code mixin/IntrinsicPortalGenerationMixin}).
 */
public final class PastDimensions {
    private PastDimensions() {}

    public static void changed(MinecraftServer server) {
        // IP 6.0.7's DimIntIdMap.removeUnused removes from the map it is iterating, which breaks fastutil's iterator
        // when more than one dimension went away (crashed the server 2026-12-11 once The Cyberman Mod had unloaded
        // TARDIS interiors and a past then closed). Take the gone ones out first, so it finds nothing to remove.
        DimIntIdMap map = DimensionIntId.getServerMap(server);
        java.util.Set<ResourceKey<Level>> live = new java.util.HashSet<>(server.levelKeys());
        live.add(Level.OVERWORLD);
        live.add(Level.NETHER);
        live.add(Level.END);
        for (ResourceKey<Level> key : List.copyOf(map.getDimIdSet())) {
            if (!live.contains(key)) {
                map.remove(key);
            }
        }
        DimensionIntId.onServerDimensionChanged(server);
    }

    public static void removing(MinecraftServer server, ServerLevel level) {
        NeoForge.EVENT_BUS.post(new de.nick1st.imm_ptl.events.DimensionEvents.BeforeRemovingDimensionEvent(server,
                level));
    }

    /**
     * IP's own nether portal generation, for a portal lit in a past: the same form and numbers, from this past to the
     * past of the other side (made if needed). Null when {@code level} isn't a past or the generation doesn't apply.
     */
    public static CustomPortalGeneration inPast(ServerLevel level, CustomPortalGeneration gen) {
        if (!PastWorlds.isPast(level.dimension())) {
            return null;
        }
        MinecraftServer server = level.getServer();
        ResourceKey<Level> here = PastWorlds.present(server, level.dimension());
        if (!gen.fromDimensions.contains(here)) {
            return null;
        }
        ResourceKey<Level> to = PastWorlds.mapKey(level, gen.toDimension);
        if (!PastWorlds.isPast(to)) {
            return null;
        }
        CustomPortalGeneration copy = new CustomPortalGeneration(List.of(level.dimension()), to, gen.spaceRatioFrom,
                gen.spaceRatioTo, gen.reversible, gen.form, gen.trigger, gen.postInvokeCommands,
                gen.commandsOnGenerated);
        copy.identifier = gen.identifier;
        return copy;
    }
}
