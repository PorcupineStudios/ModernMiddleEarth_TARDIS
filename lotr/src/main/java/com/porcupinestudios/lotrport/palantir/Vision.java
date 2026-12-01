package com.porcupinestudios.lotrport.palantir;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * What a stone shows: a small model of the land round a place (a square of columns, each a height and a map colour)
 * and the creatures and people on it. A vague vision is coarse, its figures are shifted and nameless; a clear one is
 * fine, with every figure where it stands, named, with what it holds. The client draws it inside the stone; the server
 * decides what it may show, so a vague vision never carries names or exact places.
 *
 * @param label what the gazer is told about the place
 * @param clarity 0 (nothing but mist) to 1 (clear)
 * @param size columns along each side
 * @param step blocks between columns
 * @param heights each column's height above the centre's, row by row ({@code size * size})
 * @param colors each column's map colour (0xRRGGBB), row by row
 * @param figures the creatures and people seen
 * @param glow the gazer's stone's colour (0xRRGGBB)
 * @param seed for the client's swirling mist, so it stays steady between refreshes
 */
public record Vision(Component label, float clarity, int size, int step, short[] heights, int[] colors,
        List<Figure> figures, int glow, int seed) {

    /**
     * Someone or something in the vision.
     *
     * @param x blocks east of the centre
     * @param y blocks above the centre's ground
     * @param z blocks south of the centre
     * @param kind 0 a player, 1 a person (NPC), 2 a monster, 3 an animal
     * @param name who it is ("" in a vague vision)
     * @param detail what it holds and how hurt it is ("" in a vague vision)
     */
    public record Figure(float x, float y, float z, int kind, String name, String detail) {
        static final StreamCodec<RegistryFriendlyByteBuf, Figure> CODEC = StreamCodec.of((buf, f) -> {
            buf.writeFloat(f.x);
            buf.writeFloat(f.y);
            buf.writeFloat(f.z);
            buf.writeByte(f.kind);
            buf.writeUtf(f.name, 128);
            buf.writeUtf(f.detail, 256);
        }, buf -> new Figure(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readByte(), buf.readUtf(128),
                buf.readUtf(256)));
    }

    /** A vision of nothing: the stone shows only mist (a dark stone, or a mind pressing on yours). */
    public static Vision mist(Component label, int glow, int seed) {
        return new Vision(label, 0f, 0, 1, new short[0], new int[0], List.of(), glow, seed);
    }

    public boolean clear() {
        return clarity >= 0.75f;
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, Vision> CODEC = StreamCodec.of((buf, v) -> {
        ComponentSerialization.STREAM_CODEC.encode(buf, v.label);
        buf.writeFloat(v.clarity);
        buf.writeVarInt(v.size);
        buf.writeVarInt(v.step);
        for (int i = 0; i < v.size * v.size; i++) {
            buf.writeShort(v.heights[i]);
            buf.writeMedium(v.colors[i]);
        }
        buf.writeVarInt(v.figures.size());
        v.figures.forEach(f -> Figure.CODEC.encode(buf, f));
        buf.writeInt(v.glow);
        buf.writeInt(v.seed);
    }, buf -> {
        Component label = ComponentSerialization.STREAM_CODEC.decode(buf);
        float clarity = buf.readFloat();
        int size = Math.min(buf.readVarInt(), 129);
        int step = buf.readVarInt();
        short[] heights = new short[size * size];
        int[] colors = new int[size * size];
        for (int i = 0; i < size * size; i++) {
            heights[i] = buf.readShort();
            colors[i] = buf.readUnsignedMedium();
        }
        int n = Math.min(buf.readVarInt(), 256);
        List<Figure> figures = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            figures.add(Figure.CODEC.decode(buf));
        }
        return new Vision(label, clarity, size, step, heights, colors, figures, buf.readInt(), buf.readInt());
    });

    /**
     * Samples the land round ({@code cx}, {@code cz}). Loads (and if need be generates) the chunks it covers, so keep
     * the reach small. {@code clarity} below 0.75 hides names and shifts figures by up to two columns.
     */
    public static Vision sample(ServerLevel level, double cx, double cz, PalantirSettings.Reach reach, float clarity,
            Component label, int glow, int seed, RandomSource random) {
        int step = reach.step();
        int size = reach.radius() * 2 / step + 1;
        int x0 = (int) Math.floor(cx) - reach.radius();
        int z0 = (int) Math.floor(cz) - reach.radius();
        int centreY = surface(level, (int) Math.floor(cx), (int) Math.floor(cz));
        short[] heights = new short[size * size];
        int[] colors = new int[size * size];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int row = 0; row < size; row++) {
            for (int col = 0; col < size; col++) {
                int x = x0 + col * step;
                int z = z0 + row * step;
                int y = surface(level, x, z);
                pos.set(x, y - 1, z);
                BlockState state = level.getBlockState(pos);
                int i = row * size + col;
                heights[i] = (short) Math.max(-512, Math.min(512, y - centreY));
                colors[i] = state.getMapColor(level, pos).col;
            }
        }
        boolean clear = clarity >= 0.75f;
        double r = reach.radius();
        AABB box = new AABB(cx - r, centreY - 48, cz - r, cx + r, centreY + 48, cz + r);
        List<LivingEntity> seen = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !e.isInvisible() && !e.isSpectator()));
        seen.sort(Comparator.comparingDouble(e -> e.distanceToSqr(cx, centreY, cz)));
        List<Figure> figures = new ArrayList<>();
        for (LivingEntity e : seen) {
            if (figures.size() >= reach.maxFigures()) {
                break;
            }
            float fx = (float) (e.getX() - cx);
            float fz = (float) (e.getZ() - cz);
            if (!clear) { // a vague vision: a shape somewhere near where it stands
                fx += (random.nextFloat() * 2 - 1) * step * 2;
                fz += (random.nextFloat() * 2 - 1) * step * 2;
            }
            int kind = e instanceof Player ? 0 : e instanceof Enemy ? 2 : e instanceof Animal ? 3 : 1;
            String name = clear ? e.getDisplayName().getString() : "";
            String detail = "";
            if (clear) {
                ItemStack held = e.getMainHandItem();
                detail = (held.isEmpty() ? "" : held.getHoverName().getString() + " · ")
                        + Math.round(e.getHealth()) + "/" + Math.round(e.getMaxHealth()) + " ♥";
            }
            figures.add(new Figure(fx, (float) (e.getY() - centreY), fz, kind, name, detail));
        }
        return new Vision(label, clarity, size, step, heights, colors, List.copyOf(figures), glow, seed);
    }

    private static int surface(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4); // generate it, so the height is real (as fast travel does)
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
    }
}
