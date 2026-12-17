package com.porcupinestudios.ringbearer.api.world;

import com.porcupinestudios.ringbearer.api.ApiConfig;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Which world is which. Every world is its own dimension with a fixed id, the same in every save: the vanilla
 * Overworld is always {@code minecraft:overworld}, Middle-earth always {@code lotr_port:middle_earth}, Roshar always
 * {@code stormlight_archive:roshar}. So "where is this player" is {@code level.dimension()}, for every mod and every
 * data file. No mod replaces the Overworld.
 *
 * <p>The <b>start world</b> is where new players are placed when they first join and where they respawn without a bed
 * (or with a broken one): chosen once, when the world is created, from the config {@code worlds.startWorld} or else
 * the {@link StartWorld} with the highest priority a mod registered, and saved ({@code data/ringbearer_worlds.dat}) so a later config
 * change never moves an existing world. Each world's spawn is found once and saved too (only the Overworld has a
 * vanilla spawn of its own: other dimensions share the Overworld's).
 *
 * <p>What the Overworld did alone that this gives every world: the respawn ({@code mixin/PlayerRespawnMixin}),
 * sleeping through the night from any world, and nether portals back to the world you came from
 * ({@code mixin/NetherReturnMixin}).
 */
public final class Worlds extends SavedData {
    public static final String FILE = "ringbearer_worlds";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 1;
    /** Player data flag: placed in the start world on their first join. */
    public static final String PLACED = "ringbearer_api:placed";
    /** Entity data: the dimension an entity left through a nether portal into the Nether. */
    public static final String PORTAL_FROM = "ringbearer_api:portal_from";
    private static final SavedData.Factory<Worlds> FACTORY = new SavedData.Factory<>(Worlds::new, Worlds::load, null);

    private ResourceKey<Level> start;
    private final Map<ResourceKey<Level>, BlockPos> spawns = new HashMap<>();

    public static void register(IEventBus gameBus) {
        gameBus.addListener((ServerStartedEvent e) -> {
            ResourceKey<Level> s = start(e.getServer());
            RingBearerApi.LOG.info("Start world: {}", s.location());
        });
        gameBus.addListener(Worlds::placeOnFirstJoin);
        gameBus.addListener(EventPriority.LOWEST, Worlds::sleptOutside);
    }

    public static Worlds get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    /** The world new players start in and respawn in without a bed. */
    public static ResourceKey<Level> start(MinecraftServer server) {
        Worlds w = get(server);
        if (w.start == null || server.getLevel(w.start) == null) {
            ResourceKey<Level> chosen = choose(server);
            if (w.start != null) {
                RingBearerApi.LOG.warn("Start world {} is missing; using {}", w.start.location(), chosen.location());
            }
            w.start = chosen;
            w.setDirty();
        }
        return w.start;
    }

    /** Moves this world's start world (a command, a test); players already placed stay where they are. */
    public static void setStart(MinecraftServer server, ResourceKey<Level> dimension) {
        Worlds w = get(server);
        w.start = dimension;
        w.setDirty();
    }

    /** The start world's level (the Overworld if it went missing). */
    public static ServerLevel startLevel(MinecraftServer server) {
        ServerLevel level = server.getLevel(start(server));
        return level == null ? server.overworld() : level;
    }

    /** Whether a level is the start world. */
    public static boolean isStart(ServerLevel level) {
        return level.dimension() == start(level.getServer());
    }

    /**
     * A level's spawn: the Overworld's own; any other world's found once (by its {@link StartWorld} finder, else the
     * ground at 0, 0) and saved. Use this, never {@code getSharedSpawnPos}, which in every dimension but the
     * Overworld is the Overworld's.
     */
    public static BlockPos spawn(ServerLevel level) {
        if (level.dimension() == Level.OVERWORLD) {
            return level.getSharedSpawnPos();
        }
        Worlds w = get(level.getServer());
        BlockPos at = w.spawns.get(level.dimension());
        if (at == null) {
            BlockPos found = Providers.startWorlds().stream().filter(s -> s.dimension() == level.dimension())
                    .findFirst().flatMap(s -> s.spawn().find(level)).orElse(BlockPos.ZERO);
            at = surface(level, found.getX(), found.getZ());
            w.spawns.put(level.dimension(), at);
            w.setDirty();
            RingBearerApi.LOG.info("Spawn of {}: {}", level.dimension().location(), at.toShortString());
        }
        return at;
    }

    /** Moves a level's spawn (a command, a mod's story). */
    public static void setSpawn(ServerLevel level, BlockPos pos) {
        if (level.dimension() == Level.OVERWORLD) {
            level.setDefaultSpawnPos(pos, 0);
            return;
        }
        Worlds w = get(level.getServer());
        w.spawns.put(level.dimension(), pos.immutable());
        w.setDirty();
    }

    /** The first open block above the ground at a column (loads the chunk). */
    public static BlockPos surface(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    private static ResourceKey<Level> choose(MinecraftServer server) {
        String configured = ApiConfig.START_WORLD.get().trim();
        if (!configured.isEmpty()) {
            ResourceLocation id = ResourceLocation.tryParse(configured);
            ResourceKey<Level> key = id == null ? null : ResourceKey.create(Registries.DIMENSION, id);
            if (key != null && server.getLevel(key) != null) {
                return key;
            }
            RingBearerApi.LOG.warn("worlds.startWorld {} is not a dimension of this world; ignoring it", configured);
        }
        StartWorld best = null;
        for (StartWorld s : Providers.startWorlds()) {
            if (server.getLevel(s.dimension()) != null && (best == null || s.priority() > best.priority())) {
                best = s;
            }
        }
        return best == null ? Level.OVERWORLD : best.dimension();
    }

    /** New players start in the start world. */
    private static void placeOnFirstJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || kept(player).getBoolean(PLACED)) {
            return;
        }
        kept(player).putBoolean(PLACED, true);
        ServerLevel start = startLevel(player.server);
        if (start.dimension() == Level.OVERWORLD || player.level().dimension() != Level.OVERWORLD) {
            return;
        }
        BlockPos at = spawn(start);
        player.teleportTo(start, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot(), player.getXRot());
    }

    /**
     * Sleeping through the night outside the Overworld: vanilla sets the time on the level, which for any other
     * dimension changes nothing (every level shares the Overworld's day time), so the night never ended there.
     */
    private static void sleptOutside(SleepFinishedTimeEvent event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() != Level.OVERWORLD) {
            level.getServer().overworld().setDayTime(event.getNewTime());
        }
    }

    /** Where a nether portal in the Nether leads an entity: back to the world it came from, else the Overworld. */
    public static ResourceKey<Level> netherReturn(MinecraftServer server, net.minecraft.world.entity.Entity entity) {
        ResourceLocation from = ResourceLocation.tryParse(kept(entity).getString(PORTAL_FROM));
        if (from != null) {
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, from);
            if (key != Level.NETHER && server.getLevel(key) != null) {
                return key;
            }
        }
        return Level.OVERWORLD;
    }

    /** Remembers the world an entity leaves into the Nether by a nether portal. */
    public static void leftForNether(net.minecraft.world.entity.Entity entity, ResourceKey<Level> from) {
        kept(entity).putString(PORTAL_FROM, from.location().toString());
    }

    /** An entity's own data that lasts: for a player, the part NeoForge keeps through death. */
    private static CompoundTag kept(net.minecraft.world.entity.Entity entity) {
        if (!(entity instanceof net.minecraft.world.entity.player.Player)) {
            return entity.getPersistentData();
        }
        CompoundTag data = entity.getPersistentData();
        if (!data.contains(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG)) {
            data.put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return data.getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
    }

    // ---------------------------------------------------------------- save

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        if (start != null) {
            tag.putString("start", start.location().toString());
        }
        CompoundTag s = new CompoundTag();
        spawns.forEach((dim, pos) -> s.put(dim.location().toString(), NbtUtils.writeBlockPos(pos)));
        tag.put("spawns", s);
        return tag;
    }

    public static Worlds load(CompoundTag tag, HolderLookup.Provider registries) {
        Worlds w = new Worlds();
        ResourceLocation start = ResourceLocation.tryParse(tag.getString("start"));
        if (tag.contains("start") && start != null) {
            w.start = ResourceKey.create(Registries.DIMENSION, start);
        }
        CompoundTag s = tag.getCompound("spawns");
        for (String key : s.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            Optional<BlockPos> pos = NbtUtils.readBlockPos(s, key);
            if (id != null && pos.isPresent()) {
                w.spawns.put(ResourceKey.create(Registries.DIMENSION, id), pos.get());
            }
        }
        return w;
    }
}
