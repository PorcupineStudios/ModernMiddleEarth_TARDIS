package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A tab of the Building Plaque's screen ({@code ringrealms/building_category/<id>.json}); room and site types name
 * theirs in {@code category}.
 *
 * @param name shown on the tab
 * @param order tabs run from the lowest
 * @param icon an item drawn on the tab
 */
public record CategoryDef(String name, int order, Optional<ResourceLocation> icon) {
    public static final Codec<CategoryDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(CategoryDef::name),
            Codec.INT.optionalFieldOf("order", 0).forGetter(CategoryDef::order),
            ResourceLocation.CODEC.optionalFieldOf("icon").forGetter(CategoryDef::icon))
            .apply(i, CategoryDef::new));
}
