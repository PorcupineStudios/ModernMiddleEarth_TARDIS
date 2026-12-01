package com.porcupinestudios.lotrport.progress;

import com.google.gson.JsonObject;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.content.ContentData;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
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
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The title screen (LOTR's LOTRGuiTitles) over the network: the titles a player can see, each with whether it is
 * earned and how it is earned, and picking one with its colour. The server checks the title again on every pick.
 */
public final class TitleNet {
    /** Shows or refreshes the title screen; set by the client. */
    public static Consumer<TitleList> listHandler = list -> { };

    private TitleNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(TitleNet::payloads);
    }

    /** Sends the player their titles; {@code open} opens the screen, else only refreshes it if open. */
    public static void send(ServerPlayer p, boolean open) {
        List<Entry> entries = new ArrayList<>();
        for (JsonObject t : Titles.all().values()) {
            boolean unlocked = Titles.unlocked(p, t);
            if (ContentData.bool(t, "hidden", false) && !unlocked) {
                continue; // LOTR hid exclusive titles from those who don't have them
            }
            entries.add(new Entry(t.get("id").getAsString(), Component.translatable(t.get("lang").getAsString()),
                    Titles.describe(p, t), unlocked));
        }
        TitleList list = new TitleList(entries, p.getData(LotrRegistries.TITLE), p.getData(LotrRegistries.TITLE_COLOR),
                open);
        if (p.connection != null && p.connection.hasChannel(list)) { // test players have no channel
            PacketDistributor.sendToPlayer(p, list);
        }
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(TitleList.TYPE, TitleList.CODEC, (p, ctx) -> ctx.enqueueWork(() -> listHandler.accept(p)));
        r.playToServer(Open.TYPE, Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                send(sp, true);
            }
        }));
        r.playToServer(Select.TYPE, Select.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                if (!Titles.wear(sp, p.title(), p.color())) {
                    sp.displayClientMessage(Component.translatableWithFallback("screen.lotr_port.titles.locked",
                            "You haven't earned that title"), true);
                }
                send(sp, false);
            }
        }));
    }

    /** One title: its name, how it is earned and whether this player has it. */
    public record Entry(String id, Component name, Component how, boolean unlocked) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Entry::id,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Entry::name,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Entry::how,
                ByteBufCodecs.BOOL, Entry::unlocked,
                Entry::new);
    }

    /** The titles, the one worn ("" none) and its colour ("" = gold). */
    public record TitleList(List<Entry> titles, String current, String color, boolean open)
            implements CustomPacketPayload {
        public static final Type<TitleList> TYPE = new Type<>(LotrPort.id("title_list"));
        public static final StreamCodec<RegistryFriendlyByteBuf, TitleList> CODEC = StreamCodec.composite(
                Entry.CODEC.apply(ByteBufCodecs.list()), TitleList::titles,
                ByteBufCodecs.STRING_UTF8, TitleList::current,
                ByteBufCodecs.STRING_UTF8, TitleList::color,
                ByteBufCodecs.BOOL, TitleList::open,
                TitleList::new);

        @Override
        public Type<TitleList> type() {
            return TYPE;
        }
    }

    public record Open() implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(LotrPort.id("titles_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.unit(new Open());

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Wears a title ("" removes it) in a chat colour by name. */
    public record Select(String title, String color) implements CustomPacketPayload {
        public static final Type<Select> TYPE = new Type<>(LotrPort.id("title_select"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Select> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Select::title, ByteBufCodecs.STRING_UTF8, Select::color, Select::new);

        @Override
        public Type<Select> type() {
            return TYPE;
        }
    }
}
