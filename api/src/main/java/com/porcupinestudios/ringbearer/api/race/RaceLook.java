package com.porcupinestudios.ringbearer.api.race;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> client: how one player is drawn.
 *
 * @param skin the race's skin (empty: their own)
 * @param model the body (empty: the vanilla player model)
 * @param crouch the crouching hitbox's factor (hitboxes are worked out on both sides)
 * @param ownSkin their own skin is converted to the body; {@code skin} is then the fallback
 * @param female a woman's body
 * @param maxHeight standing height cap in blocks (0: none)
 */
public record RaceLook(UUID player, Optional<ResourceLocation> skin, Optional<ResourceLocation> model, float crouch,
        boolean ownSkin, boolean female, float maxHeight) implements CustomPacketPayload {
    public static final Type<RaceLook> TYPE = new Type<>(RingBearerApi.id("race_look"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RaceLook> CODEC =
            StreamCodec.of(RaceLook::write, RaceLook::read);
    private static final StreamCodec<io.netty.buffer.ByteBuf, Optional<ResourceLocation>> OPTIONAL_ID =
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC);

    private static void write(RegistryFriendlyByteBuf buf, RaceLook s) {
        UUIDUtil.STREAM_CODEC.encode(buf, s.player());
        OPTIONAL_ID.encode(buf, s.skin());
        OPTIONAL_ID.encode(buf, s.model());
        buf.writeFloat(s.crouch());
        buf.writeBoolean(s.ownSkin());
        buf.writeBoolean(s.female());
        buf.writeFloat(s.maxHeight());
    }

    private static RaceLook read(RegistryFriendlyByteBuf buf) {
        return new RaceLook(UUIDUtil.STREAM_CODEC.decode(buf), OPTIONAL_ID.decode(buf), OPTIONAL_ID.decode(buf),
                buf.readFloat(), buf.readBoolean(), buf.readBoolean(), buf.readFloat());
    }

    /** This look with the body and skin of {@code real}, for a viewer who sees through a disguise. */
    RaceLook unmasked(RaceLook real) {
        return new RaceLook(player, real.skin(), real.model(), crouch, real.ownSkin(), real.female(), maxHeight);
    }

    @Override
    public Type<RaceLook> type() {
        return TYPE;
    }
}
