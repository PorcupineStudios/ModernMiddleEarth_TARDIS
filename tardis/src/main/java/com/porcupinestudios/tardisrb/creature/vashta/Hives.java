package com.porcupinestudios.tardisrb.creature.vashta;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;

/**
 * Where the Vashta Nerada live, worked out from the world seed and never stored: the map is cut in squares, some of
 * which hold a hive at a seeded spot if the forest there is the right kind. A big dark library is a hive too: books
 * are their forests, pulped.
 */
public final class Hives {
    /** Forests old and dark enough to hatch them. */
    public static final TagKey<Biome> FOREST = TagKey.create(Registries.BIOME, TardisRB.id("vashta_forest"));
    public static final TagKey<Block> BOOKS = TagKey.create(Registries.BLOCK, TardisRB.id("vashta_books"));
    private static final int SALT = 0x5AAD0;
    private static final int KEPT = 1024;

    /**
     * A hive as felt from one spot.
     *
     * @param id its own number: the same for the same hive always, never 0
     * @param centre its middle
     * @param strength 0 to 1, less towards its edge
     * @param library whether it is one of books
     */
    public record Hive(long id, BlockPos centre, double strength, boolean library) {}

    private record Key(ServerLevel level, long cell, int size) {}

    /**
     * Places that say themselves what hive they hold (a structure, say), asked before forests and bookshelves are.
     * An answer of strength 0 means none, whatever the biome and the books say.
     */
    public static final java.util.List<java.util.function.BiFunction<ServerLevel, BlockPos, Optional<Hive>>> PLACES =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Which squares hold a hive: only saves asking the generator the same thing again. */
    private static final Map<Key, Optional<Hive>> CELLS = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Optional<Hive>> eldest) {
            return size() > KEPT;
        }
    };

    private Hives() {}

    static void clear() {
        CELLS.clear();
    }

    /** What the first of {@link #PLACES} that knows {@code pos} says. */
    public static Optional<Hive> place(ServerLevel level, BlockPos pos) {
        return PLACES.stream().map(p -> p.apply(level, pos)).flatMap(Optional::stream).findFirst();
    }

    /** The strongest forest hive at {@code pos}, if its ground reaches here. */
    public static Optional<Hive> forest(ServerLevel level, BlockPos pos) {
        VashtaTuning.Hive t = VashtaTuning.get().hive();
        int cx = Math.floorDiv(pos.getX(), t.cell()), cz = Math.floorDiv(pos.getZ(), t.cell());
        int around = Mth.positiveCeilDiv(t.radius(), t.cell());
        Hive best = null;
        for (int x = cx - around; x <= cx + around; x++) {
            for (int z = cz - around; z <= cz + around; z++) {
                Hive h = cell(level, x, z, t).orElse(null);
                if (h == null) {
                    continue;
                }
                double dx = h.centre.getX() - pos.getX(), dz = h.centre.getZ() - pos.getZ();
                double strength = h.strength * (1 - Math.sqrt(dx * dx + dz * dz) / t.radius());
                if (strength > 0 && (best == null || strength > best.strength)) {
                    best = new Hive(h.id, h.centre, strength, false);
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** The nearest forest hive's middle, looking {@code cells} squares out each way. */
    public static Optional<Hive> nearest(ServerLevel level, BlockPos pos, int cells) {
        VashtaTuning.Hive t = VashtaTuning.get().hive();
        int cx = Math.floorDiv(pos.getX(), t.cell()), cz = Math.floorDiv(pos.getZ(), t.cell());
        return java.util.stream.IntStream.rangeClosed(-cells, cells).boxed()
                .flatMap(x -> java.util.stream.IntStream.rangeClosed(-cells, cells)
                        .mapToObj(z -> cell(level, cx + x, cz + z, t)))
                .flatMap(Optional::stream)
                .min(java.util.Comparator.comparingDouble(h -> h.centre.distSqr(pos)));
    }

    private static Optional<Hive> cell(ServerLevel level, int x, int z, VashtaTuning.Hive t) {
        Key key = new Key(level, SectionPos.asLong(x, 0, z), t.cell());
        Optional<Hive> known = CELLS.get(key);
        if (known == null) {
            known = work(level, x, z, t);
            CELLS.put(key, known);
        }
        return known;
    }

    private static Optional<Hive> work(ServerLevel level, int x, int z, VashtaTuning.Hive t) {
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0));
        random.setLargeFeatureWithSalt(level.getSeed(), x, z, SALT);
        boolean here = random.nextDouble() < t.chance();
        BlockPos centre = new BlockPos(x * t.cell() + random.nextInt(t.cell()), level.getSeaLevel(),
                z * t.cell() + random.nextInt(t.cell()));
        double strength = 0.5 + random.nextDouble() * 0.5;
        if (!here) {
            return Optional.empty();
        }
        Holder<Biome> biome = level.getUncachedNoiseBiome(centre.getX() >> 2, centre.getY() >> 2, centre.getZ() >> 2);
        return biome.is(FOREST) ? Optional.of(new Hive(id(level, centre, false), centre, strength, false))
                : Optional.empty();
    }

    /** A library round {@code pos}: enough dark-kept books. Counts blocks, so ask seldom. */
    public static Optional<Hive> library(ServerLevel level, BlockPos pos) {
        VashtaTuning.Hive t = VashtaTuning.get().hive();
        if (t.shelves() <= 0) {
            return Optional.empty();
        }
        int r = t.shelfRange();
        int books = 0;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int sx = (pos.getX() - r) >> 4; sx <= (pos.getX() + r) >> 4; sx++) {
            for (int sz = (pos.getZ() - r) >> 4; sz <= (pos.getZ() + r) >> 4; sz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(sx, sz);
                if (chunk == null) {
                    continue;
                }
                for (int sy = (pos.getY() - r) >> 4; sy <= (pos.getY() + r) >> 4; sy++) {
                    int index = chunk.getSectionIndexFromSectionY(sy);
                    if (index < 0 || index >= chunk.getSectionsCount()) {
                        continue;
                    }
                    LevelChunkSection section = chunk.getSection(index);
                    // the palette says at once that most sections hold no books
                    if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(BOOKS))) {
                        continue;
                    }
                    for (int i = 0; i < 4096; i++) {
                        at.set((sx << 4) + (i & 15), (sy << 4) + (i >> 8), (sz << 4) + (i >> 4 & 15));
                        if (Math.abs(at.getX() - pos.getX()) <= r && Math.abs(at.getY() - pos.getY()) <= r
                                && Math.abs(at.getZ() - pos.getZ()) <= r
                                && section.getBlockState(i & 15, i >> 8, i >> 4 & 15).is(BOOKS)) {
                            books++;
                        }
                    }
                }
            }
        }
        if (books < t.shelves()) {
            return Optional.empty();
        }
        // a library keeps its number wherever in it you stand: squares of 32 blocks
        BlockPos centre = new BlockPos(pos.getX() >> 5 << 5, pos.getY() >> 5 << 5, pos.getZ() >> 5 << 5);
        return Optional.of(new Hive(id(level, centre, true), pos.immutable(),
                Math.min(1, books / (t.shelves() * 3.0) + 0.2), true));
    }

    private static long id(ServerLevel level, BlockPos centre, boolean library) {
        long id = centre.asLong() * 31 + level.dimension().location().toString().hashCode() * 2L + (library ? 1 : 0);
        return id == 0 ? 1 : id;
    }
}
