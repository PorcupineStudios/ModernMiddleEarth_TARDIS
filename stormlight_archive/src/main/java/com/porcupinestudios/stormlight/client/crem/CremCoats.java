package com.porcupinestudios.stormlight.client.crem;

import com.porcupinestudios.stormlight.weather.crem.Crem;
import com.porcupinestudios.stormlight.weather.crem.CremCoat;
import com.porcupinestudios.stormlight.weather.crem.CremNet;
import it.unimi.dsi.fastutil.ints.Int2ShortMap;
import it.unimi.dsi.fastutil.ints.Int2ShortOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * The soft crem this client knows, a map per chunk (never changed once put here, so the chunk meshers can read them off
 * the main thread). When a chunk's crem comes in, only the sections whose blocks changed are meshed again.
 */
public final class CremCoats {
    static final Int2ShortOpenHashMap NONE = new Int2ShortOpenHashMap();
    private static final Long2ObjectOpenHashMap<Int2ShortOpenHashMap> CHUNKS = new Long2ObjectOpenHashMap<>();

    private CremCoats() {}

    public static void init() {
        CremNet.clientHandler = CremCoats::receive;
        Crem.clientLevel = pos -> CremCoat.level(of(pos.getX() >> 4, pos.getZ() >> 4).get(CremCoat.key(pos)));
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel().isClientSide()) {
                CHUNKS.remove(e.getChunk().getPos().toLong());
            }
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel().isClientSide()) {
                CHUNKS.clear();
            }
        });
        NeoForge.EVENT_BUS.addListener(CremCoats::sectionGeometry);
    }

    static Int2ShortOpenHashMap of(int cx, int cz) {
        Int2ShortOpenHashMap m = CHUNKS.get(ChunkPos.asLong(cx, cz));
        return m == null ? NONE : m;
    }

    private static void receive(CremNet.Coat p) {
        Int2ShortOpenHashMap next = new Int2ShortOpenHashMap(p.blocks().length);
        CremCoat.unpack(p.blocks(), next);
        Int2ShortOpenHashMap was = of(p.cx(), p.cz());
        if (next.isEmpty()) {
            CHUNKS.remove(ChunkPos.asLong(p.cx(), p.cz()));
        } else {
            CHUNKS.put(ChunkPos.asLong(p.cx(), p.cz()), next);
        }
        LongOpenHashSet dirty = new LongOpenHashSet();
        differences(p, next, was, dirty);
        differences(p, was, next, dirty);
        var renderer = Minecraft.getInstance().levelRenderer;
        dirty.forEach(s -> renderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s)));
    }

    /** The sections holding a block that differs, or one beside it (coats join across blocks). */
    private static void differences(CremNet.Coat p, Int2ShortOpenHashMap a, Int2ShortOpenHashMap b, LongOpenHashSet out) {
        for (Int2ShortMap.Entry e : a.int2ShortEntrySet()) {
            int key = e.getIntKey();
            if (b.get(key) == e.getShortValue()) {
                continue;
            }
            int x = (p.cx() << 4) + (key & 15);
            int y = CremCoat.keyY(key);
            int z = (p.cz() << 4) + (key >> 4 & 15);
            out.add(SectionPos.asLong(x >> 4, y >> 4, z >> 4));
            for (Direction d : Direction.values()) {
                out.add(SectionPos.asLong(x + d.getStepX() >> 4, y + d.getStepY() >> 4, z + d.getStepZ() >> 4));
            }
        }
    }

    private static void sectionGeometry(AddSectionGeometryEvent event) {
        BlockPos origin = event.getSectionOrigin();
        if (event.getLevel() != Minecraft.getInstance().level) {
            return;
        }
        int cx = origin.getX() >> 4;
        int cz = origin.getZ() >> 4;
        Int2ShortOpenHashMap here = of(cx, cz);
        int section = origin.getY() >> 4;
        boolean any = false;
        for (var it = here.keySet().iterator(); it.hasNext() && !any;) {
            any = CremCoat.keyY(it.nextInt()) >> 4 == section;
        }
        if (any) {
            Int2ShortOpenHashMap[] round = {here, of(cx - 1, cz), of(cx + 1, cz), of(cx, cz - 1), of(cx, cz + 1)};
            event.addRenderer(new CremShell(origin, round)::render);
        }
    }
}
