package com.porcupinestudios.lotrport.npc.chase;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.boss.BossFight;
import com.porcupinestudios.lotrport.npc.boss.BossFightEvent;
import com.porcupinestudios.lotrport.npc.boss.BossFights;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Chases out of goblin towns (Aaron 2026-12-02: "while you try to escape the goblin towns the goblins chase you like
 * in the chase scene"; plan {@code docs/plans/goblin-town-chase.md}). The hooks: {@link #start(ServerPlayer, String)}
 * from where a player stands, {@link #start(ServerLevel, ChaseDef, ChaseArea, Collection, String)} for any area,
 * {@link #stop}, {@link ChaseEvent} and {@code /lotr_chase}. By themselves they start when a boss named in {@code
 * after_boss} dies (the Great Goblin: his court's goblins come for whoever killed him) and when the alarm goes up
 * ({@code alarm_kills} goblins killed in the town). Data: {@code data/<ns>/chases/<name>.json} ({@link ChaseDef}).
 */
public final class Chases {
    private static final CodecJsonLoader<ChaseDef> LOADER = new CodecJsonLoader<>("chases", ChaseDef.CODEC);
    private static final List<Chase> CHASES = new ArrayList<>();
    /** Kills that count towards the alarm, per player, per chase. */
    private static final Map<UUID, Map<ResourceLocation, ArrayDeque<Long>>> KILLS = new HashMap<>();
    /** Until when a player can't set off another chase by themselves. */
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();
    private static final List<BossStart> AFTER_BOSS = new ArrayList<>();

    private record BossStart(long at, ServerLevel level, ResourceLocation def, BlockPos pos, Set<UUID> players) {}

    private Chases() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(LOADER));
        NeoForge.EVENT_BUS.addListener(Chases::onTick);
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            stopAll();
            BridgeCuts.clearPending();
            AFTER_BOSS.clear();
            KILLS.clear();
            COOLDOWN.clear();
        });
        BridgeCuts.register();
        // hunters drop nothing (no farm), take no fall damage (they leap down levels), and don't outlive their chase
        NeoForge.EVENT_BUS.addListener((LivingDropsEvent event) -> {
            if (event.getEntity().getTags().contains(Chase.TAG)) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingExperienceDropEvent event) -> {
            if (event.getEntity().getTags().contains(Chase.TAG)) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingFallEvent event) -> {
            if (event.getEntity().getTags().contains(Chase.TAG)) {
                event.setDistance(0);
            }
        });
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            Entity e = event.getEntity();
            if (!event.getLevel().isClientSide() && event.loadedFromDisk() && e.getTags().contains(Chase.TAG)
                    && CHASES.stream().noneMatch(c -> c.owns(e.getUUID()))) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(Chases::onDeath);
        NeoForge.EVENT_BUS.addListener((BossFightEvent.End event) -> {
            if (event.outcome() == BossFight.Outcome.KILLED) {
                afterBoss(event.fight());
            }
        });
    }

    /** The chases in the data by id. */
    public static Map<ResourceLocation, ChaseDef> defs() {
        return LOADER.entries();
    }

    /** Every running chase. */
    public static List<Chase> all() {
        return List.copyOf(CHASES);
    }

    /** The chase a player is running in, if any. */
    public static Optional<Chase> of(Player p) {
        return CHASES.stream().filter(c -> c.isRunning(p)).findFirst();
    }

    /** The chase running in an area, if any. */
    public static Optional<Chase> in(ChaseArea area) {
        return CHASES.stream().filter(c -> c.area().key().equals(area.key())).findFirst();
    }

    /**
     * Starts the chase for where a player stands (the first chase in the data whose town holds them), with the
     * players in the town near them. Empty if they are in no chase's town, or a listener cancelled it. If one runs
     * there already, they join it.
     */
    public static Optional<Chase> start(ServerPlayer player, String reason) {
        ServerLevel level = player.serverLevel();
        for (ChaseDef def : LOADER.entries().values()) {
            Optional<ChaseArea> area = ChaseArea.of(level, def, player.blockPosition());
            if (area.isPresent()) {
                return start(level, def, area.get(), near(level, def, area.get(), player.position()), reason);
            }
        }
        return Optional.empty();
    }

    /** The players in a chase's zones within its {@code join_radius} of a place. */
    public static List<ServerPlayer> near(ServerLevel level, ChaseDef def, ChaseArea area, Vec3 at) {
        double r = def.start().joinRadius();
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            String z = area.zoneAt(p.blockPosition());
            if (Chase.eligible(p) && p.position().distanceToSqr(at) < r * r && z != null
                    && (def.zones().isEmpty() || def.zones().contains(z))) {
                out.add(p);
            }
        }
        return out;
    }

    /**
     * Starts a chase in an area for these players (scripts, tests, other triggers). Players already running in
     * another chase are left out; if one runs in this area already, the rest join it and it is returned. Empty if
     * nobody is left, or a {@link ChaseEvent.Start} listener cancelled it.
     */
    public static Optional<Chase> start(ServerLevel level, ChaseDef def, ChaseArea area,
            Collection<ServerPlayer> players, String reason) {
        List<ServerPlayer> who = players.stream().filter(Chase::eligible).filter(p -> of(p).isEmpty()).toList();
        Optional<Chase> running = in(area);
        if (running.isPresent()) {
            who.forEach(running.get()::join);
            return running;
        }
        if (who.isEmpty()) {
            return Optional.empty();
        }
        Chase chase = new Chase(def, level, area, reason);
        if (NeoForge.EVENT_BUS.post(new ChaseEvent.Start(chase, reason)).isCanceled()) {
            return Optional.empty();
        }
        CHASES.add(chase);
        chase.begin(who);
        LotrPort.LOG.info("[chase] {} started ({}), {} runner(s)", area.key(), reason, who.size());
        return Optional.of(chase);
    }

    /** Ends a chase now; false if it had ended. */
    public static boolean stop(Chase chase, Chase.Outcome outcome) {
        if (!CHASES.contains(chase)) {
            return false;
        }
        end(chase, outcome);
        return true;
    }

    static void end(Chase chase, Chase.Outcome outcome) {
        if (!CHASES.remove(chase)) {
            return;
        }
        chase.finish(outcome);
        long until = chase.level().getGameTime() + chase.def().start().cooldown();
        chase.runners().keySet().forEach(id -> COOLDOWN.put(id, until));
        NeoForge.EVENT_BUS.post(new ChaseEvent.End(chase, outcome));
        LotrPort.LOG.info("[chase] {} ended: {} after {} wave(s)", chase.area().key(), outcome, chase.waves());
    }

    private static void stopAll() {
        for (Chase c : new ArrayList<>(CHASES)) {
            end(c, Chase.Outcome.STOPPED);
        }
    }

    private static void onTick(ServerTickEvent.Post event) {
        for (Chase c : new ArrayList<>(CHASES)) {
            try {
                c.tick();
            } catch (RuntimeException e) {
                LotrPort.LOG.error("[chase] tick failed; stopping it", e);
                end(c, Chase.Outcome.STOPPED);
            }
        }
        for (Iterator<BossStart> it = AFTER_BOSS.iterator(); it.hasNext(); ) {
            BossStart b = it.next();
            if (b.level.getGameTime() < b.at) {
                continue;
            }
            it.remove();
            ChaseDef def = LOADER.entries().get(b.def);
            Optional<ChaseArea> area = def == null ? Optional.empty() : ChaseArea.of(b.level, def, b.pos);
            if (area.isEmpty()) {
                continue;
            }
            List<ServerPlayer> who = new ArrayList<>();
            for (UUID id : b.players) {
                ServerPlayer p = b.level.getServer().getPlayerList().getPlayer(id);
                if (p != null && p.level() == b.level) {
                    who.add(p);
                }
            }
            who.addAll(near(b.level, def, area.get(), Vec3.atCenterOf(b.pos)).stream()
                    .filter(p -> !who.contains(p)).toList());
            start(b.level, def, area.get(), who, "after_boss");
        }
    }

    /** A boss named in a chase's {@code after_boss} died: his town comes for his killers. */
    private static void afterBoss(BossFight fight) {
        if (!(fight.boss().level() instanceof ServerLevel level)
                || level != LotrDimensions.middleEarth(level.getServer())) {
            return;
        }
        ResourceLocation type = fight.boss().typeId();
        LOADER.entries().forEach((id, def) -> {
            if (def.start().afterBoss().contains(type)) {
                AFTER_BOSS.add(new BossStart(level.getGameTime() + def.start().afterBossDelay(), level, id,
                        fight.boss().blockPosition(), Set.copyOf(fight.players())));
            }
        });
    }

    /** Killing the town's goblins raises the alarm. */
    private static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof LotrNpc victim) || !(victim.level() instanceof ServerLevel level)
                || victim.getTags().contains(Chase.TAG) || victim.getTags().contains(BossFight.HORDE_TAG)
                || !(event.getSource().getEntity() instanceof ServerPlayer killer) || of(killer).isPresent()
                || level != LotrDimensions.middleEarth(level.getServer())) {
            return;
        }
        long now = level.getGameTime();
        if (COOLDOWN.getOrDefault(killer.getUUID(), Long.MIN_VALUE) > now
                || BossFights.all().stream().anyMatch(f -> f.players().contains(killer.getUUID()))) {
            return;
        }
        alarmKill(level, killer, victim.typeId(), now, null);
    }

    /**
     * Counts a kill towards a chase's alarm and starts it when enough have died within its window. {@code area}:
     * the area to use (null: the delve where the killer stands). Returns the chase if this kill started one.
     */
    public static Optional<Chase> alarmKill(ServerLevel level, ServerPlayer killer, ResourceLocation victim, long now,
            ChaseArea area) {
        for (Map.Entry<ResourceLocation, ChaseDef> e : LOADER.entries().entrySet()) {
            ChaseDef def = e.getValue();
            ChaseDef.Start st = def.start();
            if (st.alarmKills() <= 0 || !st.alarmNpcs().contains(victim)) {
                continue;
            }
            ArrayDeque<Long> kills = KILLS.computeIfAbsent(killer.getUUID(), k -> new HashMap<>())
                    .computeIfAbsent(e.getKey(), k -> new ArrayDeque<>());
            kills.addLast(now);
            while (!kills.isEmpty() && now - kills.peekFirst() > st.alarmWindow()) {
                kills.pollFirst();
            }
            if (kills.size() < st.alarmKills()) {
                continue;
            }
            Optional<ChaseArea> where = area != null ? Optional.of(area)
                    : ChaseArea.of(level, def, killer.blockPosition());
            if (where.isEmpty()) {
                continue;
            }
            String z = where.get().zoneAt(killer.blockPosition());
            if (z == null || !def.zones().isEmpty() && !def.zones().contains(z)) {
                continue;
            }
            kills.clear();
            List<ServerPlayer> who = new ArrayList<>(near(level, def, where.get(), killer.position()));
            if (!who.contains(killer)) {
                who.add(killer);
            }
            Optional<Chase> c = start(level, def, where.get(), who, "alarm");
            if (c.isPresent()) {
                return c;
            }
        }
        return Optional.empty();
    }
}
