package com.porcupinestudios.ringbearer.api.logic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The nodes a player made out of other nodes, for one circuit ({@code api/docs/logic.md}). Each has a circuit inside,
 * whose terminals are the node's sockets, and may hold other custom nodes but never itself. A circuit carries what its
 * own parts need, so a board works on any server, in any world and as text; every copy on it is one definition, so a
 * change to that changes them all.
 *
 * <p>Never changes; an edit gives a new set.
 */
public final class Customs {
    /** The namespace of every custom node's kind; the path is a number of its own, made when it is. */
    public static final String SPACE = "custom";
    /** How many definitions a circuit may carry, and how deep they may lie in each other. */
    public static final int MOST = 256;
    public static final int DEPTH = 8;
    /** Sizes stop counting here, so that nodes in nodes in nodes can't run over. */
    static final int HUGE = 1 << 20;

    /** One custom node. {@code rev} goes up with each change, to tell a newer one from an older. */
    public record Custom(ResourceLocation kind, String name, int color, int rev, Circuit inside) {
        static final Codec<Custom> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("kind").forGetter(Custom::kind),
                Codec.string(0, Circuit.LABEL).optionalFieldOf("name", "").forGetter(Custom::name),
                Codec.intRange(0, 15).optionalFieldOf("color", 0).forGetter(Custom::color),
                Codec.INT.optionalFieldOf("rev", 0).forGetter(Custom::rev),
                Codec.lazyInitialized(() -> Circuit.CODEC).xmap(c -> c, c -> c.carrying(NONE)).fieldOf("inside")
                        .forGetter(Custom::inside)).apply(i, Custom::new));

        public Custom with(Circuit c) {
            return new Custom(kind, name, color, rev + 1, c);
        }

        public Custom called(String n, int c) {
            return new Custom(kind, n, c, rev + 1, inside);
        }

        private Custom as(ResourceLocation k) {
            return new Custom(k, name, color, rev, inside);
        }

        /** The same node, whatever its number of changes. */
        public boolean same(Custom o) {
            return kind.equals(o.kind) && name.equals(o.name) && color == o.color && inside.alike(o.inside);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Custom c && (c == this || rev == c.rev && same(c));
        }

        @Override
        public int hashCode() {
            return kind.hashCode() * 31 + rev;
        }
    }

    public static final Customs NONE = new Customs(List.of());
    static final Codec<Customs> CODEC = Codec.lazyInitialized(() -> Custom.CODEC).listOf(0, MOST)
            .xmap(Customs::of, c -> List.copyOf(c.all.values()));

    private final Map<ResourceLocation, Custom> all = new LinkedHashMap<>();
    private final Map<ResourceLocation, PartType> types = new HashMap<>();
    private final Map<ResourceLocation, Integer> depths = new HashMap<>();

    private Customs(Collection<Custom> list) {
        Map<ResourceLocation, Custom> raw = new LinkedHashMap<>();
        list.forEach(c -> raw.put(c.kind(), c));
        Set<ResourceLocation> open = new HashSet<>();
        raw.keySet().forEach(k -> link(k, raw, open));
    }

    public static Customs of(Collection<Custom> list) {
        return list.isEmpty() && NONE != null ? NONE : new Customs(list);
    }

    /** Makes one ready after those inside it. One that would hold itself, or lies too deep, is left out where it does. */
    private void link(ResourceLocation kind, Map<ResourceLocation, Custom> raw, Set<ResourceLocation> open) {
        Custom c = raw.get(kind);
        if (c == null || !custom(kind) || all.containsKey(kind) || !open.add(kind)) {
            return;
        }
        int depth = 0;
        for (Circuit.Part p : c.inside().parts()) {
            if (custom(p.kind())) {
                link(p.kind(), raw, open);
                depth = Math.max(depth, depths.getOrDefault(p.kind(), 0));
            }
        }
        open.remove(kind);
        if (depth >= DEPTH) {
            return;
        }
        // only what is ready by now is known in there, so a circle is broken where it closes
        Circuit in = c.inside().carrying(this).sound();
        Custom done = new Custom(kind, c.name(), c.color(), c.rev(), in);
        depths.put(kind, depth + 1);
        types.put(kind, PartType.custom(done));
        all.put(kind, done);
    }

    public static boolean custom(ResourceLocation kind) {
        return kind.getNamespace().equals(SPACE);
    }

    /** A kind nobody else has. */
    public static ResourceLocation fresh() {
        return ResourceLocation.fromNamespaceAndPath(SPACE, Long.toHexString(java.util.UUID.randomUUID()
                .getMostSignificantBits()));
    }

    public Collection<Custom> all() {
        return java.util.Collections.unmodifiableCollection(all.values());
    }

    public Custom get(ResourceLocation kind) {
        return all.get(kind);
    }

    PartType type(ResourceLocation kind) {
        return types.get(kind);
    }

    public Collection<PartType> types() {
        return all.keySet().stream().map(types::get).toList();
    }

    /** Whether {@code kind} is, or has somewhere inside it, {@code other}. */
    public boolean holds(ResourceLocation kind, ResourceLocation other) {
        if (kind.equals(other)) {
            return true;
        }
        Custom c = all.get(kind);
        Map<ResourceLocation, Custom> in = new HashMap<>();
        if (c != null) {
            need(c.inside().parts(), in);
        }
        return in.containsKey(other);
    }

    public Customs with(Custom c) {
        Map<ResourceLocation, Custom> l = new LinkedHashMap<>(all);
        l.put(c.kind(), c);
        return of(l.values());
    }

    /** Only those that a circuit's parts need. */
    Customs only(Collection<Circuit.Part> parts) {
        if (all.isEmpty()) {
            return this;
        }
        Map<ResourceLocation, Custom> need = new LinkedHashMap<>();
        need(parts, need);
        return need.size() == all.size() ? this : of(need.values());
    }

    private void need(Collection<Circuit.Part> parts, Map<ResourceLocation, Custom> out) {
        for (Circuit.Part p : parts) {
            Custom c = all.get(p.kind());
            if (c != null && !out.containsKey(p.kind())) {
                out.put(p.kind(), c);
                need(c.inside().parts(), out);
            }
        }
    }

    /** This set and another together, and which of the other's had to take a new kind. */
    public record Merged(Customs customs, Map<ResourceLocation, ResourceLocation> renamed) {
        public ResourceLocation kind(ResourceLocation was) {
            return renamed.getOrDefault(was, was);
        }
    }

    /**
     * Brings another set in. Of a node both have, the newer one counts, for every copy; two that were changed apart from
     * each other the same number of times are different nodes from now on, and the one that comes in gets a new kind.
     */
    public Merged and(Customs other) {
        Map<ResourceLocation, ResourceLocation> names = new HashMap<>();
        for (Custom c : other.all.values()) {
            Custom have = all.get(c.kind());
            if (have != null && have.rev() == c.rev() && !have.same(c)) {
                names.put(c.kind(), ResourceLocation.fromNamespaceAndPath(SPACE, c.kind().getPath().replaceAll("_.*", "")
                        + "_" + Integer.toHexString(c.inside().shape() * 31 + c.name().hashCode())));
            }
        }
        Map<ResourceLocation, Custom> l = new LinkedHashMap<>(all);
        boolean changed = false;
        for (Custom c : other.all.values()) {
            Custom n = names.isEmpty() ? c : new Custom(names.getOrDefault(c.kind(), c.kind()), c.name(), c.color(), c.rev(),
                    c.inside().rekinded(names));
            Custom have = l.get(n.kind());
            if (have == null || have.rev() < n.rev()) {
                l.put(n.kind(), n);
                changed = true;
            }
        }
        return new Merged(changed ? of(l.values()) : this, names);
    }

    /** Every definition run through {@code f}, to change what is inside them all. */
    Customs map(java.util.function.UnaryOperator<Custom> f) {
        List<Custom> l = new ArrayList<>();
        all.values().forEach(c -> l.add(f.apply(c)));
        return of(l);
    }

    @Override
    public boolean equals(Object o) {
        return o == this || o instanceof Customs c && c.all.equals(all);
    }

    @Override
    public int hashCode() {
        return all.hashCode();
    }

    /** What a custom node is called: its name, or only that it is one. */
    static Component title(Custom c) {
        return c.name().isBlank() ? Component.translatable("logic.custom") : Component.literal(c.name());
    }
}
