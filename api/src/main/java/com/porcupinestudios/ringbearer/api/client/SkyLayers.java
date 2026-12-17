package com.porcupinestudios.ringbearer.api.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;

/**
 * Things drawn in vanilla's sky pass, after its sun, moon and stars (for worlds that keep vanilla's sky, such as
 * Roshar's). Drawn there they are sky to everything that comes after: shader packs shade them with their sky program
 * (Iris's sky phase is still on) and Distant Horizons' far terrain, drawn after the sky, stands in front of them. The
 * matrix is the sky's (rotation only): draw on a dome about 100 blocks out, with no depth. Called from
 * {@code mixin/SkyLayersMixin}; not called when vanilla skips its sky (thick fog, under lava or powder snow).
 */
public final class SkyLayers {
    public interface Layer {
        void draw(ClientLevel level, Matrix4f sky, Matrix4f projection, float partialTick);
    }

    private static final List<Layer> LAYERS = new CopyOnWriteArrayList<>();

    private SkyLayers() {}

    public static void add(Layer layer) {
        LAYERS.add(layer);
    }

    public static void draw(ClientLevel level, Matrix4f sky, Matrix4f projection, float partialTick) {
        for (Layer l : LAYERS) {
            l.draw(level, sky, projection, partialTick);
        }
    }
}
