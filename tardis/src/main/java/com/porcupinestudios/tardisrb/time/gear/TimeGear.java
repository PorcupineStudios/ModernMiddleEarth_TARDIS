package com.porcupinestudios.tardisrb.time.gear;

import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.time.PastTuning;
import com.porcupinestudios.tardisrb.time.TimeTools;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The personal time gear: the Chrono-Glasses ({@link PastView}), the Time Watch ({@link WatchTravel}), the timeline
 * ({@link TimelineBuilder}, {@link TimeMarks}) and the time HUD's status (where in time a player is, the paradox of
 * their past). Numbers: {@link GearTuning}.
 */
public final class TimeGear {
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(
            Registries.ARMOR_MATERIAL, TardisRB.MOD_ID);
    /** The glasses' "armour": no protection to speak of; the look is {@code textures/models/armor/chrono_glasses}. */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> CHRONO = MATERIALS.register("chrono_glasses",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 1), 15, SoundEvents.ARMOR_EQUIP_GOLD,
                    () -> Ingredient.of(Items.GOLD_INGOT), List.of(new ArmorMaterial.Layer(TardisRB.id(
                            "chrono_glasses"))), 0, 0));

    /** Players last told they are in a past (they get one "present" status when they come home). */
    private static final Set<UUID> IN_PAST = new HashSet<>();
    /** The timeline each player last opened from (glasses or watch), for sending it again after an edit. */
    private static final Map<UUID, Integer> TIMELINE_FROM = new HashMap<>();

    private TimeGear() {}

    public static void register(IEventBus modBus) {
        MATERIALS.register(modBus);
        GearTuning.register();
        TimeTransit.register();
        TimeNet.register(modBus);
        TimeNet.controlHandler = TimeGear::control;
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            PastView.tick(e.getServer());
            if (e.getServer().getTickCount() % 20 == 0) {
                statuses(e.getServer());
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            PastView.forget(e.getEntity().getUUID());
            IN_PAST.remove(e.getEntity().getUUID());
            TIMELINE_FROM.remove(e.getEntity().getUUID());
        });
    }

    // ---------------------------------------------------------------- the HUD

    private static void statuses(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean past = TimeTravel.timeOf(p).isPresent();
            if (past) {
                IN_PAST.add(p.getUUID());
                PacketDistributor.sendToPlayer(p, status(p));
            } else if (IN_PAST.remove(p.getUUID())) {
                PacketDistributor.sendToPlayer(p, TimeNet.Status.PRESENT);
            }
        }
    }

    /** Where in time a player is, for their HUD. */
    public static TimeNet.Status status(ServerPlayer p) {
        long now = TimeTravel.now(p.server);
        long moment = TimeTravel.timeOf(p).orElse(now);
        PastTuning.Stages s = PastTuning.get().stages();
        boolean safe = TimeTools.crewTardis(p).filter(TimeTools::safe).isPresent();
        return new TimeNet.Status(TimeTravel.timeOf(p).isPresent(), moment, now,
                WorldClock.dayTimeAt(p.server, moment), WorldClock.dayTimeAt(p.server, now), WatchTravel.meter(p),
                (float) Paradox.settings().max(), new float[] {(float) s.unease(), (float) s.fraying(),
                        (float) s.unravelling(), (float) s.collapseComing()}, WatchTravel.stage(p), safe);
    }

    // ---------------------------------------------------------------- what the screens and keys ask

    private static void control(ServerPlayer p, TimeNet.Control c) {
        switch (c.action()) {
            case TimeNet.Control.TIMELINE -> timeline(p, (int) c.value());
            case TimeNet.Control.VIEW -> PastView.start(p, c.value());
            case TimeNet.Control.SLOWER -> PastView.speed(p, -1);
            case TimeNet.Control.FASTER -> PastView.speed(p, 1);
            case TimeNet.Control.PAUSE -> PastView.speed(p, 0);
            case TimeNet.Control.STOP -> PastView.stop(p, Component.translatableWithFallback(
                    "tardis_rb.glasses.stopped", "You look away from the past"));
            case TimeNet.Control.MARK_ADD -> {
                if (PastView.wearing(p) || WatchTravel.holding(p)) {
                    long now = TimeTravel.now(p.server);
                    if (!TimeMarks.get(p.server).add(Math.max(0, Math.min(now, c.value())), c.text(), p.getUUID(),
                            p.getGameProfile().getName(), p.level().dimension())) {
                        p.displayClientMessage(Component.translatableWithFallback("tardis_rb.timeline.marks_full",
                                "You have set as many markers as you may"), true);
                    }
                    timeline(p, TIMELINE_FROM.getOrDefault(p.getUUID(), TimeNet.Timeline.FROM_GLASSES));
                }
            }
            case TimeNet.Control.MARK_DELETE -> {
                TimeMarks.get(p.server).remove((int) c.value(), p.getUUID(), p.hasPermissions(2));
                timeline(p, TIMELINE_FROM.getOrDefault(p.getUUID(), TimeNet.Timeline.FROM_GLASSES));
            }
            case TimeNet.Control.WATCH -> {
                if (WatchTravel.holding(p)) {
                    WatchTravel.open(p, "");
                }
            }
            // on the way, the transition takes over the screen; only a refusal goes back to the watch's face
            case TimeNet.Control.JUMP -> {
                Component answer = WatchTravel.jump(p, c.value());
                if (!TimeTransit.travelling(p)) {
                    WatchTravel.open(p, answer.getString());
                }
            }
            case TimeNet.Control.HOME -> {
                Component answer = WatchTravel.home(p);
                if (!TimeTransit.travelling(p)) {
                    WatchTravel.open(p, answer.getString());
                }
            }
            default -> { }
        }
    }

    /** Sends a player the timeline, if what they opened it with lets them. */
    static void timeline(ServerPlayer p, int from) {
        boolean ok = from == TimeNet.Timeline.FROM_WATCH ? WatchTravel.holding(p) : PastView.wearing(p);
        if (!ok) {
            p.displayClientMessage(from == TimeNet.Timeline.FROM_WATCH
                    ? Component.translatableWithFallback("tardis_rb.watch.hold", "Hold the Time Watch")
                    : Component.translatableWithFallback("tardis_rb.glasses.wear",
                            "Wear the Chrono-Glasses to look into the past"), true);
            return;
        }
        TIMELINE_FROM.put(p.getUUID(), from);
        PacketDistributor.sendToPlayer(p, TimelineBuilder.build(p, from));
    }
}
