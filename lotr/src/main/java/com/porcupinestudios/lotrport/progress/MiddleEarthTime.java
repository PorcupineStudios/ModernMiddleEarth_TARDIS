package com.porcupinestudios.lotrport.progress;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.porcupinestudios.lotrport.LotrConfig;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import com.porcupinestudios.ringbearer.api.time.DayModel;

/**
 * LOTR's day length (LOTRTime): Middle-earth's clock runs at {@code 24000 / time.dayLength} clock ticks a game tick, so
 * a day lasts 48000 ticks by default (the shared clock runs it from {@link #model}). The clock itself still counts
 * 24000 a day, so the sky, beds and the {@link Calendar} (which counts days of clock time) all keep working. Only when Middle-earth is the world type: as a
 * dimension its clock is the overworld's, which this leaves alone.
 */
public final class MiddleEarthTime {
    private MiddleEarthTime() {}

    /**
     * Middle-earth's days and years for the shared clock ({@code ringbearer_api} {@code time/WorldClock}, which now
     * runs the clock at this speed and remembers every change, so time travel knows the hour of any tick): the day
     * length from the config, the Shire Reckoning's year (the calendar's, as the seasons use), and the sun's day long
     * in summer and short in winter as seen from Hobbiton (season settings {@code seasonal_daylight},
     * {@code daylight_latitude}: Tolkien put it at Oxford's, about 52 degrees north), plus {@code day_swing} if a pack
     * wants whole days longer in summer. Only when Middle-earth is the start world: every dimension shares one
     * clock, and it runs on the start world's days.
     */
    public static java.util.Optional<DayModel> model(net.minecraft.server.MinecraftServer server) {
        return LotrDimensions.startsInMiddleEarth(server) ? java.util.Optional.of(middleEarth())
                : java.util.Optional.empty();
    }

    /** Middle-earth's day model from the config and the season settings (whatever the world type). */
    public static DayModel middleEarth() {
        boolean sun = com.porcupinestudios.lotrport.season.Seasons.num("seasonal_daylight", 1) != 0;
        return new DayModel(LotrConfig.DAY_LENGTH.get(),
                com.porcupinestudios.lotrport.season.Seasons.num("day_swing", 0), Calendar.yearDays(),
                Calendar.startDay(),
                sun ? com.porcupinestudios.lotrport.season.Seasons.num("daylight_latitude", 52) : Double.NaN,
                com.porcupinestudios.lotrport.season.Seasons.num("daylight_tilt", 23.44),
                com.porcupinestudios.lotrport.season.Seasons.num("daylight_min", 0.08),
                com.porcupinestudios.lotrport.season.Seasons.num("daylight_max", 0.92));
    }

    /** {@code /lotr time}: the date and the time of day in LOTR ticks; {@code /lotr time set <ticks>} sets it. */
    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("time")
                .executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    int now = timeOfDay(level);
                    ctx.getSource().sendSuccess(() -> Calendar.describe(level).copy().append(Component.literal(
                            ", " + now + " of " + LotrConfig.DAY_LENGTH.get() + " ticks into the day")), false);
                    return now;
                })
                .then(Commands.literal("set").then(Commands.argument("ticks", IntegerArgumentType.integer(0))
                        .executes(ctx -> {
                            ServerLevel level = ctx.getSource().getLevel();
                            int ticks = IntegerArgumentType.getInteger(ctx, "ticks") % LotrConfig.DAY_LENGTH.get();
                            long day = level.getDayTime() / Level.TICKS_PER_DAY;
                            for (ServerLevel l : ctx.getSource().getServer().getAllLevels()) {
                                l.setDayTime(day * Level.TICKS_PER_DAY
                                        + (long) ticks * Level.TICKS_PER_DAY / LotrConfig.DAY_LENGTH.get());
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal("Set the time of day to " + ticks
                                    + " of " + LotrConfig.DAY_LENGTH.get()), true);
                            return ticks;
                        })));
    }

    /** How far into today, in ticks of a Middle-earth day (today's length, which may change with the season). */
    public static int timeOfDay(Level level) {
        long clock = level.getDayTime() % Level.TICKS_PER_DAY;
        long length = level instanceof ServerLevel sl ? model(sl.getServer()).map(m -> (long) m.ticksForDay(
                DayModel.day(level.getDayTime()))).orElse((long) LotrConfig.DAY_LENGTH.get())
                : LotrConfig.DAY_LENGTH.get();
        return (int) (clock * length / Level.TICKS_PER_DAY);
    }
}
