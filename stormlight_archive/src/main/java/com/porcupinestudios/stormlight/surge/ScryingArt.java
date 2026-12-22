package com.porcupinestudios.stormlight.surge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.scry.ScryArt;
import com.porcupinestudios.ringbearer.api.scry.ScryNet;
import com.porcupinestudios.ringbearer.api.scry.ScrySettings;
import com.porcupinestudios.ringbearer.api.scry.Scrying;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.Realms;
import com.porcupinestudios.stormlight.world.RosharMap;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * A Truthwatcher's scrying on the API's shared sight ({@link Scrying}): Stormlight in place of a stone, and dreamlike
 * until higher Ideals sharpen it and carry it further ({@code surge/illumination.json}, {@code scry} and
 * {@code scry_range}). They may look upon Roshar's cities and other players, in their own realm.
 */
final class ScryingArt implements ScryArt {
    static final ScryingArt INSTANCE = new ScryingArt();

    record City(String name, double x, double z) {}

    private static final Map<SurgeTier, ScrySettings> SETTINGS = Collections.synchronizedMap(new WeakHashMap<>());
    private static List<City> cities;

    private ScryingArt() {}

    @Override
    public ResourceLocation id() {
        return StormlightArchive.id("scrying");
    }

    private static Optional<SurgeTier> tier(ServerPlayer player) {
        return SurgeUser.access(player, Surge.ILLUMINATION).map(a -> SurgeData.tier(Surge.ILLUMINATION, a))
                .filter(t -> t.modes().contains("scry"));
    }

    @Override
    public Optional<Focus> focus(ServerPlayer player) {
        return tier(player).filter(t -> SurgeUser.held(player) >= t.num("scry_cost_per_second", 1.5))
                .map(t -> new Focus(StormlightArchive.id("scrying/" + player.getUUID()),
                        Component.translatable("surge.stormlight_archive.mode.scry"), 0xBFE9FF, 1));
    }

    @Override
    public ScrySettings settings(ServerPlayer gazer) {
        return tier(gazer).map(t -> SETTINGS.computeIfAbsent(t, k -> ScrySettings.MAP_CODEC.codec()
                .parse(JsonOps.INSTANCE, k.table("scry"))
                .resultOrPartial(e -> StormlightArchive.LOG.error("surge/illumination.json scry: {}", e))
                .orElse(ScrySettings.DEFAULT))).orElse(ScrySettings.DEFAULT);
    }

    private static double range(ServerPlayer gazer) {
        return tier(gazer).map(t -> t.num("scry_range", 1500)).orElse(0.0);
    }

    @Override
    public boolean maySee(ServerPlayer gazer, ServerPlayer seen) {
        double r = range(gazer);
        return gazer.level() == seen.level() && gazer.distanceToSqr(seen) <= r * r;
    }

    private static List<City> near(ServerPlayer gazer) {
        double r = range(gazer);
        return !Realms.isRoshar(gazer.level()) ? List.of() : cities().stream()
                .filter(c -> Math.hypot(c.x() - gazer.getX(), c.z() - gazer.getZ()) <= r).toList();
    }

    @Override
    public List<ScryNet.Entry> places(ServerPlayer gazer) {
        return near(gazer).stream().map(c -> new ScryNet.Entry(new Scrying.Target(Scrying.Kind.PLACE, c.name()),
                Component.literal(c.name()))).toList();
    }

    @Override
    public Optional<Place> place(ServerPlayer gazer, String id) {
        return near(gazer).stream().filter(c -> c.name().equals(id)).findFirst()
                .map(c -> new Place(gazer.serverLevel(), c.x(), c.z(), Component.literal(c.name())));
    }

    @Override
    public boolean upkeep(ServerPlayer gazer, int ticks) {
        return tier(gazer).filter(t -> SurgeUser.spend(gazer, t.num("scry_cost_per_second", 1.5) * ticks / 20)).isPresent();
    }

    /** Roshar's cities: the dotted names on its map, which ships in this jar on both sides. */
    static synchronized List<City> cities() {
        if (cities == null) {
            List<City> out = new ArrayList<>();
            try (Reader r = new InputStreamReader(ScryingArt.class.getResourceAsStream(
                    "/assets/stormlight_archive/map/labels.json"), StandardCharsets.UTF_8)) {
                JsonArray labels = JsonParser.parseReader(r).getAsJsonObject().getAsJsonObject("roshar")
                        .getAsJsonArray("labels");
                RosharMap map = RosharMap.get();
                for (JsonElement e : labels) {
                    JsonObject l = e.getAsJsonObject();
                    if (l.get("dot").getAsBoolean()) {
                        out.add(new City(l.get("name").getAsString(), map.blockX(l.get("x").getAsDouble()),
                                map.blockZ(l.get("z").getAsDouble())));
                    }
                }
            } catch (Exception e) {
                StormlightArchive.LOG.error("Could not read Roshar's cities for scrying", e);
            }
            cities = List.copyOf(out);
        }
        return cities;
    }
}
