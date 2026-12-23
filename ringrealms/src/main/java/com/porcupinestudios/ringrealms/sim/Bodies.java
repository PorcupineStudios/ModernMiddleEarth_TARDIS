package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.SubraceDef;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Bodies for a seen colony: one per living colonist up to {@code max_bodies}, made where the colonist's schedule
 * puts them, and taken away when no player is near. They are never saved.
 */
public final class Bodies {
    /** Vanilla's default player skins, for races that name none. */
    public static final List<String> DEFAULT_SKINS = List.of("steve", "alex", "ari", "efe", "kai", "makena", "noor",
            "sunny", "zuri");
    private static final Map<UUID, Map<UUID, UUID>> BODIES = new ConcurrentHashMap<>();

    private Bodies() {}

    /** A colonist's body, if it has one now. */
    public static Entity body(ServerLevel level, Colony colony, UUID colonist) {
        UUID id = BODIES.getOrDefault(colony.id(), Map.of()).get(colonist);
        Entity e = id == null ? null : level.getEntity(id);
        return e != null && e.isAlive() ? e : null;
    }

    public static int count(Colony colony) {
        return BODIES.getOrDefault(colony.id(), Map.of()).size();
    }

    /** Makes missing bodies and drops ones whose colonist is gone. */
    public static void sync(ServerLevel level, Colony colony) {
        Map<UUID, UUID> mine = BODIES.computeIfAbsent(colony.id(), k -> new HashMap<>());
        mine.entrySet().removeIf(e -> {
            Entity body = level.getEntity(e.getValue());
            boolean keep = body != null && body.isAlive() && colony.colonist(e.getKey()).map(Colonist::present).orElse(false);
            if (!keep && body != null) {
                body.discard();
            }
            return !keep;
        });
        int max = Defs.settings().sim().maxBodies();
        long dayTime = level.getServer().overworld().getDayTime();
        for (Colonist c : colony.colonists) {
            if (mine.size() >= max) {
                break;
            }
            if (!c.present() || mine.containsKey(c.id()) || c.state.equals(Caravans.AWAY)) {
                continue;
            }
            BlockPos at = standable(level, Schedules.place(colony, c, Schedules.activity(c, dayTime)));
            if (!level.isLoaded(at)) {
                continue;
            }
            spawn(level, colony, c, at.getBottomCenter(), level.random.nextFloat() * 360);
        }
    }

    /** Makes a colonist's body at a spot; the colony keeps it like any other. */
    static void spawn(ServerLevel level, Colony colony, Colonist c, Vec3 at, float yaw) {
        ColonistEntity body = RRContent.COLONIST.get().create(level);
        if (body != null) {
            body.moveTo(at.x, at.y, at.z, yaw, 0);
            look(body, colony, c);
            body.finalizeSpawn(level, level.getCurrentDifficultyAt(body.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
            level.addFreshEntity(body);
            adopt(colony, c.id(), body.getUUID());
        }
    }

    /** Hands a colonist's body over (to its caravan): this map forgets it. Gives the entity id, or null. */
    public static UUID release(Colony colony, UUID colonist) {
        Map<UUID, UUID> mine = BODIES.get(colony.id());
        return mine == null ? null : mine.remove(colonist);
    }

    /** Takes a colonist's body back (from its caravan, home again). */
    public static void adopt(Colony colony, UUID colonist, UUID body) {
        BODIES.computeIfAbsent(colony.id(), k -> new HashMap<>()).put(colonist, body);
    }

    /** Makes a body this colonist's: their skin, size, name and clothes. */
    static void look(ColonistEntity body, Colony colony, Colonist c) {
        String[] skin = skin(c);
        float scale = Defs.race(c.who.race()).map(RaceDef::scale).orElse(1f);
        body.bind(colony.id(), c, skin[0], skin[1].equals("slim"), scale);
        body.dress(c);
    }

    /** The texture and arm model ("wide"/"slim") for a colonist. */
    public static String[] skin(Colonist c) {
        List<ResourceLocation> skins = c.who.subrace().flatMap(id -> java.util.Optional.ofNullable(
                Defs.SUBRACES.entries().get(id))).map(SubraceDef::skins).filter(l -> !l.isEmpty())
                .orElse(Defs.race(c.who.race()).map(RaceDef::skins).orElse(List.of()));
        if (!skins.isEmpty()) {
            ResourceLocation s = skins.get(Math.floorMod(c.who.skin(), skins.size()));
            return new String[] {s.toString(), s.getPath().contains("slim") ? "slim" : "wide"};
        }
        String name = DEFAULT_SKINS.get(Math.floorMod(c.who.skin() + c.id().hashCode(), DEFAULT_SKINS.size()));
        boolean slim = Math.floorMod(c.id().getMostSignificantBits(), 2) == 0;
        String model = slim ? "slim" : "wide";
        return new String[] {"minecraft:textures/entity/player/" + model + "/" + name + ".png", model};
    }

    /** A spot a body can stand at near {@code p}: the ground there if {@code p} is inside a block or floating. */
    public static BlockPos standable(ServerLevel level, BlockPos p) {
        if (!level.isLoaded(p)) {
            return p;
        }
        if (level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                && !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty()) {
            return p;
        }
        for (int dy = 1; dy <= 3; dy++) {
            BlockPos up = p.above(dy);
            if (level.getBlockState(up).getCollisionShape(level, up).isEmpty()
                    && !level.getBlockState(up.below()).getCollisionShape(level, up.below()).isEmpty()) {
                return up;
            }
        }
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
    }

    public static void remove(ServerLevel level, Colony colony) {
        Map<UUID, UUID> mine = BODIES.remove(colony.id());
        if (mine == null) {
            return;
        }
        for (UUID id : mine.values()) {
            Entity e = level.getEntity(id);
            if (e != null) {
                e.discard();
            }
        }
    }

    /** Forgets every body (server stopping). */
    public static void clear() {
        BODIES.clear();
    }
}
