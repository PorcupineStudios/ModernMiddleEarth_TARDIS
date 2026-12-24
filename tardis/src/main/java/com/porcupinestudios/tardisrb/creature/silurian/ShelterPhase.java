package com.porcupinestudios.tardisrb.creature.silurian;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** How awake a shelter is ({@link ShelterCoreEntity#phase}). */
public enum ShelterPhase implements StringRepresentable {
    /** Put back to sleep by an elder: deaf until the time is up. */
    SLEEPING,
    DORMANT,
    STIRRING,
    AWAKE;

    public static final Codec<ShelterPhase> CODEC = StringRepresentable.fromEnum(ShelterPhase::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Whether Silurians that wake at {@code wakes} are up in this phase. */
    public boolean up(ShelterPhase wakes) {
        return ordinal() >= wakes.ordinal();
    }
}
