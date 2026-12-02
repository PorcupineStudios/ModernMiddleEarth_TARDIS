package com.porcupinestudios.ringbearer.api.time;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.ApiComponents;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import com.porcupinestudios.ringbearer.api.RingBearerApi;

/**
 * Time energy held by an item (a charged cell of half-life energy, docs/plans/half-life-ores.md), as the data
 * component {@code ringbearer_api:time_charge}: which tier (1 the weakest: Moonlight, Westlight, Treelight, Song in
 * the LOTR port) and how much of it. Any mod's item can carry it; the TARDIS's costs take energy by tier from whatever
 * holds it, so it never names another mod's items.
 *
 * @param tier the energy's tier, 0 for an empty cell not bound to one yet
 * @param energy units held
 * @param capacity units it can hold
 */
public record TimeCharge(int tier, long energy, long capacity) {
    public static final TimeCharge EMPTY = new TimeCharge(0, 0, 0);

    public static final Codec<TimeCharge> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 64).optionalFieldOf("tier", 0).forGetter(TimeCharge::tier),
            Codec.LONG.optionalFieldOf("energy", 0L).forGetter(TimeCharge::energy),
            Codec.LONG.optionalFieldOf("capacity", 0L).forGetter(TimeCharge::capacity))
            .apply(i, TimeCharge::new));

    public static final StreamCodec<ByteBuf, TimeCharge> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TimeCharge::tier, ByteBufCodecs.VAR_LONG, TimeCharge::energy,
            ByteBufCodecs.VAR_LONG, TimeCharge::capacity, TimeCharge::new);

    /** Items that hold or are time energy of a tier ({@code ringbearer_api:time_charged/tier_<n>}). */
    public static TagKey<Item> tag(int tier) {
        return TagKey.create(Registries.ITEM, RingBearerApi.id("time_charged/tier_" + tier));
    }

    /** Every item that holds or is time energy ({@code ringbearer_api:time_charged}). */
    public static final TagKey<Item> ANY = TagKey.create(Registries.ITEM, RingBearerApi.id("time_charged"));

    public static TimeCharge of(ItemStack stack) {
        return stack.getOrDefault(ApiComponents.TIME_CHARGE.get(), EMPTY);
    }

    public TimeCharge withEnergy(long e) {
        return new TimeCharge(tier, Math.max(0, Math.min(capacity, e)), capacity);
    }

    /** Energy of a tier across an inventory. */
    public static long total(Inventory inv, int tier) {
        long sum = 0;
        for (ItemStack s : inv.items) {
            TimeCharge c = of(s);
            if (c.tier() == tier) {
                sum += c.energy() * s.getCount();
            }
        }
        return sum;
    }

    /** Takes energy of a tier from an inventory's items, fullest last; false (and nothing taken) when short. */
    public static boolean take(Inventory inv, int tier, long amount) {
        if (amount <= 0) {
            return true;
        }
        if (total(inv, tier) < amount) {
            return false;
        }
        long need = amount;
        for (ItemStack s : inv.items) {
            TimeCharge c = of(s);
            if (need <= 0 || c.tier() != tier || c.energy() <= 0 || s.getCount() != 1) {
                continue;
            }
            long used = Math.min(need, c.energy());
            s.set(ApiComponents.TIME_CHARGE.get(), c.withEnergy(c.energy() - used));
            need -= used;
        }
        // stacked holders (all alike) give up whole items' worth last
        for (ItemStack s : inv.items) {
            TimeCharge c = of(s);
            while (need > 0 && c.tier() == tier && c.energy() > 0 && s.getCount() > 1) {
                long used = Math.min(need, c.energy());
                ItemStack one = s.split(1);
                one.set(ApiComponents.TIME_CHARGE.get(), c.withEnergy(c.energy() - used));
                if (!inv.add(one)) {
                    inv.player.drop(one, false);
                }
                need -= used;
            }
        }
        inv.setChanged();
        return need <= 0;
    }
}
