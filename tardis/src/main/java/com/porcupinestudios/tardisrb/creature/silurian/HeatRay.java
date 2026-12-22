package com.porcupinestudios.tardisrb.creature.silurian;

import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.PacketDistributor;

/** A heat ray's shot, whoever fires it: burns what it meets first, warms the cold-blooded, melts ice, lights what burns. */
public final class HeatRay {
    private static final ResourceKey<DamageType> DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, TardisRB.id("heat_ray"));

    private HeatRay() {}

    /** Fires along a direction; returns what living thing it hit, or null. */
    public static LivingEntity fire(ServerLevel level, LivingEntity shooter, Vec3 from, Vec3 way, float damage) {
        SilurianSettings.Ray ray = SilurianData.settings().ray();
        Vec3 end = from.add(way.scale(ray.range()));
        BlockHitResult wall = level.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (wall.getType() != HitResult.Type.MISS) {
            end = wall.getLocation();
        }
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, shooter, from, end, new AABB(from, end).inflate(1),
                e -> e instanceof LivingEntity && e.isPickable() && !e.isSpectator() && e != shooter, 0.25F);
        LivingEntity struck = null;
        if (hit != null) {
            struck = (LivingEntity) hit.getEntity();
            // this kind of hit result only gives the entity's feet
            end = struck.getBoundingBox().inflate(0.25).clip(from, end).orElse(struck.getBoundingBox().getCenter());
            DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(DAMAGE), shooter);
            if (struck instanceof BodyHeat.ColdBlooded cold) {
                cold.heat().add(10);
                if (!(shooter instanceof BodyHeat.ColdBlooded)) {
                    struck.hurt(source, damage / 2);
                }
            } else if (struck.hurt(source, damage)) {
                struck.igniteForSeconds(ray.burn());
            }
        } else if (wall.getType() == HitResult.Type.BLOCK) {
            burn(level, shooter, wall);
        }
        level.sendParticles(ParticleTypes.LAVA, end.x, end.y, end.z, 5, 0.1, 0.1, 0.1, 0);
        level.playSound(null, from.x, from.y, from.z, SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 0.8F, 1.6F);
        PacketDistributor.sendToPlayersNear(level, null, from.x, from.y, from.z, 64, new SilurianNet.Beam(from, end));
        return struck;
    }

    private static void burn(ServerLevel level, LivingEntity shooter, BlockHitResult wall) {
        BlockPos pos = wall.getBlockPos();
        if (shooter instanceof Player p ? !level.mayInteract(p, pos) || !p.mayBuild() : !EventHooks.canEntityGrief(level, shooter)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        BlockPos front = pos.relative(wall.getDirection());
        if (state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE)) {
            level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
        } else if (state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) {
            level.removeBlock(pos, false);
        } else if (state.isFlammable(level, pos, wall.getDirection()) && level.isEmptyBlock(front)) {
            level.setBlockAndUpdate(front, BaseFireBlock.getState(level, front));
        }
    }
}
