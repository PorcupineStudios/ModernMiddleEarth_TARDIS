package com.porcupinestudios.tardisrb.creature.sontaran;

import net.minecraft.world.phys.Vec3;

/** Where each soldier stands under an order. Pure: places come out of numbers alone, nothing is stored. */
public final class Formation {
    /** Blocks between soldiers in a line. */
    private static final double GAP = 2.2;

    private Formation() {}

    /**
     * The place of soldier {@code index} of {@code count}. 0 is the leader and 1 its guard, who stands at its back to
     * cover its vent.
     *
     * @param foe where the enemy is (the ring's middle in a duel, the post on patrol)
     * @param leader where the leader is
     */
    public static Vec3 slot(Order order, int index, int count, Vec3 foe, Vec3 leader, SontaranSettings.Squad rules,
            double duelRing) {
        Vec3 away = new Vec3(leader.x - foe.x, 0, leader.z - foe.z);
        away = away.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : away.normalize();
        Vec3 side = new Vec3(-away.z, 0, away.x);
        return switch (order) {
            case ADVANCE, FLUSH -> {
                if (index == 1 && count > 2) {
                    yield leader.add(away.scale(1.6));
                }
                yield foe.add(away.scale(rules.lineDistance())).add(side.scale(spread(index) * GAP));
            }
            case ENCIRCLE -> ring(foe, away, index, count, rules.ringRadius());
            case WITNESS -> ring(foe, away, index, count, duelRing);
            case PATROL, WITHDRAW -> index == 0 ? foe
                    : leader.add(away.scale(1.5 + 1.5 * ((index - 1) / 3))).add(side.scale(((index - 1) % 3 - 1) * GAP));
            case DISARRAY, LAST_STAND -> foe;
        };
    }

    private static Vec3 ring(Vec3 middle, Vec3 away, int index, int count, double radius) {
        double a = Math.atan2(away.z, away.x) + 2 * Math.PI * index / Math.max(1, count);
        return middle.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
    }

    /** 0, 1, -1, 2, -2...: out from the middle to both sides. */
    private static int spread(int index) {
        return (index + 1) / 2 * (index % 2 == 0 ? -1 : 1);
    }
}
