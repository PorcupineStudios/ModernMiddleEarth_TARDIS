package com.porcupinestudios.stormlight.entity.spren;

import com.porcupinestudios.stormlight.StormlightArchive;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/**
 * The nine kinds of spren that bond Radiants, each its own entity type of one class ({@link RadiantSpren}). What each
 * looks like in each realm, and where that comes from: {@code docs/plans/roshar-spren.md}. The three great spren
 * (Bondsmiths) are not here.
 */
public enum SprenKind {
    // id, order, flies in Roshar, looks (rigs made by tools/spren.py), spawn egg colours
    HONORSPREN("honorspren", "windrunner", true, 3, 0x9CC8F0, 0xEAF6FF),
    HIGHSPREN("highspren", "skybreaker", true, 2, 0x06060E, 0xFFFFFF),
    ASHSPREN("ashspren", "dustbringer", false, 2, 0xDED9D3, 0xD8521E),
    CULTIVATIONSPREN("cultivationspren", "edgedancer", false, 2, 0x568E3E, 0xD6EEEC),
    MISTSPREN("mistspren", "truthwatcher", false, 2, 0xC4CCDC, 0xF2F4FA),
    CRYPTIC("cryptic", "lightweaver", false, 2, 0x22202E, 0x8E88B8),
    INKSPREN("inkspren", "elsecaller", false, 2, 0x14131A, 0x6A5C9C),
    REACHER("reacher", "willshaper", true, 2, 0xB0763A, 0xFFF0C8),
    PEAKSPREN("peakspren", "stoneward", false, 3, 0x74706C, 0xFF962E);

    private final String id;
    private final String order;
    private final boolean flies;
    private final int looks;
    final int eggBack;
    final int eggSpots;

    SprenKind(String id, String order, boolean flies, int looks, int eggBack, int eggSpots) {
        this.id = id;
        this.order = order;
        this.flies = flies;
        this.looks = looks;
        this.eggBack = eggBack;
        this.eggSpots = eggSpots;
    }

    /** The entity type's path and the faction's id: {@code honorspren}. */
    public String id() {
        return id;
    }

    public ResourceLocation location() {
        return StormlightArchive.id(id);
    }

    /** The Radiant order this kind bonds: {@code windrunner}. */
    public String order() {
        return order;
    }

    /** Whether its Roshar form moves through the air; the others keep to the ground and climb walls. */
    public boolean flies() {
        return flies;
    }

    /** Whether its Roshar form is a flat thing that glides over the faces of blocks, walls and ceilings too. */
    public boolean glides() {
        return this == CRYPTIC;
    }

    /** How many different bodies it has. */
    public int looks() {
        return looks;
    }

    @Nullable
    public static SprenKind of(EntityType<?> type) {
        for (SprenKind k : values()) {
            if (RadiantSprens.type(k) == type) {
                return k;
            }
        }
        return null;
    }

    @Nullable
    public static SprenKind byId(String id) {
        for (SprenKind k : values()) {
            if (k.id.equals(id)) {
                return k;
            }
        }
        return null;
    }
}
