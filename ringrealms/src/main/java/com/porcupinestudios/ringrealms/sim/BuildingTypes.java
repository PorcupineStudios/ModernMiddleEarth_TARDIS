package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.CategoryDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.PolicyDef;
import com.porcupinestudios.ringrealms.def.ResearchDef;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.world.RoomQuality;
import com.porcupinestudios.ringrealms.world.RoomScan;
import com.porcupinestudios.ringrealms.world.SiteScan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The building types a plaque can be given (Aaron, 2026-12-03: chosen on its screen, never detected): for each, why it
 * is locked (research, policy, colony level) and which of its requirements the measured room or fenced area meets.
 */
public final class BuildingTypes {
    private BuildingTypes() {}

    /** One requirement and whether it is met. */
    public record Req(Component text, boolean ok) {}

    /**
     * A type as the screen lists it. {@code key} is {@code room:<id>} or {@code site:<id>}; {@code lock} is empty when
     * the colony may build it.
     */
    public record Choice(String key, ResourceLocation id, boolean room, String name, ResourceLocation category,
            String description, Optional<ResourceLocation> icon, int rank, Component lock, List<Req> reqs,
            Optional<RoomQuality.Score> quality) {
        public boolean available() {
            return lock.getString().isEmpty();
        }

        public boolean fits() {
            return reqs.stream().allMatch(Req::ok);
        }

        /** The requirements not met, as one line. */
        public String missing() {
            return String.join("; ", reqs.stream().filter(r -> !r.ok()).map(r -> r.text().getString()).toList());
        }
    }

    public static String key(boolean room, ResourceLocation id) {
        return (room ? "room:" : "site:") + id;
    }

    /** Every room and site type, measured against what stands around this plaque, in tab then rank order. */
    public static List<Choice> all(Colony colony, RoomScan.Result room, SiteScan.Result site) {
        return all(colony, room, t -> site);
    }

    /** As {@link #all(Colony, RoomScan.Result, SiteScan.Result)}, with each site type measured by its own scan. */
    public static List<Choice> all(Colony colony, RoomScan.Result room,
            java.util.function.Function<SiteTypeDef, SiteScan.Result> site) {
        List<Choice> out = new ArrayList<>();
        Defs.ROOMS.entries().forEach((id, t) -> out.add(room(colony, id, t, room)));
        Defs.SITES.entries().forEach((id, t) -> out.add(site(colony, id, t, site.apply(t))));
        out.sort(Comparator.comparingInt((Choice c) -> order(c.category())).thenComparing(c -> c.category().toString())
                .thenComparing(Comparator.comparingInt(Choice::rank).reversed()).thenComparing(Choice::name));
        return out;
    }

    public static int order(ResourceLocation category) {
        CategoryDef c = Defs.CATEGORIES.entries().get(category);
        return c == null ? Integer.MAX_VALUE : c.order();
    }

    public static Choice room(Colony colony, ResourceLocation id, RoomTypeDef t, RoomScan.Result scan) {
        List<Req> reqs = new ArrayList<>();
        boolean closed = scan != null && scan.closed();
        reqs.add(new Req(closed ? Component.translatable("ringrealms.req.closed")
                : Component.translatable("ringrealms.req.closed_not", scan == null ? "" : scan.problem()), closed));
        int floor = closed ? scan.floor() : 0;
        reqs.add(new Req(Component.translatable("ringrealms.req.floor", t.minFloor(), floor), floor >= t.minFloor()));
        int beds = closed ? scan.beds().size() : 0;
        if (t.minBeds() > 0) {
            reqs.add(new Req(Component.translatable("ringrealms.req.min_beds", t.minBeds(), beds), beds >= t.minBeds()));
        }
        if (t.maxBeds() >= 0) {
            reqs.add(new Req(Component.translatable("ringrealms.req.max_beds", t.maxBeds(), beds),
                    closed && beds <= t.maxBeds()));
        }
        blocks(reqs, t.requires(), closed ? scan.contents() : Map.of());
        Component lock = lock(colony, "room", id, t.policies(), t.minLevel());
        return new Choice(key(true, id), id, true, t.name(), t.category(), t.description(), t.icon(), t.rank(), lock,
                reqs, Optional.of(RoomQuality.of(scan, t)));
    }

    public static Choice site(Colony colony, ResourceLocation id, SiteTypeDef t, SiteScan.Result scan) {
        List<Req> reqs = new ArrayList<>();
        boolean closed = scan != null && scan.closed();
        String shape = t.bridge().isPresent() ? "ringrealms.req.bridge" : "ringrealms.req.fenced";
        reqs.add(new Req(closed ? Component.translatable(shape)
                : Component.translatable(shape + "_not", scan == null ? "" : scan.problem()), closed));
        int area = closed ? scan.floor().size() : 0;
        reqs.add(new Req(Component.translatable("ringrealms.req.area", t.minArea(), t.maxArea(), area),
                closed && area >= t.minArea() && area <= t.maxArea()));
        blocks(reqs, t.requires(), closed ? scan.contents() : Map.of());
        Component lock = lock(colony, "site", id, t.policies(), t.minLevel());
        return new Choice(key(false, id), id, false, t.name(), t.category(), t.description(), t.icon(), t.rank(), lock,
                reqs, Optional.empty());
    }

    private static void blocks(List<Req> reqs, List<RoomTypeDef.Requirement> requires,
            Map<net.minecraft.world.level.block.Block, Integer> contents) {
        for (RoomTypeDef.Requirement r : requires) {
            int have = RoomScan.count(contents, r);
            reqs.add(new Req(Component.translatable("ringrealms.req.block", r.count(), blockName(r), have),
                    have >= r.count()));
        }
    }

    private static Component blockName(RoomTypeDef.Requirement r) {
        if (r.isTag()) {
            return Component.translatableWithFallback("tag.block." + r.id().getNamespace() + "." + r.id().getPath()
                    .replace('/', '.'), "any " + r.id().getPath().replace('_', ' '));
        }
        return BuiltInRegistries.BLOCK.getOptional(r.id()).map(b -> b.getName())
                .orElse(Component.literal(r.id().toString()));
    }

    /** Why the colony can't have this type now (empty when it can): research, policy, colony level. */
    public static Component lock(Colony colony, String kind, ResourceLocation id, List<ResourceLocation> policies,
            int minLevel) {
        if (!Research.unlocked(colony, kind, id)) {
            String key = kind + ":" + id;
            String by = Defs.RESEARCH.entries().values().stream().filter(r -> r.unlocks().contains(key))
                    .map(ResearchDef::name).findFirst().orElse("?");
            return Component.translatable("ringrealms.lock.research", by);
        }
        if (!policies.isEmpty() && policies.stream().noneMatch(colony.policies::contains)) {
            String names = String.join(" or ", policies.stream().map(p -> {
                PolicyDef d = Defs.POLICIES.entries().get(p);
                return d == null ? p.toString() : d.name();
            }).toList());
            return Component.translatable("ringrealms.lock.policy", names);
        }
        if (colony.level < minLevel) {
            return Component.translatable("ringrealms.lock.level", minLevel);
        }
        return Component.empty();
    }

    /** The choice for a key, measured. */
    public static Optional<Choice> choice(Colony colony, String key, RoomScan.Result room, SiteScan.Result site) {
        if (key.startsWith("room:")) {
            ResourceLocation id = ResourceLocation.tryParse(key.substring(5));
            RoomTypeDef t = id == null ? null : Defs.ROOMS.entries().get(id);
            return t == null ? Optional.empty() : Optional.of(room(colony, id, t, room));
        }
        if (key.startsWith("site:")) {
            ResourceLocation id = ResourceLocation.tryParse(key.substring(5));
            SiteTypeDef t = id == null ? null : Defs.SITES.entries().get(id);
            return t == null ? Optional.empty() : Optional.of(site(colony, id, t, site));
        }
        return Optional.empty();
    }
}
