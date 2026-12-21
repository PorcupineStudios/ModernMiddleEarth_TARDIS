package com.porcupinestudios.ringbearer.api.navigation;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Moving a big body along its path (phase 2 of {@code docs/plans/large-creature-navigation.md}, "steering instead of
 * node hopping"). Vanilla's move control turns a mob up to 90 degrees a tick straight at the next path node and walks
 * at full speed whatever the angle, so a big creature snaps round at every node, slides sideways and zigzags along
 * the block grid, and its feet (the rig) can't follow any of it.
 * <p>
 * This one, while the creature's {@link SizeProfile} applies, steers by pure pursuit (Coulter, "Implementation of the
 * Pure Pursuit Path Tracking Algorithm", CMU-RI-TR-92-01, 1992): it heads for a point a look-ahead distance along the
 * path (about its body length), turns toward it no faster than the profile's {@code turn}, and slows the sharper the
 * turn, so a big creature swings wide round corners and turns on the spot only when it must. Otherwise (small, or no
 * profile) it is vanilla's.
 * <p>
 * A mob uses it by setting {@code moveControl = new SteeringMoveControl(this)} in its constructor, with
 * {@link LargeNavigation} from {@code createNavigation}.
 */
public class SteeringMoveControl extends MoveControl {
    public SteeringMoveControl(Mob mob) {
        super(mob);
    }

    /** How fast it turns now, degrees a tick: eased, so a long body doesn't jerk from full left to full right. */
    private float rate;

    /**
     * The turn toward a heading {@code off} degrees away, at most {@code most} a tick: in proportion to how far off it
     * is, and changing by at most a quarter of {@code most} a tick (a big body's legs can't follow a turn that starts and
     * stops at once; turning flat out one tick and not at all the next made its far legs snap).
     */
    public static float ease(float rate, float off, float most) {
        float want = Mth.clamp(off * 0.25f, -most, most);
        return rate + Mth.clamp(want - rate, -most * 0.25f, most * 0.25f);
    }

    @Override
    public void tick() {
        SizeProfile p = mob.level().isClientSide ? null : SizeProfile.of(mob);
        if (p == null || !p.applies(mob) || operation != Operation.MOVE_TO) {
            super.tick();
            return;
        }
        Vec3 pos = mob.position();
        Vec3 aim = aim(pos);
        double dx = aim.x - pos.x;
        double dz = aim.z - pos.z;
        double dy = wantedY - pos.y;
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 0.05 && Math.abs(dy) < 0.5) {
            operation = Operation.WAIT;
            mob.setZza(0);
            mob.setSpeed(0);
            return;
        }
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        float off = Mth.wrapDegrees(want - mob.getYRot());
        rate = ease(rate, off, p.turn());
        float yaw = mob.getYRot() + rate;
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(Mth.approachDegrees(mob.getYHeadRot(), yaw, p.turn() * 2));
        // slow for sharp turns: full speed within 30 degrees, a slow shuffle beyond 100 (it turns on the spot)
        float abs = Math.abs(off);
        float slow = abs <= 30 ? 1 : abs >= 100 ? 0.15f : 1 - 0.85f * (abs - 30) / 70f;
        // and ease in to the end of the path instead of overshooting it
        float arrive = (float) Mth.clamp(flat / Math.max(1, mob.getBbWidth()), 0.35, 1);
        float speed = (float) (speedModifier * mob.getAttributeValue(Attributes.MOVEMENT_SPEED)) * slow
                * (atPathEnd() ? arrive : 1);
        operation = Operation.WAIT; // like vanilla: the navigation sets the target again each tick
        mob.setSpeed(speed);
        // a ledge higher than it steps up, right ahead: jump, as vanilla does
        if (dy > mob.maxUpStep() && flat < Math.max(1, mob.getBbWidth()) && mob.onGround()) {
            mob.getJumpControl().jump();
            operation = Operation.JUMPING;
        }
    }

    /** The point to head for: a look-ahead along the path from where it is, or the wanted position without one. */
    private Vec3 aim(Vec3 pos) {
        Vec3 wanted = new Vec3(wantedX, wantedY, wantedZ);
        Path path = mob.getNavigation().getPath();
        if (path == null || path.isDone()) {
            return wanted;
        }
        double ahead = Math.max(1.5, mob.getBbWidth() * 0.9);
        Vec3 last = pos;
        double left = ahead;
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            Vec3 n = path.getEntityPosAtNode(mob, i);
            double d = Math.sqrt((n.x - last.x) * (n.x - last.x) + (n.z - last.z) * (n.z - last.z));
            if (Math.abs(n.y - pos.y) > mob.maxUpStep() + 0.5 && i > path.getNextNodeIndex()) {
                return last; // don't cut across a drop or a climb: go to its edge first
            }
            if (d >= left) {
                return last.add(n.subtract(last).scale(left / d));
            }
            left -= d;
            last = n;
        }
        return last;
    }

    private boolean atPathEnd() {
        Path path = mob.getNavigation().getPath();
        return path == null || path.getNextNodeIndex() >= path.getNodeCount() - 2;
    }
}
