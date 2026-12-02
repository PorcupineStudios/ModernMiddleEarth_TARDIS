package com.porcupinestudios.lotrport.npc.boss;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.behaviour.ThroneBehaviour;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Boss fights: the hooks that start and stop them, and the running ones. Nothing starts a fight by itself yet (Aaron
 * 2026-12-02: how it starts isn't decided), so every way in calls {@link #start}: the {@code /lotr_boss} command now,
 * later a player stepping onto the court, a quest stage, a cutscene. Listen to {@link BossFightEvent} for the fight
 * starting (cancellable), changing phase and ending. Fights are data: {@code data/<ns>/boss_fights/<name>.json}
 * ({@link BossFightDef}), for the NPC type it names, which must list the {@code boss_fight} behaviour.
 */
public final class BossFights {
    private static final CodecJsonLoader<BossFightDef> LOADER = new CodecJsonLoader<>("boss_fights", BossFightDef.CODEC);
    /** Running fights by boss. */
    private static final Map<UUID, BossFight> FIGHTS = new LinkedHashMap<>();

    private BossFights() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(LOADER));
        NeoForge.EVENT_BUS.addListener(BossFights::onTick);
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> stopAll());
        // the horde drops nothing: they're the fight's scenery, not a farm
        NeoForge.EVENT_BUS.addListener((LivingDropsEvent event) -> {
            if (event.getEntity().getTags().contains(BossFight.HORDE_TAG)) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingExperienceDropEvent event) -> {
            if (event.getEntity().getTags().contains(BossFight.HORDE_TAG)) {
                event.setCanceled(true);
            }
        });
        // a horde goblin loading with no fight of its own (the server restarted mid-fight) goes
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            Entity e = event.getEntity();
            if (!event.getLevel().isClientSide() && event.loadedFromDisk() && e.getTags().contains(BossFight.HORDE_TAG)
                    && FIGHTS.values().stream().noneMatch(f -> f.ownsHorde(e.getUUID()))) {
                event.setCanceled(true);
            }
        });
    }

    /** The fights in the data by id. */
    public static Map<ResourceLocation, BossFightDef> defs() {
        return LOADER.entries();
    }

    /** The fight in the data for this NPC's type, if any. */
    public static Optional<BossFightDef> defFor(LotrNpc npc) {
        ResourceLocation type = npc.typeId();
        return LOADER.entries().values().stream().filter(d -> d.npc().equals(type)).findFirst();
    }

    /**
     * Starts the fight with this boss, from its data, centred on his throne if he has one (else where he stands).
     * Empty if he has no fight data or no {@code boss_fight} behaviour, is dead, is already fighting, or a
     * {@link BossFightEvent.Start} listener cancelled it. {@code reason} is passed on to the event ("command",
     * "quest:...", "trigger:...").
     */
    public static Optional<BossFight> start(LotrNpc boss, String reason) {
        Optional<BossFightDef> def = defFor(boss);
        if (def.isEmpty()) {
            return Optional.empty();
        }
        Vec3 centre = ThroneBehaviour.home(boss).map(ThroneBehaviour.Home::seat).orElse(boss.position());
        return start(boss, def.get(), centre, reason);
    }

    /** Starts a fight with this boss from the given data, centred at {@code centre} (scripts, tests). */
    public static Optional<BossFight> start(LotrNpc boss, BossFightDef def, Vec3 centre, String reason) {
        if (!(boss.level() instanceof ServerLevel) || !boss.isAlive() || FIGHTS.containsKey(boss.getUUID())
                || boss.behaviours().stream().noneMatch(BossFightBehaviour.class::isInstance)) {
            return Optional.empty();
        }
        BossFight fight = new BossFight(def, boss, centre, reason);
        if (NeoForge.EVENT_BUS.post(new BossFightEvent.Start(fight, reason)).isCanceled()) {
            return Optional.empty();
        }
        FIGHTS.put(boss.getUUID(), fight);
        fight.begin();
        LotrPort.LOG.info("[boss] {} fight started at {} ({}), {} climb points", boss.typeId(), centre, reason,
                fight.climbPoints());
        return Optional.of(fight);
    }

    /** Ends this boss's fight; false if he wasn't fighting. */
    public static boolean stop(LotrNpc boss, BossFight.Outcome outcome) {
        BossFight f = FIGHTS.get(boss.getUUID());
        if (f == null) {
            return false;
        }
        end(f, outcome);
        return true;
    }

    /** The fight this boss is in, if any. */
    public static Optional<BossFight> get(Entity boss) {
        return Optional.ofNullable(FIGHTS.get(boss.getUUID()));
    }

    /** Every running fight. */
    public static Collection<BossFight> all() {
        return List.copyOf(FIGHTS.values());
    }

    static void end(BossFight fight, BossFight.Outcome outcome) {
        if (FIGHTS.remove(fight.boss().getUUID()) == null) {
            return;
        }
        fight.finish(outcome);
        NeoForge.EVENT_BUS.post(new BossFightEvent.End(fight, outcome));
        LotrPort.LOG.info("[boss] {} fight ended: {}", fight.boss().typeId(), outcome);
    }

    private static void stopAll() {
        for (BossFight f : new ArrayList<>(FIGHTS.values())) {
            end(f, BossFight.Outcome.STOPPED);
        }
    }

    private static void onTick(ServerTickEvent.Post event) {
        for (BossFight f : new ArrayList<>(FIGHTS.values())) {
            LotrNpc boss = f.boss();
            if (boss.isRemoved() || !boss.isAlive()) { // unloaded, discarded, or died without the hook
                end(f, boss.isAlive() || boss.isRemoved() && boss.getRemovalReason() != Entity.RemovalReason.KILLED
                        ? BossFight.Outcome.STOPPED : BossFight.Outcome.KILLED);
                continue;
            }
            ServerLevel level = (ServerLevel) boss.level();
            if (!level.isPositionEntityTicking(boss.blockPosition())) {
                continue; // frozen with his chunk
            }
            try {
                f.tick();
            } catch (RuntimeException e) {
                LotrPort.LOG.error("[boss] fight tick failed; stopping it", e);
                end(f, BossFight.Outcome.STOPPED);
            }
        }
    }
}
