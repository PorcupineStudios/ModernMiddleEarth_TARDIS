package com.porcupinestudios.tardisrb.net;

import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.tardisrb.TardisRB;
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

    private WiringNet() {}

    public record Open(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(TardisRB.id("logic_open"));
        static final StreamCodec<ByteBuf, Open> CODEC = BlockPos.STREAM_CODEC.map(Open::new, Open::pos);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Wires laid (or changed) and wires gone; {@code all} means these are the world's only wires. */
    public record Wires(boolean all, List<Wire> laid, List<Integer> gone) implements CustomPacketPayload {
        public static final Type<Wires> TYPE = new Type<>(TardisRB.id("wires"));
        static final StreamCodec<RegistryFriendlyByteBuf, Wires> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Wires::all,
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

    private static LogicPanelBlockEntity near(ServerPlayer player, BlockPos pos) {
        return player.level().isLoaded(pos) && player.canInteractWithBlock(pos, REACH)
                ? LogicPanelBlock.board(player.level(), pos) : null;
    }

    // ------------------------------------------------------------------ sending

    public static void open(ServerPlayer player, LogicPanelBlockEntity be) {
        be.watch(player, true, 0);
        PacketDistributor.sendToPlayer(player, new Open(be.getBlockPos()));
    }

    public static void sendWires(ServerPlayer player, boolean all, List<Wire> laid, List<Integer> gone) {
        PacketDistributor.sendToPlayer(player, new Wires(all, laid, gone));
    }

    public static void sendWires(ServerLevel level, List<Wire> laid, List<Integer> gone) {
        PacketDistributor.sendToPlayersInDimension(level, new Wires(false, laid, gone));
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
