package com.porcupinestudios.stormlight.surge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** What one player's Surges are doing now. On the server and not saved: logging out lets everything go. */
final class SurgeState {
    /** One Surge in the player's hands. */
    record Slot(Surge surge, SurgeTier tier, List<String> modes) {}

    /** The Surges they hold, in the order of {@link Surge}; the keys are this list's slots. */
    List<Slot> slots = List.of();
    /** Which mode each Surge is set to. */
    final Map<Surge, Integer> mode = new EnumMap<>(Surge.class);
    int generation = -1;

    /** The slot whose key is held down, or -1, and for how many ticks. */
    int holding = -1;
    int heldTicks;

    /** Which way they fall while lashed, or null. */
    @Nullable
    Vec3 lash;
    int lashings;
    boolean sliding;
    long boostReady;
    boolean sight;
    /** A Lightweaver's disguise: the race shown, or null. */
    @Nullable
    ResourceLocation disguise;

    /** Division: how far control has slipped (lost past 1), and the block being unmade. */
    double heat;
    @Nullable
    BlockPos unmaking;
    int unmakeTicks;
    /** Progression: healing given toward the next cure. */
    int cureTicks;
    final List<LightDecoy> decoys = new ArrayList<>();
    @Nullable
    Soulcasting.Session casting;

    @Nullable
    Slot slot(int i) {
        return i >= 0 && i < slots.size() ? slots.get(i) : null;
    }

    @Nullable
    SurgeTier tier(Surge surge) {
        for (Slot s : slots) {
            if (s.surge() == surge) {
                return s.tier();
            }
        }
        return null;
    }

    String mode(Slot s) {
        List<String> modes = s.modes();
        return modes.isEmpty() ? "" : modes.get(Math.floorMod(mode.getOrDefault(s.surge(), 0), modes.size()));
    }

    boolean moving() {
        return lash != null || sliding;
    }
}
