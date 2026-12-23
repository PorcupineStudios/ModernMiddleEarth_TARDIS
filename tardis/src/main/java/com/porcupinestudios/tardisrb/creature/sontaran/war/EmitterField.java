package com.porcupinestudios.tardisrb.creature.sontaran.war;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Which weapons the loaded cordolaine emitters jam. */
public final class EmitterField {
    /** Weapons the signal jams in a player's hands. A mob's arrows are stopped as they leave the string. */
    public static final TagKey<Item> JAMS = TagKey.create(Registries.ITEM, TardisRB.id("cordolaine_jams"));
    private static final Map<Level, Set<EmitterBlockEntity>> EMITTERS = new WeakHashMap<>();

    private EmitterField() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (e.getLevel() instanceof ServerLevel level && e.getItemStack().is(JAMS) && jammed(level, e.getEntity())) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.FAIL);
                e.getEntity().getCooldowns().addCooldown(e.getItemStack().getItem(), 20); // stops the client drawing on
                e.getEntity().displayClientMessage(Component.translatable("tardis_rb.sontaran.jammed"), true);
                spark(level, e.getEntity());
            }
        });
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (!e.loadedFromDisk() && e.getLevel() instanceof ServerLevel level && e.getEntity() instanceof AbstractArrow a
                    && a.getOwner() instanceof Mob shooter && jammed(level, shooter)) {
                e.setCanceled(true);
                spark(level, shooter);
            }
        });
    }

    static void add(EmitterBlockEntity be) {
        if (be.getLevel() instanceof ServerLevel level) {
            EMITTERS.computeIfAbsent(level, l -> new HashSet<>()).add(be);
        }
    }

    static void remove(EmitterBlockEntity be) {
        Set<EmitterBlockEntity> set = EMITTERS.get(be.getLevel());
        if (set != null) {
            set.remove(be);
        }
    }

    /** Whether a shooter's weapons are jammed where it stands. */
    public static boolean jammed(ServerLevel level, Entity shooter) {
        Set<EmitterBlockEntity> near = EMITTERS.get(level);
        if (near == null || near.isEmpty() || shooter instanceof Projectile) {
            return false;
        }
        double r = EmitterBlock.radius();
        for (EmitterBlockEntity be : near) {
            if (be.on() && be.getBlockPos().distToCenterSqr(shooter.position()) < r * r && !be.spares(shooter)) {
                return true;
            }
        }
        return false;
    }

    private static void spark(ServerLevel level, Entity at) {
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.getX(), at.getY(0.7), at.getZ(), 6, 0.3, 0.2, 0.3, 0.05);
        level.playSound(null, at.blockPosition(), SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.HOSTILE, 0.5f, 1.4f);
    }
}
