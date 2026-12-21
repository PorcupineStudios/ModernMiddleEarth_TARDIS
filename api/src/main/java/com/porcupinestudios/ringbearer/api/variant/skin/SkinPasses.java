package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The skin pass types a recipe may use, by name. Built-in names are plain ({@code "bevel"}); a mod adding its own
 * should use {@code "modid:name"}. Register during mod construction, before resources load.
 */
public final class SkinPasses {
    private static final Map<String, MapCodec<? extends SkinPass>> TYPES = new ConcurrentHashMap<>();

    static {
        register(TintPass.TYPE, TintPass.CODEC);
        register(WearPass.TYPE, WearPass.CODEC);
        register(PlatesPass.TYPE, PlatesPass.CODEC);
        register(TubesPass.TYPE, TubesPass.CODEC);
        register(BevelPass.TYPE, BevelPass.CODEC);
        register(RivetsPass.TYPE, RivetsPass.CODEC);
        register(FacePass.TYPE, FacePass.CODEC);
        register(FacetsPass.TYPE, FacetsPass.CODEC);
    }

    private SkinPasses() {}

    public static void register(String type, MapCodec<? extends SkinPass> codec) {
        if (TYPES.putIfAbsent(type, codec) != null) {
            throw new IllegalStateException("skin pass type " + type + " registered twice");
        }
    }

    static MapCodec<? extends SkinPass> codec(String type) {
        MapCodec<? extends SkinPass> codec = TYPES.get(type);
        if (codec == null) {
            return MapCodec.unit(() -> {
                throw new IllegalArgumentException("unknown skin pass type " + type);
            });
        }
        return codec;
    }

    static DataResult<String> known(String type) {
        return TYPES.containsKey(type) ? DataResult.success(type)
                : DataResult.error(() -> "unknown skin pass type " + type + ", known: " + TYPES.keySet());
    }
}
