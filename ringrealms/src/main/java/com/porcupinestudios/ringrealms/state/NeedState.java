package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A need bar kept as a value at a tick plus a rate per day, worked out when read: a colonist who isn't looked at
 * costs nothing per tick (docs/plans/ring-realms.md, "Simulation").
 */
public final class NeedState {
    public static final Codec<NeedState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("v").forGetter(n -> n.value),
            Codec.LONG.fieldOf("t").forGetter(n -> n.tick),
            Codec.DOUBLE.optionalFieldOf("r", 0.0).forGetter(n -> n.ratePerDay))
            .apply(i, NeedState::new));

    private double value;
    private long tick;
    /** Change per day from now on (negative while falling). */
    private double ratePerDay;

    public NeedState(double value, long tick, double ratePerDay) {
        this.value = value;
        this.tick = tick;
        this.ratePerDay = ratePerDay;
    }

    public double at(long now, long dayTicks) {
        double v = value + ratePerDay * (now - tick) / (double) dayTicks;
        return Math.max(0, Math.min(100, v));
    }

    /** Fixes the value now and changes the rate from here on. */
    public void set(long now, double value, double ratePerDay) {
        this.value = Math.max(0, Math.min(100, value));
        this.tick = now;
        this.ratePerDay = ratePerDay;
    }

    public void add(long now, long dayTicks, double amount) {
        set(now, at(now, dayTicks) + amount, ratePerDay);
    }

    public double rate() {
        return ratePerDay;
    }
}
