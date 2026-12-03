package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * A day's schedule ({@code ringrealms/schedule/<id>.json}): from each hour (0-23, hour 0 = dawn, as the game's day
 * starts at sunrise) the activity until the next entry. Races name one; nocturnal races shift it by 12 hours.
 */
public record ScheduleDef(List<Slot> slots) {
    public static final Codec<ScheduleDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Slot.CODEC.listOf().fieldOf("slots").forGetter(ScheduleDef::slots))
            .apply(i, ScheduleDef::new));

    public record Slot(int from, Activity activity) {
        public static final Codec<Slot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("from").forGetter(Slot::from),
                Activity.CODEC.fieldOf("activity").forGetter(Slot::activity))
                .apply(i, Slot::new));
    }

    /** What a colonist is doing. */
    public enum Activity {
        SLEEP, WORK, EAT, LEISURE;

        public static final Codec<Activity> CODEC = Codec.STRING.xmap(
                s -> Activity.valueOf(s.toUpperCase(java.util.Locale.ROOT)),
                a -> a.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** The activity at an hour (0-23). */
    public Activity at(int hour) {
        Activity a = slots.isEmpty() ? Activity.WORK : slots.get(slots.size() - 1).activity();
        for (Slot s : slots) {
            if (s.from() <= hour) {
                a = s.activity();
            }
        }
        return a;
    }

    /** Fraction of the day spent on an activity. */
    public double share(Activity activity) {
        int n = 0;
        for (int h = 0; h < 24; h++) {
            if (at(h) == activity) {
                n++;
            }
        }
        return n / 24.0;
    }

    public static final ScheduleDef FALLBACK = new ScheduleDef(List.of(
            new Slot(0, Activity.EAT), new Slot(1, Activity.WORK), new Slot(6, Activity.EAT),
            new Slot(7, Activity.WORK), new Slot(11, Activity.EAT), new Slot(12, Activity.LEISURE),
            new Slot(15, Activity.SLEEP)));
}
