package com.porcupinestudios.tardisrb.creature.kantrofarri.client;

import com.porcupinestudios.tardisrb.creature.kantrofarri.DreamCrab;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** The crab, 32 model pixels to a block: curled like a fist, standing on its claws, or wrapped round a head. */
final class CrabModel extends HierarchicalModel<DreamCrab> {
    /** Where the living renderer's ground is, in model pixels at half size. */
    private static final float GROUND = 24;
    /** How high the palm is held, standing and curled. */
    private static final float STAND = 9.5F;
    private static final float CURLED = 5;
    private static final int FINGERS = 6;
    /** When in the stride each finger lifts: neighbours never together. */
    private static final float[] PHASE = {0, 0.5F, 0.66F, 0.16F, 0.33F, 0.83F};

    private final ModelPart root;
    private final ModelPart all;
    private final ModelPart palm;
    private final ModelPart proboscis;
    private final ModelPart[][] fingers = new ModelPart[FINGERS][3];
    private final ModelPart[] trails = new ModelPart[3];

    CrabModel(ModelPart root) {
        this.root = root;
        all = root.getChild("all");
        palm = all.getChild("palm");
        proboscis = palm.getChild("proboscis");
        for (int i = 0; i < FINGERS; i++) {
            String n = "f" + (i + 1);
            fingers[i][0] = palm.getChild(n + "a");
            fingers[i][1] = fingers[i][0].getChild(n + "b");
            fingers[i][2] = fingers[i][1].getChild(n + "c");
        }
        for (int i = 0; i < trails.length; i++) {
            trails[i] = palm.getChild("trail" + i);
        }
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(DreamCrab crab, float swing, float amount, float age, float yaw, float pitch) {
        if (crab.state() == DreamCrab.State.GRIPPING) {
            grip(age, GROUND - crab.getBbHeight() * 16);
            return;
        }
        float spread = Mth.lerp(Mth.frac(age), crab.spreadO, crab.spread);
        reset();
        float open = spread * spread * (3 - 2 * spread);
        float breath = Mth.sin(age * 0.09F) * (0.25F + 0.4F * open);
        float height = Mth.lerp(open, CURLED, STAND) + breath + Mth.abs(Mth.sin(swing * 1.4F)) * amount;
        if (crab.onCeiling()) {
            all.zRot = Mth.PI;
            all.y = GROUND - crab.getBbHeight() * 32 + height;
        } else {
            all.y = GROUND - height;
        }
        palm.xRot = -0.12F * open + Mth.sin(swing * 1.4F) * 0.05F * amount;
        palm.zRot = Mth.sin(swing * 0.7F) * 0.08F * amount;
        proboscis.yScale = 0.3F + 0.2F * open;
        for (int i = 0; i < FINGERS; i++) {
            float t = Mth.frac(swing * 0.22F + PHASE[i]);
            // three tenths of the stride in the air, reaching forward; the rest on the ground, pushing back
            float lift = t < 0.3F ? Mth.sin(t / 0.3F * Mth.PI) : 0;
            float reach = t < 0.3F ? t / 0.3F * 2 - 1 : 1 - (t - 0.3F) / 0.7F * 2;
            float side = i % 2 == 0 ? 1 : -1;
            // restless when it stands still: one finger, then another, feels about
            float feel = Math.max(0, Mth.sin(age * 0.13F + i * 2.4F) - 0.8F) * 2.2F * open * (1 - amount);
            fingers[i][0].xRot = Mth.lerp(open, 0.75F, -0.52F) - lift * 0.45F * amount - feel;
            fingers[i][0].yRot += side * reach * 0.34F * amount * (i >= 4 ? -1 : 1);
            fingers[i][1].xRot = Mth.lerp(open, 1.75F, 1.2F) - lift * 0.25F * amount + feel * 0.6F;
            fingers[i][2].xRot = Mth.lerp(open, 1.35F, 0.55F) + lift * 0.3F * amount;
        }
        for (int i = 0; i < trails.length; i++) {
            trails[i].yRot += Mth.sin(age * 0.2F + i * 2 + swing) * 0.25F;
        }
    }

    /** Over a face: the palm on it, the fingers round the head, working. {@code y} is where the palm goes. */
    void grip(float age, float y) {
        reset();
        all.y = y;
        all.xRot = Mth.HALF_PI;
        palm.yRot = Mth.PI;
        float squeeze = Mth.sin(age * 0.16F) * 0.05F;
        proboscis.yScale = 1.3F;
        for (int i = 0; i < FINGERS; i++) {
            fingers[i][0].xRot = -0.05F + squeeze;
            fingers[i][1].xRot = 1.15F + squeeze + (i >= 4 ? 0.1F : 0);
            fingers[i][2].xRot = 0.6F + squeeze * 2;
        }
        for (int i = 0; i < trails.length; i++) {
            trails[i].xRot = 0.9F + Mth.sin(age * 0.1F + i) * 0.1F;
        }
    }

    private void reset() {
        root.getAllParts().forEach(ModelPart::resetPose);
    }
}
