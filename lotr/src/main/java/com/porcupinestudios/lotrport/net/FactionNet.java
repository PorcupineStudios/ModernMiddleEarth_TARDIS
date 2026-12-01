package com.porcupinestudios.lotrport.net;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.faction.FactionScreens;
import com.porcupinestudios.lotrport.player.PlayerLotrData;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * LOTR's Factions screen (LOTRGuiFactions): what it shows of every faction, and the player's choices from it (which
 * faction the bar watches, pledging and breaking a pledge). The server builds the view in {@link FactionScreens}; the
 * client handler is set by client setup.
 */
public final class FactionNet {
    /** Shows or refreshes the Factions screen; set by the client. */
    public static Consumer<View> viewHandler = v -> { };

    private FactionNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(FactionNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(View.TYPE, View.CODEC, (p, ctx) -> ctx.enqueueWork(() -> viewHandler.accept(p)));
        r.playToServer(Open.TYPE, Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                FactionScreens.send(sp, p.faction(), p.open());
            }
        }));
        r.playToServer(Watch.TYPE, Watch.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                FactionScreens.watch(sp, p.faction());
            }
        }));
        r.playToServer(Pledge.TYPE, Pledge.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                FactionScreens.pledge(sp, p.faction());
            }
        }));
    }

    /** Asks for the screen: {@code faction} first ("" = the watched one); {@code open} false only refreshes it. */
    public record Open(String faction, boolean open) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(LotrPort.id("factions_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Open::faction,
                ByteBufCodecs.BOOL, Open::open,
                Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** The screen's faction becomes the one the alignment bar watches, as in LOTR. */
    public record Watch(String faction) implements CustomPacketPayload {
        public static final Type<Watch> TYPE = new Type<>(LotrPort.id("factions_watch"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Watch> CODEC =
                ByteBufCodecs.STRING_UTF8.map(Watch::new, Watch::faction).cast();

        @Override
        public Type<Watch> type() {
            return TYPE;
        }
    }

    /** Pledge to {@code faction}, or break the pledge when it is "". */
    public record Pledge(String faction) implements CustomPacketPayload {
        public static final Type<Pledge> TYPE = new Type<>(LotrPort.id("factions_pledge"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Pledge> CODEC =
                ByteBufCodecs.STRING_UTF8.map(Pledge::new, Pledge::faction).cast();

        @Override
        public Type<Pledge> type() {
            return TYPE;
        }
    }

    /**
     * One faction on the screen.
     *
     * @param region the bar's region (west, east, south, realms)
     * @param pledgeAlignment alignment needed to pledge, or NaN when it can't be pledged to
     * @param mapX map pixel the screen's little map centres on ({@code mapRadius} 0: no map)
     * @param relations other factions' ids by relation (ally, friend, enemy, mortal_enemy)
     * @param preventing its mortal enemies the player stands above 0 with, which block a pledge
     * @param enemyLimited gains with it stop at 0: the player is pledged to its mortal enemy
     * @param reach how its word reaches the player (0 none, 1 near its people, 2 on its land) and, off both, how
     *     strongly by its range (0..1)
     * @param influenceBlocks how far past its land its word still reaches, in blocks (its influence_range)
     */
    public record Entry(String id, Component name, int color, String region, float alignment,
            List<HudNet.Rank> ranks, float pledgeAlignment, int mapX, int mapZ, int mapRadius, boolean warCrimes,
            List<List<String>> relations, PlayerLotrData.FactionStats stats, List<String> preventing,
            boolean enemyLimited, int reach, float zoneFade, int influenceBlocks) {

        public static final List<String> RELATIONS = List.of("ally", "friend", "enemy", "mortal_enemy");

        public boolean pledgeable() {
            return !Float.isNaN(pledgeAlignment);
        }

        public List<String> related(String relation) {
            int i = RELATIONS.indexOf(relation);
            return i < 0 || i >= relations.size() ? List.of() : relations.get(i);
        }

        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.of((buf, e) -> {
            buf.writeUtf(e.id);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, e.name);
            buf.writeInt(e.color);
            buf.writeUtf(e.region);
            buf.writeFloat(e.alignment);
            HudNet.Rank.CODEC.apply(ByteBufCodecs.list()).encode(buf, e.ranks);
            buf.writeFloat(e.pledgeAlignment);
            buf.writeVarInt(e.mapX);
            buf.writeVarInt(e.mapZ);
            buf.writeVarInt(e.mapRadius);
            buf.writeBoolean(e.warCrimes);
            buf.writeVarInt(e.relations.size());
            for (List<String> ids : e.relations) {
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(buf, ids);
            }
            PlayerLotrData.FactionStats s = e.stats;
            buf.writeVarInt(s.enemiesKilled());
            buf.writeVarInt(s.npcsKilled());
            buf.writeVarInt(s.trades());
            buf.writeVarInt(s.hires());
            buf.writeVarInt(s.miniquests());
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(buf, e.preventing);
            buf.writeBoolean(e.enemyLimited);
            buf.writeVarInt(e.reach);
            buf.writeFloat(e.zoneFade);
            buf.writeVarInt(e.influenceBlocks);
        }, buf -> {
            String id = buf.readUtf();
            Component name = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
            int color = buf.readInt();
            String region = buf.readUtf();
            float alignment = buf.readFloat();
            List<HudNet.Rank> ranks = HudNet.Rank.CODEC.apply(ByteBufCodecs.list()).decode(buf);
            float pledge = buf.readFloat();
            int mapX = buf.readVarInt();
            int mapZ = buf.readVarInt();
            int mapR = buf.readVarInt();
            boolean warCrimes = buf.readBoolean();
            int n = buf.readVarInt();
            List<List<String>> relations = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                relations.add(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(buf));
            }
            PlayerLotrData.FactionStats stats = new PlayerLotrData.FactionStats(buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
            List<String> preventing = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(buf);
            return new Entry(id, name, color, region, alignment, ranks, pledge, mapX, mapZ, mapR, warCrimes,
                    relations, stats, preventing, buf.readBoolean(), buf.readVarInt(), buf.readFloat(),
                    buf.readVarInt());
        });
    }

    /**
     * Everything the Factions screen shows.
     *
     * @param open open the screen (else only refresh it if open)
     * @param first the faction to show first
     * @param watched the faction on the alignment bar
     * @param factions every faction the bar can show, region by region
     * @param pledge the pledged faction's id, "" for none
     * @param cooldownLeft ticks before a new pledge is allowed
     * @param cooldownLength the whole cooldown, for its bar
     * @param broken the name of the faction whose pledge was broken, while the cooldown runs
     */
    public record View(boolean open, String first, String watched, List<Entry> factions, String pledge,
            long cooldownLeft, int cooldownLength, Component broken) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(LotrPort.id("factions_view"));
        public static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((buf, v) -> {
            buf.writeBoolean(v.open);
            buf.writeUtf(v.first);
            buf.writeUtf(v.watched);
            Entry.CODEC.apply(ByteBufCodecs.list()).encode(buf, v.factions);
            buf.writeUtf(v.pledge);
            buf.writeVarLong(v.cooldownLeft);
            buf.writeVarInt(v.cooldownLength);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, v.broken);
        }, buf -> new View(buf.readBoolean(), buf.readUtf(), buf.readUtf(),
                Entry.CODEC.apply(ByteBufCodecs.list()).decode(buf), buf.readUtf(), buf.readVarLong(),
                buf.readVarInt(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf)));

        @Override
        public Type<View> type() {
            return TYPE;
        }
    }
}
