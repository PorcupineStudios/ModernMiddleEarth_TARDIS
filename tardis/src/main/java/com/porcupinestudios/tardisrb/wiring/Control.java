package com.porcupinestudios.tardisrb.wiring;

import com.porcupinestudios.ringbearer.api.logic.Signal;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;

/**
 * What can be fitted on a console ({@link DeskBlock}): each covers {@code w} x {@code h} of its 4 x 2 slots and is one
 * line, whatever its size. Those that {@code gives} are worked by the player; the rest show what a wire brings them.
 * A new one needs an entry here, a texture and recipe in {@code tools/wiring_art.py} and its look in
 * {@code client/wiring/DeskRenderer}.
 */
public enum Control implements StringRepresentable {
    SWITCH(1, 1, Signal.SWITCH, true),
    BUTTON(1, 1, Signal.SWITCH, true),
    LEVER(1, 2, Signal.LEVEL, true),
    DIAL(2, 1, Signal.LEVEL, true),
    DRUM(4, 1, Signal.NUMBER, true),
    LAMP(1, 1, Signal.SWITCH, false),
    GAUGE(2, 1, Signal.LEVEL, false),
    READOUT(4, 1, Signal.NUMBER, false);

    public static final StringRepresentable.EnumCodec<Control> CODEC = StringRepresentable.fromEnum(Control::values);
    /** How long a button stays on after a press, in ticks. */
    public static final int PRESS = 10;
    /** Digits on a number drum, after its sign. */
    public static final int DIGITS = 6;

    public final int w;
    public final int h;
    public final Signal kind;
    public final boolean gives;

    Control(int w, int h, Signal kind, boolean gives) {
        this.w = w;
        this.h = h;
        this.kind = kind;
        this.gives = gives;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("item.tardis_rb.control_" + getSerializedName());
    }

    /**
     * What it is set to after a click at {@code u}, {@code v} (0 to 1, from its top left as the player sees it).
     * A lever goes to where it is clicked, a dial turns toward the side clicked, and each digit of a drum goes up when
     * its upper half is clicked and down when its lower half is.
     */
    double use(double now, double u, double v) {
        double was = Signal.none(now) ? 0 : now;
        return switch (this) {
            case SWITCH -> Signal.on(was) ? 0 : 1;
            case BUTTON -> 1;
            case LEVER -> Mth.clamp(Math.rint((1 - (v - 0.12) / 0.76) * 15), 0, 15); // to where it was clicked
            case DIAL -> Mth.clamp(was + (u < 0.5 ? -1 : 1), 0, 15);
            case DRUM -> drum(was, (int) Mth.clamp(u * (DIGITS + 1), 0, DIGITS), v > 0.5);
            default -> now;
        };
    }

    /** Turns one digit (from the left; the first place is the sign) on or back, without touching the others. */
    private static double drum(double now, int place, boolean back) {
        long v = Math.abs((long) now);
        boolean minus = now < 0;
        if (place == 0) {
            return v == 0 ? 0 : minus ? v : -v;
        }
        long unit = Math.round(Math.pow(10, DIGITS - place));
        long digit = v / unit % 10;
        v += ((digit + (back ? 9 : 1)) % 10 - digit) * unit;
        return minus && v != 0 ? -v : v;
    }
}
