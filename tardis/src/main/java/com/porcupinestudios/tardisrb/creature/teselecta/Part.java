package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;

/**
 * What the machine is worked by, one station each, from left to right along the bridge. Each has its own panel
 * ({@link PanelBlock}) and takes one person: nobody walks her and looks about at once.
 */
public enum Part {
    NECK,
    /** The left mouse button: strikes and breaks. */
    LEFT_HAND,
    LEGS,
    /** The right one: uses. */
    RIGHT_HAND,
    SYSTEMS;

    /** The name of its panel, and of what a crew member who works it {@link TeselectaTuning.Post#gives gives}. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("teselecta.panel." + id());
    }

    @Nullable
    public static Part of(String id) {
        for (Part p : values()) {
            if (p.id().equals(id)) {
                return p;
            }
        }
        return null;
    }

    static Part at(int ordinal) {
        return values()[Math.floorMod(ordinal, values().length)];
    }
}
