package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;

/** A machine post of the colony: where it stands, its machine's wear, and whether it let the machine run last step. */
public final class MachinePost {
    public static final Codec<MachinePost> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(m -> m.pos),
            Codec.DOUBLE.optionalFieldOf("wear", 0.0).forGetter(m -> m.wear),
            Codec.BOOL.optionalFieldOf("running", false).forGetter(m -> m.running))
            .apply(i, MachinePost::new));

    public final BlockPos pos;
    public double wear;
    public boolean running;
    /** Not saved: whether an operator stood at it this step. */
    public transient boolean manned;

    public MachinePost(BlockPos pos, double wear, boolean running) {
        this.pos = pos.immutable();
        this.wear = wear;
        this.running = running;
    }
}
