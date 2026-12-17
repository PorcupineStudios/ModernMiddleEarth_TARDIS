package com.porcupinestudios.ringbearer.api.map;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Who may open the ink map and see which of its layers. Everything is free today; this is the hook for earning it later
 * (a map item, a cartographer, a stormwarden for storm forecasts). A mod {@link #gate}s a layer id and adds a
 * {@link Rule}; the server works out each gated layer per player and sends the hidden ones with the {@link MapRules}.
 * Layers nobody gates are always shown. Server side.
 */
public final class MapAccess {
    /** One mod's say on a layer for a player: empty = no say. The first rule with a say decides. */
    @FunctionalInterface
    public interface Rule {
        Optional<Boolean> canSee(ServerPlayer player, ResourceLocation layer);
    }

    /** The layer id the whole map hangs on: hiding it hides the map. */
    public static final ResourceLocation MAP = ResourceLocation.fromNamespaceAndPath("ringbearer_api", "map");

    private static final Set<ResourceLocation> GATED = new LinkedHashSet<>();
    private static final List<Rule> RULES = new ArrayList<>();

    private MapAccess() {}

    /** Marks a layer as one rules may hide (call at mod construction). */
    public static synchronized void gate(ResourceLocation layer) {
        GATED.add(layer);
    }

    public static synchronized void rule(Rule rule) {
        RULES.add(rule);
    }

    public static synchronized boolean canSee(ServerPlayer player, ResourceLocation layer) {
        for (Rule r : RULES) {
            Optional<Boolean> say = r.canSee(player, layer);
            if (say.isPresent()) {
                return say.get();
            }
        }
        return true;
    }

    /** The gated layers this player may not see. */
    public static synchronized List<ResourceLocation> hidden(ServerPlayer player) {
        List<ResourceLocation> out = new ArrayList<>();
        for (ResourceLocation l : GATED) {
            if (!canSee(player, l)) {
                out.add(l);
            }
        }
        return out;
    }
}
