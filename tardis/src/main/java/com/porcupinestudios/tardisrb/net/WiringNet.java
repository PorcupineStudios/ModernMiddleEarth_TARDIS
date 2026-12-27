package com.porcupinestudios.tardisrb.net;

import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.wiring.Bus;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity;
import com.porcupinestudios.tardisrb.wiring.DisplayBlockEntity;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlock;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlockEntity;
import com.porcupinestudios.tardisrb.wiring.Wire;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Wiring between server and client: the wires of the world a player is in and what they carry, a logic panel's live
 * values, opening its breadboard and the circuits players send back.
 */
public final class WiringNet {
    private static final double REACH = 10;
    private static final int LISTED = 4096;

    private static final StreamCodec<ByteBuf, double[]> DOUBLES = new StreamCodec<>() {
        @Override
        public double[] decode(ByteBuf buf) {
            int n = net.minecraft.network.VarInt.read(buf);
            if (n < 0 || n > LISTED) {
                throw new io.netty.handler.codec.DecoderException("Too many values: " + n);
            }
            double[] v = new double[n];
            for (int i = 0; i < n; i++) {
                v[i] = buf.readDouble();
            }
            return v;
        }

        @Override
        public void encode(ByteBuf buf, double[] v) {
            net.minecraft.network.VarInt.write(buf, v.length);
            for (double d : v) {
                buf.writeDouble(d);
            }
        }
    };

    /** Set by the client. */
    public static Consumer<Open> openHandler = p -> { };
    public static Consumer<Wires> wiresHandler = p -> { };
    public static Consumer<Values> valuesHandler = p -> { };
    public static Consumer<Panel> panelHandler = p -> { };
    public static Consumer<OpenControl> controlHandler = p -> { };

    private WiringNet() {}

    public record Open(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(TardisRB.id("logic_open"));
        static final StreamCodec<ByteBuf, Open> CODEC = BlockPos.STREAM_CODEC.map(Open::new, Open::pos);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Opens what a control on a console, or a value on a screen, is called and how it looks. */
    public record OpenControl(BlockPos pos, int line) implements CustomPacketPayload {
        public static final Type<OpenControl> TYPE = new Type<>(TardisRB.id("control_open"));
        static final StreamCodec<ByteBuf, OpenControl> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC,
                OpenControl::pos, ByteBufCodecs.VAR_INT, OpenControl::line, OpenControl::new);

        @Override
        public Type<OpenControl> type() {
            return TYPE;
        }
    }

    /** A player's name and colour for a control or a value, or that it should come off. */
    public record Label(BlockPos pos, int line, String name, int color, boolean off) implements CustomPacketPayload {
        public static final Type<Label> TYPE = new Type<>(TardisRB.id("control_label"));
        static final StreamCodec<ByteBuf, Label> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Label::pos,
                ByteBufCodecs.VAR_INT, Label::line, ByteBufCodecs.stringUtf8(Circuit.LABEL), Label::name,
                ByteBufCodecs.VAR_INT, Label::color, ByteBufCodecs.BOOL, Label::off, Label::new);

        @Override
        public Type<Label> type() {
            return TYPE;
        }
    }

    /** How a value on a screen is shown: its style and {@code range}, from, to and where it warns (or not a number). */
    public record Look(BlockPos pos, int line, int style, double[] range) implements CustomPacketPayload {
        public static final Type<Look> TYPE = new Type<>(TardisRB.id("display_look"));
        static final StreamCodec<ByteBuf, Look> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Look::pos,
                ByteBufCodecs.VAR_INT, Look::line, ByteBufCodecs.VAR_INT, Look::style, DOUBLES, Look::range, Look::new);

        @Override
        public Type<Look> type() {
            return TYPE;
        }
    }

    /** Wires and buses laid (or changed) and gone; {@code all} means these are the world's only ones. */
    public record Wires(boolean all, List<Bus> buses, List<Wire> laid, List<Integer> gone) implements CustomPacketPayload {
        public static final Type<Wires> TYPE = new Type<>(TardisRB.id("wires"));
        static final StreamCodec<RegistryFriendlyByteBuf, Wires> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Wires::all,
                ByteBufCodecs.fromCodecWithRegistries(Bus.CODEC).apply(ByteBufCodecs.list()), Wires::buses,
                ByteBufCodecs.fromCodecWithRegistries(Wire.CODEC).apply(ByteBufCodecs.list()), Wires::laid,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), Wires::gone, Wires::new);

        @Override
        public Type<Wires> type() {
            return TYPE;
        }
    }

    public record Values(List<Integer> ids, double[] values) implements CustomPacketPayload {
        public static final Type<Values> TYPE = new Type<>(TardisRB.id("wire_values"));
        static final StreamCodec<ByteBuf, Values> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), Values::ids, DOUBLES, Values::values, Values::new);

        @Override
        public Type<Values> type() {
            return TYPE;
        }
    }

    /** A panel's values ({@code Board.values}) and what is in the memory the player is looking into. */
    public record Panel(BlockPos pos, double[] values, double[] memory) implements CustomPacketPayload {
        public static final Type<Panel> TYPE = new Type<>(TardisRB.id("logic_values"));
        static final StreamCodec<ByteBuf, Panel> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Panel::pos,
                DOUBLES, Panel::values, DOUBLES, Panel::memory, Panel::new);

        @Override
        public Type<Panel> type() {
            return TYPE;
        }
    }

    /** The player's circuit for a panel. */
    public record Edit(BlockPos pos, Circuit circuit) implements CustomPacketPayload {
        public static final Type<Edit> TYPE = new Type<>(TardisRB.id("logic_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC,
                Edit::pos, ByteBufCodecs.fromCodecWithRegistries(Circuit.CODEC), Edit::circuit, Edit::new);

        @Override
        public Type<Edit> type() {
            return TYPE;
        }
    }

    /** The player has a panel's breadboard open (or closed it), looking into this memory part (0: none). */
    public record Watch(BlockPos pos, boolean open, int part) implements CustomPacketPayload {
        public static final Type<Watch> TYPE = new Type<>(TardisRB.id("logic_watch"));
        static final StreamCodec<ByteBuf, Watch> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Watch::pos,
                ByteBufCodecs.BOOL, Watch::open, ByteBufCodecs.VAR_INT, Watch::part, Watch::new);

        @Override
        public Type<Watch> type() {
            return TYPE;
        }
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(WiringNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(Open.TYPE, Open.CODEC, (p, c) -> c.enqueueWork(() -> openHandler.accept(p)));
        r.playToClient(Wires.TYPE, Wires.CODEC, (p, c) -> c.enqueueWork(() -> wiresHandler.accept(p)));
        r.playToClient(Values.TYPE, Values.CODEC, (p, c) -> c.enqueueWork(() -> valuesHandler.accept(p)));
        r.playToClient(Panel.TYPE, Panel.CODEC, (p, c) -> c.enqueueWork(() -> panelHandler.accept(p)));
        r.playToClient(OpenControl.TYPE, OpenControl.CODEC, (p, c) -> c.enqueueWork(() -> controlHandler.accept(p)));
        r.playToServer(Label.TYPE, Label.CODEC, (p, c) -> c.enqueueWork(() -> {
            if (c.player() instanceof ServerPlayer sp && reaches(sp, p.pos())) {
                if (sp.level().getBlockEntity(p.pos()) instanceof DeskBlockEntity d) {
                    d.edit(sp, p.line(), p.name(), p.color(), p.off());
                } else if (sp.level().getBlockEntity(p.pos()) instanceof DisplayBlockEntity d) {
                    d.edit(p.line(), p.name(), p.color(), p.off());
                }
            }
        }));
        r.playToServer(Look.TYPE, Look.CODEC, (p, c) -> c.enqueueWork(() -> {
            if (c.player() instanceof ServerPlayer sp && reaches(sp, p.pos()) && p.range().length == 3 && p.style() >= 0
                    && p.style() < DisplayBlockEntity.Style.values().length
                    && sp.level().getBlockEntity(p.pos()) instanceof DisplayBlockEntity d) {
                d.look(p.line(), DisplayBlockEntity.Style.values()[p.style()], p.range()[0], p.range()[1], p.range()[2]);
            }
        }));
        r.playToServer(Edit.TYPE, Edit.CODEC, (p, c) -> c.enqueueWork(() -> {
            LogicPanelBlockEntity be = c.player() instanceof ServerPlayer sp ? near(sp, p.pos()) : null;
            if (be != null && c.player().mayBuild() && !c.player().isSpectator()) {
                be.edit(p.circuit());
            }
        }));
        r.playToServer(Watch.TYPE, Watch.CODEC, (p, c) -> c.enqueueWork(() -> {
            LogicPanelBlockEntity be = c.player() instanceof ServerPlayer sp ? near(sp, p.pos()) : null;
            if (be != null) {
                be.watch((ServerPlayer) c.player(), p.open(), p.part());
            }
        }));
    }

    /** Whether a player may change what stands there; a joined screen's block can be some way from where they aim. */
    private static boolean reaches(ServerPlayer player, BlockPos pos) {
        return player.level().isLoaded(pos) && player.canInteractWithBlock(pos, REACH) && player.mayBuild()
                && !player.isSpectator();
    }

    private static LogicPanelBlockEntity near(ServerPlayer player, BlockPos pos) {
        return player.level().isLoaded(pos) && player.canInteractWithBlock(pos, REACH)
                ? LogicPanelBlock.board(player.level(), pos) : null;
    }

    // ------------------------------------------------------------------ sending

    public static void open(ServerPlayer player, LogicPanelBlockEntity be) {
        be.watch(player, true, 0);
        PacketDistributor.sendToPlayer(player, new Open(be.getBlockPos()));
    }

    public static void openControl(ServerPlayer player, BlockPos pos, int line) {
        PacketDistributor.sendToPlayer(player, new OpenControl(pos, line));
    }

    public static void sendWires(ServerPlayer player, boolean all, List<Bus> buses, List<Wire> laid,
            List<Integer> gone) {
        PacketDistributor.sendToPlayer(player, new Wires(all, buses, laid, gone));
    }

    public static void sendWires(ServerLevel level, List<Wire> laid, List<Integer> gone) {
        sendWires(level, List.of(), laid, gone);
    }

    public static void sendWires(ServerLevel level, List<Bus> buses, List<Wire> laid, List<Integer> gone) {
        PacketDistributor.sendToPlayersInDimension(level, new Wires(false, buses, laid, gone));
    }

    private static Values values(Map<Integer, Double> now) {
        List<Integer> ids = now.keySet().stream().limit(LISTED).toList();
        return new Values(ids, ids.stream().mapToDouble(now::get).toArray());
    }

    public static void sendValues(ServerPlayer player, Map<Integer, Double> now) {
        PacketDistributor.sendToPlayer(player, values(now));
    }

    public static void sendValues(ServerLevel level, Map<Integer, Double> now) {
        if (!level.players().isEmpty()) {
            PacketDistributor.sendToPlayersInDimension(level, values(now));
        }
    }

    public static void sendPanel(ServerPlayer player, BlockPos pos, double[] values, double[] memory) {
        PacketDistributor.sendToPlayer(player, new Panel(pos, values, memory));
    }
}
