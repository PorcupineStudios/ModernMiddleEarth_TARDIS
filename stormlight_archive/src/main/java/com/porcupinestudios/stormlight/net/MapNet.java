package com.porcupinestudios.stormlight.net;

import com.porcupinestudios.stormlight.SAConfig;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.PlainsOverlay;
import com.porcupinestudios.stormlight.world.Realms;
import com.porcupinestudios.stormlight.world.RosharMap;
import com.porcupinestudios.stormlight.world.ShadesmarMap;
import com.porcupinestudios.stormlight.world.ShatteredPlains;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import com.porcupinestudios.ringbearer.api.provider.MapProvider;
import com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The map screen's packets, the way LOTR's map works. The shared map key (M, the API's {@code MapKey}) asks the server,
 * which opens the map that fits where the player is: this mod's {@link MapProvider} fits on Roshar and in Shadesmar
 * and answers with where the player is and what they may do ({@link MapData}); the teleport key sends a block column
 * ({@link Teleport}). The Shattered Plains' chasms come from the world seed, which stays on the server: the server
 * sends the worked-out overlay instead, once per world and connection (it remembers whom it sent it to). The client
 * side handler is set by client setup ({@link #clientHandler}), so common code never names a screen.
 */
public final class MapNet {
    public static final int REALM_NONE = 0;
    public static final int REALM_ROSHAR = 1;
    public static final int REALM_SHADESMAR = 2;

    /** Opens the map screen; set by the client. Does nothing on a dedicated server. */
    public static Consumer<MapData> clientHandler = data -> { };

    private MapNet() {
    }

    /** Which world's plains overlay each connected player has been sent. */
    private static final java.util.Map<java.util.UUID, Integer> SENT = new java.util.concurrent.ConcurrentHashMap<>();

    public static void register(IEventBus modBus) {
        modBus.addListener(MapNet::payloads);
        modBus.addListener((RegisterProvidersEvent e) -> e.map(PROVIDER));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) ->
                        SENT.remove(e.getEntity().getUUID()));
    }

    /** Roshar's map on Roshar, Shadesmar's in Shadesmar (the screen shows the realm the player is in). */
    public static final MapProvider PROVIDER = new MapProvider() {
        @Override
        public ResourceLocation id() {
            return StormlightArchive.id("roshar");
        }

        @Override
        public Fit fit(ServerPlayer player) {
            return realm(player) == REALM_NONE ? Fit.NONE : Fit.HERE;
        }

        @Override
        public void open(ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, data(player));
        }
    };

    /** What the map shows this player now, with the plains overlay if they haven't had this world's yet. */
    public static MapData data(ServerPlayer player) {
        MapData d = data(player, SENT.getOrDefault(player.getUUID(), 0));
        if (d.plains().hasCodes()) {
            SENT.put(player.getUUID(), d.plains().seedHash());
        }
        return d;
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(Teleport.TYPE, Teleport.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                teleport(sp, p.x(), p.z());
            }
        }));
        r.playToClient(MapData.TYPE, MapData.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientHandler.accept(p)));
    }

    public static int realm(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        return Realms.isRoshar(level) ? REALM_ROSHAR : Realms.isShadesmar(level) ? REALM_SHADESMAR : REALM_NONE;
    }

    /** Whether a player may teleport by the map, as LOTR's: on Roshar or in Shadesmar, and allowed or in creative. */
    public static boolean canTeleport(ServerPlayer player) {
        return realm(player) != REALM_NONE
                && (player.hasPermissions(SAConfig.MAP_TELEPORT_LEVEL.get()) || player.isCreative());
    }

    /**
     * The map's teleport: to the top of the column at block x, z in the player's realm (the chunk is made if needed).
     * In Shadesmar the top of the bead sea counts as the top, so you land on the beads and sink in.
     */
    public static boolean teleport(ServerPlayer player, int x, int z) {
        if (!canTeleport(player)) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        if (realm(player) == REALM_ROSHAR) {
            // not past the pole barriers (world/WorldWrap)
            RosharMap map = RosharMap.get();
            z = (int) Math.floor(com.porcupinestudios.stormlight.world.WorldWrap.poleHold(z + 0.5, map.northLimitZ(),
                    map.southLimitZ()));
        }
        level.getChunk(x >> 4, z >> 4); // generated if it isn't yet
        Heightmap.Types type = realm(player) == REALM_SHADESMAR ? Heightmap.Types.WORLD_SURFACE
                : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        int y = level.getHeight(type, x, z);
        player.teleportTo(level, x + 0.5, y, z + 0.5, player.getYRot(), player.getXRot());
        StormlightArchive.LOG.debug("{} teleported by the map to {}", player.getGameProfile().getName(), new BlockPos(x, y, z));
        return true;
    }

    /** What the map screen shows this player; the plains overlay only if the client hasn't got this world's. */
    public static MapData data(ServerPlayer player, int plainsHave) {
        int realm = realm(player);
        float px;
        float pz;
        if (realm == REALM_SHADESMAR) {
            ShadesmarMap sm = ShadesmarMap.get();
            px = (float) sm.mapX(player.getX());
            pz = (float) sm.mapZ(player.getZ());
        } else {
            RosharMap map = RosharMap.get();
            px = (float) map.mapX(player.getX());
            pz = (float) map.mapZ(player.getZ());
        }
        PlainsOverlay overlay = PlainsOverlay.current();
        Plains plains = overlay == null ? Plains.NONE
                : overlay.seedHash() == plainsHave ? new Plains(overlay.seedHash(), 0, 0, 0, 0, new byte[0], List.of())
                : Plains.of(overlay, ShatteredPlains.current());
        return new MapData(realm, px, pz, canTeleport(player), plains);
    }

    /**
     * The Shattered Plains overlay as sent: empty codes when the client already has this world's ({@code seedHash}
     * matches), and seedHash 0 when the server is still working it out.
     */
    public record Plains(int seedHash, int originX, int originZ, int cell, int size, byte[] codes,
            List<ResourceLocation> kinds) {
        public static final Plains NONE = new Plains(0, 0, 0, 0, 0, new byte[0], List.of());
        private static final StreamCodec<ByteBuf, List<ResourceLocation>> KINDS =
                ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list());
        /** The codes, deflated on the wire (long runs of the same code: a few tens of KB instead of most of a MB). */
        private static final StreamCodec<ByteBuf, byte[]> CODES = StreamCodec.of(
                (buf, codes) -> ByteBufCodecs.byteArray(1 << 21).encode(buf, deflate(codes)),
                buf -> inflate(ByteBufCodecs.byteArray(1 << 21).decode(buf)));

        private static byte[] deflate(byte[] in) {
            java.util.zip.Deflater d = new java.util.zip.Deflater(java.util.zip.Deflater.BEST_SPEED);
            d.setInput(in);
            d.finish();
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(in.length / 8 + 16);
            byte[] chunk = new byte[8192];
            while (!d.finished()) {
                out.write(chunk, 0, d.deflate(chunk));
            }
            d.end();
            byte[] body = out.toByteArray();
            byte[] withLength = new byte[body.length + 4];
            java.nio.ByteBuffer.wrap(withLength).putInt(in.length);
            System.arraycopy(body, 0, withLength, 4, body.length);
            return withLength;
        }

        private static byte[] inflate(byte[] in) {
            int length = java.nio.ByteBuffer.wrap(in).getInt();
            if (length < 0 || length > 1 << 24) {
                throw new IllegalArgumentException("bad plains overlay length " + length);
            }
            java.util.zip.Inflater f = new java.util.zip.Inflater();
            f.setInput(in, 4, in.length - 4);
            byte[] out = new byte[length];
            try {
                int n = 0;
                while (n < length && !f.finished()) {
                    int got = f.inflate(out, n, length - n);
                    if (got == 0 && (f.needsInput() || f.needsDictionary())) {
                        break;
                    }
                    n += got;
                }
                if (n != length) {
                    throw new IllegalArgumentException("plains overlay cut short");
                }
            } catch (java.util.zip.DataFormatException e) {
                throw new IllegalArgumentException("bad plains overlay", e);
            } finally {
                f.end();
            }
            return out;
        }
        public static final StreamCodec<ByteBuf, Plains> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeInt(p.seedHash());
            ByteBufCodecs.VAR_INT.encode(buf, p.originX());
            ByteBufCodecs.VAR_INT.encode(buf, p.originZ());
            ByteBufCodecs.VAR_INT.encode(buf, p.cell());
            ByteBufCodecs.VAR_INT.encode(buf, p.size());
            CODES.encode(buf, p.codes());
            KINDS.encode(buf, p.kinds());
        }, buf -> new Plains(buf.readInt(), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), CODES.decode(buf),
                KINDS.decode(buf)));

        static Plains of(PlainsOverlay o, ShatteredPlains plains) {
            List<ResourceLocation> kinds = new java.util.ArrayList<>();
            kinds.add(plains.chasmBiome());
            kinds.add(plains.coreBiome());
            kinds.addAll(plains.kinds());
            return new Plains(o.seedHash(), o.originX(), o.originZ(), o.cell(), o.size(), o.codes(), kinds);
        }

        public boolean hasCodes() {
            return codes.length > 0;
        }
    }

    /** Client asks to teleport to a block column picked on the map. */
    public record Teleport(int x, int z) implements CustomPacketPayload {
        public static final Type<Teleport> TYPE = new Type<>(StormlightArchive.id("map_teleport"));
        public static final StreamCodec<ByteBuf, Teleport> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Teleport::x, ByteBufCodecs.VAR_INT, Teleport::z, Teleport::new);

        @Override
        public Type<Teleport> type() {
            return TYPE;
        }
    }

    /**
     * The map for one player: which realm they are in (so which map), where (that map's pixels, x unwrapped), whether
     * they may teleport, and the Shattered Plains overlay.
     */
    public record MapData(int realm, float playerX, float playerZ, boolean canTeleport, Plains plains)
            implements CustomPacketPayload {
        public static final Type<MapData> TYPE = new Type<>(StormlightArchive.id("map_data"));
        public static final StreamCodec<ByteBuf, MapData> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, MapData::realm,
                ByteBufCodecs.FLOAT, MapData::playerX,
                ByteBufCodecs.FLOAT, MapData::playerZ,
                ByteBufCodecs.BOOL, MapData::canTeleport,
                Plains.CODEC, MapData::plains,
                MapData::new);

        @Override
        public Type<MapData> type() {
            return TYPE;
        }
    }
}
