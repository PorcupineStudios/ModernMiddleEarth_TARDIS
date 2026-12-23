package com.porcupinestudios.tardisrb.creature.angel.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.angel.AngelStatueBlockEntity.Wear;
import com.porcupinestudios.tardisrb.creature.angel.WeepingAngel;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Draws an angel in the stone its hunger and its wounds have left it. */
final class AngelRenderer extends MobRenderer<WeepingAngel, AngelModel> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(TardisRB.id("weeping_angel"), "main");
    private static final Map<Wear, ResourceLocation> SKINS = new EnumMap<>(Wear.class);

    static {
        for (Wear w : Wear.values()) {
            SKINS.put(w, TardisRB.id("textures/entity/weeping_angel/" + w.file() + ".png"));
        }
    }

    AngelRenderer(EntityRendererProvider.Context context) {
        super(context, new AngelModel(context.bakeLayer(LAYER)), 0); // no shadow: a statue has none
    }

    @Override
    public ResourceLocation getTextureLocation(WeepingAngel a) {
        return skin(Wear.at(a.fed() * (0.4F + 0.6F * a.getHealth() / a.getMaxHealth())));
    }

    static ResourceLocation skin(Wear wear) {
        return SKINS.get(wear);
    }

    /** The model is sculpted at twice a mob's size, for twice the detail. */
    @Override
    protected void scale(WeepingAngel a, PoseStack pose, float partialTick) {
        pose.scale(0.5F, 0.5F, 0.5F);
    }

    @Override
    protected float getFlipDegrees(WeepingAngel a) {
        return 0;
    }
}
