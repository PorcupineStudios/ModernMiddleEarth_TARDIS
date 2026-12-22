package com.porcupinestudios.stormlight.shadesmar;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * The bead sea's numbers ({@code data/stormlight_archive/stormlight/beads.json}, a reload listener; each is explained
 * there). A player's own movement is worked out on their client, so the file's text is sent to every client.
 */
public record BeadSettings(double sinkSpeed, double diveSpeed, double struggleLift, double wallClimb, double drag,
        double groundDrag, double current, double currentBlocks, double currentSeconds, int airSubmerged, int airWading,
        float damage, int arrivalGraceTicks, int flowTicks, double fogDistance, double grabChanceDun, int grabCooldown,
        int shapeCooldown, int firmStepTicks, int sphereFirmness, double sphereCostFactor, double depthCost,
        double renewCostPerBlock, double breathCostPerSecond, int shoreClimb) {
    private static volatile JsonObject source = new JsonObject();
    private static volatile BeadSettings settings = of(source);

    static BeadSettings of(JsonObject o) {
        return new BeadSettings(GsonHelper.getAsDouble(o, "sink_speed", 0.06),
                GsonHelper.getAsDouble(o, "dive_speed", 0.12),
                GsonHelper.getAsDouble(o, "struggle_lift", 0.05),
                GsonHelper.getAsDouble(o, "wall_climb", 0.14),
                GsonHelper.getAsDouble(o, "drag", 0.8),
                GsonHelper.getAsDouble(o, "ground_drag", 0.1),
                GsonHelper.getAsDouble(o, "current", 0.004),
                Math.max(1, GsonHelper.getAsDouble(o, "current_blocks", 96)),
                Math.max(1, GsonHelper.getAsDouble(o, "current_seconds", 120)),
                Math.max(0, GsonHelper.getAsInt(o, "air_submerged", 2)),
                Math.max(0, GsonHelper.getAsInt(o, "air_wading", 1)),
                Math.max(0, GsonHelper.getAsFloat(o, "damage", 2)),
                Math.max(0, GsonHelper.getAsInt(o, "arrival_grace_ticks", 100)),
                Math.max(1, GsonHelper.getAsInt(o, "flow_ticks", 5)),
                Math.max(0.5, GsonHelper.getAsDouble(o, "fog_distance", 3)),
                GsonHelper.getAsDouble(o, "grab_chance_dun", 0.35),
                Math.max(0, GsonHelper.getAsInt(o, "grab_cooldown", 10)),
                Math.max(0, GsonHelper.getAsInt(o, "shape_cooldown", 30)),
                Math.max(1, GsonHelper.getAsInt(o, "firm_step_ticks", 200)),
                Math.max(0, GsonHelper.getAsInt(o, "sphere_firmness", 3)),
                Math.max(0, GsonHelper.getAsDouble(o, "sphere_cost_factor", 1.5)),
                Math.max(0, GsonHelper.getAsDouble(o, "depth_cost", 0.1)),
                Math.max(0, GsonHelper.getAsDouble(o, "renew_cost_per_block", 0.008)),
                Math.max(0, GsonHelper.getAsDouble(o, "breath_cost_per_second", 0.01)),
                Math.clamp(GsonHelper.getAsInt(o, "shore_climb", 4), 0, 16));
    }

    public static BeadSettings get() {
        return settings;
    }

    private static void set(JsonObject o) {
        source = o;
        settings = of(o);
    }

    static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(
                new SimpleJsonResourceReloadListener(new Gson(), "stormlight") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
                JsonElement f = files.get(StormlightArchive.id("beads"));
                set(f != null && f.isJsonObject() ? f.getAsJsonObject() : new JsonObject());
            }
        }));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> {
            Sync payload = new Sync(source.toString());
            e.getRelevantPlayers().forEach(p -> send(p, payload));
        });
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(Sync.TYPE, Sync.CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> set(JsonParser.parseString(p.json()).getAsJsonObject()))));
    }

    private static void send(ServerPlayer p, Sync payload) {
        if (p.connection != null && p.connection.hasChannel(payload)) { // test players have no channel
            PacketDistributor.sendToPlayer(p, payload);
        }
    }

    /** The settings file as JSON text. */
    public record Sync(String json) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(StormlightArchive.id("bead_settings"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC =
                StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Sync::json, Sync::new);

        @Override
        public Type<Sync> type() {
            return TYPE;
        }
    }
}
