package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Talking to the Library's machines: what one says and what can be answered (to the client), and the answer. */
public final class LibraryNet {
    /**
     * @param id what the client sends back
     * @param open whether it can be chosen now
     */
    public record Option(String id, Component text, boolean open) {
        static final StreamCodec<RegistryFriendlyByteBuf, Option> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), Option::id, ComponentSerialization.TRUSTED_STREAM_CODEC, Option::text,
                ByteBufCodecs.BOOL, Option::open, Option::new);
    }

    /** @param at the machine's block */
    public record Page(BlockPos at, Component title, Component said, List<Option> options)
            implements CustomPacketPayload {
        public static final Type<Page> TYPE = new Type<>(TardisRB.id("great_library_page"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Page> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Page::at, ComponentSerialization.TRUSTED_STREAM_CODEC, Page::title,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Page::said, Option.CODEC.apply(ByteBufCodecs.list(16)),
                Page::options, Page::new);

        @Override
        public Type<Page> type() {
            return TYPE;
        }
    }

    public record Choose(BlockPos at, String option) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(TardisRB.id("great_library_choose"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Choose::at, ByteBufCodecs.stringUtf8(64), Choose::option, Choose::new);

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }

    /** Set by the client. */
    public static Consumer<Page> clientHandler = p -> { };

    private LibraryNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("1");
            r.playToClient(Page.TYPE, Page.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientHandler.accept(p)));
            r.playToServer(Choose.TYPE, Choose.CODEC, (c, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer p) {
                    LibraryTalk.choose(p, c.at(), c.option());
                }
            }));
        });
    }
}
