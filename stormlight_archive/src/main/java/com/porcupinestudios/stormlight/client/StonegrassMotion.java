package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.block.RetractingPlantBlock;
import com.porcupinestudios.stormlight.block.StonegrassBlock;
import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Stonegrass, and the plants that pull in (fingermoss, frillbloom, knobweed, ribbonfrond: any block with {@code RetractingPlantBlock.DRAWN}), reacting
 * to movement near them, on the client only. Living things near the camera (the nearest
 * {@value #MAX_ENTITIES}) stamp the tufts round their feet each tick; a stamped tuft drops to its pulled-in model at
 * once, stays down 2-4 s after the last stamp, then rises through seven easing steps of {@value #STEP_MS} ms each
 * (pull 2-8, then 0 at rest), so the uncurl reads as smooth without a custom renderer. The change
 * is made in the client's own copy of the world (never sent), so the tufts stay ordinary chunk models that shader
 * packs and other renderers draw like any plant; the cost is the vanilla rebuild of the sections that change.
 */
final class StonegrassMotion {
    static final int MAX_ENTITIES = 256;
    static final double RANGE = 48;
    /** How far round an entity's box the tufts pull in (blocks). */
    static final double REACH = 0.6;
    static final long STEP_MS = 120;
    /** The last rising step before the tuft is back at rest (0). */
    static final int LAST_STEP = 8;
    /** Client-only updates: redraw, but no neighbour updates, no shape updates, nothing sent. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Tuft position -> when it was last stamped (ms). */
    private static final Long2LongOpenHashMap TOUCHED = new Long2LongOpenHashMap();
    /** Retracting plant position -> when it was last touched (ms). */
    private static final Long2LongOpenHashMap DRAWN_AT = new Long2LongOpenHashMap();

    private StonegrassMotion() {
    }

    static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            TOUCHED.clear();
            DRAWN_AT.clear();
        }
    }

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || !SAClient.STONEGRASS_MOTION.get()) {
            return;
        }
        long now = Util.getMillis();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        List<Entity> near = new ArrayList<>();
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof LivingEntity && !e.isSpectator() && e.distanceToSqr(cam) < RANGE * RANGE) {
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
                        BlockState s = level.getBlockState(p);
                        if (s.is(SAContent.STONEGRASS.get())) {
                            TOUCHED.put(p.asLong(), now);
                            set(level, p, s, 1);
                        } else if (s.hasProperty(RetractingPlantBlock.DRAWN)) {
                            DRAWN_AT.put(p.asLong(), now);
                            draw(level, p, s, true);
                        }
                    }
                }
            }
        }
        LongArrayList done = new LongArrayList();
        for (var e : TOUCHED.long2LongEntrySet()) {
            long pos = e.getLongKey();
            long t = now - e.getLongValue() - holdMs(pos);
            int step = t < 0 ? 1 : 2 + (int) (t / STEP_MS);
            int pull = step > LAST_STEP ? 0 : step;
            p.set(pos);
            BlockState s = level.getBlockState(p);
            if (!s.is(SAContent.STONEGRASS.get())) {
                done.add(pos);                     // broken, or its chunk left
                continue;
            }
            set(level, p, s, pull);
            if (pull == 0) {
                done.add(pos);
            }
        }
        done.forEach(TOUCHED::remove);
        done.clear();
        for (var e : DRAWN_AT.long2LongEntrySet()) {          // pulled-in plants open again 1.5-3 s after the last touch
            long pos = e.getLongKey();
            p.set(pos);
            BlockState s = level.getBlockState(p);
            if (!(s.hasProperty(RetractingPlantBlock.DRAWN))) {
                done.add(pos);
            } else if (now - e.getLongValue() > holdMs(pos) * 3 / 4) {
                draw(level, p, s, false);
                done.add(pos);
            }
        }
        done.forEach(DRAWN_AT::remove);
    }

    private static void draw(ClientLevel level, BlockPos pos, BlockState state, boolean drawn) {
        if (state.getValue(RetractingPlantBlock.DRAWN) != drawn) {
            level.setBlock(pos, state.setValue(RetractingPlantBlock.DRAWN, drawn), FLAGS);
        }
    }

    private static void set(ClientLevel level, BlockPos pos, BlockState state, int pull) {
        if (state.getValue(StonegrassBlock.PULL) != pull) {
            level.setBlock(pos, state.setValue(StonegrassBlock.PULL, pull), FLAGS);
        }
    }

    /** How long a tuft stays down after its last stamp: 2-4 s, fixed per tuft. */
    private static long holdMs(long pos) {
        return 2000 + Math.floorMod(HashCommon.mix(pos), 2000L);
    }
}
