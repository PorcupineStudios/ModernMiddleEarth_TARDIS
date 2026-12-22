package com.porcupinestudios.tardisrb.creature.silurian;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** The Silurians' traffic: heat ray beams to draw, and the talk screen's state and choices. */
public final class SilurianNet {
    /** Set by the client. */
    public static Consumer<Beam> beamHandler = b -> { };
    public static Consumer<Talk> talkHandler = t -> { };

    private SilurianNet() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            PayloadRegistrar r = event.registrar("1");
            r.playToClient(Beam.TYPE, Beam.CODEC, (p, ctx) -> ctx.enqueueWork(() -> beamHandler.accept(p)));
            r.playToClient(Talk.TYPE, Talk.CODEC, (p, ctx) -> ctx.enqueueWork(() -> talkHandler.accept(p)));
            r.playToServer(Choose.TYPE, Choose.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    SilurianTalk.choose(sp, p);
                }
            }));
        });
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, Vec3> VEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Vec3::x, ByteBufCodecs.DOUBLE, Vec3::y, ByteBufCodecs.DOUBLE, Vec3::z, Vec3::new);

    public record Beam(Vec3 from, Vec3 to) implements CustomPacketPayload {
        public static final Type<Beam> TYPE = new Type<>(TardisRB.id("silurian_beam"));
        static final StreamCodec<RegistryFriendlyByteBuf, Beam> CODEC =
                StreamCodec.composite(VEC, Beam::from, VEC, Beam::to, Beam::new);

        @Override
        public Type<Beam> type() {
            return TYPE;
        }
    }

    /**
     * What an elder's screen shows. {@code allowed}: a bit per {@link SilurianTalk.Choice} that can be taken now;
     * {@code needs}: the standing each wants.
     */
    public record Talk(int elder, int phase, int standing, boolean treaty, int allowed, java.util.List<Integer> needs,
            String line) implements CustomPacketPayload {
        public static final Type<Talk> TYPE = new Type<>(TardisRB.id("silurian_talk"));
        static final StreamCodec<RegistryFriendlyByteBuf, Talk> CODEC = StreamCodec.of((buf, t) -> {
            buf.writeVarInt(t.elder);
            buf.writeVarInt(t.phase);
            buf.writeVarInt(t.standing);
            buf.writeBoolean(t.treaty);
            buf.writeVarInt(t.allowed);
            buf.writeCollection(t.needs, net.minecraft.network.FriendlyByteBuf::writeVarInt);
            buf.writeUtf(t.line);
        }, buf -> new Talk(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(),
                buf.readList(net.minecraft.network.FriendlyByteBuf::readVarInt), buf.readUtf()));

        @Override
        public Type<Talk> type() {
            return TYPE;
        }
    }

    public record Choose(int elder, int choice) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(TardisRB.id("silurian_choose"));
        static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Choose::elder, ByteBufCodecs.VAR_INT, Choose::choice, Choose::new);

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }
}
