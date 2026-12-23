package com.porcupinestudios.tardisrb.creature.sontaran.client;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * Sontaran armour on a person. The bones ({@code assets/tardis_rb/sontaran/suit.json}) hang on the vanilla body's, and
 * each is named {@code <part>_<slot>}, so a piece shows only its own.
 */
public final class SuitModel extends HumanoidModel<LivingEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(TardisRB.id("sontaran_suit"), "main");
    private static final String FILE = "/assets/tardis_rb/sontaran/suit.json";
    private static final Map<EquipmentSlot, String> ENDS = new EnumMap<>(Map.of(EquipmentSlot.HEAD, "_head",
            EquipmentSlot.CHEST, "_chest", EquipmentSlot.LEGS, "_legs", EquipmentSlot.FEET, "_feet"));
    private static final String[] PARTS = {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};

    private SuitModel(ModelPart root, EquipmentSlot slot) {
        super(root);
        for (String part : PARTS) {
            for (String end : ENDS.values()) {
                if (root.getChild(part).hasChild(part + end)) {
                    root.getChild(part).getChild(part + end).visible = end.equals(ENDS.get(slot));
                }
            }
        }
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        // the vanilla bones stay where they are, without their boxes
        Map<String, PartPose> at = Map.of(
                "right_arm", PartPose.offset(-5, 2, 0),
                "left_arm", PartPose.offset(5, 2, 0),
                "right_leg", PartPose.offset(-1.9f, 12, 0),
                "left_leg", PartPose.offset(1.9f, 12, 0));
        for (String part : PARTS) {
            mesh.getRoot().addOrReplaceChild(part, CubeListBuilder.create(), at.getOrDefault(part,
                    PartPose.ZERO));
        }
        mesh.getRoot().addOrReplaceChild("hat", CubeListBuilder.create(),
                PartPose.ZERO);
        return ModelFile.read(FILE, mesh);
    }

    /** One model per slot, made when first worn. */
    public static IClientItemExtensions extension() {
        return new IClientItemExtensions() {
            private final Map<EquipmentSlot, SuitModel> models = new EnumMap<>(EquipmentSlot.class);

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot,
                    HumanoidModel<?> original) {
                return models.computeIfAbsent(slot, s -> new SuitModel(Minecraft.getInstance().getEntityModels()
                        .bakeLayer(LAYER), s));
            }
        };
    }
}
