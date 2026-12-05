package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RRConfig;
import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.state.Caravan;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Caravans you can watch ({@code docs/plans/ring-realms-watch-parity.md}). Where a caravan is follows from its trip's
 * times and route alone ({@link #at}): gathering at the Town Hall, walking out, at the far colony, walking back. When a
 * player comes within {@code observe_radius} of that place, its members and pack animals are put there for real and
 * walk on along the route a little ahead of the schedule; when the player goes, they go back into the simulation.
 * Bodies never change the trip's times, so a caravan arrives at the same tick watched or not.
 */
public final class CaravanBodies {
    /** Entity tag on a caravan's live pack animals: one found loaded from a save is a stale copy (the trip has it). */
    public static final String TAG = "ringrealms_caravan";

    /** Caravan key (colony id + name) -> live bodies: colonist id -> entity id, and the animals' entity ids. */
    private static final Map<String, Map<UUID, UUID>> MEMBERS = new ConcurrentHashMap<>();
    private static final Map<String, List<UUID>> ANIMALS = new ConcurrentHashMap<>();

    /** For GameTests: places watched as if a player stood there (a mock player trips Create's payloads). */
    public static final List<Vec3> TEST_VIEWERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    private CaravanBodies() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> stowAll(e.getServer()));
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (e.loadedFromDisk() && e.getEntity().getTags().contains(TAG)) {
                e.setCanceled(true);
            }
        });
    }

    private static String key(Colony colony, Caravan c) {
        return colony.id() + "|" + c.name;
    }

    // ---- the schedule

    /** Where the caravan is at {@code tick}, by its trip's times and route (the Town Hall when home). */
    public static Vec3 at(Colony colony, Caravan c, long tick) {
        Caravan.Trip t = c.trip;
        if (t == null || t.route.size() < 2) {
            return Vec3.atBottomCenterOf(colony.hall());
        }
        if (tick < t.depart) {
            return Vec3.atBottomCenterOf(colony.hall());
        }
        if (tick < t.arrive || !t.back && t.home == 0) {
            double f = (tick - t.depart) / (double) Math.max(1, t.arrive - t.depart);
            return along(t.route, Math.min(1, f));
        }
        double f = (tick - t.arrive) / (double) Math.max(1, t.home - t.arrive);
        return along(t.route, 1 - Math.min(1, Math.max(0, f)));
    }

    /** The point a share {@code f} of the way along the route's length. */
    static Vec3 along(List<BlockPos> route, double f) {
        double total = 0;
        for (int i = 1; i < route.size(); i++) {
            total += dist(route.get(i - 1), route.get(i));
        }
        double want = f * total;
        for (int i = 1; i < route.size(); i++) {
            double d = dist(route.get(i - 1), route.get(i));
            if (want <= d || i == route.size() - 1) {
                double s = d <= 0 ? 0 : Math.min(1, want / d);
                BlockPos a = route.get(i - 1);
                BlockPos b = route.get(i);
                return new Vec3(a.getX() + 0.5 + (b.getX() - a.getX()) * s, 0,
                        a.getZ() + 0.5 + (b.getZ() - a.getZ()) * s);
            }
            want -= d;
        }
        return Vec3.atBottomCenterOf(route.get(route.size() - 1));
    }

    private static double dist(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** The ground at a column, if its chunk is loaded. */
    static BlockPos ground(ServerLevel level, Vec3 p) {
        int x = (int) Math.floor(p.x);
        int z = (int) Math.floor(p.z);
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return null;
        }
        return Bodies.standable(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                new BlockPos(x, 0, z)));
    }

    public static BlockPos groundAt(ServerLevel level, Vec3 p) {
        return ground(level, p);
    }

    /** Ticks ahead of the schedule a caravan's bodies walk ({@code lead_blocks} at its pace). */
    public static long lead(Caravan c) {
        return c.trip == null ? 0 : Math.max(20, ticksFor(c.trip, Defs.settings().trade().caravan().leadBlocks()));
    }

    /** Ticks the caravan walks {@code blocks} at its pace (for walking a little ahead). */
    static long ticksFor(Caravan.Trip t, double blocks) {
        double len = 0;
        for (int i = 1; i < t.route.size(); i++) {
            len += dist(t.route.get(i - 1), t.route.get(i));
        }
        if (len <= 0) {
            return 0;
        }
        return (long) (blocks / len * Math.max(1, t.arrive - t.depart));
    }

    // ---- watching

    /** Whether a player is near enough to see the caravan where it is now. */
    static boolean watched(ServerLevel level, Vec3 at) {
        double r = Defs.settings().sim().observeRadius();
        for (Vec3 v : TEST_VIEWERS) {
            if (v.distanceToSqr(at.x, v.y, at.z) <= r * r) {
                return true;
            }
        }
        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - at.x;
            double dz = p.getZ() - at.z;
            if (!p.isSpectator() && dx * dx + dz * dz <= r * r) {
                return true;
            }
        }
        return false;
    }

    /** Each second, for every caravan out: bodies where it is watched, none where it isn't. */
    public static void tick(ServerLevel level, Colony colony, long now) {
        for (Caravan c : colony.caravans) {
            if (c.trip == null) {
                continue;
            }
            Vec3 at = at(colony, c, now);
            if (RRConfig.BODIES.get() && watched(level, at)) {
                show(level, colony, c, at);
            } else {
                stow(level, colony, c);
            }
        }
    }

    /** A caravan was sent: its members' bodies (if any) join it and walk to the Hall to gather. */
    static void sent(ServerLevel level, Colony colony, Caravan c) {
        Map<UUID, UUID> mine = MEMBERS.computeIfAbsent(key(colony, c), k -> new HashMap<>());
        for (UUID id : c.members.keySet()) {
            UUID body = Bodies.release(colony, id);
            if (body != null) {
                mine.put(id, body);
            }
        }
        tick(level, colony, level.getServer().overworld().getGameTime());
    }

    /** Home: the animals are stowed into the trip (the trip puts them by the Hall), members' bodies go back to work. */
    static void home(ServerLevel level, Colony colony, Caravan c) {
        stowAnimals(level, colony, c);
        Map<UUID, UUID> mine = MEMBERS.remove(key(colony, c));
        if (mine != null) {
            mine.forEach((colonist, body) -> {
                Entity e = level.getEntity(body);
                if (e != null && e.isAlive()) {
                    Bodies.adopt(colony, colonist, body);
                }
            });
        }
    }

    private static void show(ServerLevel level, Colony colony, Caravan c, Vec3 at) {
        BlockPos ground = ground(level, at);
        if (ground == null) {
            return;
        }
        Map<UUID, UUID> mine = MEMBERS.computeIfAbsent(key(colony, c), k -> new HashMap<>());
        int i = 0;
        for (UUID id : c.members.keySet()) {
            Colonist p = colony.colonist(id).orElse(null);
            i++;
            if (p == null || !p.alive || !p.state.equals(Caravans.AWAY)) {
                continue;
            }
            UUID body = mine.get(id);
            Entity e = body == null ? null : level.getEntity(body);
            if (e != null && e.isAlive()) {
                continue;
            }
            ColonistEntity made = RRContent.COLONIST.get().create(level);
            if (made == null) {
                continue;
            }
            BlockPos spot = Bodies.standable(level, ground.offset(i % 3 - 1, 0, i / 3 - 1));
            made.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, level.random.nextFloat() * 360, 0);
            String[] skin = Bodies.skin(p);
            float scale = Defs.race(p.who.race()).map(RaceDef::scale).orElse(1f);
            made.bind(colony.id(), p, skin[0], skin[1].equals("slim"), scale);
            made.dress(p);
            made.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.MOB_SUMMONED, null);
            level.addFreshEntity(made);
            mine.put(id, made.getUUID());
        }
        // the pack animals come out of the trip while watched
        Caravan.Trip t = c.trip;
        if (!t.animals.isEmpty() && !ANIMALS.containsKey(key(colony, c))) {
            List<UUID> live = new ArrayList<>();
            for (CompoundTag tag : t.animals) {
                BlockPos spot = Bodies.standable(level, ground.offset(level.random.nextInt(5) - 2, 0,
                        level.random.nextInt(5) - 2));
                Entity e = EntityType.loadEntityRecursive(tag, level, x -> {
                    x.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, x.getYRot(), x.getXRot());
                    return x;
                });
                if (e != null) {
                    e.addTag(TAG);
                    if (level.addFreshEntity(e)) {
                        live.add(e.getUUID());
                    }
                }
            }
            t.animals.clear();
            ANIMALS.put(key(colony, c), live);
        }
        // the animals keep up with the members (members walk by their own goal, ActivityGoal.caravan)
        Vec3 ahead = at(colony, c, level.getServer().overworld().getGameTime()
                + ticksFor(t, Defs.settings().trade().caravan().leadBlocks()));
        BlockPos to = ground(level, ahead);
        for (UUID id : ANIMALS.getOrDefault(key(colony, c), List.of())) {
            if (level.getEntity(id) instanceof Mob m && m.isAlive()) {
                double catchUp = Defs.settings().trade().caravan().catchUp();
                if (m.distanceToSqr(at.x, m.getY(), at.z) > catchUp * catchUp) {
                    BlockPos spot = Bodies.standable(level, ground);
                    m.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
                } else if (to != null) {
                    m.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 1.1);
                }
            }
        }
    }

    /** Takes the caravan's bodies out of the world: members discarded, animals saved back into the trip. */
    public static void stow(ServerLevel level, Colony colony, Caravan c) {
        Map<UUID, UUID> mine = MEMBERS.remove(key(colony, c));
        if (mine != null) {
            for (UUID body : mine.values()) {
                Entity e = level.getEntity(body);
                if (e != null) {
                    e.discard();
                }
            }
        }
        stowAnimals(level, colony, c);
    }

    private static void stowAnimals(ServerLevel level, Colony colony, Caravan c) {
        List<UUID> live = ANIMALS.remove(key(colony, c));
        if (live == null || c.trip == null) {
            return;
        }
        for (UUID id : live) {
            Entity e = level.getEntity(id);
            CompoundTag tag = new CompoundTag();
            if (e != null && e.isAlive()) {
                e.removeTag(TAG);
                if (e.saveAsPassenger(tag)) {
                    c.trip.animals.add(tag);
                }
                e.discard();
            }
        }
    }

    /** Server stopping: every caravan's animals back into their trips, so none is saved twice. */
    static void stowAll(MinecraftServer server) {
        for (Colony colony : Colonies.get(server).all()) {
            ServerLevel level = server.getLevel(colony.charter.dimension());
            if (level == null) {
                continue;
            }
            for (Caravan c : colony.caravans) {
                stow(level, colony, c);
            }
        }
        MEMBERS.clear();
        ANIMALS.clear();
        Colonies.get(server).setDirty();
    }

    /** The caravan a colonist is out with, if any. */
    public static Caravan of(Colony colony, UUID colonist) {
        for (Caravan c : colony.caravans) {
            if (c.trip != null && c.members.containsKey(colonist)) {
                return c;
            }
        }
        return null;
    }

    /** How many bodies a caravan shows now (tests). */
    public static int shown(Colony colony, Caravan c) {
        return MEMBERS.getOrDefault(key(colony, c), Map.of()).size();
    }

    public static int animalsShown(Colony colony, Caravan c) {
        return ANIMALS.getOrDefault(key(colony, c), List.of()).size();
    }
}
