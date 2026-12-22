package com.porcupinestudios.tardisrb.creature.silurian.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silurian.ShelterRaptor;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Draws shelter raptors. */
public final class RaptorRenderer extends MobRenderer<ShelterRaptor, RaptorModel> {
    private static final ResourceLocation SKIN = TardisRB.id("textures/entity/silurian/raptor.png");

    public RaptorRenderer(EntityRendererProvider.Context context) {
        super(context, new RaptorModel(context.bakeLayer(RaptorModel.LAYER)), 0.7F);
    }

    @Override
    public ResourceLocation getTextureLocation(ShelterRaptor r) {
        return SKIN;
    }
}
