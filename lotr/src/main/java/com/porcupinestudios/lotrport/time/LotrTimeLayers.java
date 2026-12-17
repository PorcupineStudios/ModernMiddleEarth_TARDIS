package com.porcupinestudios.lotrport.time;

import com.porcupinestudios.ringbearer.api.weather.WeatherRuns;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent;
import com.porcupinestudios.ringbearer.api.time.TimeLayer;
import com.porcupinestudios.ringbearer.api.time.TimeShift;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import org.jetbrains.annotations.Nullable;

/**
 * What a time traveller gets of Middle-earth, as layers of the shared API's time travel ({@code api/docs/
 * time-layers.md}): the weather of their moment and their alignment then. The date, the hour and the season come with
 * the API's own clock layer. The map's borders follow {@code TimeShiftEvent} themselves ({@code border/BorderHistory}).
 */
public final class LotrTimeLayers {
    private LotrTimeLayers() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterProvidersEvent e) -> {
            e.timeLayer(WeatherLayer.INSTANCE);
            e.timeLayer(AlignmentLayer.INSTANCE);
        });
    }

    /** The weather of the moment: rebuilt off the server thread from the run in force then ({@code WeatherRuns}). */
    public static final class WeatherLayer implements TimeLayer {
        public static final WeatherLayer INSTANCE = new WeatherLayer();
        private static final ResourceLocation ID = LotrPort.id("weather");

        private WeatherLayer() {}

        @Override
        public ResourceLocation id() {
            return ID;
        }

        @Override
        public void shift(TimeShift shift) {
            Weathers.forgetPast(shift.player().getUUID()); // rebuilt for the new moment on the next weather tick
        }

        @Override
        public void rejoin(ServerPlayer player, long moment) {
            Weathers.forgetPast(player.getUUID());
        }

        @Override
        public Optional<Component> describe(MinecraftServer server, long moment, @Nullable ServerPlayer player) {
            ServerLevel level = player != null ? player.serverLevel() : null;
            if (level == null || !Weathers.simulated(level)) {
                return Optional.empty();
            }
            OptionalLong run = Weathers.runStart(level, moment);
            return Optional.of(run.isPresent()
                    ? Component.translatableWithFallback("lotr_port.time.weather",
                            "Weather: replayed from tick %s (%s ticks of steps)", run.getAsLong(),
                            moment - run.getAsLong())
                    : Component.translatableWithFallback("lotr_port.time.weather_unknown",
                            "Weather: older than the weather's record; the present's is shown"));
        }
    }

    /** Alignment then ({@link AlignmentThroughTime}): the moment's standing, its gains carried home. */
    public static final class AlignmentLayer implements TimeLayer {
        public static final AlignmentLayer INSTANCE = new AlignmentLayer();
        private static final ResourceLocation ID = LotrPort.id("alignment");

        private AlignmentLayer() {}

        @Override
        public ResourceLocation id() {
            return ID;
        }

        @Override
        public int order() {
            return ORDER_PLAYER;
        }

        @Override
        public void shift(TimeShift shift) {
            AlignmentThroughTime data = AlignmentThroughTime.get(shift.player().server);
            if (shift.from().isPresent()) {
                data.leave(shift.player());
            }
            if (shift.to().isPresent()) {
                data.arrive(shift.player(), shift.to().getAsLong());
            }
        }

        @Override
        public Optional<Component> describe(MinecraftServer server, long moment, @Nullable ServerPlayer player) {
            if (player == null) {
                return Optional.empty();
            }
            Map<ResourceLocation, Float> then = AlignmentThroughTime.at(server, player.getUUID(), moment,
                    AlignmentThroughTime.get(server).stay(player.getUUID())
                            .map(AlignmentThroughTime.Stay::home)
                            .orElse(player.getData(com.porcupinestudios.lotrport.registry.LotrRegistries.PLAYER_DATA)
                                    .alignment()));
            return then.entrySet().stream().max(Map.Entry.comparingByValue())
                    .map(best -> Component.translatableWithFallback("lotr_port.time.alignment",
                            "Alignment: best with %s (%s)", best.getKey().toString(),
                            com.porcupinestudios.lotrport.faction.Alignment.format(best.getValue())));
        }
    }
}
