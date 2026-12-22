package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * "You should kill us all on sight": where a transmitter plays a Silent's own words, everyone obeys them. Mobs that
 * can fight and aren't monsters (golems, wolves, soldiers, townsfolk with a blade) attack every Silent they see,
 * suggestions not to raise a hand don't hold, and no Silent comes there of its own will.
 */
public final class Broadcasts {
    /** Mobs that obey though they are monsters, and any a pack adds. */
    static final TagKey<EntityType<?>> OBEYS = TagKey.create(Registries.ENTITY_TYPE, TardisRB.id("silence/obeys"));
    /** Mobs that never do. */
    static final TagKey<EntityType<?>> DEAF = TagKey.create(Registries.ENTITY_TYPE, TardisRB.id("silence/deaf"));

    private static final Map<Level, Set<BlockPos>> ON = new WeakHashMap<>();

    private Broadcasts() {}

    /** A transmitter says whether it is on the air (its block entity calls this as it changes, loads and unloads). */
    public static void set(Level level, BlockPos pos, boolean on) {
        Set<BlockPos> set = ON.computeIfAbsent(level, l -> new HashSet<>());
        if (on) {
            set.add(pos.immutable());
        } else {
            set.remove(pos);
        }
    }

    public static boolean reaches(Level level, Vec3 at) {
        Set<BlockPos> set = ON.get(level);
        if (set == null || set.isEmpty()) {
            return false;
        }
        return within(level, at, SilenceTuning.get().gear().broadcastRadius());
    }

    /** Whether a transmitter on the air stands within {@code r} blocks of a place. */
    static boolean within(Level level, Vec3 at, double r) {
        for (BlockPos p : ON.getOrDefault(level, Set.of())) {
            if (p.closerToCenterThan(at, r)) {
                return true;
            }
        }
        return false;
    }

    static boolean obeys(Mob m) {
        return !(m instanceof SilentEntity) && !m.getType().is(DEAF)
                && (m.getType().is(OBEYS) || !(m instanceof Enemy))
                && m.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE);
    }

    /** Sets everyone who hears the broadcast and sees this Silent on it. */
    static void rouse(ServerLevel level, SilentEntity silent) {
        if (!reaches(level, silent.position())) {
            return;
        }
        for (Mob m : level.getEntitiesOfClass(Mob.class, silent.getBoundingBox().inflate(24), Broadcasts::obeys)) {
            if (m.getTarget() != silent && m.getSensing().hasLineOfSight(silent)) {
                m.setTarget(silent);
            }
        }
    }
}
