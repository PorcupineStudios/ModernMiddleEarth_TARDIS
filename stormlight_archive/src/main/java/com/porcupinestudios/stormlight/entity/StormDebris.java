package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * A piece of debris carried on a highstorm's wind (a rock, a branch, a clod of crem: {@code highstorms.json} {@code
 * debris}): flies west in a nearly flat line, hurts what it hits (armour, Projectile Protection and an east-facing
 * shield count: damage type {@code stormlight_archive:storm_debris}, a projectile), and knocks out glass panes and
 * torches it strikes ({@code #stormlight_archive:storm_breakable}, when mobs may grief). Cheap on purpose: drawn as its
 * item with vanilla's thrown-item renderer, never saved, gone after a few seconds.
 */
public class StormDebris extends ThrowableItemProjectile {
    public static final ResourceKey<DamageType> DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, StormlightArchive.id("storm_debris"));
    public static final TagKey<Block> BREAKABLE = TagKey.create(Registries.BLOCK, StormlightArchive.id("storm_breakable"));
    private static final int LIFE = 80;
    private float damage = 1;

    public StormDebris(EntityType<? extends StormDebris> type, Level level) {
        super(type, level);
    }

    public void setDamage(float damage) {
        this.damage = damage;
    }

    public float damage() {
        return damage;
    }

    @Override
    protected Item getDefaultItem() {
        return Items.STICK;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.008; // held up by the wind
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount > LIFE) {
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (level() instanceof ServerLevel level) {
            double speed = getDeltaMovement().length();
            float amount = (float) (damage * Math.clamp(speed / 1.2, 0.4, 1.5));
            DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(DAMAGE), this, null);
            hit.getEntity().hurt(source, amount);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (level() instanceof ServerLevel level && level.getBlockState(hit.getBlockPos()).is(BREAKABLE)
                && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            level.destroyBlock(hit.getBlockPos(), true, this);
        }
    }

    @Override
    protected void onHit(net.minecraft.world.phys.HitResult hit) {
        super.onHit(hit);
        if (!level().isClientSide) {
            discard();
        }
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
