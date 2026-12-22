package com.porcupinestudios.tardisrb.creature.ood;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.progression.Overrides;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Talking to an Ood: the server sends what it says and what can be asked of it, the screen sends back a choice. */
public final class OodNet {
    /** Set by the client. */
    public static Consumer<Talk> clientHandler = t -> {};

    /** One thing on the screen: what choosing it sends, its label, whether it can be chosen, whether it is so now. */
    public record Choice(ResourceLocation id, Component label, Optional<Component> why, boolean now) {
        static final StreamCodec<RegistryFriendlyByteBuf, Choice> STREAM = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Choice::id, ComponentSerialization.STREAM_CODEC, Choice::label,
                ByteBufCodecs.optional(ComponentSerialization.STREAM_CODEC), Choice::why, ByteBufCodecs.BOOL, Choice::now,
                Choice::new);
    }

    public record Talk(int ood, Component line, Component standing, List<Choice> choices) implements CustomPacketPayload {
        public static final Type<Talk> TYPE = new Type<>(TardisRB.id("ood_talk"));
        static final StreamCodec<RegistryFriendlyByteBuf, Talk> STREAM = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Talk::ood, ComponentSerialization.STREAM_CODEC, Talk::line,
                ComponentSerialization.STREAM_CODEC, Talk::standing, Choice.STREAM.apply(ByteBufCodecs.list()),
                Talk::choices, Talk::new);

        @Override
        public Type<Talk> type() {
            return TYPE;
        }
    }

    public record Ask(int ood, ResourceLocation choice) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(TardisRB.id("ood_ask"));
        static final StreamCodec<RegistryFriendlyByteBuf, Ask> STREAM = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Ask::ood, ResourceLocation.STREAM_CODEC, Ask::choice, Ask::new);

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    /** Choices that aren't orders. */
    public static final ResourceLocation STOP = TardisRB.id("_stop");
    public static final ResourceLocation GIVE = TardisRB.id("_give");
    public static final ResourceLocation DREAM = TardisRB.id("_dream");
    public static final ResourceLocation SING = TardisRB.id("_communion");

    private OodNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("1");
            r.playToClient(Talk.TYPE, Talk.STREAM, (t, ctx) -> clientHandler.accept(t));
            r.playToServer(Ask.TYPE, Ask.STREAM, (a, ctx) -> asked(a, (ServerPlayer) ctx.player()));
        });
    }

    static void open(Ood ood, ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        String mood = ood.condition() == Condition.CAPTIVE ? "captive"
                : OodSong.standing(level, p).atLeast(Standing.FRIEND) ? "friend"
                : OodSong.standing(level, p) == Standing.FEARED ? "feared" : "stranger";
        send(ood, p, ood.voice(p, "ood.tardis_rb.say." + mood + "." + (1 + ood.getRandom().nextInt(Ood.LINES))));
    }

    private static void send(Ood ood, ServerPlayer p, Component line) {
        PacketDistributor.sendToPlayer(p, new Talk(ood.getId(), line, Component.translatable("ood.tardis_rb.standing",
                Component.translatable("ood.tardis_rb.standing."
                        + OodSong.standing(p.serverLevel(), p).getSerializedName())), choices(ood, p)));
    }

    static List<Choice> choices(Ood ood, ServerPlayer p) {
        List<Choice> out = new ArrayList<>();
        var orders = new ArrayList<>(OodData.sorted(OodData.ORDERS));
        orders.sort(Comparator.comparingInt(e -> e.getValue().sort()));
        for (var e : orders) {
            if (e.getValue().conditions().contains(ood.condition())) {
                out.add(new Choice(e.getKey(), Component.translatable(e.getKey().toLanguageKey("ood", "order")),
                        ood.refuses(p, e.getKey()), ood.order().equals(Optional.of(e.getKey()))));
            }
        }
        if (ood.order().isPresent()) {
            out.add(plain(STOP));
        }
        if (!ood.firstCarried().isEmpty()) {
            out.add(plain(GIVE));
        }
        if (ood.condition() != Condition.CAPTIVE) {
            Optional<Component> no = friend(p) ? Optional.empty()
                    : Optional.of(Component.translatable("ood.tardis_rb.wont.friend"));
            out.add(new Choice(SING, label(SING), no, false));
            if (ood.dreams()) {
                long wait = OodSong.dreamWait(p.serverLevel(), p);
                out.add(new Choice(DREAM, label(DREAM), no.isPresent() ? no : wait > 0 && !free(p) ? Optional.of(
                        Component.translatable("ood.tardis_rb.dream.wait", Math.max(1, wait / 1200))) : Optional.empty(),
                        false));
            }
        }
        return out;
    }

    private static Component label(ResourceLocation id) {
        return Component.translatable("ood.tardis_rb.ask." + id.getPath().substring(1));
    }

    private static Choice plain(ResourceLocation id) {
        return new Choice(id, label(id), Optional.empty(), false);
    }

    private static boolean free(ServerPlayer p) {
        return Overrides.creative(Optional.of(p));
    }

    private static boolean friend(ServerPlayer p) {
        return free(p) || OodSong.standing(p.serverLevel(), p).atLeast(Standing.FRIEND);
    }

    /** A choice from the screen. Checked again here: the client may be out of date, or lying. */
    static void asked(Ask ask, ServerPlayer p) {
        if (!(p.level().getEntity(ask.ood()) instanceof Ood ood) || !ood.isAlive() || ood.distanceToSqr(p) > 64
                || p.isSpectator() || ood.possessed()) {
            return;
        }
        Choice pick = choices(ood, p).stream().filter(c -> c.id().equals(ask.choice())).findFirst().orElse(null);
        if (pick == null) {
            return;
        }
        if (pick.why().isPresent()) {
            p.displayClientMessage(pick.why().get(), true);
        } else if (pick.id().equals(STOP)) {
            ood.forgetOrder();
            ood.say("done", 6);
        } else if (pick.id().equals(GIVE)) {
            ood.handOver(p);
        } else if (pick.id().equals(SING)) {
            Communion.ask(ood, p).ifPresent(no -> p.displayClientMessage(no, true));
        } else if (pick.id().equals(DREAM)) {
            Component told = Dream.dream(p.serverLevel(), p, OodSong.standing(p.serverLevel(), p).atLeast(Standing.FRIEND)
                    ? OodSong.standing(p.serverLevel(), p) : Standing.FRIEND).orElse(null);
            if (told != null) {
                OodSong.dreamt(p.serverLevel(), p);
                OodContent.award(p, "dream");
            }
            send(ood, p, told != null ? told : Component.translatable("ood.tardis_rb.dream.none"));
        } else if (ood.command(p, pick.id()).isEmpty()) {
            ood.say(ood.condition() == Condition.CAPTIVE ? "obey" : "gladly", 6);
        }
    }
}
