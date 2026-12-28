package com.porcupinestudios.tardisrb.net;

import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.Customs;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.wiring.Bus;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity;
import com.porcupinestudios.tardisrb.wiring.DisplayBlockEntity;
import com.porcupinestudios.tardisrb.wiring.End;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlock;
import com.porcupinestudios.tardisrb.wiring.LogicPanelBlockEntity;
import com.porcupinestudios.tardisrb.wiring.Wire;
import com.porcupinestudios.tardisrb.wiring.WireNet;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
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

    private static final StreamCodec<ByteBuf, End> END = StreamCodec.composite(BlockPos.STREAM_CODEC, End::pos,
            ByteBufCodecs.stringUtf8(64), End::port, End::new);

    /** Set by the client. */
    public static Consumer<Open> openHandler = p -> { };
    public static Consumer<Wires> wiresHandler = p -> { };
    public static Consumer<Values> valuesHandler = p -> { };
    public static Consumer<Panel> panelHandler = p -> { };
    public static Consumer<Screens> screensHandler = p -> { };
    public static Consumer<OpenControl> controlHandler = p -> { };
    public static Consumer<Choices> choicesHandler = p -> { };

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

    /** What a player does to a console in its editor. {@code line} is a line or a label's number, as {@code op} needs. */
    public record Desk(BlockPos pos, Op op, int line, double x, double y, double size, int color, String text)
            implements CustomPacketPayload {
        public enum Op {
            /** Fits control number {@code line} from the player's inventory on slot x, y. */
            FIT,
            MOVE, LABEL, UNLABEL,
            /** {@code color} is the outlet ({@code DeskBlockEntity.outlet}) or the side. */
            OUTLET, OUTLETS, EXIT
        }

        public static final Type<Desk> TYPE = new Type<>(TardisRB.id("console_edit"));
        static final StreamCodec<ByteBuf, Desk> CODEC = StreamCodec.of((buf, d) -> {
            BlockPos.STREAM_CODEC.encode(buf, d.pos);
            buf.writeByte(d.op.ordinal());
            ByteBufCodecs.VAR_INT.encode(buf, d.line);
            buf.writeDouble(d.x).writeDouble(d.y).writeDouble(d.size);
            ByteBufCodecs.VAR_INT.encode(buf, d.color);
            ByteBufCodecs.stringUtf8(Circuit.LABEL).encode(buf, d.text);
        }, buf -> new Desk(BlockPos.STREAM_CODEC.decode(buf), Op.values()[Math.floorMod(buf.readByte(), Op.values().length)],
                ByteBufCodecs.VAR_INT.decode(buf), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.stringUtf8(Circuit.LABEL).decode(buf)));

        public Desk(BlockPos pos, Op op, int line, double x, double y) {
            this(pos, op, line, x, y, 0, 0, "");
        }

        @Override
        public Type<Desk> type() {
            return TYPE;
        }

        private void run(ServerPlayer player, DeskBlockEntity d) {
            switch (op) {
                case FIT -> d.fit(player, line, (int) x, (int) y);
                case MOVE -> d.move(line, (int) x, (int) y);
                case LABEL -> d.label(line, new DeskBlockEntity.Label(x, y, size, color, text));
                case UNLABEL -> d.label(line, null);
                case OUTLET -> d.outlet(line, color);
                case OUTLETS -> d.outlets(color);
                case EXIT -> d.exit(color);
            }
        }
    }

    /** Asks what a line could be joined to; with {@code other}, joins it to that first, or takes that off. */
    public record Join(BlockPos pos, int line, java.util.Optional<End> other) implements CustomPacketPayload {
        public static final Type<Join> TYPE = new Type<>(TardisRB.id("line_join"));
        static final StreamCodec<ByteBuf, Join> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Join::pos,
                ByteBufCodecs.VAR_INT, Join::line, ByteBufCodecs.optional(END), Join::other, Join::new);

        @Override
        public Type<Join> type() {
            return TYPE;
        }

        private void run(ServerPlayer player, DeskBlockEntity d) {
            End mine = d.end(line);
            if (mine != null) {
                WireNet net = WireNet.get(player.serverLevel());
                java.util.Optional<net.minecraft.network.chat.Component> problem = other.flatMap(o -> net.choose(
                        player.serverLevel(), mine, o));
                PacketDistributor.sendToPlayer(player, new Choices(pos, line, net.choices(player.serverLevel(), mine),
                        problem));
            }
        }
    }

    /** What a line on a console could be joined to, and what stopped the last try. */
    public record Choices(BlockPos pos, int line, List<WireNet.Choice> all,
            java.util.Optional<net.minecraft.network.chat.Component> problem) implements CustomPacketPayload {
        public static final Type<Choices> TYPE = new Type<>(TardisRB.id("line_choices"));
        private static final StreamCodec<RegistryFriendlyByteBuf, WireNet.Choice> ONE = StreamCodec.composite(
                END, WireNet.Choice::end, ComponentSerialization.STREAM_CODEC, WireNet.Choice::machine,
                ComponentSerialization.STREAM_CODEC, WireNet.Choice::name, ByteBufCodecs.BOOL, WireNet.Choice::on,
                ByteBufCodecs.BOOL, WireNet.Choice::taken, WireNet.Choice::new);
        static final StreamCodec<RegistryFriendlyByteBuf, Choices> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC,
                Choices::pos, ByteBufCodecs.VAR_INT, Choices::line, ONE.apply(ByteBufCodecs.list()), Choices::all,
                ByteBufCodecs.optional(ComponentSerialization.STREAM_CODEC), Choices::problem, Choices::new);

        @Override
        public Type<Choices> type() {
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

    /** Values that changed on screens: for each screen block its lines and what they show now. */
    public record Screens(Map<BlockPos, Map<Integer, Double>> all) implements CustomPacketPayload {
        public static final Type<Screens> TYPE = new Type<>(TardisRB.id("display_values"));
        static final StreamCodec<ByteBuf, Screens> CODEC = ByteBufCodecs.<ByteBuf, BlockPos, Map<Integer, Double>,
                Map<BlockPos, Map<Integer, Double>>>map(HashMap::new, BlockPos.STREAM_CODEC, ByteBufCodecs.map(HashMap::new,
                        ByteBufCodecs.VAR_INT, ByteBufCodecs.DOUBLE)).map(Screens::new, Screens::all);

        @Override
        public Type<Screens> type() {
            return TYPE;
        }
    }

    /** The longest path to a node inside others: an id and a "/" for each. */
    private static final int PATH = 12 * (Customs.DEPTH + 1);
    /** What a sent circuit may unpack to, so that a small packet can't fill the server's memory. */
    private static final int UNPACKED = 4 << 20;

    /**
     * A whole circuit, packed small: a player's client may send at most 32 KB at once, and a big board with custom nodes in
     * it is more than that as it is.
     */
    private static final StreamCodec<ByteBuf, Circuit> CIRCUIT = ByteBufCodecs.byteArray(30000).map(b -> {
        try {
            Tag t = NbtIo.readCompressed(new ByteArrayInputStream(b), NbtAccounter.create(UNPACKED)).get("c");
            return Circuit.CODEC.parse(NbtOps.INSTANCE, t).getOrThrow(DecoderException::new);
        } catch (IOException | RuntimeException e) {
            throw new DecoderException("not a circuit", e);
        }
    }, c -> {
        try {
            CompoundTag t = new CompoundTag();
            t.put("c", Circuit.CODEC.encodeStart(NbtOps.INSTANCE, c).getOrThrow());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NbtIo.writeCompressed(t, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new EncoderException(e);
        }
    });

    /** Whether a circuit is small enough to be sent to the server. */
    public static boolean sendable(Circuit c) {
        ByteBuf b = Unpooled.buffer();
        try {
            CIRCUIT.encode(b, c);
            return true;
        } catch (RuntimeException e) {
            return false;
        } finally {
            b.release();
        }
    }

    /** The player's circuit for a panel. */
    public record Edit(BlockPos pos, Circuit circuit) implements CustomPacketPayload {
        public static final Type<Edit> TYPE = new Type<>(TardisRB.id("logic_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC,
                Edit::pos, CIRCUIT, Edit::circuit, Edit::new);

        @Override
        public Type<Edit> type() {
            return TYPE;
        }
    }

    /** The player has a panel's breadboard open (or closed it), looking into this memory part (0: none). */
    public record Watch(BlockPos pos, boolean open, String part) implements CustomPacketPayload {
        public static final Type<Watch> TYPE = new Type<>(TardisRB.id("logic_watch"));
        static final StreamCodec<ByteBuf, Watch> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Watch::pos,
                ByteBufCodecs.BOOL, Watch::open, ByteBufCodecs.stringUtf8(PATH), Watch::part, Watch::new);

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
        r.playToClient(Screens.TYPE, Screens.CODEC, (p, c) -> c.enqueueWork(() -> screensHandler.accept(p)));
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
        r.playToClient(Choices.TYPE, Choices.CODEC, (p, c) -> c.enqueueWork(() -> choicesHandler.accept(p)));
        r.playToServer(Desk.TYPE, Desk.CODEC, (p, c) -> c.enqueueWork(() -> {
            if (c.player() instanceof ServerPlayer sp && reaches(sp, p.pos())
                    && sp.level().getBlockEntity(p.pos()) instanceof DeskBlockEntity d) {
                p.run(sp, d);
            }
        }));
        r.playToServer(Join.TYPE, Join.CODEC, (p, c) -> c.enqueueWork(() -> {
            if (c.player() instanceof ServerPlayer sp && reaches(sp, p.pos())
                    && sp.level().getBlockEntity(p.pos()) instanceof DeskBlockEntity d) {
                p.run(sp, d);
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
        be.watch(player, true, "");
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

    public static void sendScreens(ServerPlayer player, Map<BlockPos, Map<Integer, Double>> all) {
        PacketDistributor.sendToPlayer(player, new Screens(all));
    }

    public static void sendPanel(ServerPlayer player, BlockPos pos, double[] values, double[] memory) {
        PacketDistributor.sendToPlayer(player, new Panel(pos, values, memory));
    }
}
