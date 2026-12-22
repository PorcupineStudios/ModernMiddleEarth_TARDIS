package com.porcupinestudios.tardisrb.creature.ood.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.creature.ood.Ood;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

/** Picks up what lies within {@code radius} of its post and puts it in a container there. */
public record Gather(int radius) implements OodTask {
    static final MapCodec<Gather> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(1, 32).optionalFieldOf("radius", 12).forGetter(Gather::radius))
            .apply(i, Gather::new));

    @Override
    public MapCodec<Gather> codec() {
        return CODEC;
    }

    @Override
    public Work start(Ood ood) {
        return new Carrying(ood, radius) {
            private ItemEntity goal;

            @Override
            public void tick() {
                if (ood.tickCount % 5 != 0) {
                    return;
                }
                if (goal == null || !goal.isAlive() || !ood.carried().canAddItem(goal.getItem())) {
                    goal = ood.tickCount % 20 == 0 || goal != null ? find() : null;
                }
                if (goal == null) {
                    if (!deliver()) {
                        ood.homeward();
                    }
                } else if (ood.distanceToSqr(goal) > 3) {
                    ood.walkTo(goal.blockPosition(), 1.0);
                } else {
                    ood.take(goal, goal.getItem().getCount());
                    goal.setItem(ood.carried().addItem(goal.getItem()));
                    if (goal.getItem().isEmpty()) {
                        goal.discard();
                    }
                    goal = null;
                }
            }

            private ItemEntity find() {
                ItemEntity best = null;
                for (ItemEntity e : level().getEntitiesOfClass(ItemEntity.class,
                        new AABB(ood.anchor()).inflate(radius, 4, radius), e -> e.isAlive() && !e.hasPickUpDelay()
                                && ood.carried().canAddItem(e.getItem()))) {
                    if (best == null || e.distanceToSqr(ood) < best.distanceToSqr(ood)) {
                        best = e;
                    }
                }
                return best;
            }
        };
    }
}
