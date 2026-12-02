package com.porcupinestudios.lotrport.world.delve;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrPort;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Loot function {@code lotr_port:delve_map} (Aaron 2026-12-02: map fragments to collect instead of arrows on the
 * floor): turns the stack into a locked vanilla map of the delve level the chest stands on, over the map square
 * (vanilla's grid at {@code scale}) holding the chest, drawn from the plan ({@link DelveMap}): the great road, side
 * roads, side passages, rooms, halls and stairs on parchment torn to a ragged piece about {@code coverage} across.
 * The map tracks its holder, so it shows where they stand. Outside the delve, or between levels, it gives nothing.
 */
public final class DelveMapFunction extends LootItemConditionalFunction {
    public static final MapCodec<DelveMapFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i)
            .and(i.group(
                    ResourceLocation.CODEC.fieldOf("delve").forGetter(f -> f.delve),
                    Codec.intRange(0, 4).optionalFieldOf("scale", 2).forGetter(f -> f.scale),
                    Codec.doubleRange(0.1, 1.5).optionalFieldOf("coverage", 0.7).forGetter(f -> f.coverage)))
            .apply(i, DelveMapFunction::new));

    private static final DeferredRegister<LootItemFunctionType<?>> TYPES =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, LotrPort.MOD_ID);
    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<DelveMapFunction>> TYPE =
            TYPES.register("delve_map", () -> new LootItemFunctionType<>(CODEC));

    /** Map colours by chart code: rock (parchment), passage, side road, great road, room, hall, stair. */
    private static final byte[] COLOURS = {
            MapColor.SAND.getPackedId(MapColor.Brightness.NORMAL),
            MapColor.COLOR_BROWN.getPackedId(MapColor.Brightness.NORMAL),
            MapColor.COLOR_BROWN.getPackedId(MapColor.Brightness.LOW),
            MapColor.COLOR_RED.getPackedId(MapColor.Brightness.NORMAL),
            MapColor.WOOD.getPackedId(MapColor.Brightness.LOW),
            MapColor.COLOR_RED.getPackedId(MapColor.Brightness.LOW),
            MapColor.COLOR_BLACK.getPackedId(MapColor.Brightness.NORMAL)};

    private final ResourceLocation delve;
    private final int scale;
    private final double coverage;

    private DelveMapFunction(List<LootItemCondition> conditions, ResourceLocation delve, int scale, double coverage) {
        super(conditions);
        this.delve = delve;
        this.scale = scale;
        this.coverage = coverage;
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    @Override
    public LootItemFunctionType<DelveMapFunction> getType() {
        return TYPE.get();
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null) {
            return ItemStack.EMPTY;
        }
        ItemStack map = fragment(context.getLevel(), delve, (int) Math.floor(origin.x), (int) Math.floor(origin.y),
                (int) Math.floor(origin.z), scale, coverage, context.getRandom().nextLong());
        return map == null ? ItemStack.EMPTY : map;
    }

    /**
     * A map fragment of a delve's level at a spot, as a filled map, or null if the delve isn't loaded or the spot
     * isn't on one of its levels.
     */
    public static ItemStack fragment(ServerLevel level, ResourceLocation delve, int x, int y, int z, int scale,
            double coverage, long salt) {
        DelveFeature.Config config = DelveFeature.config(level.getServer(), delve).orElse(null);
        if (config == null) {
            return null;
        }
        DelvePlan plan = DelveFeature.plan(level.getServer(), config, level.getSeed());
        if (!plan.touches(x, z, x, z)) {
            return null;
        }
        MapItemSavedData data = MapItemSavedData.createFresh(x, z, (byte) scale, true, false, level.dimension());
        int step = 1 << scale;
        int x0 = data.centerX - 64 * step;
        int z0 = data.centerZ - 64 * step;
        DelveMap fragment = DelveMap.of(plan, x, y, z, x0, z0, step, 128, coverage, salt);
        if (fragment == null) {
            return null;
        }
        for (int j = 0; j < 128; j++) {
            for (int i = 0; i < 128; i++) {
                byte code = fragment.pixels[j * 128 + i];
                if (code >= 0) {
                    data.setColor(i, j, COLOURS[code]);
                }
            }
        }
        MapId id = level.getFreeMapId();
        level.setMapData(id, data.locked());
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        map.set(DataComponents.MAP_ID, id);
        map.set(DataComponents.ITEM_NAME, Component.translatableWithFallback(
                "item.lotr_port.delve_map." + plan.spec.name, "Map fragment of " + title(plan.spec.name)));
        String levelName = DelveMap.levelName(plan, fragment.level);
        map.set(DataComponents.LORE, new ItemLore(List.of(Component.translatableWithFallback(
                "item.lotr_port.delve_map.level." + levelName, title(levelName)))));
        return map;
    }

    /** "level_7" to "Level 7", "moria" to "Moria" (the fallback when no language file names it). */
    private static String title(String id) {
        String s = id.replace('_', ' ');
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
