package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

/** A thought that lasts a while (a death, a feast, a mental break seen), until {@code until}. */
public record Memory(ResourceLocation thought, long until) {
    public static final Codec<Memory> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("thought").forGetter(Memory::thought),
            Codec.LONG.fieldOf("until").forGetter(Memory::until))
            .apply(i, Memory::new));
}
