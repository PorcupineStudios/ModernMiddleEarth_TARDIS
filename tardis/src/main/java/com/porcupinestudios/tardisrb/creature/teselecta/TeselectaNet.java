package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.disguise.Disguise;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** The pilot's orders to the machine, and what it shows them: a scan's result, the wardrobe. */
public final class TeselectaNet {
    /** What a pilot can ask for; {@code arg} is a shape's place for the wardrobe's. */
    public enum Order {
        SCAN, TOGGLE, BEAM, MINIATURISE, SPEAK, WARDROBE, SHAPE, FORGET, AUTOPILOT
    }

    /** Set by the client. */
    public static Consumer<Readout> onReadout = r -> {};
    public static Consumer<Chair> onChair = c -> {};
    public static Consumer<Wardrobe> onWardrobe = w -> {};

    private TeselectaNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            PayloadRegistrar r = e.registrar("1");
            r.playToServer(Command.TYPE, Command.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) {
                    obey(player, p.order(), p.arg());
                }
            }));
            r.playToServer(Drive.TYPE, Drive.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) {
                    Conn.orders(player, p);
                }
            }));
            r.playToClient(Chair.TYPE, Chair.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onChair.accept(p)));
            r.playToClient(Readout.TYPE, Readout.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onReadout.accept(p)));
            r.playToClient(Tuning.TYPE, Tuning.CODEC, (p, ctx) -> ctx.enqueueWork(() -> TeselectaTuning.set(
                    com.google.gson.JsonParser.parseString(p.json()).getAsJsonObject())));
            r.playToClient(Wardrobe.TYPE, Wardrobe.CODEC, (p, ctx) -> ctx.enqueueWork(() -> onWardrobe.accept(p)));
        });
    }

    /** Carries out an order from the pilot, or from one of its people aboard for the wardrobe's orders. */
    static void obey(ServerPlayer player, Order order, int arg) {
        boolean pilot = player.getVehicle() instanceof Teselecta;
        Teselecta m = pilot ? (Teselecta) player.getVehicle()
                : Fleet.at(player.level(), player.blockPosition()).flatMap(v -> v.machine(player.server))
                        .filter(x -> x.crew() == Teselecta.Crew.OWNED && x.allows(player) || player.isCreative())
                        .orElse(null);
        if (m == null || m.offline() || pilot && m.getControllingPassenger() != player) {
            return;
        }
        switch (order) {
            case SHAPE -> m.shiftTo(arg, player);
            case FORGET -> {
                m.forget(arg);
                openWardrobe(player, m);
            }
            case AUTOPILOT -> {
                m.setAutopilot(m.autopilot().next());
                openWardrobe(player, m);
            }
            case WARDROBE -> openWardrobe(player, m);
            default -> {
                if (pilot || Conn.seated(player)) {
                    fly(player, m, order);
                }
            }
        }
    }

    static void fly(ServerPlayer pilot, Teselecta m, Order order) {
        TeselectaTuning t = TeselectaTuning.get();
        switch (order) {
            case TOGGLE -> m.toggleShape(pilot);
            case SPEAK -> m.speak();
            case SCAN -> aim(pilot, m, t.shape().scanRange(), l -> m.startScan(l, pilot));
            case MINIATURISE -> aim(pilot, m, t.weapons().shrinkRange(), l -> m.miniaturise(l, pilot));
            case BEAM -> {
                LivingEntity l = m.aimed(eyes(pilot, m), t.weapons().beamRange());
                if (l != null) {
                    m.beam(l);
                }
            }
            default -> { }
        }
    }

    /** Whose eyes do the aiming: the pilot's, or from the bridge the machine's own. */
    private static LivingEntity eyes(ServerPlayer by, Teselecta m) {
        return by.getVehicle() == m ? by : m;
    }

    private static void aim(ServerPlayer pilot, Teselecta m, double range, Consumer<LivingEntity> then) {
        LivingEntity l = m.aimed(eyes(pilot, m), range);
        if (l == null) {
            Teselecta.tell(pilot, "teselecta.no_target");
        } else {
            then.accept(l);
        }
    }

    static void sendReadout(ServerPlayer to, List<Component> lines) {
        if (to.getVehicle() instanceof Teselecta || Conn.seated(to)) {
            PacketDistributor.sendToPlayer(to, new Readout(lines));
        } else {
            lines.forEach(l -> to.displayClientMessage(l, false)); // at a panel: no visor to show it
        }
    }

    static void openWardrobe(ServerPlayer to, Teselecta m) {
        PacketDistributor.sendToPlayer(to, new Wardrobe(m.shapes(), m.autopilot().ordinal()));
    }

    static void sendTuning(ServerPlayer to) {
        PacketDistributor.sendToPlayer(to, new Tuning(TeselectaTuning.source()));
    }

    /** tuning.json as the server has it. */
    public record Tuning(String json) implements CustomPacketPayload {
        public static final Type<Tuning> TYPE = new Type<>(TardisRB.id("teselecta_tuning"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Tuning> CODEC =
                ByteBufCodecs.STRING_UTF8.<RegistryFriendlyByteBuf>cast().map(Tuning::new, Tuning::json);

        @Override
        public Type<Tuning> type() {
            return TYPE;
        }
    }

    /** Into or out of the captain's chair; {@code manned}: {@link Conn#manned}. */
    public record Chair(boolean on, int manned) implements CustomPacketPayload {
        public static final Type<Chair> TYPE = new Type<>(TardisRB.id("teselecta_chair"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Chair> CODEC = StreamCodec.of((b, p) -> {
            b.writeBoolean(p.on);
            b.writeVarInt(p.manned);
        }, b -> new Chair(b.readBoolean(), b.readVarInt()));

        @Override
        public Type<Chair> type() {
            return TYPE;
        }
    }

    /**
     * The captain's orders this tick, from the chair. {@code flags}: jump, run, use, hit, let go, looking (not at a
     * panel), leave.
     */
    public record Drive(int ahead, int turn, float yaw, float pitch, int flags) implements CustomPacketPayload {
        public static final Type<Drive> TYPE = new Type<>(TardisRB.id("teselecta_drive"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Drive> CODEC = StreamCodec.of((b, p) -> {
            b.writeByte(p.ahead);
            b.writeByte(p.turn);
            b.writeFloat(p.yaw);
            b.writeFloat(p.pitch);
            b.writeByte(p.flags);
        }, b -> new Drive(b.readByte(), b.readByte(), b.readFloat(), b.readFloat(), b.readByte()));

        public static int flags(boolean... on) {
            int f = 0;
            for (int i = 0; i < on.length; i++) {
                f |= on[i] ? 1 << i : 0;
            }
            return f;
        }

        boolean jump() {
            return (flags & 1) != 0;
        }

        boolean run() {
            return (flags & 2) != 0;
        }

        boolean use() {
            return (flags & 4) != 0;
        }

        boolean hit() {
            return (flags & 8) != 0;
        }

        boolean letGo() {
            return (flags & 16) != 0;
        }

        boolean looking() {
            return (flags & 32) != 0;
        }

        boolean leave() {
            return (flags & 64) != 0;
        }

        @Override
        public Type<Drive> type() {
            return TYPE;
        }
    }

    public record Command(Order order, int arg) implements CustomPacketPayload {
        public static final Type<Command> TYPE = new Type<>(TardisRB.id("teselecta_order"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Command> CODEC = StreamCodec.of((b, p) -> {
            b.writeEnum(p.order);
            b.writeVarInt(p.arg);
        }, b -> new Command(b.readEnum(Order.class), b.readVarInt()));

        @Override
        public Type<Command> type() {
            return TYPE;
        }
    }

    public record Readout(List<Component> lines) implements CustomPacketPayload {
        public static final Type<Readout> TYPE = new Type<>(TardisRB.id("teselecta_readout"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Readout> CODEC =
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(64)).map(Readout::new, Readout::lines);

        @Override
        public Type<Readout> type() {
            return TYPE;
        }
    }

    public record Wardrobe(List<Disguise> shapes, int autopilot) implements CustomPacketPayload {
        public static final Type<Wardrobe> TYPE = new Type<>(TardisRB.id("teselecta_wardrobe"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Wardrobe> CODEC = StreamCodec.composite(
                Disguise.STREAM_CODEC.apply(ByteBufCodecs.list()), Wardrobe::shapes,
                ByteBufCodecs.VAR_INT, Wardrobe::autopilot, Wardrobe::new);

        @Override
        public Type<Wardrobe> type() {
            return TYPE;
        }
    }
}
