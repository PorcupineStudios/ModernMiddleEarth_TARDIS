package com.porcupinestudios.ringbearer.harness.mixin;

import com.porcupinestudios.ringbearer.harness.HarnessConfig;
import com.porcupinestudios.ringbearer.harness.sail.WindSource;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * The wind for Sable's sails and other lift blocks (Create's sails, Simulated's): Sable works their force out from
 * the ship's motion through still air; here the air blows, so the velocity it is given is the ship's less the wind
 * (harness/docs/sails.md). The wind is read once a tick a ship and the same vector reused for each of its sails: a
 * few additions a sail, Sable's own aerodynamics doing the rest. Config {@code sable_sails_wind}.
 */
@Mixin(value = ServerSubLevel.class, remap = false)
abstract class SableSailWindMixin {
    @Unique
    private long ringbearer_harness$windTick = Long.MIN_VALUE;
    @Unique
    private final double[] ringbearer_harness$wind = new double[2];
    @Unique
    private final Vector3d ringbearer_harness$air = new Vector3d();

    @ModifyArg(method = "prePhysicsTick", at = @At(value = "INVOKE",
            target = "Ldev/ryanhcode/sable/api/block/BlockSubLevelLiftProvider;sable$contributeLiftAndDrag(Ldev/ryanhcode/sable/api/block/BlockSubLevelLiftProvider$LiftProviderContext;Ldev/ryanhcode/sable/sublevel/ServerSubLevel;Ldev/ryanhcode/sable/companion/math/Pose3d;DLorg/joml/Vector3dc;Lorg/joml/Vector3dc;Lorg/joml/Vector3d;Lorg/joml/Vector3d;Ldev/ryanhcode/sable/api/block/BlockSubLevelLiftProvider$LiftProviderGroup;)V"),
            index = 4)
    private Vector3dc ringbearer_harness$throughTheWind(Vector3dc velocity) {
        if (!HarnessConfig.SABLE_SAILS_WIND.get()) {
            return velocity;
        }
        ServerSubLevel self = (ServerSubLevel) (Object) this;
        var level = self.getLevel();
        long now = level.getGameTime();
        if (now != ringbearer_harness$windTick) {
            ringbearer_harness$windTick = now;
            var p = self.logicalPose().position();
            double[] w = WindSource.at(level, p.x(), p.y(), p.z(), Math.max(1, p.y() - level.getSeaLevel()));
            double k = HarnessConfig.WIND_SCALE.get();
            ringbearer_harness$wind[0] = w[0] * k;
            ringbearer_harness$wind[1] = w[1] * k;
        }
        return ringbearer_harness$air.set(velocity.x() - ringbearer_harness$wind[0], velocity.y(),
                velocity.z() - ringbearer_harness$wind[1]);
    }
}
