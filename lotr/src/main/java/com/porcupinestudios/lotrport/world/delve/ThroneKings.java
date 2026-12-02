package com.porcupinestudios.lotrport.world.delve;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.behaviour.ThroneBehaviour;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Kings on their thrones (the Great Goblin, Aaron 2026-12-02): {@code data/<ns>/throne_kings/<name>.json} (reloads
 * with /reload) names a delve whose plan has a throne ({@code throne_seat} and its {@code throne_walk_N} points), the
 * NPC who sits there, how long after he dies a new one takes the seat ({@code respawn_ticks}, 6000 = 5 minutes), how
 * near a player must be ({@code near}) and how far in front of the seat block's middle he stands to sit down ({@code
 * seat_forward}: on the floor before the seat, his feet planted there; seated, his body goes back onto the seat). Once a second, when a player is that near and the throne's chunks are loaded, the king is checked:
 * alive, nothing to do; never seated or dead long enough, a new king is seated, already sat down, with his
 * {@link ThroneBehaviour.Home}. Who is king and when he died is saved per throne ({@code lotr_port_throne_kings}), so
 * the wait carries over a restart.
 */
public final class ThroneKings extends SavedData {
    public record Def(ResourceLocation delve, ResourceLocation npc, int respawnTicks, int near, float seatForward) {
        public static final Codec<Def> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("delve").forGetter(Def::delve),
                ResourceLocation.CODEC.fieldOf("npc").forGetter(Def::npc),
                Codec.INT.optionalFieldOf("respawn_ticks", 6000).forGetter(Def::respawnTicks),
                Codec.INT.optionalFieldOf("near", 96).forGetter(Def::near),
                Codec.FLOAT.optionalFieldOf("seat_forward", 0.85f).forGetter(Def::seatForward)).apply(i, Def::new));
    }

    /** One throne's king (if one has been seated) and when he died ({@code -1}: alive or never seated). */
    public record King(Optional<UUID> id, long diedAt) {
        static final Codec<King> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.optionalFieldOf("id").forGetter(King::id),
                Codec.LONG.optionalFieldOf("died_at", -1L).forGetter(King::diedAt)).apply(i, King::new));
    }

    public static final String FILE = "lotr_port_throne_kings";
    public static final int DATA_VERSION = 1;
    private static final Codec<Map<String, King>> KINGS = Codec.unboundedMap(Codec.STRING, King.CODEC);
    private static final SavedData.Factory<ThroneKings> FACTORY =
            new SavedData.Factory<>(ThroneKings::new, ThroneKings::load, null);
    private static final CodecJsonLoader<Def> LOADER = new CodecJsonLoader<>("throne_kings", Def.CODEC);
    /** How far from a delve's anchor a player must be before its plan is even looked at (making one takes a while). */
    private static final int ANCHOR_RANGE = 3000;
    private static final float[] YAW = {180f, -90f, 0f, 90f};

    private final Map<String, King> kings = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(LOADER));
        NeoForge.EVENT_BUS.addListener(ThroneKings::onTick);
        ThroneBehaviour.onDeath = ThroneKings::died;
    }

    public static Map<ResourceLocation, Def> defs() {
        return LOADER.entries();
    }

    public static ThroneKings get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    public Optional<King> king(String key) {
        return Optional.ofNullable(kings.get(key));
    }

    /** A king died: the seat stays empty for the throne's respawn time. */
    public static void died(ServerLevel level, String key) {
        ThroneKings data = get(level);
        data.kings.put(key, new King(Optional.empty(), level.getGameTime()));
        data.setDirty();
    }

    private static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.players().isEmpty()
                || level.getGameTime() % 20 != 0 || level != LotrDimensions.middleEarth(level.getServer())) {
            return;
        }
        LOADER.entries().forEach((id, def) -> {
            try {
                check(level, id.toString(), def);
            } catch (RuntimeException e) {
                LotrPort.LOG.error("[throne] checking {} failed", id, e);
            }
        });
    }

    /** Where a throne is: its king's home, from the delve's plan; empty if the delve has no throne. */
    public static Optional<ThroneBehaviour.Home> home(ServerLevel level, String key, Def def) {
        Optional<DelveFeature.Config> config = DelveFeature.config(level.getServer(), def.delve());
        if (config.isEmpty()) {
            return Optional.empty();
        }
        DelvePlan plan = DelveFeature.plan(level.getServer(), config.get(), level.getSeed());
        int[] seat = plan.doorway("throne_seat");
        if (seat == null) {
            return Optional.empty();
        }
        // in front of the seat block's middle (the way he faces), on the floor where his feet stay while he sits
        int f = seat[3];
        Vec3 at = new Vec3(seat[0] + 0.5 + DelveSpec.DX[f] * def.seatForward(), seat[1],
                seat[2] + 0.5 + DelveSpec.DZ[f] * def.seatForward());
        if (level.hasChunkAt(BlockPos.containing(at))) {
            at = new Vec3(at.x, standY(level, at), at.z); // on the floor as built
        }
        List<Vec3> walk = new ArrayList<>();
        for (int i = 0; plan.doorway("throne_walk_" + i) != null; i++) {
            int[] p = plan.doorway("throne_walk_" + i);
            walk.add(new Vec3(p[0] + 0.5, p[1], p[2] + 0.5));
        }
        return Optional.of(new ThroneBehaviour.Home(key, at, YAW[seat[3]], List.copyOf(walk)));
    }

    /** Whether any player is within {@code range} blocks (across the map) of a delve's anchor; true without one. */
    private static boolean nearAnchor(ServerLevel level, DelveFeature.Config config, int range) {
        JsonObject spec = config.spec().getAsJsonObject();
        if (!spec.has("anchor")) {
            return true;
        }
        JsonArray a = spec.getAsJsonArray("anchor");
        double ax = a.get(0).getAsDouble();
        double az = a.get(1).getAsDouble();
        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - ax;
            double dz = p.getZ() - az;
            if (dx * dx + dz * dz < (double) range * range) {
                return true;
            }
        }
        return false;
    }

    /** Seats a king when the throne is empty and his wait is over; returns the king there now, if any. */
    public static Optional<LotrNpc> check(ServerLevel level, String key, Def def) {
        Optional<DelveFeature.Config> config = DelveFeature.config(level.getServer(), def.delve());
        if (config.isEmpty() || !nearAnchor(level, config.get(), ANCHOR_RANGE)) {
            return Optional.empty();
        }
        Optional<ThroneBehaviour.Home> found = home(level, key, def);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        ThroneBehaviour.Home home = found.get();
        Vec3 seat = home.seat();
        if (level.getNearestPlayer(seat.x, seat.y, seat.z, def.near(), false) == null) {
            return Optional.empty();
        }
        BlockPos at = BlockPos.containing(seat);
        ChunkPos chunk = new ChunkPos(at);
        for (int dx = -1; dx <= 1; dx++) { // his court and his walk loaded, entities and all, so he isn't missed
            for (int dz = -1; dz <= 1; dz++) {
                if (!level.hasChunk(chunk.x + dx, chunk.z + dz)
                        || !level.areEntitiesLoaded(ChunkPos.asLong(chunk.x + dx, chunk.z + dz))) {
                    return Optional.empty();
                }
            }
        }
        return Optional.ofNullable(seat(level, key, def, home, false));
    }

    /**
     * The king of a throne: the one on record if he is about, else any NPC of the king's type in his court (taken
     * as king), else a new one seated now if {@code force} or his wait is over; null while the seat waits.
     */
    public static LotrNpc seat(ServerLevel level, String key, Def def, ThroneBehaviour.Home home, boolean force) {
        ThroneKings data = get(level);
        King king = data.kings.getOrDefault(key, new King(Optional.empty(), -1));
        Vec3 seat = home.seat();
        LotrNpc npc = null;
        if (king.id().isPresent()) {
            Entity e = level.getEntity(king.id().get());
            npc = e instanceof LotrNpc n && n.isAlive() ? n : null;
        }
        if (npc == null) {
            List<LotrNpc> court = level.getEntitiesOfClass(LotrNpc.class, new AABB(seat, seat).inflate(32),
                    n -> n.isAlive() && n.typeId().equals(def.npc()));
            npc = court.isEmpty() ? null : court.get(0);
        }
        if (npc != null) {
            if (king.id().filter(npc.getUUID()::equals).isEmpty()) {
                data.kings.put(key, new King(Optional.of(npc.getUUID()), -1));
                data.setDirty();
            }
            if (ThroneBehaviour.home(npc).filter(home::equals).isEmpty()) {
                ThroneBehaviour.setHome(npc, home); // a new plan or a stray king: this is where he sits now
            }
            return npc;
        }
        if (!force && king.diedAt() >= 0 && level.getGameTime() - king.diedAt() < def.respawnTicks()) {
            return null;
        }
        double y = Math.max(seat.y, standY(level, seat));
        Optional<LotrNpc> made = LotrNpc.create(level, def.npc(), seat.x, y, seat.z, level.random);
        if (made.isEmpty()) {
            return null;
        }
        npc = made.get();
        float yaw = home.yaw();
        npc.moveTo(seat.x, y, seat.z, yaw, 0);
        npc.setYBodyRot(yaw);
        npc.setYHeadRot(yaw);
        npc.setPersistenceRequired();
        ThroneBehaviour.setHome(npc, home);
        ThroneBehaviour.setSeated(npc, true, yaw);
        level.addFreshEntity(npc);
        data.kings.put(key, new King(Optional.of(npc.getUUID()), -1));
        data.setDirty();
        LotrPort.LOG.info("[throne] {} seated at {} {} {}", def.npc(), (int) seat.x, (int) y, (int) seat.z);
        return npc;
    }

    /** The top of what stands at the seat (the seat's slab), so he sits on it, not in it. */
    private static double standY(ServerLevel level, Vec3 seat) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int x = (int) Math.floor(seat.x);
        int z = (int) Math.floor(seat.z);
        for (int y = (int) Math.floor(seat.y) + 1; y >= (int) Math.floor(seat.y) - 2; y--) {
            p.set(x, y, z);
            BlockState s = level.getBlockState(p);
            VoxelShape shape = s.getCollisionShape(level, p);
            if (!shape.isEmpty()) {
                return y + shape.max(Direction.Axis.Y);
            }
        }
        return seat.y;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        KINGS.encodeStart(NbtOps.INSTANCE, kings).result().ifPresent(t -> tag.put("kings", t));
        return tag;
    }

    public static ThroneKings load(CompoundTag tag, HolderLookup.Provider registries) {
        ThroneKings data = new ThroneKings();
        // dataVersion 1 is the only format so far
        if (tag.contains("kings")) {
            KINGS.parse(NbtOps.INSTANCE, tag.get("kings")).result().ifPresent(data.kings::putAll);
        }
        return data;
    }
}
