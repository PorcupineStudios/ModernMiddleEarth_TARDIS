package com.porcupinestudios.ringbearer.api.age;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.time.TimeLayer;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Says which age a moment is in ({@code /tardis time where} and anything else that lists the layers). Ages change
 * nothing by themselves when a traveller arrives: features that look different in another age read {@link Ages#of}
 * in their own layer.
 */
public final class AgeLayer implements TimeLayer {
    public static final AgeLayer INSTANCE = new AgeLayer();
    private static final ResourceLocation ID = RingBearerApi.id("age");

    private AgeLayer() {}

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public int order() {
        return ORDER_WORLD;
    }

    @Override
    public Optional<Component> describe(MinecraftServer server, long moment, @Nullable ServerPlayer player) {
        var dim = player == null ? Level.OVERWORLD : com.porcupinestudios.ringbearer.api.provider.Providers
                .pastOf(player).map(com.porcupinestudios.ringbearer.api.paradox.Past::source)
                .orElse(player.level().dimension());
        return Ages.at(server, dim, moment).map(a -> Component.translatableWithFallback("ringbearer_api.age.layer",
                "Age: %s", Ages.describe(server, a, moment)));
    }
}
