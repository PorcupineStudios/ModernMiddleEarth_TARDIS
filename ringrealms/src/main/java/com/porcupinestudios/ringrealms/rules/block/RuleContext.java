package com.porcupinestudios.ringrealms.rules.block;

import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** What a rule program reads and changes. The colony implements it; tests use a map. */
public interface RuleContext {
    /** A colony reading ({@link RuleBlocks#READINGS}); unknown names read 0. */
    double read(String name);

    double stock(ResourceLocation item);

    double get(String var);

    void setVar(String var, double value);

    void setQuota(ResourceLocation job, int count);

    void setTarget(ResourceLocation item, int count);

    /** A caravan prefab's reading ({@code home}, {@code members}, {@code cargo}, {@code last_profit}...); 0 if none. */
    default double caravan(String name, String reading) {
        return 0;
    }

    /** Sends a caravan prefab: everything over each sell order's count, and buy each buy order's count. */
    default void sendCaravan(String name, String to, List<com.porcupinestudios.ringrealms.state.Caravan.Order> sell,
            List<com.porcupinestudios.ringrealms.state.Caravan.Order> buy) {
    }
}
