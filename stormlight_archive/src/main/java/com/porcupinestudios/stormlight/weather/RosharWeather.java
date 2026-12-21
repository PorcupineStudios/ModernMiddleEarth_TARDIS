package com.porcupinestudios.stormlight.weather;

import com.porcupinestudios.ringbearer.api.weather.StormWalls;
import com.porcupinestudios.ringbearer.api.weather.WeatherCommand;
import com.porcupinestudios.ringbearer.api.weather.WeatherMap;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.weather.WeatherWorld;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.stormlight.SAConfig;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.Realms;
import com.porcupinestudios.stormlight.world.RosharMap;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Roshar on the shared weather model (ringbearer_api {@code weather/Weathers}, {@code api/docs/weather.md}): its map
 * as the model sees it, its settings ({@code data/stormlight_archive/weather/roshar.json}: the winds by latitude, a
 * 500-day year with little season, and the highstorms as storm walls, {@code StormWalls}) and
 * {@code /roshar_weather}, with {@code highstorm} to see when the next comes and (ops) to send one.
 */
public final class RosharWeather {
    /** Roshar's settings file. */
    public static final ResourceLocation SETTINGS = StormlightArchive.id("roshar");

    private RosharWeather() {}

    public static WeatherSettings settings() {
        return WeatherSettings.get(SETTINGS);
    }

    public static void register() {
        Weathers.register(new WeatherWorld(Realms.ROSHAR, SETTINGS, "stormlight_archive_weather", "Roshar",
                RosharWeather::map, SAConfig.WEATHER_SIMULATED::get));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
                WeatherCommand.tree("roshar_weather")
                        .then(Commands.literal("highstorm")
                                .executes(ctx -> next(ctx.getSource()))
                                .then(Commands.literal("send").requires(src -> src.hasPermission(2))
                                        .executes(ctx -> send(ctx.getSource(), 600))
                                        .then(Commands.argument("blocks_east",
                                                        com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> send(ctx.getSource(),
                                                        com.mojang.brigadier.arguments.DoubleArgumentType
                                                                .getDouble(ctx, "blocks_east"))))))));
    }

    /** When the next highstorm reaches here, as a stormwarden would say it. */
    private static int next(CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        if (Weathers.sim(level) == null) {
            src.sendFailure(Component.literal("No simulated weather here."));
            return 0;
        }
        var pos = src.getPosition();
        StormWalls.Passage now = Weathers.stormWall(level, pos.x, pos.z);
        if (now != null && now.intensity() > 0) {
            src.sendSuccess(() -> Component.literal(String.format("A highstorm is passing: %.0f%% (%d minutes since the wall).",
                    now.intensity() * 100, Math.round(now.since() * 60 / 1000))), false);
            return 1;
        }
        WeatherSettings s = settings();
        double[] n = StormWalls.next(s, Weathers.sim(level).t.map, Weathers.sim(level).seed(), pos.x, pos.z,
                level.getGameTime());
        if (n == null) {
            src.sendSuccess(() -> Component.literal("No highstorm reaches here."), false);
            return 0;
        }
        double hours = (n[1] - level.getGameTime()) / 1000;
        src.sendSuccess(() -> Component.literal(String.format("The next highstorm arrives in %.1f hours (%.1f days).",
                hours, hours / 24)), false);
        return 1;
    }

    /** Sends a highstorm whose wall starts {@code east} blocks east of here now. */
    private static int send(CommandSourceStack src, double east) {
        ServerLevel level = src.getLevel();
        if (Weathers.sim(level) == null || settings().stormWalls == null) {
            src.sendFailure(Component.literal("No highstorms here."));
            return 0;
        }
        // a wall sent from x + east travels from there; its path is counted from that origin
        Weathers.sendStormWall(level, src.getPosition().x + east);
        src.sendSuccess(() -> Component.literal("A highstorm comes, " + (int) east + " blocks east."), true);
        return 1;
    }

    private static volatile WeatherMap map;

    /** Roshar's map as the weather model sees it (null until the map is loaded). */
    public static WeatherMap map() {
        WeatherMap m = map;
        if (m == null) {
            RosharMap r = RosharMap.get();
            if (r == null) {
                return null;
            }
            m = map = new Adapter(r, r.entries().stream().map(RosharMap.Entry::biome).toList());
        }
        return m;
    }

    /**
     * The painted map (heights without the hills' noise; biomes before the Shattered Plains place theirs), flat in
     * latitude and longitude as it is painted: the model's blocks are map pixels from Kholinar's times blocks per
     * pixel. World columns on the cube-sphere come to it through {@link RosharMap#modelAt}, so on the equatorial faces
     * model x is world x (highstorm walls cross the world where the model has them) and only z differs.
     */
    private record Adapter(RosharMap r, List<ResourceLocation> biomes) implements WeatherMap {
        @Override
        public int width() {
            return r.width();
        }

        @Override
        public int height() {
            return r.height();
        }

        @Override
        public int blocksPerPixel() {
            return r.blocksPerPixel();
        }

        @Override
        public int originX() {
            return (int) Math.floor(r.seamX()); // map x 0
        }

        @Override
        public int originZ() {
            return (int) Math.floor(-r.mapOfModel(0, 0)[1] * r.blocksPerPixel());
        }

        @Override
        public double heightAt(int x, int z) {
            double[] m = r.mapOfModel(x, z);
            return r.groundAtMap(m[0], m[1]);
        }

        @Override
        public int biomeAt(int x, int z) {
            double[] m = r.mapOfModel(x + 0.5, z + 0.5);
            return r.mapBiomeIndexAtMap(m[0], m[1]);
        }

        @Override
        public double seaLevel() {
            return r.seaLevel();
        }

        @Override
        public int circumference() {
            return r.circumference();
        }

        @Override
        public double[] toModel(double x, double z) {
            return r.modelAt(x, z);
        }

        @Override
        public double[] toWorldVector(double x, double z, double u, double v) {
            // the model's east and south at this column, as world vectors: a block's step each way, read back
            double[] o = r.modelAt(x, z);
            double[] e = r.modelAt(x + 1, z);
            double[] s = r.modelAt(x, z + 1);
            double ex = e[0] - o[0], ez = e[1] - o[1], sx = s[0] - o[0], sz = s[1] - o[1];
            double det = ex * sz - ez * sx;
            if (Math.abs(det) < 1e-9) {
                return new double[] {u, v};
            }
            // invert the 2x2 map (world step -> model step), then keep the vector's length
            double wx = (sz * u - sx * v) / det, wz = (-ez * u + ex * v) / det;
            double len = Math.hypot(wx, wz), want = Math.hypot(u, v);
            return len < 1e-12 ? new double[] {u, v} : new double[] {wx / len * want, wz / len * want};
        }
    }
}
