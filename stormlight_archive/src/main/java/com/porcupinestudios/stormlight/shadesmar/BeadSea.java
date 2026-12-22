package com.porcupinestudios.stormlight.shadesmar;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.Realms;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDrownEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * What the beads do to a body. Canon: they don't bear you up, you can't swim in them, they force their way into your
 * mouth, and they have currents. So you sink; holding jump keeps your head up only while your breath lasts, and breath
 * runs out even with your head clear, faster when it isn't. Against rock you can climb, which is what makes the shore
 * survivable and the open sea not. Stormlight held in the body stands in for breath ({@link StormlightSupply}).
 * Entity types in {@link #DWELLERS} are left alone. Numbers: {@link BeadSettings}.
 */
public final class BeadSea {
    public static final TagKey<EntityType<?>> DWELLERS =
            TagKey.create(Registries.ENTITY_TYPE, StormlightArchive.id("bead_dwellers"));
    public static final ResourceKey<DamageType> SMOTHERED =
            ResourceKey.create(Registries.DAMAGE_TYPE, StormlightArchive.id("beads"));

    /** Whether the local player holds the jump key; set by the client. */
    public static Predicate<Player> jumpHeld = p -> false;

    /** Until which game tick a player who has just crossed over keeps their breath. */
    private static final Map<UUID, Long> GRACE = new ConcurrentHashMap<>();

    private BeadSea() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(BeadSea::playerTick);
        NeoForge.EVENT_BUS.addListener(BeadSea::breathe);
        NeoForge.EVENT_BUS.addListener(BeadSea::drown);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> GRACE.remove(e.getEntity().getUUID()));
    }

    public static boolean isBeads(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(SAContent.BEADS.get());
    }

    /** Whether the eyes are under the beads. */
    public static boolean submerged(Entity e) {
        return isBeads(e.level(), BlockPos.containing(e.getX(), e.getEyeY(), e.getZ()));
    }

    /** Whether a body is in the beads at all (its feet or its eyes). */
    public static boolean in(Entity e) {
        return isBeads(e.level(), e.blockPosition()) || submerged(e);
    }

    /** A player has just arrived from the other realm: they keep their breath for {@code arrival_grace_ticks}. */
    public static void arrived(Player player) {
        GRACE.put(player.getUUID(), player.level().getGameTime() + BeadSettings.get().arrivalGraceTicks());
    }

    // ------------------------------------------------------------------ movement (the player's own client)

    private static void playerTick(PlayerTickEvent.Pre event) {
        Player p = event.getEntity();
        if (p.isSpectator() || p.getAbilities().flying || p.isPassenger()) {
            return;
        }
        if (!in(p)) {
            // out of the beads but not yet up the bank: the shore's steps are often two blocks and more
            if (p.level().isClientSide && p.isLocalPlayer() && p.horizontalCollision && jumpHeld.test(p) && atShore(p)) {
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x, Math.max(v.y, BeadSettings.get().wallClimb()), v.z);
            }
            return;
        }
        if (p.level() instanceof ServerLevel level) {
            if (p.tickCount % 40 == 0) {
                BeadSouls.warm(level, p.position());
            }
        } else if (p.isLocalPlayer()) {
            BeadSettings s = BeadSettings.get();
            boolean top = !isBeads(p.level(), p.blockPosition().above());
            boolean neck = isBeads(p.level(), BlockPos.containing(p.getX(), p.getY() + 1.2, p.getZ()));
            double breath = Mth.clamp(p.getAirSupply() / (double) p.getMaxAirSupply(), 0, 1);
            Vec3 drift = current(s, p.getX(), p.getZ(), p.level().getGameTime());
            Vec3 v = p.getDeltaMovement();
            double drag = p.onGround() ? s.groundDrag() : s.drag();
            p.setDeltaMovement(v.x * drag + drift.x, rise(s, jumpHeld.test(p), p.isShiftKeyDown(),
                    p.horizontalCollision, top, neck, breath), v.z * drag + drift.z);
        }
    }

    /** Whether there are beads within two blocks to the side, no more than {@code shore_climb} blocks down. */
    public static boolean atShore(Entity e) {
        BlockPos feet = e.blockPosition();
        int down = BeadSettings.get().shoreClimb();
        for (BlockPos p : BlockPos.betweenClosed(feet.offset(-2, -down, -2), feet.offset(2, 0, 2))) {
            if (isBeads(e.level(), p)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Blocks a tick upwards. Jump held: against rock you climb, and leap out from the top bead; in the open the lift
     * fails as breath runs out, from {@code struggle_lift} to nearly the full sinking speed, and never raises you more
     * than head and shoulders out ({@code neck}: whether the beads are that deep on you).
     */
    public static double rise(BeadSettings s, boolean jump, boolean dive, boolean atWall, boolean top, boolean neck,
            double breath) {
        if (jump) {
            if (atWall) {
                return top ? Math.max(0.42, s.wallClimb()) : s.wallClimb();
            }
            double lift = Mth.lerp(breath, -0.8 * s.sinkSpeed(), s.struggleLift());
            return neck ? lift : Math.min(0, lift);
        }
        return dive ? -s.diveSpeed() : -s.sinkSpeed();
    }

    /** The beads' current at a place: slow, turning over blocks and minutes, the same for everyone. */
    public static Vec3 current(BeadSettings s, double x, double z, long time) {
        double t = time / (s.currentSeconds() * 20) * 2 * Math.PI;
        double k = 2 * Math.PI / s.currentBlocks();
        double angle = Math.PI * (Math.sin(x * k + t * 0.7) + Math.cos(z * k * 0.83 - t));
        double pull = s.current() * (0.6 + 0.4 * Math.sin((x + z) * k * 0.31 + t * 0.5));
        return new Vec3(Math.cos(angle) * pull, 0, Math.sin(angle) * pull);
    }

    // ------------------------------------------------------------------ breath

    private static boolean spared(LivingEntity e) {
        return e.getType().is(DWELLERS) || e.isSpectator() || e instanceof Player p && p.getAbilities().invulnerable;
    }

    private static void breathe(LivingBreatheEvent event) {
        LivingEntity e = event.getEntity();
        boolean under = submerged(e);
        // head clear and standing on something: that's a shallow, not a struggle
        if (!under && (e.onGround() || !isBeads(e.level(), e.blockPosition())) || spared(e)) {
            return;
        }
        event.setCanBreathe(true);
        event.setRefillAirAmount(0);
        if (e.level().isClientSide) {
            return; // the server's count is the one that matters, and is sent
        }
        BeadSettings s = BeadSettings.get();
        if (e instanceof Player p) {
            if (GRACE.getOrDefault(p.getUUID(), Long.MIN_VALUE) > p.level().getGameTime()
                    || StormlightSupply.sustainBreath(p, s.breathCostPerSecond() / 20)) {
                return;
            }
        }
        event.setCanBreathe(false);
        event.setConsumeAirAmount(under ? s.airSubmerged() : s.airWading());
    }

    private static void drown(LivingDrownEvent event) {
        LivingEntity e = event.getEntity();
        if (!event.isDrowning() || !(e.level() instanceof ServerLevel level) || !in(e) || spared(e)) {
            return;
        }
        event.setDamageAmount(0); // not by water
        event.setBubbleCount(0);
        e.hurt(new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(SMOTHERED)), BeadSettings.get().damage());
    }

    // ------------------------------------------------------------------ the sea closing over holes

    private static final Direction[] FLOWS =
            {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    /** The level beads flow below: Shadesmar's bead line. Beads placed in other worlds stay where they are put. */
    public static int line(Level level) {
        return Realms.isShadesmar(level) ? level.getSeaLevel() : Integer.MIN_VALUE;
    }

    public static boolean flows(Level level, BlockPos pos, int line) {
        for (Direction d : FLOWS) {
            BlockPos to = pos.relative(d);
            if (to.getY() < line && !level.isOutsideBuildHeight(to) && level.isLoaded(to)
                    && level.getBlockState(to).isAir()) {
                return true;
            }
        }
        return false;
    }

    /** Beads run into the empty blocks beside and under them, below {@code line}. */
    public static void flow(ServerLevel level, BlockPos pos, int line) {
        for (Direction d : FLOWS) {
            BlockPos to = pos.relative(d);
            if (to.getY() < line && !level.isOutsideBuildHeight(to) && level.isLoaded(to)
                    && level.getBlockState(to).isAir()) {
                level.setBlockAndUpdate(to, SAContent.BEADS.get().defaultBlockState());
            }
        }
    }
}
