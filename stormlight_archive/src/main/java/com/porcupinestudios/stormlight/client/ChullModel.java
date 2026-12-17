package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Chull;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;

/**
 * The chull, rigged from {@code models/entity/chull.json} ({@code tools/chull.py}). Animations:
 * <ul>
 * <li>walking: a tripod gait, as insects and crabs walk (front and back legs of one side with the middle leg of the
 * other), each leg swinging fore and aft and lifting on its forward stroke; the body rocks and bobs with the step;</li>
 * <li>idle: breathing, antennae and eyestalks drifting, mandibles working, the tail plates flexing, the claws half
 * open;</li>
 * <li>looking: the head and eyestalks turn toward what it looks at;</li>
 * <li>the clack (keyframes, {@link #CLACK}): it lifts its claws and snaps them three times, on {@link Chull#CLACK}.</li>
 * </ul>
 */
public class ChullModel extends HierarchicalModel<Chull> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("chull"), "main");

    /** The claw clack: claws up and three snaps, 0.9 s. */
    public static final AnimationDefinition CLACK = clack();

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart[] tail = new ModelPart[3];
    private final ModelPart[] legs = new ModelPart[6];
    private final ModelPart[] antennae = new ModelPart[2];
    private final ModelPart[] eyestalks = new ModelPart[2];
    private final ModelPart[] mandibles = new ModelPart[2];
    private final ModelPart[] arms = new ModelPart[2];
    private final ModelPart[] jaws = new ModelPart[2];

    public ChullModel(ModelPart root) {
        this.root = root;
        this.body = part("body");
        this.head = part("head");
        for (int i = 0; i < 3; i++) {
            tail[i] = part("tail" + (i + 1));
        }
        String[] sides = {"left", "right"};
        for (int s = 0; s < 2; s++) {
            for (int i = 0; i < 3; i++) {
                legs[s * 3 + i] = part("leg_" + sides[s] + "_" + i);
            }
            antennae[s] = part("antenna_" + sides[s]);
            eyestalks[s] = part("eyestalk_" + sides[s]);
            mandibles[s] = part("mandible_" + sides[s]);
            arms[s] = part("arm_" + sides[s]);
            jaws[s] = part("jaw_" + sides[s]);
        }
    }

    public static LayerDefinition createLayer() {
        return JsonEntityModel.load("chull");
    }

    private ModelPart part(String name) {
        return getAnyDescendantWithName(name).orElseThrow(() -> new IllegalStateException("chull rig has no " + name));
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Chull chull, float limbSwing, float limbSwingAmount, float age, float netHeadYaw,
                          float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float amount = Math.min(limbSwingAmount * 1.6f, 1f);
        float f = limbSwing * 0.9f;

        // walking: tripod gait
        for (int s = 0; s < 2; s++) {
            float side = s == 0 ? -1 : 1;
            for (int i = 0; i < 3; i++) {
                ModelPart leg = legs[s * 3 + i];
                float phase = ((i % 2 == 0) == (s == 0)) ? 0 : Mth.PI;
                float swing = Mth.cos(f + phase) * 0.45f * amount;
                float lift = Math.max(0, Mth.sin(f + phase)) * 0.4f * amount;
                leg.yRot += swing * -side;
                leg.zRot += lift * -side;
            }
        }
        body.y += Mth.sin(age * 0.08f) * 0.35f + Math.abs(Mth.cos(f)) * 0.6f * amount;
        body.zRot += Mth.cos(f) * 0.035f * amount;
        body.xRot += Mth.sin(f * 2) * 0.015f * amount;

        // looking
        head.yRot += netHeadYaw * Mth.DEG_TO_RAD * 0.45f;
        head.xRot += headPitch * Mth.DEG_TO_RAD * 0.3f;

        // idle life
        for (int s = 0; s < 2; s++) {
            float side = s == 0 ? -1 : 1;
            antennae[s].xRot += Mth.sin(age * 0.13f + s * 1.7f) * 0.09f + Mth.sin(f) * 0.05f * amount;
            antennae[s].yRot += Mth.cos(age * 0.09f + s) * 0.07f * side;
            eyestalks[s].zRot += Mth.sin(age * 0.06f + s * 2.3f) * 0.1f;
            eyestalks[s].yRot += netHeadYaw * Mth.DEG_TO_RAD * 0.35f;
            mandibles[s].yRot += Mth.sin(age * 0.55f) * 0.18f * side;
            arms[s].xRot += Mth.sin(age * 0.05f + s) * 0.04f + Mth.cos(f + s * Mth.PI) * 0.08f * amount;
            jaws[s].xRot += (0.5f + 0.5f * Mth.sin(age * 0.07f + s * 2)) * 0.18f;
        }
        for (int i = 0; i < 3; i++) {
            tail[i].xRot += Mth.sin(age * 0.06f - i * 0.6f) * 0.04f;
        }

        animate(chull.clackState, CLACK, age);
    }

    private static AnimationDefinition clack() {
        AnimationDefinition.Builder b = AnimationDefinition.Builder.withLength(0.9f);
        for (String side : new String[] {"left", "right"}) {
            b.addAnimation("jaw_" + side, new AnimationChannel(AnimationChannel.Targets.ROTATION,
                    key(0f, 0), key(0.1f, 45), key(0.2f, 0), key(0.35f, 45), key(0.45f, 0), key(0.6f, 45), key(0.7f, 0),
                    key(0.9f, 0)));
            b.addAnimation("arm_" + side, new AnimationChannel(AnimationChannel.Targets.ROTATION,
                    new Keyframe(0f, KeyframeAnimations.degreeVec(0, 0, 0), AnimationChannel.Interpolations.CATMULLROM),
                    new Keyframe(0.15f, KeyframeAnimations.degreeVec(-25, 0, 0), AnimationChannel.Interpolations.CATMULLROM),
                    new Keyframe(0.75f, KeyframeAnimations.degreeVec(-25, 0, 0), AnimationChannel.Interpolations.CATMULLROM),
                    new Keyframe(0.9f, KeyframeAnimations.degreeVec(0, 0, 0), AnimationChannel.Interpolations.CATMULLROM)));
        }
        return b.build();
    }

    private static Keyframe key(float t, float jawDegrees) {
        return new Keyframe(t, KeyframeAnimations.degreeVec(jawDegrees, 0, 0), AnimationChannel.Interpolations.LINEAR);
    }
}
