package com.porcupinestudios.ringbearer.api.time;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.payload.ClientboundCustomSetTimePayload;
import org.jetbrains.annotations.Nullable;

/**
 * The built-in clock layer: a time traveller's client is told the day time of their moment (so their sun, moon,
 * stars and season are that moment's), sent right after the server's own once-a-second time sync. The server's
 * gameplay keeps the present's clock: one world, one sun for mobs and crops.
 */
public final class PlayerClock implements TimeLayer {
    public static final PlayerClock INSTANCE = new PlayerClock();
    private static final ResourceLocation ID = RingBearerApi.id("clock");

    private PlayerClock() {}

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public int order() {
        return ORDER_CLOCK;
    }

    @Override
    public void shift(TimeShift shift) {
        if (shift.to().isPresent()) {
            send(shift.player(), shift.to().getAsLong());
        } else {
            sendPresent(shift.player());
        }
    }

    @Override
    public void rejoin(ServerPlayer player, long moment) {
        send(player, moment);
    }

    @Override
    public void tick(ServerPlayer player, long moment) {
        send(player, moment);
    }

    @Override
    public Optional<Component> describe(MinecraftServer server, long moment, @Nullable ServerPlayer player) {
        long day = WorldClock.dayTimeAt(server, moment);
        DayModel m = WorldClock.modelAt(server, moment);
        long in = Math.floorMod(day, DayModel.CLOCK);
        long minutes = (in * 1440 / DayModel.CLOCK + 360) % 1440; // day time 0 is 6:00
        return Optional.of(Component.translatableWithFallback("ringbearer_api.time.clock",
                "Day %s, %s:%s (day %s ticks long, %s%% daylight)", DayModel.day(day) + 1,
                String.format("%02d", minutes / 60), String.format("%02d", minutes % 60),
                m.ticksForDay(DayModel.day(day)), Math.round(m.daylight(m.yearFraction(day)) * 100)));
    }

    /** Tells a player's client the clock of a moment. */
    public static void send(ServerPlayer player, long moment) {
        MinecraftServer server = player.server;
        long day = WorldClock.dayTimeAt(server, moment);
        boolean running = WorldClock.runningAt(server, moment);
        DayModel m = WorldClock.modelAt(server, moment);
        float rate = m.evenDays() && m.dayTicks() == DayModel.CLOCK ? -1f : (float) m.clockPerTick(DayModel.day(day));
        send(player, day, running, rate);
    }

    /** Tells a player's client the present's clock again (back home). */
    public static void sendPresent(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        send(player, level.getDayTime(), level.getGameRules().getBoolean(
                net.minecraft.world.level.GameRules.RULE_DAYLIGHT), level.getDayTimePerTick());
    }

    private static void send(ServerPlayer player, long dayTime, boolean running, float rate) {
        ServerLevel level = player.serverLevel();
        if (player.connection.hasChannel(ClientboundCustomSetTimePayload.TYPE)) {
            player.connection.send(new ClientboundCustomSetTimePayload(level.getGameTime(), dayTime, running,
                    level.getDayTimeFraction(), rate));
        } else {
            player.connection.send(new ClientboundSetTimePacket(level.getGameTime(), dayTime, running));
        }
    }
}
