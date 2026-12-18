package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.ringbearer.api.rig.RigDriver;
import com.porcupinestudios.ringbearer.api.rig.RigHost;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the fauna share: their rig's synced state, strikes landed at a bone, and the client's spren and particles. */
public final class RigBits {
    private RigBits() {
    }

    /**
     * Client effects (set by the client's setup; common code never names client classes): luckspren round a living
     * skyeel or chasmfiend, smokespren leaving a dead chasmfiend.
     */
    public static Consumer<Mob> luckspren = m -> { };
    public static Consumer<Mob> smokespren = m -> { };

    public static float get(SynchedEntityData data, EntityDataAccessor<CompoundTag> key, String name) {
        return data.get(key).getFloat(name);
    }

    public static void set(SynchedEntityData data, EntityDataAccessor<CompoundTag> key, String name, float value) {
        CompoundTag t = data.get(key).copy();
        t.putFloat(name, value);
        data.set(key, t);
    }

    /**
     * A blow landing at a point of a bone now (a claw tip, the jaws): every living thing within {@code radius} of it
     * but the attacker and its allies takes {@code damage} and is thrown back from it. Returns how many were hit.
     */
    public static <T extends Mob & RigHost> int strike(T mob, String bone, float x, float y, float z, double radius,
            float damage, double knock, java.util.function.Predicate<LivingEntity> spare) {
        return strike(mob, bone, x, y, z, radius, e -> damage, knock, spare);
    }

    /** The same, the damage per creature hit (a cap on players, say). */
    public static <T extends Mob & RigHost> int strike(T mob, String bone, float x, float y, float z, double radius,
            java.util.function.ToDoubleFunction<LivingEntity> damageFor, double knock,
            java.util.function.Predicate<LivingEntity> spare) {
        Vec3 at = mob.rig().bonePoint(bone, x, y, z);
        AABB box = new AABB(at, at).inflate(radius);
        int hit = 0;
        for (LivingEntity e : mob.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != mob && e.isAlive() && !spare.test(e) && !(e instanceof Entity p && mob.rig().ownPart(p)))) {
            if (e.hurt(mob.damageSources().mobAttack(mob), (float) damageFor.applyAsDouble(e))) {
                hit++;
                Vec3 push = e.position().subtract(at).multiply(1, 0, 1);
                if (push.lengthSqr() > 1e-4) {
                    push = push.normalize().scale(knock);
                    e.push(push.x, 0.25 * knock, push.z);
                    e.hurtMarked = true;
                }
            }
        }
        return hit;
    }

    /** Plays a sound at the mob, its pitch a little varied. */
    public static void sound(Mob mob, SoundEvent s, float volume, float pitch) {
        mob.playSound(s, volume, pitch * (0.92f + mob.getRandom().nextFloat() * 0.16f));
    }

    /** The driver's footprint helpers every rigged fauna forwards. */
    public static boolean ownPart(RigDriver rig, Entity other) {
        return rig.ownPart(other);
    }
}
