package com.porcupinestudios.ringbearer.api.age;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.Event;

/**
 * The present of a timeline passed into another age (by time, by {@link Ages#begin} or {@link Ages#close}), posted on
 * the game bus once, within a second of it. {@code from} is empty the first time a timeline has an age, and {@code to}
 * is empty when an age ended with none after it. Features that change with the age (structures, peoples, the sky)
 * listen here; what a time traveller sees of an age is a time layer's job ({@code api/docs/time-layers.md}).
 */
public final class AgeChangeEvent extends Event {
    private final MinecraftServer server;
    private final ResourceLocation timeline;
    private final Optional<ResourceLocation> from;
    private final Optional<ResourceLocation> to;

    public AgeChangeEvent(MinecraftServer server, ResourceLocation timeline, Optional<ResourceLocation> from,
            Optional<ResourceLocation> to) {
        this.server = server;
        this.timeline = timeline;
        this.from = from;
        this.to = to;
    }

    public MinecraftServer server() {
        return server;
    }

    public ResourceLocation timeline() {
        return timeline;
    }

    public Optional<ResourceLocation> from() {
        return from;
    }

    public Optional<ResourceLocation> to() {
        return to;
    }
}
