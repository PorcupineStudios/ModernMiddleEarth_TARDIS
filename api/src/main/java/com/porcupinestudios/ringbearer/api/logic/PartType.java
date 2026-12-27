package com.porcupinestudios.ringbearer.api.logic;

import java.util.List;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * One kind of breadboard part: its sockets, its settings and what it does each tick. Register it with
 * {@link PartTypes#register}. Its texts are {@code logic.<ns>.<path>} (name), {@code .desc} (one line), and for each
 * socket or setting {@code logic.socket.<key>} / {@code logic.setting.<key>}.
 */
public final class PartType {
    /** The tray's drawers, in order. */
    public enum Group { LOGIC, COMPARE, ROUTE, MATH, TIME, MEMORY }

    /**
     * A hole on a part. {@code rest} is what an input reads while nothing is wired to it (the player can change it);
     * outputs ignore it. {@code number} is added to the name of numbered sockets (0: none).
     */
    public record Socket(String key, int number, Signal kind, double rest) {
        public static Socket of(String key, Signal kind, double rest) {
            return new Socket(key, 0, kind, rest);
        }

        public Component label() {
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

    private PartType(Builder b) {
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
        return Component.translatable(key());
    }

    public Component description() {
        return Component.translatable(key() + ".desc");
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
