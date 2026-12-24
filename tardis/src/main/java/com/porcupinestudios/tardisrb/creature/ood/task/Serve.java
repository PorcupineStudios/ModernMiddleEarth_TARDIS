package com.porcupinestudios.tardisrb.creature.ood.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.creature.ood.Ood;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

/**
 * Waits at table: when whoever asked is at or below {@code hunger} food and within {@code radius} of the Ood's post, it
 * fetches a meal from a container there and hands it over. Food that does harm is left alone.
 */
public record Serve(int radius, int hunger) implements OodTask {
    static final MapCodec<Serve> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(1, 32).optionalFieldOf("radius", 16).forGetter(Serve::radius),
            Codec.intRange(0, 20).optionalFieldOf("hunger", 14).forGetter(Serve::hunger))
            .apply(i, Serve::new));

    @Override
    public MapCodec<Serve> codec() {
        return CODEC;
    }

    private static boolean meal(ItemStack s) {
        FoodProperties f = s.get(DataComponents.FOOD);
        return f != null && f.nutrition() > 1 && f.effects().stream().allMatch(e -> e.effect().getEffect().value()
                .isBeneficial());
    }

    @Override
    public Work start(Ood ood) {
        return new Carrying(ood, radius) {
            private int rest;

            @Override
            public void tick() {
                if (ood.tickCount % 5 != 0 || (rest -= 5) > 0) {
                    return;
                }
                Player boss = ood.boss();
                if (boss == null || boss.getFoodData().getFoodLevel() > hunger
                        || boss.distanceToSqr(ood.anchor().getCenter()) > radius * radius) {
                    ood.homeward();
                    return;
                }
                for (int i = 0; i < ood.carried().getContainerSize(); i++) {
                    if (meal(ood.carried().getItem(i))) {
                        if (ood.distanceToSqr(boss) > 6) {
                            ood.walkTo(boss.blockPosition(), 1.1);
                        } else {
                            ood.toss(boss, ood.carried().removeItem(i, 1));
                            rest = 100;
                        }
                        return;
                    }
                }
                BlockPos larder = container(h -> slot(h) >= 0).orElse(null);
                if (larder == null) {
                    rest = 100;
                } else if (!ood.near(larder, 2.5)) {
                    ood.walkTo(larder, 1.1);
                } else {
                    items(level(), larder).ifPresent(h -> {
                        int s = slot(h);
                        ItemStack over = ood.carried().addItem(h.extractItem(s, 1, false));
                        if (!over.isEmpty()) {
                            ood.toss(boss, over);
                        }
                    });
                    ood.swing(InteractionHand.MAIN_HAND);
                }
            }

            private int slot(net.neoforged.neoforge.items.IItemHandler h) {
                for (int i = 0; i < h.getSlots(); i++) {
                    if (meal(h.getStackInSlot(i)) && !h.extractItem(i, 1, true).isEmpty()) {
                        return i;
                    }
                }
                return -1;
            }
        };
    }
}
