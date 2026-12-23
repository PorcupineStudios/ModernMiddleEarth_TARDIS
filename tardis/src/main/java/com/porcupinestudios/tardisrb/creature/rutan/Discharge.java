package com.porcupinestudios.tardisrb.creature.rutan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * A Rutan letting go of its charge: it leaps from body to body, bites harder through water and metal, and a lightning
 * rod near the first target takes the lot.
 */
public final class Discharge {
    private Discharge() {}

    /** Lets go at this target. Gives the points the arc passes, the Rutan's own first. */
    public static List<Vec3> at(ServerLevel level, Rutan from, LivingEntity target) {
        RutanSettings.Shock rules = RutanSettings.get().shock();
        List<Vec3> path = new ArrayList<>();
        path.add(from.position().add(0, from.getBbHeight() * 0.55, 0));
        Optional<BlockPos> rod = conductor(level, target.blockPosition(), rules.ground());
        if (rod.isPresent()) {
            Vec3 at = Vec3.atCenterOf(rod.get());
            path.add(at);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.4, at.z, 24, 0.2, 0.4, 0.2, 0.3);
            return path;
        }
        Set<LivingEntity> hit = new HashSet<>();
        LivingEntity next = target;
        float damage = rules.damage();
        for (int leap = 0; next != null && leap <= rules.jumps(); leap++) {
            LivingEntity now = next;
            hit.add(now);
            path.add(now.position().add(0, now.getBbHeight() * 0.6, 0));
            now.hurt(level.damageSources().source(Rutans.SHOCK, from), damage * conducts(now, rules));
            damage *= rules.fade();
            next = level.getEntitiesOfClass(LivingEntity.class, now.getBoundingBox().inflate(rules.jumpRange()),
                    e -> !hit.contains(e) && e != from && e.isAlive() && from.canAttack(e) && now.hasLineOfSight(e))
                    .stream().min(Comparator.comparingDouble(now::distanceToSqr)).orElse(null);
        }
        return path;
    }

    /** What a body's water and metal make of the damage. */
    static float conducts(LivingEntity body, RutanSettings.Shock rules) {
        float by = body.isInWaterRainOrBubble() ? rules.wet() : 1;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.isArmor() && body.getItemBySlot(slot).is(Rutans.METAL_ARMOUR)) {
                by += rules.metal();
            }
        }
        return by;
    }

    private static Optional<BlockPos> conductor(ServerLevel level, BlockPos about, int range) {
        return range <= 0 ? Optional.empty() : BlockPos.findClosestMatch(about, range, range,
                p -> level.getBlockState(p).is(Rutans.GROUNDS));
    }
}
