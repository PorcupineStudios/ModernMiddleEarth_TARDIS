package com.porcupinestudios.tardisrb.creature.ood;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** What the Ood, as one mind, think of a player; the numbers between them are data ({@link OodTuning.Regard}). */
public enum Standing implements StringRepresentable {
    FEARED("feared"), STRANGER("stranger"), FRIEND("friend"), KIN("kin");

    public static final Codec<Standing> CODEC = StringRepresentable.fromEnum(Standing::values);
    private final String name;

    Standing(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public boolean atLeast(Standing other) {
        return ordinal() >= other.ordinal();
    }
}
