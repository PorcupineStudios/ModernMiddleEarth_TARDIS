package com.porcupinestudios.lotrport.world;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Dev tool (Aaron 2026-11-14, tuning the Shire): {@code -Dlotr_port.terrainpreview=<x>,<z>,<size>} on a server of the
 * Middle-earth world type generates the square of {@code size} blocks round x, z, writes {@code terrain_preview/}
 * in the run folder ({@code relief.png}: shaded ground, water blue, tree crowns dark; {@code variants.png}: the biome
 * variant patches over the relief; {@code blocks.png}: each column's top block in its map colour; {@code stats.txt}) and stops the JVM without saving ({@code
 * -Dlotr_port.terrainpreview.save=true}: stops normally and saves the world, to look round it with a client). Stats: water share, slope
 * percentiles, and overhangs (columns with air within 6 blocks under the ground's top, above sea level; trees are
 * looked through), with the first few spots.
 */
public final class TerrainPreview {
    private TerrainPreview() {}

    static void runIfAsked(MinecraftServer server) {
        if (Boolean.getBoolean("lotr_port.landmarks")) {
            landmarks();
        }
        String arg = System.getProperty("lotr_port.terrainpreview");
        if (arg == null) {
            return;
        }
        try {
            String[] p = arg.split(",");
            run(LotrDimensions.middleEarth(server), Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()),
                    Integer.parseInt(p[2].trim()), server.getServerDirectory().resolve("terrain_preview"));
        } catch (Exception e) {
            LotrPort.LOG.error("[preview] failed", e);
        }
        if (Boolean.getBoolean("lotr_port.terrainpreview.save")) {
            server.halt(false); // stops normally and saves, for a client to look round afterwards
            return;
        }
        org.apache.logging.log4j.LogManager.shutdown();
        Runtime.getRuntime().halt(0);
    }

    static void run(ServerLevel level, int cx, int cz, int size, Path out) throws IOException {
        long start = System.nanoTime();
        int x0 = cx - size / 2;
        int z0 = cz - size / 2;
        int[] ground = new int[size * size];
        int[] kind = new int[size * size]; // 0 ground, 1 water, 2 tree crown
        int[] seen = new int[size * size]; // map colour of the top block seen from above (blocks.png)
        Map<String, Integer> grounds = new HashMap<>(); // what the ground is made of
        int webColumns = 0;
        boolean[] overhang = new boolean[size * size];
        int sea = level.getSeaLevel();
        int overhangs = 0;
        List<String> spots = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int chx = x0 >> 4; chx <= (x0 + size - 1) >> 4; chx++) {
            for (int chz = z0 >> 4; chz <= (z0 + size - 1) >> 4; chz++) {
                LevelChunk chunk = level.getChunk(chx, chz);
                for (int i = 0; i < 16; i++) {
                    for (int k = 0; k < 16; k++) {
                        int x = (chx << 4) + i;
                        int z = (chz << 4) + k;
                        if (x < x0 || z < z0 || x >= x0 + size || z >= z0 + size) {
                            continue;
                        }
                        int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, i, k);
                        int y = top;
                        boolean crown = false;
                        int above = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, i, k) - 1;
                        BlockState first = level.getBlockState(m.set(x, above, z));
                        seen[(z - z0) * size + (x - x0)] = first.getMapColor(level, m).col;
                        BlockState s = level.getBlockState(m.set(x, y, z));
                        boolean web = false;
                        // look through trees, plants, webs and air down to the ground
                        while (y > level.getMinBuildHeight() && (s.isAir() || s.is(BlockTags.LEAVES)
                                || s.is(BlockTags.LOGS) || s.is(net.minecraft.world.level.block.Blocks.COBWEB)
                                || s.is(net.minecraft.world.level.block.Blocks.MUSHROOM_STEM)
                                || s.canBeReplaced() && s.getFluidState().isEmpty())) {
                            crown |= s.is(BlockTags.LEAVES);
                            web |= s.is(net.minecraft.world.level.block.Blocks.COBWEB);
                            y--;
                            s = level.getBlockState(m.set(x, y, z));
                        }
                        webColumns += web ? 1 : 0;
                        grounds.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock())
                                .getPath(), 1, Integer::sum);
                        int idx = (z - z0) * size + (x - x0);
                        boolean water = !s.getFluidState().isEmpty();
                        if (water) {
                            while (y > level.getMinBuildHeight() && !level.getBlockState(m.set(x, y, z))
                                    .getFluidState().isEmpty()) {
                                y--;
                            }
                        }
                        ground[idx] = y;
                        kind[idx] = water ? 1 : crown ? 2 : 0;
                        if (!water && y > sea) {
                            for (int d = 1; d <= 6; d++) {
                                if (level.getBlockState(m.set(x, y - d, z)).isAir()) {
                                    overhangs++;
                                    overhang[idx] = true;
                                    if (spots.size() < 12) {
                                        spots.add(x + " " + y + " " + z);
                                    }
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        }
        Files.createDirectories(out);
        BufferedImage relief = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        BufferedImage variants = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        MiddleEarthMap map = MiddleEarthMap.get();
        Map<String, Integer> colours = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        int[] palette = {0xE8C547, 0x3A7D2C, 0x1F5A1A, 0xB86B3A, 0x6B8E23, 0xEEEEEE, 0xC9B26B, 0xD9534F, 0x8E44AD,
                0x4AA3DF};
        double[] slopes = new double[size * size];
        int n = 0;
        int water = 0;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int idx = z * size + x;
                int g = ground[idx];
                double dx = x + 1 < size ? ground[idx + 1] - g : g - ground[idx - 1];
                double dz = z + 1 < size ? ground[idx + size] - g : g - ground[idx - size];
                if (kind[idx] != 1) {
                    slopes[n++] = Math.hypot(dx, dz);
                } else {
                    water++;
                }
                double shade = Math.max(0.35, Math.min(1.25, 0.85 - 0.18 * (dx + dz)));
                double t = Math.max(0, Math.min(1, (g - 60) / 50.0));
                int r, gr, b;
                if (kind[idx] == 1) {
                    r = 40; gr = 80; b = 170;
                } else if (kind[idx] == 2) {
                    r = (int) (25 + 20 * t); gr = (int) (70 + 30 * t); b = 25;
                } else {
                    r = (int) (80 + 90 * t); gr = (int) (150 + 50 * t); b = (int) (60 + 50 * t);
                }
                int rgb = rgb(r * shade, gr * shade, b * shade);
                relief.setRGB(x, z, rgb);
                String v = map.variantAt(x0 + x, z0 + z);
                String key = v == null ? "plain" : v;
                counts.merge(key, 1, Integer::sum);
                int c = v == null ? 0x808080 : colours.computeIfAbsent(v, k -> palette[colours.size() % palette.length]);
                double l = kind[idx] == 1 ? 0.35 : shade * 0.75;
                variants.setRGB(x, z, rgb(((c >> 16) & 255) * l, ((c >> 8) & 255) * l, (c & 255) * l));
            }
        }
        ImageIO.write(relief, "png", out.resolve("relief.png").toFile());
        for (int i = 0; i < size * size; i++) {
            if (overhang[i]) {
                relief.setRGB(i % size, i / size, 0xFF2020);
            }
        }
        ImageIO.write(relief, "png", out.resolve("overhangs.png").toFile()); // the relief with overhangs in red
        ImageIO.write(variants, "png", out.resolve("variants.png").toFile());
        // blocks.png (2026-11-25): what a bird sees, each column the map colour of its top block, shaded by the
        // ground's slope; enclosures' fences, crops, walls and webs show up here
        BufferedImage blocks = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int idx = z * size + x;
                int g = ground[idx];
                double dx = x + 1 < size ? ground[idx + 1] - g : g - ground[idx - 1];
                double dz = z + 1 < size ? ground[idx + size] - g : g - ground[idx - size];
                double shade = Math.max(0.5, Math.min(1.2, 0.9 - 0.12 * (dx + dz)));
                int c = seen[idx];
                blocks.setRGB(x, z, rgb(((c >> 16) & 255) * shade, ((c >> 8) & 255) * shade, (c & 255) * shade));
            }
        }
        ImageIO.write(blocks, "png", out.resolve("blocks.png").toFile());
        Files.writeString(out.resolve("enclosures.txt"), enclosures(level, map, x0, z0, size));
        double[] s = Arrays.copyOf(slopes, n);
        Arrays.sort(s);
        StringBuilder stats = new StringBuilder();
        stats.append("square ").append(size).append(" at ").append(cx).append(",").append(cz).append("\n");
        stats.append(String.format("water %.1f%%%n", 100.0 * water / (size * size)));
        stats.append(String.format("slope (blocks per block) median %.2f p90 %.2f p99 %.2f max %.1f%n",
                s[n / 2], s[n * 9 / 10], s[n * 99 / 100], s[n - 1]));
        stats.append(String.format("overhangs %d columns (%.3f%%), first: %s%n", overhangs,
                100.0 * overhangs / (size * size), spots));
        counts.forEach((k, c) -> stats.append(String.format("variant %s %.1f%% colour %06X%n", k,
                100.0 * c / (size * size), k.equals("plain") ? 0x808080 : colours.getOrDefault(k, 0))));
        stats.append(String.format("columns with webs %.2f%%%n", 100.0 * webColumns / (size * size)));
        grounds.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(12).forEach(g ->
                stats.append(String.format("ground %s %.1f%%%n", g.getKey(), 100.0 * g.getValue() / (size * size))));
        stats.append(String.format("took %d s%n", (System.nanoTime() - start) / 1_000_000_000L));
        Files.writeString(out.resolve("stats.txt"), stats.toString());
        LotrPort.LOG.info("[preview]\n{}", stats);
    }

    /**
     * Each enclosure inside the square drawn as its top blocks, a character a block: F fence, G gate, P post (log), H
     * hedge (leaves), C corn, f farmland, p path, T tree log, L leaves, w water, . grass or dirt, ? anything else.
     */
    private static String enclosures(ServerLevel level, MiddleEarthMap map, int x0, int z0, int size) {
        StringBuilder sb = new StringBuilder();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int cx = Math.floorDiv(x0, 128); cx <= Math.floorDiv(x0 + size - 1, 128); cx++) {
            for (int cz = Math.floorDiv(z0, 128); cz <= Math.floorDiv(z0 + size - 1, 128); cz++) {
                var e = map.enclosureInCellOf(cx * 128, cz * 128);
                if (e == null || e.minX() < x0 || e.minZ() < z0 || e.maxX() >= x0 + size || e.maxZ() >= z0 + size
                        || !seen.add(e.minX() + "," + e.minZ())) {
                    continue;
                }
                sb.append(e.kind().name()).append(" at ").append(e.minX()).append(',').append(e.minZ()).append(' ')
                        .append(e.sizeX()).append('x').append(e.sizeZ()).append(" level ").append(e.level())
                        .append('\n');
                BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
                for (int z = e.minZ() - 1; z <= e.maxZ() + 1; z++) {
                    for (int x = e.minX() - 1; x <= e.maxX() + 1; x++) {
                        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                        BlockState b = level.getBlockState(m.set(x, y, z));
                        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
                        char c = b.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock ? 'G'
                                : b.getBlock() instanceof net.minecraft.world.level.block.FenceBlock ? 'F'
                                : id.equals("corn_stalks") ? 'C' : id.equals("farmland") ? 'f'
                                : id.equals("dirt_path") ? 'p' : !b.getFluidState().isEmpty() ? 'w'
                                : b.is(BlockTags.LEAVES) ? (e.onFence(x, z) ? 'H' : 'L')
                                : b.is(BlockTags.LOGS) ? (e.onFence(x, z) ? 'P' : 'T')
                                : id.contains("grass") || id.contains("dirt") || b.canBeReplaced() ? '.' : '?';
                        sb.append(c);
                    }
                    sb.append('\n');
                }
                sb.append('\n');
            }
        }
        // lairs (spider nests): their core and a ring round it, W web, S egg sac, c cocoon, L leaves, T log
        java.util.Set<Long> lairs = new java.util.HashSet<>();
        for (int x = x0; x < x0 + size; x += 64) {
            for (int z = z0; z < z0 + size; z += 64) {
                for (var l : map.lairsInCellsOf(x, z)) {
                    int r = l.kind().core() + 3;
                    if (l.x() - r < x0 || l.z() - r < z0 || l.x() + r >= x0 + size || l.z() + r >= z0 + size
                            || !lairs.add(l.id())) {
                        continue;
                    }
                    sb.append(l.kind().name()).append(" at ").append(l.x()).append(',').append(l.z()).append('\n');
                    BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
                    for (int zz = l.z() - r; zz <= l.z() + r; zz++) {
                        for (int xx = l.x() - r; xx <= l.x() + r; xx++) {
                            // the most telling block in the lowest 8 above the ground: sac, cocoon, web
                            int g = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, xx, zz);
                            char c = '.';
                            for (int dy = -1; dy < 8; dy++) {
                                BlockState b = level.getBlockState(m.set(xx, g + dy, zz));
                                char here = b.is(com.porcupinestudios.lotrport.lair.EggSacBlock.BLOCK.get()) ? 'S'
                                        : b.is(net.minecraft.world.level.block.Blocks.MUSHROOM_STEM) ? 'c'
                                        : b.is(net.minecraft.world.level.block.Blocks.COBWEB) ? 'W'
                                        : b.is(BlockTags.LOGS) ? 'T' : b.is(BlockTags.LEAVES) ? 'L' : '.';
                                if ("ScWTL.".indexOf(here) < "ScWTL.".indexOf(c)) {
                                    c = here;
                                }
                            }
                            sb.append(c);
                        }
                        sb.append('\n');
                    }
                    sb.append('\n');
                }
            }
        }
        return sb.toString();
    }

    /**
     * Dev ({@code -Dlotr_port.landmarks=true}): logs "[landmark] name x z" for places worth a look in this world's seed
     * (the nearest plots of each kind and a hedged field, Eriador's old fields and tors, the spider nest nearest the
     * Forest Gate, a spot of Enchanted Mirkwood away from nests, the Enchanted River), for screenshot scripts.
     */
    static void landmarks() {
        MiddleEarthMap map = MiddleEarthMap.get();
        java.util.Map<String, int[]> out = new java.util.LinkedHashMap<>();
        for (int r = 0; r <= 30; r++) {
            for (int i = -r; i <= r; i++) {
                for (int k = -r; k <= r; k++) {
                    if (Math.max(Math.abs(i), Math.abs(k)) != r) {
                        continue;
                    }
                    var e = map.enclosureInCellOf(i * 128, k * 128);
                    if (e != null) {
                        int[] at = { (e.minX() + e.maxX()) / 2, (e.minZ() + e.maxZ()) / 2, e.minX(), e.minZ(),
                                e.maxX(), e.maxZ() };
                        out.putIfAbsent(e.kind().name(), at);
                        if (e.kind().name().equals("corn_field") && e.roll(0) < 0.35) {
                            out.putIfAbsent("hedged_corn_field", at);
                        }
                    }
                }
            }
        }
        BlockPos eriador = map.blockOfPixel(880, 640);
        for (int d = 0; d < 20000 && (!out.containsKey("old_fields") || !out.containsKey("tors")); d += 64) {
            for (int a = 0; a < 16; a++) {
                int x = eriador.getX() + (int) (Math.cos(a * Math.PI / 8) * d);
                int z = eriador.getZ() + (int) (Math.sin(a * Math.PI / 8) * d);
                String v = map.variantAt(x, z);
                if (v != null && (v.equals("old_fields") || v.equals("tors"))
                        && map.variantAt(x + 96, z) != null && v.equals(map.variantAt(x + 96, z))
                        && v.equals(map.variantAt(x - 96, z)) && v.equals(map.variantAt(x, z + 96))) {
                    out.putIfAbsent(v, new int[] { x, z });
                }
            }
        }
        BlockPos gate = map.blockOfPixel(1310, 655);
        com.porcupinestudios.lotrport.world.map.Lairs.Lair best = null;
        for (int dx = -6000; dx <= 6000; dx += 256) {
            for (int dz = -6000; dz <= 6000; dz += 256) {
                for (var l : map.lairsInCellsOf(gate.getX() + dx, gate.getZ() + dz)) {
                    if (best == null || l.distance(gate.getX(), gate.getZ()) < best.distance(gate.getX(), gate.getZ())) {
                        best = l;
                    }
                }
            }
        }
        if (best != null) {
            out.put("spider_nest", new int[] { best.x(), best.z(), best.kind().core(), best.kind().radius() });
            int[] sac = best.sacs().get(0);
            out.put("egg_sac", sac);
        }
        int enchanted = -1;
        int river = -1;
        for (int i = 0; i < map.biomes().size(); i++) {
            enchanted = map.biomes().get(i).id().equals("lotr_port:mirkwood_enchanted") ? i : enchanted;
            river = map.biomes().get(i).id().equals("lotr_port:enchanted_river") ? i : river;
        }
        for (int d = 0; d < 6000 && !out.containsKey("enchanted_forest"); d += 32) {
            for (int a = 0; a < 16; a++) {
                int x = gate.getX() + 400 + (int) (Math.cos(a * Math.PI / 8) * d);
                int z = gate.getZ() + (int) (Math.sin(a * Math.PI / 8) * d);
                if (map.biomeIndexAt(x, z) == enchanted && map.biomeIndexAt(x + 200, z) == enchanted
                        && map.biomeIndexAt(x - 200, z) == enchanted) {
                    out.put("enchanted_forest", new int[] { x, z });
                    break;
                }
            }
        }
        BlockPos crossing = map.blockOfPixel(1395.5, 652.5);
        for (int d = 0; d < 3000 && !out.containsKey("enchanted_river"); d += 4) {
            for (int a = 0; a < 32; a++) {
                int x = crossing.getX() + (int) (Math.cos(a * Math.PI / 16) * d);
                int z = crossing.getZ() + (int) (Math.sin(a * Math.PI / 16) * d);
                if (map.biomeIndexAt(x, z) == river && map.heightAt(x, z) < 60) {
                    out.put("enchanted_river", new int[] { x, z });
                    break;
                }
            }
        }
        // LOTR's layer-placed biomes and the coast (2026-11-30): the nearest sea cliff, beach, oasis and clearing
        // to a few spots, each with the map's view of it
        int[][] coastsFrom = { { -24064, 1152 }, { 53120, 81024 }, { 46592, 122112 }, { -12544, 188928 } };
        for (int[] from : coastsFrom) {
            for (int d = 0; d < 12000 && !out.containsKey("sea_cliff"); d += 24) {
                for (int a = 0; a < 24; a++) {
                    int x = from[0] + (int) (Math.cos(a * Math.PI / 12) * d);
                    int z = from[1] + (int) (Math.sin(a * Math.PI / 12) * d);
                    double h = map.heightAt(x, z);
                    if (map.seaCliffAt(x, z) > 0.9 && h > map.seaLevel() + 10 && map.heightAt(x + 24, z) < map.seaLevel()
                            && map.heightAt(x + 80, z) < map.seaLevel() - 4 && map.heightAt(x + 200, z) < map.seaLevel() - 8) {
                        out.put("sea_cliff", new int[] { x, z, (int) h });
                        break;
                    }
                }
            }
        }
        for (int d = 0; d < 6000 && !out.containsKey("beach"); d += 16) {
            for (int a = 0; a < 24; a++) {
                int x = 53120 + (int) (Math.cos(a * Math.PI / 12) * d);
                int z = 81024 + (int) (Math.sin(a * Math.PI / 12) * d);
                if (map.biomes().get(map.biomeIndexAt(x, z)).id().startsWith("lotr_port:beach")) {
                    out.put("beach", new int[] { x, z });
                    break;
                }
            }
        }
        int[][] patchFrom = { { 91648, 138624 }, { 92544, 311552 } };
        for (var kind : map.patchKinds()) {
            for (int[] from : patchFrom) {
                for (int dx = -20000; dx <= 20000 && !out.containsKey(kind.name()); dx += kind.cell()) {
                    for (int dz = -20000; dz <= 20000; dz += kind.cell()) {
                        var p = map.patchInCellOf(kind, from[0] + dx, from[1] + dz);
                        if (p != null) {
                            out.put(kind.name(), new int[] { p.x(), p.z(), kind.radius() });
                            break;
                        }
                    }
                }
            }
        }
        // walls (Rivendell, the gorges) and a canyon river, near the places they belong to
        java.util.Map<String, int[]> wallFrom = java.util.Map.of(
                "bruinen_gorge", new int[] { 46528, -1088 }, "anduin_gorge", new int[] { 68800, 48960 });
        wallFrom.forEach((kind, from) -> {
            for (int d = 0; d < 6000 && !out.containsKey(kind); d += 16) {
                for (int a = 0; a < 48; a++) {
                    int x = from[0] + (int) (Math.cos(a * Math.PI / 24) * d);
                    int z = from[1] + (int) (Math.sin(a * Math.PI / 24) * d);
                    if (kind.equals(map.wallNear(x, z, 3))) {
                        out.put(kind, new int[] { x, z, (int) map.heightAt(x, z) });
                        break;
                    }
                }
            }
        });
        int[][] canyonFrom = { { 52000, -8000 }, { 66000, 46000 }, { 30000, -12000 } };
        for (int[] from : canyonFrom) {
            for (int d = 0; d < 20000 && !out.containsKey("canyon"); d += 32) {
                for (int a = 0; a < 32; a++) {
                    int x = from[0] + (int) (Math.cos(a * Math.PI / 16) * d);
                    int z = from[1] + (int) (Math.sin(a * Math.PI / 16) * d);
                    var st = map.steepAt(x, z);
                    if (st != null && st.kind().equals("canyon") && st.strength() > 0.8 && map.heightAt(x, z) < 62) {
                        out.put("canyon", new int[] { x, z });
                        break;
                    }
                }
            }
        }
        // the designed places: their sites, path heads and falls (docs/plans/rivendell.md)
        for (var l : map.landmarks().all()) {
            for (var site : l.sites()) {
                BlockPos a = com.porcupinestudios.lotrport.world.structure.LandmarkSite.anchor(l, site);
                out.put(l.name() + "_" + site.name(), new int[] { a.getX(), a.getZ(),
                        (int) map.heightAt(a.getX(), a.getZ()) });
            }
            int n = 0;
            for (var f : l.falls((x, z) -> (int) Math.floor(map.mapHeightAt(x, z)))) {
                double[] lip = f.lip();
                out.put(l.name() + "_fall_" + (n++) + "_" + f.kind().name().toLowerCase(java.util.Locale.ROOT),
                        new int[] { (int) lip[0], (int) lip[1], f.width() });
            }
            int p = 0;
            for (var path : l.paths()) {
                var leg = path.legs().get(0);
                double[] top = l.at(leg.fromS(), path.side(), l.rimU(leg.fromS(), path.side()));
                out.put(l.name() + "_path_" + (p++), new int[] { (int) top[0], (int) top[1], (int) leg.fromY() });
            }
        }
        out.forEach((k, v) -> LotrPort.LOG.info("[landmark] {} {}", k,
                java.util.Arrays.stream(v).mapToObj(Integer::toString).collect(java.util.stream.Collectors.joining(" "))));
    }

    private static int rgb(double r, double g, double b) {
        return (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, v));
    }
}
