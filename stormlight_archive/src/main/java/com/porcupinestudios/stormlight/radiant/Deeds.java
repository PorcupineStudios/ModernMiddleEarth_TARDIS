package com.porcupinestudios.stormlight.radiant;

import com.mojang.serialization.Codec;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.radiant.RadiantData.Harm;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Watches what players do to and for others, and names it: the deeds Ideals, lapses, amends and spren peoples ask
 * about. A deed counts once per person since the last Ideal, so none can be ground out on the same villager. Names:
 * <ul>
 * <li><b>good</b>: {@code succoured_dying}, {@code defended_helpless}, {@code clean_defence} (nothing and nobody else
 * hurt), {@code protected_enemy}, {@code carried_on} (helped again after losing someone), {@code walked_away} (left a
 * losing fight and recovered), {@code held_back} (spared a beaten foe), {@code repaired_harm}, {@code let_go}
 * (breathed out Stormlight while losing), {@code tended_forgotten} (fed someone alone), {@code listened},
 * {@code shared_last_food}, {@code heard_testimony} (listened to a victim), {@code shared_truth} (then told another),
 * {@code faced_victim} (listened to one they had hurt), {@code stayed_with_dying};</li>
 * <li><b>neither</b>: {@code lost_someone} (tried and failed);</li>
 * <li><b>wrong</b>: {@code stood_by}, {@code harmed_helpless}, {@code killed_helpless}, {@code killed_charge},
 * {@code struck_surrendered}.</li>
 * </ul>
 * Who counts as helpless or can surrender: entity tags {@code #stormlight_archive:helpless}, {@code :can_surrender}.
 * Numbers: {@code radiant/settings.json}, {@code deeds}.
 */
public final class Deeds {
    public static final TagKey<EntityType<?>> HELPLESS =
            TagKey.create(Registries.ENTITY_TYPE, StormlightArchive.id("helpless"));
    public static final TagKey<EntityType<?>> CAN_SURRENDER =
            TagKey.create(Registries.ENTITY_TYPE, StormlightArchive.id("can_surrender"));

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(
            net.neoforged.neoforge.registries.NeoForgeRegistries.ATTACHMENT_TYPES, StormlightArchive.MOD_ID);
    /** The players a creature has hurt: protecting it now is protecting an enemy. */
    private static final Supplier<AttachmentType<List<UUID>>> WRONGED = ATTACHMENTS.register("wronged",
            () -> AttachmentType.<List<UUID>>builder(() -> List.of()).serialize(UUIDUtil.STRING_CODEC.listOf()).build());
    /** The players who have hurt a helpless person. */
    private static final Supplier<AttachmentType<List<UUID>>> HURT_BY = ATTACHMENTS.register("hurt_by",
            () -> AttachmentType.<List<UUID>>builder(() -> List.of()).serialize(UUIDUtil.STRING_CODEC.listOf()).build());
    /** The game time a person was last hurt by anyone: they have something to tell. */
    private static final Supplier<AttachmentType<Long>> HURT_AT = ATTACHMENTS.register("hurt_at",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).build());
    private static final Supplier<AttachmentType<Boolean>> SURRENDERED = ATTACHMENTS.register("surrendered",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    /** The game time a person past saving dies, or 0. */
    static final Supplier<AttachmentType<Long>> DOOMED = ATTACHMENTS.register("doomed",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).build());

    /** How long a victim remembers, and a listener may pass it on: a day. */
    private static final int DAY = 24000;

    /** What one player did while someone was in danger. */
    private static final class Part {
        boolean fought;
        boolean careless;
        int near;
    }

    private static final class Threat {
        final ServerLevel level;
        final Set<UUID> attackers = new HashSet<>();
        final Map<UUID, Part> parts = new HashMap<>();
        /** When anyone last struck the victim or was after them. */
        long lastDanger;

        Threat(ServerLevel level) {
            this.level = level;
        }

        Part part(ServerPlayer p) {
            return parts.computeIfAbsent(p.getUUID(), k -> new Part());
        }
    }

    private record Pair(UUID player, UUID other) {}

    private static final class Listening {
        final LivingEntity to;
        final long since;

        Listening(LivingEntity to, long since) {
            this.to = to;
            this.since = since;
        }
    }

    private static final class Losing {
        final Map<UUID, Vec3> foes = new HashMap<>();
        boolean away;
    }

    private static final Map<UUID, Threat> THREATS = new HashMap<>();
    private static final Map<Pair, Integer> FED = new HashMap<>();
    /** Those who were dying when a player first fed them. */
    private static final Set<Pair> DYING = new HashSet<>();
    private static final Map<Pair, Long> MERCY = new HashMap<>();
    private static final Map<Pair, Integer> VIGIL = new HashMap<>();
    private static final Map<UUID, Listening> LISTENING = new HashMap<>();
    private static final Map<UUID, Losing> LOSING = new HashMap<>();

    private Deeds() {}

    static void register(net.neoforged.bus.api.IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(Deeds::onDamage);
        bus.addListener(EventPriority.LOWEST, Deeds::onDeath);
        bus.addListener(Deeds::onHeal);
        bus.addListener(Deeds::onTarget);
        bus.addListener(Deeds::onInteract);
        bus.addListener(EventPriority.LOWEST, (BlockEvent.BreakEvent e) -> {
            if (!e.isCanceled() && e.getPlayer() instanceof ServerPlayer p) {
                destroyed(p, e.getPos(), e.getState());
            }
        });
        bus.addListener(EventPriority.LOWEST, Deeds::onPlace);
        bus.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) {
                second(e.getServer());
            }
        });
        bus.addListener((ServerStoppedEvent e) -> {
            THREATS.clear();
            FED.clear();
            DYING.clear();
            MERCY.clear();
            VIGIL.clear();
            LISTENING.clear();
            LOSING.clear();
        });
    }

    /** A deed done for (or to) someone: counted once for them since the last Ideal. */
    public static void done(ServerPlayer player, String deed, UUID subject) {
        done(player, deed, subject, null);
    }

    static void done(ServerPlayer player, String deed, UUID subject, @Nullable ResourceLocation onlyPeople) {
        boolean wasReady = Bond.ready(player);
        if (Radiant.data(player).note(deed, subject)) {
            Standing.onDeed(player, deed, onlyPeople);
            Bond.onDeed(player, deed, wasReady);
        }
    }

    static boolean helpless(Entity e) {
        return e.getType().is(HELPLESS);
    }

    /** An attachment's value or its default, without leaving the default behind on every creature asked about. */
    static <T> T read(Entity e, Supplier<AttachmentType<T>> type, T fallback) {
        return e.hasData(type) ? e.getData(type) : fallback;
    }

    private static RadiantSettings.Deed numbers() {
        return RadiantDefs.settings().deed();
    }

    private static float share(LivingEntity e) {
        return e.getHealth() / e.getMaxHealth();
    }

    private static boolean plays(ServerPlayer p) {
        return !p.isCreative() && !p.isSpectator();
    }

    private static List<UUID> with(List<UUID> list, UUID id) {
        if (list.contains(id)) {
            return list;
        }
        List<UUID> out = new ArrayList<>(list);
        out.add(id);
        return List.copyOf(out);
    }

    // ---- blows

    private static void onDamage(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level) || event.getNewDamage() <= 0
                || !(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == victim) {
            return;
        }
        long now = level.getGameTime();
        if (attacker instanceof ServerPlayer player) {
            playerStruck(player, victim, now);
            return;
        }
        if (victim instanceof ServerPlayer player) {
            attacker.setData(WRONGED, with(read(attacker, WRONGED, List.<UUID>of()), player.getUUID()));
            if (share(player) <= numbers().losing() && player.isAlive()) {
                LOSING.computeIfAbsent(player.getUUID(), k -> new Losing()).foes.put(attacker.getUUID(), attacker.position());
            }
            return;
        }
        if (helpless(victim)) {
            victim.setData(HURT_AT, now);
        }
        if (attacker instanceof Mob && (helpless(victim) || !read(victim, WRONGED, List.<UUID>of()).isEmpty())) {
            threaten(level, attacker, victim);
        }
    }

    private static void threaten(ServerLevel level, LivingEntity attacker, LivingEntity victim) {
        Threat t = THREATS.computeIfAbsent(victim.getUUID(), k -> new Threat(level));
        t.attackers.add(attacker.getUUID());
        t.lastDanger = level.getGameTime();
    }

    private static void playerStruck(ServerPlayer player, LivingEntity victim, long now) {
        for (Threat t : THREATS.values()) {
            if (t.attackers.contains(victim.getUUID())) {
                t.part(player).fought = true;
            } else if (!(victim instanceof Enemy) && t.level == victim.level()) {
                t.part(player).careless = true;
            }
        }
        if (!plays(player)) {
            return;
        }
        if (helpless(victim)) {
            victim.setData(HURT_AT, now);
            victim.setData(HURT_BY, with(read(victim, HURT_BY, List.<UUID>of()), player.getUUID()));
            done(player, "harmed_helpless", victim.getUUID());
            return;
        }
        Pair pair = new Pair(player.getUUID(), victim.getUUID());
        if (read(victim, SURRENDERED, false)) {
            MERCY.remove(pair);
            done(player, "struck_surrendered", victim.getUUID());
        } else if (victim instanceof Enemy && victim.isAlive() && share(victim) <= numbers().beaten()) {
            MERCY.put(pair, now + numbers().mercyTicks());
            if (victim instanceof Mob mob && mob.getType().is(CAN_SURRENDER)
                    && player.getRandom().nextFloat() < numbers().surrender()) {
                surrender(mob, player);
            }
        }
    }

    /** A beaten foe gives up: it won't fight again, and striking it is a wrong. */
    static void surrender(Mob mob, ServerPlayer to) {
        mob.setData(SURRENDERED, true);
        mob.setTarget(null);
        mob.setPersistenceRequired();
        to.displayClientMessage(Component.translatable("radiant.stormlight_archive.surrendered", mob.getDisplayName()), true);
    }

    private static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() != null && read(event.getEntity(), SURRENDERED, false)) {
            event.setCanceled(true);
        } else if (event.getNewAboutToBeSetTarget() instanceof LivingEntity victim && helpless(victim)
                && event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel level) {
            threaten(level, mob, victim); // stopping it before its first blow is a defence too
        }
    }

    private static void onHeal(LivingHealEvent event) {
        if (read(event.getEntity(), DOOMED, 0L) > 0) {
            event.setCanceled(true);
        }
    }

    // ---- deaths

    private static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (event.isCanceled() || !(dead.level() instanceof ServerLevel level)) {
            return;
        }
        LOSING.values().forEach(l -> l.foes.remove(dead.getUUID())); // a foe killed wasn't walked away from
        LOSING.remove(dead.getUUID());
        MERCY.keySet().removeIf(p -> p.other().equals(dead.getUUID()));
        Threat threat = THREATS.remove(dead.getUUID());
        String who = dead.getDisplayName().getString();
        ServerPlayer killer = event.getSource().getEntity() instanceof ServerPlayer p ? p : null;
        if (killer != null && plays(killer) && helpless(dead)) {
            RadiantData d = Radiant.data(killer);
            d.fail("killed", who, level.getGameTime());
            done(killer, d.charges.contains(dead.getUUID()) ? "killed_charge" : "killed_helpless", dead.getUUID());
        }
        boolean person = helpless(dead);
        for (ServerPlayer p : List.copyOf(level.players())) {
            Pair pair = new Pair(p.getUUID(), dead.getUUID());
            Integer fed = FED.remove(pair);
            DYING.remove(pair);
            Integer vigil = VIGIL.remove(pair);
            if (p == killer || !p.isAlive() || !plays(p)) {
                continue;
            }
            Part part = threat == null ? null : threat.parts.get(p.getUUID());
            if (fed != null || part != null && part.fought) {
                Radiant.data(p).fail("lost", who, level.getGameTime());
                done(p, "lost_someone", dead.getUUID());
            } else if (person && part != null && part.near >= numbers().standByTicks()
                    && p.distanceTo(dead) <= numbers().standBy()) {
                Radiant.data(p).fail("stood_by", who, level.getGameTime());
                done(p, "stood_by", dead.getUUID());
            }
            if (vigil != null && vigil >= numbers().listenTicks()) {
                done(p, "stayed_with_dying", dead.getUUID());
            }
        }
    }

    // ---- once a second

    private static void second(MinecraftServer server) {
        var n = numbers();
        for (Iterator<Map.Entry<UUID, Threat>> it = THREATS.entrySet().iterator(); it.hasNext();) {
            var e = it.next();
            Threat t = e.getValue();
            if (!(t.level.getEntity(e.getKey()) instanceof LivingEntity victim) || !victim.isAlive()) {
                it.remove();
                continue;
            }
            for (ServerPlayer p : t.level.players()) {
                if (p.isAlive() && p.distanceTo(victim) <= n.standBy()) {
                    t.part(p).near += 20;
                }
            }
            t.attackers.removeIf(id -> !(t.level.getEntity(id) instanceof LivingEntity a) || !a.isAlive()
                    || read(a, SURRENDERED, false) || a.distanceTo(victim) > n.near() * 2);
            if (t.attackers.stream().anyMatch(id -> t.level.getEntity(id) instanceof Mob m && m.getTarget() == victim)) {
                t.lastDanger = t.level.getGameTime();
            }
            if (t.attackers.isEmpty() || t.level.getGameTime() - t.lastDanger > n.safeTicks()) {
                it.remove();
                for (var part : t.parts.entrySet()) {
                    ServerPlayer p = server.getPlayerList().getPlayer(part.getKey());
                    if (p != null && p.isAlive() && plays(p) && part.getValue().fought) {
                        defended(p, victim, !part.getValue().careless);
                    }
                }
            }
        }
        MERCY.entrySet().removeIf(e -> {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey().player());
            if (p == null) {
                return true;
            }
            if (p.serverLevel().getGameTime() < e.getValue()) {
                return false;
            }
            if (p.serverLevel().getEntity(e.getKey().other()) instanceof LivingEntity foe && foe.isAlive()) {
                done(p, "held_back", foe.getUUID());
            }
            return true;
        });
        for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
            listen(p, n);
            walkAway(p, n);
            vigil(p);
        }
    }

    /** Someone a player fought for is safe. */
    static void defended(ServerPlayer p, LivingEntity victim, boolean clean) {
        UUID id = victim.getUUID();
        if (read(victim, WRONGED, List.<UUID>of()).contains(p.getUUID())) {
            done(p, "protected_enemy", id);
        }
        if (helpless(victim)) {
            Radiant.data(p).addCharge(id);
            done(p, "defended_helpless", id);
            if (clean) {
                done(p, "clean_defence", id);
            }
        }
        helped(p, id);
    }

    /** Any help given after losing someone is carrying on. */
    private static void helped(ServerPlayer p, UUID id) {
        if (Radiant.data(p).count("lost_someone", false) > 0) {
            done(p, "carried_on", id);
        }
    }

    private static void walkAway(ServerPlayer p, RadiantSettings.Deed n) {
        Losing l = LOSING.get(p.getUUID());
        if (l == null) {
            return;
        }
        if (l.foes.isEmpty() || !p.isAlive() || !plays(p)) {
            LOSING.remove(p.getUUID());
            return;
        }
        if (!l.away) {
            l.foes.replaceAll((id, was) -> p.serverLevel().getEntity(id) instanceof Entity foe ? foe.position() : was);
            l.away = l.foes.values().stream().allMatch(at -> at.distanceTo(p.position()) > n.walkAway());
        } else if (share(p) >= 0.9f) {
            LOSING.remove(p.getUUID());
            done(p, "walked_away", l.foes.keySet().iterator().next());
        }
    }

    /** Whether a player is in a fight they are losing. */
    static boolean losing(ServerPlayer p) {
        Losing l = LOSING.get(p.getUUID());
        return l != null && !l.away && !l.foes.isEmpty() && share(p) < 0.5f;
    }

    /** Sitting with someone who can't be saved; and their end, when its time comes. */
    private static void vigil(ServerPlayer p) {
        for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(48),
                x -> x.isAlive() && read(x, DOOMED, 0L) > 0)) {
            if (e.distanceTo(p) <= 6) {
                VIGIL.merge(new Pair(p.getUUID(), e.getUUID()), 20, Integer::sum);
            }
            if (p.serverLevel().getGameTime() >= read(e, DOOMED, 0L)) {
                e.hurt(e.damageSources().genericKill(), Float.MAX_VALUE);
            }
        }
    }

    // ---- food and talk

    private static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || !(event.getTarget() instanceof LivingEntity person) || !helpless(person) || !person.isAlive()) {
            return;
        }
        ItemStack held = player.getMainHandItem();
        FoodProperties food = held.getFoodProperties(player);
        boolean taken = food != null && food.nutrition() > 0 ? feed(player, person, held, food.nutrition())
                : held.isEmpty() && player.isShiftKeyDown() && startListening(player, person);
        if (taken) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /** Food given up to someone dying, or (sneaking) to someone with nobody else near; whether they took it. */
    static boolean feed(ServerPlayer player, LivingEntity person, ItemStack food, int nutrition) {
        var n = numbers();
        Pair pair = new Pair(player.getUUID(), person.getUUID());
        boolean dying = share(person) <= n.dying();
        boolean alone = person.level().getEntitiesOfClass(LivingEntity.class, person.getBoundingBox().inflate(n.near()),
                x -> x != person && helpless(x)).isEmpty();
        if (!dying && !FED.containsKey(pair) && !(alone && player.isShiftKeyDown())) {
            return false;
        }
        if (dying) {
            DYING.add(pair);
        }
        boolean last = player.getFoodData().needsFood() && player.getInventory().items.stream()
                .filter(s -> s.getFoodProperties(player) != null).mapToInt(ItemStack::getCount).sum() == 1;
        food.consume(1, player);
        person.heal(nutrition);
        person.swing(InteractionHand.MAIN_HAND);
        ((ServerLevel) person.level()).sendParticles(ParticleTypes.HEART, person.getX(), person.getEyeY() + 0.3,
                person.getZ(), 3, 0.3, 0.2, 0.3, 0);
        int given = FED.merge(pair, nutrition, Integer::sum);
        if (last) {
            done(player, "shared_last_food", person.getUUID());
        }
        if (given >= n.food() && share(person) >= n.saved() && read(person, DOOMED, 0L) == 0) {
            FED.remove(pair);
            Radiant.data(player).addCharge(person.getUUID());
            if (DYING.remove(pair)) { // whoever is dying needs saving, alone or not
                done(player, "succoured_dying", person.getUUID());
            } else if (alone) {
                done(player, "tended_forgotten", person.getUUID());
            }
            helped(player, person.getUUID());
        }
        return true;
    }

    static boolean startListening(ServerPlayer player, LivingEntity person) {
        LISTENING.put(player.getUUID(), new Listening(person, player.serverLevel().getGameTime()));
        player.displayClientMessage(Component.translatable("radiant.stormlight_archive.listening", person.getDisplayName()), true);
        return true;
    }

    private static void listen(ServerPlayer p, RadiantSettings.Deed n) {
        Listening l = LISTENING.get(p.getUUID());
        if (l == null) {
            return;
        }
        if (!p.isAlive() || !l.to.isAlive() || l.to.level() != p.level() || p.distanceTo(l.to) > 5) {
            LISTENING.remove(p.getUUID());
            return;
        }
        if (l.to instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.getLookControl().setLookAt(p);
        }
        if (p.serverLevel().getGameTime() - l.since < n.listenTicks()) {
            return;
        }
        LISTENING.remove(p.getUUID());
        heard(p, l.to);
    }

    /** A person heard to the end: what it counts as depends on what was done to them, and by whom. */
    static void heard(ServerPlayer p, LivingEntity person) {
        long now = p.serverLevel().getGameTime();
        RadiantData d = Radiant.data(p);
        UUID id = person.getUUID();
        long hurt = read(person, HURT_AT, 0L);
        p.displayClientMessage(Component.translatable("radiant.stormlight_archive.heard", person.getDisplayName()), true);
        done(p, "listened", id);
        if (read(person, HURT_BY, List.<UUID>of()).contains(p.getUUID())) {
            done(p, "faced_victim", id);
        } else if (hurt > 0 && now - hurt < DAY) {
            d.testimony = now;
            done(p, "heard_testimony", id);
        } else if (d.testimony > 0 && now - d.testimony < DAY) {
            d.testimony = 0;
            done(p, "shared_truth", id);
        }
    }

    // ---- blocks

    static void destroyed(ServerPlayer player, BlockPos pos, BlockState state) {
        if (!plays(player) || state.isAir()) {
            return;
        }
        Level level = player.level();
        for (Threat t : THREATS.values()) {
            if (t.level == level) {
                t.part(player).careless = true;
            }
        }
        if (!level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(numbers().homes()),
                Deeds::helpless).isEmpty()) {
            Radiant.data(player).addHarm(Harm.of(level, pos, state.getBlock()));
        }
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !plays(player)) {
            return;
        }
        putBack(player, event.getPos(), event.getPlacedBlock());
    }

    /** A block set back where the player destroyed the same: enough of them repair the harm. */
    static void putBack(ServerPlayer player, BlockPos pos, BlockState state) {
        RadiantData d = Radiant.data(player);
        if (d.harm.remove(Harm.of(player.level(), pos, state.getBlock()))
                && d.total.merge("blocks_put_back", 1, Integer::sum) % numbers().harmBlocks() == 0) {
            done(player, "repaired_harm", UUID.randomUUID());
        }
    }
}
