package com.porcupinestudios.tardisrb.creature.vashta;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * How light it is, as the Vashta Nerada feel it: the block and sky light of the moment (so night and storms count),
 * and any light that isn't a block. Everything that asks "is this a shadow?" asks here, so a new kind of light (a
 * colony's lantern bearer, a dynamic light mod) only has to join {@link #LIGHTS}.
 */
public final class Shade {
    /** A light that isn't a block: the level (0-15) it gives at {@code pos}, 0 for none. Server side. */
    @FunctionalInterface
    public interface LightSource {
        double at(Level level, BlockPos pos);
    }

    public static final List<LightSource> LIGHTS = new CopyOnWriteArrayList<>(List.of(Shade::held));

    private Shade() {}

    /** The light at {@code pos}, 0 to 15. */
    public static double light(Level level, BlockPos pos) {
        double light = level.getMaxLocalRawBrightness(pos);
        for (LightSource s : LIGHTS) {
            if (light >= 15) {
                return 15;
            }
            light = Math.max(light, s.at(level, pos));
        }
        return Math.min(15, light);
    }

    /** Whether {@code pos} is dark enough for them to be in. */
    public static boolean dark(Level level, BlockPos pos) {
        return light(level, pos) <= VashtaTuning.get().light().shade();
    }

    /** What a stack gives off when held: a glowing block's own level. */
    public static int glow(ItemStack stack) {
        return stack.getItem() instanceof BlockItem b ? b.getBlock().defaultBlockState().getLightEmission() : 0;
    }

    /** Torches, lanterns and glowing blocks in players' hands. */
    private static double held(Level level, BlockPos pos) {
        double share = VashtaTuning.get().light().held();
        double best = 0;
        for (Player p : level.players()) {
            double d = Math.sqrt(p.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
            if (d > 15 * share || p.isSpectator()) {
                continue;
            }
            int glow = Math.max(glow(p.getItemInHand(InteractionHand.MAIN_HAND)),
                    glow(p.getItemInHand(InteractionHand.OFF_HAND)));
            best = Math.max(best, glow * share - d);
        }
        return best;
    }
}
