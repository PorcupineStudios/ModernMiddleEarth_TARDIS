package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringrealms.RingRealms;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A room type ({@code ringrealms/room/<id>.json}). The player chooses it on a Building Plaque's screen (Aaron,
 * 2026-12-03: chosen, never detected); the room then has to meet its requirements to be registered and stay in use.
 *
 * @param name shown name
 * @param kind {@code home} (people sleep there), {@code work} (a job is worked there), {@code common} (meals,
 *             leisure) or {@code cell} (prisoners)
 * @param minFloor fewest floor cells
 * @param requires blocks (or {@code #tags}) and how many of each the room needs
 * @param rank its place in its tab (higher first); for homes, colonists move to the highest they may live in
 * @param leisure for common rooms: recreation it gives a visitor an hour
 * @param category the plaque screen tab it is listed under ({@code ringrealms/building_category})
 * @param description a line on the plaque screen
 * @param icon an item shown beside it
 * @param minBeds fewest beds
 * @param maxBeds most beds, -1 any number (a house is one household's, a dormitory has many)
 * @param thought held by those who live (homes) or work in it, while they do
 * @param policies it can only be chosen, and stays in use, while one of these policies is on (empty: none needed)
 * @param minLevel the colony level it needs
 * @param residents for homes, who may live there: {@code any}, {@code free} or {@code slave}
 * @param optional features it needn't have, each adding to its quality when it does (a sink, lights, a chest)
 */
public record RoomTypeDef(String name, String kind, int minFloor, List<Requirement> requires, int rank, double leisure,
        ResourceLocation category, String description, Optional<ResourceLocation> icon, int minBeds, int maxBeds,
        Optional<ResourceLocation> thought, List<ResourceLocation> policies, int minLevel, String residents,
        List<Feature> optional) {
    public static final ResourceLocation WORK = RingRealms.id("work");

    public static final Codec<RoomTypeDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(RoomTypeDef::name),
            Codec.STRING.optionalFieldOf("kind", "work").forGetter(RoomTypeDef::kind),
            Codec.INT.optionalFieldOf("min_floor", 4).forGetter(RoomTypeDef::minFloor),
            Requirement.CODEC.listOf().optionalFieldOf("requires", List.of()).forGetter(RoomTypeDef::requires),
            Codec.INT.optionalFieldOf("rank", 0).forGetter(RoomTypeDef::rank),
            Codec.DOUBLE.optionalFieldOf("leisure", 0.0).forGetter(RoomTypeDef::leisure),
            ResourceLocation.CODEC.optionalFieldOf("category", WORK).forGetter(RoomTypeDef::category),
            Codec.STRING.optionalFieldOf("description", "").forGetter(RoomTypeDef::description),
            ResourceLocation.CODEC.optionalFieldOf("icon").forGetter(RoomTypeDef::icon),
            Codec.INT.optionalFieldOf("min_beds", 0).forGetter(RoomTypeDef::minBeds),
            Codec.INT.optionalFieldOf("max_beds", -1).forGetter(RoomTypeDef::maxBeds),
            ResourceLocation.CODEC.optionalFieldOf("thought").forGetter(RoomTypeDef::thought),
            ResourceLocation.CODEC.listOf().optionalFieldOf("policies", List.of()).forGetter(RoomTypeDef::policies),
            Codec.INT.optionalFieldOf("min_level", 1).forGetter(RoomTypeDef::minLevel),
            Codec.STRING.optionalFieldOf("residents", "any").forGetter(RoomTypeDef::residents),
            Feature.CODEC.listOf().optionalFieldOf("optional", List.of()).forGetter(RoomTypeDef::optional))
            .apply(i, RoomTypeDef::new));

    /** {@code block} is a block id or {@code #tag}. */
    public record Requirement(String block, int count) {
        public static final Codec<Requirement> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("block").forGetter(Requirement::block),
                Codec.INT.optionalFieldOf("count", 1).forGetter(Requirement::count))
                .apply(i, Requirement::new));

        public boolean isTag() {
            return block.startsWith("#");
        }

        public ResourceLocation id() {
            return ResourceLocation.parse(isTag() ? block.substring(1) : block);
        }

        /** Whether a block state is this block, or in this tag. */
        public boolean matches(net.minecraft.world.level.block.state.BlockState state) {
            return isTag() ? state.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK, id()))
                    : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(id());
        }
    }

    /** An optional feature: {@code count} of a block or {@code #tag}, called {@code name}, worth {@code quality}. */
    public record Feature(String name, String block, int count, double quality) {
        public static final Codec<Feature> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Feature::name),
                Codec.STRING.fieldOf("block").forGetter(Feature::block),
                Codec.INT.optionalFieldOf("count", 1).forGetter(Feature::count),
                Codec.DOUBLE.optionalFieldOf("quality", 5.0).forGetter(Feature::quality))
                .apply(i, Feature::new));

        public Requirement asRequirement() {
            return new Requirement(block, count);
        }
    }

    public boolean home() {
        return kind.equals("home");
    }

    /** Whether a colonist of this status may live here (homes). */
    public boolean admits(boolean slave) {
        return switch (residents) {
            case "free" -> !slave;
            case "slave" -> slave;
            default -> true;
        };
    }
}
