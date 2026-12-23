package com.porcupinestudios.tardisrb.creature.zygon.client;

import com.porcupinestudios.tardisrb.creature.zygon.Skarasen;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * The Skarasen. The neck and tail are chains that a wave runs down as it swims and that lag behind its turns; the
 * paddles row in the water and carry it on land; a bite throws the whole neck forward.
 */
public class SkarasenModel extends HierarchicalModel<Skarasen> {
    private static final int NECK = 6;
    private static final int TAIL = 5;

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart[] neck = new ModelPart[NECK];
    private final ModelPart[] tail = new ModelPart[TAIL];
    private final ModelPart head;
    private final ModelPart jaw;
    private final ModelPart[] paddles = new ModelPart[4];
    private float partial;

    public SkarasenModel(ModelPart root) {
        this.root = root;
        body = root.getChild("body");
        ModelPart at = body;
        for (int i = 0; i < NECK; i++) {
            neck[i] = at = at.getChild("neck" + i);
        }
        head = at.getChild("head");
        jaw = head.getChild("jaw");
        at = body;
        for (int i = 0; i < TAIL; i++) {
            tail[i] = at = at.getChild("tail" + i);
        }
        for (int i = 0; i < 4; i++) {
            paddles[i] = body.getChild("paddle" + i);
        }
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void prepareMobModel(Skarasen beast, float swing, float amount, float partial) {
        this.partial = partial;
    }

    @Override
    public void setupAnim(Skarasen beast, float swing, float amount, float age, float headYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        boolean swims = beast.isInWater();
        float pace = age * 0.06f + swing * 0.25f;
        float lag = beast.bend(partial) * Mth.DEG_TO_RAD;
        float bite = beast.bite(partial);
        float yaw = Mth.clamp(headYaw, -60, 60) * Mth.DEG_TO_RAD / NECK;
        float pitch = headPitch * Mth.DEG_TO_RAD / NECK;

        body.y += Mth.sin(pace) * (swims ? 1.6f : 0.4f);
        body.zRot += Mth.cos(swing * 0.3f) * 0.05f * amount * (swims ? 0.4f : 1);
        if (swims) {
            body.xRot += beast.getViewXRot(partial) * Mth.DEG_TO_RAD * 0.6f;
        }
        for (int i = 0; i < NECK; i++) {
            float wave = pace - i * 0.55f;
            neck[i].yRot += yaw + lag / NECK + Mth.sin(wave) * 0.05f;
            // at rest it curves up like a swan's; a bite straightens it out and down
            neck[i].xRot = neck[i].xRot * (1 - bite) + pitch + Mth.cos(wave) * 0.03f + bite * (i < 2 ? 0.3f : -0.02f);
        }
        head.xRot = head.xRot * (1 - bite * 0.8f) + pitch;
        jaw.xRot += 0.04f + Math.max(0, Mth.sin(age * 0.05f)) * 0.05f + bite * 0.85f;
        for (int i = 0; i < TAIL; i++) {
            tail[i].yRot += -lag / TAIL + Mth.sin(pace * 1.3f - i * 0.7f) * (0.07f + 0.09f * Math.min(1, amount));
            tail[i].xRot += Mth.cos(pace - i * 0.5f) * 0.03f;
        }
        for (int i = 0; i < 4; i++) {
            float side = i % 2 == 0 ? 1 : -1;
            float phase = (i == 0 || i == 3 ? 0 : Mth.PI) + (swims ? pace * 1.4f : swing * 0.35f);
            if (swims) {
                paddles[i].zRot += side * (Mth.sin(phase) * 0.3f - 0.1f);
                paddles[i].yRot += side * Mth.cos(phase) * 0.35f;
            } else {
                paddles[i].yRot += side * Mth.cos(phase) * 0.6f * amount;
                paddles[i].zRot += side * (0.28f - Math.max(0, Mth.sin(phase)) * 0.35f * amount);
            }
        }
    }
}
