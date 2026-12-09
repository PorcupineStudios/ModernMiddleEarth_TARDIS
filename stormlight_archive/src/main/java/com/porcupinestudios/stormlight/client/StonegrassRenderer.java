package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;

/**
 * Draws stonegrass so it can pull in near movement with no block-state changes, packets or chunk rebuilds (the plan's
 * phase 2 design). The client keeps an index of every tuft by chunk section and draws each section's resting tufts
 * from its own small vertex buffer, after vanilla's cutout blocks with the same shader. Living things near the camera
 * (the nearest {@value #MAX_ENTITIES}) stamp the tufts round their feet every tick; a stamped tuft snaps down in
 * {@value #SNAP_S} s, stays down 2-4 s after the last stamp, then eases back over {@value #RISE_S} s. Moving tufts are
 * drawn each frame from a shared buffer; only the section a tuft leaves or rejoins has its small buffer rebuilt.
 */
public final class StonegrassRenderer {
    static final int MAX_ENTITIES = 256;
    static final double SNAP_S = 0.15;
    static final double RISE_S = 1.0;
    /** How far round an entity's feet the tufts pull in (blocks past its box). */
    static final double REACH = 0.6;
    /** How low a pulled-in tuft sits, as a share of its height. */
    static final float DOWN = 0.18f;
    /** Rescans of sections, a few per tick round the camera, catch tufts placed or broken since a chunk loaded. */
    static final int RESCAN_PER_TICK = 24;
    static final int REBUILD_PER_FRAME = 12;

    private static final ResourceLocation SPRITE = ResourceLocation.fromNamespaceAndPath(StormlightArchive.MOD_ID,
            "block/stonegrass");

    /** One chunk section's tufts: local positions (x | z << 4 | y << 8) and the buffer of those at rest. */
    private static final class Section {
        final long key;
        final BlockPos origin;
        short[] tufts;
        VertexBuffer buffer;
        boolean dirty = true;
        boolean empty = true;

        Section(long key, short[] tufts) {
            this.key = key;
            this.origin = SectionPos.of(key).origin();
            this.tufts = tufts;
        }

        void close() {
            if (buffer != null) {
                buffer.close();
                buffer = null;
            }
        }
    }

    private static final Long2ObjectOpenHashMap<Section> SECTIONS = new Long2ObjectOpenHashMap<>();
    /** Block pos (as long) of a moving tuft -> when it was last stamped (ms). */
    private static final Long2LongOpenHashMap TOUCHED = new Long2LongOpenHashMap();
    private static final ArrayDeque<ChunkPos> TO_SCAN = new ArrayDeque<>();
    private static VertexBuffer moving;
    private static int rescanCursor;

    private StonegrassRenderer() {
    }

    // ------------------------------------------------------------------ the index

    static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel().isClientSide()) {
            TO_SCAN.add(event.getChunk().getPos());
        }
    }

    static void onChunkUnload(ChunkEvent.Unload event) {
        if (!event.getLevel().isClientSide()) {
            return;
        }
        ChunkPos cp = event.getChunk().getPos();
        RenderSystem.recordRenderCall(() -> dropChunk(cp));
    }

    static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            RenderSystem.recordRenderCall(StonegrassRenderer::clear);
        }
    }

    private static void clear() {
        SECTIONS.values().forEach(Section::close);
        SECTIONS.clear();
        TOUCHED.clear();
        TO_SCAN.clear();
    }

    private static void dropChunk(ChunkPos cp) {
        SECTIONS.long2ObjectEntrySet().removeIf(e -> {
            SectionPos sp = SectionPos.of(e.getLongKey());
            if (sp.x() == cp.x && sp.z() == cp.z) {
                e.getValue().close();
                return true;
            }
            return false;
        });
    }

    /** Reads one chunk's tufts into the index (sections with none drop out). */
    private static void scan(ClientLevel level, ChunkAccess chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        ChunkPos cp = chunk.getPos();
        for (int i = 0; i < sections.length; i++) {
            scanSection(level, SectionPos.of(cp, chunk.getSectionYFromSectionIndex(i)), sections[i]);
        }
    }

    private static void scanSection(ClientLevel level, SectionPos sp, LevelChunkSection section) {
        long key = sp.asLong();
        short[] found = null;
        if (section != null && !section.hasOnlyAir() && section.maybeHas(StonegrassRenderer::isTuft)) {
            ShortArrayList list = new ShortArrayList();
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (isTuft(section.getBlockState(x, y, z))) {
                            list.add((short) (x | z << 4 | y << 8));
                        }
                    }
                }
            }
            found = list.isEmpty() ? null : list.toShortArray();
        }
        Section old = SECTIONS.get(key);
        if (found == null) {
            if (old != null) {
                old.close();
                SECTIONS.remove(key);
            }
        } else if (old == null) {
            SECTIONS.put(key, new Section(key, found));
        } else if (!java.util.Arrays.equals(old.tufts, found)) {
            old.tufts = found;
            old.dirty = true;
        }
    }

    private static boolean isTuft(BlockState state) {
        return state.is(SAContent.STONEGRASS.get());
    }

    // ------------------------------------------------------------------ movement

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }
        for (int n = 0; n < 8 && !TO_SCAN.isEmpty(); n++) {
            ChunkPos cp = TO_SCAN.poll();
            if (level.hasChunk(cp.x, cp.z)) {
                scan(level, level.getChunk(cp.x, cp.z));
            }
        }
        rescanNear(level, mc.gameRenderer.getMainCamera().getBlockPosition());
        if (SECTIONS.isEmpty()) {
            return;
        }
        long now = Util.getMillis();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        List<Entity> near = new ArrayList<>();
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof LivingEntity && !e.isSpectator() && e.distanceToSqr(cam) < 64 * 64) {
                near.add(e);
            }
        }
        if (near.size() > MAX_ENTITIES) {
            near.sort((a, b) -> Double.compare(a.distanceToSqr(cam), b.distanceToSqr(cam)));
            near = near.subList(0, MAX_ENTITIES);
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (Entity e : near) {
            AABB box = e.getBoundingBox().inflate(REACH, 0, REACH);
            int y0 = Mth.floor(box.minY - 0.01), y1 = Mth.floor(box.minY + 0.6);
            for (int y = y0; y <= y1; y++) {
                for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
                    for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
                        p.set(x, y, z);
                        if (hasTuft(p)) {
                            long k = p.asLong();
                            if (TOUCHED.put(k, now) == TOUCHED.defaultReturnValue()) {
                                markDirty(k);       // it leaves its section's resting buffer
                            }
                        }
                    }
                }
            }
        }
        // risen tufts rejoin their section
        LongArrayList done = new LongArrayList();
        for (var e : TOUCHED.long2LongEntrySet()) {
            if (now - e.getLongValue() > holdMs(e.getLongKey()) + (SNAP_S + RISE_S) * 1000) {
                done.add(e.getLongKey());
            }
        }
        for (long k : done) {
            TOUCHED.remove(k);
            markDirty(k);
        }
    }

    /** Rescans a few sections round the camera each tick, so placed and broken tufts show within a second or two. */
    private static void rescanNear(ClientLevel level, BlockPos center) {
        int r = 2, size = 2 * r + 1, layers = 5;
        int total = size * size * layers;
        for (int n = 0; n < RESCAN_PER_TICK; n++) {
            int i = rescanCursor++ % total;
            int dx = i % size - r, dz = (i / size) % size - r, dy = i / (size * size) - layers / 2;
            int cx = SectionPos.blockToSectionCoord(center.getX()) + dx;
            int cz = SectionPos.blockToSectionCoord(center.getZ()) + dz;
            int cy = SectionPos.blockToSectionCoord(center.getY()) + dy;
            if (!level.hasChunk(cx, cz) || cy < level.getMinSection() || cy >= level.getMaxSection()) {
                continue;
            }
            ChunkAccess chunk = level.getChunk(cx, cz);
            scanSection(level, SectionPos.of(cx, cy, cz), chunk.getSection(chunk.getSectionIndexFromSectionY(cy)));
        }
    }

    private static boolean hasTuft(BlockPos p) {
        Section s = SECTIONS.get(SectionPos.asLong(p));
        if (s == null) {
            return false;
        }
        short local = (short) ((p.getX() & 15) | (p.getZ() & 15) << 4 | (p.getY() & 15) << 8);
        for (short t : s.tufts) {
            if (t == local) {
                return true;
            }
        }
        return false;
    }

    private static void markDirty(long blockPos) {
        Section s = SECTIONS.get(SectionPos.blockToSection(blockPos));
        if (s != null) {
            s.dirty = true;
        }
    }

    /** How long a tuft stays down after its last stamp: 2-4 s, fixed per tuft. */
    private static long holdMs(long pos) {
        return 2000 + Math.floorMod(it.unimi.dsi.fastutil.HashCommon.mix(pos), 2000L);
    }

    /** 0 standing, 1 fully pulled in. */
    private static float retraction(long pos, long now) {
        long t = now - TOUCHED.get(pos);
        double snap = SNAP_S * 1000, hold = holdMs(pos), rise = RISE_S * 1000;
        if (t < snap) {
            return (float) (t / snap);
        }
        if (t < snap + hold) {
            return 1;
        }
        double u = Math.min(1, (t - snap - hold) / rise);
        return (float) (1 - u * u * (3 - 2 * u));
    }

    // ------------------------------------------------------------------ drawing

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS || SECTIONS.isEmpty()
                || !com.porcupinestudios.stormlight.block.StonegrassBlock.drawnByRenderer) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        TextureAtlasSprite sprite = mc.getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS).getSprite(SPRITE);
        Vec3 cam = event.getCamera().getPosition();
        double maxDist = mc.options.getEffectiveRenderDistance() * 16.0;
        long now = Util.getMillis();

        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) {
            return;
        }
        // AFTER_CUTOUT_BLOCKS runs inside vanilla's cutout pass: its render state (blend, depth, the block atlas) is set
        Matrix4f modelView = event.getModelViewMatrix();
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, event.getProjectionMatrix(), mc.getWindow());
        shader.apply();
        var offset = shader.CHUNK_OFFSET;
        int rebuilt = 0;
        for (Section s : SECTIONS.values()) {
            BlockPos o = s.origin;
            AABB box = new AABB(o.getX(), o.getY(), o.getZ(), o.getX() + 16, o.getY() + 16, o.getZ() + 16);
            if (box.getCenter().distanceToSqr(cam) > (maxDist + 16) * (maxDist + 16) || !event.getFrustum().isVisible(box)) {
                continue;
            }
            if (s.dirty && rebuilt < REBUILD_PER_FRAME) {
                rebuild(level, s, sprite);
                rebuilt++;
            }
            if (s.buffer == null || s.empty) {
                continue;
            }
            if (offset != null) {
                offset.set((float) (o.getX() - cam.x), (float) (o.getY() - cam.y), (float) (o.getZ() - cam.z));
                offset.upload();
            }
            s.buffer.bind();
            s.buffer.draw();
        }
        // the moving tufts, rebuilt each frame round the camera
        if (!TOUCHED.isEmpty()) {
            try (ByteBufferBuilder bytes = new ByteBufferBuilder(TOUCHED.size() * 16 * DefaultVertexFormat.BLOCK.getVertexSize())) {
                BufferBuilder b = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                for (var e : TOUCHED.long2LongEntrySet()) {
                    p.set(e.getLongKey());
                    float down = retraction(e.getLongKey(), now);
                    tuft(b, level, p, sprite, (float) (p.getX() - cam.x), (float) (p.getY() - cam.y),
                            (float) (p.getZ() - cam.z), 1 - (1 - DOWN) * down);
                }
                MeshData mesh = b.build();
                if (mesh != null) {
                    if (moving == null) {
                        moving = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
                    }
                    if (offset != null) {
                        offset.set(0f, 0f, 0f);
                        offset.upload();
                    }
                    moving.bind();
                    moving.upload(mesh);
                    moving.draw();
                }
            }
        }
        if (offset != null) {
            offset.set(0f, 0f, 0f);
        }
        shader.clear();
        VertexBuffer.unbind();
    }

    /** Rebuilds a section's buffer from its resting tufts (moving ones are drawn apart). */
    private static void rebuild(ClientLevel level, Section s, TextureAtlasSprite sprite) {
        s.dirty = false;
        BlockPos o = s.origin;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        try (ByteBufferBuilder bytes = new ByteBufferBuilder(s.tufts.length * 16 * DefaultVertexFormat.BLOCK.getVertexSize())) {
            BufferBuilder b = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            for (short t : s.tufts) {
                int x = t & 15, z = t >> 4 & 15, y = t >> 8 & 15;
                p.set(o.getX() + x, o.getY() + y, o.getZ() + z);
                if (TOUCHED.containsKey(p.asLong()) || !isTuft(level.getBlockState(p))) {
                    continue;
                }
                tuft(b, level, p, sprite, x, y, z, 1);
            }
            MeshData mesh = b.build();
            s.empty = mesh == null;
            if (mesh != null) {
                if (s.buffer == null) {
                    s.buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                }
                s.buffer.bind();
                s.buffer.upload(mesh);
                VertexBuffer.unbind();
            }
        }
    }

    /** One tuft as vanilla's cross model draws it: two crossed planes, both faces, scaled in height by {@code h}. */
    private static void tuft(BufferBuilder b, ClientLevel level, BlockPos pos, TextureAtlasSprite sprite, float x, float y,
                             float z, float h) {
        BlockState state = level.getBlockState(pos);
        Vec3 off = state.getOffset(level, pos);
        x += (float) off.x;
        y += (float) off.y;
        z += (float) off.z;
        int colour = 0xFF000000 | BiomeColors.getAverageGrassColor(level, pos);
        int light = LevelRenderer.getLightColor(level, pos);
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v1 = sprite.getV1();
        float top = h;
        float vTop = sprite.getV(1 - h);              // keep the texture's base at the ground: the tip slides down
        float lo = 0.15f, hi = 0.85f;                // vanilla's cross runs corner to corner, inset like this
        quad(b, x + lo, z + lo, x + hi, z + hi, y, y + top, u0, u1, vTop, v1, colour, light);
        quad(b, x + hi, z + hi, x + lo, z + lo, y, y + top, u0, u1, vTop, v1, colour, light);
        quad(b, x + lo, z + hi, x + hi, z + lo, y, y + top, u0, u1, vTop, v1, colour, light);
        quad(b, x + hi, z + lo, x + lo, z + hi, y, y + top, u0, u1, vTop, v1, colour, light);
    }

    private static void quad(BufferBuilder b, float x0, float z0, float x1, float z1, float y0, float y1, float u0,
                             float u1, float vTop, float vBottom, int colour, int light) {
        b.addVertex(x0, y1, z0, colour, u0, vTop, 0, light, 0, 1, 0);
        b.addVertex(x0, y0, z0, colour, u0, vBottom, 0, light, 0, 1, 0);
        b.addVertex(x1, y0, z1, colour, u1, vBottom, 0, light, 0, 1, 0);
        b.addVertex(x1, y1, z1, colour, u1, vTop, 0, light, 0, 1, 0);
    }
}
