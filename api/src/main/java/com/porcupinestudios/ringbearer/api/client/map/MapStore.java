package com.porcupinestudios.ringbearer.api.client.map;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.map.ink.MapRegion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

/**
 * What this client has mapped, kept per world and dimension under
 * {@code <game dir>/ringbearer_map/<world>/<dimension>/r.<x>.<z>.dat} (only the world's facts, never a style). Regions
 * load and save on one worker thread; the main thread only ever touches loaded regions. Client side.
 */
public final class MapStore {
    /** Regions kept in memory per dimension beyond those the map is showing (about 3 MB each). */
    private static final int KEEP = 40;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Ring Bearer map");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final ConcurrentLinkedQueue<Runnable> MAIN = new ConcurrentLinkedQueue<>();
    private static MapStore current;

    private final Path root;
    private final Map<ResourceKey<Level>, Dim> dims = new HashMap<>();

    /** One dimension's regions. */
    public static final class Dim {
        public final ResourceKey<Level> dimension;
        final Path dir;
        final Map<Long, MapRegion> loaded = new ConcurrentHashMap<>();
        final Set<Long> loading = ConcurrentHashMap.newKeySet();
        /** Every region with a file or loaded (so the map knows where to look). */
        final Set<Long> known = ConcurrentHashMap.newKeySet();
        final Map<Long, Long> used = new HashMap<>();

        Dim(ResourceKey<Level> dimension, Path dir) {
            this.dimension = dimension;
            this.dir = dir;
        }

        /** The region if loaded; otherwise starts loading it (or makes it empty if there is no file) and gives null. */
        public MapRegion get(int rx, int rz) {
            long key = MapRegion.key(rx, rz);
            MapRegion r = loaded.get(key);
            used.put(key, System.nanoTime());
            if (r != null) {
                return r;
            }
            if (loading.add(key)) {
                WORKER.execute(() -> {
                    MapRegion read = read(rx, rz);
                    MAIN.add(() -> {
                        loaded.putIfAbsent(key, read != null ? read : new MapRegion(rx, rz));
                        loading.remove(key);
                        if (read != null) {
                            MapTiles.neighbourLoaded(dimension, rx, rz);
                        }
                    });
                });
            }
            return null;
        }

        /** Loaded only, never starts a load. */
        public MapRegion peek(long key) {
            return loaded.get(key);
        }

        public Set<Long> known() {
            return known;
        }

        void noteKnown(long key) {
            known.add(key);
        }

        private Path file(int rx, int rz) {
            return dir.resolve("r." + rx + "." + rz + ".dat");
        }

        private MapRegion read(int rx, int rz) {
            Path f = file(rx, rz);
            if (!Files.isRegularFile(f)) {
                return null;
            }
            try {
                MapRegion r = MapRegion.load(NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap()));
                if (r == null) {
                    RingBearerApi.LOG.warn("Map region {} is from a newer version or damaged; starting it again", f);
                }
                return r;
            } catch (IOException | RuntimeException e) {
                RingBearerApi.LOG.warn("Could not read map region {}", f, e);
                return null;
            }
        }

        /** Saves changed regions (copied here, written on the worker) and drops the least used beyond the limit. */
        void save(boolean all) {
            for (MapRegion r : loaded.values()) {
                if (r.dirty()) {
                    CompoundTag tag = r.save();
                    r.clean();
                    Path f = file(r.rx, r.rz);
                    WORKER.execute(() -> write(f, tag));
                }
            }
            if (!all && loaded.size() > KEEP) {
                List<Long> keys = new ArrayList<>(loaded.keySet());
                keys.sort((a, b) -> Long.compare(used.getOrDefault(a, 0L), used.getOrDefault(b, 0L)));
                for (int i = 0; i < keys.size() - KEEP; i++) {
                    loaded.remove(keys.get(i));
                    used.remove(keys.get(i));
                }
            }
        }

        private static void write(Path f, CompoundTag tag) {
            try {
                Files.createDirectories(f.getParent());
                Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
                NbtIo.writeCompressed(tag, tmp);
                Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                RingBearerApi.LOG.warn("Could not save map region {}", f, e);
            }
        }
    }

    private MapStore(Path root) {
        this.root = root;
    }

    /** The store of the world this client is in, or null when not in one. */
    public static MapStore current() {
        return current;
    }

    public Path root() {
        return root;
    }

    public synchronized Dim dim(ResourceKey<Level> dimension) {
        return dims.computeIfAbsent(dimension, d -> {
            Path dir = root.resolve(safe(d.location().getNamespace() + "_" + d.location().getPath()));
            Dim dim = new Dim(d, dir);
            WORKER.execute(() -> {
                if (Files.isDirectory(dir)) {
                    try (Stream<Path> files = Files.list(dir)) {
                        files.forEach(p -> {
                            String[] parts = p.getFileName().toString().split("\\.");
                            if (parts.length == 4 && parts[0].equals("r") && parts[3].equals("dat")) {
                                try {
                                    dim.known.add(MapRegion.key(Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
                                } catch (NumberFormatException ignored) {
                                    // not ours
                                }
                            }
                        });
                    } catch (IOException e) {
                        RingBearerApi.LOG.warn("Could not list the map folder {}", dir, e);
                    }
                }
            });
            return dim;
        });
    }

    /** Opens the store for the world just joined. */
    public static void open(Minecraft mc) {
        close();
        current = new MapStore(mc.gameDirectory.toPath().resolve("ringbearer_map").resolve(worldId(mc)));
    }

    /** Saves everything and forgets the world (leaving it). */
    public static void close() {
        if (current != null) {
            synchronized (current) {
                current.dims.values().forEach(d -> d.save(true));
            }
            current = null;
        }
        MapTiles.clear();
    }

    /** Saves what changed (every so often while playing). */
    public static void saveSome() {
        if (current != null) {
            synchronized (current) {
                current.dims.values().forEach(d -> d.save(false));
            }
        }
    }

    /** Runs what the worker finished; call each client tick and frame. */
    public static void drain() {
        Runnable r;
        int n = 0;
        while (n++ < 64 && (r = MAIN.poll()) != null) {
            r.run();
        }
    }

    static void work(Runnable job) {
        WORKER.execute(job);
    }

    static void onMain(Runnable job) {
        MAIN.add(job);
    }

    /** A folder name for the world: the save's folder in single player, the server's address in multiplayer. */
    static String worldId(Minecraft mc) {
        if (mc.getSingleplayerServer() != null) {
            Path p = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            return "local_" + safe(String.valueOf(p.getFileName()));
        }
        if (mc.getCurrentServer() != null) {
            return "server_" + safe(mc.getCurrentServer().ip);
        }
        return "unknown";
    }

    static String safe(String s) {
        return s.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
