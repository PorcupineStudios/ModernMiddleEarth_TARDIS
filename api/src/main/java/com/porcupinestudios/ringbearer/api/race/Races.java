package com.porcupinestudios.ringbearer.api.race;

import com.mojang.serialization.Codec;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Player races for every mod: which race a player is, its size and attributes on them, and how every client draws
 * them. Races are data ({@link Race}). Size uses {@code minecraft:generic.scale}, which also scales the hitbox, eye
 * height and camera. Each player has a gender with the race (the chest box and the race's {@code female_skin}).
 * {@link Disguises} lay another race's look over the real one. The screens to pick a race are the mods' own (LOTR's
 * {@code player/LotrRaces}); they end in {@link #choose}. How: {@code api/docs/races.md}.
 */
public final class Races {
    /** Modifier id on every attribute a race changes, so a new race replaces the old one cleanly. */
    private static final ResourceLocation MODIFIER = RingBearerApi.id("race");

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, RingBearerApi.MOD_ID);

    /** The player's race id ("" = not chosen yet); kept on death. Read through {@link #of}. */
    public static final Supplier<AttachmentType<String>> RACE = ATTACHMENTS.register("race",
            () -> AttachmentType.builder(() -> "").serialize(Codec.STRING).copyOnDeath().build());

    /** Whether the player has a woman's body; kept on death. */
    public static final Supplier<AttachmentType<Boolean>> FEMALE = ATTACHMENTS.register("race_female",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).copyOnDeath().build());

    /** An operator's size for the player, 0 = the race's own; kept on death. */
    public static final Supplier<AttachmentType<Float>> SCALE = ATTACHMENTS.register("race_scale",
            () -> AttachmentType.builder(() -> 0f).serialize(Codec.FLOAT).copyOnDeath().build());

    /** Races the player has come across ({@link RaceDiscovery}); kept on death. */
    static final Supplier<AttachmentType<List<ResourceLocation>>> DISCOVERED = ATTACHMENTS.register("races_discovered",
            () -> AttachmentType.<List<ResourceLocation>>builder(() -> List.of())
                    .serialize(ResourceLocation.CODEC.listOf()).copyOnDeath().build());

    private static final CodecJsonLoader<Race> LOADER = new CodecJsonLoader<>("ringbearer/races", Race.CODEC);

    /** How each known player is drawn, on the client (filled by {@link RaceLook}). */
    public static final Map<UUID, RaceLook> CLIENT_LOOKS = new ConcurrentHashMap<>();

    private Races() {}

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> joined(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> joined(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> joined(e.getEntity()));
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(RaceLook.TYPE,
                RaceLook.CODEC, (look, ctx) -> ctx.enqueueWork(() -> {
                    CLIENT_LOOKS.put(look.player(), look);
                    Player seen = ctx.player() == null ? null : ctx.player().level().getPlayerByUUID(look.player());
                    if (seen != null) {
                        seen.refreshDimensions(); // the new height cap
                    }
                })));
        RaceDiscovery.register();
        Disguises.register();
    }

    public static Map<ResourceLocation, Race> all() {
        return LOADER.entries();
    }

    /** The races in picker order. */
    public static List<Map.Entry<ResourceLocation, Race>> sorted() {
        return Race.sorted(all());
    }

    /** The player's real race, if chosen and still in the data. */
    public static Optional<ResourceLocation> of(ServerPlayer player) {
        ResourceLocation id = ResourceLocation.tryParse(player.getData(RACE));
        return id != null && all().containsKey(id) ? Optional.of(id) : Optional.empty();
    }

    /** The race the player looks like: their disguise's, else their own. */
    public static Optional<ResourceLocation> shown(ServerPlayer player) {
        return Disguises.of(player).flatMap(Disguise::race).filter(all()::containsKey).or(() -> of(player));
    }

    /** Sets (or clears, with null) the race, applies it and tells every client. */
    public static void set(ServerPlayer player, ResourceLocation race) {
        player.setData(RACE, race == null ? "" : race.toString());
        refresh(player);
    }

    /**
     * The player picks a race themselves: sets it and the gender and posts {@link RaceChosenEvent}. Whether they may
     * is the caller's to check. False if there is no such race.
     */
    public static boolean choose(ServerPlayer player, ResourceLocation race, boolean female) {
        if (!all().containsKey(race)) {
            return false;
        }
        Optional<ResourceLocation> before = of(player);
        player.setData(FEMALE, female);
        set(player, race);
        NeoForge.EVENT_BUS.post(new RaceChosenEvent(player, race, before));
        return true;
    }

    /** Whether the player's real body is a woman's (the shown one on the client). */
    public static boolean female(Player player) {
        if (player instanceof ServerPlayer sp) {
            return sp.getData(FEMALE);
        }
        RaceLook look = CLIENT_LOOKS.get(player.getUUID());
        return look != null && look.female();
    }

    /** Sets the player's gender and tells every client. */
    public static void setFemale(ServerPlayer player, boolean female) {
        player.setData(FEMALE, female);
        sync(player);
    }

    /** An operator's size for the player (1 = a human player), or 0 for their race's own. */
    public static void setScale(ServerPlayer player, float scale) {
        player.setData(SCALE, Math.max(0, scale));
        apply(player);
    }

    /** Puts the player's race and disguise on them afresh and tells every client. */
    public static void refresh(ServerPlayer player) {
        apply(player);
        sync(player);
    }

    /**
     * The shown race's crouch_height for this player, server and client alike; read by the dimensions mixin, so
     * vanilla's crouch-or-crawl check sees the same hitbox.
     */
    public static float crouchFactor(Player p) {
        if (p instanceof ServerPlayer sp) {
            return shown(sp).map(id -> (float) all().get(id).crouchHeight()).orElse(1f);
        }
        RaceLook look = CLIENT_LOOKS.get(p.getUUID());
        return look == null ? 1f : look.crouch();
    }

    /**
     * The standing height cap for this player in blocks (0: none), server and client alike; read by the dimensions
     * mixin.
     */
    public static float maxHeight(Player p) {
        if (p instanceof ServerPlayer sp) {
            return serverMaxHeight(sp);
        }
        RaceLook look = CLIENT_LOOKS.get(p.getUUID());
        return look == null ? 0f : look.maxHeight();
    }

    /** The shown race's cap; none while a disguise sets a size of its own, which is then meant. */
    private static float serverMaxHeight(ServerPlayer p) {
        return Disguises.of(p).filter(d -> d.scale() > 0).isPresent() ? 0f
                : shown(p).map(id -> (float) all().get(id).maxHeight()).orElse(0f);
    }

    /** The player's race's climate (with this world's admin tune), if they have a race. */
    public static Optional<Climate> climate(ServerPlayer player) {
        return of(player).map(id -> tuned(player.server, id).climate());
    }

    /** The player's race's hunger drain multiplier (1 without a race); read by the exhaustion mixin. */
    public static float hunger(ServerPlayer player) {
        return of(player).map(id -> (float) tuned(player.server, id).hunger()).orElse(1f);
    }

    /** A race with this world's admin tune (size, reach, health, speed, hunger, climate) applied over its file. */
    public static Race tuned(MinecraftServer server, ResourceLocation id) {
        Race race = all().get(id);
        return RaceTunes.get(server).tune(id).map(race::with).orElse(race);
    }

    /** Sets (or clears, with null) a race's admin tune; everyone who is or looks like that race takes it at once. */
    public static void tune(MinecraftServer server, ResourceLocation id, RaceTunes.Tune tune) {
        RaceTunes.get(server).set(id, tune);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (of(p).filter(id::equals).isPresent() || shown(p).filter(id::equals).isPresent()) {
                apply(p);
            }
        }
    }

    private static void joined(Player p) {
        if (!(p instanceof ServerPlayer player)) {
            return;
        }
        // the joiner's look to everyone, and everyone's to the joiner
        refresh(player);
        for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
            if (other != player) {
                send(player, other);
            }
        }
    }

    /** The size the player is shown at: the disguise's, else an operator's, else the shown race's. */
    private static double scaleOf(ServerPlayer player) {
        Optional<Disguise> disguise = Disguises.of(player);
        if (disguise.isPresent() && disguise.get().scale() > 0) {
            return disguise.get().scale();
        }
        float operator = player.getData(SCALE);
        boolean asAnother = disguise.flatMap(Disguise::race).filter(all()::containsKey).isPresent();
        return operator > 0 && !asAnother ? operator
                : shown(player).map(id -> tuned(player.server, id).scale()).orElse(1.0);
    }

    /** Puts the shown size and the real race's attribute modifiers on the player (removing an earlier race's). */
    public static void apply(ServerPlayer player) {
        for (var attribute : BuiltInRegistries.ATTRIBUTE.holders().toList()) {
            AttributeInstance inst = player.getAttribute(attribute);
            if (inst != null) {
                inst.removeModifier(MODIFIER);
            }
        }
        double scale = scaleOf(player);
        AttributeInstance size = player.getAttribute(Attributes.SCALE);
        if (scale != 1.0 && size != null) {
            size.addTransientModifier(new AttributeModifier(MODIFIER, scale - 1.0,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        of(player).map(id -> tuned(player.server, id)).ifPresent(race -> race.attributes().forEach((id, amount) ->
                BuiltInRegistries.ATTRIBUTE.getHolder(id).ifPresentOrElse(attr -> {
                    AttributeInstance inst = player.getAttribute(attr);
                    if (inst != null) {
                        inst.addTransientModifier(new AttributeModifier(MODIFIER, amount,
                                AttributeModifier.Operation.ADD_VALUE));
                    }
                }, () -> RingBearerApi.LOG.warn("[races] unknown attribute {}", id))));
        player.refreshDimensions(); // hitbox and eye height now, not on the next tick
    }

    /** Tells every client how the player looks. */
    static void sync(ServerPlayer player) {
        player.server.getPlayerList().getPlayers().forEach(viewer -> send(viewer, player));
    }

    /** Tells one client how a player looks to them. */
    static void send(ServerPlayer viewer, ServerPlayer player) {
        RaceLook look = lookFor(viewer, player);
        if (viewer.connection != null && viewer.connection.hasChannel(look)) { // test players have no channel
            PacketDistributor.sendToPlayer(viewer, look);
        }
    }

    /** How the player looks: their disguise over their race. */
    public static RaceLook look(ServerPlayer player) {
        boolean female = Disguises.of(player).flatMap(Disguise::female).orElseGet(() -> player.getData(FEMALE));
        return look(player, shown(player), female);
    }

    /** How the player looks to {@code viewer}, who may see through disguises ({@link Disguises#seer}). */
    public static RaceLook lookFor(ServerPlayer viewer, ServerPlayer player) {
        RaceLook shown = look(player);
        return viewer != player && Disguises.of(player).isPresent() && Disguises.seesThrough(viewer, player)
                ? shown.unmasked(look(player, of(player), player.getData(FEMALE))) : shown;
    }

    private static RaceLook look(ServerPlayer player, Optional<ResourceLocation> id, boolean female) {
        Optional<Race> race = id.map(all()::get);
        Optional<ResourceLocation> skin = race.flatMap(r -> female ? r.femaleSkin().or(r::skin) : r.skin());
        return new RaceLook(player.getUUID(), skin, race.flatMap(Race::model),
                race.map(r -> (float) r.crouchHeight()).orElse(1f), race.map(Race::ownSkin).orElse(false), female,
                serverMaxHeight(player));
    }
}
