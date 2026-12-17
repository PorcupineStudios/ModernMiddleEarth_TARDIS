package com.porcupinestudios.lotrport.survival;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.porcupinestudios.lotrport.season.Seasons;
import com.porcupinestudios.lotrport.season.SnowCover;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Avalanches (lotr/docs/temperature.md): most come during and just after a storm, when new snow lies deep on a steep
 * slope, and most are set off by the people on them. Here, a player (not creative) on snow at least
 * {@code avalanche_trigger_depth} layers deep, where the ground drops at least {@code avalanche_trigger_drop} blocks
 * within five downhill, may set one off: {@code avalanche_chance} a second, scaled by the depth and the slope,
 * {@code avalanche_fresh} times while it snows or thaws, and {@code avalanche_safe_factor} times outside the danger
 * zones. The slab above them breaks away (the snow within {@code avalanche_release_radius} upslope, down to
 * {@code avalanche_keep_layers}) and runs down the steepest way, gathering snow, speeding up on steep ground and slowing
 * on gentle, carrying off and hurting whoever it meets (less outside the danger zones, and never to death there), and
 * where it stops it buries the ground under what it carried. Numbers in {@code data/<ns>/season/settings.json}
 * ({@code avalanche_*}); ops: {@code /lotr_avalanche [size]} sets one off above them.
 */
public final class Avalanches {
    /** One running avalanche: its front, the way it goes, the snow it carries (layers), how fast and how old. */
    public static final class Avalanche {
        final ServerLevel level;
        Vec3 front;
        double dx;
        double dz;
        public double mass;
        double speed;
        int age;
        public boolean done;
        final boolean danger;
        /** Who it has struck, and when last (ticks of its age). */
        final java.util.Map<java.util.UUID, Integer> struck = new java.util.HashMap<>();

        Avalanche(ServerLevel level, Vec3 front, double dx, double dz, double mass, boolean danger) {
            this.level = level;
            this.front = front;
            this.dx = dx;
            this.dz = dz;
            this.mass = mass;
            this.speed = 0.5;
            this.danger = danger;
        }

        public Vec3 front() {
            return front;
        }
    }

    private static final List<Avalanche> RUNNING = new ArrayList<>();

    private Avalanches() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Avalanches::playerTick);
        NeoForge.EVENT_BUS.addListener(Avalanches::levelTick);
        NeoForge.EVENT_BUS.addListener(Avalanches::commands);
    }

    static double num(String key, double def) {
        return Seasons.num(key, def);
    }

    /** The surface (the first block not snow, air or plant from the top) at a column, with the snow on it, as y. */
    static int surface(ServerLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /** The steepest way down from a place within {@code reach} blocks: {dx, dz, drop}; drop 0 when flat. */
    public static double[] downhill(ServerLevel level, BlockPos at, int reach) {
        int h0 = surface(level, at.getX(), at.getZ());
        double best = 0;
        double bx = 0;
        double bz = 0;
        for (int d = 0; d < 16; d++) {
            double a = d * Math.PI / 8;
            int x = at.getX() + (int) Math.round(Math.cos(a) * reach);
            int z = at.getZ() + (int) Math.round(Math.sin(a) * reach);
            double drop = h0 - surface(level, x, z);
            if (drop > best) {
                best = drop;
                bx = Math.cos(a);
                bz = Math.sin(a);
            }
        }
        return new double[] {bx, bz, best};
    }

    private static void playerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 7 || p.isCreative() || p.isSpectator()
                || !Weathers.simulated(p.level())) {
            return;
        }
        ServerLevel level = p.serverLevel();
        BlockPos feet = p.blockPosition();
        int depth = SnowCover.depth(level, feet);
        if (depth == 0) {
            depth = SnowCover.depth(level, feet.below());
        }
        if (depth < num("avalanche_trigger_depth", 6)) {
            return;
        }
        double[] down = downhill(level, feet, 5);
        double minDrop = num("avalanche_trigger_drop", 3);
        if (down[2] < minDrop) {
            return;
        }
        double t = Seasons.temperature(level, feet);
        var w = Weathers.at(level, p.getX(), p.getY(), p.getZ());
        boolean fresh = w.rain() > 0.1 || !Double.isNaN(t) && t > -1;
        boolean danger = BodyTemperature.dangerous(level, feet);
        double chance = num("avalanche_chance", 0.02) * Math.min(2, depth / 8.0) * Math.min(2, down[2] / minDrop)
                * (fresh ? num("avalanche_fresh", 4) : 1) * (danger ? 1 : num("avalanche_safe_factor", 0.3));
        if (level.random.nextDouble() < chance) {
            release(level, feet, down[0], down[1], danger, 0);
        }
    }

    /**
     * Breaks the slab loose upslope of {@code at} and sets it running downhill ({@code dx, dz}); {@code extra} layers
     * added (the command). Returns it, or null when there was too little snow.
     */
    public static Avalanche release(ServerLevel level, BlockPos at, double dx, double dz, boolean danger, int extra) {
        int r = (int) num("avalanche_release_radius", 5);
        int keep = (int) num("avalanche_keep_layers", 1);
        double mass = extra;
        // the slab: the snow within r of a point r blocks upslope
        int cx = at.getX() - (int) Math.round(dx * r);
        int cz = at.getZ() - (int) Math.round(dz * r);
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                if ((x - cx) * (x - cx) + (z - cz) * (z - cz) <= r * r) {
                    mass += take(level, x, z, 64, keep);
                }
            }
        }
        if (mass < 8) {
            return null;
        }
        int y = surface(level, cx, cz);
        Avalanche a = new Avalanche(level, new Vec3(cx + 0.5, y, cz + 0.5), dx, dz, mass, danger);
        RUNNING.add(a);
        level.playSound(null, BlockPos.containing(a.front), SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, 4f, 0.5f);
        level.playSound(null, BlockPos.containing(a.front), SoundEvents.POWDER_SNOW_FALL, SoundSource.BLOCKS, 4f, 0.6f);
        return a;
    }

    /** Takes up to {@code most} layers of snow off the top of a column, leaving {@code keep}; returns how many. */
    static int take(ServerLevel level, int x, int z, int most, int keep) {
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        int taken = 0;
        for (int i = 0; i < 6 && most > 0; i++) {
            BlockPos p = new BlockPos(x, y - i, z);
            BlockState st = level.getBlockState(p);
            if (!st.is(Blocks.SNOW)) {
                break;
            }
            int below = SnowCover.depth(level, p) - st.getValue(SnowLayerBlock.LAYERS);
            int l = st.getValue(SnowLayerBlock.LAYERS);
            int can = Math.min(most, Math.max(0, l - Math.max(0, keep - below)));
            if (can <= 0) {
                break;
            }
            if (can >= l) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            } else {
                level.setBlock(p, st.setValue(SnowLayerBlock.LAYERS, l - can), Block.UPDATE_ALL);
            }
            taken += can;
            most -= can;
            if (can < l) {
                break;
            }
        }
        return taken;
    }

    private static void levelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || RUNNING.isEmpty()) {
            return;
        }
        for (Avalanche a : List.copyOf(RUNNING)) {
            if (a.level == level) {
                step(a);
                if (a.done) {
                    RUNNING.remove(a);
                }
            }
        }
    }

    /** One tick of an avalanche: it moves on down the steepest way, gathers snow, sweeps up who it meets, or stops. */
    public static void step(Avalanche a) {
        ServerLevel level = a.level;
        a.age++;
        int width = (int) num("avalanche_width", 5);
        BlockPos at = BlockPos.containing(a.front);
        double[] down = downhill(level, at, 3);
        double slope = down[2] / 3;
        if (down[2] > 0) { // turn toward the steepest way down, keeping some of its course
            double nx = a.dx * 0.6 + down[0] * 0.4;
            double nz = a.dz * 0.6 + down[1] * 0.4;
            double l = Math.hypot(nx, nz);
            a.dx = nx / l;
            a.dz = nz / l;
        }
        // a = g (sin - mu cos), in blocks a tick per tick: speeds up down steep ground, slows where it levels out
        a.speed = Math.clamp(a.speed + 0.12 * slope - num("avalanche_friction", 0.03), 0, 1.6);
        Vec3 next = a.front.add(a.dx * a.speed, 0, a.dz * a.speed);
        int y = surface(level, (int) Math.floor(next.x), (int) Math.floor(next.z));
        a.front = new Vec3(next.x, y, next.z);
        // gathering: the snow under the front, a few layers a column
        BlockPos f = BlockPos.containing(a.front);
        for (int s = -width / 2; s <= width / 2; s++) {
            int x = f.getX() + (int) Math.round(-a.dz * s);
            int z = f.getZ() + (int) Math.round(a.dx * s);
            a.mass += take(level, x, z, 2, 0);
        }
        // whoever it meets is carried off and hurt
        AABB box = new AABB(a.front.add(-width / 2.0, -1, -width / 2.0), a.front.add(width / 2.0, 3, width / 2.0));
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (e instanceof Player pl && (pl.isCreative() || pl.isSpectator())) {
                continue;
            }
            e.push(a.dx * a.speed * 0.8, 0.25, a.dz * a.speed * 0.8);
            e.hurtMarked = true;
            Integer last = a.struck.get(e.getUUID());
            if (last == null || a.age - last >= 10) { // on first contact, then every half second it holds them
                a.struck.put(e.getUUID(), a.age);
                boolean danger = BodyTemperature.dangerous(level, e.blockPosition());
                float dmg = (float) (num("avalanche_damage", 6) * Math.min(1.5, a.mass / 200) * (danger ? 1
                        : num("avalanche_safe_factor", 0.3)));
                if (!danger) {
                    dmg = Math.min(dmg, Math.max(0, e.getHealth() - 2)); // outside the danger zones it never kills
                }
                if (dmg > 0) {
                    e.hurt(level.damageSources().fallingBlock(e), dmg);
                }
            }
        }
        if (a.age % 2 == 0) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()),
                    a.front.x, a.front.y + 0.5, a.front.z, 40, width / 2.0, 0.8, width / 2.0, 0.15);
            level.sendParticles(ParticleTypes.SNOWFLAKE, a.front.x, a.front.y + 1, a.front.z, 25, width / 2.0, 1.2,
                    width / 2.0, 0.08);
        }
        if (a.age % 12 == 0) {
            level.playSound(null, f, SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, 3f, 0.4f + level.random.nextFloat() * 0.2f);
        }
        // it stops where the ground levels out and it has slowed, or when it runs too long
        if (a.speed <= 0.05 && slope < 0.3 || a.age > num("avalanche_max_ticks", 400)) {
            deposit(a, width);
            a.done = true;
        }
    }

    /** Lays what the avalanche carried as a mound round where it stopped, burying whoever is there. */
    static void deposit(Avalanche a, int width) {
        ServerLevel level = a.level;
        BlockPos f = BlockPos.containing(a.front);
        int r = Math.max(2, (int) Math.ceil(Math.sqrt(a.mass / 8.0 / Math.PI) * 1.4));
        int columns = 0;
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                if (x * x + z * z <= r * r) {
                    columns++;
                }
            }
        }
        double left = a.mass;
        for (int x = -r; x <= r && left > 0; x++) {
            for (int z = -r; z <= r && left > 0; z++) {
                double d2 = x * x + z * z;
                if (d2 > r * r) {
                    continue;
                }
                // deeper in the middle
                int n = (int) Math.round(a.mass / columns * 1.8 * (1 - d2 / (r * r + 1)));
                n = (int) Math.min(n, left);
                if (n > 0) {
                    BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, f.offset(x, 0, z));
                    left -= SnowCover.lay(level, top, n, 64);
                }
            }
        }
        level.playSound(null, f, SoundEvents.SNOW_PLACE, SoundSource.BLOCKS, 3f, 0.5f);
        a.mass = left;
    }

    /** Avalanches running now. */
    public static List<Avalanche> running() {
        return RUNNING;
    }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lotr_avalanche").requires(src -> src.hasPermission(2))
                .executes(ctx -> trigger(ctx.getSource().getPlayerOrException(), 160))
                .then(Commands.argument("layers", IntegerArgumentType.integer(8, 2000))
                        .executes(ctx -> trigger(ctx.getSource().getPlayerOrException(),
                                IntegerArgumentType.getInteger(ctx, "layers")))));
    }

    private static int trigger(ServerPlayer p, int layers) {
        ServerLevel level = p.serverLevel();
        double[] down = downhill(level, p.blockPosition(), 6);
        if (down[2] <= 0) {
            p.sendSystemMessage(Component.literal("The ground here is flat: no avalanche."));
            return 0;
        }
        Avalanche a = release(level, p.blockPosition(), down[0], down[1],
                BodyTemperature.dangerous(level, p.blockPosition()), layers);
        p.sendSystemMessage(Component.literal(a == null ? "Too little snow." : "An avalanche breaks away above you!"));
        return a == null ? 0 : 1;
    }
}
