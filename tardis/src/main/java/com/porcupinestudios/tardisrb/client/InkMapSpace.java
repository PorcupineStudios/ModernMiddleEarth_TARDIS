package com.porcupinestudios.tardisrb.client;

import com.porcupinestudios.ringbearer.api.client.map.MapGlobe;
import com.porcupinestudios.ringbearer.api.client.map.MapSystem;
import com.porcupinestudios.ringbearer.api.client.map.MapSystems;
import com.porcupinestudios.tardisrb.progression.SkyLink;
import com.porcupinestudios.tardisrb.space.Planet;
import com.porcupinestudios.tardisrb.space.StarSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * Hands the TARDIS mod's planets and star systems to the API's ink map: each planet's dimension zooms out to its globe
 * (wearing the same biome picture the sky draws), and each system becomes an orrery whose planets open their maps. The
 * server sends the planets on login ({@code SkyNet.Planets}); this follows it and forgets them on logout.
 */
final class InkMapSpace {
    private static final List<ResourceKey<Level>> GLOBES = new ArrayList<>();
    private static final List<ResourceLocation> SYSTEMS = new ArrayList<>();

    private InkMapSpace() {}

    static synchronized void set(List<Planet> planets, List<StarSystem> systems) {
        clear();
        for (Planet p : planets) {
            if (p.link().wrap() == SkyLink.Wrap.NONE) {
                continue;
            }
            ResourceKey<Level> dim = p.link().dimension();
            MapSystems.globe(dim, () -> new MapGlobe(p.minX(), p.minZ(), p.width(), p.height(),
                    Optional.ofNullable(GlobeTextures.texture(p))));
            GLOBES.add(dim);
        }
        for (StarSystem s : systems) {
            MapSystems.register(system(s));
            SYSTEMS.add(s.id());
        }
    }

    /** A TARDIS system as the map draws it: the sun at its place, each planet where the system file puts it. */
    static MapSystem system(StarSystem s) {
        List<MapSystem.Star> stars = new ArrayList<>();
        if (s.sun().radius() > 0) {
            stars.add(new MapSystem.Star("", s.sun().x(), s.sun().z(), s.sun().radius(), 0xFF000000 | s.sun().color(),
                    0));
        }
        List<MapSystem.Body> bodies = new ArrayList<>();
        for (StarSystem.Body b : s.bodies()) {
            bodies.add(new MapSystem.Body(b.planet().id().toString(), "", Optional.of(b.planet().link().dimension()),
                    b.center().x, b.center().z, b.radius(), 0xFF8A9AA8, Optional.empty(), 0, 0, Optional.empty(),
                    "planet", b.center().y - s.sun().y())); // heights from the sun's plane
        }
        return new MapSystem(s.id(), "", Optional.of(s.dimension()), stars, bodies);
    }

    static synchronized void clear() {
        GLOBES.forEach(MapSystems::removeGlobe);
        SYSTEMS.forEach(MapSystems::unregister);
        GLOBES.clear();
        SYSTEMS.clear();
    }
}
