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
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;

/**
 * The entrance: a frame round The Cyberman Mod's interior door (Kayla 2026-12-15: the door "doesn't have empty space
 * around the sides"; 2026-12-16, when the wall was stretched to meet it: "it looks out of place, maybe make a custom
 * entrance model?").
 *
 * <p>Their door stands in one block, but its leaves are narrower and shorter than that block and change with the
 * exterior (the chameleon circuit), so every wall it stands in showed a slot of open space beside and above them, and
 * no block can fill part of the door's own block. So the frame is built round the leaves where they are: posts on
 * plinths each side, a head with a ledge over them, standing out of the wall, and the doorway's sides in depth behind
 * (the reveal). The leaves are measured from their model closed ({@link TardisModelHitboxes}); part sizes and textures
 * come from {@code assets/tardis_rb/entrance/default.json} ({@code tools/entrance.py}). Nothing is stored.
 *
 * <p>Client only, called after their renderer draws a door ({@code compat/cyberman/mixin/DoorRendererMixin}). If their
 * alpha changes the classes this reads, it logs once and stops; the door is then drawn as they draw it.
 */
public final class DoorSurround {
    private static final Logger LOG = LogUtils.getLogger();
    private static final double EPS = 1.0E-3;
    /** How far the reveal stands back from the leaves and the wall's face: their door frames have faces there. */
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
        Style style = Style.get();
        if (style == null) {
            return;
        }
        boolean alongX = l.getXsize() >= l.getZsize();
        double from = Math.clamp(alongX ? l.minX : l.minZ, 0, 1);
        double to = Math.clamp(alongX ? l.maxX : l.maxZ, 0, 1);
        double top = Math.max(l.maxY, 0);
        int cells = Math.max(1, (int) Math.ceil(top - EPS));
        // only the doorway's own blocks (the door and what stands over it) are open: the head sits on what is over them
        int open = 1;
        while (open < cells && !level.getBlockState(at.above(open)).isSolidRender(level, at.above(open))) {
            open++;
        }
        if (open < cells) {
            cells = open;
            top = Math.min(top, open);
        }
        // the room is on the side the leaves stand nearer to
        double depth = alongX ? (l.minZ + l.maxZ) / 2 : (l.minX + l.maxX) / 2;
        Direction room = alongX ? (depth < 0.5 ? Direction.NORTH : Direction.SOUTH)
                : (depth < 0.5 ? Direction.WEST : Direction.EAST);
        BlockPos front = at.relative(room);
        Frame frame = new Frame(level, alongX, room, buffers.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS)),
                pose.last(), net.minecraft.client.renderer.LevelRenderer.getLightColor(level, front));
        style.build(frame, from, to, top, cells);
    }

    /**
     * The entrance's look, from {@code assets/tardis_rb/entrance/default.json} (written by {@code tools/entrance.py}):
     * part sizes in pixels and the casing and reveal textures. Read once, on first use.
     */
    private record Style(TextureAtlasSprite casing, TextureAtlasSprite reveal, double jambWidth, double jambDepth,
            double overlap, double headHeight, double headDepth, double headOverhang, double corniceHeight,
            double corniceDepth, double corniceOverhang, double plinthHeight, double plinthDepth,
            double plinthOverhang) {
        private static final net.minecraft.resources.ResourceLocation FILE =
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("tardis_rb", "entrance/default.json");
        private static Style loaded;
        private static boolean tried;

        static Style get() {
            if (!tried) {
                tried = true;
                loaded = load();
            }
            return loaded;
        }

        private static Style load() {
            var res = Minecraft.getInstance().getResourceManager().getResource(FILE);
            if (res.isEmpty()) {
                LOG.warn("No entrance style at {}: The Cyberman Mod's doors get no frame", FILE);
                return null;
            }
            try (var reader = res.get().openAsReader()) {
                com.google.gson.JsonObject j = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
                return new Style(
                        atlas.apply(net.minecraft.resources.ResourceLocation.parse(j.get("casing").getAsString())),
                        atlas.apply(net.minecraft.resources.ResourceLocation.parse(j.get("reveal").getAsString())),
                        px(j, "jamb_width"), px(j, "jamb_depth"), px(j, "overlap"), px(j, "head_height"),
                        px(j, "head_depth"), px(j, "head_overhang"), px(j, "cornice_height"), px(j, "cornice_depth"),
                        px(j, "cornice_overhang"), px(j, "plinth_height"), px(j, "plinth_depth"),
                        px(j, "plinth_overhang"));
            } catch (java.io.IOException | RuntimeException e) {
                LOG.warn("Couldn't read the entrance style {}", FILE, e);
                return null;
            }
        }

        private static double px(com.google.gson.JsonObject j, String key) {
            return j.get(key).getAsDouble() / 16;
        }

        /**
         * The frame round leaves spanning {@code from}..{@code to} along the wall and up to {@code top}: a post each
         * side on a plinth, a head with a ledge across them, and the doorway's sides in depth behind (the reveal).
         * Coordinates: along the wall, up, and out of the wall into the room (0 = the wall's face).
         */
        void build(Frame f, double from, double to, double top, int cells) {
            double l0 = from + overlap - jambWidth;
            double r1 = to - overlap + jambWidth;
            f.box(casing, l0, from + overlap, 0, top, 0, jambDepth);
            f.box(casing, to - overlap, r1, 0, top, 0, jambDepth);
            f.box(casing, l0 - plinthOverhang, from + overlap + plinthOverhang, 0, plinthHeight, 0, plinthDepth);
            f.box(casing, to - overlap - plinthOverhang, r1 + plinthOverhang, 0, plinthHeight, 0, plinthDepth);
            double h1 = top + headHeight;
            f.box(casing, l0 - headOverhang, r1 + headOverhang, top, h1, 0, headDepth);
            f.box(casing, l0 - corniceOverhang, r1 + corniceOverhang, h1, h1 + corniceHeight, 0, corniceDepth);
            // behind the posts, the doorway's sides back through the wall to the leaves (only the face toward them)
            double back = -(1 - INSET);
            f.reveal(reveal, from - INSET, 0, top, back, true);
            f.reveal(reveal, to + INSET, 0, top, back, false);
            if (cells - top > EPS) {
                f.soffit(reveal, from, to, top + INSET, back);
            }
        }
    }

    /**
     * Draws boxes of the frame. Each face is cut at block lines and textured with the part of its texture it covers
     * there (16 pixels to a block, as blocks are), lit with the light in front of the doorway and shaded as the world
     * shades block faces, so the frame sits in the room like a block would.
     */
    private record Frame(Level level, boolean alongX, Direction room, VertexConsumer out, PoseStack.Pose pose,
            int light) {
        /** Out of the wall (0 = its face, + into the room) to the door block's own x or z. */
        private double outToBlock(double o) {
            return room.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? -o : 1 + o;
        }

        private double[] corner(double a, double o) {
            double x = alongX ? a : outToBlock(o);
            double z = alongX ? outToBlock(o) : a;
            return new double[] {x, z};
        }

        /** A box a0..a1 along the wall, y0..y1 up, o0..o1 out of the wall; its back (against the wall) is left out. */
        void box(TextureAtlasSprite tex, double a0, double a1, double y0, double y1, double o0, double o1) {
            double[] p = corner(a0, o0);
            double[] q = corner(a1, o1);
            double x0 = Math.min(p[0], q[0]);
            double x1 = Math.max(p[0], q[0]);
            double z0 = Math.min(p[1], q[1]);
            double z1 = Math.max(p[1], q[1]);
            for (Direction d : Direction.values()) {
                if (d == room.getOpposite() || (d == Direction.DOWN && y0 < EPS)) {
                    continue; // against the wall, on the floor
                }
                face(tex, d, x0, y0, z0, x1, y1, z1);
            }
        }

        /** The doorway's side at {@code a}, from the wall's face back to {@code back}, facing the leaves. */
        void reveal(TextureAtlasSprite tex, double a, double y0, double y1, double back, boolean leftSide) {
            double[] p = corner(a, back);
            double[] q = corner(a, 0);
            Direction faces = alongX ? (leftSide ? Direction.EAST : Direction.WEST)
                    : (leftSide ? Direction.SOUTH : Direction.NORTH);
            double z0 = Math.min(p[1], q[1]);
            double z1 = Math.max(p[1], q[1]);
            double x0 = Math.min(p[0], q[0]);
            double x1 = Math.max(p[0], q[0]);
            face(tex, faces, x0, y0, z0, x1, y1, z1);
        }

        /** The doorway's ceiling over the leaves, from the wall's face back to {@code back}, facing down. */
        void soffit(TextureAtlasSprite tex, double a0, double a1, double y, double back) {
            double[] p = corner(a0, back);
            double[] q = corner(a1, 0);
            face(tex, Direction.DOWN, Math.min(p[0], q[0]), y, Math.min(p[1], q[1]), Math.max(p[0], q[0]), y,
                    Math.max(p[1], q[1]));
        }

        /**
         * One face of the box x0..x1, y0..y1, z0..z1, cut at block lines so each piece takes the part of the texture a
         * block face would show there.
         */
        private void face(TextureAtlasSprite tex, Direction d, double x0, double y0, double z0, double x1, double y1,
                double z1) {
            Direction.Axis n = d.getAxis();
            double[] xs = n == Direction.Axis.X ? new double[] {x0, x1} : cuts(x0, x1);
            double[] ys = n == Direction.Axis.Y ? new double[] {y0, y1} : cuts(y0, y1);
            double[] zs = n == Direction.Axis.Z ? new double[] {z0, z1} : cuts(z0, z1);
            int shade = Math.round(255 * level.getShade(d, true));
            int argb = 0xFF000000 | shade << 16 | shade << 8 | shade;
            for (int i = 0; i + 1 < xs.length; i++) {
                double px0 = n == Direction.Axis.X ? x0 : xs[i];
                double px1 = n == Direction.Axis.X ? x1 : xs[i + 1];
                for (int j = 0; j + 1 < ys.length; j++) {
                    double py0 = n == Direction.Axis.Y ? y0 : ys[j];
                    double py1 = n == Direction.Axis.Y ? y1 : ys[j + 1];
                    for (int k = 0; k + 1 < zs.length; k++) {
                        double pz0 = n == Direction.Axis.Z ? z0 : zs[k];
                        double pz1 = n == Direction.Axis.Z ? z1 : zs[k + 1];
                        piece(tex, argb, d, (float) px0, (float) py0, (float) pz0, (float) px1, (float) py1,
                                (float) pz1);
                    }
                }
            }
        }

        /** v0..v1 cut at whole numbers. */
        private static double[] cuts(double v0, double v1) {
            java.util.List<Double> c = new java.util.ArrayList<>();
            c.add(v0);
            for (double b = Math.floor(v0 + EPS) + 1; b < v1 - EPS; b++) {
                c.add(b);
            }
            c.add(v1);
            return c.stream().mapToDouble(Double::doubleValue).toArray();
        }

        /** Where v lies in its block, 0..1, given the piece's other end (so a piece ending on a block line reads 1). */
        private static float frac(float v, float other) {
            float base = (float) Math.floor(Math.min(v, other) + EPS);
            return v - base;
        }

        private void piece(TextureAtlasSprite tex, int argb, Direction d, float x0, float y0, float z0, float x1,
                float y1, float z1) {
            float fx0 = frac(x0, x1);
            float fx1 = frac(x1, x0);
            float fy0 = frac(y0, y1);
            float fy1 = frac(y1, y0);
            float fz0 = frac(z0, z1);
            float fz1 = frac(z1, z0);
            switch (d) {
                case DOWN -> quad(tex, argb, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, fx0, fx1, 1 - fz1, 1 - fz0);
                case UP -> quad(tex, argb, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, fx0, fx1, fz0, fz1);
                case NORTH -> quad(tex, argb, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, 1 - fx1, 1 - fx0,
                        1 - fy1, 1 - fy0);
                case SOUTH -> quad(tex, argb, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, fx0, fx1, 1 - fy1,
                        1 - fy0);
                case WEST -> quad(tex, argb, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, fz0, fz1, 1 - fy1,
                        1 - fy0);
                case EAST -> quad(tex, argb, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, 1 - fz1, 1 - fz0,
                        1 - fy1, 1 - fy0);
            }
        }

        /** Corners top-left, top-right, bottom-right, bottom-left as seen from outside the face. */
        private void quad(TextureAtlasSprite tex, int argb, float ax, float ay, float az, float bx, float by, float bz,
                float cx, float cy, float cz, float ex, float ey, float ez, float u0, float u1, float v0, float v1) {
            vertex(tex, argb, ax, ay, az, u0, v0);
            vertex(tex, argb, ex, ey, ez, u0, v1);
            vertex(tex, argb, cx, cy, cz, u1, v1);
            vertex(tex, argb, bx, by, bz, u1, v0);
        }

        private void vertex(TextureAtlasSprite tex, int argb, float x, float y, float z, float u, float v) {
            // lit facing up, which the world's entity lighting leaves at full brightness: the shade is in the colour
            out.addVertex(pose, x, y, z).setColor(argb)
                    .setUv(tex.getU0() + (tex.getU1() - tex.getU0()) * Math.clamp(u, 0, 1),
                            tex.getV0() + (tex.getV1() - tex.getV0()) * Math.clamp(v, 0, 1))
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        }
    }
}
