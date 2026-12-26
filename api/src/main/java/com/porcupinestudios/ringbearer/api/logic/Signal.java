package com.porcupinestudios.ringbearer.api.logic;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;

/**
 * What a strand carries. Every value is one double: on/off is 0 or 1, a level 0 to 15, a number anything finite, and
 * {@link #NONE} means no signal at all (a cut wire, an empty memory), which is not the same as zero.
 */
public enum Signal implements StringRepresentable {
    SWITCH, LEVEL, NUMBER,
    /** Only for sockets: takes any strand, and an output of this kind carries whatever its part was given. */
    ANY;

    public static final double NONE = Double.NaN;
    public static final Codec<Signal> CODEC = StringRepresentable.fromEnum(Signal::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static boolean none(double v) {
        return Double.isNaN(v);
    }

    /** Whether an on/off reader sees this as on. */
    public static boolean on(double v) {
        return v >= 0.5;
    }

    /**
     * Whether a strand of kind {@code from} fits a socket of this kind. On/off sockets take only on/off (a gate has to
     * choose the point where a level counts as on); everything else takes any strand.
     */
    public boolean takes(Signal from) {
        return this != SWITCH || from == SWITCH;
    }

    /** The value a socket of kind {@code to} gets from a strand of this kind: on is 15 as a level and 1 as a number. */
    public double convert(double v, Signal to) {
        if (none(v) || to == ANY || to == this) {
            return v;
        }
        return switch (to) {
            case SWITCH -> on(v) ? 1 : 0;
            case LEVEL -> this == SWITCH ? (on(v) ? 15 : 0) : Mth.clamp(Math.rint(v), 0, 15);
            default -> v;
        };
    }

    /** A value made fit for this kind: rounded, limited, never infinite and never minus zero. */
    public double clean(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return NONE;
        }
        return switch (this) {
            case SWITCH -> on(v) ? 1 : 0;
            case LEVEL -> Mth.clamp(Math.rint(v), 0, 15) + 0.0;
            default -> v + 0.0;
        };
    }

    /** Whether two values are the same signal ({@link #NONE} equals itself). */
    public static boolean same(double a, double b) {
        return a == b || none(a) && none(b);
    }

    /** How a value reads on a screen: On, Off, 12, 420.5, or a dash for no signal. */
    public String show(double v) {
        if (none(v)) {
            return "-";
        }
        if (this == SWITCH) {
            return on(v) ? "On" : "Off";
        }
        if (v == Math.rint(v) && Math.abs(v) < 1e15) {
            return Long.toString((long) v);
        }
        String s = String.format(Locale.ROOT, Math.abs(v) < 1000 ? "%.2f" : "%.1f", v);
        return s.indexOf('.') < 0 ? s : s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }
}
