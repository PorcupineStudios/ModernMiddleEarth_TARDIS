package com.porcupinestudios.ringbearer.harness.sail;

import com.porcupinestudios.ringbearer.harness.HarnessConfig;
import com.porcupinestudios.ringbearer.harness.HarnessMod;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.api.physics.force.ForceTotal;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;

/**
 * A keel's or rudder's grip on the water (harness/docs/sails.md): in water, each physics substep, a share of the
 * ship's sideways speed at it is taken out (an implicit impulse against the ship's mass there, capped: the grip of a
 * wagon wheel's tyre, which stays steady at any step), and a little of its speed along it (drag). The sails' side
 * force so turns into way ahead; set fore and aft it keeps the ship on course; a rudder's grip is turned by its
 * redstone, so the stern is pushed round and the ship turns. The grip acts at the centre of mass's height (a
 * ballasted hull: no capsizing roll from it). Whether it's in water is looked up once a tick.
 */
public class KeelBlockEntity extends BlockEntity implements BlockEntitySubLevelActor {
    private final ForceTotal force = new ForceTotal();
    private boolean wet;
    private double rudderDegrees;
    /** The heading the helmsman holds (radians, world), NaN until first set. */
    private double heldYaw = Double.NaN;
    /** Ships whose rudder was put over lately (game time): their helmsmen take the new heading. */
    private static final java.util.Map<ServerSubLevel, Long> STEERED = new java.util.WeakHashMap<>();
    /** The keel on each ship that steadies it. */
    private static final java.util.Map<ServerSubLevel, KeelBlockEntity> HELM = new java.util.WeakHashMap<>();

    public KeelBlockEntity(BlockPos pos, BlockState state) {
        super(HarnessMod.KEEL_BE.get(), pos, state);
    }

    private Direction bow() {
        return getBlockState().getValue(HorizontalDirectionalBlock.FACING);
    }

    @Override
    public void sable$tick(ServerSubLevel subLevel) {
        if (level == null) {
            return;
        }
        Vector3d posW = subLevel.logicalPose().transformPosition(new Vector3d(worldPosition.getX() + 0.5,
                worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5));
        wet = level.getFluidState(BlockPos.containing(posW.x, posW.y, posW.z)).is(FluidTags.WATER);
        if (getBlockState().getBlock() instanceof KeelBlock k && k.rudder) {
            // left minus right, as Offroad steers wheel mounts: 15 = the rudder hard over
            int left = level.getSignal(worldPosition.relative(bow().getCounterClockWise()), bow().getCounterClockWise());
            int right = level.getSignal(worldPosition.relative(bow().getClockWise()), bow().getClockWise());
            rudderDegrees = (left - right) / 15.0 * HarnessConfig.RUDDER_DEGREES.get();
            if (Math.abs(rudderDegrees) > 0.5) {
                synchronized (STEERED) {
                    STEERED.put(subLevel, level.getGameTime());
                }
            }
        }
        // the helmsman: while the rudder is (or was just) over, the course to hold is wherever she now points
        Vector3d bowW = subLevel.logicalPose().transformNormal(new Vector3d(bow().getStepX(), 0, bow().getStepZ()));
        double yaw = Math.atan2(bowW.x, -bowW.z);
        Long steered;
        synchronized (STEERED) {
            steered = STEERED.get(subLevel);
        }
        if (Double.isNaN(heldYaw) || steered != null && level.getGameTime() - steered < 10) {
            heldYaw = yaw;
        }
    }

    @Override
    public void sable$physicsTick(ServerSubLevel subLevel, RigidBodyHandle handle, double h) {
        KeelType t = HarnessMod.KEELS.of(getBlockState().getBlock());
        if (!wet || t == null) {
            return;
        }
        Pose3dc pose = subLevel.logicalPose();
        MassData mass = subLevel.getMassTracker();
        Vector3d posL = new Vector3d(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5);
        double a = Math.toRadians(rudderDegrees);
        double bx = bow().getStepX();
        double bz = bow().getStepZ();
        Vector3d alongL = new Vector3d(bx * Math.cos(a) - bz * Math.sin(a), 0, bz * Math.cos(a) + bx * Math.sin(a));
        Vector3d alongW = pose.transformNormal(new Vector3d(alongL));
        alongW.y = 0;
        if (alongW.lengthSquared() < 1e-6) {
            return;
        }
        alongW.normalize();
        Vector3d acrossW = new Vector3d(-alongW.z, 0, alongW.x);
        Vector3d v = Sable.HELPER.getVelocity(level, subLevel, posL, new Vector3d());
        double limit = t.maxImpulse() * h * 20;
        Vector3d impulse = new Vector3d(acrossW).mul(grip(mass, pose, posL, acrossW, v, t.lateralGrip(), limit));
        impulse.fma(grip(mass, pose, posL, alongW, v, t.drag(), limit), alongW);
        // at the centre of mass's height, where it was below: as a ballasted hull, the grip steers the ship and holds
        // its course but doesn't roll it over (a light raft was capsized by its own keel, 2026-12-02)
        Vector3d at = new Vector3d(posL.x, mass.getCenterOfMass().y(), posL.z);
        force.applyImpulseAtPoint(mass, at, pose.transformNormalInverse(impulse));
        // one keel per ship (the helm) steadies the whole ship: every keel doing it overcorrected and set it tumbling
        KeelBlockEntity helm;
        synchronized (HELM) {
            helm = HELM.get(subLevel);
            if (helm == null || helm.isRemoved() || !helm.wet) {
                HELM.put(subLevel, this);
                helm = this;
            }
        }
        if (helm != this) {
            handle.applyForcesAndReset(force);
            return;
        }
        // the ship's turning about its own up: a share taken out, and with the rudder amidships the helmsman brings her
        // back to the held course (a damped pull: steady at any step)
        Vector3d omega = new Vector3d(handle.getAngularVelocity()); // world axes
        double turn = t.yawDamping() * omega.y;
        if (t.courseHold() > 0 && !Double.isNaN(heldYaw) && Math.abs(rudderDegrees) < 0.5) {
            Vector3d bowW = pose.transformNormal(new Vector3d(bow().getStepX(), 0, bow().getStepZ()));
            double err = Math.atan2(Math.sin(heldYaw - Math.atan2(bowW.x, -bowW.z)),
                    Math.cos(heldYaw - Math.atan2(bowW.x, -bowW.z)));
            // yaw + is clockwise seen from above (toward +x from -z): about -y
            double wanted = -err * Math.sqrt(t.courseHold()) * 2; // the turn rate that would close it, critically damped
            turn += (omega.y - wanted) * Math.min(0.25, t.courseHold() * h * 10);
        }
        // ballast: a share of the rolling and pitching taken out, so gusts and the sails' heel rock her but don't
        // set her tumbling (a raft rolled at a radian a second without it, 2026-12-02)
        double roll = Math.min(0.5, t.rollDamping());
        handle.applyForcesAndReset(force);
        if (turn != 0 || roll > 0) {
            // and back toward upright, as ballast low in the hull does: the roll rate is drawn to one that would right
            // her (axis ship's up x world up, at righting per second per radian of heel)
            Vector3d upW = pose.transformNormal(new Vector3d(0, 1, 0));
            Vector3d right = new Vector3d(upW).cross(0, 1, 0).mul(t.righting());
            // straight on the spin (no torque: cheap, and the same whatever the ship's mass or shape)
            handle.addLinearAndAngularVelocity(new Vector3d(), new Vector3d((right.x - omega.x) * roll, -turn,
                    (right.z - omega.z) * roll));
        }
    }

    /**
     * The ship's spin in world axes, from how fast points a block off its centre of mass move (half the sum of
     * axis x velocity difference over the three axes): needs no knowledge of the engine's frames.
     */
    static Vector3d spin(net.minecraft.world.level.Level level, ServerSubLevel subLevel, Pose3dc pose, MassData mass) {
        Vector3d c = new Vector3d(mass.getCenterOfMass());
        Vector3d v0 = Sable.HELPER.getVelocity(level, subLevel, c, new Vector3d());
        Vector3d out = new Vector3d();
        for (int i = 0; i < 3; i++) {
            Vector3d axisL = new Vector3d(i == 0 ? 1 : 0, i == 1 ? 1 : 0, i == 2 ? 1 : 0);
            Vector3d dv = Sable.HELPER.getVelocity(level, subLevel, new Vector3d(c).add(axisL), new Vector3d()).sub(v0);
            out.add(pose.transformNormal(axisL).cross(dv));
        }
        return out.mul(0.5);
    }

    /** An angular impulse (ship's axes) as pairs of opposite pushes about the centre of mass: no net push. */
    static void couple(ForceTotal force, MassData mass, Vector3d tau) {
        Vector3d c = new Vector3d(mass.getCenterOfMass());
        // 2 d x F: y x z = x, z x x = y, x x y = z, with d half a block each way
        pair(force, mass, c, new Vector3d(0, 0.5, 0), new Vector3d(0, 0, tau.x));
        pair(force, mass, c, new Vector3d(0, 0, 0.5), new Vector3d(tau.y, 0, 0));
        pair(force, mass, c, new Vector3d(0.5, 0, 0), new Vector3d(0, tau.z, 0));
    }

    private static void pair(ForceTotal force, MassData mass, Vector3d c, Vector3d d, Vector3d f) {
        force.applyImpulseAtPoint(mass, new Vector3d(c).add(d), f);
        force.applyImpulseAtPoint(mass, new Vector3d(c).sub(d), new Vector3d(f).negate());
    }

    /** The impulse along {@code dir} taking {@code share} of the speed that way, at most {@code limit}. */
    static double grip(MassData mass, Pose3dc pose, Vector3d pointL, Vector3d dirW, Vector3d v, double share,
                       double limit) {
        double speed = v.dot(dirW);
        double m = 1 / mass.getInverseNormalMass(pointL, pose.transformNormalInverse(new Vector3d(dirW)));
        if (!(m > 0) || Double.isInfinite(m)) {
            return 0;
        }
        return Math.max(-limit, Math.min(limit, -speed * m * share));
    }
}
