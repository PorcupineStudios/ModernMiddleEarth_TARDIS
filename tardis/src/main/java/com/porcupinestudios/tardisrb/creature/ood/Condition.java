package com.porcupinestudios.tardisrb.creature.ood;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** What has been done to an Ood. */
public enum Condition implements StringRepresentable {
    /** Born on the Ood Sphere: carries its second brain in its hands, can't speak aloud, belongs to nobody. */
    WILD("wild"),
    /** Processed by Ood Operations: a translator sphere where the second brain was; obeys anyone. */
    CAPTIVE("captive"),
    /** Speaks through a sphere and is its own master: freed by communion, or a wild Ood given a sphere by a friend. */
    FREE("free");

    public static final Codec<Condition> CODEC = StringRepresentable.fromEnum(Condition::values);
    private final String name;

    Condition(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    /** Whether it carries a translator sphere (and so speaks, and can shock). */
    public boolean sphere() {
        return this != WILD;
    }

    public static Condition byId(int id) {
        return values()[Math.floorMod(id, values().length)];
    }
}
