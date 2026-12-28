package com.porcupinestudios.ringbearer.api.logic;

import java.util.List;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * One kind of breadboard part: its sockets, its settings and what it does each tick. Register it with
 * {@link PartTypes#register}. Its texts are {@code logic.<ns>.<path>} (name), {@code .desc} (one line), {@code .does}
 * (its face, see {@link #does}; a part whose lettered inputs grow also has {@code .with}, what stands between them), and for each
 * socket or setting {@code logic.socket.<key>} / {@code logic.setting.<key>}.
 */
public final class PartType {
    /** The tray's drawers, in order. */
    public enum Group { LOGIC, COMPARE, ROUTE, MATH, TIME, MEMORY, CUSTOM }

    /**
     * A hole on a part. {@code rest} is what an input reads while nothing is wired to it (the player can change it);
     * outputs ignore it. {@code number} is added to the name of numbered sockets (0: none). {@code name} is what a player
     * called it, on a custom node, or null.
     */
    public record Socket(String key, int number, Signal kind, double rest, String name) {
        public Socket(String key, int number, Signal kind, double rest) {
            this(key, number, kind, rest, null);
        }

        public static Socket of(String key, Signal kind, double rest) {
            return new Socket(key, 0, kind, rest);
        }

        public Component label() {
            if (this.name != null && !this.name.isBlank()) {
                return Component.literal(this.name);
            }
            Component name = Component.translatable("logic.socket." + key);
            return number == 0 ? name : name.copy().append(number(key) + number);
        }

        private static String number(String key) {
            return key.length() <= 1 ? "" : " ";
        }
    }

    /** As many sockets as a growing part can ever have; the tuning file's {@code sockets} is usually lower. */
    public static final int MOST = 26;

    /** What a setting looks like on the screen. */
    public enum Style { NUMBER, SECONDS, CHOICE, MEMORY, GROWS }

    /**
     * A setting of a part, one double. CHOICE counts through {@code choices} (keys {@code logic.choice.<key>});
     * SECONDS is stored in ticks; MEMORY holds the id of a memory part on the same board (0: none). GROWS is how many of
     * its last sockets there are: nobody sets it, {@link Circuit#grown} keeps one free after the last one in use.
     */
    public record Setting(String key, Style style, double min, double max, double step, double start,
            List<String> choices) {
        public static Setting number(String key, double min, double max, double step, double start) {
            return new Setting(key, Style.NUMBER, min, max, step, start, List.of());
        }

        public static Setting seconds(String key, double start) {
            return new Setting(key, Style.SECONDS, 1, 20 * 3600, 1, start * 20, List.of());
        }

        public static Setting choice(String key, int start, String... choices) {
            return new Setting(key, Style.CHOICE, 0, choices.length - 1, 1, start, List.of(choices));
        }

        /** The part grows: {@code key} is "inputs" or "outputs", and it is never smaller than {@code least}. */
        public static Setting grows(String key, int least) {
            return new Setting(key, Style.GROWS, least, MOST, 1, least, List.of());
        }

        public boolean ofOutputs() {
            return key.equals("outputs");
        }

        public double clean(double v) {
            if (Double.isNaN(v)) {
                return start;
            }
            double c = Math.max(min, Math.min(max, v));
            return style == Style.NUMBER && step < 1 ? c : Math.rint(c);
        }
    }

    /** What the part does in one game tick. Returns true to be run again next tick even if nothing changes. */
    @FunctionalInterface
    public interface Step {
        boolean run(Cell cell);
    }

    private final ResourceLocation id;
    private final Group group;
    private final List<Setting> settings;
    private final Function<double[], List<Socket>> inputs;
    private final Function<double[], List<Socket>> outputs;
    private final int memory;
    private final String slots;
    private final Step step;

    private final Customs.Custom custom;
    private LogicTuning weighed;
    private int cost;
    private boolean offered;

    private PartType(Builder b) {
        custom = b.custom;
        id = b.id;
        group = b.group;
        settings = List.copyOf(b.settings);
        inputs = b.inputs;
        outputs = b.outputs;
        memory = b.memory;
        slots = b.slots;
        step = b.step;
    }

    public ResourceLocation id() {
        return id;
    }

    /** The type of a node a player made. It runs nothing itself: the {@link Board} runs what is inside. */
    static PartType custom(Customs.Custom c) {
        Builder b = new Builder(c.kind(), Group.CUSTOM);
        b.custom = c;
        return b.in(sockets(c.inside().inputs(), "input")).out(sockets(c.inside().outputs(), "output")).build();
    }

    private static Socket[] sockets(List<Circuit.Terminal> l, String key) {
        Socket[] s = new Socket[l.size()];
        for (int i = 0; i < s.length; i++) {
            s[i] = new Socket(key, i + 1, l.get(i).kind(), Signal.NONE, l.get(i).name());
        }
        return s;
    }

    /** What it was made of, if a player made it, or null. */
    public Customs.Custom custom() {
        return custom;
    }

    /** How many of a panel's nodes it counts as: a custom node as many as are inside, and at least one. */
    public int cost() {
        if (custom == null) {
            return LogicTuning.get().cost(id);
        }
        weigh();
        return cost;
    }

    /** Looks through what is inside once for each tuning: nodes in nodes would make it long. */
    private void weigh() {
        LogicTuning now = LogicTuning.get();
        if (weighed != now) {
            cost = Math.max(1, custom.inside().cost());
            offered = custom.inside().parts().stream().allMatch(p -> p.type().offered());
            weighed = now;
        }
    }

    /** Whether the tuning file lets players use it, and everything in it. */
    public boolean offered() {
        if (custom == null) {
            return LogicTuning.get().offered(id);
        }
        weigh();
        return offered;
    }

    public Group group() {
        return group;
    }

    public List<Setting> settings() {
        return settings;
    }

    /** Which setting counts the sockets it grows, or -1 for a part of a fixed size. */
    public int grows() {
        for (int i = 0; i < settings.size(); i++) {
            if (settings.get(i).style() == Style.GROWS) {
                return i;
            }
        }
        return -1;
    }

    public List<Socket> inputs(double[] settings) {
        return inputs.apply(settings);
    }

    public List<Socket> outputs(double[] settings) {
        return outputs.apply(settings);
    }

    /** How many values the part keeps between ticks (saved with the board). */
    public int memory() {
        return slots == null ? memory : LogicTuning.get().slots(id);
    }

    /** Whether this part is a memory that others can read by name. */
    public boolean remembers() {
        return slots != null;
    }

    Step step() {
        return step;
    }

    public double[] freshSettings() {
        return settings.stream().mapToDouble(Setting::start).toArray();
    }

    public String key() {
        return "logic." + id.getNamespace() + "." + id.getPath();
    }

    public Component title() {
        return custom != null ? Customs.title(custom) : Component.translatable(key());
    }

    public Component description() {
        return custom != null ? Component.translatable("logic.custom.desc", custom.inside().parts().size())
                : Component.translatable(key() + ".desc");
    }

    /**
     * What it does, short enough for its face: "A - B". The text gets one argument for each setting, in order: a number, a
     * time in seconds, a choice's {@code logic.does.<choice>}, the name of a memory, or for a growing part its lettered
     * inputs in use with {@code .with} between them.
     */
    public Component does(double[] set, java.util.function.IntFunction<Component> memory) {
        if (custom != null) {
            return description();
        }
        Object[] args = new Object[settings.size()];
        for (int i = 0; i < args.length; i++) {
            Setting s = settings.get(i);
            double v = i < set.length ? set[i] : s.start();
            args[i] = switch (s.style()) {
                case NUMBER -> Signal.NUMBER.show(v);
                case SECONDS -> Signal.NUMBER.show(v / 20);
                case CHOICE -> Component.translatable("logic.does." + s.choices().get((int) s.clean(v)));
                case MEMORY -> memory.apply((int) v);
                case GROWS -> s.ofOutputs() ? "" : letters(set, (int) Math.max(s.min(), v - 1));
            };
        }
        return Component.translatable(key() + ".does", args);
    }

    /** The first {@code n} inputs by name; of many, the first two and the last. */
    private Component letters(double[] set, int n) {
        List<Socket> in = inputs(set);
        net.minecraft.network.chat.MutableComponent all = Component.empty();
        for (int i = 0; i < Math.min(n, in.size()); i++) {
            if (n > 4 && i > 1 && i < n - 1) {
                if (i == 2) {
                    all.append(Component.translatable(key() + ".with")).append("..");
                }
                continue;
            }
            if (i > 0) {
                all.append(Component.translatable(key() + ".with"));
            }
            all.append(in.get(i).label());
        }
        return all;
    }

    public static Builder builder(ResourceLocation id, Group group) {
        return new Builder(id, group);
    }

    /** Builds a part type; sockets that depend on a setting are given as a function of the settings. */
    public static final class Builder {
        private final ResourceLocation id;
        private final Group group;
        private List<Setting> settings = List.of();
        private Function<double[], List<Socket>> inputs = s -> List.of();
        private Function<double[], List<Socket>> outputs = s -> List.of();
        private int memory;
        private String slots;
        private Step step = c -> false;
        private Customs.Custom custom;

        private Builder(ResourceLocation id, Group group) {
            this.id = id;
            this.group = group;
        }

        public Builder settings(Setting... s) {
            settings = List.of(s);
            return this;
        }

        public Builder in(Socket... s) {
            List<Socket> all = List.of(s);
            inputs = x -> all;
            return this;
        }

        public Builder in(Function<double[], List<Socket>> f) {
            inputs = f;
            return this;
        }

        public Builder out(Socket... s) {
            List<Socket> all = List.of(s);
            outputs = x -> all;
            return this;
        }

        public Builder out(Function<double[], List<Socket>> f) {
            outputs = f;
            return this;
        }

        public Builder memory(int values) {
            memory = values;
            return this;
        }

        /** A memory whose number of values comes from the tuning file ({@link LogicTuning#slots}). */
        public Builder remembers() {
            slots = id.toString();
            return this;
        }

        public Builder step(Step s) {
            step = s;
            return this;
        }

        public PartType build() {
            return new PartType(this);
        }
    }
}
