package com.porcupinestudios.ringbearer.harness.sail;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * A keel block's grip on the water: {@code data/<ns>/keel/<name>.json} (harness/docs/sails.md). In water it takes a
 * share of the ship's sideways speed at it out each physics step (as a wagon wheel's tyre grips), so the sails' side
 * force goes into way ahead instead of drifting the ship to leeward: what lets a ship sail across and into the wind.
 *
 * @param lateralGrip share of the sideways speed at the keel taken out each physics step (0..1)
 * @param maxImpulse the most it takes in one step, a block's worth (kg m/s at one block a metre): it can be overpowered
 * @param drag share of the speed along it taken out each step (the hull's drag through the water)
 * @param yawDamping share of the ship's turning taken out each step (a long keel and a helmsman holding course: a
 *                   ship doesn't round up on its own when let go; a rudder still turns it)
 * @param courseHold how firmly the helmsman holds the course while the rudder is amidships (1/s^2; 0 off): the ship
 *                   is brought back to the heading it had when the rudder was last let go
 * @param rollDamping the share of rolling and pitching taken out each physics step (ballast; 0 off, at most 0.5)
 * @param righting   how fast ballast brings a heeled ship upright (1/s per radian of heel; with roll_damping)
 */
public record KeelType(List<ResourceLocation> blocks, double lateralGrip, double maxImpulse, double drag,
                       double yawDamping, double courseHold, double rollDamping, double righting) {
    public static final Codec<KeelType> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.listOf().fieldOf("blocks").forGetter(KeelType::blocks),
            Codec.DOUBLE.optionalFieldOf("lateral_grip", 0.25).forGetter(KeelType::lateralGrip),
            Codec.DOUBLE.optionalFieldOf("max_impulse", 400.0).forGetter(KeelType::maxImpulse),
            Codec.DOUBLE.optionalFieldOf("drag", 0.002).forGetter(KeelType::drag),
            Codec.DOUBLE.optionalFieldOf("yaw_damping", 0.06).forGetter(KeelType::yawDamping),
            Codec.DOUBLE.optionalFieldOf("course_hold", 1.5).forGetter(KeelType::courseHold),
            Codec.DOUBLE.optionalFieldOf("roll_damping", 0.1).forGetter(KeelType::rollDamping),
            Codec.DOUBLE.optionalFieldOf("righting", 1.5).forGetter(KeelType::righting))
            .apply(i, KeelType::new));
}
