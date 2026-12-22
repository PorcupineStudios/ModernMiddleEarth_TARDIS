package com.porcupinestudios.tardisrb.creature.zygon.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.zygon.Skarasen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;

/** Draws the Skarasen, its eyes and the seams of its armour lit. */
public class SkarasenRenderer extends MobRenderer<Skarasen, SkarasenModel> {
    private static final ResourceLocation TEXTURE = TardisRB.id("textures/entity/zygon/skarasen.png");
    private static final RenderType GLOW = RenderType.eyes(TardisRB.id("textures/entity/zygon/skarasen_glow.png"));

    public SkarasenRenderer(EntityRendererProvider.Context context) {
        super(context, new SkarasenModel(BoxModels.load(context.getResourceManager(),
                TardisRB.id("zygon/model/skarasen.json"))), 2.2f);
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(Skarasen beast) {
        return TEXTURE;
    }

    /** The neck and tail reach far out of its box. */
    @Override
    public boolean shouldRender(Skarasen beast, Frustum frustum, double x, double y, double z) {
        return beast.shouldRender(x, y, z) && frustum.isVisible(beast.getBoundingBox().inflate(7));
    }
}
