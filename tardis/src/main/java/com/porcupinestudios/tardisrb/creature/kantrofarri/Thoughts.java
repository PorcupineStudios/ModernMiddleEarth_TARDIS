package com.porcupinestudios.tardisrb.creature.kantrofarri;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * How much each player has dream crabs on their mind, 0 to 1. The crabs are blind and deaf: this picture of themselves
 * in somebody's head is the only thing they sense. Seeing one (anything in {@code #tardis_rb:thought_of}), carrying one
 * and hearing them named raise it; time lets it fade, and busy hands let it fade faster. Kept in memory only.
 */
public final class Thoughts {
    private static final TagKey<EntityType<?>> THOUGHT_OF = TagKey.create(Registries.ENTITY_TYPE,
            TardisRB.id("thought_of"));
    private static final int EVERY = 4;

    private static final Map<UUID, Double> LEVEL = new HashMap<>();
    private static final Map<UUID, Integer> BUSY_UNTIL = new HashMap<>();

    private Thoughts() {}

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % EVERY == 0) {
                e.getServer().getPlayerList().getPlayers().forEach(Thoughts::tick);
            }
        });
        bus.addListener((ServerChatEvent e) -> heard(e.getPlayer(), e.getRawText()));
        bus.addListener((BlockEvent.BreakEvent e) -> busy(e.getPlayer()));
        bus.addListener((AttackEntityEvent e) -> busy(e.getEntity()));
        bus.addListener((PlayerEvent.ItemCraftedEvent e) -> busy(e.getEntity()));
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            LEVEL.remove(e.getEntity().getUUID());
            BUSY_UNTIL.remove(e.getEntity().getUUID());
        });
        bus.addListener((ServerStoppedEvent e) -> {
            LEVEL.clear();
            BUSY_UNTIL.clear();
        });
    }

    public static double of(Entity player) {
        return LEVEL.getOrDefault(player.getUUID(), 0D);
    }

    /** Whether a crab can use this player at all. */
    public static boolean open(ServerPlayer p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator();
    }

    public static void add(ServerPlayer p, double amount) {
        if (amount > 0 && p.getItemBySlot(EquipmentSlot.HEAD).is(Kantrofarri.HIDES_THOUGHTS)) {
            amount *= KantrofarriTuning.get().mind().hidden();
        }
        double now = Math.clamp(of(p) + amount, 0, 1);
        if (now <= 0) {
            LEVEL.remove(p.getUUID());
        } else {
            LEVEL.put(p.getUUID(), now);
        }
    }

    /** Busy hands: the picture fades faster for a while. */
    public static void busy(Entity player) {
        if (player instanceof ServerPlayer p) {
            BUSY_UNTIL.put(p.getUUID(), p.server.getTickCount() + KantrofarriTuning.get().mind().busyTicks());
        }
    }

    /** Someone said something: a crab's name puts it in the head of everyone who heard. */
    public static void heard(ServerPlayer speaker, String text) {
        KantrofarriTuning.Mind mind = KantrofarriTuning.get().mind();
        String low = text.toLowerCase(Locale.ROOT);
        if (mind.words().stream().noneMatch(low::contains)) {
            return;
        }
        for (ServerPlayer p : speaker.serverLevel().players()) {
            if (p.distanceToSqr(speaker) <= mind.earshot() * mind.earshot()) {
                add(p, mind.named());
            }
        }
    }

    private static void tick(ServerPlayer p) {
        KantrofarriTuning.Mind mind = KantrofarriTuning.get().mind();
        double seconds = EVERY / 20.0;
        double seen = seeing(p, mind.range());
        double gain = seen * mind.stare() * seconds;
        if (p.getInventory().hasAnyMatching(s -> s.is(Kantrofarri.JAR.get())
                && s.has(net.minecraft.core.component.DataComponents.ENTITY_DATA))) {
            gain += mind.carried() * seconds;
        }
        if (gain > 0) {
            add(p, gain);
        }
        if (seen <= 0 && of(p) > 0) {
            boolean busy = BUSY_UNTIL.getOrDefault(p.getUUID(), 0) > p.server.getTickCount();
            add(p, -(busy ? mind.busyFade() : mind.fade()) * seconds);
        }
    }

    /** How squarely a player is looking at something that puts crabs in their mind: 0 not at all, 1 up close. */
    private static double seeing(ServerPlayer p, double range) {
        if (p.isSleeping() || p.isSpectator() || p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)) {
            return 0;
        }
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getViewVector(1);
        double best = 0;
        for (Entity e : p.level().getEntities(p, p.getBoundingBox().inflate(range), x -> x.getType().is(THOUGHT_OF))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            // looking at it: within about 14 degrees far off, wider when it is close enough to fill the view
            double cone = d < 1.5 ? 0.6 : 0.97 - 0.1 / d;
            if (d <= range && (d < 0.4 || to.scale(1 / d).dot(look) >= cone) && p.hasLineOfSight(e)) {
                best = Math.max(best, 1 - 0.7 * d / range);
            }
        }
        return best;
    }
}
