package com.porcupinestudios.stormlight.client;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.block.FirmBeadsBlock;
import com.porcupinestudios.stormlight.block.FirmBeadsBlockEntity;
import com.porcupinestudios.stormlight.block.FirmBeadsBlockEntity.Part;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.jetbrains.annotations.Nullable;

/**
 * Firm beads: every face is {@value #SIDE} by {@value #SIDE} beads, each in the colour the object whose soul was shaped
 * has there ({@link SoulPicture}), so a door raised from the sea is a great door made of glass beads. On its last
 * step the shape goes dark and beads drop out of it. Part of the chunk's own mesh, so it costs nothing to draw.
 */
final class FirmBeadsModel implements IDynamicBakedModel {
    static final int SIDE = 8;
    /** Kinds of bead across the texture (tools/beads.py {@code firm}); the last is a gap. */
    private static final int KINDS = 4;

    private final TextureAtlasSprite beads;

    private FirmBeadsModel(TextureAtlasSprite beads) {
        this.beads = beads;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
            ModelData data, @Nullable RenderType type) {
        if (side == null) {
            return List.of();
        }
        Part part = data.get(FirmBeadsBlockEntity.PART);
        boolean failing = state != null && state.getValue(FirmBeadsBlock.FIRMNESS) == 0;
        SoulPicture picture = part == null ? null : SoulPicture.of(part.object());
        List<BakedQuad> quads = new ArrayList<>(SIDE * SIDE);
        for (int j = 0; j < SIDE; j++) {
            for (int i = 0; i < SIDE; i++) {
                float[][] corners = corners(side, i, j);
                int seed = hash(part, side, i, j);
                int colour = part == null ? 0x7FA6D8 : colour(part, picture, side, corners);
                float light = 1.05f + (seed >>> 4 & 15) / 15f * 0.35f;
                int kind = (seed & 7) % (KINDS - 1);
                if (failing) {
                    light *= 0.55f;
                    kind = (seed >>> 9 & 3) == 0 ? KINDS - 1 : kind;
                }
                quads.add(quad(side, corners, kind, colour, light));
            }
        }
        return quads;
    }

    private static int hash(@Nullable Part part, Direction side, int i, int j) {
        int h = i * 73428767 ^ j * 91227153 ^ side.ordinal() * 19349663;
        if (part != null) {
            h ^= part.across() * 83492791 ^ part.along() * 29986577 ^ part.up() * 49979687;
        }
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        return h ^ h >>> 15;
    }

    /** The four corners of a bead's tile on a face, anticlockwise seen from outside, starting at its texture's top left. */
    private static float[][] corners(Direction side, int i, int j) {
        float a = i / (float) SIDE;
        float b = (i + 1) / (float) SIDE;
        float c = 1 - j / (float) SIDE;
        float d = 1 - (j + 1) / (float) SIDE;
        return new float[][] {at(side, a, c), at(side, a, d), at(side, b, d), at(side, b, c)};
    }

    /** A point on a face: {@code u} to the right and {@code v} up as seen from outside (up faces: v to the north). */
    private static float[] at(Direction side, float u, float v) {
        return switch (side) {
            case UP -> new float[] {u, 1, 1 - v};
            case DOWN -> new float[] {u, 0, v};
            case NORTH -> new float[] {1 - u, v, 0};
            case SOUTH -> new float[] {u, v, 1};
            case WEST -> new float[] {0, v, u};
            case EAST -> new float[] {1, v, 1 - u};
        };
    }

    /** The object's colour at a bead: a flat shape shows the object lying on the sea, a standing one shows it upright. */
    private static int colour(Part part, SoulPicture picture, Direction side, float[][] corners) {
        float x = (corners[0][0] + corners[2][0]) / 2 - 0.5f;
        float y = (corners[0][1] + corners[2][1]) / 2;
        float z = (corners[0][2] + corners[2][2]) / 2 - 0.5f;
        Direction right = part.facing().getClockWise();
        float across = part.across() + 0.5f + x * right.getStepX() + z * right.getStepZ();
        float along = part.along() + 0.5f + x * part.facing().getStepX() + z * part.facing().getStepZ();
        float up = part.up() + y;
        if (part.height() == 1) {
            return picture.at(across, along, part.width(), part.length());
        }
        return side.getAxis() == Direction.Axis.Y ? picture.at(across, along, part.width(), part.length())
                : side.getAxis() == right.getAxis() ? picture.at(along, up, part.length(), part.height())
                        : picture.at(across, up, part.width(), part.height());
    }

    private BakedQuad quad(Direction side, float[][] corners, int kind, int rgb, float light) {
        int r = Math.min(255, (int) ((rgb >> 16 & 255) * light));
        int g = Math.min(255, (int) ((rgb >> 8 & 255) * light));
        int b = Math.min(255, (int) ((rgb & 255) * light));
        float left = kind / (float) KINDS;
        float inset = 0.002f;
        float[] us = {left + inset, left + inset, left + 1f / KINDS - inset, left + 1f / KINDS - inset};
        float[] vs = {inset, 1f / KINDS - inset, 1f / KINDS - inset, inset};
        QuadBakingVertexConsumer out = new QuadBakingVertexConsumer();
        out.setSprite(beads);
        out.setDirection(side);
        out.setShade(true);
        out.setHasAmbientOcclusion(true);
        for (int k = 0; k < 4; k++) {
            out.addVertex(corners[k][0], corners[k][1], corners[k][2]).setColor(r, g, b, 255)
                    .setUv(beads.getU(us[k]), beads.getV(vs[k])).setUv2(0, 0)
                    .setNormal(side.getStepX(), side.getStepY(), side.getStepZ());
        }
        return out.bakeQuad();
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true;
    }

    @Override
    public boolean isGui3d() {
        return true;
    }

    @Override
    public boolean usesBlockLight() {
        return true;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return beads;
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }

    /** The model loader {@code stormlight_archive:firm_beads}. */
    static final class Loader implements IGeometryLoader<Geometry> {
        @Override
        public Geometry read(JsonObject json, JsonDeserializationContext context) {
            return new Geometry();
        }
    }

    static final class Geometry implements IUnbakedGeometry<Geometry> {
        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
                Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
            return new FirmBeadsModel(sprites.apply(context.getMaterial("all")));
        }
    }
}
