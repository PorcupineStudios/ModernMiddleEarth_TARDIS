package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;

/**
 * A crime case: who is accused, who really did it (none when the accusation is false), how it came to light and how
 * it was judged.
 */
public final class Case {
    public static final Codec<Case> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(c -> c.id),
            Codec.STRING.fieldOf("crime").forGetter(c -> c.crime),
            UUIDUtil.CODEC.fieldOf("accused").forGetter(c -> c.accused),
            UUIDUtil.CODEC.optionalFieldOf("culprit").forGetter(c -> Optional.ofNullable(c.culprit)),
            UUIDUtil.CODEC.optionalFieldOf("victim").forGetter(c -> Optional.ofNullable(c.victim)),
            Codec.STRING.fieldOf("evidence").forGetter(c -> c.evidence),
            UUIDUtil.CODEC.optionalFieldOf("by").forGetter(c -> Optional.ofNullable(c.by)),
            Codec.LONG.fieldOf("at").forGetter(c -> c.at),
            Codec.STRING.optionalFieldOf("status", "open").forGetter(c -> c.status),
            Codec.STRING.optionalFieldOf("punishment", "").forGetter(c -> c.punishment),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("loot", Map.of())
                    .forGetter(c -> c.loot))
            .apply(i, (id, crime, accused, culprit, victim, evidence, by, at, status, punishment, loot) -> {
                Case c = new Case(id, crime, accused, culprit.orElse(null), victim.orElse(null), evidence,
                        by.orElse(null), at, loot);
                c.status = status;
                c.punishment = punishment;
                return c;
            }));

    public static final String OPEN = "open";
    public static final String GUILTY = "guilty";
    public static final String INNOCENT = "innocent";
    public static final String DROPPED = "dropped";

    public final int id;
    /** theft, assault, murder, desertion, escape */
    public final String crime;
    public final UUID accused;
    /** Who really did it; null when the accusation is false. */
    public final UUID culprit;
    public final UUID victim;
    /** guard or witness */
    public final String evidence;
    /** The guard or witness who brought it. */
    public final UUID by;
    public final long at;
    public String status;
    public String punishment;
    /** What the culprit took (returned to the stores when convicted). */
    public final Map<ResourceLocation, Integer> loot;

    public Case(int id, String crime, UUID accused, UUID culprit, UUID victim, String evidence, UUID by, long at,
            Map<ResourceLocation, Integer> loot) {
        this.id = id;
        this.crime = crime;
        this.accused = accused;
        this.culprit = culprit;
        this.victim = victim;
        this.evidence = evidence;
        this.by = by;
        this.at = at;
        this.status = OPEN;
        this.punishment = "";
        this.loot = new HashMap<>(loot);
    }

    public boolean open() {
        return status.equals(OPEN);
    }

    /** Whether the accused really did it. */
    public boolean isTrue() {
        return accused.equals(culprit);
    }
}
