package com.porcupinestudios.tardisrb.creature.silurian;

import net.minecraft.nbt.CompoundTag;

/**
 * What one shelter thinks of one player: a value and when it was last changed (a grudge fades by the days gone by,
 * worked out on asking), today's gifts, and whether a treaty stands.
 */
final class Relation {
    private static final long DAY = 24000;

    private int value;
    private long since;
    private int giftsToday;
    private long giftDay = -1;
    private boolean treaty;

    int value(long now, int healPerDay) {
        if (value >= 0) {
            return value;
        }
        return (int) Math.min(0, value + (now - since) * healPerDay / DAY);
    }

    void change(long now, int healPerDay, int by) {
        value = Math.clamp(value(now, healPerDay) + by, -100, 100);
        since = now;
        if (value < 0) {
            treaty = false;
        }
    }

    /** How much of a gift's worth still counts today; what counts is used up. */
    int gift(long now, int worth, int perDay) {
        if (now / DAY != giftDay) {
            giftDay = now / DAY;
            giftsToday = 0;
        }
        int counts = Math.max(0, Math.min(worth, perDay - giftsToday));
        giftsToday += counts;
        return counts;
    }

    boolean treaty() {
        return treaty;
    }

    void sign() {
        treaty = true;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("value", value);
        tag.putLong("since", since);
        tag.putInt("gifts", giftsToday);
        tag.putLong("gift_day", giftDay);
        tag.putBoolean("treaty", treaty);
        return tag;
    }

    static Relation load(CompoundTag tag) {
        Relation r = new Relation();
        r.value = tag.getInt("value");
        r.since = tag.getLong("since");
        r.giftsToday = tag.getInt("gifts");
        r.giftDay = tag.getLong("gift_day");
        r.treaty = tag.getBoolean("treaty");
        return r;
    }
}
