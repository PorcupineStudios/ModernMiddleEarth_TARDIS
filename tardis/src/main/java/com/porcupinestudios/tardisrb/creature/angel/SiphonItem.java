package com.porcupinestudios.tardisrb.creature.angel;

import com.porcupinestudios.ringbearer.api.ApiComponents;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Held on an angel somebody is looking at, it draws the time energy out of it, until the angel is only a statue. What
 * it draws it keeps, as a cell does ({@link TimeCharge}, tier 1): fuel for a TARDIS, or for a statue, and food for the
 * next angel that comes near. Full, it draws no more until some is spent.
 */
public class SiphonItem extends Item {
    /** Ticks between draws. */
    private static final int EVERY = 4;
    private static final DustParticleOptions LIGHT = new DustParticleOptions(new Vector3f(1, 0.84F, 0.5F), 0.4F);

    public SiphonItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    /** The angel in the middle of the player's view. */
    private static Optional<WeepingAngel> aim(ServerPlayer p, double range) {
        Vec3 look = p.getViewVector(1);
        Vec3 eye = p.getEyePosition();
        return p.level().getEntitiesOfClass(WeepingAngel.class, p.getBoundingBox().inflate(range),
                a -> a.getBoundingBox().inflate(0.4).clip(eye, eye.add(look.scale(range))).isPresent()
                        && AngelSight.sees(p, a, range)).stream().min(Comparator.comparingDouble(p::distanceToSqr));
    }

    /**
     * It goes on until the button is let go, even with nothing left to draw from: used anew on the statue it has just
     * made, it would pour everything back.
     */
    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
        if (user instanceof ServerPlayer p && level instanceof ServerLevel l && left % EVERY == 0) {
            AngelTuning t = AngelTuning.get();
            aim(p, t.siphon().range()).ifPresent(a -> draw(l, p, a, stack, t));
        }
    }

    private static void draw(ServerLevel level, ServerPlayer p, WeepingAngel a, ItemStack stack, AngelTuning t) {
        long capacity = t.siphon().capacity();
        long held = TimeCharge.of(stack).energy();
        boolean creative = p.getAbilities().instabuild;
        double full = t.hunger().cellFull();
        float share = t.siphon().perSecond() * EVERY / 20;
        if (!creative) {
            share = (float) Math.min(share, (capacity - held) / full);
        }
        if (share <= 0) {
            p.displayClientMessage(Component.translatable("tardis_angels.siphon_full"), true);
            return;
        }
        // a thin thread of light from the angel to the hand that holds it
        Vec3 look = p.getViewVector(1);
        Vec3 side = look.cross(p.getUpVector(1)).scale(p.getUsedItemHand() == InteractionHand.MAIN_HAND ? 0.4 : -0.4);
        Vec3 from = a.getBoundingBox().getCenter();
        Vec3 to = p.getEyePosition().add(look.scale(0.8)).add(side).subtract(0, 0.35, 0);
        int beads = (int) Math.ceil(from.distanceTo(to) * 3);
        for (int i = 0; i < beads; i++) {
            Vec3 at = from.lerp(to, (i + level.random.nextFloat()) / beads);
            level.sendParticles(LIGHT, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0);
        }
        level.playSound(null, a.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.8F,
                0.6F + 1.2F * (1 - a.fed()));
        float took = a.starve(share);
        stack.set(ApiComponents.TIME_CHARGE.get(), new TimeCharge(1, Math.min(capacity, held + (long) Math.ceil(took
                * full)), capacity));
        p.displayClientMessage(a.isRemoved() ? Component.translatable("tardis_angels.drained")
                : Component.translatable("tardis_angels.draining", (int) Math.ceil(a.fed() * 100)), true);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72_000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) {
        return slotChanged || !old.is(now.getItem());
    }

    /** Its charge changes while it is used. */
    @Override
    public boolean canContinueUsing(ItemStack old, ItemStack now) {
        return old.is(now.getItem());
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return TimeCharge.of(stack).energy() > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        TimeCharge c = TimeCharge.of(stack);
        return c.capacity() <= 0 ? 0 : (int) Math.round(13.0 * c.energy() / c.capacity());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFFD27A;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.time_siphon.tip").withStyle(ChatFormatting.GRAY));
        TimeCharge c = TimeCharge.of(stack);
        if (c.energy() > 0) {
            lines.add(Component.translatable("item.tardis_rb.time_siphon.held", c.energy(), c.capacity())
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
