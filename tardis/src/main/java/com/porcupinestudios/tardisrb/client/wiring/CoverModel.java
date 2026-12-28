package com.porcupinestudios.tardisrb.client.wiring;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.wiring.CoverBlock;
import com.porcupinestudios.tardisrb.wiring.CoverBlockEntity;
import com.porcupinestudios.tardisrb.wiring.Wiring;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Plates ({@link CoverBlock}) drawn with the look of the blocks they copy: that block's own faces, cut down to the depth of
 * the plate. While a wiring tool is in hand they are not drawn at all.
 */
@EventBusSubscriber(modid = TardisRB.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CoverModel extends BakedModelWrapper<BakedModel> {
    private static volatile boolean hidden;

    private CoverModel(BakedModel base) {
        super(base);
    }

    @SubscribeEvent
    public static void models(ModelEvent.ModifyBakingResult event) {
        event.getModels().replaceAll((where, model) -> where.id().equals(TardisRB.id("wire_cover"))
                && !where.variant().equals(ModelResourceLocation.INVENTORY_VARIANT) ? new CoverModel(model) : model);
    }

    /** Grass and leaves keep the colour of the place. */
    @SubscribeEvent
    public static void colors(RegisterColorHandlersEvent.Block event) {
        BlockColors all = event.getBlockColors();
        event.register((state, level, pos, layer) -> {
            BlockState look = level != null && pos != null && level.getBlockEntity(pos) instanceof CoverBlockEntity be
                    ? be.looks().values().stream().findFirst().orElse(null) : null;
            return look == null ? -1 : all.getColor(look, level, pos, layer);
        }, Wiring.COVER.get());
    }

    /** Takes the plates out of sight, or puts them back. */
    static void see(boolean through) {
        if (hidden != through) {
            hidden = through;
            CoverBlockEntity.SHOWN.stream().mapToLong(SectionPos::asLong).distinct().forEach(s -> Minecraft.getInstance()
                    .levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s)));
        }
    }

    private static BakedModel of(BlockState s) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data,
            RenderType layer) {
        Map<Direction, BlockState> looks = data.get(CoverBlockEntity.LOOKS);
        if (looks == null || state == null || side != null || hidden) {
            return List.of();
        }
        List<BakedQuad> out = new ArrayList<>();
        looks.forEach((on, look) -> {
            BakedModel m = of(look);
            if (state.getValue(CoverBlock.on(on)) && (layer == null
                    || m.getRenderTypes(look, random, ModelData.EMPTY).contains(layer))) {
                for (Direction d : Direction.values()) {
                    if (d != on) {
                        m.getQuads(look, d, random, ModelData.EMPTY, layer)
                                .forEach(q -> out.add(cut(q, on, CoverBlock.depth(state) / 16F)));
                    }
                }
            }
        });
        return out;
    }

    /** A face of a full block pushed back toward {@code on} until it is only {@code depth} from it, its picture cut too. */
    private static BakedQuad cut(BakedQuad q, Direction on, float depth) {
        int[] v = q.getVertices().clone();
        int size = v.length / 4;
        int axis = on.getAxis().ordinal();
        boolean low = on.getAxisDirection() == Direction.AxisDirection.NEGATIVE;
        boolean front = q.getDirection() == on.getOpposite();
        float[] u = new float[4];
        float[] w = new float[4];
        for (int i = 0; i < 4; i++) {
            u[i] = Float.intBitsToFloat(v[i * size + 4]);
            w[i] = Float.intBitsToFloat(v[i * size + 5]);
        }
        for (int i = 0; i < 4; i++) {
            float at = Float.intBitsToFloat(v[i * size + axis]);
            float to = low ? Math.min(at, depth) : Math.max(at, 1 - depth);
            if (to == at) {
                continue;
            }
            v[i * size + axis] = Float.floatToRawIntBits(to);
            if (!front) {
                // slide the picture along the edge that got shorter
                for (int j : new int[] {(i + 1) % 4, (i + 3) % 4}) {
                    float other = Float.intBitsToFloat(q.getVertices()[j * size + axis]);
                    if (Math.abs(other - at) > 1e-4) {
                        float t = (to - at) / (other - at);
                        v[i * size + 4] = Float.floatToRawIntBits(Mth.lerp(t, u[i], u[j]));
                        v[i * size + 5] = Float.floatToRawIntBits(Mth.lerp(t, w[i], w[j]));
                    }
                }
            }
        }
        return new BakedQuad(v, q.getTintIndex(), q.getDirection(), q.getSprite(), q.isShade(), q.hasAmbientOcclusion());
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        Map<Direction, BlockState> looks = data.get(CoverBlockEntity.LOOKS);
        return looks == null ? ChunkRenderTypeSet.none() : ChunkRenderTypeSet.union(looks.values().stream()
                .map(s -> of(s).getRenderTypes(s, random, ModelData.EMPTY)).toList());
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        Map<Direction, BlockState> looks = data.get(CoverBlockEntity.LOOKS);
        return looks == null || looks.isEmpty() ? originalModel.getParticleIcon(data)
                : of(looks.values().iterator().next()).getParticleIcon(ModelData.EMPTY);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return data;
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }
}
