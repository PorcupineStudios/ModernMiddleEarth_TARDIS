package com.porcupinestudios.stormlight.weather.crem;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.ints.Int2ShortMap;
import it.unimi.dsi.fastutil.ints.Int2ShortOpenHashMap;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The soft crem on one chunk's blocks, kept beside them so it works on any block: position to level (0-15) and the
 * faces coated. Saved with the chunk, with when it was last brought up to date.
 */
public final class CremCoat {
    private static final int DATA_VERSION = 1;
    /** No storm has laid crem here yet. */
    public static final long NEVER = Long.MIN_VALUE;

    /** Block to value: {@link #key}, {@link #value}. */
    public final Int2ShortOpenHashMap blocks = new Int2ShortOpenHashMap();
    /** The game tick this chunk is up to date with ({@link #NEVER}: not started). */
    public long time = NEVER;
    /** The game tick this chunk's banks are up to date with: they come first, as a neighbour's soft crem lies by them. */
    public long banked = NEVER;
    /** When the last storm that laid crem here was over, and how often it has thinned since. */
    public long lastStorm = NEVER;
    public int thinned;

    public static final Codec<CremCoat> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("dataVersion", DATA_VERSION).forGetter(c -> DATA_VERSION),
            Codec.LONG.fieldOf("time").forGetter(c -> c.time),
            Codec.LONG.fieldOf("banked").forGetter(c -> c.banked),
            Codec.LONG.fieldOf("last_storm").forGetter(c -> c.lastStorm),
            Codec.INT.fieldOf("thinned").forGetter(c -> c.thinned),
            Codec.INT_STREAM.fieldOf("blocks").forGetter(c -> IntStream.of(c.pack())))
            .apply(i, (version, time, banked, last, thinned, blocks) -> {
                CremCoat c = new CremCoat();
                c.time = time;
                c.banked = banked;
                c.lastStorm = last;
                c.thinned = thinned;
                unpack(blocks.toArray(), c.blocks);
                return c;
            }));

    /** The blocks alone, for players who see the chunk. */
    public static final StreamCodec<ByteBuf, int[]> PACKED = new StreamCodec<>() {
        @Override
        public int[] decode(ByteBuf buf) {
            int n = ByteBufCodecs.VAR_INT.decode(buf);
            if (n < 0 || n > buf.readableBytes() / 4) {
                throw new io.netty.handler.codec.DecoderException("Bad crem coat size " + n);
            }
            int[] out = new int[n];
            for (int i = 0; i < n; i++) {
                out[i] = buf.readInt();
            }
            return out;
        }

        @Override
        public void encode(ByteBuf buf, int[] all) {
            ByteBufCodecs.VAR_INT.encode(buf, all.length);
            for (int v : all) {
                buf.writeInt(v);
            }
        }
    };

    /** A block's place in its chunk: 12 bits of y, 4 of z, 4 of x. */
    public static int key(int x, int y, int z) {
        return (y + 2048 & 0xFFF) << 8 | (z & 15) << 4 | x & 15;
    }

    public static int key(BlockPos pos) {
        return key(pos.getX(), pos.getY(), pos.getZ());
    }

    public static int keyY(int key) {
        return (key >> 8) - 2048;
    }

    /** A level and the coated faces (a bit per {@link Direction#get3DDataValue}). */
    public static short value(int level, int faces) {
        return (short) (faces << 4 | level);
    }

    public static int level(short value) {
        return value & 15;
    }

    public static int faces(short value) {
        return value >> 4 & 63;
    }

    public static boolean coats(short value, Direction face) {
        return level(value) > 0 && (faces(value) >> face.get3DDataValue() & 1) != 0;
    }

    public int level(BlockPos pos) {
        return level(blocks.get(key(pos)));
    }

    /** Takes levels off every block ({@code n} thinning steps); whether anything changed. */
    public boolean thin(int n) {
        if (n <= 0 || blocks.isEmpty()) {
            return false;
        }
        var it = blocks.int2ShortEntrySet().fastIterator();
        while (it.hasNext()) {
            Int2ShortMap.Entry e = it.next();
            int level = level(e.getShortValue()) - n;
            if (level <= 0) {
                it.remove();
            } else {
                e.setValue(value(level, faces(e.getShortValue())));
            }
        }
        return true;
    }

    /** Each block in one int: 20 bits of key, 10 of value. */
    public int[] pack() {
        int[] out = new int[blocks.size()];
        int n = 0;
        for (Int2ShortMap.Entry e : blocks.int2ShortEntrySet()) {
            out[n++] = e.getIntKey() << 10 | e.getShortValue() & 0x3FF;
        }
        return out;
    }

    public static void unpack(int[] packed, Int2ShortOpenHashMap into) {
        for (int v : packed) {
            into.put(v >>> 10, (short) (v & 0x3FF));
        }
    }
}
