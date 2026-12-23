package com.porcupinestudios.stormlight.radiant;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.radiant.RadiantDefs.Ideal;
import com.porcupinestudios.stormlight.radiant.RadiantDefs.Order;
import io.netty.buffer.ByteBuf;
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

/** What a client asks of its bond ({@link Act}) and the oath screen's contents ({@link Oaths}). */
public final class RadiantNet {
    /** Opens or updates the oath screen; set by the client. */
    public static Consumer<Oaths> clientHandler = o -> { };

    /** What a player asks for; the order is the wire format, so add at the end. */
    public enum Action {
        BREATHE, RELEASE, BLADE, DEAD_BLADE, PLATE, OPEN, ACCEPT, SPEAK, SWEAR, TRUTH, RENOUNCE, LAY_DOWN
    }

    private RadiantNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1")
                .playToServer(Act.TYPE, Act.CODEC, (act, ctx) -> {
                    if (ctx.player() instanceof ServerPlayer p && p.isAlive() && !p.isSpectator()) {
                        act(p, act);
                    }
                })
                .playToClient(Oaths.TYPE, Oaths.CODEC, (oaths, ctx) -> clientHandler.accept(oaths)));
    }

    private static void act(ServerPlayer p, Act act) {
        if (act.action() < 0 || act.action() >= Action.values().length) {
            return;
        }
        Action action = Action.values()[act.action()];
        switch (action) {
            case BREATHE -> Stormlight.toggleBreathing(p);
            case RELEASE -> Stormlight.release(p);
            case BLADE -> Blade.call(p, false);
            case DEAD_BLADE -> Blade.call(p, true);
            case PLATE -> Plate.toggle(p);
            case OPEN -> { }
            case ACCEPT -> Bond.accept(p);
            case SPEAK -> Bond.speak(p);
            case SWEAR -> Bond.swear(p);
            case TRUTH -> Bond.tellTruth(p, act.index());
            case RENOUNCE -> Bond.betray(p);
            case LAY_DOWN -> Bond.layDown(p);
        }
        if (action.ordinal() >= Action.OPEN.ordinal()) {
            PacketDistributor.sendToPlayer(p, oaths(p));
        }
    }

    public record Act(int action, int index) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(StormlightArchive.id("radiant_act"));
        static final StreamCodec<ByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::action,
                ByteBufCodecs.VAR_INT, Act::index, Act::new);

        public Act(Action action) {
            this(action.ordinal(), 0);
        }

        @Override
        public Type<Act> type() {
            return TYPE;
        }
    }

    /**
     * The oath screen, as text ready to show.
     *
     * @param lines the bond, the next Ideal and its quest with progress
     * @param truths failures the player could own up to now (empty unless the next Ideal is a truth)
     * @param standing each people of spren and how it sees the player
     */
    public record Oaths(List<Component> lines, List<Component> truths, List<Component> standing, boolean canAccept,
            boolean bonded, boolean canSwear, boolean canLayDown) implements CustomPacketPayload {
        public static final Type<Oaths> TYPE = new Type<>(StormlightArchive.id("radiant_oaths"));
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Component>> TEXTS =
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list());
        static final StreamCodec<RegistryFriendlyByteBuf, Oaths> CODEC = StreamCodec.of((buf, o) -> {
            TEXTS.encode(buf, o.lines);
            TEXTS.encode(buf, o.truths);
            TEXTS.encode(buf, o.standing);
            buf.writeBoolean(o.canAccept);
            buf.writeBoolean(o.bonded);
            buf.writeBoolean(o.canSwear);
            buf.writeBoolean(o.canLayDown);
        }, buf -> new Oaths(TEXTS.decode(buf), TEXTS.decode(buf), TEXTS.decode(buf), buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<Oaths> type() {
            return TYPE;
        }
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("radiant.stormlight_archive.screen." + key, args);
    }

    static Oaths oaths(ServerPlayer p) {
        RadiantData d = Radiant.data(p);
        List<Component> lines = new ArrayList<>();
        List<Component> truths = new ArrayList<>();
        Order order = RadiantDefs.order(d.order).orElse(null);
        Ideal next = Bond.next(p);
        boolean ready = Bond.ready(p);
        if (order != null) {
            lines.add(d.sworn == 0 ? text("bonded_unsworn", order.name()) : text("bonded", order.name(), d.sworn));
            if (d.strain > 0) {
                lines.add(text(d.amends > 0 ? "amends" : "strained", Bond.effective(d)));
            }
            if (next == null) {
                lines.add(text("all_sworn"));
            } else {
                lines.add(text("next", d.sworn + 1));
                lines.add(next.words());
                lines.add(next.quest());
                for (var c : RadiantConditions.deeds(next.condition())) {
                    lines.add(text("progress", Component.translatable("deed.stormlight_archive." + c.deed()),
                            Math.min(c.count(), d.count(c.deed(), c.ever())), c.count()));
                }
                if (next.truth()) {
                    d.failures.stream().filter(f -> !f.spoken()).forEach(f -> truths.add(Bond.failure(f)));
                }
            }
        } else if (Radiant.courting(p) != null) {
            lines.add(text("courted", Component.translatable("spren.stormlight_archive." + Radiant.courting(p).getPath())));
        } else {
            lines.add(text(d.broken.isEmpty() ? "none" : "none_after_betrayal"));
        }
        List<Component> standing = RadiantDefs.factions().entrySet().stream()
                .sorted(java.util.Comparator.comparing(e -> e.getKey().toString()))
                .map(e -> {
                    var step = Standing.nextStep(p, e.getKey());
                    int s = Standing.get(p, e.getKey());
                    return step == null ? text("standing", e.getValue().name(), s)
                            : text("standing_way_back", e.getValue().name(), s, step.text());
                }).toList();
        return new Oaths(lines, truths, standing, order == null && d.courting.isPresent(), order != null,
                ready && next != null && !next.truth(),
                !d.broken.isEmpty() && com.porcupinestudios.stormlight.world.Realms.isShadesmar(p.level()));
    }
}
