package com.porcupinestudios.ringbearer.api.client.race;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * The bodies races are drawn on ({@code Race.model}), registered by each mod while the client starts (in
 * {@code EntityRenderersEvent.RegisterLayerDefinitions}, beside the body's layer).
 */
public final class RaceBodies {
    /** Shows and hides a body's parts for one player, before each draw (one baked model is shared by all on it). */
    @FunctionalInterface
    public interface Fit {
        Fit NONE = (model, entity, female) -> { };

        void fit(HumanoidModel<?> model, LivingEntity entity, boolean female);
    }

    /**
     * One body.
     *
     * @param layer its baked parts
     * @param model builds the model from them
     * @param ownSkins players' own skins can be converted to it ({@link RaceSkins}, rules in
     *     {@code assets/<ns>/ringbearer/race_skin/<path>.json}); else only the race's skin is drawn
     * @param fit hides what armour would cut through, shows a woman's chest
     */
    public record Body(ModelLayerLocation layer, Function<ModelPart, HumanoidModel<AbstractClientPlayer>> model,
            boolean ownSkins, Fit fit) {}

    private static final Map<ResourceLocation, Body> BODIES = new LinkedHashMap<>();
    private static final List<Function<RenderLayerParent<AbstractClientPlayer, HumanoidModel<AbstractClientPlayer>>,
            RenderLayer<AbstractClientPlayer, HumanoidModel<AbstractClientPlayer>>>> LAYERS =
            new CopyOnWriteArrayList<>();

    private RaceBodies() {}

    public static synchronized void register(ResourceLocation id, Body body) {
        BODIES.put(id, body);
    }

    /** Adds a layer (a worn shield, a pack) to every race body, as {@code AddLayers} does for vanilla's players. */
    public static void addLayer(Function<RenderLayerParent<AbstractClientPlayer, HumanoidModel<AbstractClientPlayer>>,
            RenderLayer<AbstractClientPlayer, HumanoidModel<AbstractClientPlayer>>> layer) {
        LAYERS.add(layer);
    }

    static synchronized Optional<Body> get(ResourceLocation id) {
        return Optional.ofNullable(BODIES.get(id));
    }

    static synchronized Map<ResourceLocation, Body> all() {
        return Map.copyOf(BODIES);
    }

    static List<Function<RenderLayerParent<AbstractClientPlayer, HumanoidModel<AbstractClientPlayer>>,
            RenderLayer<AbstractClientPlayer, HumanoidModel<AbstractClientPlayer>>>> layers() {
        return LAYERS;
    }
}
