package com.porcupinestudios.tardisrb.interior;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Swaps each block a template places for the theme's block of the same slot ({@link Themes.Applied#swap}). Registered
 * as {@code tardis_rb:room_theme} with a {@code theme} field, so a pack's own structures (jigsaws, processor lists)
 * can dress themselves in a theme too.
 */
public final class ThemeProcessor extends StructureProcessor {
    public static final MapCodec<ThemeProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("theme").forGetter(p -> p.theme))
            .apply(i, ThemeProcessor::new));

    private static final DeferredRegister<StructureProcessorType<?>> TYPES =
            DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, TardisRB.MOD_ID);
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<ThemeProcessor>> TYPE =
            TYPES.register("room_theme", () -> () -> CODEC);

    private final ResourceLocation theme;

    public ThemeProcessor(ResourceLocation theme) {
        this.theme = theme;
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo original, StructureTemplate.StructureBlockInfo current,
            StructurePlaceSettings settings) {
        Themes.Applied applied = Themes.applied(theme);
        var swapped = applied.swap(current.state());
        return swapped == current.state() ? current
                : new StructureTemplate.StructureBlockInfo(current.pos(), swapped, current.nbt());
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return TYPE.get();
    }
}
