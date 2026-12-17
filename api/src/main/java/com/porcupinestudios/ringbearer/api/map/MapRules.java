package com.porcupinestudios.ringbearer.api.map;

import com.porcupinestudios.ringbearer.api.ApiConfig;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * The server's rules for one player's ink map, sent when they join and whenever a map opens: the fog, whether they see
 * everything (operators, config {@code map.operatorsSeeAll}), how many death points to keep, and the gated layers they
 * may not see ({@link MapAccess}). The client never decides these itself.
 */
public record MapRules(MapFog fog, boolean seeAll, int deathPoints, List<ResourceLocation> hidden)
        implements CustomPacketPayload {
    public static final Type<MapRules> TYPE = new Type<>(RingBearerApi.id("map_rules"));
    public static final StreamCodec<ByteBuf, MapRules> CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(i -> MapFog.values()[i], MapFog::ordinal), MapRules::fog,
            ByteBufCodecs.BOOL, MapRules::seeAll,
            ByteBufCodecs.VAR_INT, MapRules::deathPoints,
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list(256)), MapRules::hidden,
            MapRules::new);

    /** Before the server has said anything (and in tests): semi fog, nothing hidden. */
    public static final MapRules DEFAULT = new MapRules(MapFog.SEMI, false, 5, List.of());

    public static MapRules of(ServerPlayer player) {
        boolean op = player.hasPermissions(2) && ApiConfig.MAP_OP_FULL.get();
        return new MapRules(ApiConfig.MAP_FOG.get(), op, ApiConfig.MAP_DEATH_POINTS.get(), MapAccess.hidden(player));
    }

    /** The fog this player actually gets. */
    public MapFog effectiveFog() {
        return seeAll ? MapFog.NONE : fog;
    }

    public boolean shows(ResourceLocation layer) {
        return !hidden.contains(layer);
    }

    @Override
    public Type<MapRules> type() {
        return TYPE;
    }
}
