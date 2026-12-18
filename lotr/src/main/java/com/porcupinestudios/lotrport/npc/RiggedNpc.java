package com.porcupinestudios.lotrport.npc;

import com.porcupinestudios.ringbearer.api.navigation.LargeNavigation;
import com.porcupinestudios.ringbearer.api.navigation.SizeProfile;
import com.porcupinestudios.ringbearer.api.navigation.Steering;
import com.porcupinestudios.ringbearer.api.navigation.SteeringMoveControl;
import com.porcupinestudios.ringbearer.api.rig.RigDef;
import com.porcupinestudios.ringbearer.api.rig.RigDriver;
import com.porcupinestudios.ringbearer.api.rig.RigHost;
import com.porcupinestudios.ringbearer.api.rig.RigPart;
import com.porcupinestudios.ringbearer.api.rig.RigPose;
import com.porcupinestudios.ringbearer.api.rig.RigSkeleton;
import com.porcupinestudios.ringbearer.api.rig.RigState;
import com.porcupinestudios.ringbearer.api.rig.Rigs;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * An NPC drawn on a procedural rig: legs placed on the real ground by IK, the body tilting to fit them, and hitboxes
 * per body part. It is a {@link LotrNpc} in every other way (type, faction, behaviours, AI); spawns of an NPC type named
 * by a rig file become this entity ({@link LotrNpc#entityTypeFor}). The rig itself is the shared API's
 * ({@code ringbearer_api} {@link RigDriver}, since 2026-12-05); this class keeps LOTR's names for it.
 */
public class RiggedNpc extends LotrNpc implements RigHost, SizeProfile.Named {
    public static final int MAX_PARTS = RigDriver.MAX_PARTS;
    public static final float CROUCH = RigDriver.CROUCH;
    public static final String ACTION = RigDriver.ACTION;
    public static final String ACTION_N = RigDriver.ACTION_N;
    public static final String ACTION_YAW = RigDriver.ACTION_YAW;
    public static final String FLINCH = RigDriver.FLINCH;
    public static final String FLINCH_N = RigDriver.FLINCH_N;
    public static final String SEATED = RigDriver.SEATED;
    public static final String SEAT_YAW = RigDriver.SEAT_YAW;

    private final RigDriver rig;

    public RiggedNpc(EntityType<? extends RiggedNpc> type, Level level) {
        super(type, level);
        rig = new RigDriver(this);
        setId(ENTITY_COUNTER.getAndAdd(MAX_PARTS + 1) + 1);
        moveControl = new SteeringMoveControl(this);
    }

    // ---- moving a big body: the API's large navigation (api/docs/large-navigation.md), its profile named after the
    // NPC type (data/lotr_port/ringbearer/navigation/<type>.json), since every rigged NPC is one entity type

    @Override
    public ResourceLocation navigationProfile() {
        return typeId();
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new LargeNavigation(this, level);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (!level().isClientSide || !Steering.lerpTo(this, x, y, z, yRot)) {
            super.lerpTo(x, y, z, yRot, xRot, steps);
        }
    }

    @Override
    public void aiStep() {
        if (level().isClientSide) {
            Steering.step(this);
        }
        super.aiStep();
    }

    // ---- RigHost

    @Override
    public RigDriver rig() {
        return rig;
    }

    @Nullable
    @Override
    public RigSkeleton findRig() {
        return Rigs.forType(level(), typeId());
    }

    @Override
    public float rigState(String key) {
        return state(key);
    }

    @Override
    public void setRigState(String key, float value) {
        setState(key, value);
    }

    @Override
    public boolean rigAlly(Entity other) {
        return sameSide(other);
    }

    // ---- the entity, forwarded to the rig

    @Override
    public void setId(int id) {
        super.setId(id);
        if (rig != null) {
            rig.setIds(id);
        }
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return rig.parts();
    }

    @Override
    public void tick() {
        super.tick();
        rig.tick();
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (rig.sitProgress(1) <= 0) { // a sitting king isn't shoved off his throne
            super.knockback(strength, x, z);
        }
    }

    @Override
    public boolean isPushable() {
        return !rig.still() && super.isPushable();
    }

    @Override
    public boolean canCollideWith(Entity other) {
        return !rig.ownPart(other) && super.canCollideWith(other);
    }

    @Override
    protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose p) {
        net.minecraft.world.entity.EntityDimensions d = super.getDefaultDimensions(p);
        return rig == null ? d : rig.dimensions(d); // null while still constructing
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return rig.cullingBox(super.getBoundingBoxForCulling());
    }

    // ---- LOTR's names for the rig

    @Nullable
    public RigSkeleton skeleton() {
        return rig.skeleton();
    }

    @Nullable
    public RigState rigState() {
        return rig.rigState();
    }

    @Nullable
    public RigPose renderPose() {
        return rig.renderPose();
    }

    public float rigScale() {
        return rig.scale();
    }

    public RigState.Body body(float partial) {
        return rig.body(partial);
    }

    public int playAction(String name, float yaw) {
        return rig.playAction(name, yaw);
    }

    public void stopAction() {
        rig.stopAction();
    }

    @Nullable
    public String action() {
        return rig.action();
    }

    public int actionTicks() {
        return rig.actionTicks();
    }

    @Nullable
    public String lastPartHit(int within) {
        return rig.lastPartHit(within);
    }

    public Vec3 bonePoint(String bone, float x, float y, float z) {
        return rig.bonePoint(bone, x, y, z);
    }

    public boolean hidden() {
        return rig.hidden();
    }

    public float hideProgress(float partial) {
        return rig.hideProgress(partial);
    }

    public boolean asBlocks() {
        return rig.asBlocks();
    }

    public boolean seated() {
        return rig.seated();
    }

    public void setSeated(boolean sit, float yaw) {
        rig.setSeated(sit, yaw);
    }

    public float sitProgress(float partial) {
        return rig.sitProgress(partial);
    }

    public boolean hurtPart(RigPart part, DamageSource source, float amount) {
        return rig.hurtPart(part, source, amount);
    }

    public static BlockState hideBlock(RigDef.Hide hide) {
        return RigDriver.block(hide.block());
    }

    public static BlockState block(String id) {
        return RigDriver.block(id);
    }
}
