package com.porcupinestudios.stormlight.world;

import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.concurrent.CompletableFuture;
import net.minecraft.util.Mth;

/**
 * The Shattered Plains as the map screen draws them: this world's own chasms and plateaus, one byte per cell of
 * {@code map_overlay_cell} blocks ({@code roshar_map.json}), coded by {@link ShatteredPlains#overlayCode}. The server
 * works it out once per world seed, off the server thread, and sends it with the map; the seed itself never leaves
 * the server.
 *
 * @param seedHash which world it was made for (a hash, so the client can tell it already has it)
 * @param originX unwrapped block x of the first cell's corner
 * @param originZ block z of the first cell's corner
 * @param cell blocks per cell
 * @param size cells along each side
 * @param codes the cells, row by row (x fastest)
 */
public record PlainsOverlay(int seedHash, int originX, int originZ, int cell, int size, byte[] codes) {
    private static volatile CompletableFuture<PlainsOverlay> pending;
    private static volatile long pendingSeed = Long.MIN_VALUE;

    /** The overlay for this world, or null while it is still being worked out (it is started on the first ask). */
    public static PlainsOverlay current() {
        ShatteredPlains plains = ShatteredPlains.current();
        long seed = plains.seed();
        CompletableFuture<PlainsOverlay> p = pending;
        if (p == null || pendingSeed != seed) {
            synchronized (PlainsOverlay.class) {
                if (pending == null || pendingSeed != seed) {
                    pendingSeed = seed;
                    pending = CompletableFuture.supplyAsync(() -> build(plains, RosharMap.get()));
                }
                p = pending;
            }
        }
        return p.getNow(null);
    }

    /** Starts working out the overlay for the world seed just set (server start). */
    public static void warm() {
        current();
    }

    public static PlainsOverlay build(ShatteredPlains plains, RosharMap map) {
        long start = System.nanoTime();
        var j = map.json().getAsJsonObject("shattered_plains");
        int cell = j.get("map_overlay_cell").getAsInt();
        // a margin past the shattering so the overlay covers all the map paints as plains (and its own cracks)
        double extent = plains.extent() * j.get("map_overlay_margin").getAsDouble();
        int size = Mth.ceil(2 * extent / cell);
        int ox = (int) Math.floor(plains.centerX() - size * cell / 2.0);
        int oz = (int) Math.floor(plains.centerZ() - size * cell / 2.0);
        byte[] codes = new byte[size * size];
        for (int row = 0; row < size; row++) {
            double z = oz + (row + 0.5) * cell;
            for (int i = 0; i < size; i++) {
                double x = ox + (i + 0.5) * cell;
                int code = plains.overlayCode(x, z);
                // a round rim over the painted plains (the painting's own cracks reach a little past the shattering)
                if (code == ShatteredPlains.CODE_NONE && Math.hypot(x - plains.centerX(), z - plains.centerZ()) < extent) {
                    code = ShatteredPlains.CODE_RIM;
                }
                codes[row * size + i] = (byte) code;
            }
        }
        StormlightArchive.LOG.info("Shattered Plains map overlay: {}x{} cells of {} blocks in {} ms", size, size, cell,
                (System.nanoTime() - start) / 1_000_000);
        // never 0, which means "none" (a world seed of 0 is common in tests)
        int hash = Long.hashCode((plains.seed() + 0x632BE59BD9B4E019L) * 0x9E3779B97F4A7C15L);
        return new PlainsOverlay(hash == 0 ? 1 : hash, ox, oz, cell, size, codes);
    }
}
