package com.porcupinestudios.lotrport.net;

import com.porcupinestudios.lotrport.LotrPort;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * The weather where a player stands in Middle-earth (weather/LocalWeather), sent every second by weather/Weathers;
 * the client (client/ClientWeather) eases toward it. Vanilla's world-wide rain packets are not sent there. Also the
 * storms within sight (every five seconds, for the sky: client/SkyStorms) and, on request from the map screen, the
 * whole map's wind, rain and storms (client/WeatherMapLayer).
 */
public final class WeatherNet {
    /** Set by the client; nothing on a dedicated server. */
    public static Consumer<Local> handler = p -> { };
    /** The storms near the player, for the sky (client/SkyStorms). */
    public static Consumer<Storms> stormsHandler = p -> { };
    /** The wind map for the map screen's overlay (client/WeatherMapLayer). */
    public static Consumer<WindMap> mapHandler = p -> { };
    /** The server's answer to a map request; set by weather/Weathers. */
    public static java.util.function.Function<net.minecraft.server.level.ServerPlayer, WindMap> mapSource = p -> null;

    /** One storm as sent: kind, place, size, depth (a thunderstorm's strength), age and life (hours), heading. */
    public record StormView(int kind, float x, float z, float radius, float depth, float age, float life, float mx,
            float mz, int id) {
        public static final StreamCodec<RegistryFriendlyByteBuf, StormView> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeByte(p.kind);
                    buf.writeFloat(p.x);
                    buf.writeFloat(p.z);
                    buf.writeFloat(p.radius);
                    buf.writeFloat(p.depth);
                    buf.writeFloat(p.age);
                    buf.writeFloat(p.life);
                    buf.writeFloat(p.mx);
                    buf.writeFloat(p.mz);
                    buf.writeVarInt(p.id);
                },
                buf -> new StormView(buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                        buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt()));

        public static StormView of(com.porcupinestudios.lotrport.weather.Storm s) {
            return new StormView(s.kind, (float) s.x, (float) s.z, (float) s.radius, (float) s.depth, (float) s.age,
                    (float) s.life, (float) s.mx, (float) s.mz, s.id);
        }

        public com.porcupinestudios.lotrport.weather.Storm storm() {
            return new com.porcupinestudios.lotrport.weather.Storm(kind, x, z, radius, depth, age, life, mx, mz, id);
        }
    }

    /** The storms within sight of a player (every five seconds). */
    public record Storms(java.util.List<StormView> storms) implements CustomPacketPayload {
        public static final Type<Storms> TYPE = new Type<>(LotrPort.id("near_storms"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Storms> CODEC = StormView.CODEC
                .apply(net.minecraft.network.codec.ByteBufCodecs.list()).map(Storms::new, Storms::storms);

        @Override
        public Type<Storms> type() {
            return TYPE;
        }
    }

    /** The map screen asks for the wind map (while its weather overlay is on). */
    public record MapRequest() implements CustomPacketPayload {
        public static final Type<MapRequest> TYPE = new Type<>(LotrPort.id("wind_map_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MapRequest> CODEC = StreamCodec.unit(new MapRequest());

        @Override
        public Type<MapRequest> type() {
            return TYPE;
        }
    }

    /**
     * The whole map's wind and rain, every {@code step} model cells: grid {@code nx x nz} from block {@code x0, z0},
     * {@code cell} blocks apart; wind in cm/s (east, south), rain in tenths of mm/h (capped 25.5), ash in hundredths
     * (capped 2.55), fog 0-255; and all storms.
     */
    public record WindMap(int nx, int nz, float x0, float z0, int cell, short[] u, short[] v, byte[] rain,
            byte[] ash, byte[] fog, java.util.List<StormView> storms) implements CustomPacketPayload {
        public static final Type<WindMap> TYPE = new Type<>(LotrPort.id("wind_map"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WindMap> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.nx);
                    buf.writeVarInt(p.nz);
                    buf.writeFloat(p.x0);
                    buf.writeFloat(p.z0);
                    buf.writeVarInt(p.cell);
                    for (int i = 0; i < p.u.length; i++) {
                        buf.writeShort(p.u[i]);
                        buf.writeShort(p.v[i]);
                    }
                    buf.writeByteArray(p.rain);
                    buf.writeByteArray(p.ash);
                    buf.writeByteArray(p.fog);
                    StormView.CODEC.apply(net.minecraft.network.codec.ByteBufCodecs.list()).encode(buf, p.storms);
                },
                buf -> {
                    int nx = buf.readVarInt();
                    int nz = buf.readVarInt();
                    float x0 = buf.readFloat();
                    float z0 = buf.readFloat();
                    int cell = buf.readVarInt();
                    short[] u = new short[nx * nz];
                    short[] v = new short[nx * nz];
                    for (int i = 0; i < u.length; i++) {
                        u[i] = buf.readShort();
                        v[i] = buf.readShort();
                    }
                    byte[] rain = buf.readByteArray();
                    byte[] ash = buf.readByteArray();
                    byte[] fog = buf.readByteArray();
                    var storms = StormView.CODEC.apply(net.minecraft.network.codec.ByteBufCodecs.list()).decode(buf);
                    return new WindMap(nx, nz, x0, z0, cell, u, v, rain, ash, fog, storms);
                });

        @Override
        public Type<WindMap> type() {
            return TYPE;
        }
    }

    /**
     * rain mm/h, rain level 0-1, thunder 0-1, wind m/s (east, south), cloud 0-1, temperature C, dust, ash, fog 0-1,
     * blizzard 0-1.
     */
    public record Local(float rain, float level, float thunder, float windU, float windV, float cloud, float temperature,
            float dust, float ash, float fog, float blizzard) implements CustomPacketPayload {
        public static final Type<Local> TYPE = new Type<>(LotrPort.id("local_weather"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Local> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeFloat(p.rain);
                    buf.writeFloat(p.level);
                    buf.writeFloat(p.thunder);
                    buf.writeFloat(p.windU);
                    buf.writeFloat(p.windV);
                    buf.writeFloat(p.cloud);
                    buf.writeFloat(p.temperature);
                    buf.writeFloat(p.dust);
                    buf.writeFloat(p.ash);
                    buf.writeFloat(p.fog);
                    buf.writeFloat(p.blizzard);
                },
                buf -> new Local(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                        buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                        buf.readFloat()));

        @Override
        public Type<Local> type() {
            return TYPE;
        }
    }

    /**
     * How far a time traveller's date is from the present's (day-time ticks; 0 in the present), so the client draws
     * the season of the moment they are in (client/SeasonLook).
     */
    public record DayOffset(long ticks) implements CustomPacketPayload {
        public static final Type<DayOffset> TYPE = new Type<>(LotrPort.id("day_offset"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DayOffset> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeVarLong(p.ticks), buf -> new DayOffset(buf.readVarLong()));

        @Override
        public Type<DayOffset> type() {
            return TYPE;
        }
    }

    public static Consumer<DayOffset> dayOffsetHandler = p -> { };

    /**
     * The climate for the seasons' colours (client/SeasonLook), sent once: every {@code step}-th model cell's winter
     * and summer mean temperature (C + 64) and humidity (0-255), grid {@code nx x nz} from block {@code x0, z0},
     * {@code cell} blocks apart.
     */
    public record Climate(int nx, int nz, float x0, float z0, int cell, byte[] winter, byte[] summer, byte[] humidity)
            implements CustomPacketPayload {
        public static final Type<Climate> TYPE = new Type<>(LotrPort.id("climate"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Climate> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.nx);
                    buf.writeVarInt(p.nz);
                    buf.writeFloat(p.x0);
                    buf.writeFloat(p.z0);
                    buf.writeVarInt(p.cell);
                    buf.writeByteArray(p.winter);
                    buf.writeByteArray(p.summer);
                    buf.writeByteArray(p.humidity);
                },
                buf -> new Climate(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readVarInt(),
                        buf.readByteArray(), buf.readByteArray(), buf.readByteArray()));

        @Override
        public Type<Climate> type() {
            return TYPE;
        }

        /** {winter C, summer C, humidity 0-1} at a block, bilinear; null off the grid. */
        public float[] at(double x, double z) {
            double fx = (x - x0) / cell;
            double fz = (z - z0) / cell;
            if (fx < 0 || fz < 0 || fx > nx - 1 || fz > nz - 1) {
                return null;
            }
            int i = Math.min(nx - 2, (int) fx);
            int j = Math.min(nz - 2, (int) fz);
            float tx = (float) (fx - i);
            float tz = (float) (fz - j);
            return new float[] {lerp(winter, i, j, tx, tz) - 64, lerp(summer, i, j, tx, tz) - 64,
                    lerp(humidity, i, j, tx, tz) / 255f};
        }

        private float lerp(byte[] f, int i, int j, float tx, float tz) {
            float a = f[j * nx + i] & 0xFF;
            float b = f[j * nx + i + 1] & 0xFF;
            float c = f[(j + 1) * nx + i] & 0xFF;
            float d = f[(j + 1) * nx + i + 1] & 0xFF;
            float top = a + (b - a) * tx;
            return top + (c + (d - c) * tx - top) * tz;
        }
    }

    /**
     * The clouds round a player (weather/Clouds), every five seconds: {@code n x n} model cells from cell
     * {@code i0, j0} (block {@code x0, z0} at the first cell's middle, {@code cell} blocks apart), each
     * {@link #CELL} bytes: the eight cloud bytes, the rain (mm/h x 20, capped) and the ground's height (25 m a step). Deflated on the wire.
     */
    public record CloudMap(int n, float x0, float z0, int cell, byte[] cells) implements CustomPacketPayload {
        public static final int CELL = com.porcupinestudios.lotrport.weather.Clouds.STRIDE + 2;
        public static final Type<CloudMap> TYPE = new Type<>(LotrPort.id("cloud_map"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CloudMap> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.n);
                    buf.writeFloat(p.x0);
                    buf.writeFloat(p.z0);
                    buf.writeVarInt(p.cell);
                    buf.writeByteArray(deflate(p.cells));
                },
                buf -> {
                    int n = buf.readVarInt();
                    float x0 = buf.readFloat();
                    float z0 = buf.readFloat();
                    int cell = buf.readVarInt();
                    return new CloudMap(n, x0, z0, cell, inflate(buf.readByteArray(1 << 20), n * n * CELL));
                });

        @Override
        public Type<CloudMap> type() {
            return TYPE;
        }
    }

    public static Consumer<CloudMap> cloudHandler = p -> { };

    static byte[] deflate(byte[] raw) {
        var d = new java.util.zip.Deflater(java.util.zip.Deflater.BEST_SPEED);
        d.setInput(raw);
        d.finish();
        var out = new java.io.ByteArrayOutputStream(raw.length / 3 + 16);
        byte[] chunk = new byte[4096];
        while (!d.finished()) {
            out.write(chunk, 0, d.deflate(chunk));
        }
        d.end();
        return out.toByteArray();
    }

    static byte[] inflate(byte[] packed, int size) {
        if (size <= 0 || size > (1 << 22)) {
            return new byte[0];
        }
        var in = new java.util.zip.Inflater();
        in.setInput(packed);
        byte[] out = new byte[size];
        try {
            int got = 0;
            while (got < size && !in.finished()) {
                int k = in.inflate(out, got, size - got);
                if (k == 0 && (in.needsInput() || in.needsDictionary())) {
                    break;
                }
                got += k;
            }
        } catch (java.util.zip.DataFormatException e) {
            return new byte[0];
        } finally {
            in.end();
        }
        return out;
    }

    public static Consumer<Climate> climateHandler = p -> { };

    private WeatherNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var r = event.registrar("1");
            r.playToClient(Local.TYPE, Local.CODEC, (p, ctx) -> ctx.enqueueWork(() -> handler.accept(p)));
            r.playToClient(Storms.TYPE, Storms.CODEC, (p, ctx) -> ctx.enqueueWork(() -> stormsHandler.accept(p)));
            r.playToClient(WindMap.TYPE, WindMap.CODEC, (p, ctx) -> ctx.enqueueWork(() -> mapHandler.accept(p)));
            r.playToClient(Climate.TYPE, Climate.CODEC, (p, ctx) -> ctx.enqueueWork(() -> climateHandler.accept(p)));
            r.playToClient(CloudMap.TYPE, CloudMap.CODEC, (p, ctx) -> ctx.enqueueWork(() -> cloudHandler.accept(p)));
            r.playToClient(DayOffset.TYPE, DayOffset.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dayOffsetHandler.accept(p)));
            r.playToServer(MapRequest.TYPE, MapRequest.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) {
                    WindMap map = mapSource.apply(sp);
                    if (map != null) {
                        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp, map);
                    }
                }
            }));
        });
    }
}
