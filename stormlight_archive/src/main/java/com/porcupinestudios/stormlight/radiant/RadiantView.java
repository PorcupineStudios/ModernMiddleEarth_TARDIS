package com.porcupinestudios.stormlight.radiant;

import java.util.List;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * What everyone near a player may know of their bond, worked out on the server from {@link RadiantData} and the order's
 * data ({@link Bond#refresh}) and synced to clients, so client code never needs the order files.
 *
 * @param order the order whose spren they are bonded to
 * @param spren that spren's kind
 * @param courting the kind of spren showing interest in them, before any bond
 * @param ideal the highest Ideal whose gifts work now (0 to 5): the sworn one less what lapses have dimmed
 * @param sworn the highest Ideal they have sworn
 * @param unlocks the names of the unlocks that work now
 * @param lender the order of the Radiant they are squire to, while that Radiant is near
 * @param lenderIdeal that Radiant's Ideal
 * @param lent the Surges a squire may use, weakly
 * @param plate whether Shardplate is on
 * @param plateIntegrity how whole it is, 0 to 1
 * @param broken the kinds of spren they have killed by betrayal
 * @param color their order's colour (RGB)
 */
public record RadiantView(Optional<ResourceLocation> order, Optional<ResourceLocation> spren,
        Optional<ResourceLocation> courting, int ideal, int sworn, float stormlight, float capacity,
        List<String> unlocks, Optional<ResourceLocation> lender, int lenderIdeal, List<String> lent, boolean plate,
        float plateIntegrity, List<ResourceLocation> broken, int color) {
    public static final RadiantView NONE = new RadiantView(Optional.empty(), Optional.empty(), Optional.empty(), 0, 0, 0,
            0, List.of(), Optional.empty(), 0, List.of(), false, 0, List.of(), 0xFFFFFF);

    private static final StreamCodec<io.netty.buffer.ByteBuf, Optional<ResourceLocation>> OPTIONAL_ID =
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC);
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> NAMES =
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<ResourceLocation>> IDS =
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list());

    public static final StreamCodec<RegistryFriendlyByteBuf, RadiantView> STREAM_CODEC = StreamCodec.of((buf, v) -> {
        OPTIONAL_ID.encode(buf, v.order);
        OPTIONAL_ID.encode(buf, v.spren);
        OPTIONAL_ID.encode(buf, v.courting);
        buf.writeVarInt(v.ideal);
        buf.writeVarInt(v.sworn);
        buf.writeFloat(v.stormlight);
        buf.writeFloat(v.capacity);
        NAMES.encode(buf, v.unlocks);
        OPTIONAL_ID.encode(buf, v.lender);
        buf.writeVarInt(v.lenderIdeal);
        NAMES.encode(buf, v.lent);
        buf.writeBoolean(v.plate);
        buf.writeFloat(v.plateIntegrity);
        IDS.encode(buf, v.broken);
        buf.writeInt(v.color);
    }, buf -> new RadiantView(OPTIONAL_ID.decode(buf), OPTIONAL_ID.decode(buf), OPTIONAL_ID.decode(buf),
            buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat(), NAMES.decode(buf),
            OPTIONAL_ID.decode(buf), buf.readVarInt(), NAMES.decode(buf), buf.readBoolean(), buf.readFloat(),
            IDS.decode(buf), buf.readInt()));
}
