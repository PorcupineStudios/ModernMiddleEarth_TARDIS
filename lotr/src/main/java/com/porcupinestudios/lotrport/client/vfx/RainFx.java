package com.porcupinestudios.lotrport.client.vfx;

import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.ringbearer.api.client.ClientWeather;
import com.porcupinestudios.ringbearer.api.weather.Severity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Rain and storms by how bad they are (weather/Severity; lotr/docs/weather.md "Severity"): drizzle is faint and fine,
 * violent rain a grey wall; rain and snow lean with the wind (sheared columns: mixin/LevelRendererPrecipitationMixin,
 * so shader packs, which draw the same columns, lean them too); how far you see closes in by class
 * ({@link Storms#fog}); heavy rain throws up more splashes; a severe thunderstorm in air above freezing hails
 * (stones bouncing, their clatter). Eased so a class never snaps. Client config {@code vfx.stormStyle}.
 */
public final class RainFx {
    private static float rate;
    private static float hail;

    private RainFx() {}

    /** The rain or snow rate here, eased (mm/h). */
    public static float rate() {
        return rate;
    }

    /** The class of what falls here now. */
    public static int rainClass() {
        return Severity.rain(rate);
    }

    /** How far you see in what falls here (blocks), or a large number when it doesn't close in. */
    public static float visibilityBlocks(boolean snow) {
        int c = rainClass();
        if (c == Severity.DRY) {
            return Float.MAX_VALUE;
        }
        double km = Severity.visibilityKm(c, snow);
        return (float) (km * 1000 / com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().metresPerBlock);
    }

    /**
     * How much of a column's rain to draw (its alpha): drizzle faint, heavier rain full; with the wind, how far a
     * drop drifts sideways per block it falls ({x, z}).
     */
    public static float alpha(boolean snow) {
        if (!ClientWeather.active()) {
            return 1;
        }
        return switch (rainClass()) {
            case Severity.DRIZZLE -> snow ? 0.6f : 0.45f;
            case Severity.LIGHT -> 0.75f;
            default -> 1f;
        };
    }

    /** Blocks sideways per block fallen ({x, z}): the wind over the drops' fall speed. */
    public static float[] slant(boolean snow) {
        float[] wind = ClientWeather.wind();
        if (wind == null || !LotrClientConfig.VFX_STORM_STYLE.get()) {
            return new float[] {0, 0};
        }
        // raindrops fall ~4-9 m/s (faster the heavier), snow ~1 m/s; the lean is capped so it stays readable
        float fall = snow ? 1.2f : 4f + rainClass();
        float max = snow ? 1.6f : 0.9f;
        return new float[] {Math.clamp(wind[0] / fall, -max, max), Math.clamp(wind[1] / fall, -max, max)};
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        rate += (ClientWeather.rainRate() - rate) * 0.05f;
        float t = ClientWeather.temperature();
        boolean hails = !Float.isNaN(t) && Severity.hail(ClientWeather.thunder(), t);
        hail += Math.clamp((hails ? 1 : 0) - hail, -0.02f, 0.02f);
        if (!LotrClientConfig.VFX_STORM_STYLE.get()) {
            return;
        }
        RandomSource r = mc.level.random;
        BlockPos at = mc.player.blockPosition();
        int c = rainClass();
        // splashes: heavy rain throws up more than vanilla's (which go by the rain level alone)
        int splashes = c >= Severity.HEAVY ? (c - Severity.MODERATE) * 12 : 0;
        for (int k = 0; k < splashes; k++) {
            int x = at.getX() + r.nextInt(21) - 10;
            int z = at.getZ() + r.nextInt(21) - 10;
            int y = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(y - at.getY()) > 12 || !mc.level.isRainingAt(new BlockPos(x, y, z))) {
                continue;
            }
            mc.level.addParticle(k % 3 == 0 ? ParticleTypes.SPLASH : ParticleTypes.RAIN, x + r.nextDouble(), y + 0.05,
                    z + r.nextDouble(), 0, 0, 0);
        }
        // hail: stones falling fast and bouncing off the ground, and their clatter
        if (hail > 0.05f) {
            int stones = (int) (hail * 14);
            ItemParticleOption stone = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.SNOWBALL));
            float[] lean = slant(false);
            for (int k = 0; k < stones; k++) {
                double x = at.getX() + r.nextDouble() * 24 - 12;
                double z = at.getZ() + r.nextDouble() * 24 - 12;
                int ground = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
                double y = Math.max(ground + 1, at.getY()) + 6 + r.nextDouble() * 4;
                if (!mc.level.canSeeSky(BlockPos.containing(x, y, z))) {
                    continue;
                }
                mc.level.addParticle(stone, x, y, z, lean[0] * 0.3, -0.9 - r.nextDouble() * 0.3, lean[1] * 0.3);
            }
            if (r.nextFloat() < hail * 0.5f) {
                int x = at.getX() + r.nextInt(9) - 4;
                int z = at.getZ() + r.nextInt(9) - 4;
                int y = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                mc.level.playLocalSound(x, y, z, SoundEvents.CALCITE_HIT, SoundSource.WEATHER, 0.35f * hail,
                        1.4f + r.nextFloat() * 0.4f, false);
            }
        }
    }
}
