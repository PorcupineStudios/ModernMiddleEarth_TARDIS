package com.porcupinestudios.stormlight.client.surge;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.RenderType;

/** Lines drawn over everything (a subclass, to reach the game's render states). */
final class SurgeRenderTypes extends RenderType {
    static final RenderType THROUGH = create("stormlight_archive_sight", DefaultVertexFormat.POSITION_COLOR_NORMAL,
            VertexFormat.Mode.LINES, 1536, false, false, CompositeState.builder()
                    .setShaderState(RENDERTYPE_LINES_SHADER)
                    .setLineState(new LineStateShard(OptionalDouble.of(2.5)))
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .createCompositeState(false));

    private SurgeRenderTypes() {
        super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.LINES, 0, false, false, () -> { }, () -> { });
    }
}
