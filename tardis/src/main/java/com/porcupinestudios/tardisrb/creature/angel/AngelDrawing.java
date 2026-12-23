package com.porcupinestudios.tardisrb.creature.angel;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * A drawing of an angel. Whatever holds the image of an angel becomes an angel: unseen, the figure lowers its hands,
 * reaches out of the page and climbs out ({@link Likeness}). In a frame it is held by anyone who sees the frame, in the
 * hand by who holds it; in a pack or a chest nobody sees it. Torn up or burnt it is only paper. A drawing of a statue
 * never changes, which is how to tell the two apart.
 */
public class AngelDrawing extends Item {
    public AngelDrawing(Properties properties) {
        super(properties);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((EntityTickEvent.Post e) -> {
            if (e.getEntity() instanceof ItemFrame frame && frame.level() instanceof ServerLevel level
                    && frame.getItem().getItem() instanceof AngelDrawing && frame.tickCount % 5 == 0) {
                framed(level, frame);
            }
        });
    }

    static Likeness likeness(ItemStack stack) {
        return stack.get(AngelContent.LIKENESS.get());
    }

    private static void framed(ServerLevel level, ItemFrame frame) {
        ItemStack stack = frame.getItem();
        double range = AngelTuning.get().sight().range();
        boolean seen = level.players().stream().anyMatch(p -> AngelSight.sees(p, frame, range));
        if (!seen && out(level, stack)) {
            Vec3 front = Vec3.atLowerCornerOf(frame.getDirection().getNormal());
            frame.setItem(ItemStack.EMPTY);
            // onto the floor before the frame
            Vec3 at = frame.position().add(front.scale(0.7));
            BlockPos floor = BlockPos.containing(at);
            for (int i = 0; i < 3 && level.getBlockState(floor.below()).getCollisionShape(level, floor.below())
                    .isEmpty(); i++) {
                floor = floor.below();
            }
            climbOut(level, new Vec3(at.x, floor.getY(), at.z), frame.getDirection().toYRot());
            return;
        }
        Likeness now = likeness(stack);
        if (now != null && now.seen(seen, level.getGameTime()) != now) {
            ItemStack turned = stack.copy();
            turned.set(AngelContent.LIKENESS.get(), now.seen(seen, level.getGameTime()));
            frame.setItem(turned, false);
        }
    }

    /** Whether there is nothing left to wait for. */
    private static boolean out(ServerLevel level, ItemStack stack) {
        Likeness l = likeness(stack);
        return l != null && l.at(level.getGameTime()) >= 1;
    }

    private static void climbOut(ServerLevel level, Vec3 at, float yaw) {
        WeepingAngel a = AngelContent.ANGEL.get().create(level);
        if (a == null) {
            return;
        }
        a.moveTo(at.x, at.y, at.z, yaw, 0);
        a.setFed(AngelTuning.get().drawing().born());
        a.wake();
        a.setAngelPose(AngelPose.REACHING);
        level.addFreshEntity(a);
        level.playSound(null, a.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.HOSTILE, 1.5F, 0.5F);
        level.playSound(null, a.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.HOSTILE, 0.5F, 0.5F);
    }

    /** Where one can stand before a player, or on top of them. */
    private static Vec3 before(ServerPlayer p) {
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        for (double d = 2; d > 0; d -= 0.5) {
            Vec3 to = p.position().add(look.scale(d));
            if (p.level().noCollision(AngelContent.ANGEL.get().getDimensions().makeBoundingBox(to))) {
                return to;
            }
        }
        return p.position();
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(level instanceof ServerLevel l) || !(entity instanceof ServerPlayer p) || p.tickCount % 5 != 0) {
            return;
        }
        boolean seen = (selected || p.getOffhandItem() == stack);
        if (!seen && AngelTouch.canTake(p) && out(l, stack)) {
            stack.shrink(1);
            p.displayClientMessage(Component.translatable("tardis_angels.climbed_out"), true);
            climbOut(l, before(p), p.getYRot() + 180);
            return;
        }
        turn(stack, seen, l);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (entity.level() instanceof ServerLevel level && entity.tickCount % 5 == 0) {
            double range = AngelTuning.get().sight().range();
            boolean seen = level.players().stream().anyMatch(p -> AngelSight.sees(p, entity, range));
            if (!seen && out(level, stack)) {
                climbOut(level, entity.position(), entity.getYRot());
                entity.discard();
                return true;
            }
            turn(stack, seen, level);
        }
        return false;
    }

    private static void turn(ItemStack stack, boolean seen, ServerLevel level) {
        Likeness l = likeness(stack);
        if (l != null) {
            Likeness now = l.seen(seen, level.getGameTime());
            if (now != l) {
                stack.set(AngelContent.LIKENESS.get(), now);
            }
        }
    }

    /** Looking away for a moment changes the component: no swinging the hand about for that. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(from, to);
    }

    /** Sneaking: torn up. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive()) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide) {
            level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 1.6F);
            stack.shrink(1);
            player.getInventory().placeItemBackInInventory(new ItemStack(Items.PAPER));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines,
            net.minecraft.world.item.TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.angel_drawing.tip").withStyle(ChatFormatting.GRAY));
    }
}
