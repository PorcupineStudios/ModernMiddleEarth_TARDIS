package com.porcupinestudios.ringbearer.api.logic;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.data.MergedJsonLoader;
import java.util.List;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * The numbers behind breadboards, from {@code data/<ns>/ringbearer/logic/logic.json} (every mod's file merged): how
 * big each logic panel is, how many nodes each part counts as, which parts are left out, how many values each memory
 * holds, how many blocks one wire may run ({@code wire_reach}), how many sockets a part can grow to
 * ({@code sockets}), how many lines each bus and console holds ({@code lines}) and how many consoles join side by side
 * ({@code joined}). Clients get a copy when they join and after each {@code /reload}.
 */
public record LogicTuning(Map<ResourceLocation, Panel> panels, Map<ResourceLocation, Integer> costs,
        Map<ResourceLocation, Integer> memory, List<ResourceLocation> disabled, int wireReach, int sockets,
        Map<ResourceLocation, Integer> lines, int joined, Inside inside) implements CustomPacketPayload {
    /** The most lines anything can hold. */
    public static final int LINES = 64;

    /** A logic panel's limits: its sockets, the room for parts, and the board's size in holes. */
    public record Panel(int inputs, int outputs, int gates, int width, int height) {
        public static final Panel DEFAULT = new Panel(4, 2, 4, 40, 16);
        static final Codec<Panel> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 32).fieldOf("inputs").forGetter(Panel::inputs),
                Codec.intRange(1, 32).fieldOf("outputs").forGetter(Panel::outputs),
                Codec.intRange(1, 512).fieldOf("gates").forGetter(Panel::gates),
                Codec.intRange(16, 256).fieldOf("width").forGetter(Panel::width),
                Codec.intRange(8, 256).fieldOf("height").forGetter(Panel::height)).apply(i, Panel::new));
    }

    /** The board inside a custom node: how many sockets a player can give it on each side, and its size in holes. */
    public record Inside(int inputs, int outputs, int width, int height) {
        public static final Inside DEFAULT = new Inside(16, 16, 64, 40);
        static final Codec<Inside> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, Circuit.SOCKETS_MOST).fieldOf("inputs").forGetter(Inside::inputs),
                Codec.intRange(0, Circuit.SOCKETS_MOST).fieldOf("outputs").forGetter(Inside::outputs),
                Codec.intRange(16, 256).fieldOf("width").forGetter(Inside::width),
                Codec.intRange(8, 256).fieldOf("height").forGetter(Inside::height)).apply(i, Inside::new));
    }

    private static final LogicTuning NONE = new LogicTuning(Map.of(), Map.of(), Map.of(), List.of(), 96, 16,
            Map.of(), 4, Inside.DEFAULT);
    private static final Codec<LogicTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(ResourceLocation.CODEC, Panel.CODEC).optionalFieldOf("panels", Map.of())
                    .forGetter(LogicTuning::panels),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.intRange(0, 512)).optionalFieldOf("part_sizes", Map.of())
                    .forGetter(LogicTuning::costs),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.intRange(1, 1024)).optionalFieldOf("memory", Map.of())
                    .forGetter(LogicTuning::memory),
            ResourceLocation.CODEC.listOf().optionalFieldOf("disabled", List.of()).forGetter(LogicTuning::disabled),
            Codec.intRange(4, 512).optionalFieldOf("wire_reach", 96).forGetter(LogicTuning::wireReach),
            Codec.intRange(2, PartType.MOST).optionalFieldOf("sockets", 16).forGetter(LogicTuning::sockets),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.intRange(1, LINES)).optionalFieldOf("lines", Map.of())
                    .forGetter(LogicTuning::lines),
            Codec.intRange(1, 16).optionalFieldOf("joined", 4).forGetter(LogicTuning::joined),
            Inside.CODEC.optionalFieldOf("custom_nodes", Inside.DEFAULT).forGetter(LogicTuning::inside))
            .apply(i, LogicTuning::new));

    public static final Type<LogicTuning> TYPE = new Type<>(RingBearerApi.id("logic_tuning"));
    private static final StreamCodec<RegistryFriendlyByteBuf, LogicTuning> STREAM =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    private static volatile LogicTuning current = NONE;

    public static LogicTuning get() {
        return current;
    }

    public Panel panel(ResourceLocation id) {
        return panels.getOrDefault(id, Panel.DEFAULT);
    }

    /** How many of a panel's nodes a part counts as (1 unless the file says otherwise; 0 is free). */
    public int cost(ResourceLocation part) {
        return costs.getOrDefault(part, 1);
    }

    /** How many values a memory holds. */
    public int slots(ResourceLocation part) {
        return memory.getOrDefault(part, 1);
    }

    /** How many lines a bus or a console holds. */
    public int lines(ResourceLocation id) {
        return lines.getOrDefault(id, 8);
    }

    public boolean offered(ResourceLocation part) {
        return !disabled.contains(part);
    }

    static void read(JsonObject json) {
        CODEC.parse(JsonOps.INSTANCE, json).ifSuccess(t -> current = t)
                .ifError(e -> RingBearerApi.LOG.error("[ringbearer/logic] {}", e.message()));
    }

    @Override
    public Type<LogicTuning> type() {
        return TYPE;
    }

    public static void register(IEventBus modBus, IEventBus bus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(TYPE, STREAM,
                (t, ctx) -> ctx.enqueueWork(() -> current = t)));
        bus.addListener((AddReloadListenerEvent e) -> e.addListener(
                new MergedJsonLoader("ringbearer/logic", "logic", LogicTuning::read)));
        bus.addListener((OnDatapackSyncEvent e) -> e.getRelevantPlayers().forEach(p -> {
            if (p.connection != null && p.connection.hasChannel(TYPE)) { // test players have no channel
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, current);
            }
        }));
    }
}
