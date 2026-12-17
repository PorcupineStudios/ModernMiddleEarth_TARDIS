package com.porcupinestudios.ringrealms.body;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import com.porcupinestudios.ringrealms.def.ScheduleDef.Activity;
import com.porcupinestudios.ringrealms.sim.Bodies;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/**
 * A colonist's free hours, seen (audit B3: "off work they wander"): at meals they sit at a seat in the kitchen or the
 * tavern with food in hand; in their leisure they sit in the tavern, or find someone else off work and talk; on a feast
 * day (the Festivals policy, every {@code life.feast_every_days}) the colony gathers round the Town Hall; sulkers stay
 * home and wanderers roam. A sad colonist walks slowly, a happy one briskly. All of it only shows the colony: the
 * simulation already counted the meal and the rest, so nothing here changes what the colony makes or when.
 */
public final class OffWork {
    public static final TagKey<Block> SEATS = TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            RingRealms.id("seats"));

    /**
     * What to do now.
     *
     * @param go where to walk (the seat itself when {@code seat} is set)
     * @param seat the seat to sit on once there, or null
     * @param face what to look at once there (the Hall at a feast, the one talked to), or null
     * @param hold what to hold (food at a meal), or empty
     * @param roam pick a new spot near {@code go} now and then (wandering, standing about)
     */
    public record Plan(BlockPos go, BlockPos seat, Vec3 face, ItemStack hold, boolean roam) {}

    /** Seats taken, by colony: seat -> colonist and the tick the claim was last kept. */
    private record Claim(UUID colonist, long tick) {}

    private static final Map<UUID, Map<BlockPos, Claim>> SEATS_TAKEN = new ConcurrentHashMap<>();
    /** Ticks a seat stays taken without its sitter keeping it. */
    private static final long CLAIM_TICKS = 100;

    private OffWork() {}

    public static void forget(Colony colony) {
        SEATS_TAKEN.remove(colony.id());
    }

    public static void release(Colony colony, UUID colonist) {
        Map<BlockPos, Claim> taken = SEATS_TAKEN.get(colony.id());
        if (taken != null) {
            taken.values().removeIf(cl -> cl.colonist().equals(colonist));
        }
    }

    /** Whether the colony holds a feast in its free hours today. */
    public static boolean feastDay(Colony colony, long dayTime) {
        int every = Defs.settings().life().feastEveryDays();
        return every > 0 && colony.policies.contains(RingRealms.id("festivals"))
                && Math.floorMod(dayTime / ColonySim.DAY, every) == every - 1;
    }

    /** The plan for a body off work at {@code a} (eat or leisure). */
    public static Plan plan(ServerLevel level, Colony colony, Colonist c, Activity a, ColonistEntity body) {
        long dayTime = level.getServer().overworld().getDayTime();
        long seed = c.id().getLeastSignificantBits();
        if (c.state.equals("wander")) {
            return new Plan(around(colony.hall(), seed, 24), null, null, ItemStack.EMPTY, true);
        }
        if (c.state.equals("sulk") && c.home >= 0) {
            Room home = colony.room(c.home).orElse(null);
            if (home != null) {
                return new Plan(home.center(), null, null, ItemStack.EMPTY, true);
            }
        }
        ItemStack food = a == Activity.EAT ? food(colony) : ItemStack.EMPTY;
        if (a == Activity.LEISURE && feastDay(colony, dayTime)) {
            // a ring round the Hall, everyone facing it, with something to eat
            double angle = Math.floorMod(seed, 360) * Math.PI / 180;
            int r = 4 + (int) Math.floorMod(seed >> 9, 3);
            BlockPos at = colony.hall().offset((int) Math.round(Math.cos(angle) * r), 0,
                    (int) Math.round(Math.sin(angle) * r));
            return new Plan(at, null, colony.hall().getCenter(), food(colony), false);
        }
        List<Room> rooms = new ArrayList<>();
        for (Room r : colony.openRooms()) {
            RoomTypeDef t = Defs.ROOMS.entries().get(r.type());
            boolean common = t != null && t.kind().equals("common");
            boolean kitchen = r.type().getPath().equals("kitchen");
            if (a == Activity.EAT ? kitchen || common : common) {
                rooms.add(r);
            }
        }
        // meals at the kitchen first, then the tavern
        rooms.sort(java.util.Comparator.comparingInt(r -> r.type().getPath().equals("kitchen") ? 0 : 1));
        for (Room r : rooms) {
            BlockPos seat = seat(level, colony, c, r, body);
            if (seat != null) {
                return new Plan(seat, seat, null, food, false);
            }
        }
        if (a == Activity.LEISURE) {
            ColonistEntity friend = friend(level, colony, c, body);
            if (friend != null) {
                Vec3 to = body.position().subtract(friend.position());
                Vec3 off = to.lengthSqr() < 1e-3 ? new Vec3(1.5, 0, 0) : to.normalize().scale(1.6);
                BlockPos stand = BlockPos.containing(friend.position().add(off));
                return new Plan(stand, null, friend.getEyePosition(), ItemStack.EMPTY, false);
            }
            if (!rooms.isEmpty()) {
                return new Plan(rooms.get(0).center(), null, null, ItemStack.EMPTY, true);
            }
        }
        return new Plan(around(colony.hall(), seed, a == Activity.EAT ? 3 : 6), null, null, food, true);
    }

    /** A free seat in the room (the one the colonist holds already first), claimed for them; null if none. */
    private static BlockPos seat(ServerLevel level, Colony colony, Colonist c, Room r, ColonistEntity body) {
        long now = level.getGameTime();
        Map<BlockPos, Claim> taken = SEATS_TAKEN.computeIfAbsent(colony.id(), k -> new ConcurrentHashMap<>());
        taken.entrySet().removeIf(e -> now - e.getValue().tick() > CLAIM_TICKS);
        for (Map.Entry<BlockPos, Claim> e : taken.entrySet()) {
            if (e.getValue().colonist().equals(c.id()) && inside(r, e.getKey()) && seatable(level, e.getKey())) {
                e.setValue(new Claim(c.id(), now));
                return e.getKey();
            }
        }
        int reach = Defs.settings().life().seatSearch();
        List<BlockPos> free = new ArrayList<>();
        BlockPos min = r.min().offset(-1, -1, -1);
        BlockPos max = r.max().offset(1, 1, 1);
        BlockPos mid = r.center();
        for (BlockPos p : BlockPos.betweenClosed(min, max)) {
            if (Math.abs(p.getX() - mid.getX()) > reach || Math.abs(p.getZ() - mid.getZ()) > reach
                    || !level.isLoaded(p) || taken.containsKey(p) || !seatable(level, p)) {
                continue;
            }
            free.add(p.immutable());
        }
        if (free.isEmpty()) {
            return null;
        }
        free.sort(java.util.Comparator.comparingDouble(p -> p.distToCenterSqr(body.position())));
        BlockPos pick = free.get(0);
        release(colony, c.id());
        taken.put(pick, new Claim(c.id(), now));
        return pick;
    }

    /** Keeps the colonist's claim on its seat while sitting. */
    static void keep(Colony colony, Colonist c, BlockPos seat, long now) {
        SEATS_TAKEN.computeIfAbsent(colony.id(), k -> new ConcurrentHashMap<>()).put(seat, new Claim(c.id(), now));
    }

    private static boolean inside(Room r, BlockPos p) {
        return p.getX() >= r.min().getX() - 1 && p.getX() <= r.max().getX() + 1 && p.getY() >= r.min().getY() - 1
                && p.getY() <= r.max().getY() + 1 && p.getZ() >= r.min().getZ() - 1 && p.getZ() <= r.max().getZ() + 1;
    }

    /** A seat block (#ringrealms:seats) with its lower half to sit on and room above it for a body. */
    static boolean seatable(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (!s.is(SEATS)) {
            return false;
        }
        if (s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) != Half.BOTTOM
                || s.getBlock() instanceof SlabBlock && s.getValue(SlabBlock.TYPE) != SlabType.BOTTOM) {
            return false;
        }
        for (int dy = 1; dy <= 2; dy++) {
            if (!level.getBlockState(p.above(dy)).getCollisionShape(level, p.above(dy)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Where a body sits on a seat: the middle of its lower half. */
    static Vec3 sitAt(BlockPos seat) {
        return new Vec3(seat.getX() + 0.5, seat.getY() + 0.5, seat.getZ() + 0.5);
    }

    /** The way a body faces on a seat: away from a stair's back, else as it came. */
    static Float sitYaw(ServerLevel level, BlockPos seat) {
        BlockState s = level.getBlockState(seat);
        if (s.getBlock() instanceof StairBlock) {
            Direction back = s.getValue(StairBlock.FACING);
            return back.getOpposite().toYRot();
        }
        return null;
    }

    /** Another colonist's body off work near this one, the same one for a while (by id), or null. */
    private static ColonistEntity friend(ServerLevel level, Colony colony, Colonist c, ColonistEntity body) {
        int r = Defs.settings().life().chatRadius();
        long dayTime = level.getServer().overworld().getDayTime();
        ColonistEntity best = null;
        long bestKey = Long.MAX_VALUE;
        for (Colonist o : colony.living()) {
            if (o == c) {
                continue;
            }
            Activity oa = com.porcupinestudios.ringrealms.sim.Schedules.activity(o, dayTime);
            if (oa != Activity.LEISURE || o.state.equals("wander") || o.state.equals("sulk")) {
                continue;
            }
            if (Bodies.body(level, colony, o.id()) instanceof ColonistEntity b && !b.sitting()
                    && b.distanceToSqr(body) <= (double) r * r) {
                // pairs pick each other: the key is the same from either side
                long key = (o.id().getLeastSignificantBits() ^ c.id().getLeastSignificantBits()) & Long.MAX_VALUE;
                if (key < bestKey) {
                    bestKey = key;
                    best = b;
                }
            }
        }
        return best;
    }

    /** The best food in the stores to hold at a meal (only shown; the meal itself is the simulation's). */
    private static ItemStack food(Colony colony) {
        var foods = ColonySim.foods(colony);
        ResourceLocation id = foods.isEmpty() ? ResourceLocation.withDefaultNamespace("bread") : foods.get(0).getKey();
        return new ItemStack(BuiltInRegistries.ITEM.get(id));
    }

    private static BlockPos around(BlockPos p, long seed, int r) {
        int dx = (int) Math.floorMod(seed, 2L * r + 1) - r;
        int dz = (int) Math.floorMod(seed >> 16, 2L * r + 1) - r;
        return p.offset(dx, 0, dz);
    }
}
