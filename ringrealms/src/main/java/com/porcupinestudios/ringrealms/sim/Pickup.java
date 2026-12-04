package com.porcupinestudios.ringrealms.sim;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Shows goods being taken: while a body works ({@link #by}), each item it gets pops out where it came from and flies
 * into the worker, the way a player picks things up. The goods themselves go straight to the stores; the item seen is
 * only for show and is gone at once. Owed work done while nobody watches shows nothing.
 */
public final class Pickup {
    private static final ThreadLocal<LivingEntity> TAKER = new ThreadLocal<>();

    private Pickup() {}

    /** The body whose work is being done now, or null when it is done. */
    public static void by(LivingEntity body) {
        if (body == null) {
            TAKER.remove();
        } else {
            TAKER.set(body);
        }
    }

    /** An item got at {@code at}: shown flying into the working body, if a body is working. */
    public static void show(ServerLevel level, Vec3 at, ItemStack stack) {
        LivingEntity body = TAKER.get();
        if (body == null || stack.isEmpty() || body.level() != level) {
            return;
        }
        ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, stack.copy());
        item.setNoPickUpDelay();
        if (level.addFreshEntity(item)) {
            body.take(item, stack.getCount());
            item.discard();
        }
    }
}
