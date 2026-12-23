package com.porcupinestudios.tardisrb.creature.kantrofarri.item;

import com.porcupinestudios.tardisrb.creature.kantrofarri.DreamCrab;
import com.porcupinestudios.tardisrb.creature.kantrofarri.Kantrofarri;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A dream crab in a jar, caught curled up with a glass bottle. Put down on a block it stays curled; used in the air it
 * is thrown, awake; sneaking, the jar is held to the holder's own face.
 */
public class CrabJarItem extends Item {
    public CrabJarItem(Properties properties) {
        super(properties);
    }

    /** A jar with this crab in it. */
    public static ItemStack of(DreamCrab crab) {
        ItemStack jar = new ItemStack(Kantrofarri.JAR.get());
        CompoundTag tag = new CompoundTag();
        crab.saveAsPassenger(tag);
        for (String own : new String[] {"UUID", "Pos", "Motion", "Rotation", "Ceiling", "NoGravity"}) {
            tag.remove(own);
        }
        jar.set(DataComponents.ENTITY_DATA, CustomData.of(tag));
        return jar;
    }

    @Nullable
    private static DreamCrab open(Level level, ItemStack jar, Vec3 at, float yaw) {
        CustomData data = jar.get(DataComponents.ENTITY_DATA);
        DreamCrab crab = data != null && EntityType.create(data.copyTag(), level).orElse(null) instanceof DreamCrab c ? c
                : Kantrofarri.CRAB.get().create(level);
        if (crab != null) {
            crab.moveTo(at.x, at.y, at.z, yaw, 0);
            crab.setPersistenceRequired();
            level.addFreshEntity(crab);
            level.playSound(null, crab.blockPosition(), SoundEvents.GLASS_HIT, SoundSource.NEUTRAL, 1, 0.8F);
        }
        return crab;
    }

    private static void emptied(Player player, InteractionHand hand, ItemStack jar) {
        player.setItemInHand(hand, ItemUtils.createFilledResult(jar, player, new ItemStack(Items.GLASS_BOTTLE)));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!context.getLevel().isClientSide) {
            Vec3 at = context.getClickLocation();
            DreamCrab crab = open(context.getLevel(), context.getItemInHand(), at, player.getYRot() + 180);
            if (crab != null && context.getClickedFace() == net.minecraft.core.Direction.DOWN) {
                crab.setPos(at.x, at.y - 1, at.z);
                crab.hang();
            }
            emptied(player, context.getHand(), context.getItemInHand());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack jar = player.getItemInHand(hand);
        if (!level.isClientSide) {
            Vec3 look = player.getViewVector(1);
            Vec3 at = player.getEyePosition().add(look.scale(0.8)).subtract(0, 0.2, 0);
            DreamCrab crab = open(level, jar, at, player.getYRot());
            if (crab != null) {
                crab.rouse();
                if (player.isShiftKeyDown()) {
                    crab.grab(player);
                } else {
                    crab.setDeltaMovement(look.scale(0.9).add(0, 0.1, 0));
                }
            }
            emptied(player, hand, jar);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.crab_jar.desc", Component.keybind("key.sneak"))
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
