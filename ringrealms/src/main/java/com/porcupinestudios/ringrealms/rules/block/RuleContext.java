package com.porcupinestudios.ringrealms.rules.block;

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
}
