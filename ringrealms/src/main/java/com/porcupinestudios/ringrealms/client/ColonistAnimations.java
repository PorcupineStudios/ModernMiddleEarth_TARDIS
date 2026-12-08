package com.porcupinestudios.ringrealms.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.porcupinestudios.ringrealms.body.WorkAnimation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

/**
 * Colonists' work animations from resource packs: {@code assets/<ns>/colonist_animations/*.json}, Blockbench
 * animation files ({@link WorkAnimation}). Each animation is {@code <ns>:<short name>}; a file holding one animation
 * is also known by its own path. Jobs name theirs in {@code animation}.
 */
public final class ColonistAnimations extends SimpleJsonResourceReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile Map<ResourceLocation, WorkAnimation> loaded = Map.of();

    public ColonistAnimations() {
        super(new Gson(), "colonist_animations");
    }

    public static WorkAnimation get(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null ? null : loaded.get(key);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, WorkAnimation> out = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> f : files.entrySet()) {
            if (!f.getValue().isJsonObject()) {
                continue;
            }
            List<String> warnings = new ArrayList<>();
            Map<String, WorkAnimation> anims = WorkAnimation.parse(f.getValue().getAsJsonObject(), warnings);
            anims.forEach((name, a) -> out.put(ResourceLocation.fromNamespaceAndPath(f.getKey().getNamespace(),
                    name.replaceAll("[^a-z0-9_./-]", "_")), a));
            if (anims.size() == 1) {
                out.put(f.getKey(), anims.values().iterator().next());
            }
            warnings.forEach(w -> LOGGER.warn("colonist animation {}: {}", f.getKey(), w));
        }
        loaded = Map.copyOf(out);
        LOGGER.info("Loaded {} colonist animations", out.size());
    }
}
