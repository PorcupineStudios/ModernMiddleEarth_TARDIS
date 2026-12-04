package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A work site type ({@code ringrealms/site/<id>.json}): a fenced area outside (a farm, orchard, forestry, ranch),
 * found by a fill over fences that ignores height and only looks at the floor. The best fitting type wins.
 *
 * @param name shown name
 * @param minArea fewest cells
 * @param maxArea most cells (the fill stops beyond, and the area doesn't count as fenced)
 * @param requires blocks on (or one above) the floor, and how many
 * @param rank its place in its tab (higher first)
 * @param cycleDays for farms: days a crop takes to ripen when unseen (seen crops grow by the game's own ticks)
 * @param yields per worked cell and cycle: items gathered (a farm reads its crop from the cells instead when
 *               {@code crop_from_cells} is set)
 * @param cropFromCells farms: yields come from the crops growing in the cells
 * @param category, description, icon, policies, minLevel as for rooms ({@link RoomTypeDef})
 * @param yieldPerk the colony modifier its yields are multiplied by (research perks and policies), {@code farm_yield}
 *                  unless set
 */
public record SiteTypeDef(String name, int minArea, int maxArea, List<RoomTypeDef.Requirement> requires, int rank,
        double cycleDays, List<Yield> yields, boolean cropFromCells, ResourceLocation category, String description,
        Optional<ResourceLocation> icon, List<ResourceLocation> policies, int minLevel, String yieldPerk) {
    public static final Codec<SiteTypeDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(SiteTypeDef::name),
            Codec.INT.optionalFieldOf("min_area", 9).forGetter(SiteTypeDef::minArea),
            Codec.INT.optionalFieldOf("max_area", 1024).forGetter(SiteTypeDef::maxArea),
            RoomTypeDef.Requirement.CODEC.listOf().optionalFieldOf("requires", List.of())
                    .forGetter(SiteTypeDef::requires),
            Codec.INT.optionalFieldOf("rank", 0).forGetter(SiteTypeDef::rank),
            Codec.DOUBLE.optionalFieldOf("cycle_days", 1.0).forGetter(SiteTypeDef::cycleDays),
            Yield.CODEC.listOf().optionalFieldOf("yields", List.of()).forGetter(SiteTypeDef::yields),
            Codec.BOOL.optionalFieldOf("crop_from_cells", false).forGetter(SiteTypeDef::cropFromCells),
            ResourceLocation.CODEC.optionalFieldOf("category", RoomTypeDef.WORK).forGetter(SiteTypeDef::category),
            Codec.STRING.optionalFieldOf("description", "").forGetter(SiteTypeDef::description),
            ResourceLocation.CODEC.optionalFieldOf("icon").forGetter(SiteTypeDef::icon),
            ResourceLocation.CODEC.listOf().optionalFieldOf("policies", List.of()).forGetter(SiteTypeDef::policies),
            Codec.INT.optionalFieldOf("min_level", 1).forGetter(SiteTypeDef::minLevel),
            Codec.STRING.optionalFieldOf("yield_perk", "farm_yield").forGetter(SiteTypeDef::yieldPerk))
            .apply(i, SiteTypeDef::new));

    public record Yield(net.minecraft.resources.ResourceLocation item, double perCell) {
        public static final Codec<Yield> CODEC = RecordCodecBuilder.create(i -> i.group(
                net.minecraft.resources.ResourceLocation.CODEC.fieldOf("item").forGetter(Yield::item),
                Codec.DOUBLE.fieldOf("per_cell").forGetter(Yield::perCell))
                .apply(i, Yield::new));
    }
}
