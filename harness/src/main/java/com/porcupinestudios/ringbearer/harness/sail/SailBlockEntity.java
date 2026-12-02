package com.porcupinestudios.ringbearer.harness.sail;

import com.porcupinestudios.ringbearer.harness.HarnessConfig;
import com.porcupinestudios.ringbearer.harness.HarnessMod;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.api.physics.force.ForceTotal;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;

/**
 * A sail's force (harness/docs/sails.md), faked for speed and steadiness. Once a tick: the wind at the sail (the
 * shared API's weather, at the sail's height, with gusts), less the ship's own motion there, is the apparent wind; its
 * angle off the bow reads the rig's polar (drive ahead, side force to leeward; nothing but a luffing drag in the no-go
 * zone); the canvas trims itself (eased out as the wind goes aft). When the wind crosses from one side to the other a
 * tack (over the bow: the canvas flogs across) or a jibe (over the stern: the boom slams across, a yaw kick) happens.
 * Each physics substep: that force as an impulse, applied low (between the centre of mass and the sail, {@code heel}),
 * its speed change capped ({@code sails.max_dv}). A table read and a few multiplies a sail: no flow solved.
 */
public class SailBlockEntity extends BlockEntity implements BlockEntitySubLevelActor {
    private final ForceTotal force = new ForceTotal();
    @Nullable private Vector3d forceLocal;
    private final Vector3d pointLocal = new Vector3d();
    @Nullable private Vector3d kickLocal;
    private int side;
    /** The canvas's trim off the centreline (degrees, + to starboard), sent to clients. */
    private float trim;
    private float sentTrim = Float.NaN;
    /** Client: the drawn trim, eased; and how full the canvas is (0 luffing .. 1 drawing). */
    public float clientTrim;
    public float clientTrimO;
    public float fill;

    public SailBlockEntity(BlockPos pos, BlockState state) {
        super(HarnessMod.SAIL_BE.get(), pos, state);
    }

    @Nullable
    SailRig rig() {
        return HarnessMod.SAIL_RIGS.of(getBlockState().getBlock());
    }

    Direction bow() {
        return getBlockState().getValue(HorizontalDirectionalBlock.FACING);
    }

    @Override
    public void sable$tick(ServerSubLevel subLevel) {
        SailRig rig = rig();
        if (rig == null || level == null || !HarnessConfig.SAILS.get()) {
            forceLocal = null;
            return;
        }
        Pose3dc pose = subLevel.logicalPose();
        Vector3d posL = new Vector3d(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5);
        Vector3d posW = pose.transformPosition(new Vector3d(posL));
        double[] wind = WindSource.at(level, posW.x, posW.y, posW.z, Math.max(1, posW.y - level.getSeaLevel()));
        double scale = HarnessConfig.WIND_SCALE.get();
        Vector3d vel = Sable.HELPER.getVelocity(level, subLevel, posL, new Vector3d());
        double ax = wind[0] * scale - vel.x;
        double az = wind[1] * scale - vel.z;
        Vector3d bowW = pose.transformNormal(new Vector3d(bow().getStepX(), 0, bow().getStepZ()));
        bowW.y = 0;
        if (bowW.lengthSquared() < 1e-6) {
            forceLocal = null;
            return;
        }
        bowW.normalize();
        double[] ang = SailPolar.angle(bowW.x, bowW.z, ax, az);
        double deg = ang[0];
        int sideNow = (int) ang[1];
        double apparent = Math.hypot(ax, az);
        double q = 0.5 * 1.2 * apparent * apparent; // dynamic pressure, N/m2
        double f = q * rig.area() * rig.force();
        double drive = SailPolar.table(rig.drive(), deg);
        double sideC = SailPolar.table(rig.side(), deg);
        // leeward: away from the side the wind comes over (starboard is (-z, x) of the bow)
        double lx = -sideNow * -bowW.z;
        double lz = -sideNow * bowW.x;
        Vector3d fW = new Vector3d(bowW.x * f * drive + lx * f * sideC, 0, bowW.z * f * drive + lz * f * sideC);
        forceLocal = pose.transformNormalInverse(fW);
        // the force acts low: between the centre of mass and the sail, so the ship heels a little and doesn't roll over
        MassData mass = subLevel.getMassTracker();
        double comY = mass.getCenterOfMass().y();
        pointLocal.set(posL.x, comY + (posL.y - comY) * rig.heel(), posL.z);
        // a tack or a jibe: the wind has crossed the bow or the stern
        if (side != 0 && sideNow != side && apparent > 1.5) {
            if (SailPolar.jibe(deg)) {
                // the boom slams across: a kick to the new leeward side at the sail (a yaw and a lurch)
                Vector3d kickW = new Vector3d(lx, 0, lz).mul(f * rig.jibeKick() / 20.0);
                kickLocal = pose.transformNormalInverse(kickW);
                level.playSound(null, BlockPos.containing(posW.x, posW.y, posW.z), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR,
                        SoundSource.BLOCKS, 0.5f, 0.7f);
            } else {
                level.playSound(null, BlockPos.containing(posW.x, posW.y, posW.z), SoundEvents.WOOL_BREAK,
                        SoundSource.BLOCKS, 0.8f, 0.6f);
            }
        }
        side = sideNow;
        trim = (float) (sideNow * -SailPolar.trim(rig, deg));
        if (Float.isNaN(sentTrim) || Math.abs(trim - sentTrim) > 3) {
            sentTrim = trim;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    public void sable$physicsTick(ServerSubLevel subLevel, RigidBodyHandle handle, double h) {
        Vector3d fl = forceLocal;
        if (fl == null) {
            return;
        }
        MassData mass = subLevel.getMassTracker();
        Vector3d impulse = new Vector3d(fl).mul(h);
        // steady: no more than max_dv of speed from one sail in one substep
        double dv = impulse.length() * mass.getInverseMass();
        double max = HarnessConfig.SAIL_MAX_DV.get();
        if (dv > max && dv > 0) {
            impulse.mul(max / dv);
        }
        force.applyImpulseAtPoint(mass, pointLocal, impulse);
        Vector3d kick = kickLocal;
        if (kick != null) {
            kickLocal = null;
            double kdv = kick.length() * mass.getInverseMass();
            if (kdv > max * 4 && kdv > 0) {
                kick.mul(max * 4 / kdv);
            }
            force.applyImpulseAtPoint(mass, new Vector3d(worldPosition.getX() + 0.5, pointLocal.y,
                    worldPosition.getZ() + 0.5), kick);
        }
        handle.applyForcesAndReset(force);
    }

    /** Client: ease the drawn trim toward the sent one; the canvas fills as it draws and flogs when it luffs. */
    void clientTick() {
        clientTrimO = clientTrim;
        clientTrim += (trim - clientTrim) * 0.15f;
        fill += ((Math.abs(trim) >= 12 ? 1 : 0.2f) - fill) * 0.1f;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putFloat("trim", trim);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        trim = tag.getFloat("trim");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putFloat("trim", trim);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
