package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * A crop a farm site can grow ({@code ringrealms/crop/<id>.json}): its block, what a ripe one yields when the farm is
 * worked unseen (seen farms drop what the block drops), and the item that replants it.
 */
public record CropDef(ResourceLocation block, List<SiteTypeDef.Yield> yields, ResourceLocation seed) {
    public static final Codec<CropDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("block").forGetter(CropDef::block),
            SiteTypeDef.Yield.CODEC.listOf().fieldOf("yields").forGetter(CropDef::yields),
            ResourceLocation.CODEC.fieldOf("seed").forGetter(CropDef::seed))
            .apply(i, CropDef::new));
}
