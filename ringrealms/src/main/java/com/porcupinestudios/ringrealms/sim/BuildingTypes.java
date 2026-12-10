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

    /**
     * One requirement, whether it is met, and how to meet it when not (Aaron, 2026-12-06: "intuitive without needing a
     * wiki"); {@code fix} is empty when met. {@code at} is where the trouble is in the world (a gap), if known.
     */
    public record Req(Component text, boolean ok, Component fix, Optional<net.minecraft.core.BlockPos> at) {
        public Req(Component text, boolean ok) {
            this(text, ok, Component.empty(), Optional.empty());
        }

        Req(Component text, boolean ok, Component fix) {
            this(text, ok, ok ? Component.empty() : fix, Optional.empty());
        }
    }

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
                : Component.translatable("ringrealms.req.closed_not", scan == null ? "" : scan.problem()), closed,
                closed ? Component.empty() : roomFix(scan),
                closed || scan == null ? Optional.empty() : scan.leakAt()));
        int floor = closed ? scan.floor() : 0;
        reqs.add(new Req(Component.translatable("ringrealms.req.floor", t.minFloor(), floor), floor >= t.minFloor(),
                closed ? Component.translatable("ringrealms.fix.floor", t.minFloor() - floor)
                        : Component.translatable("ringrealms.fix.close_first")));
        int beds = closed ? scan.beds().size() : 0;
        if (t.minBeds() > 0) {
            reqs.add(new Req(Component.translatable("ringrealms.req.min_beds", t.minBeds(), beds), beds >= t.minBeds(),
                    Component.translatable("ringrealms.fix.min_beds", t.minBeds() - beds)));
        }
        if (t.maxBeds() >= 0) {
            reqs.add(new Req(Component.translatable("ringrealms.req.max_beds", t.maxBeds(), beds),
                    closed && beds <= t.maxBeds(), closed ? Component.translatable("ringrealms.fix.max_beds",
                            beds - t.maxBeds()) : Component.translatable("ringrealms.fix.close_first")));
        }
        blocks(reqs, t.requires(), closed ? scan.contents() : Map.of(), "ringrealms.fix.block_room");
        Component lock = lock(colony, "room", id, t.policies(), t.minLevel());
        return new Choice(key(true, id), id, true, t.name(), t.category(), t.description(), t.icon(), t.rank(), lock,
                reqs, Optional.of(RoomQuality.of(scan, t)));
    }

    public static Choice site(Colony colony, ResourceLocation id, SiteTypeDef t, SiteScan.Result scan) {
        List<Req> reqs = new ArrayList<>();
        boolean closed = scan != null && scan.closed();
        String shape = t.bridge().isPresent() ? "ringrealms.req.bridge" : "ringrealms.req.fenced";
        reqs.add(new Req(closed ? Component.translatable(shape)
                : Component.translatable(shape + "_not", scan == null ? "" : scan.problem()), closed,
                closed ? Component.empty() : siteFix(t, scan),
                closed || scan == null ? Optional.empty() : scan.leakAt()));
        int area = closed ? scan.floor().size() : 0;
        Component areaFix = !closed ? Component.translatable("ringrealms.fix.fence_first")
                : area < t.minArea() ? Component.translatable("ringrealms.fix.area_small", t.minArea() - area)
                : Component.translatable("ringrealms.fix.area_big", area - t.maxArea());
        reqs.add(new Req(Component.translatable("ringrealms.req.area", t.minArea(), t.maxArea(), area),
                closed && area >= t.minArea() && area <= t.maxArea(), areaFix));
        blocks(reqs, t.requires(), closed ? scan.contents() : Map.of(), "ringrealms.fix.block_site");
        Component lock = lock(colony, "site", id, t.policies(), t.minLevel());
        return new Choice(key(false, id), id, false, t.name(), t.category(), t.description(), t.icon(), t.rank(), lock,
                reqs, Optional.empty());
    }

    private static void blocks(List<Req> reqs, List<RoomTypeDef.Requirement> requires,
            Map<net.minecraft.world.level.block.Block, Integer> contents, String fixKey) {
        for (RoomTypeDef.Requirement r : requires) {
            int have = RoomScan.count(contents, r);
            reqs.add(new Req(Component.translatable("ringrealms.req.block", r.count(), blockName(r), have),
                    have >= r.count(), Component.translatable(fixKey, r.count() - have, blockName(r))));
        }
    }

    /** How to close a room, from why the room fill failed. */
    static Component roomFix(RoomScan.Result scan) {
        if (scan == null) {
            return Component.translatable("ringrealms.fix.closed");
        }
        String p = scan.problem();
        String at = scan.leakAt().map(b -> b.getX() + " " + b.getY() + " " + b.getZ()).orElse("");
        if (scan.unloaded()) {
            return Component.translatable("ringrealms.fix.unloaded");
        }
        if (p.startsWith("no door")) {
            return Component.translatable("ringrealms.fix.door");
        }
        if (p.contains("sky")) {
            return Component.translatable("ringrealms.fix.roof", at);
        }
        if (!at.isEmpty()) {
            return Component.translatable("ringrealms.fix.gap", at);
        }
        return Component.translatable("ringrealms.fix.closed");
    }

    /** How to close a fenced site or mend a bridge, from why the scan failed. */
    static Component siteFix(SiteTypeDef t, SiteScan.Result scan) {
        if (t.bridge().isPresent()) {
            return Component.translatable("ringrealms.fix.bridge");
        }
        if (scan != null && scan.unloaded()) {
            return Component.translatable("ringrealms.fix.unloaded");
        }
        return scan == null || scan.leakAt().isEmpty() ? Component.translatable("ringrealms.fix.fence")
                : Component.translatable("ringrealms.fix.fence_gap", scan.leakAt().map(b -> b.getX() + " " + b.getY()
                        + " " + b.getZ()).orElse(""));
    }

    /** The first unmet requirement's fix, for labels and hints ("" when all are met). */
    public static Component firstFix(Choice c) {
        return c.reqs().stream().filter(r -> !r.ok()).findFirst().map(Req::fix).orElse(Component.empty());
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
