package com.porcupinestudios.tardisrb.time.gear;

import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import com.porcupinestudios.tardisrb.time.ParadoxEffects;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Time Watch's jumps (numbers: {@code time_gear/settings.json}, {@code watch}): one traveller, alone, to a moment
 * up to {@code max_back} ticks back, or home. A jump costs a TARDIS trip's time energy times {@code fuel_multiplier}
 * from the cells carried (creative pays nothing), lands rough ({@code nausea}, {@code damage}, up to {@code scatter}
 * blocks off), and the watch then rests for {@code cooldown} ticks. Out of a past past the {@code escape_stage}
 * paradox stage only a TARDIS gets you: the watch refuses. The traveller is their own crew: their past is their own.
 */
public final class WatchTravel {
    private WatchTravel() {}

    /** Why a jump or going home can't start, or empty. */
    static Optional<Component> refused(ServerPlayer player) {
        GearTuning.Watch w = GearTuning.get().watch();
        if (!w.enabled()) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.watch.off",
                    "The watch's face stays dark: it doesn't work in this world"));
        }
        if (!holding(player)) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.watch.hold", "Hold the Time Watch"));
        }
        ServerLevel level = player.serverLevel();
        if (!PastWorlds.isPast(level.dimension()) && PastWorlds.timeless(player.server, level)) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.watch.timeless",
                    "The watch can't find a timeline to jump along here"));
        }
        if (!escapable(player)) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.watch.held",
                    "The past holds on: the watch can't pull you out now. Only a TARDIS can"));
        }
        ItemStack held = heldWatch(player);
        if (TimeTransit.travelling(player)) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.watch.on_the_way",
                    "You are already on your way through time"));
        }
        if (player.getCooldowns().isOnCooldown(held.getItem())) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.watch.resting",
                    "The watch is still winding itself up"));
        }
        return Optional.empty();
    }

    static boolean holding(ServerPlayer player) {
        return !heldWatch(player).isEmpty();
    }

    private static ItemStack heldWatch(ServerPlayer player) {
        for (ItemStack s : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (s.getItem() instanceof TimeWatchItem) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    /** The paradox stage of the past a player is in (0 in the present). */
    static int stage(ServerPlayer player) {
        return TimeTravel.visit(player.server, player.getUUID())
                .map(v -> ParadoxEffects.stage(Paradox.get(player.server).meter(TimeTravel.pastId(player.getUUID(), v))))
                .orElse(0);
    }

    static float meter(ServerPlayer player) {
        return TimeTravel.visit(player.server, player.getUUID())
                .map(v -> (float) Paradox.get(player.server).meter(TimeTravel.pastId(player.getUUID(), v)))
                .orElse(0F);
    }

    static boolean escapable(ServerPlayer player) {
        return stage(player) <= GearTuning.get().watch().escapeStage();
    }

    /** Jumps a player to a moment (the present: home). Gives the answer shown on the watch's face. */
    public static Component jump(ServerPlayer player, long target) {
        Optional<Component> no = refused(player);
        if (no.isPresent()) {
            return no.get();
        }
        GearTuning.Watch w = GearTuning.get().watch();
        Tuning.TimeTravelTuning tt = TardisContent.tuning().timeTravel();
        long now = TimeTravel.now(player.server);
        if (target >= now - tt.presentWithin()) {
            return home(player);
        }
        if (w.maxBack() > 0 && now - target > w.maxBack()) {
            return Component.translatableWithFallback("tardis_rb.watch.too_far",
                    "The watch only winds back %s", TimeText.span(w.maxBack()));
        }
        if (target < 0 && (!w.deepTime() || tt.deep().limit() <= 0)) {
            return Component.translatableWithFallback("tardis_rb.watch.no_deep",
                    "The watch can't reach before the world began");
        }
        long to = Math.max(-tt.deep().limit(), target);
        Optional<Component> poor = fuelShort(player, now, to);
        if (poor.isPresent()) {
            return poor.get();
        }
        // the past is made while the traveller watches the world rewind to it, or falls through the vortex
        // (TimeTransit); the fare is paid on landing
        ServerLevel past = destination(player, to);
        effects(player, true);
        TimeTransit.begin(player, past, Optional.of(to), p -> {
            Optional<Component> stop = refused(p).or(() -> fuelShort(p, TimeTravel.now(p.server), to));
            if (stop.isPresent()) {
                return stop;
            }
            pay(p, TimeTravel.now(p.server), to);
            TimeTravel.send(p, to, Optional.empty());
            land(p, w);
            rest(p, w);
            return Optional.empty();
        });
        return Component.translatableWithFallback("tardis_rb.watch.jumping", "Unwinding to %s",
                TimeText.stamp(WorldClock.dayTimeAt(player.server, to)));
    }

    /** What a jump to {@code to} lacks in time energy, or empty (creative needs none). */
    private static Optional<Component> fuelShort(ServerPlayer player, long now, long to) {
        if (player.getAbilities().instabuild) {
            return Optional.empty();
        }
        Tuning.TimeTravelTuning tt = TardisContent.tuning().timeTravel();
        for (long[] c : TimeNet.Watch.cost(fuel(tt), deep(tt), GearTuning.get().watch().fuelMultiplier(), now, to)) {
            long have = TimeCharge.total(player.getInventory(), (int) c[0]);
            if (have < c[1]) {
                return Optional.of(Component.translatableWithFallback("tardis_rb.watch.fuel",
                        "The jump needs %s time energy of tier %s (you carry %s)", c[1], c[0], have));
            }
        }
        return Optional.empty();
    }

    private static void pay(ServerPlayer player, long now, long to) {
        if (player.getAbilities().instabuild) {
            return;
        }
        Tuning.TimeTravelTuning tt = TardisContent.tuning().timeTravel();
        for (long[] c : TimeNet.Watch.cost(fuel(tt), deep(tt), GearTuning.get().watch().fuelMultiplier(), now, to)) {
            TimeCharge.take(player.getInventory(), (int) c[0], c[1]);
        }
    }

    /**
     * The level a jump on foot to {@code to} lands in: the past of the present the player is in (opened now). Also for
     * whatever else throws one person back (a Weeping Angel's touch).
     */
    public static ServerLevel destination(ServerPlayer player, long to) {
        ServerLevel here = player.serverLevel();
        ResourceKey<Level> source = PastWorlds.isPast(here.dimension())
                ? PastWorlds.present(player.server, here.dimension()) : here.dimension();
        // its clock starts when the traveller lands (at the passage's shortest), so they arrive at the moment chosen,
        // not at the moment plus the passage; until then it is made a little before it
        long lands = TimeTravel.now(player.server) + TimeTransit.shortest(player, Optional.of(to));
        ServerLevel past = PastWorlds.open(player.server, source, player.getUUID(), to,
                PastWorlds.sinceOf(player.server, player.getUUID(), to).orElse(lands));
        return past != null ? past : here;
    }

    /** Takes a player home to the present. */
    public static Component home(ServerPlayer player) {
        Optional<Component> no = refused(player);
        if (no.isPresent()) {
            return no.get();
        }
        if (TimeTravel.timeOf(player).isEmpty()) {
            return Component.translatableWithFallback("tardis_rb.watch.already_home", "You are in the present");
        }
        GearTuning.Watch w = GearTuning.get().watch();
        ServerLevel here = player.serverLevel();
        ServerLevel present = PastWorlds.isPast(here.dimension()) ? Optional.ofNullable(player.server.getLevel(
                PastWorlds.present(player.server, here.dimension()))).orElse(player.server.overworld()) : here;
        effects(player, true);
        TimeTransit.begin(player, present, Optional.empty(), p -> {
            Optional<Component> stop = refused(p);
            if (stop.isPresent()) {
                return stop;
            }
            TimeTravel.home(p);
            land(p, w);
            rest(p, w);
            return Optional.empty();
        });
        return Component.translatableWithFallback("tardis_rb.watch.going_home", "Winding on to the present");
    }

    private static void rest(ServerPlayer player, GearTuning.Watch w) {
        ItemStack held = heldWatch(player);
        if (!held.isEmpty() && w.cooldown() > 0) {
            player.getCooldowns().addCooldown(held.getItem(), w.cooldown());
        }
    }

    /** The rough landing: a little off, dizzy and bruised. */
    private static void land(ServerPlayer player, GearTuning.Watch w) {
        ServerLevel level = player.serverLevel();
        if (w.scatter() > 0) {
            for (int i = 0; i < 8; i++) {
                double dx = (player.getRandom().nextDouble() * 2 - 1) * w.scatter();
                double dz = (player.getRandom().nextDouble() * 2 - 1) * w.scatter();
                Vec3 to = player.position().add(dx, 0, dz);
                if (level.noCollision(player, player.getBoundingBox().move(dx, 0, dz))
                        && !level.noCollision(player, player.getBoundingBox().move(dx, -1, dz))) {
                    player.teleportTo(to.x, to.y, to.z);
                    break;
                }
            }
        }
        if (w.nausea() > 0) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, w.nausea(), 0, false, false));
        }
        if (w.damage() > 0 && !player.getAbilities().invulnerable) {
            player.hurt(player.damageSources().magic(), w.damage());
        }
        effects(player, false);
    }

    private static void effects(ServerPlayer player, boolean leaving) {
        ServerLevel level = player.serverLevel();
        // round the feet, not in the eyes (the transition is what the traveller sees)
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 0.2, player.getZ(), 50, 0.7,
                0.15, 0.7, 0.04);
        level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F,
                leaving ? 0.6F : 0.8F);
    }

    static long[] fuel(Tuning.TimeTravelTuning tt) {
        return new long[] {tt.fuelTier(), tt.fuelBase(), tt.fuelPerDay(), tt.fuelMax()};
    }

    static long[] deep(Tuning.TimeTravelTuning tt) {
        return new long[] {tt.deep().fuelTier(), tt.deep().fuelBase(), tt.deep().fuelPerDay(), tt.deep().fuelMax()};
    }

    /** Sends a player the watch's face (with {@code message}, the last answer). */
    public static void open(ServerPlayer player, String message) {
        Tuning.TimeTravelTuning tt = TardisContent.tuning().timeTravel();
        GearTuning.Watch w = GearTuning.get().watch();
        long now = TimeTravel.now(player.server);
        long moment = TimeTravel.timeOf(player).orElse(now);
        long[] charge = new long[9];
        for (int tier = 1; tier < charge.length; tier++) {
            charge[tier] = TimeCharge.total(player.getInventory(), tier);
        }
        ItemStack held = heldWatch(player);
        int cooldown = held.isEmpty() ? 0 : Math.round(player.getCooldowns().getCooldownPercent(held.getItem(), 0)
                * w.cooldown());
        PacketDistributor.sendToPlayer(player, new TimeNet.Watch(now, WorldClock.dayTimeAt(player.server, now),
                moment, WorldClock.dayTimeAt(player.server, moment), TimeTravel.timeOf(player).isPresent(),
                meter(player), (float) Paradox.settings().max(), stage(player), fuel(tt), deep(tt),
                w.fuelMultiplier(), charge, w.maxBack(), w.deepTime() && tt.deep().limit() > 0, cooldown,
                escapable(player), player.getAbilities().instabuild, message));
    }
}
