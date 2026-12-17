package com.porcupinestudios.tardisrb.flight;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.entity.PilotCamera;
import com.porcupinestudios.tardisrb.entity.TardisBody;
import com.porcupinestudios.tardisrb.entity.TardisEntities;
import com.porcupinestudios.tardisrb.net.PilotNet;
import com.porcupinestudios.tardisrb.progression.Health;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import com.porcupinestudios.tardisrb.progression.Unlocks;
import com.porcupinestudios.tardisrb.vortex.Vortex;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import qouteall.imm_ptl.core.api.PortalAPI;

/**
 * Flying the loose box with the flight yoke (docs/free-flight-plan.md slice 4, Aaron 2026-11-08: one control enters the
 * third-person view to pilot; Shift only stops piloting). {@link #start} moves the crew member out to the box (Immersive
 * Portals' seamless teleport across dimensions, no loading screen) and seats them in it, invisible and unhurt; their
 * client then steers it ({@code TardisBody}) and shows it from behind ({@code client/PilotClient}). Getting off (Shift,
 * the thrusters going off, the box setting down or jumping) puts them back where they stood at the console. Where to go
 * back to is kept on the player ({@value #TAG}), so a pilot who logs out mid-flight comes back inside.
 */
public final class Piloting {
    public static final ResourceLocation FEATURE = TardisRB.id("piloting");
    static final String TAG = "tardis_rb_pilot";
    /** Ticks to wait for the box to be there to sit in after the move out. */
    private static final int MOUNT_WAIT = 40;

    private static final Map<UUID, UUID> PENDING = new HashMap<>();
    private static final Map<UUID, Integer> WAIT = new HashMap<>();
    private static final Set<UUID> RETURNING = new HashSet<>();
    /** Pilots changing seats (box <-> camera): getting off doesn't end their piloting. */
    private static final Set<UUID> HOLD = new HashSet<>();
    /** Where each pilot's box was a second ago (to tell boosting from the speed it flew). */
    private static final Map<UUID, Vec3> LAST = new HashMap<>();

    private Piloting() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Piloting::onTick);
        NeoForge.EVENT_BUS.addListener(Piloting::onMount);
        NeoForge.EVENT_BUS.addListener(Piloting::onDamage);
        NeoForge.EVENT_BUS.addListener(Piloting::onLogin);
    }

    /** True while the player is flying a box (or on the way out to it). */
    public static boolean isPilot(ServerPlayer player) {
        return player.getPersistentData().contains(TAG);
    }

    /** Puts {@code player} at the controls of the loose box. Says what happened. */
    public static Component start(MinecraftServer server, TardisRecord tardis, ServerPlayer player) {
        Unlocks.Result unlocked = Unlocks.check(server, tardis, FEATURE, Optional.of(player));
        if (!unlocked.allowed()) {
            return unlocked.reason();
        }
        return seat(server, tardis, player);
    }

    /**
     * {@link #start} without the feature check: the time vortex seats whoever pulled the dematerialisation lever
     * ({@code vortex/Vortex}), piloting unlocked or not.
     */
    public static Component seat(MinecraftServer server, TardisRecord tardis, ServerPlayer player) {
        if (!FreeFlight.isLoose(tardis)) {
            return Component.translatableWithFallback("tardis_rb.pilot.not_loose",
                    "The box has to come loose first (phase key, then the phase lever)");
        }
        if (!FreeFlight.thrusters(tardis) && !Vortex.inVortex(tardis)) {
            return Component.translatableWithFallback("tardis_rb.pilot.no_thrusters", "Switch the thrusters on first");
        }
        Optional<TardisBody> body = FreeFlight.body(server, tardis);
        if (body.isEmpty()) {
            return Component.translatableWithFallback("tardis_rb.pilot.no_body", "The box can't be reached");
        }
        if (body.get().isVehicle() || isPilot(player)) {
            return Component.translatableWithFallback("tardis_rb.pilot.taken", "Someone is already flying it");
        }
        CompoundTag back = new CompoundTag();
        back.putUUID("tardis", tardis.id());
        back.putString("dimension", player.level().dimension().location().toString());
        back.putDouble("x", player.getX());
        back.putDouble("y", player.getY());
        back.putDouble("z", player.getZ());
        back.putFloat("yaw", player.getYRot());
        back.putFloat("pitch", player.getXRot());
        player.getPersistentData().put(TAG, back);
        player.setInvisible(true);
        move(player, (ServerLevel) body.get().level(), body.get().position().add(0, 2.2, 0));
        PENDING.put(player.getUUID(), body.get().getUUID());
        WAIT.put(player.getUUID(), MOUNT_WAIT);
        return Component.translatableWithFallback("tardis_rb.pilot.start",
                "Flying: W A S D to move, Q / E up and down, sprint to boost, jump to brake, G to set down, Shift to stop");
    }

    /** Puts the pilot back where they stood at the console. */
    public static void stop(ServerPlayer player) {
        if (!isPilot(player)) {
            return;
        }
        CompoundTag back = player.getPersistentData().getCompound(TAG);
        player.getPersistentData().remove(TAG);
        PENDING.remove(player.getUUID());
        player.setInvisible(false);
        HOLD.remove(player.getUUID());
        LAST.remove(player.getUUID());
        Entity seat = player.getVehicle();
        if (player.isPassenger()) {
            player.stopRiding();
        }
        if (seat instanceof PilotCamera) {
            seat.discard();
        }
        ResourceLocation dim = ResourceLocation.tryParse(back.getString("dimension"));
        ServerLevel level = dim == null ? null
                : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (level == null) {
            level = player.server.overworld();
        }
        // a tick later: moved in the same tick as getting off, the client could still think it rode the box and drew a
        // copy of it beside the console (2026-11-20)
        ServerLevel to = level;
        Vec3 pos = new Vec3(back.getDouble("x"), back.getDouble("y"), back.getDouble("z"));
        float yaw = back.getFloat("yaw");
        float pitch = back.getFloat("pitch");
        LATER.put(player.getUUID(), new Later(player.server.getTickCount() + 2, () -> {
            move(player, to, pos);
            player.setYRot(yaw);
            player.setXRot(pitch);
        }));
    }

    /** Moves to run next tick (putting pilots back once their getting off has reached their client). */
    private static final Map<UUID, Later> LATER = new HashMap<>();

    private record Later(int at, Runnable run) {}

    /**
     * The box went on as a new body somewhere else (out of the vortex through a rift): its pilot goes with it and gets
     * back on, still piloting (and still going back to the console when they stop).
     */
    public static void carry(ServerPlayer player, TardisBody body) {
        if (!isPilot(player)) {
            return;
        }
        RETURNING.remove(player.getUUID()); // getting off the old body doesn't end it
        LATER.remove(player.getUUID());
        move(player, (ServerLevel) body.level(), body.position().add(0, 2.2, 0));
        PENDING.put(player.getUUID(), body.getUUID());
        WAIT.put(player.getUUID(), MOUNT_WAIT);
    }

    /** {@code pos}, or the first spot up to 16 blocks over it where the player isn't inside blocks (2026-11-20). */
    private static Vec3 free(ServerPlayer player, ServerLevel to, Vec3 pos) {
        to.getChunk(net.minecraft.core.BlockPos.containing(pos));
        for (int up = 0; up <= 16; up++) {
            Vec3 p = pos.add(0, up, 0);
            if (to.noCollision(player.getDimensions(player.getPose()).makeBoundingBox(p))) {
                return p;
            }
        }
        return pos;
    }

    private static void move(ServerPlayer player, ServerLevel to, Vec3 pos) {
        pos = free(player, to, pos);
        if (player.level() == to) {
            player.teleportTo(pos.x, pos.y, pos.z);
        } else {
            PortalAPI.teleportEntity(player, to, pos);
        }
    }

    private static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!LATER.isEmpty()) {
            List<Runnable> now = new ArrayList<>();
            LATER.values().removeIf(l -> {
                if (server.getTickCount() >= l.at()) {
                    now.add(l.run());
                    return true;
                }
                return false;
            });
            now.forEach(Runnable::run);
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.getVehicle() instanceof TardisBody) {
                player.setAirSupply(player.getMaxAirSupply()); // inside the box: no drowning, no air bubbles
            }
            if (isPilot(player) && player.tickCount % 10 == 0) {
                flying(server, player);
            }
        }
        for (Iterator<Map.Entry<UUID, UUID>> it = PENDING.entrySet().iterator(); it.hasNext();) {
            Map.Entry<UUID, UUID> e = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
            if (player == null) {
                it.remove();
                continue;
            }
            Entity body = ((ServerLevel) player.level()).getEntity(e.getValue());
            if ((body instanceof TardisBody || body instanceof PilotCamera) && body != null && !body.isVehicle()
                    && player.startRiding(body, true)) {
                it.remove();
                HOLD.remove(e.getKey());
                continue;
            }
            int left = WAIT.merge(e.getKey(), -1, Integer::sum);
            if (left <= 0) {
                it.remove();
                RETURNING.add(e.getKey());
            }
        }
        if (!RETURNING.isEmpty()) {
            Set<UUID> now = new HashSet<>(RETURNING);
            RETURNING.clear();
            for (UUID id : now) {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null) {
                    stop(player);
                }
            }
        }
    }

    /** Getting off the box (Shift, or the box going) ends piloting: the pilot goes back inside next tick. */
    private static void onMount(EntityMountEvent event) {
        if (!event.getLevel().isClientSide() && event.isDismounting()
                && (event.getEntityBeingMounted() instanceof TardisBody
                        || event.getEntityBeingMounted() instanceof PilotCamera)
                && event.getEntityMounting() instanceof ServerPlayer player && isPilot(player)
                && !HOLD.contains(player.getUUID())) {
            RETURNING.add(player.getUUID());
        }
    }

    private static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isPilot(player)) {
            event.setCanceled(true);
        }
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isPilot(player) && !player.isPassenger()) {
            RETURNING.add(player.getUUID());
        }
    }

    private static Optional<TardisRecord> tardisOf(ServerPlayer player) {
        CompoundTag back = player.getPersistentData().getCompound(TAG);
        return back.hasUUID("tardis") ? TardisManager.get(player.server).get(back.getUUID("tardis")) : Optional.empty();
    }

    /**
     * Every half second for each pilot: flying on the thrusters costs charge each second (more while boosting, told
     * from how fast the box went), and the pilot is sent the box's health, charge and speed bonuses (Aaron 2026-11-19).
     */
    private static void flying(MinecraftServer server, ServerPlayer player) {
        Optional<TardisRecord> found = tardisOf(player);
        if (found.isEmpty()) {
            return;
        }
        TardisRecord t = found.get();
        Tuning.FreeFlight ft = TardisContent.tuning().flight();
        double flightSpeed = 1 + Unlocks.stat(t, "flight_speed");
        if (player.tickCount % 20 == 0 && player.getVehicle() instanceof TardisBody body && body.thrusters()
                && !Vortex.inVortex(t)) {
            Vec3 now = body.position();
            Vec3 was = LAST.put(player.getUUID(), now);
            double perTick = was == null ? 0 : Math.hypot(now.x - was.x, now.z - was.z) / 20;
            boolean boosting = perTick > ft.piloting().maxSpeed() * flightSpeed * ft.energy().boostOver();
            long cost = ft.energy().perSecond() + (boosting ? ft.energy().boostPerSecond() : 0);
            // runs dry: it burns what is left and flies on, slowly (PilotStatus.empty on the pilot's client)
            if (!com.porcupinestudios.tardisrb.progression.Overrides.creative(Optional.of(player))) {                       // creative players fly free
                FlightEnergy.burn(t, cost, true);
            }
            FlightEnergy.second(t);
        }
        PacketDistributor.sendToPlayer(player, new PilotNet.Status(Health.get(t), Health.max(t), t.charge(),
                Unlocks.chargeCap(t), flightSpeed, 1 + Unlocks.stat(t, "vortex_speed"),
                player.getVehicle() instanceof PilotCamera));
    }

    /**
     * The pilot's set-down key (Aaron 2026-11-19): flying, the box turns into a block where it is and the pilot stays
     * on as a camera over it (they can look, not move); as the camera, it comes loose again and they fly on.
     */
    public static void settle(ServerPlayer player) {
        if (!isPilot(player)) {
            return;
        }
        Optional<TardisRecord> found = tardisOf(player);
        if (found.isEmpty()) {
            return;
        }
        TardisRecord t = found.get();
        MinecraftServer server = player.server;
        Entity seat = player.getVehicle();
        if (seat instanceof TardisBody) {
            HOLD.add(player.getUUID());
            Component said = FreeFlight.phase(server, t, Optional.of(player));
            if (FreeFlight.isLoose(t) || t.location().isEmpty()) {
                HOLD.remove(player.getUUID());
                player.displayClientMessage(said, true);
                return;
            }
            ServerLevel level = server.getLevel(t.location().get().dimension());
            PilotCamera camera = level == null ? null : TardisEntities.PILOT_CAMERA.get().create(level);
            if (camera == null) {
                HOLD.remove(player.getUUID());
                RETURNING.add(player.getUUID());
                return;
            }
            Vec3 at = Vec3.atBottomCenterOf(t.location().get().pos())
                    .add(0, TardisContent.tuning().flight().energy().cameraHeight(), 0);
            camera.moveTo(at.x, at.y, at.z, player.getYRot(), 0);
            level.addFreshEntity(camera);
            move(player, level, at);
            PENDING.put(player.getUUID(), camera.getUUID());
            WAIT.put(player.getUUID(), MOUNT_WAIT);
            player.displayClientMessage(Component.translatableWithFallback("tardis_rb.pilot.camera",
                    "Set down: watching from the box (set-down key to fly again, Shift to stop)"), true);
        } else if (seat instanceof PilotCamera camera) {
            HOLD.add(player.getUUID());
            Component said = FreeFlight.phase(server, t, Optional.of(player));
            Optional<TardisBody> body = FreeFlight.body(server, t);
            if (body.isEmpty()) {
                HOLD.remove(player.getUUID());
                player.displayClientMessage(said, true);
                return;
            }
            player.stopRiding();
            camera.discard();
            move(player, (ServerLevel) body.get().level(), body.get().position().add(0, 2.2, 0));
            PENDING.put(player.getUUID(), body.get().getUUID());
            WAIT.put(player.getUUID(), MOUNT_WAIT);
            player.displayClientMessage(said, true);
        }
    }
}
