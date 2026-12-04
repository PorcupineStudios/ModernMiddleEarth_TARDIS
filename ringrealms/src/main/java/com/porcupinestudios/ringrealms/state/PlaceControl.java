package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * What the player set for one building (a room or a site) on its Building Plaque. Places without one use the
 * defaults: their type's name, in use, no worker limit, anyone may live there.
 *
 * @param id the room's or site's place id
 */
public final class PlaceControl {
    public static final Codec<PlaceControl> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(c -> c.id),
            Codec.STRING.optionalFieldOf("name", "").forGetter(c -> c.name),
            Codec.BOOL.optionalFieldOf("open", true).forGetter(c -> c.open),
            Codec.INT.optionalFieldOf("max_workers", -1).forGetter(c -> c.maxWorkers),
            ResourceLocation.CODEC.listOf().optionalFieldOf("races", List.of()).forGetter(c -> c.races),
            Codec.STRING.optionalFieldOf("problem", "").forGetter(c -> c.problem))
            .apply(i, PlaceControl::new));

    public final int id;
    /** The player's name for it; empty = the type's name. */
    public String name;
    /** Closed buildings are kept but not used: nobody lives or works there. */
    public boolean open;
    /** At most this many workers here; -1 = as many as it fits. */
    public int maxWorkers;
    /** Races that may live here; empty = anyone. */
    public final List<ResourceLocation> races;
    /**
     * Why the building no longer measures as its type (a wall or roof broken, a fence gap); empty when it does. A
     * building with a problem is kept, unused, and comes back by itself when it is mended.
     */
    public String problem;

    public PlaceControl(int id, String name, boolean open, int maxWorkers, List<ResourceLocation> races,
            String problem) {
        this.id = id;
        this.name = name;
        this.open = open;
        this.maxWorkers = maxWorkers;
        this.races = new ArrayList<>(races);
        this.problem = problem;
    }

    public PlaceControl(int id) {
        this(id, "", true, -1, List.of(), "");
    }

    public boolean isDefault() {
        return name.isEmpty() && open && maxWorkers < 0 && races.isEmpty() && problem.isEmpty();
    }

    /** In use: open, and measuring as its type. */
    public boolean usable() {
        return open && problem.isEmpty();
    }

    public boolean mayLive(ResourceLocation race) {
        return races.isEmpty() || races.contains(race);
    }

    /** The places this many workers fit, under the limit. */
    public int cap(int fits) {
        return maxWorkers < 0 ? fits : Math.min(fits, maxWorkers);
    }
}
