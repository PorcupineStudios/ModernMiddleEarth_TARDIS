package com.porcupinestudios.tardisrb.compat.cyberman.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.sapphic.zetaverse.cybus.mod.tardis.DoorModelDefinition;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisDoorBlockEntity;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisModelHitboxes;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.slf4j.Logger;

/**
 * Closes the doorway round The Cyberman Mod's interior door (Kayla 2026-12-15: the door "doesn't have empty space
 * around the sides"; then "the gap is still there, you put blocks behind the door").
 *
 * <p>Their door stands in one block, but its leaves are narrower and shorter than that block (the police box's leaves
 * at 0.6 scale are about 0.8 wide), so every wall it stands in showed a slot of open space beside and above them. No
 * block can fill part of the door's own block, so this draws the wall on into it: for each side (and the top) where
 * the doorway's neighbour is a solid block, a box of that block's texture from the block edge to the leaves, the full
 * depth of the doorway. The leaves are measured from their model closed ({@link TardisModelHitboxes}), so every
 * exterior (the chameleon circuit changes it) gets its own fit, and nothing is stored: walls change, the fit follows.
 *
 * <p>Client only, called after their renderer draws a door ({@code compat/cyberman/mixin/DoorRendererMixin}). If their
 * alpha changes the classes this reads, it logs once and stops; the door is then drawn as they draw it.
 */
public final class DoorSurround {
    private static final Logger LOG = LogUtils.getLogger();
    private static final double EPS = 1.0E-3;
    /** How far the pieces stand back from the wall's faces: clear of depth fighting, too thin to see as a step. */
    private static final double INSET = 1.0 / 64;
    /** The closed leaves in the door's block space, by model and heading (empty: nothing to fit). */
    private static final Map<Key, Optional<AABB>> LEAVES = new HashMap<>();
    private static boolean broken;
    /** Set while their renderer draws a door's leaves as the mask of its portal: nothing of ours belongs in that. */
    private static boolean masking;

    private record Key(DoorModelDefinition model, float heading, boolean onlyLeaves) {}

    private DoorSurround() {}

    public static void render(TardisDoorBlockEntity door, PoseStack pose, MultiBufferSource buffers, int light) {
        if (broken || masking) {
            return;
        }
        Level level = door.getLevel();
        // interior doors standing in a world (not their exterior screen's or flight's stand-ins)
        if (level == null || !door.interior() || level.getBlockEntity(door.getBlockPos()) != door) {
            return;
        }
        try {
            leaves(door).ifPresent(l -> draw(level, door.getBlockPos(), l, pose, buffers, light));
        } catch (RuntimeException | LinkageError e) {
            broken = true;
            LOG.warn("The Cyberman Mod's door changed; its doorway is no longer closed round it", e);
        }
    }

    /** Their renderer starts ({@code true}) or ends drawing a portal mask (DoorRendererMixin). */
    public static void masking(boolean on) {
        masking = on;
    }

    private static Optional<AABB> leaves(TardisDoorBlockEntity door) {
        DoorModelDefinition model = door.modelDefinition();
        // their renderer draws only the leaves when the interior door is the exterior's own model
        boolean onlyLeaves = door.definition().map(d -> d.exterior().model().equals(model.model())).orElse(false);
        return LEAVES.computeIfAbsent(new Key(model, door.headingDegrees(), onlyLeaves), k -> {
            List<AABB> boxes = k.onlyLeaves()
                    ? TardisModelHitboxes.doorBoxes(k.model(), k.heading(), 0)
                    : TardisModelHitboxes.boxes(k.model(), k.heading(), 0, false);
            return boxes.stream().reduce(AABB::minmax);
        });
    }

    private static void draw(Level level, BlockPos at, AABB l, PoseStack pose, MultiBufferSource buffers,
            int light) {
        boolean alongX = l.getXsize() >= l.getZsize();
        double from = Math.clamp(alongX ? l.minX : l.minZ, 0, 1);
        double to = Math.clamp(alongX ? l.maxX : l.maxZ, 0, 1);
        double top = Math.max(l.maxY, 0);
        int cells = Math.max(1, (int) Math.ceil(top - EPS));
        // only the doorway's own blocks (the door and what stands over it): never draw into a real block above it
        int open = 1;
        while (open < cells && !level.getBlockState(at.above(open)).isSolidRender(level, at.above(open))) {
            open++;
        }
        if (open < cells) {
            cells = open;
            top = Math.min(top, open);
        }
        Direction low = alongX ? Direction.WEST : Direction.NORTH;
        Direction high = low.getOpposite();
        // the room is on the side the leaves stand nearer to
        double depth = alongX ? (l.minZ + l.maxZ) / 2 : (l.minX + l.maxX) / 2;
        Direction room = alongX ? (depth < 0.5 ? Direction.NORTH : Direction.SOUTH)
                : (depth < 0.5 ? Direction.WEST : Direction.EAST);
        VertexConsumer out = buffers.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
        double under = Math.min(top, cells);
        // The wall's face round the doorway, drawn again a hair in front of itself and stretched so that its blocks
        // meet the leaves: the column each side from the block edge to the leaves, the row over the door down to
        // them. Every block keeps its own whole texture (borders and all), so the doorway reads as the wall built to
        // the door's size (Kayla 2026-12-15: "still not seamless with the blocks").
        Wall wall = new Wall(level, at, alongX, room, low, high, from, to, under, cells, pose.last(), out);
        boolean overTop = cells - under > EPS;
        for (int y = 0; y < cells; y++) {
            wall.face(at.above(y).relative(low), -1, 0, y, y + 1);
            wall.face(at.above(y).relative(high), 1, 2, y, y + 1);
        }
        if (overTop) {
            BlockPos over = at.above(cells);
            wall.face(over.relative(low), -1, 0, cells, cells + 1);
            wall.face(over, 0, 1, cells, cells + 1);
            wall.face(over.relative(high), 1, 2, cells, cells + 1);
        }
        // the doorway's sides in depth, seen past the leaves at a slant; their front is the face above. Set back a
        // little from the leaves and the wall's faces: their door frames have faces in those planes.
        double left = from - INSET;
        double right = to + INSET;
        double over = Math.min(top + INSET, cells);
        for (int y = 0; y < cells; y++) {
            double y1 = Math.min(y + 1, over);
            if (y1 - y > EPS) {
                if (left > EPS) {
                    piece(level, at.above(y).relative(low), low, room, alongX, 0, left, y, y1, out, pose, light);
                }
                if (1 - right > EPS) {
                    piece(level, at.above(y).relative(high), high, room, alongX, right, 1, y, y1, out, pose, light);
                }
            }
        }
        if (cells - over > EPS) {
            piece(level, at.above(cells), Direction.UP, room, alongX, 0, 1, over, cells, out, pose, light);
        }
    }

    /**
     * The wall round the doorway as the room sees it, stretched: along the wall, the block each side of the door
     * column spans to the leaves ({@code from}, {@code to}) and the door column itself to the leaves; up, the rows
     * beside the door to the leaves' top ({@code under}) and the row over it down to there.
     */
    private record Wall(Level level, BlockPos at, boolean alongX, Direction room, Direction low, Direction high,
            double from, double to, double under, int cells, PoseStack.Pose pose, VertexConsumer out) {
        /** How far in front of the wall's own faces: clear of depth fighting, far too thin to see. */
        private static final float LIFT = 1.0F / 256;

        private double along(double a) {
            if (a <= 0) {
                return -1 + (a + 1) * (from + 1);
            }
            if (a <= 1) {
                return from + a * (to - from);
            }
            return to + (a - 1) * (2 - to);
        }

        private double up(double y) {
            return y <= cells ? y * under / cells : under + (y - cells) * (cells + 1 - under);
        }

        /** The block at {@code p}'s face to the room, its square a0..a1 by y0..y1 of the wall drawn stretched. */
        void face(BlockPos p, double a0, double a1, double y0, double y1) {
            BlockState state = level.getBlockState(p);
            if (!state.isSolidRender(level, p) || level.getBlockState(p.relative(room)).isSolidRender(level,
                    p.relative(room))) {
                return; // not a wall face the room sees
            }
            float[] r = Faces.of(level, p, state).uv(room);
            int tint = Minecraft.getInstance().getBlockColors().getColor(state, level, p, 0);
            float shade = level.getShade(room, true);
            int c = Math.round(255 * shade);
            int rgb = tint == -1 ? c << 16 | c << 8 | c
                    : Math.round((tint >> 16 & 0xFF) * shade) << 16 | Math.round((tint >> 8 & 0xFF) * shade) << 8
                            | Math.round((tint & 0xFF) * shade);
            int argb = 0xFF000000 | rgb;
            int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, p.relative(room));
            float s0 = (float) along(a0);
            float s1 = (float) along(a1);
            float b = (float) up(y0);
            float t = (float) up(y1);
            float plane = room.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? -LIFT : 1 + LIFT;
            // the room sees u run from its left: +x for a north face, -x south, -z west... as blocks are drawn
            boolean flip = room == Direction.NORTH || room == Direction.EAST;
            float uL = flip ? r[1] : r[0];
            float uR = flip ? r[0] : r[1];
            // corners counter-clockwise as the room sees them: top-left, bottom-left, bottom-right, top-right
            float aL = flip ? s1 : s0;
            float aR = flip ? s0 : s1;
            vertex(aL, t, plane, uL, r[2], argb, light);
            vertex(aL, b, plane, uL, r[3], argb, light);
            vertex(aR, b, plane, uR, r[3], argb, light);
            vertex(aR, t, plane, uR, r[2], argb, light);
        }

        private void vertex(float a, float y, float plane, float u, float v, int argb, int light) {
            float x = alongX ? a : plane;
            float z = alongX ? plane : a;
            // lit facing up, which the world's entity lighting leaves at full brightness: the shade is in the colour,
            // as the world shades block faces
            out.addVertex(pose, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(pose, 0, 1, 0);
        }
    }

    /**
     * One box of the wall at {@code wall} reaching into the doorway, from {@code a0} to {@code a1} along the wall and
     * {@code y0} to {@code y1} up; drawn only where that wall is a solid block. The face against the wall is left out.
     */
    private static void piece(Level level, BlockPos wall, Direction against, Direction room, boolean alongX,
            double a0, double a1, double y0, double y1, VertexConsumer out, PoseStack pose, int light) {
        BlockState state = level.getBlockState(wall);
        if (!state.isSolidRender(level, wall)) {
            return;
        }
        Faces faces = Faces.of(level, wall, state);
        int tint = Minecraft.getInstance().getBlockColors().getColor(state, level, wall, 0);
        int argb = 0xFF000000 | (tint == -1 ? 0xFFFFFF : tint);
        float x0 = (float) (alongX ? a0 : INSET);
        float x1 = (float) (alongX ? a1 : 1 - INSET);
        float z0 = (float) (alongX ? INSET : a0);
        float z1 = (float) (alongX ? 1 - INSET : a1);
        Box box = new Box(x0, (float) y0, z0, x1, (float) y1, z1, faces, argb, light, pose.last(), out);
        for (Direction face : Direction.values()) {
            if (face != against && face != room) {
                box.face(face);
            }
        }
    }

    /**
     * Where in the block atlas each face of the wall block takes its texture from: the part its model's own quad on
     * that side uses (u0, u1, v0, v1). Not the particle sprite: a connected-texture block's (Create's brass) is the
     * whole sheet of tiles, and a face stretched over it speckled (Kayla 2026-12-15: "the dithering").
     */
    private record Faces(java.util.EnumMap<Direction, float[]> sides, float[] fallback) {
        static Faces of(Level level, BlockPos at, BlockState state) {
            net.minecraft.client.resources.model.BakedModel model =
                    Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
            ModelData data = model.getModelData(level, at, state, level.getModelData(at));
            net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(state.getSeed(at));
            java.util.EnumMap<Direction, float[]> sides = new java.util.EnumMap<>(Direction.class);
            for (Direction d : Direction.values()) {
                random.setSeed(state.getSeed(at));
                List<net.minecraft.client.renderer.block.model.BakedQuad> quads =
                        model.getQuads(state, d, random, data, null);
                if (!quads.isEmpty()) {
                    sides.put(d, rect(quads.get(0)));
                }
            }
            TextureAtlasSprite sprite = model.getParticleIcon(data);
            return new Faces(sides, new float[] {sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1()});
        }

        float[] uv(Direction d) {
            float[] side = sides.get(d);
            return side != null ? side : fallback;
        }

        /** The quad's corner UVs, as (u0, u1, v0, v1) with u0 at its west/north/top edge as a block face reads. */
        private static float[] rect(net.minecraft.client.renderer.block.model.BakedQuad quad) {
            int[] v = quad.getVertices();
            int stride = v.length / 4;
            float u0 = Float.POSITIVE_INFINITY;
            float u1 = Float.NEGATIVE_INFINITY;
            float v0 = Float.POSITIVE_INFINITY;
            float v1 = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < 4; i++) {
                float u = Float.intBitsToFloat(v[i * stride + 4]);
                float w = Float.intBitsToFloat(v[i * stride + 5]);
                u0 = Math.min(u0, u);
                u1 = Math.max(u1, u);
                v0 = Math.min(v0, w);
                v1 = Math.max(v1, w);
            }
            return new float[] {u0, u1, v0, v1};
        }
    }

    /** A box's faces, each textured with the part of the block's texture it would show in a full block. */
    private record Box(float x0, float y0, float z0, float x1, float y1, float z1, Faces faces, int argb,
            int light, PoseStack.Pose pose, VertexConsumer out) {
        void face(Direction d) {
            float b = (float) Math.floor(y0 + EPS); // the block row this box is in: its texture starts at its foot
            switch (d) {
                case DOWN -> quad(d, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, x0, x1, z1, z0);
                case UP -> quad(d, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, x0, x1, z0, z1);
                case NORTH -> quad(d, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, 1 - x1, 1 - x0, 1 - (y1 - b), 1 - (y0 - b));
                case SOUTH -> quad(d, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, x0, x1, 1 - (y1 - b), 1 - (y0 - b));
                case WEST -> quad(d, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, z0, z1, 1 - (y1 - b), 1 - (y0 - b));
                case EAST -> quad(d, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, 1 - z1, 1 - z0, 1 - (y1 - b), 1 - (y0 - b));
            }
        }

        /** Four corners counter-clockwise seen from outside: top-left, top-right, bottom-right, bottom-left. */
        private void quad(Direction d, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy,
                float cz, float ex, float ey, float ez, float u0, float u1, float v0, float v1) {
            vertex(d, ax, ay, az, u0, v0);
            vertex(d, ex, ey, ez, u0, v1);
            vertex(d, cx, cy, cz, u1, v1);
            vertex(d, bx, by, bz, u1, v0);
        }

        private void vertex(Direction d, float x, float y, float z, float u, float v) {
            float[] r = faces.uv(d);
            out.addVertex(pose, x, y, z).setColor(argb)
                    .setUv(lerp(r[0], r[1], u), lerp(r[2], r[3], v))
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(pose, d.getStepX(), d.getStepY(), d.getStepZ());
        }

        private static float lerp(float a, float b, float f) {
            return a + (b - a) * Math.clamp(f, 0, 1);
        }
    }
}
