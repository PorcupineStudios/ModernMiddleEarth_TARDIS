package com.porcupinestudios.ringbearer.api.disguise;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * What a living thing looks like instead of itself: an entity type, the part of a creature's saved data that shapes
 * its look (a villager's trade, a sheep's colour, what it wears), the name it answers to, and for a player their
 * profile (skin). {@code style} is how the change is drawn (client {@code disguise/DisguiseStyles}).
 */
public record Disguise(ResourceLocation type, CompoundTag look, Optional<Component> name,
        Optional<ResolvableProfile> profile, ResourceLocation style) {
    /** The style that swaps the look at once. */
    public static final ResourceLocation PLAIN = RingBearerApi.id("plain");
    /** No disguise: the thing looks like itself. */
    public static final Disguise NONE = new Disguise(ResourceLocation.withDefaultNamespace("none"), new CompoundTag(),
            Optional.empty(), Optional.empty(), PLAIN);

    public static final Codec<Disguise> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("type").forGetter(Disguise::type),
            CompoundTag.CODEC.optionalFieldOf("look", new CompoundTag()).forGetter(Disguise::look),
            ComponentSerialization.FLAT_CODEC.optionalFieldOf("name").forGetter(Disguise::name),
            ResolvableProfile.CODEC.optionalFieldOf("profile").forGetter(Disguise::profile),
            ResourceLocation.CODEC.optionalFieldOf("style", PLAIN).forGetter(Disguise::style))
            .apply(i, Disguise::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, Disguise> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, Disguise::type,
            ByteBufCodecs.TRUSTED_COMPOUND_TAG, Disguise::look,
            ByteBufCodecs.optional(ComponentSerialization.STREAM_CODEC), Disguise::name,
            ByteBufCodecs.optional(ResolvableProfile.STREAM_CODEC), Disguise::profile,
            ResourceLocation.STREAM_CODEC, Disguise::style,
            Disguise::new);

    public boolean isNone() {
        return type.equals(NONE.type);
    }

    public Disguise withStyle(ResourceLocation newStyle) {
        return new Disguise(type, look, name, profile, newStyle);
    }

    public Disguise withName(Optional<Component> newName) {
        return new Disguise(type, look, newName, profile, style);
    }

    /** The same creature, whatever it is called and however the change is drawn. */
    public boolean sameLook(Disguise other) {
        return type.equals(other.type) && look.equals(other.look) && profile.equals(other.profile);
    }
}
