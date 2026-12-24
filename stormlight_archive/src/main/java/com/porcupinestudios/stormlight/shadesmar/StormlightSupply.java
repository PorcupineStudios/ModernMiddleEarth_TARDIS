package com.porcupinestudios.stormlight.shadesmar;

import com.porcupinestudios.stormlight.weather.Highstorms;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Where a player's Stormlight comes from, for whatever spends it. 1.0 is one full diamond mark. Sources are asked in the
 * order they were registered; infused spheres in the inventory always come last. A Radiant's held Stormlight registers
 * itself here ({@link #register}), with a better {@link Source#costFactor} and {@link Source#firmness} for the orders
 * whose Surges shape beads.
 */
public final class StormlightSupply {
    public interface Source {
        /** Stormlight this source can give now. */
        double available(Player player);

        /** Takes up to {@code amount}, never more than {@link #available}. */
        void spend(Player player, double amount);

        /** What shaping beads costs from this source, as a multiple of the listed cost. */
        default double costFactor(Player player) {
            return 1;
        }

        /** How firm beads shaped with this source are, 0-7: each step lasts {@code firm_step_ticks}. */
        default int firmness(Player player) {
            return 5;
        }

        /** Whether this Stormlight is held in the body, so it stands in for breath under the beads. */
        default boolean sustainsBreath(Player player) {
            return false;
        }
    }

    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();
    private static final Source SPHERES = new Spheres();

    private StormlightSupply() {
    }

    public static void register(Source source) {
        SOURCES.add(source);
    }

    private static List<Source> all() {
        List<Source> all = new java.util.ArrayList<>(SOURCES);
        all.add(SPHERES);
        return all;
    }

    /** Whether the player has any Stormlight (creative players always do). */
    public static boolean has(Player player) {
        return player.hasInfiniteMaterials() || all().stream().anyMatch(s -> s.available(player) > 0);
    }

    /** All the Stormlight a player can spend, in full diamond marks. */
    public static double available(Player player) {
        return all().stream().mapToDouble(s -> s.available(player)).sum();
    }

    /** Pays a listed cost, each source at its own factor; takes nothing and answers false if there isn't enough. */
    public static boolean pay(Player player, double cost) {
        if (player.hasInfiniteMaterials() || cost <= 0) {
            return true;
        }
        double reach = 0;
        for (Source s : all()) {
            double a = s.available(player);
            double f = s.costFactor(player);
            reach += a <= 0 ? 0 : f <= 0 ? cost : a / f;
        }
        if (reach + 1e-9 < cost) {
            return false;
        }
        double left = cost;
        for (Source s : all()) {
            double a = s.available(player);
            if (a <= 0) {
                continue;
            }
            double f = s.costFactor(player);
            if (f <= 0) {
                return true;
            }
            double part = Math.min(left, a / f);
            s.spend(player, Math.min(a, part * f));
            left -= part;
            if (left <= 1e-9) {
                break;
            }
        }
        return true;
    }

    /** How firm this player's shaped beads are: the first source that has anything to give decides. */
    public static int firmness(Player player) {
        for (Source s : all()) {
            if (s.available(player) > 0) {
                return s.firmness(player);
            }
        }
        return BeadSettings.get().sphereFirmness();
    }

    /** Whether Stormlight held in the body stands in for breath now; {@code cost} is taken from it if so. */
    public static boolean sustainBreath(Player player, double cost) {
        for (Source s : SOURCES) {
            if (s.sustainsBreath(player) && s.available(player) > 0) {
                s.spend(player, Math.min(cost, s.available(player)));
                return true;
            }
        }
        return false;
    }

    /** The infused spheres a player carries. */
    private static final class Spheres implements Source {
        @Override
        public double available(Player player) {
            long now = player.level().getGameTime();
            double sum = 0;
            Inventory inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack stack = inv.getItem(i);
                if (stack.is(Highstorms.SPHERE.get())) {
                    sum += Highstorms.charge(stack, now) * stack.getCount();
                }
            }
            return sum;
        }

        @Override
        public void spend(Player player, double amount) {
            long now = player.level().getGameTime();
            Inventory inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize() && amount > 1e-9; i++) {
                ItemStack stack = inv.getItem(i);
                if (stack.is(Highstorms.SPHERE.get())) {
                    double held = Highstorms.charge(stack, now) * stack.getCount();
                    double take = Math.min(held, amount);
                    if (take > 0) {
                        Highstorms.setCharge(stack, now, (held - take) / stack.getCount());
                        amount -= take;
                    }
                }
            }
        }

        @Override
        public double costFactor(Player player) {
            return BeadSettings.get().sphereCostFactor();
        }

        @Override
        public int firmness(Player player) {
            return BeadSettings.get().sphereFirmness();
        }
    }
}
