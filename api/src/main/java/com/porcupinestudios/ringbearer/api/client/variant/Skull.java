package com.porcupinestudios.ringbearer.api.client.variant;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.variant.skin.AutoMasks;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.joml.Vector3f;

/**
 * What a variant's 3D parts are built round: the skull's box in the head's frame (pixels, y down, front to -z), and
 * what else sticks out of the head (horns, antlers, ears), so a part can find a clear place.
 */
public final class Skull {
    private final float[] box;
    /** Points a pixel apart through everything that isn't the skull: x, y, z after each other. */
    private final float[] bumps;
    private final String key;

    private Skull(float[] box, float[] bumps) {
        this.box = box;
        this.bumps = bumps;
        int[] half = new int[6];
        for (int i = 0; i < 6; i++) {
            half[i] = Math.round(box[i] * 2); // half-pixel steps: few sizes, each built once
        }
        this.key = Arrays.toString(half) + Integer.toHexString(Arrays.hashCode(bumps));
    }

    /** A head with nothing on it. {@code box} is {minX, minY, minZ, maxX, maxY, maxZ}. */
    public static Skull bare(float[] box) {
        return new Skull(box, new float[0]);
    }

    /** {minX, minY, minZ, maxX, maxY, maxZ}. */
    public float[] box() {
        return box;
    }

    /** Heads with the same key get the same parts. */
    String key() {
        return key;
    }

    /** How much of the head's horns, ears and such a box would run through: 0 is clear. */
    public int crowding(VariantParts.Box b) {
        int hits = 0;
        for (int i = 0; i < bumps.length; i += 3) {
            if (bumps[i] > b.x() && bumps[i] < b.x() + b.w() && bumps[i + 1] > b.y() && bumps[i + 1] < b.y() + b.h()
                    && bumps[i + 2] > b.z() && bumps[i + 2] < b.z() + b.d()) {
                hits++;
            }
        }
        return hits;
    }

    /** Collects a head's other boxes. */
    static final class Builder {
        private final float[] box;
        private final List<Vector3f> bumps = new ArrayList<>();

        Builder(float[] box) {
            this.box = box;
        }

        /** Adds a box, in pixels, in {@code pose}'s frame. A hat or hair layer, which wraps the skull, is left out. */
        Builder add(PoseStack.Pose pose, float x0, float y0, float z0, float x1, float y1, float z1) {
            List<Vector3f> points = new ArrayList<>();
            Vector3f min = new Vector3f(Float.MAX_VALUE);
            Vector3f max = new Vector3f(-Float.MAX_VALUE);
            int nx = (int) Math.ceil(x1 - x0) + 1;
            int ny = (int) Math.ceil(y1 - y0) + 1;
            int nz = (int) Math.ceil(z1 - z0) + 1;
            for (int i = 0; i <= nx; i++) {
                for (int j = 0; j <= ny; j++) {
                    for (int k = 0; k <= nz; k++) {
                        Vector3f p = pose.pose().transformPosition(new Vector3f(x0 + (x1 - x0) * i / nx,
                                y0 + (y1 - y0) * j / ny, z0 + (z1 - z0) * k / nz).div(16)).mul(16);
                        min.min(p);
                        max.max(p);
                        points.add(p);
                    }
                }
            }
            boolean wraps = min.x <= box[0] + 0.1f && min.y <= box[1] + 0.1f && min.z <= box[2] + 0.1f
                    && max.x >= box[3] - 0.1f && max.z >= box[5] - 0.1f && max.y > (box[1] + box[4]) / 2;
            if (!wraps) {
                bumps.addAll(points);
            }
            return this;
        }

        Skull build() {
            float[] out = new float[bumps.size() * 3];
            for (int i = 0; i < bumps.size(); i++) {
                out[i * 3] = bumps.get(i).x;
                out[i * 3 + 1] = bumps.get(i).y;
                out[i * 3 + 2] = bumps.get(i).z;
            }
            return new Skull(box, out);
        }
    }

    /** From a head's boxes, all in its own frame: the biggest is the skull unless {@code labelled} says otherwise. */
    public static Skull of(List<float[]> boxes, float[] labelled) {
        Builder b = new Builder(labelled != null ? labelled : biggest(boxes));
        PoseStack.Pose here = new PoseStack().last();
        boxes.stream().filter(c -> !Arrays.equals(c, b.box)).forEach(c -> b.add(here, c[0], c[1], c[2], c[3], c[4], c[5]));
        return b.build();
    }

    /** The skull among a head's boxes: the biggest that isn't a neck under another. */
    static float[] biggest(List<float[]> boxes) {
        return boxes.stream().filter(b -> boxes.stream().noneMatch(o -> o != b && volume(o) >= 0.3 * volume(b)
                && AutoMasks.isNeck(b[3] - b[0], b[1], b[4], o[4]))).max(Comparator.comparingDouble(Skull::volume)).orElseThrow();
    }

    static double volume(float[] b) {
        return (double) (b[3] - b[0]) * (b[4] - b[1]) * (b[5] - b[2]);
    }
}
