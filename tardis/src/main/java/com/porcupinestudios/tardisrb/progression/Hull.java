package com.porcupinestudios.tardisrb.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What the TARDIS builds bare structure from (docs/plans/engine-room-and-rooms.md): the hull of an empty shell
 * ({@code wall}, {@code floor}, {@code ceiling}, a {@code light} every {@code light_spacing} blocks), the spur
 * corridors that push big rooms out, and the service duct under every room ({@code duct_wall}, covered by
 * {@code grating}, which players lift). Block ids, looked up when used, so tuning loads before blocks register.
 */
public record Hull(ResourceLocation wall, ResourceLocation floor, ResourceLocation ceiling, ResourceLocation light,
        int lightSpacing, ResourceLocation ductWall, ResourceLocation grating) {
    public static final Hull DEFAULT = new Hull(id("wall_panel"), id("floor_plate"), id("wall_panel"),
            id("light_strip"), 8, id("frame"), id("duct_grating"));
    public static final Codec<Hull> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.optionalFieldOf("wall", DEFAULT.wall).forGetter(Hull::wall),
            ResourceLocation.CODEC.optionalFieldOf("floor", DEFAULT.floor).forGetter(Hull::floor),
            ResourceLocation.CODEC.optionalFieldOf("ceiling", DEFAULT.ceiling).forGetter(Hull::ceiling),
            ResourceLocation.CODEC.optionalFieldOf("light", DEFAULT.light).forGetter(Hull::light),
            Codec.intRange(2, 64).optionalFieldOf("light_spacing", DEFAULT.lightSpacing).forGetter(Hull::lightSpacing),
            ResourceLocation.CODEC.optionalFieldOf("duct_wall", DEFAULT.ductWall).forGetter(Hull::ductWall),
            ResourceLocation.CODEC.optionalFieldOf("grating", DEFAULT.grating).forGetter(Hull::grating))
            .apply(i, Hull::new));

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("tardis_rb", path);
    }

    public static BlockState state(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.get(id).defaultBlockState();
    }

    /** The blocks the hull itself is made of (protected where they make a hull; the grating never is). */
    public Set<Block> blocks() {
        return new HashSet<>(List.of(state(wall).getBlock(), state(floor).getBlock(), state(ceiling).getBlock(),
                state(light).getBlock(), state(ductWall).getBlock()));
    }
}
