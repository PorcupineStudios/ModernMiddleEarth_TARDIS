package com.porcupinestudios.tardisrb.creature.kantrofarri.dream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One dream: a copy of the blocks round where somebody fell asleep. Only this description is kept; what is wrong with
 * the place is worked out again from its tells.
 *
 * @param source the dimension it is a copy of
 * @param centre the middle of it there
 * @param shift from a place there to its copy (mostly nothing: dreams keep the real coordinates)
 * @param layer how many dreams have been woken from to get here
 * @param sun the day time it was, where the sun stops
 * @param tells what is wrong with it ({@link Tells})
 * @param next the dream that waking from this one leads to, or -1
 * @param radius blocks round the centre that were copied
 */
public record Dream(int id, ResourceKey<Level> source, BlockPos centre, Vec3i shift, int layer, long sun,
        List<ResourceLocation> tells, int next, int radius, int down) {
    static final Codec<Dream> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(Dream::id),
            ResourceKey.codec(Registries.DIMENSION).fieldOf("source").forGetter(Dream::source),
            BlockPos.CODEC.fieldOf("centre").forGetter(Dream::centre),
            Vec3i.CODEC.fieldOf("shift").forGetter(Dream::shift),
            Codec.INT.fieldOf("layer").forGetter(Dream::layer),
            Codec.LONG.fieldOf("sun").forGetter(Dream::sun),
            ResourceLocation.CODEC.listOf().fieldOf("tells").forGetter(Dream::tells),
            Codec.INT.optionalFieldOf("next", -1).forGetter(Dream::next),
            Codec.INT.fieldOf("radius").forGetter(Dream::radius),
            Codec.INT.fieldOf("down").forGetter(Dream::down))
            .apply(i, Dream::new));

    Dream withNext(int n) {
        return new Dream(id, source, centre, shift, layer, sun, tells, n, radius, down);
    }

    /** Whether the place is the wrong way round (east for west, about the centre). */
    public boolean mirrored() {
        return Tells.of(this).anyMatch(t -> t.type() == Tells.Type.MIRROR);
    }

    public Mirror mirror() {
        return mirrored() ? Mirror.FRONT_BACK : Mirror.NONE;
    }

    /** The middle, in the dream. */
    public BlockPos middle() {
        return centre.offset(shift);
    }

    /** Where a real block is in the dream. */
    public BlockPos in(BlockPos real) {
        int x = mirrored() ? 2 * centre.getX() - real.getX() : real.getX();
        return new BlockPos(x, real.getY(), real.getZ()).offset(shift);
    }

    /** Where a dreamt block is really. */
    public BlockPos out(BlockPos dreamt) {
        BlockPos p = dreamt.subtract(shift);
        return mirrored() ? new BlockPos(2 * centre.getX() - p.getX(), p.getY(), p.getZ()) : p;
    }

    public Vec3 in(Vec3 real) {
        double x = mirrored() ? 2 * centre.getX() + 1 - real.x : real.x;
        return new Vec3(x + shift.getX(), real.y + shift.getY(), real.z + shift.getZ());
    }

    /** Which way a real facing points in the dream. */
    public float in(float yaw) {
        return mirrored() ? -yaw : yaw;
    }

    /** Everything in the dream dimension that belongs to it. */
    public AABB bounds(int margin) {
        BlockPos m = middle();
        int r = radius + margin;
        return new AABB(m.getX() - r, m.getY() - down - margin, m.getZ() - r, m.getX() + 1 + r, 2000,
                m.getZ() + 1 + r);
    }

    /** Whether another dream round {@code other} would touch this one. */
    boolean near(BlockPos other, int otherRadius) {
        int gap = radius + otherRadius + 160;
        return Math.abs(middle().getX() - other.getX()) < gap && Math.abs(middle().getZ() - other.getZ()) < gap;
    }
}
