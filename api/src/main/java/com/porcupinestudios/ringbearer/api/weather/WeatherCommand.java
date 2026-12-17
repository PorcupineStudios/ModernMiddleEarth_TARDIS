package com.porcupinestudios.ringbearer.api.weather;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/** The weather commands every simulated world shares (a mod registers {@link #tree} under its own name). */
public final class WeatherCommand {
    private WeatherCommand() {}

    /**
     * The command tree under {@code name}: the weather here; ops: {@code storm <depth> [east south]},
     * {@code thunderstorm [east south]}, {@code darkness [days]}, {@code clear}. Each mod registers it under its own
     * name ({@code /lotr_weather}, {@code /roshar_weather}) and may add to it.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> tree(String name) {
        return Commands.literal(name)
                .executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    var pos = ctx.getSource().getPosition();
                    if (Weathers.sim(level) == null) {
                        ctx.getSource().sendFailure(Component.literal(Weathers.simulated(level)
                                ? "The weather model is still being built." : "No simulated weather here."));
                        return 0;
                    }
                    LocalWeather w = Weathers.at(level, pos.x, pos.y, pos.z);
                    double speed = Math.hypot(w.windU(), w.windV());
                    double from = (Math.toDegrees(Math.atan2(-w.windU(), w.windV())) + 360) % 360;
                    ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                            "%.1f C, wind %.0f m/s from %s, cloud %d%%, rain %.1f mm/h%s%s; %d storms",
                            w.temperature(), speed, compass(from), Math.round(w.cloud() * 100), w.rain(),
                            w.thunder() > 0 ? ", thunder" : "", (w.dust() > 0.2 ? ", dust" : "") + (w.ash() > 0.1
                                    ? ", ash" : "") + (w.fog() > 0.2 ? ", fog" : ""),
                            Weathers.sim(level).snapshot().storms().size())), false);
                    return 1;
                })
                // the forecast where you stand, from an ensemble of runs (weather/Forecast)
                .then(Commands.literal("forecast").executes(ctx -> Weathers.forecast(ctx.getSource())))
                .then(Commands.literal("storm").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("depth", DoubleArgumentType.doubleArg(2, 40))
                                .executes(ctx -> storm(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "depth"), 0, 0))
                                .then(Commands.argument("east", DoubleArgumentType.doubleArg())
                                        .then(Commands.argument("south", DoubleArgumentType.doubleArg())
                                                .executes(ctx -> storm(ctx.getSource(),
                                                        DoubleArgumentType.getDouble(ctx, "depth"),
                                                        DoubleArgumentType.getDouble(ctx, "east"),
                                                        DoubleArgumentType.getDouble(ctx, "south")))))))
                .then(Commands.literal("thunderstorm").requires(src -> src.hasPermission(2))
                        .executes(ctx -> thunderstorm(ctx.getSource(), 0, 0))
                        .then(Commands.argument("east", DoubleArgumentType.doubleArg())
                                .then(Commands.argument("south", DoubleArgumentType.doubleArg())
                                        .executes(ctx -> thunderstorm(ctx.getSource(),
                                                DoubleArgumentType.getDouble(ctx, "east"),
                                                DoubleArgumentType.getDouble(ctx, "south"))))))
                .then(Commands.literal("darkness").requires(src -> src.hasPermission(2))
                        .executes(ctx -> darkness(ctx.getSource(), Weathers.settings(ctx.getSource().getLevel()).darknessDays))
                        .then(Commands.argument("days", DoubleArgumentType.doubleArg(0, 100))
                                .executes(ctx -> darkness(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "days")))))
                .then(Commands.literal("clear").requires(src -> src.hasPermission(2)).executes(ctx -> {
                    WeatherSim sim = Weathers.sim(ctx.getSource().getLevel());
                    if (sim == null) {
                        return 0;
                    }
                    var pos = ctx.getSource().getPosition();
                    ServerLevel lv = ctx.getSource().getLevel();
                    int n = (int) sim.snapshot().storms().stream()
                            .filter(st -> Math.hypot(st.x - pos.x, st.z - pos.z) < 30000).count();
                    Weathers.command(lv, new WeatherSim.Command(lv.getGameTime(), "clear", null, pos.x, pos.z, 30000));
                    ctx.getSource().sendSuccess(() -> Component.literal(n + " storms taken away."), true);
                    return Math.max(1, n);
                }));
    }

    /**
     * The Darkness out of Mordor for {@code days} game days (0 ends it): Orodruin pours out ash and a wind from the
     * east carries it west over Gondor and Rohan, as before the siege of Minas Tirith.
     */
    private static int darkness(CommandSourceStack src, double days) {
        WeatherSim sim = Weathers.sim(src.getLevel());
        if (sim == null) {
            src.sendFailure(Component.literal("No simulated weather here."));
            return 0;
        }
        Weathers.command(src.getLevel(), new WeatherSim.Command(src.getLevel().getGameTime(), "darkness", null, 0, 0, days));
        src.sendSuccess(() -> Component.literal(days <= 0 ? "The Darkness out of Mordor is lifting."
                : "A Darkness comes out of Mordor for " + days + " days."), true);
        return 1;
    }

    /** A low of {@code depth} hPa, {@code east, south} blocks from the command's position. */
    private static int storm(CommandSourceStack src, double depth, double east, double south) {
        WeatherSim sim = Weathers.sim(src.getLevel());
        if (sim == null) {
            return 0;
        }
        var pos = src.getPosition();
        Weathers.command(src.getLevel(), new WeatherSim.Command(src.getLevel().getGameTime(), "storm",
                new Storm(Storm.CYCLONE, pos.x + east, pos.z + south, 9000, depth, 0, 0, 1, 0, 0), 0, 0, 0));
        src.sendSuccess(() -> Component.literal("A low of " + depth + " hPa is centred "
                + (east == 0 && south == 0 ? "here." : (int) east + " east, " + (int) south + " south.")), true);
        return 1;
    }

    /** A thunderstorm {@code east, south} blocks from the command's position. */
    private static int thunderstorm(CommandSourceStack src, double east, double south) {
        WeatherSim sim = Weathers.sim(src.getLevel());
        if (sim == null) {
            return 0;
        }
        var pos = src.getPosition();
        Weathers.command(src.getLevel(), new WeatherSim.Command(src.getLevel().getGameTime(), "storm",
                new Storm(Storm.THUNDERSTORM, pos.x + east, pos.z + south, Weathers.settings(src.getLevel()).convectionRadius, 1,
                        0.5, 4, 1, 0, 0), 0, 0, 0));
        src.sendSuccess(() -> Component.literal("A thunderstorm builds "
                + (east == 0 && south == 0 ? "overhead." : (int) east + " east, " + (int) south + " south.")), true);
        return 1;
    }

    private static String compass(double from) {
        String[] names = { "the north", "the north-east", "the east", "the south-east", "the south", "the south-west",
                "the west", "the north-west" };
        return names[(int) Math.round(from / 45) % 8];
    }
}
