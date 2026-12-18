package com.porcupinestudios.ringbearer.api.navigation;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** A big creature's path, to the clients watching it, for {@link Steering}. */
public final class PathSync {
    /** At most this many points ahead are sent (a path is re-sent when it changes). */
    static final int MAX_POINTS = 48;

    private PathSync() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(PathPayload.TYPE,
                PathPayload.CODEC, (p, ctx) -> ctx.enqueueWork(() -> receive(p))));
    }

    static void send(Mob mob, @Nullable Path path, float turn) {
        List<Vec3> points = new ArrayList<>();
        if (path != null) {
            for (int i = path.getNextNodeIndex(); i < path.getNodeCount() && points.size() < MAX_POINTS; i++) {
                // where the body's middle walks to at that node (a wide mob's isn't the node's block centre)
                points.add(path.getEntityPosAtNode(mob, i));
            }
        }
        PacketDistributor.sendToPlayersTrackingEntity(mob, new PathPayload(mob.getId(), points, turn));
    }

    private static void receive(PathPayload p) {
        if (FMLEnvironment.dist.isClient()) {
            Client.receive(p);
        }
    }

    /** Client side only (never loaded on a dedicated server). */
    private static final class Client {
        static void receive(PathPayload p) {
            var level = Minecraft.getInstance().level;
            Entity e = level == null ? null : level.getEntity(p.entity());
            if (e instanceof Mob mob) {
                Steering.of(mob).follow(p.points(), p.turn());
            }
        }
    }

    public record PathPayload(int entity, List<Vec3> points, float turn) implements CustomPacketPayload {
        public static final Type<PathPayload> TYPE = new Type<>(RingBearerApi.id("large_path"));
        private static final StreamCodec<ByteBuf, Vec3> VEC = StreamCodec.of(
                (buf, v) -> {
                    buf.writeFloat((float) v.x);
                    buf.writeFloat((float) v.y);
                    buf.writeFloat((float) v.z);
                },
                buf -> new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()));
        public static final StreamCodec<ByteBuf, PathPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, PathPayload::entity,
                VEC.apply(ByteBufCodecs.list(MAX_POINTS)), PathPayload::points,
                ByteBufCodecs.FLOAT, PathPayload::turn,
                PathPayload::new);

        @Override
        public Type<PathPayload> type() {
            return TYPE;
        }
    }
}
