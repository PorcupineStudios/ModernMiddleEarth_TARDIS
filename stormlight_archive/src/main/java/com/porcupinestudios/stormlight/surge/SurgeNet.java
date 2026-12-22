package com.porcupinestudios.stormlight.surge;

import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The Surges' packets. The client sends keys only ({@link Use}, {@link Cycle}, {@link Boost}, {@link Taps}); the server
 * decides, pays and answers with what each client must show or move by. Client handlers are set by client setup
 * ({@link #client}), so common code never names a client class.
 */
public final class SurgeNet {
    /** What the client does with what the server says. */
    public interface Client {
        void loadout(Loadout p);

        void active(Active p);

        void fields(Fields p);

        void seen(Seen p);

        void tumble(Tumble p);

        void boosted(Boosted p);

        void rhythm(Rhythm p);

        void foresight(Foresight p);
    }

    public static Client client;

    private SurgeNet() {}

    /** Slot key pressed or let go; {@link #STOP} lets every running Surge go. */
    public record Use(int slot, boolean down) implements CustomPacketPayload {
        public static final int STOP = -1;
        public static final Type<Use> TYPE = named("surge_use");
        public static final StreamCodec<FriendlyByteBuf, Use> CODEC = StreamCodec.ofMember(
                (p, b) -> b.writeByte(p.slot).writeBoolean(p.down), b -> new Use(b.readByte(), b.readBoolean()));

        @Override
        public Type<Use> type() {
            return TYPE;
        }
    }

    /** Steps a slot's Surge to another mode. */
    public record Cycle(int slot, int by) implements CustomPacketPayload {
        public static final Type<Cycle> TYPE = named("surge_cycle");
        public static final StreamCodec<FriendlyByteBuf, Cycle> CODEC = StreamCodec.ofMember(
                (p, b) -> b.writeByte(p.slot).writeByte(p.by), b -> new Cycle(b.readByte(), b.readByte()));

        @Override
        public Type<Cycle> type() {
            return TYPE;
        }
    }

    /** Asks for a push while sliding. */
    public record Boost() implements CustomPacketPayload {
        public static final Type<Boost> TYPE = named("surge_boost");
        public static final StreamCodec<FriendlyByteBuf, Boost> CODEC = StreamCodec.unit(new Boost());

        @Override
        public Type<Boost> type() {
            return TYPE;
        }
    }

    /** The rhythm played: when each tap came, in tenths of a tick since it began. */
    public record Taps(int session, List<Integer> taps) implements CustomPacketPayload {
        private static final int MOST = 128;
        public static final Type<Taps> TYPE = named("surge_taps");
        public static final StreamCodec<FriendlyByteBuf, Taps> CODEC = StreamCodec.ofMember((p, b) -> {
            b.writeVarInt(p.session);
            b.writeVarInt(p.taps.size());
            p.taps.forEach(b::writeVarInt);
        }, b -> {
            int session = b.readVarInt();
            int n = Math.min(MOST, b.readVarInt());
            List<Integer> taps = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                taps.add(b.readVarInt());
            }
            return new Taps(session, taps);
        });

        @Override
        public Type<Taps> type() {
            return TYPE;
        }
    }

    /** One Surge the player holds, for their keys, their HUD and their movement. */
    public record Entry(Surge surge, String mode, String tier) {}

    public record Loadout(List<Entry> entries) implements CustomPacketPayload {
        public static final Type<Loadout> TYPE = named("surge_loadout");
        public static final StreamCodec<FriendlyByteBuf, Loadout> CODEC = StreamCodec.ofMember((p, b) ->
                b.writeCollection(p.entries, (o, e) -> {
                    o.writeEnum(e.surge());
                    o.writeUtf(e.mode());
                    o.writeUtf(e.tier());
                }), b -> new Loadout(b.readList(i -> new Entry(i.readEnum(Surge.class), i.readUtf(), i.readUtf()))));

        @Override
        public Type<Loadout> type() {
            return TYPE;
        }
    }

    /** How a player moves by their Surges now: sent to them and to everyone who sees them. */
    public record Active(int entity, Vec3 lash, int lashings, boolean sliding, boolean sight) implements CustomPacketPayload {
        public static final Type<Active> TYPE = named("surge_active");
        public static final StreamCodec<FriendlyByteBuf, Active> CODEC = StreamCodec.ofMember((p, b) -> {
            b.writeVarInt(p.entity);
            b.writeVec3(p.lash);
            b.writeVarInt(p.lashings);
            b.writeBoolean(p.sliding);
            b.writeBoolean(p.sight);
        }, b -> new Active(b.readVarInt(), b.readVec3(), b.readVarInt(), b.readBoolean(), b.readBoolean()));

        @Override
        public Type<Active> type() {
            return TYPE;
        }
    }

    /** Fields begun and ended in a level ({@code reset}: these are all of them). */
    public record Fields(ResourceKey<Level> level, boolean reset, List<SurgeField> begun, List<Integer> ended)
            implements CustomPacketPayload {
        public static final Type<Fields> TYPE = named("surge_fields");
        public static final StreamCodec<FriendlyByteBuf, Fields> CODEC = StreamCodec.ofMember((p, b) -> {
            b.writeResourceKey(p.level);
            b.writeBoolean(p.reset);
            b.writeCollection(p.begun, (o, f) -> {
                o.writeVarInt(f.id());
                o.writeEnum(f.kind());
                o.writeDouble(f.box().minX);
                o.writeDouble(f.box().minY);
                o.writeDouble(f.box().minZ);
                o.writeDouble(f.box().maxX);
                o.writeDouble(f.box().maxY);
                o.writeDouble(f.box().maxZ);
                o.writeBlockPos(f.pos());
                o.writeVarLong(f.until());
                o.writeUUID(f.owner());
                o.writeDouble(f.strength());
                o.writeVarInt(Block.getId(f.look()));
            });
            b.writeCollection(p.ended, FriendlyByteBuf::writeVarInt);
        }, b -> new Fields(b.readResourceKey(Registries.DIMENSION), b.readBoolean(), b.readList(i -> new SurgeField(
                i.readVarInt(), i.readEnum(SurgeField.Kind.class),
                new AABB(i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble()),
                i.readBlockPos(), i.readVarLong(), i.readUUID(), i.readDouble(), Block.stateById(i.readVarInt()))),
                b.readList(FriendlyByteBuf::readVarInt)));

        @Override
        public Type<Fields> type() {
            return TYPE;
        }
    }

    /** What a Truthwatcher's sight shows: creatures (and which of their parts), and unopened loot. */
    public record Seen(List<Mark> marks, List<BlockPos> loot, int ticks) implements CustomPacketPayload {
        public enum Kind { INVISIBLE, WEAK_POINT, ILLUSION }

        /** {@code part}: the rig part's slot, or -1 for the whole body. */
        public record Mark(Kind kind, int entity, int part) {}

        public static final Type<Seen> TYPE = named("surge_seen");
        public static final StreamCodec<FriendlyByteBuf, Seen> CODEC = StreamCodec.ofMember((p, b) -> {
            b.writeCollection(p.marks, (o, m) -> {
                o.writeEnum(m.kind());
                o.writeVarInt(m.entity());
                o.writeVarInt(m.part() + 1);
            });
            b.writeCollection(p.loot, (o, at) -> o.writeBlockPos(at));
            b.writeVarInt(p.ticks);
        }, b -> new Seen(b.readList(i -> new Mark(i.readEnum(Kind.class), i.readVarInt(), i.readVarInt() - 1)),
                b.readList(i -> i.readBlockPos()), b.readVarInt()));

        @Override
        public Type<Seen> type() {
            return TYPE;
        }
    }

    /** A creature lost its footing: it is drawn on its side this long. */
    public record Tumble(int entity, int ticks) implements CustomPacketPayload {
        public static final Type<Tumble> TYPE = named("surge_tumble");
        public static final StreamCodec<FriendlyByteBuf, Tumble> CODEC = StreamCodec.ofMember(
                (p, b) -> b.writeVarInt(p.entity).writeVarInt(p.ticks), b -> new Tumble(b.readVarInt(), b.readVarInt()));

        @Override
        public Type<Tumble> type() {
            return TYPE;
        }
    }

    /** The push asked for was paid. */
    public record Boosted(float push) implements CustomPacketPayload {
        public static final Type<Boosted> TYPE = named("surge_boosted");
        public static final StreamCodec<FriendlyByteBuf, Boosted> CODEC = StreamCodec.ofMember(
                (p, b) -> b.writeFloat(p.push), b -> new Boosted(b.readFloat()));

        @Override
        public Type<Boosted> type() {
            return TYPE;
        }
    }

    /** A Soulcasting's rhythm to play: when its beats fall (ticks from now) and how close a tap must be. */
    public record Rhythm(int session, int slot, List<Integer> beats, float window) implements CustomPacketPayload {
        public static final Type<Rhythm> TYPE = named("surge_rhythm");
        public static final StreamCodec<FriendlyByteBuf, Rhythm> CODEC = StreamCodec.ofMember((p, b) -> {
            b.writeVarInt(p.session);
            b.writeVarInt(p.slot);
            b.writeCollection(p.beats, FriendlyByteBuf::writeVarInt);
            b.writeFloat(p.window);
        }, b -> new Rhythm(b.readVarInt(), b.readVarInt(), b.readList(FriendlyByteBuf::readVarInt), b.readFloat()));

        @Override
        public Type<Rhythm> type() {
            return TYPE;
        }
    }

    /** The next highstorm here: ticks until its wall ({@code now}: it is on), and its strength, 0 to 1. */
    public record Foresight(double ticks, float strength) implements CustomPacketPayload {
        public static final Type<Foresight> TYPE = named("surge_foresight");
        public static final StreamCodec<FriendlyByteBuf, Foresight> CODEC = StreamCodec.ofMember((p, b) -> {
            b.writeDouble(p.ticks);
            b.writeFloat(p.strength);
        }, b -> new Foresight(b.readDouble(), b.readFloat()));

        @Override
        public Type<Foresight> type() {
            return TYPE;
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String path) {
        return new CustomPacketPayload.Type<>(StormlightArchive.id(path));
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(Use.TYPE, Use.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Surges.key(sp, p.slot(), p.down());
            }
        }));
        r.playToServer(Cycle.TYPE, Cycle.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Surges.cycle(sp, p.slot(), p.by());
            }
        }));
        r.playToServer(Boost.TYPE, Boost.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Abrasion.boost(sp, Surges.state(sp));
            }
        }));
        r.playToServer(Taps.TYPE, Taps.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                Soulcasting.played(sp, Surges.state(sp), p.session(), p.taps());
            }
        }));
        r.playToClient(Loadout.TYPE, Loadout.CODEC, (p, ctx) -> ctx.enqueueWork(() -> client.loadout(p)));
        r.playToClient(Active.TYPE, Active.CODEC, (p, ctx) -> ctx.enqueueWork(() -> client.active(p)));
        r.playToClient(Fields.TYPE, Fields.CODEC, (p, ctx) -> ctx.enqueueWork(() -> client.fields(p)));
        r.playToClient(Seen.TYPE, Seen.CODEC, (p, ctx) -> ctx.enqueueWork(() -> client.seen(p)));
        r.playToClient(Tumble.TYPE, Tumble.CODEC, (p, ctx) -> ctx.enqueueWork(() -> client.tumble(p)));
        r.playToClient(Boosted.TYPE, Boosted.CODEC, (p, ctx) -> ctx.enqueueWork(() -> client.boosted(p)));
        r.playToClient(Rhythm.TYPE, Rhythm.CODEC, (p, ctx) -> ctx.enqueueWork(() -> client.rhythm(p)));
        r.playToClient(Foresight.TYPE, Foresight.CODEC, (p, ctx) -> ctx.enqueueWork(() -> client.foresight(p)));
    }

    static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) { // test players have no channel
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    static void sendToLevel(ServerLevel level, CustomPacketPayload payload) {
        for (ServerPlayer p : level.players()) {
            send(p, payload);
        }
    }
}
