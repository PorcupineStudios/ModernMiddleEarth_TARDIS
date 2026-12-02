package com.porcupinestudios.tardisrb.client.time;

import com.porcupinestudios.tardisrb.net.TimeNet;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The past's blocks the Chrono-Glasses show, drawn over the present's: the section compiler asks here first
 * ({@code time/mixin/client/RenderChunkRegionMixin}), so only what is drawn changes; collisions, clicks and light
 * stay the present's. Written on the client thread, read by the section compile threads: each section's map is
 * replaced whole, never changed in place.
 */
public final class PastOverlay {
    private static final ConcurrentHashMap<Long, Int2ObjectMap<BlockState>> SECTIONS = new ConcurrentHashMap<>();
    private static volatile boolean active;

    private PastOverlay() {}

    /** The past's block at a position, or null where the present shows. */
    @Nullable
    public static BlockState get(BlockPos pos) {
        if (!active) {
            return null;
        }
        Int2ObjectMap<BlockState> m = SECTIONS.get(SectionPos.asLong(pos));
        return m == null ? null : m.get((pos.getY() & 15) << 8 | (pos.getZ() & 15) << 4 | (pos.getX() & 15));
    }

    /** Whether a section holds any of the past (an empty present section must still be drawn then). */
    public static boolean has(long section) {
        return active && SECTIONS.containsKey(section);
    }

    public static int size() {
        return SECTIONS.size();
    }

    static void apply(TimeNet.Overlay p) {
        if (p.reset()) {
            clear();
        }
        for (TimeNet.Overlay.Section s : p.sections()) {
            Int2ObjectMap<BlockState> old = SECTIONS.get(s.key());
            Int2ObjectOpenHashMap<BlockState> m = s.replace() || old == null ? new Int2ObjectOpenHashMap<>()
                    : new Int2ObjectOpenHashMap<>(old);
            for (int i = 0; i < s.index().length; i++) {
                if (s.state()[i] < 0) {
                    m.remove(s.index()[i]);
                } else {
                    m.put(s.index()[i], Block.stateById(s.state()[i]));
                }
            }
            if (m.isEmpty()) {
                SECTIONS.remove(s.key());
            } else {
                SECTIONS.put(s.key(), Int2ObjectMaps.unmodifiable(m));
            }
            redraw(s.key());
        }
        active = !SECTIONS.isEmpty();
    }

    /** Drops the whole past (view ended, new world). */
    public static void clear() {
        Long[] keys = SECTIONS.keySet().toArray(new Long[0]);
        SECTIONS.clear();
        active = false;
        for (long k : keys) {
            redraw(k);
        }
    }

    private static void redraw(long section) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.levelRenderer != null && mc.level != null) {
            mc.levelRenderer.setSectionDirtyWithNeighbors(SectionPos.x(section), SectionPos.y(section),
                    SectionPos.z(section));
        }
    }
}
