package com.porcupinestudios.lotrport.world;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.world.map.MapBiomeSource;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * No vanilla structures in Middle-earth (issue #111, pillager outposts in the Misty Mountains foothills: vanilla's
 * {@code has_structure/pillager_outpost} takes {@code #minecraft:is_mountain}, which LOTR's mountain biomes join).
 * A structure of the {@code minecraft} namespace never starts where the biome source is the Middle-earth map. Other
 * dimensions are untouched. Exceptions: structure tag {@code lotr_port:allowed_in_middle_earth}.
 */
public final class NoVanillaStructures {
    public static final TagKey<Structure> ALLOWED =
            TagKey.create(Registries.STRUCTURE, LotrPort.id("allowed_in_middle_earth"));

    private NoVanillaStructures() {}

    /** Whether {@code structure} may not start under {@code source}. */
    public static boolean blocks(Registry<Structure> registry, Structure structure, BiomeSource source) {
        if (!(source instanceof MapBiomeSource)) {
            return false;
        }
        var key = registry.getResourceKey(structure);
        return key.isPresent() && key.get().location().getNamespace().equals("minecraft")
                && !registry.getHolderOrThrow(key.get()).is(ALLOWED);
    }
}
