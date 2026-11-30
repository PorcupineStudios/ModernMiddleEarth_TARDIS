package com.porcupinestudios.lotrport.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Sand and ash storms drawn as weather (docs/plans/shader-visuals.md, step 4): in the columns round the camera where
 * the biome has no rain (vanilla draws nothing there), sheets like vanilla's rain, in our textures
 * ({@code textures/environment/sand_sheet.png}, {@code ash_sheet.png}, made by {@code converter/vfx_sprites.py})
 * and the storm's colour, sand streaming along the wind, ash drifting down. Drawn from Middle-earth's
 * {@code renderSnowAndRain} ({@code client/MiddleEarthSky}), inside the level renderer's weather stage, so Iris hands
 * them to a shader pack's weather program, which lights and fogs them as it does rain. Vanilla's rain and snow still
 * draw in the other columns. Strength: the storm's ({@link Emitters#storm}) times its {@code sheet}; client config
 * {@code vfx.storms}.
 */
public final class StormSheets {
    private static final ResourceLocation SAND = LotrPort.id("textures/environment/sand_sheet.png");
    private static final ResourceLocation ASH = LotrPort.id("textures/environment/ash_sheet.png");

    private StormSheets() {}

    public static void render(ClientLevel level, int ticks, float partialTick, LightTexture light, double camX,
            double camY, double camZ) {
        VfxSpec.Storm storm = Emitters.stormKind();
        float k = Emitters.storm() * (storm == null ? 0 : storm.sheet());
        if (storm == null || k <= 0.01f || storm.kind().equals("snow") || !LotrClientConfig.VFX_STORMS.get()) {
            return;
        }
        boolean sand = storm.kind().equals("sand");
        int r = Minecraft.useFancyGraphics() ? 10 : 5;
        int cx = Mth.floor(camX);
        int cy = Mth.floor(camY);
        int cz = Mth.floor(camZ);
        float t = ticks + partialTick;
        float[] wind = Emitters.wind();
        float along = Math.signum(wind[0] + wind[1] + 1e-4f);
        float red = (storm.color() >> 16 & 255) / 255f;
        float green = (storm.color() >> 8 & 255) / 255f;
        float blue = (storm.color() & 255) / 255f;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        for (int z = cz - r; z <= cz + r; z++) {
            for (int x = cx - r; x <= cx + r; x++) {
                pos.set(x, camY, z);
                if (level.getBiome(pos).value().hasPrecipitation()) {
                    continue;
                }
                int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                int y0 = Math.max(cy - r, ground);
                int y1 = Math.max(cy + r, ground);
                if (y0 == y1) {
                    continue;
                }
                double ox = x + 0.5 - camX;
                double oz = z + 0.5 - camZ;
                double len = Math.sqrt(ox * ox + oz * oz);
                // a sheet facing the camera, as vanilla's rain
                double hx = len < 1e-3 ? 0.5 : -oz / len * 0.5;
                double hz = len < 1e-3 ? 0 : ox / len * 0.5;
                float d = (float) len / r;
                float a = ((1 - d * d) * 0.5f + 0.5f) * k;
                if (a <= 0.01f) {
                    continue;
                }
                int seed = x * x * 3121 + x * 45238971 + z * z * 418711 + z * 13761;
                float off = (seed & 255) / 256f;
                float u;
                float v;
                if (sand) {
                    // streaks race along the wind and sink a little
                    u = along * t * (0.06f + off * 0.03f) + off;
                    v = t * 0.004f + off * 3;
                } else {
                    // ash drifts down slowly, swaying
                    u = off + Mth.sin(t * 0.01f + off * 6) * 0.15f;
                    v = -t * (0.004f + off * 0.002f);
                }
                int lit = LevelRenderer.getLightColor(level, pos.set(x, Math.max(ground, cy), z));
                float x0 = (float) (x - camX - hx + 0.5);
                float x1 = (float) (x - camX + hx + 0.5);
                float z0 = (float) (z - camZ - hz + 0.5);
                float z1 = (float) (z - camZ + hz + 0.5);
                float top = (float) (y1 - camY);
                float bottom = (float) (y0 - camY);
                b.addVertex(x0, top, z0).setUv(u, y0 * 0.25f + v).setColor(red, green, blue, a).setLight(lit);
                b.addVertex(x1, top, z1).setUv(u + 1, y0 * 0.25f + v).setColor(red, green, blue, a).setLight(lit);
                b.addVertex(x1, bottom, z1).setUv(u + 1, y1 * 0.25f + v).setColor(red, green, blue, a).setLight(lit);
                b.addVertex(x0, bottom, z0).setUv(u, y1 * 0.25f + v).setColor(red, green, blue, a).setLight(lit);
            }
        }
        MeshData mesh = b.build();
        if (mesh == null) {
            return;
        }
        light.turnOnLightLayer();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(Minecraft.useShaderTransparency());
        RenderSystem.setShader(GameRenderer::getParticleShader);
        RenderSystem.setShaderTexture(0, sand ? SAND : ASH);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        light.turnOffLightLayer();
    }
}
