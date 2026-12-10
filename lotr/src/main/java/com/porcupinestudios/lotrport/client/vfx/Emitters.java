package com.porcupinestudios.lotrport.client.vfx;

import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.client.Atmosphere;
import com.porcupinestudios.lotrport.vfx.VfxParticles;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Spawns the atmosphere's particles round the player each client tick:
 * <ul>
 * <li>the region's emitters ({@link VfxSpec}, from every atmosphere file matching the biome): fireflies at night,
 * leaves falling from canopies, pollen, mist wisps lying on low ground...;</li>
 * <li>the storm the region turns rain into: blown sand, a blizzard's snow, falling ash, driven by the wind;</li>
 * <li>sensors that find things in the world nearby: the foot of every falling water column (spray and mist where
 * Rivendell's falls land), lava at the surface (embers), magma blocks (steam).</li>
 * </ul>
 * A slowly turning wind (stronger in storms) carries the light particles. Client config {@code vfx.particles} scales
 * the amount (0 = none); {@code vfx.falls} turns the sensors off.
 */
public final class Emitters {
    /** Falling-water columns found, their foot, height and when last seen. */
    private record Fall(BlockPos foot, int height, long seen) {}

    private static final List<Fall> FALLS = new ArrayList<>();
    private static final List<BlockPos> LAVA = new ArrayList<>();
    private static final List<BlockPos> MAGMA = new ArrayList<>();
    private static final float[] WIND = new float[2];
    private static float storm;
    private static VfxSpec.Storm stormKind;

    private Emitters() {}

    /** The wind, blocks a tick (x, z). */
    public static float[] wind() {
        return WIND;
    }

    /** How strong the region's storm is now (0..1: the rain's strength where rain becomes a storm), and its kind. */
    public static float storm() {
        return storm;
    }

    public static VfxSpec.Storm stormKind() {
        return stormKind;
    }

    /**
     * The region's storm, only where the weather is its own: sand and ash where it never rains, a blizzard where it
     * snows. A shader pack makes its own dust fog or white-out from the biome's precipitation (Complementary's
     * "biome weather", docs/plans/shader-visuals.md), so ours and the pack's start together; elsewhere rain stays rain.
     */
    static VfxSpec.Storm fits(VfxSpec.Storm storm, ClientLevel level, BlockPos pos) {
        if (storm == null) {
            return null;
        }
        Biome.Precipitation p = level.getBiome(pos).value().getPrecipitationAt(pos);
        return (storm.kind().equals("snow") ? p == Biome.Precipitation.SNOW : p == Biome.Precipitation.NONE) ? storm
                : null;
    }

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        VfxSpec spec = LotrClientConfig.ATMOSPHERE.get() ? Atmosphere.vfx() : VfxSpec.NONE;
        long time = level.getGameTime();
        RandomSource r = level.random;
        // the wind turns slowly through the day and gusts; a storm drives it
        double a = time / 6000.0 + Mth.sin(time / 900f) * 0.6;
        float gust = 0.6f + 0.4f * Mth.sin(time / 130f) * Mth.sin(time / 47f);
        float rain = level.getRainLevel(1);
        stormKind = fits(spec.storm(), level, mc.player.blockPosition());
        float target = stormKind == null ? 0 : rain;
        // Orodruin's ash on the wind (the weather model): an ash storm wherever the plume drifts, Mordor or not
        float ashLevel = StormStyle.ashLevel(com.porcupinestudios.ringbearer.api.client.ClientWeather.ash());
        if (ashLevel > 0.02f && (stormKind == null || stormKind.kind().equals("ash"))) {
            if (stormKind == null) {
                stormKind = StormStyle.ashStorm();
            }
            target = Math.max(target, ashLevel);
        }
        // a blizzard (the weather model: snow driven by strong wind, on the high passes and in the far north)
        float blizzard = com.porcupinestudios.ringbearer.api.client.ClientWeather.blizzard();
        if (blizzard > 0.02f && LotrClientConfig.VFX_STORMS.get()
                && (stormKind == null || stormKind.kind().equals("snow") && blizzard > target)) {
            stormKind = StormStyle.blizzardStorm();
            target = Math.max(target, blizzard);
        }
        // a storm stays outside: under a roof or underground (Goblin Town, issue #167) its white-out, sheets and driven
        // particles fade away, as they come back when you step out
        boolean shelteredNow = stormKind != null && sheltered(level, mc.player.getEyePosition());
        if (shelteredNow) {
            target = 0;
        }
        storm += Mth.clamp(target - storm, shelteredNow ? -0.1f : -0.01f, 0.01f);
        float strength = 0.03f * spec.wind() * gust * (1 + rain) + (stormKind == null ? 0 : storm * 0.04f * stormKind.wind());
        WIND[0] = (float) Math.cos(a) * strength;
        WIND[1] = (float) Math.sin(a) * strength;
        float[] sim = com.porcupinestudios.ringbearer.api.client.ClientWeather.wind();
        if (sim != null) { // Middle-earth's simulated wind (m/s): its direction and strength, gusting
            WIND[0] = sim[0] * 0.006f * (0.7f + 0.6f * gust);
            WIND[1] = sim[1] * 0.006f * (0.7f + 0.6f * gust);
        }
        double amount = LotrClientConfig.VFX_PARTICLES.get();
        if (amount <= 0) {
            return;
        }
        double px = mc.player.getX();
        double py = mc.player.getY();
        double pz = mc.player.getZ();
        float day = daylight(level);
        for (VfxSpec.Emitter e : spec.particles()) {
            if (!allowed(e, day, rain)) {
                continue;
            }
            int n = count(e.rate() / 20.0 * amount, r);
            for (int i = 0; i < n; i++) {
                emit(mc, level, e, spec, px, py, pz, r);
            }
        }
        // autumn: leaves fall from the canopy everywhere the season turns them (client/SeasonLook)
        VfxSpec.Emitter leaves = com.porcupinestudios.lotrport.client.SeasonLook.fallingLeaves(level,
                mc.player.blockPosition());
        if (leaves != null) {
            int n = count(leaves.rate() / 20.0 * amount, r);
            for (int i = 0; i < n; i++) {
                emit(mc, level, leaves, spec, px, py, pz, r);
            }
        }
        if (stormKind != null && storm > 0.02f) {
            stormParticles(mc, level, px, py, pz, r, amount);
        }
        packMist(mc, level, spec, px, py, pz, r, amount);
        if (LotrClientConfig.VFX_FALLS.get()) {
            sense(level, px, py, pz, r, time);
            sprays(mc, level, px, py, pz, r, time, amount);
        }
    }

    /**
     * Whether the camera has a roof over it: no sky above, and a block over the head within {@code shelter.scan}
     * blocks ({@code storm_style.json}) that isn't leaves (a forest doesn't keep a storm off), solid enough to stop
     * movement: a house's roof or the rock over a cave.
     */
    public static boolean sheltered(ClientLevel level, net.minecraft.world.phys.Vec3 eye) {
        BlockPos at = BlockPos.containing(eye);
        if (level.canSeeSky(at)) {
            return false;
        }
        if (covered(level, at)) {
            return true; // rock higher than the scan reaches (a great hall like Goblin Town, issue #175)
        }
        int scan = (int) StormStyle.num("shelter", "scan", 32);
        BlockPos.MutableBlockPos p = at.mutable();
        for (int i = 0; i < scan && p.getY() < level.getMaxBuildHeight(); i++) {
            p.move(0, 1, 0);
            BlockState s = level.getBlockState(p);
            if (s.blocksMotion() && !s.is(BlockTags.LEAVES)) {
                return true;
            }
        }
        return false;
    }

    /** Whether something solid (leaves aside) lies over {@code at}, however high: the column's heightmap. */
    static boolean covered(ClientLevel level, BlockPos at) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) > at.getY() + 1;
    }

    /** 0 at night, 1 by day, between at dawn and dusk. */
    static float daylight(ClientLevel level) {
        float t = level.getTimeOfDay(1);
        return Mth.clamp((float) Math.cos(t * Mth.TWO_PI) * 2 + 0.5f, 0, 1);
    }

    private static boolean allowed(VfxSpec.Emitter e, float day, float rain) {
        boolean time = switch (e.when()) {
            case "day" -> day > 0.6f;
            case "night" -> day < 0.25f;
            case "twilight" -> day > 0.05f && day < 0.8f;
            default -> true;
        };
        boolean weather = switch (e.weather()) {
            case "rain" -> rain > 0.2f;
            case "clear" -> rain < 0.2f;
            default -> true;
        };
        return time && weather;
    }

    private static int count(double expected, RandomSource r) {
        int n = (int) expected;
        return n + (r.nextDouble() < expected - n ? 1 : 0);
    }

    private static ParticleOptions type(String id) {
        var t = BuiltInRegistries.PARTICLE_TYPE.get(ResourceLocation.parse(id));
        return t instanceof SimpleParticleType s ? s : null;
    }

    private static void emit(Minecraft mc, ClientLevel level, VfxSpec.Emitter e, VfxSpec spec, double px, double py,
            double pz, RandomSource r) {
        ParticleOptions type = type(e.type());
        if (type == null) {
            return;
        }
        double ang = r.nextDouble() * Mth.TWO_PI;
        double dist = Math.sqrt(r.nextDouble()) * e.radius();
        double x = px + Math.cos(ang) * dist;
        double z = pz + Math.sin(ang) * dist;
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        if (!level.hasChunk(bx >> 4, bz >> 4)) {
            return;
        }
        double h = e.minHeight() + r.nextDouble() * (e.maxHeight() - e.minHeight());
        double y;
        switch (e.place()) {
            case "ground" -> y = ground(level, bx, bz) + 1 + h;
            case "canopy" -> {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) - 1;
                if (!level.getBlockState(new BlockPos(bx, top, bz)).is(BlockTags.LEAVES)) {
                    return;
                }
                y = top - 0.3 - h;
            }
            case "low" -> {
                int g = ground(level, bx, bz);
                VfxSpec.Mist mist = spec.mist();
                double top = mist == null ? level.getSeaLevel() + 6 : mistTop(mist, level);
                if (g + 1 > top) {
                    return;
                }
                y = g + 1 + h;
            }
            default -> y = py + h;
        }
        Particle p = mc.particleEngine.createParticle(type, x, y, z, 0, 0, 0);
        if (p == null) {
            return;
        }
        if (e.colors().length > 0) {
            int c = e.colors()[r.nextInt(e.colors().length)];
            p.setColor((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
        } else if (spec.mist() != null && type == VfxParticles.MIST.get()) {
            int c = spec.mist().color();
            p.setColor((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
        }
        if (p instanceof VfxParticle v && e.strength() != 1) {
            v.setStrength(e.strength());
        }
    }

    /**
     * With a shader pack on, our depth mist (VfxPost) doesn't draw and packs ignore the vanilla fog it is folded into
     * (docs/plans/shader-visuals.md), so the region's mist is shown as wisps instead, which packs draw and light: big
     * slow mist particles on the low ground under the mist's top, as many as its {@code pack_wisps} by its strength at
     * this hour.
     */
    private static void packMist(Minecraft mc, ClientLevel level, VfxSpec spec, double px, double py, double pz,
            RandomSource r, double amount) {
        VfxSpec.Mist mist = spec.mist();
        if (mist == null || mist.packWisps() <= 0 || !LotrClientConfig.VFX_MIST.get()
                || !com.porcupinestudios.ringbearer.api.client.IrisCompat.shaderPackInUse()) {
            return;
        }
        float now = VfxPost.mistNow(mist, level);
        if (now <= 0.02f) {
            return;
        }
        VfxSpec.Emitter wisp = new VfxSpec.Emitter(VfxParticles.MIST.getId().toString(), 0, "low", 40, 0, 4, "any",
                "any", new int[0], Math.min(1, now * 1.5f));
        int n = count(mist.packWisps() * now / 20.0 * amount, r);
        for (int i = 0; i < n; i++) {
            emit(mc, level, wisp, spec, px, py, pz, r);
        }
    }

    /** The mist's top (y) for the place it lies in. */
    public static double mistTop(VfxSpec.Mist mist, ClientLevel level) {
        return mist.aboveSea() ? level.getSeaLevel() + mist.top() : mist.top();
    }

    /** The natural ground under a column: under the heightmap, through leaves, logs and plants. */
    static int ground(ClientLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING,
                x, z) - 1, z);
        for (int i = 0; i < 40; i++) {
            BlockState s = level.getBlockState(p);
            if (!(s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.canBeReplaced())) {
                return p.getY();
            }
            p.move(0, -1, 0);
        }
        return p.getY();
    }

    private static void stormParticles(Minecraft mc, ClientLevel level, double px, double py, double pz,
            RandomSource r, double amount) {
        ParticleOptions type = switch (stormKind.kind()) {
            case "snow" -> ParticleTypes.SNOWFLAKE;
            case "ash" -> ParticleTypes.ASH;
            default -> VfxParticles.SAND.get();
        };
        int n = count(stormKind.particles() * storm * amount, r);
        float wx = WIND[0] * 6;
        float wz = WIND[1] * 6;
        for (int i = 0; i < n; i++) {
            // upwind of the player, so the particles blow past
            double x = px + (r.nextDouble() - 0.5) * 24 - wx * 8;
            double z = pz + (r.nextDouble() - 0.5) * 24 - wz * 8;
            double y = py + (r.nextDouble() - 0.3) * 8;
            if (!level.hasChunk(Mth.floor(x) >> 4, Mth.floor(z) >> 4)
                    || covered(level, BlockPos.containing(x, y, z))) {
                continue; // no flakes under rock or a roof
            }
            Particle p = mc.particleEngine.createParticle(type, x, y, z, wx + (r.nextFloat() - 0.5f) * 0.1f,
                    (r.nextFloat() - 0.6f) * 0.05f, wz + (r.nextFloat() - 0.5f) * 0.1f);
            if (p != null && stormKind.kind().equals("sand")) {
                int c = stormKind.color();
                p.setColor((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
            }
        }
    }

    /**
     * Looks for falling water, lava and magma round the player: a few random columns a tick, each read from 40 over
     * to 40 under the player. Found falls are kept 15 seconds unless seen again.
     */
    private static void sense(ClientLevel level, double px, double py, double pz, RandomSource r, long time) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 10; i++) {
            int x = Mth.floor(px) + r.nextInt(64) - 32;
            int z = Mth.floor(pz) + r.nextInt(64) - 32;
            if (!level.hasChunk(x >> 4, z >> 4)) {
                continue;
            }
            int top = Math.min(level.getMaxBuildHeight() - 1, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z));
            int bottom = Math.max(level.getMinBuildHeight(), Mth.floor(py) - 48);
            int run = 0;
            for (int y = Math.min(top, Mth.floor(py) + 64); y >= bottom; y--) {
                FluidState f = level.getFluidState(p.set(x, y, z));
                boolean falling = f.is(Fluids.FLOWING_WATER) && f.getValue(FlowingFluid.FALLING);
                if (falling) {
                    run++;
                    continue;
                }
                if (run >= 4) {
                    remember(new BlockPos(x, y + 1, z), run, time);
                }
                run = 0;
                if (y == top - 1 || y == top) {
                    BlockState s = level.getBlockState(p);
                    if (s.is(Blocks.LAVA) && LAVA.size() < 24 && !LAVA.contains(p.immutable())) {
                        LAVA.add(p.immutable());
                    } else if (s.is(Blocks.MAGMA_BLOCK) && MAGMA.size() < 24 && !MAGMA.contains(p.immutable())) {
                        MAGMA.add(p.immutable());
                    }
                }
            }
        }
        FALLS.removeIf(f -> time - f.seen() > 300 || f.foot().distToCenterSqr(px, py, pz) > 64 * 64);
        LAVA.removeIf(b -> b.distToCenterSqr(px, py, pz) > 40 * 40 || !level.getBlockState(b).is(Blocks.LAVA));
        MAGMA.removeIf(b -> b.distToCenterSqr(px, py, pz) > 40 * 40 || !level.getBlockState(b).is(Blocks.MAGMA_BLOCK));
    }

    private static void remember(BlockPos foot, int height, long time) {
        for (Iterator<Fall> it = FALLS.iterator(); it.hasNext();) {
            Fall f = it.next();
            if (f.foot().equals(foot)) {
                it.remove();
                break;
            }
        }
        if (FALLS.size() < 64) {
            FALLS.add(new Fall(foot, height, time));
        }
    }

    /** Spray and mist where falls land (more for taller ones), embers over lava, steam over magma. */
    private static void sprays(Minecraft mc, ClientLevel level, double px, double py, double pz, RandomSource r,
            long time, double amount) {
        for (Fall f : FALLS) {
            double k = Math.min(3, f.height() / 10.0) * amount;
            int n = count(1.2 * k, r);
            for (int i = 0; i < n; i++) {
                double ang = r.nextDouble() * Mth.TWO_PI;
                mc.particleEngine.createParticle(VfxParticles.SPRAY.get(), f.foot().getX() + 0.5,
                        f.foot().getY() + 0.3, f.foot().getZ() + 0.5, Math.cos(ang) * 0.12, 0.12 + r.nextDouble() * 0.1,
                        Math.sin(ang) * 0.12);
            }
            if (r.nextDouble() < 0.08 * k) {
                Particle m = mc.particleEngine.createParticle(VfxParticles.MIST.get(),
                        f.foot().getX() + 0.5 + r.nextGaussian(), f.foot().getY() + 1 + r.nextDouble() * 2,
                        f.foot().getZ() + 0.5 + r.nextGaussian(), 0, 0.01, 0);
                if (m instanceof VfxParticle v) {
                    v.setStrength(0.8f);
                }
            }
        }
        for (BlockPos b : LAVA) {
            if (r.nextDouble() < 0.05 * amount) {
                mc.particleEngine.createParticle(VfxParticles.EMBER.get(), b.getX() + r.nextDouble(), b.getY() + 1,
                        b.getZ() + r.nextDouble(), 0, 0.04 + r.nextDouble() * 0.03, 0);
            }
        }
        for (BlockPos b : MAGMA) {
            if (r.nextDouble() < 0.06 * amount) {
                mc.particleEngine.createParticle(VfxParticles.STEAM.get(), b.getX() + 0.5, b.getY() + 1.1,
                        b.getZ() + 0.5, 0, 0.03, 0);
            }
        }
    }
}
