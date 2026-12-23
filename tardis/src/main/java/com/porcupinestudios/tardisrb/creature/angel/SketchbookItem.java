package com.porcupinestudios.tardisrb.creature.angel;

import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Hold it up to an angel, or a statue of one, until the drawing is done: a page an {@link AngelDrawing}. */
public class SketchbookItem extends Item {
    public SketchbookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p && subject(p).isEmpty()) {
            p.displayClientMessage(Component.translatable("tardis_angels.no_subject"), true);
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    /** What is in the middle of the player's view: true for an angel, false for a statue. */
    private static Optional<Boolean> subject(ServerPlayer p) {
        double range = AngelTuning.get().drawing().range();
        Vec3 look = p.getViewVector(1);
        var angel = p.level().getEntitiesOfClass(WeepingAngel.class, p.getBoundingBox().inflate(range),
                a -> AngelSight.sees(p, a, range)).stream().filter(a -> a.getBoundingBox().getCenter()
                .subtract(p.getEyePosition()).normalize().dot(look) > 0.9).findAny();
        if (angel.isPresent()) {
            return Optional.of(true);
        }
        return p.pick(range, 1, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && p.level().getBlockState(hit.getBlockPos()).is(AngelContent.STATUE_BLOCK.get())
                ? Optional.of(false) : Optional.empty();
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
        if (!(user instanceof ServerPlayer p)) {
            return;
        }
        int done = getUseDuration(stack, user) - left;
        Optional<Boolean> of = subject(p);
        if (of.isEmpty()) {
            // looked away, or it isn't where it was
            p.displayClientMessage(Component.translatable("tardis_angels.no_subject"), true);
            p.stopUsingItem();
            return;
        }
        if (done % 10 == 0) {
            level.playSound(null, p.blockPosition(), SoundEvents.BRUSH_GENERIC, SoundSource.PLAYERS, 0.4F, 1.7F);
        }
        AngelTuning.Drawing t = AngelTuning.get().drawing();
        if (done >= t.drawTicks()) {
            p.stopUsingItem();
            ItemStack page = drawing((ServerLevel) level, of.get(), t);
            stack.hurtAndBreak(1, p, LivingEntity.getSlotForHand(p.getUsedItemHand()));
            p.getCooldowns().addCooldown(this, 20);
            p.getInventory().placeItemBackInInventory(page);
        }
    }

    static ItemStack drawing(ServerLevel level, boolean real, AngelTuning.Drawing t) {
        ItemStack page = new ItemStack(AngelContent.DRAWING.get());
        page.set(AngelContent.LIKENESS.get(), new Likeness(real, 0, level.getGameTime(), t.growTicks()));
        return page;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72_000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BRUSH;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.sketchbook.tip").withStyle(ChatFormatting.GRAY));
    }
}
