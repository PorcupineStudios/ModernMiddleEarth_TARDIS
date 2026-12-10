package com.porcupinestudios.ringrealms.client;

import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.body.WorkAnimation;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** The player model, playing a colonist's work animation ({@link ColonistAnimations}) over its usual pose. */
public class ColonistModel extends PlayerModel<ColonistEntity> {
    public ColonistModel(ModelPart root, boolean slim) {
        super(root, slim);
    }

    @Override
    public void setupAnim(ColonistEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks,
            float netHeadYaw, float headPitch) {
        this.riding = entity.sitting(); // legs forward on a seat (body/OffWork)
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        String id = entity.animation();
        WorkAnimation anim = id.isEmpty() ? null : ColonistAnimations.get(id);
        if (anim == null) {
            return;
        }
        // each colonist starts at its own point, so a room of smiths doesn't strike in step
        float t = anim.time((ageInTicks + Math.floorMod(entity.getId() * 37, 200)) / 20f);
        for (Map.Entry<String, WorkAnimation.Bone> b : anim.bones().entrySet()) {
            ModelPart part = part(b.getKey());
            if (part == null) {
                continue;
            }
            boolean head = part == this.head;
            if (!head) {
                part.resetPose();
            }
            WorkAnimation.Channel rot = b.getValue().rotation();
            if (rot.present()) {
                float[] r = rot.at(t);
                part.xRot += -r[0] * Mth.DEG_TO_RAD;
                part.yRot += -r[1] * Mth.DEG_TO_RAD;
                part.zRot += r[2] * Mth.DEG_TO_RAD;
            }
            WorkAnimation.Channel pos = b.getValue().position();
            if (pos.present()) {
                float[] p = pos.at(t);
                part.x += -p[0];
                part.y += -p[1];
                part.z += p[2];
            }
        }
        this.hat.copyFrom(this.head);
        this.jacket.copyFrom(this.body);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightSleeve.copyFrom(this.rightArm);
        this.leftPants.copyFrom(this.leftLeg);
        this.rightPants.copyFrom(this.rightLeg);
    }

    private ModelPart part(String bone) {
        return switch (bone) {
            case "head" -> head;
            case "body" -> body;
            case "rightarm" -> rightArm;
            case "leftarm" -> leftArm;
            case "rightleg" -> rightLeg;
            case "leftleg" -> leftLeg;
            default -> null;
        };
    }
}
