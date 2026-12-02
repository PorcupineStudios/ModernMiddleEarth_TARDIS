package com.porcupinestudios.tardisrb.time;

import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.entity.TardisBody;
import com.porcupinestudios.tardisrb.flight.Flight;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.progression.Health;
import com.porcupinestudios.tardisrb.vortex.Vortex;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * What the paradox meter does to a past (stages from {@link PastTuning.Stages}, numbers from {@link
 * PastTuning.Effects}) and how hard it is to leave (escape, {@link PastTuning.Escape}):
 * <ul>
 * <li><b>Unease</b>: sounds drop out and wrong sounds play, moments of darkness, the first warning.
 * <li><b>Fraying</b>: blocks round players flicker to their present state, players are pulled back a second or two
 * now and then, hostile echoes appear.
 * <li><b>Unravelling</b>: changes stop carrying forward ({@link PastActions}), patches of land swap with the
 * present's, more echoes, the meter creeps up by itself, and taking off needs a spin-up.
 * <li><b>Collapse coming</b>: the land round the crew erases to the void from the edges inward, gravity weakens,
 * paradoxical actions strike back, and a collapse wall chases the TARDIS down the vortex.
 * <li><b>Collapse</b> (the meter's max): the past ends. Anyone still outside the TARDIS is lost in time (dies there:
 * what they carried is lost with the past); the TARDIS is thrown into the vortex at its weakest, the wall right
 * behind it. Nobody aboard dies outright.
 * </ul>
 * Escape: the vortex out of a past is rougher the higher its meter (or the crew's instability): more arcs, closer
 * together, harder hits, and the collapse wall.
 */
public final class ParadoxEffects {
    /** TARDIS module data: a spin-up under way ({@code until}, {@code pilot}). */
    public static final String SPIN = "tardis_rb:spin_up";
    private static final String ECHO_TAG = "tardis_rb_echo";

    private static final Map<String, Integer> STAGE = new HashMap<>();
    private static final Map<UUID, ArrayDeque<Vec3>> TRAIL = new HashMap<>();
    private static final Map<UUID, List<BlockPos>> FLICKERED = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private ParadoxEffects() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) {
                second(e.getServer());
            }
        });
    }

    /** The stage at a meter value: 0 steady, 1 unease, 2 fraying, 3 unravelling, 4 collapse coming, 5 collapse. */
    public static int stage(double meter) {
        PastTuning.Stages s = PastTuning.get().stages();
        if (meter >= Paradox.settings().max()) {
            return 5;
        }
        return meter >= s.collapseComing() ? 4 : meter >= s.unravelling() ? 3 : meter >= s.fraying() ? 2
                : meter >= s.unease() ? 1 : 0;
    }

    private static final String[] STAGE_NAMES = {"steady", "unease", "fraying", "unravelling", "collapse_coming",
            "collapse"};
    private static final String[] STAGE_TEXT = {"Time settles.", "Something is wrong with this moment...",
            "The past is fraying round you!", "The past is unravelling: nothing you do here will last!",
            "The past is collapsing! Get back to the TARDIS!", "The past collapses!"};

    // ---------------------------------------------------------------- each second

    static void second(MinecraftServer server) {
        Map<String, List<PastWorlds.Info>> byPast = new HashMap<>();
        for (PastWorlds.Info i : PastWorlds.all(server)) {
            byPast.computeIfAbsent(i.pastId(), k -> new ArrayList<>()).add(i);
        }
        Paradox paradox = Paradox.get(server);
        PastTuning t = PastTuning.get();
        for (Map.Entry<String, List<PastWorlds.Info>> e : byPast.entrySet()) {
            String id = e.getKey();
            List<ServerPlayer> players = new ArrayList<>();
            for (PastWorlds.Info i : e.getValue()) {
                ServerLevel l = server.getLevel(i.key());
                if (l != null) {
                    players.addAll(l.players());
                }
            }
            double meter = paradox.meter(id);
            if (players.isEmpty() && meter < t.stages().unravelling()) {
                continue;
            }
            if (meter >= t.stages().unravelling() && !players.isEmpty()) {
                meter = paradox.add(id, t.effects().creep());
            }
            int stage = stage(meter);
            Integer was = STAGE.put(id, stage);
            if (was != null && stage > was) {
                announce(server, id, players, stage);
            }
            if (stage >= 5) {
                collapse(server, id, e.getValue());
                STAGE.remove(id);
                continue;
            }
            for (ServerPlayer p : players) {
                effects(server, p, stage, t.effects());
            }
            if (stage >= 4) {
                erase(server, id, e.getValue(), players, meter, t);
            }
        }
        STAGE.keySet().retainAll(byPast.keySet());
        spinUps(server);
        cleanEchoes(server);
    }

    private static void announce(MinecraftServer server, String id, List<ServerPlayer> players, int stage) {
        Component text = Component.translatableWithFallback("tardis_rb.paradox.stage." + STAGE_NAMES[stage],
                STAGE_TEXT[stage]).withStyle(stage >= 4 ? ChatFormatting.RED : ChatFormatting.LIGHT_PURPLE);
        List<ServerPlayer> told = new ArrayList<>(players);
        crewAboard(server, id).forEach(p -> {
            if (!told.contains(p)) {
                told.add(p);
            }
        });
        for (ServerPlayer p : told) {
            p.sendSystemMessage(text);
            p.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.MASTER, 1, 0.5F + 0.1F * stage);
        }
    }

    /** Players aboard the TARDIS of a past's crew (in its interior). */
    private static List<ServerPlayer> crewAboard(MinecraftServer server, String id) {
        List<ServerPlayer> out = new ArrayList<>();
        Optional<ServerLevel> interior = Interiors.level(server);
        Optional<TardisRecord> tardis = tardisOf(server, id);
        if (interior.isPresent() && tardis.isPresent()) {
            for (ServerPlayer p : interior.get().players()) {
                if (Interiors.at(interior.get(), p.blockPosition()).filter(r -> r.id().equals(tardis.get().id()))
                        .isPresent()) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    private static Optional<TardisRecord> tardisOf(MinecraftServer server, String pastId) {
        String crew = pastId.substring(0, pastId.indexOf('@'));
        for (TardisRecord r : TardisManager.get(server).all()) {
            if (r.id().toString().equals(crew)) {
                return Optional.of(r);
            }
        }
        return Optional.empty();
    }

    private static void effects(MinecraftServer server, ServerPlayer p, int stage, PastTuning.Effects fx) {
        ServerLevel level = p.serverLevel();
        // restore last second's flickers
        List<BlockPos> back = FLICKERED.remove(p.getUUID());
        if (back != null) {
            back.forEach(pos -> p.connection.send(new ClientboundBlockUpdatePacket(level, pos)));
        }
        ArrayDeque<Vec3> trail = TRAIL.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
        trail.addLast(p.position());
        while (trail.size() > Math.max(2, fx.stutterTicks() / 20 + 1)) {
            trail.removeFirst();
        }
        if (stage >= 1 && RANDOM.nextDouble() < fx.sound()) {
            p.playNotifySound(RANDOM.nextBoolean() ? SoundEvents.AMBIENT_CAVE.value() : SoundEvents.WARDEN_HEARTBEAT,
                    SoundSource.AMBIENT, 0.8F, 0.5F);
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 30, 0, false, false));
        }
        if (stage >= 2 && RANDOM.nextDouble() < fx.flicker()) {
            flicker(server, p, level, fx.flickerRadius());
        }
        if (stage >= 2 && RANDOM.nextDouble() < fx.stutter() && trail.size() > 1) {
            Vec3 to = trail.peekFirst();
            p.teleportTo(to.x, to.y, to.z);
            p.playNotifySound(SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 0.7F, 0.6F);
        }
        double echo = stage >= 3 ? fx.echoUnravelling() : stage >= 2 ? fx.echo() : 0;
        if (echo > 0 && RANDOM.nextDouble() < echo) {
            echo(level, p, fx);
        }
        if (stage >= 3 && RANDOM.nextDouble() < PastTuning.get().effects().swap()) {
            swap(server, level, p, fx.swapRadius());
        }
        if (stage >= 4) {
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.JUMP, 40, 1, false, false));
        }
    }

    /** Blocks round a player show the present's state for a moment (sent to them only). */
    private static void flicker(MinecraftServer server, ServerPlayer p, ServerLevel level, int radius) {
        ServerLevel present = server.getLevel(PastWorlds.present(server, level.dimension()));
        if (present == null) {
            return;
        }
        List<BlockPos> shown = new ArrayList<>();
        BlockPos c = p.blockPosition();
        for (int i = 0; i < 24; i++) {
            BlockPos pos = c.offset(RANDOM.nextInt(radius * 2 + 1) - radius, RANDOM.nextInt(radius + 1) - radius / 2,
                    RANDOM.nextInt(radius * 2 + 1) - radius);
            if (!present.isLoaded(pos)) {
                continue;
            }
            BlockState now = present.getBlockState(pos);
            if (now != level.getBlockState(pos)) {
                p.connection.send(new ClientboundBlockUpdatePacket(pos, now));
                shown.add(pos);
            } else if (!level.getBlockState(pos).isAir() && RANDOM.nextInt(4) == 0) {
                p.connection.send(new ClientboundBlockUpdatePacket(pos, Blocks.AIR.defaultBlockState()));
                shown.add(pos);
            }
        }
        if (!shown.isEmpty()) {
            FLICKERED.put(p.getUUID(), shown);
        }
    }

    /** A hostile echo of something that was, near a player. */
    private static void echo(ServerLevel level, ServerPlayer p, PastTuning.Effects fx) {
        if (fx.echoes().isEmpty()) {
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(fx.echoes().get(RANDOM.nextInt(fx.echoes().size())));
        Optional<EntityType<?>> type = id == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(id);
        if (type.isEmpty()) {
            return;
        }
        double a = RANDOM.nextDouble() * Math.PI * 2;
        double r = 8 + RANDOM.nextDouble() * 8;
        BlockPos at = BlockPos.containing(p.getX() + Math.cos(a) * r, p.getY() + 2, p.getZ() + Math.sin(a) * r);
        Entity e = type.get().spawn(level, at, MobSpawnType.EVENT);
        if (e == null) {
            return;
        }
        e.addTag(ECHO_TAG);
        e.getPersistentData().putLong(ECHO_TAG, level.getGameTime() + fx.echoLife());
        e.setCustomName(Component.translatableWithFallback("tardis_rb.paradox.echo", "Echo"));
        e.setGlowingTag(true);
        if (e instanceof Mob m) {
            m.setTarget(p);
        }
        if (e instanceof Vex v) {
            v.setLimitedLife(fx.echoLife());
        }
    }

    private static void cleanEchoes(MinecraftServer server) {
        for (PastWorlds.Info i : PastWorlds.all(server)) {
            ServerLevel l = server.getLevel(i.key());
            if (l == null) {
                continue;
            }
            for (Entity e : l.getAllEntities()) {
                if (e.getTags().contains(ECHO_TAG) && l.getGameTime() > e.getPersistentData().getLong(ECHO_TAG)) {
                    e.discard();
                }
            }
        }
    }

    /** A patch of land near a player turns to the present's. */
    private static void swap(MinecraftServer server, ServerLevel level, ServerPlayer p, int radius) {
        ServerLevel present = server.getLevel(PastWorlds.present(server, level.dimension()));
        if (present == null) {
            return;
        }
        double a = RANDOM.nextDouble() * Math.PI * 2;
        double d = 6 + RANDOM.nextDouble() * 14;
        BlockPos c = BlockPos.containing(p.getX() + Math.cos(a) * d, p.getY(), p.getZ() + Math.sin(a) * d);
        present.getChunk(c); // the present's land there, made if need be
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-radius, -radius, -radius), c.offset(radius, radius,
                radius))) {
            if (pos.distSqr(c) <= radius * radius) {
                BlockState now = present.getBlockState(pos);
                if (now != level.getBlockState(pos) && !now.hasBlockEntity()
                        && !level.getBlockState(pos).hasBlockEntity()) {
                    level.setBlock(pos, now, Block.UPDATE_CLIENTS);
                    PastChunks.edited(level, pos);
                }
            }
        }
        level.playSound(null, c, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 1, 0.6F);
    }

    /** Collapse coming: columns erase to the void, closing in on the crew from the edges. */
    private static void erase(MinecraftServer server, String id, List<PastWorlds.Info> pasts,
            List<ServerPlayer> players, double meter, PastTuning t) {
        double max = Paradox.settings().max();
        double f = Mth.clamp((meter - t.stages().collapseComing()) / Math.max(1e-6, max - t.stages()
                .collapseComing()), 0, 1);
        double radius = t.effects().eraseFar() + (t.effects().eraseNear() - t.effects().eraseFar()) * f;
        for (ServerPlayer p : players) {
            ServerLevel level = p.serverLevel();
            Optional<GlobalPos> box = tardisOf(server, id).flatMap(TardisRecord::location)
                    .filter(g -> g.dimension().equals(level.dimension()));
            Vec3 centre = box.map(g -> Vec3.atCenterOf(g.pos())).orElse(p.position());
            for (int k = 0; k < t.effects().eraseColumns(); k++) {
                double a = RANDOM.nextDouble() * Math.PI * 2;
                double r = radius + RANDOM.nextDouble() * 8;
                int x = Mth.floor(centre.x + Math.cos(a) * r);
                int z = Mth.floor(centre.z + Math.sin(a) * r);
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
                for (int y = level.getMaxBuildHeight() - 1; y >= level.getMinBuildHeight(); y--) {
                    if (!level.getBlockState(pos.setY(y)).isAir()) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS
                                | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        }
    }

    /** The past ends: everyone outside is lost in time, the TARDIS is thrown into the vortex, the pasts close. */
    static void collapse(MinecraftServer server, String id, List<PastWorlds.Info> pasts) {
        TardisRB.LOG.info("Past {} collapsed", id);
        for (PastWorlds.Info i : pasts) {
            ServerLevel l = server.getLevel(i.key());
            if (l == null) {
                continue;
            }
            for (ServerPlayer p : List.copyOf(l.players())) {
                p.sendSystemMessage(Component.translatableWithFallback("tardis_rb.paradox.lost",
                        "You are lost in time.").withStyle(ChatFormatting.DARK_RED));
                p.hurt(p.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
            }
        }
        Optional<TardisRecord> tardis = tardisOf(server, id);
        if (tardis.isPresent() && tardis.get().location().isPresent()
                && pasts.stream().anyMatch(i -> i.key().equals(tardis.get().location().get().dimension()))) {
            throwIntoVortex(server, tardis.get());
        }
        for (PastWorlds.Info i : pasts) {
            PastWorlds.close(server, i);
        }
        Paradox.get(server).close(id);
    }

    /** At its weakest, with the collapse wall right behind (the collapse). */
    private static void throwIntoVortex(MinecraftServer server, TardisRecord tardis) {
        GlobalPos at = tardis.location().get();
        CompoundTag mark = new CompoundTag();
        mark.putBoolean("collapse", true);
        tardis.setModuleData(SPIN, mark);
        Health.set(tardis, Math.min(Health.get(tardis), Health.max(tardis) * 0.25));
        Flight.Outcome out = Vortex.depart(server, tardis, Optional.empty(), at.pos(), Optional.empty(),
                Optional.empty());
        tardis.setModuleData(SPIN, new CompoundTag());
        if (!out.done()) {
            // the vortex is shut to it: it is thrown back into the present, battered
            ServerLevel present = server.getLevel(PastWorlds.present(server, at.dimension()));
            if (present != null) {
                Flight.summon(server, tardis, present, at.pos());
                Health.set(tardis, Math.min(Health.get(tardis), Health.max(tardis) * 0.1));
            }
        }
    }

    // ---------------------------------------------------------------- escape

    /**
     * Taking off from an unstable past: from {@code spin_up_from}, the first pull starts a spin-up (seconds by the
     * meter) and the TARDIS leaves by itself when it ends (whoever is outside then is left behind); meanwhile the
     * meter rises. Gives true while it is held back.
     */
    public static boolean holdBack(MinecraftServer server, TardisRecord tardis, Optional<ServerPlayer> pilot) {
        Optional<PastWorlds.Info> past = tardis.location().flatMap(g -> PastWorlds.info(server, g.dimension()));
        if (past.isEmpty()) {
            return false;
        }
        CompoundTag spin = tardis.moduleData(SPIN);
        long now = TimeTravel.now(server);
        if (spin.contains("until")) {
            if (now >= spin.getLong("until")) {
                tardis.setModuleData(SPIN, new CompoundTag());
                return false;
            }
            pilot.ifPresent(p -> p.displayClientMessage(Component.translatableWithFallback(
                    "tardis_rb.paradox.spinning", "The time rotor is still spinning up: %s s",
                    (spin.getLong("until") - now + 19) / 20), true));
            return true;
        }
        double meter = Paradox.get(server).meter(past.get().pastId());
        double secs = PastTuning.get().escape().spinUp(meter, Paradox.settings().max());
        if (secs <= 0 || pilot.filter(TimeTools::discharge).isPresent()) {
            return false;
        }
        CompoundTag tag = new CompoundTag();
        tag.putLong("until", now + (long) (secs * 20));
        pilot.ifPresent(p -> tag.putUUID("pilot", p.getUUID()));
        tardis.setModuleData(SPIN, tag);
        for (ServerPlayer p : crewAboard(server, past.get().pastId())) {
            p.sendSystemMessage(Component.translatableWithFallback("tardis_rb.paradox.spin_up",
                    "The TARDIS strains against the unravelling past: spinning up for %s s. Anyone outside will be left behind!",
                    (long) Math.ceil(secs)).withStyle(ChatFormatting.GOLD));
        }
        return true;
    }

    private static void spinUps(MinecraftServer server) {
        long now = TimeTravel.now(server);
        for (TardisRecord t : TardisManager.get(server).all()) {
            CompoundTag spin = t.moduleData(SPIN);
            if (!spin.contains("until")) {
                continue;
            }
            Optional<PastWorlds.Info> past = t.location().flatMap(g -> PastWorlds.info(server, g.dimension()));
            if (past.isEmpty()) {
                t.setModuleData(SPIN, new CompoundTag());
                continue;
            }
            if (now < spin.getLong("until")) {
                Paradox.get(server).add(past.get().pastId(), PastTuning.get().escape().spinUpRise());
                t.location().ifPresent(g -> {
                    ServerLevel l = server.getLevel(g.dimension());
                    if (l != null) {
                        l.playSound(null, g.pos(), SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 2, 0.5F);
                    }
                });
                continue;
            }
            Optional<ServerPlayer> pilot = spin.hasUUID("pilot")
                    ? Optional.ofNullable(server.getPlayerList().getPlayer(spin.getUUID("pilot"))) : Optional.empty();
            TimeTravel.console(server, t).ifPresent(console -> {
                Flight.Outcome out = com.porcupinestudios.tardisrb.console.ConsoleControls.takeOff(server, t,
                        console, pilot);
                if (!out.done()) {
                    t.setModuleData(SPIN, new CompoundTag());
                    pilot.ifPresent(p -> p.displayClientMessage(out.problem().get(), true));
                }
            });
        }
    }

    /**
     * Sets a trip off from where the TARDIS stands: fixes its time target, and when it leaves an unstable past (or
     * carries unstable travellers), how rough the vortex is ({@code paradox}, 0-1) and the collapse wall behind it.
     */
    public static void departing(MinecraftServer server, TardisRecord tardis, GlobalPos from, CompoundTag trip) {
        TimeTravel.fixTarget(server, tardis);
        Paradox paradox = Paradox.get(server);
        double max = Math.max(1, Paradox.settings().max());
        double meter = PastWorlds.info(server, from.dimension()).map(i -> paradox.meter(i.pastId())).orElse(0.0);
        double unstable = 0;
        for (ServerPlayer p : crewAboard(server, tardis.id() + "@0")) {
            unstable += paradox.instability(server, p.getUUID());
        }
        boolean collapse = tardis.moduleData(SPIN).getBoolean("collapse");
        double m = collapse ? max : Math.max(meter, unstable * Paradox.settings().instabilityStart());
        trip.putDouble("paradox", Mth.clamp(m / max, 0, 1));
        PastTuning.Escape e = PastTuning.get().escape();
        double wall = e.wall(m, max);
        if (wall > 0) {
            trip.putDouble("wall_speed", wall);
            trip.putDouble("wall_z", collapse ? -8 : -e.wallBehind());
        }
    }

    /**
     * Moves the collapse wall on and says whether it has caught the box. Caught: it will crash-land in a moment near
     * its target ({@code crash_spread}), carrying the crew's instability up.
     */
    public static boolean wallCatches(MinecraftServer server, TardisRecord tardis, CompoundTag trip, TardisBody body) {
        double speed = trip.getDouble("wall_speed");
        if (speed <= 0 || trip.contains("crash")) {
            return false;
        }
        double wall = trip.getDouble("wall_z") + speed;
        trip.putDouble("wall_z", wall);
        double gap = body.getZ() - wall;
        if (server.getTickCount() % 20 == 0 && body.getFirstPassenger() instanceof ServerPlayer p) {
            p.displayClientMessage(Component.translatableWithFallback("tardis_rb.paradox.wall",
                    "The collapse is %s blocks behind!", (int) Math.max(0, gap)).withStyle(ChatFormatting.RED), true);
        }
        if (gap > 0) {
            return false;
        }
        long spread = PastTuning.get().escape().crashSpread();
        java.util.OptionalLong target = TimeTravel.targetPast(server, tardis, List.of());
        long base = target.orElse(TimeTravel.now(server) - spread);
        long moment = Math.max(0, Math.min(TimeTravel.now(server) - 200,
                base + (long) ((RANDOM.nextDouble() * 2 - 1) * spread)));
        trip.putLong("crash_moment", moment);
        Paradox paradox = Paradox.get(server);
        for (ServerPlayer p : crewAboard(server, tardis.id() + "@0")) {
            paradox.setInstability(server, p.getUUID(), paradox.instability(server, p.getUUID())
                    + Paradox.settings().max() * Paradox.settings().carryShare());
            p.sendSystemMessage(Component.translatableWithFallback("tardis_rb.paradox.caught",
                    "The collapse catches the TARDIS and flings it out of the vortex!").withStyle(ChatFormatting.RED));
        }
        return true;
    }

    static void forget(UUID player) {
        TRAIL.remove(player);
        FLICKERED.remove(player);
    }
}
