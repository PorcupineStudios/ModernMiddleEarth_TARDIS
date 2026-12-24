package com.porcupinestudios.stormlight.radiant;

import com.porcupinestudios.ringbearer.api.condition.ConditionContext;
import com.porcupinestudios.stormlight.entity.spren.SprenBonds;
import com.porcupinestudios.stormlight.radiant.RadiantDefs.Ideal;
import com.porcupinestudios.stormlight.radiant.RadiantDefs.Lapse;
import com.porcupinestudios.stormlight.radiant.RadiantDefs.Order;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * The bond's life: a spren drawn by deeds ({@link #onDeed}), accepted ({@link #accept}), Ideals sworn ({@link #swear}),
 * strained by lapses and mended by amends and a talk ({@link #speak}), or ended by betrayal ({@link #betray}).
 */
public final class Bond {
    private Bond() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> refreshOf(e));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> refreshOf(e));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> refreshOf(e));
        NeoForge.EVENT_BUS.addListener(Bond::onChat);
    }

    private static void refreshOf(PlayerEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            refresh(p);
        }
    }

    /** The highest Ideal whose gifts work, after lapses. */
    static int effective(RadiantData d) {
        return Math.max(0, d.sworn - (int) Math.floor(d.strain / RadiantDefs.settings().bonding().lapseStep()));
    }

    /** Works out what clients see from the saved bond, and sends it when it changed. */
    public static void refresh(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        Order order = RadiantDefs.order(d.order).orElse(null);
        int ideal = order == null ? 0 : effective(d);
        float capacity = order == null ? 0 : order.capacityAt(ideal);
        Optional<ResourceLocation> lender = Optional.empty();
        int lenderIdeal = 0;
        List<String> lent = List.of();
        ServerPlayer radiant = Squires.radiantOf(player);
        if (radiant != null) {
            RadiantData r = Radiant.data(radiant);
            Order o = RadiantDefs.order(r.order).orElse(null);
            if (o != null) {
                lender = r.order;
                lenderIdeal = effective(r);
                lent = o.squireSurges();
                capacity = Math.max(capacity, o.capacityAt(lenderIdeal) * RadiantDefs.settings().squire().capacity());
            }
        }
        d.stormlight = Math.clamp(d.stormlight, 0, capacity);
        List<String> unlocks = order == null ? List.of() : order.unlocksAt(ideal);
        if (d.plate && !unlocks.contains("shardplate")) {
            Plate.dismiss(player);
        }
        RadiantView v = new RadiantView(d.order, Optional.ofNullable(order).map(Order::spren),
                RadiantDefs.order(d.courting).map(Order::spren), ideal, d.sworn, d.stormlight, capacity, unlocks, lender,
                lenderIdeal, lent, d.plate, d.plateIntegrity,
                d.broken.stream().map(RadiantDefs::order).filter(java.util.Objects::nonNull).map(Order::spren).toList(),
                order == null ? 0xFFFFFF : order.color());
        if (!v.equals(Radiant.view(player))) { // nothing is stored or sent for a player with no bond
            player.setData(Radiant.VIEW, v);
        }
    }

    /**
     * What a deed newly done means for the bond. {@link Deeds#done} calls it once per person helped or wronged;
     * {@code wasReady}: the next Ideal could be sworn before it, so its words have been said.
     */
    static void onDeed(ServerPlayer player, String deed, boolean wasReady) {
        RadiantData d = Radiant.data(player);
        Order order = RadiantDefs.order(d.order).orElse(null);
        if (order == null) {
            if (d.order.isEmpty()) {
                draw(player, d, deed);
            }
            return;
        }
        if (order.betrayal().deeds().contains(deed)) {
            betray(player);
            return;
        }
        for (Lapse lapse : order.lapses()) {
            if (lapse.deed().equals(deed) && d.sworn >= lapse.fromIdeal() && !(d.sworn >= 5 && lapse.offAtFifth())) {
                strain(player, lapse.strain(), lapse.reproach());
            }
        }
        double good = order.amends().getOrDefault(deed, 0d);
        if (good > 0 && d.strain > d.amends) {
            d.amends = Math.min(d.strain, d.amends + good);
            say(player, Component.translatable("radiant.stormlight_archive.amends.ready"));
        }
        if (!wasReady && ready(player)) {
            Ideal next = next(player);
            if (!next.truth()) {
                say(player, Component.translatable("radiant.stormlight_archive.words_come",
                        next.words().copy().withStyle(ChatFormatting.AQUA)));
            }
        }
        refresh(player);
    }

    private static void draw(ServerPlayer player, RadiantData d, String deed) {
        RadiantDefs.orders().forEach((id, o) -> {
            double w = o.drawnBy().getOrDefault(deed, 0d);
            if (w != 0) {
                d.interest.merge(id, w, (a, b) -> Math.max(0, a + b));
            }
        });
        if (d.courting.isPresent()) {
            return;
        }
        double need = interestNeeded(d);
        d.interest.entrySet().stream()
                .filter(e -> e.getValue() >= need && RadiantDefs.order(e.getKey()) != null
                        && !Standing.refuses(player, RadiantDefs.order(e.getKey()).spren()))
                .max(java.util.Map.Entry.<ResourceLocation, Double>comparingByValue()
                        .thenComparing(e -> e.getKey().toString()))
                .ifPresent(e -> court(player, e.getKey()));
    }

    /** How much interest a spren needs before it shows itself: far more once the player has killed one. */
    static double interestNeeded(RadiantData d) {
        var b = RadiantDefs.settings().bonding();
        return b.interest() * Math.pow(b.afterBetrayal(), d.broken.size());
    }

    /** A spren of an order takes an interest in a player with no bond. */
    static void court(ServerPlayer player, ResourceLocation order) {
        Order o = RadiantDefs.order(order);
        Radiant.data(player).courting = Optional.of(order);
        refresh(player);
        player.sendSystemMessage(Component.translatable("radiant.stormlight_archive.courted", people(o)).withStyle(ChatFormatting.AQUA));
        post(player, RadiantEvent.Kind.COURTED, order);
    }

    /** The player takes the interested spren as their companion: the bond begins, before any Ideal. */
    public static boolean accept(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        if (d.order.isPresent() || RadiantDefs.order(d.courting).isEmpty()) {
            return false;
        }
        bond(player, d.courting.get());
        if (ready(player)) { // the deeds that drew the spren can be the First Ideal's
            speak(player);
        }
        return true;
    }

    static void bond(ServerPlayer player, ResourceLocation order) {
        RadiantData d = Radiant.data(player);
        d.order = Optional.of(order);
        d.courting = Optional.empty();
        d.sworn = 0;
        d.strain = 0;
        d.amends = 0;
        refresh(player);
        say(player, Component.translatable("radiant.stormlight_archive.bonded", RadiantDefs.order(order).name()));
        post(player, RadiantEvent.Kind.BONDED, order);
    }

    /** The Ideal the player would swear next, or null: no bond, or all sworn. */
    @Nullable
    static Ideal next(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        return RadiantDefs.order(d.order).filter(o -> d.sworn < o.ideals().size()).map(o -> o.ideals().get(d.sworn))
                .orElse(null);
    }

    /** Whether the next Ideal's quest is done and the bond is whole enough to swear it. */
    public static boolean ready(ServerPlayer player) {
        Ideal next = next(player);
        RadiantData d = Radiant.data(player);
        return next != null && effective(d) == d.sworn && next.condition().test(ConditionContext.of(player));
    }

    /** The player speaks the next Ideal's words: sworn if its quest is done, else nothing happens. */
    public static boolean swear(ServerPlayer player) {
        if (!ready(player)) {
            return false;
        }
        RadiantData d = Radiant.data(player);
        Order o = RadiantDefs.order(d.order).orElseThrow();
        d.sworn++;
        d.since.clear(); // the next Ideal asks for deeds of its own
        Standing.add(player, o.spren(), RadiantDefs.settings().bonding().idealStanding());
        refresh(player);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1, 1.4f);
        player.sendSystemMessage(Component.translatable("radiant.stormlight_archive.accepted", d.sworn)
                .withStyle(ChatFormatting.AQUA));
        for (String u : o.ideals().get(d.sworn - 1).unlocks()) {
            player.sendSystemMessage(Component.translatable("radiant.stormlight_archive.unlocked",
                    Component.translatable("radiant.stormlight_archive.unlock." + u)));
        }
        post(player, RadiantEvent.Kind.SWORN, d.order.get());
        return true;
    }

    /** Owns up to a failure ({@code index} among those unspoken); it swears the next Ideal if that is a truth. */
    public static boolean tellTruth(ServerPlayer player, int index) {
        RadiantData d = Radiant.data(player);
        List<RadiantData.Failure> unspoken = d.failures.stream().filter(f -> !f.spoken()).toList();
        Ideal next = next(player);
        if (next == null || !next.truth() || index < 0 || index >= unspoken.size()) {
            return false;
        }
        RadiantData.Failure f = unspoken.get(index);
        d.failures.set(d.failures.indexOf(f), f.said());
        player.sendSystemMessage(failure(f).withStyle(ChatFormatting.ITALIC));
        if (!swear(player)) {
            say(player, Component.translatable("radiant.stormlight_archive.truth_heard"));
        }
        return true;
    }

    static MutableComponent failure(RadiantData.Failure f) {
        return Component.translatable("radiant.stormlight_archive.failure." + f.kind(), f.who());
    }

    /** The player talks with their spren: amends earned are accepted, else it says what it hopes for. */
    public static void speak(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        if (d.order.isEmpty()) {
            return;
        }
        if (d.amends > 0) {
            d.strain = Math.max(0, d.strain - d.amends);
            d.amends = 0;
            refresh(player);
            say(player, Component.translatable(d.strain > 0 ? "radiant.stormlight_archive.amends.some"
                    : "radiant.stormlight_archive.amends.done"));
            post(player, RadiantEvent.Kind.MENDED, d.order.get());
            return;
        }
        Ideal next = next(player);
        if (d.strain > 0) {
            say(player, Component.translatable("radiant.stormlight_archive.strained"));
        } else if (next == null) {
            say(player, Component.translatable("radiant.stormlight_archive.all_sworn"));
        } else {
            say(player, ready(player) ? Component.translatable("radiant.stormlight_archive.words_come",
                    next.words().copy().withStyle(ChatFormatting.AQUA)) : next.quest());
        }
    }

    /** A lapse: the bond strains, and its highest gifts go dark an Ideal at a time. */
    public static void strain(ServerPlayer player, double amount, Component reproach) {
        RadiantData d = Radiant.data(player);
        if (d.order.isEmpty() || amount <= 0) {
            return;
        }
        var b = RadiantDefs.settings().bonding();
        int before = effective(d);
        d.strain = Math.min(b.maxStrain(), d.strain + amount);
        RadiantDefs.order(d.order).ifPresent(o -> Standing.add(player, o.spren(), b.lapseStanding()));
        refresh(player);
        say(player, reproach);
        if (effective(d) < before) {
            player.sendSystemMessage(Component.translatable("radiant.stormlight_archive.dimmed", effective(d))
                    .withStyle(ChatFormatting.GRAY));
        }
        post(player, RadiantEvent.Kind.STRAINED, d.order.get());
    }

    /**
     * The oaths are renounced or truly broken: the spren dies, a deadeye now, and leaves a dead Blade. Its people's
     * standing drops at once to the bottom, every other's falls, and the next spren is far slower to come.
     */
    public static void betray(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        Order o = RadiantDefs.order(d.order).orElse(null);
        if (o == null) {
            return;
        }
        ResourceLocation id = d.order.get();
        Blade.dismiss(player);
        Plate.dismiss(player);
        d.broken.add(id);
        d.order = Optional.empty();
        d.courting = Optional.empty();
        d.sworn = 0;
        d.strain = 0;
        d.amends = 0;
        d.stormlight = 0;
        d.interest.clear();
        d.since.clear();
        d.squires.clear();
        d.wayBack.remove(o.spren());
        RadiantDefs.factions().keySet().forEach(people -> {
            if (!people.equals(o.spren())) {
                Standing.add(player, people, o.betrayal().others());
            }
        });
        Standing.set(player, o.spren(), o.betrayal().own());
        refresh(player);
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_DEATH, SoundSource.PLAYERS, 1, 1.7f);
        player.sendSystemMessage(Component.translatable("radiant.stormlight_archive.betrayed", people(o))
                .withStyle(ChatFormatting.DARK_RED));
        post(player, RadiantEvent.Kind.BETRAYED, id);
    }

    /**
     * Lays a dead Blade down for good, in Shadesmar where the deadeye can be left in peace: the oldest one is given up.
     */
    public static boolean layDown(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        if (d.broken.isEmpty() || !com.porcupinestudios.stormlight.world.Realms.isShadesmar(player.level())) {
            return false;
        }
        Blade.dismiss(player);
        Order o = RadiantDefs.order(d.broken.remove(0));
        refresh(player);
        player.sendSystemMessage(Component.translatable("radiant.stormlight_archive.laid_down"));
        if (o != null) {
            Deeds.done(player, "laid_down_blade", UUID.randomUUID(), o.spren());
        }
        return true;
    }

    private static MutableComponent people(Order o) {
        return Component.translatable("spren.stormlight_archive." + o.spren().getPath());
    }

    /** Something the player's spren says to them alone, in its own name when it is with them. */
    static void say(ServerPlayer player, Component line) {
        if (SprenBonds.say(player, line)) {
            return;
        }
        Order o = RadiantDefs.order(Radiant.data(player).order).orElse(null);
        if (o != null) {
            player.sendSystemMessage(Component.empty().append(people(o).withStyle(s -> s.withColor(o.color())))
                    .append(": ").append(line));
        }
    }

    private static void post(ServerPlayer player, RadiantEvent.Kind kind, ResourceLocation order) {
        Order o = RadiantDefs.order(order);
        if (o != null) {
            NeoForge.EVENT_BUS.post(new RadiantEvent(player, kind, order, o.spren()));
        }
    }

    /** Saying the words aloud in chat swears them, however they are capitalised or punctuated. */
    private static void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        Ideal next = next(player);
        if (next != null && !next.truth() && plain(event.getRawText()).equals(plain(next.words().getString()))) {
            player.server.execute(() -> {
                if (!swear(player)) {
                    say(player, Component.translatable("radiant.stormlight_archive.not_yet"));
                }
            });
        }
    }

    static String plain(String words) {
        return words.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
}
