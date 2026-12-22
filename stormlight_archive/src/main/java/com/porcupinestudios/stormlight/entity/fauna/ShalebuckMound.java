package com.porcupinestudios.stormlight.entity.fauna;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleBiFunction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Where the shalebucks of a shellmound stand and what they shelter, for {@code n} of them locked. They face east, into
 * the wind, in one to three rows, the front row shortest and kneeling lowest, each place further from its row's middle
 * half a shell band further back so the scallops of neighbours interlock. The calm lies west of the back row and
 * grows with every one that joins. Pure geometry; the numbers come from {@code fauna/shalebuck.json}.
 */
public final class ShalebuckMound {
    /** A place in the mound: from the anchor (the front row's middle), and how the one in it stands. */
    public record Place(int row, double x, double z, String stance) {}

    /** How deep each row kneels, the front row first, for one, two and three rows. */
    private static final String[][] KNEEL = {{"lock_mid"}, {"lock_mid", "lock_high"}, {"lock_low", "lock_mid", "lock_high"}};

    private ShalebuckMound() {
    }

    /** How many stand in each row, the front row first. */
    public static int[] rows(int n) {
        int r = n <= 4 ? 1 : n <= 8 ? 2 : 3;
        int[] out = new int[r];
        int left = n - r * (r - 1) / 2; // each row one longer than the one before it
        for (int i = 0; i < r; i++) {
            out[i] = left / r + i;
        }
        for (int i = 0; i < left % r; i++) {
            out[r - 1 - i]++;
        }
        return out;
    }

    public static List<Place> places(int n, ToDoubleBiFunction<String, Double> num) {
        double spacing = num.applyAsDouble("lock_spacing", 2.07);
        double sweep = num.applyAsDouble("lock_sweep", 0.22);
        double depth = num.applyAsDouble("row_depth", 1.55);
        int[] rows = rows(n);
        List<Place> out = new ArrayList<>();
        for (int r = 0; r < rows.length; r++) {
            int middle = rows[r] / 2;
            for (int i = 0; i < rows[r]; i++) {
                out.add(new Place(r, -r * depth - Math.abs(i - middle) * sweep, (i - (rows[r] - 1) / 2.0) * spacing,
                        KNEEL[rows.length - 1][r]));
            }
        }
        return out;
    }

    /** Where the calm begins: this far west of the anchor, behind the back row. */
    public static double back(int n, ToDoubleBiFunction<String, Double> num) {
        return (rows(n).length - 1) * num.applyAsDouble("row_depth", 1.55) + num.applyAsDouble("back_reach", 1.0);
    }

    /** How wide the calm is, whole blocks. */
    public static double width(int n, ToDoubleBiFunction<String, Double> num) {
        return Math.round(num.applyAsDouble("zone_width", 1.0) + num.applyAsDouble("zone_width_each", 0.6667) * n);
    }

    /** How far back the calm reaches, whole blocks. */
    public static double depth(int n, ToDoubleBiFunction<String, Double> num) {
        return Math.round(num.applyAsDouble("zone_depth", 1.0) + num.applyAsDouble("zone_depth_each", 0.3333) * n);
    }

    /** The calm behind {@code n} locked together at {@code anchor}: from their backs west. */
    public static AABB zone(Vec3 anchor, int n, ToDoubleBiFunction<String, Double> num) {
        double x1 = anchor.x - back(n, num);
        double w = width(n, num) / 2;
        return new AABB(x1 - depth(n, num), anchor.y - 1.1, anchor.z - w, x1, anchor.y + num.applyAsDouble("zone_height", 2.6),
                anchor.z + w);
    }
}
