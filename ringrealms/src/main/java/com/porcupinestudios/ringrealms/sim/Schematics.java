package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.state.BuildOrder;
import com.porcupinestudios.ringrealms.state.Colony;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Create's schematics as blueprints (Aaron, 2026-12-02: "create's schematics work fine"), read without a compile
 * dependency on Create: a deployed schematic item carries its file name, owner, anchor, rotation and mirror as data
 * components ({@code create:schematic_*}), and the server keeps uploaded files in
 * {@code schematics/uploaded/<owner>/<file>}. Not yet checked against a running Create (the component names come
 * from Create 6's source as remembered); {@code /ringrealms build} works without Create.
 */
public final class Schematics {
    private Schematics() {}

    private static Object component(ItemStack stack, String id) {
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.parse(id));
        return type == null ? null : stack.get(type);
    }

    public static boolean isSchematic(ItemStack stack) {
        return component(stack, "create:schematic_file") != null;
    }

    /** Gives the colony's builders the schematic's blueprint. */
    public static Component order(ServerLevel level, Colony colony, ItemStack stack, ServerPlayer player) {
        Object file = component(stack, "create:schematic_file");
        Object owner = component(stack, "create:schematic_owner");
        Object anchor = component(stack, "create:schematic_anchor");
        Object deployed = component(stack, "create:schematic_deployed");
        if (file == null || !(anchor instanceof BlockPos pos) || Boolean.FALSE.equals(deployed)) {
            return Component.translatable("ringrealms.build.not_deployed");
        }
        Object rotation = component(stack, "create:schematic_rotation");
        Object mirror = component(stack, "create:schematic_mirror");
        String who = owner == null ? player.getGameProfile().getName() : owner.toString();
        String source = "file:schematics/uploaded/" + who + "/" + file;
        BuildOrder order = new BuildOrder(source, pos, name(rotation), name(mirror), 0, 0, 0);
        if (Building.pieces(level, order).isEmpty()) {
            return Component.translatable("ringrealms.build.no_file", source.substring(5));
        }
        colony.builds.add(order);
        return Component.translatable("ringrealms.build.ordered", file.toString(),
                Building.pieces(level, order).size());
    }

    private static String name(Object enumValue) {
        if (enumValue instanceof net.minecraft.util.StringRepresentable s) {
            return s.getSerializedName();
        }
        return enumValue == null ? "none" : enumValue.toString().toLowerCase(java.util.Locale.ROOT);
    }
}
