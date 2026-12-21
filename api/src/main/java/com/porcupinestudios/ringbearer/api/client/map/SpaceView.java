package com.porcupinestudios.ringbearer.api.client.map;

import com.porcupinestudios.ringbearer.api.map.ink.GlobeCamera;
import com.porcupinestudios.ringbearer.api.map.ink.InkStyle;
import com.porcupinestudios.ringbearer.api.map.ink.MapView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * The map past the planets: a star system seen tilted, like an orrery on a table that you can walk round (drag to turn
 * it and tip it, names on hover), and the galaxy it is charted in, flat (stars, lanes, regions; click a star to open its
 * system). {@link InkMapScreen} hands its window to this when zoomed out past a globe.
 */
final class SpaceView {
    enum Scale { SYSTEM, GALAXY }

    private static final double MIN_PITCH = 0.12;
    private static final double TURN_PER_PIXEL = 0.01;
    private static final int STATION_MIN = 3;

    private final MapView view;
    private final Font font;
    Scale scale = Scale.SYSTEM;
    MapSystem system;
    MapGalaxy galaxy;
    private List<MapGalaxy.Lane> lanes = List.of();
    /** Pixels per system unit; 0 until the window is known means fit the system. */
    private double zoom;
    private double panX;
    private double panY;
    /** Turned round the star, and tipped up from the plane (pi/2 is straight down from above). */
    private double yaw = 0.4;
    private double pitch = 0.6;
    private double galaxyZoom;
    private double galaxyPanX;
    private double galaxyPanY;

    SpaceView(MapView view) {
        this.view = view;
        this.font = Minecraft.getInstance().font;
    }

    void showSystem(MapSystem s) {
        system = s;
        scale = Scale.SYSTEM;
        zoom = 0;
        panX = 0;
        panY = 0;
    }

    /** Out to the galaxy the system is charted in; false if it is on none. */
    boolean toGalaxy() {
        Optional<MapGalaxy> g = system == null ? Optional.empty() : MapGalaxies.of(system.id());
        if (g.isEmpty()) {
            return false;
        }
        galaxy = g.get();
        lanes = galaxy.allLanes();
        scale = Scale.GALAXY;
        galaxyZoom = 0;
        galaxyPanX = 0;
        galaxyPanY = 0;
        return true;
    }

    Component title() {
        if (scale == Scale.GALAXY) {
            return galaxy.title();
        }
        Optional<MapGalaxy> g = MapGalaxies.of(system.id());
        return g.isPresent() ? g.get().title().copy().append(" › ").append(system.title()) : system.title();
    }

    // ------------------------------------------------------------------ the system, tilted

    private double width() {
        return view.right - view.left;
    }

    private double heightPx() {
        return view.bottom - view.top;
    }

    private double systemFit() {
        double extent = 1;
        for (MapSystem.Star s : system.stars()) {
            extent = Math.max(extent, Math.hypot(s.x(), s.z()) + Math.abs(s.y()) + s.radius());
        }
        for (MapSystem.Body b : system.bodies()) {
            double[] c = system.orbitCenter(b, 0);
            double[] p = system.position(b, 0);
            extent = Math.max(extent, Math.hypot(c[0], c[1]) + Math.hypot(p[0] - c[0], p[1] - c[1])
                    + Math.abs(p[2]) + b.radius());
        }
        return 0.45 * Math.min(width(), heightPx()) / extent;
    }

    private double zoom() {
        if (zoom <= 0) {
            zoom = systemFit();
        }
        return zoom;
    }

    /** A system point (x, height y, z) on screen: x, y and its depth towards the viewer. */
    double[] project(double x, double y, double z) {
        double c = Math.cos(yaw);
        double s = Math.sin(yaw);
        double rx = x * c - z * s;
        double rz = x * s + z * c;
        double sp = Math.sin(pitch);
        double cp = Math.cos(pitch);
        double k = zoom();
        return new double[] {view.midX() + panX + rx * k, view.midY() + panY + (rz * sp - y * cp) * k,
                rz * cp + y * sp};
    }

    /** A direction in the system (x, up, z) as SpaceDraw's screen light (x right, y up, z towards the viewer). */
    private double[] screenLight(double x, double y, double z) {
        double c = Math.cos(yaw);
        double s = Math.sin(yaw);
        double rx = x * c - z * s;
        double rz = x * s + z * c;
        double sp = Math.sin(pitch);
        double cp = Math.cos(pitch);
        double lx = rx;
        double ly = y * cp - rz * sp;
        double lz = rz * cp + y * sp;
        double len = Math.max(1e-9, Math.sqrt(lx * lx + ly * ly + lz * lz));
        return new double[] {lx / len * 0.95, ly / len * 0.95, lz / len * 0.95 + 0.15};
    }

    private record Thing(MapSystem.Star star, MapSystem.Body body, double sx, double sy, double depth, double r) {
        Component title() {
            if (body != null) {
                return body.title();
            }
            return star.name().isEmpty() ? Component.translatableWithFallback("map.ringbearer_api.star", "Star")
                    : Component.translatableWithFallback(star.name(), star.name());
        }
    }

    private List<Thing> things(InkStyle.Space space, double day) {
        List<Thing> out = new ArrayList<>();
        for (MapSystem.Star s : system.stars()) {
            double[] p = project(s.x(), s.y(), s.z());
            out.add(new Thing(s, null, p[0], p[1], p[2], Math.max(s.radius() * zoom(), space.minBody() * 1.4)));
        }
        for (MapSystem.Body b : system.bodies()) {
            double[] w = system.position(b, day);
            double[] p = project(w[0], w[2], w[1]);
            double min = b.station() ? STATION_MIN : space.minBody();
            out.add(new Thing(null, b, p[0], p[1], p[2], Math.max(b.radius() * zoom(), min)));
        }
        out.sort(Comparator.comparingDouble(Thing::depth));
        return out;
    }

    private Optional<Thing> thingAt(InkStyle.Space space, double mx, double my) {
        Thing best = null;
        for (Thing t : things(space, day())) { // nearest the viewer last, so it wins
            if (Math.hypot(mx - t.sx, my - t.sy) <= t.r + 4) {
                best = t;
            }
        }
        return Optional.ofNullable(best);
    }

    static double day() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getDayTime() / 24000.0;
    }

    private static boolean playerOn(MapSystem.Body b) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && b.dimension().filter(d -> d == mc.level.dimension()).isPresent();
    }

    void draw(GuiGraphics g, InkStyle style, int mx, int my) {
        g.fill((int) view.left, (int) view.top, (int) view.right, (int) view.bottom, style.space().sky());
        if (scale == Scale.GALAXY) {
            drawGalaxy(g, style, mx, my);
        } else {
            drawSystem(g, style, mx, my);
        }
    }

    private void drawSystem(GuiGraphics g, InkStyle style, int mx, int my) {
        InkStyle.Space space = style.space();
        double day = day();
        // the plane: each orbit as a dotted ellipse, at its body's height
        for (MapSystem.Body b : system.bodies()) {
            double[] c = system.orbitCenter(b, day);
            double[] p = system.position(b, day);
            double r = Math.hypot(p[0] - c[0], p[1] - c[1]);
            if (r * zoom() > 2) {
                dottedRing(g, c[0], p[2], c[1], r, space.orbit());
            }
        }
        MapSystem.Star light = system.stars().isEmpty() ? null : system.stars().get(0);
        Optional<Thing> hover = view.inside(mx, my) ? thingAt(space, mx, my) : Optional.empty();
        double spin = (System.nanoTime() / 1e9) * 0.15;
        for (Thing t : things(space, day)) {
            if (t.star != null) {
                SpaceDraw.disc(g, t.sx, t.sy, t.r, t.star.color(), 0.45f);
                continue;
            }
            MapSystem.Body b = t.body;
            double[] w = system.position(b, day);
            if (Math.abs(w[2]) * zoom() > 1.5) { // off the plane: a dotted line down to it
                double[] foot = project(w[0], 0, w[1]);
                dottedLine(g, t.sx, t.sy, foot[0], foot[1], space.orbit());
            }
            if (b.station()) {
                station(g, t.sx, t.sy, t.r, b.color(), style.ink().line());
            } else {
                double lx = light == null ? -w[0] : light.x() - w[0];
                double ly = light == null ? -w[2] : light.y() - w[2];
                double lz = light == null ? -w[1] : light.z() - w[1];
                GlobeCamera cam = new GlobeCamera(GlobeCamera.wrap(spin + yaw), pitch, t.r);
                cam.centerX = t.sx;
                cam.centerY = t.sy;
                SpaceDraw.globe(g, cam, texture(b), b.color(), screenLight(lx, ly, lz), space.ambient());
                SpaceDraw.rim(g, t.sx, t.sy, t.r, style.ink().line());
            }
            if (playerOn(b)) {
                SpaceDraw.orbit(g, t.sx, t.sy, t.r + 3, 0xFFB02020);
            }
        }
        hover.ifPresent(t -> tag(g, style, t.title(), t.sx, t.sy - t.r - 4));
    }

    private static ResourceLocation texture(MapSystem.Body b) {
        if (b.texture().isPresent()) {
            return b.texture().get();
        }
        if (b.dimension().isPresent()) {
            MapAtlas a = MapAtlases.of(b.dimension().get());
            return a.globe().flatMap(gl -> gl.texture().or(a::texture)).orElse(null);
        }
        return null;
    }

    private void dottedRing(GuiGraphics g, double cx, double cy, double cz, double r, int color) {
        int steps = Mth.clamp((int) (r * zoom() * 2 * Math.PI / 4), 32, 1440);
        for (int k = 0; k < steps; k++) {
            double a = k * 2 * Math.PI / steps;
            double[] p = project(cx + Math.cos(a) * r, cy, cz + Math.sin(a) * r);
            int x = (int) Math.floor(p[0]);
            int y = (int) Math.floor(p[1]);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static void dottedLine(GuiGraphics g, double x0, double y0, double x1, double y1, int color) {
        double len = Math.hypot(x1 - x0, y1 - y0);
        int steps = (int) (len / 3);
        for (int k = 0; k <= steps; k++) {
            double t = steps == 0 ? 0 : (double) k / steps;
            int x = (int) Math.floor(x0 + (x1 - x0) * t);
            int y = (int) Math.floor(y0 + (y1 - y0) * t);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    /** A station: an inked diamond in its colour. */
    private static void station(GuiGraphics g, double cx, double cy, double r, int color, int ink) {
        int s = Math.max(STATION_MIN, (int) Math.round(r));
        int x = (int) Math.floor(cx);
        int y = (int) Math.floor(cy);
        for (int dy = -s; dy <= s; dy++) {
            int hw = s - Math.abs(dy);
            g.fill(x - hw - 1, y + dy, x + hw + 2, y + dy + 1, ink);
        }
        for (int dy = -s + 1; dy <= s - 1; dy++) {
            int hw = s - 1 - Math.abs(dy);
            g.fill(x - hw, y + dy, x + hw + 1, y + dy + 1, color);
        }
    }

    /** A name on a slip of paper, centred over a point. */
    private void tag(GuiGraphics g, InkStyle style, Component text, double cx, double bottom) {
        int w = font.width(text);
        int x = (int) (cx - w / 2.0);
        int y = (int) bottom - font.lineHeight - 2;
        g.fill(x - 3, y - 2, x + w + 3, y + font.lineHeight + 1, style.ink().line());
        g.fill(x - 2, y - 1, x + w + 2, y + font.lineHeight, style.paper().color());
        g.drawString(font, text, x, y, style.ink().line(), false);
    }

    // ------------------------------------------------------------------ the galaxy, flat

    private double[] galaxyCentre() {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (MapGalaxy.Star s : galaxy.stars()) {
            minX = Math.min(minX, s.x());
            maxX = Math.max(maxX, s.x());
            minY = Math.min(minY, s.y());
            maxY = Math.max(maxY, s.y());
        }
        return new double[] {(minX + maxX) / 2, (minY + maxY) / 2, Math.max(1, maxX - minX), Math.max(1, maxY - minY)};
    }

    private double galaxyFit() {
        double[] c = galaxyCentre();
        return Math.min(width() * 0.85 / c[2], heightPx() * 0.8 / c[3]);
    }

    private double galaxyZoom() {
        if (galaxyZoom <= 0) {
            galaxyZoom = galaxyFit();
        }
        return galaxyZoom;
    }

    private double gx(double x) {
        return view.midX() + galaxyPanX + (x - galaxyCentre()[0]) * galaxyZoom();
    }

    private double gy(double y) {
        return view.midY() + galaxyPanY + (y - galaxyCentre()[1]) * galaxyZoom();
    }

    private static double starRadius(MapGalaxy.Star s) {
        return Math.max(2, s.size() * 3.2);
    }

    private Optional<MapGalaxy.Star> starAt(double mx, double my) {
        MapGalaxy.Star best = null;
        double bestD = Double.MAX_VALUE;
        for (MapGalaxy.Star s : galaxy.stars()) {
            double d = Math.hypot(mx - gx(s.x()), my - gy(s.y()));
            if (d <= starRadius(s) + 5 && d < bestD) {
                best = s;
                bestD = d;
            }
        }
        return Optional.ofNullable(best);
    }

    /** The galaxy star the player is at: the star whose system holds this dimension. */
    private static Optional<ResourceLocation> playerSystem() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? Optional.empty() : MapSystems.of(mc.level.dimension()).map(MapSystem::id);
    }

    private void drawGalaxy(GuiGraphics g, InkStyle style, int mx, int my) {
        InkStyle.Space space = style.space();
        int faint = (style.ink().line() & 0xFFFFFF) | 0x50000000;
        for (MapGalaxy.Region r : galaxy.regions()) {
            Component t = r.title();
            g.pose().pushPose();
            g.pose().translate(gx(r.x()), gy(r.y()), 0);
            g.pose().scale((float) r.scale(), (float) r.scale(), 1);
            g.drawString(font, t, -font.width(t) / 2, -font.lineHeight / 2, faint, false);
            g.pose().popPose();
        }
        for (MapGalaxy.Lane l : lanes) {
            Optional<MapGalaxy.Star> a = galaxy.star(l.from());
            Optional<MapGalaxy.Star> b = galaxy.star(l.to());
            if (a.isPresent() && b.isPresent()) {
                dottedLine(g, gx(a.get().x()), gy(a.get().y()), gx(b.get().x()), gy(b.get().y()), space.orbit());
            }
        }
        Optional<ResourceLocation> here = playerSystem();
        Optional<MapGalaxy.Star> hover = view.inside(mx, my) ? starAt(mx, my) : Optional.empty();
        List<MapGalaxy.Star> labelled = new ArrayList<>();
        hover.ifPresent(labelled::add);
        for (MapGalaxy.Star s : galaxy.stars()) {
            double r = starRadius(s);
            SpaceDraw.disc(g, gx(s.x()), gy(s.y()), r, s.color(), 0.35f);
            if (s.system().isPresent()) {
                SpaceDraw.rim(g, gx(s.x()), gy(s.y()), r + 1.5, style.ink().line());
            }
            boolean mine = here.isPresent() && s.system().filter(here.get()::equals).isPresent();
            if (mine) {
                SpaceDraw.orbit(g, gx(s.x()), gy(s.y()), r + 4, 0xFFB02020);
                labelled.add(hover.isPresent() ? 1 : 0, s);
            }
        }
        for (MapGalaxy.Star s : galaxy.stars()) {
            if (!labelled.contains(s)) {
                labelled.add(s);
            }
        }
        // names beside the stars, where there is room
        List<int[]> taken = new ArrayList<>();
        for (MapGalaxy.Star s : labelled) {
            Component name = s.title();
            int w = font.width(name);
            int x = (int) (gx(s.x()) + starRadius(s) + 4);
            int y = (int) (gy(s.y()) - font.lineHeight / 2.0);
            int[] box = {x - 1, y - 1, x + w + 1, y + font.lineHeight};
            if (box[0] > view.right || box[2] < view.left || box[1] > view.bottom || box[3] < view.top
                    || taken.stream().anyMatch(t -> t[0] < box[2] && box[0] < t[2] && t[1] < box[3] && box[1] < t[3])) {
                continue;
            }
            taken.add(box);
            g.drawString(font, name, x, y, style.ink().line(), false);
        }
    }

    // ------------------------------------------------------------------ input

    /** Lines for the hover box under the map. */
    List<Component> hover(InkStyle style, double mx, double my) {
        List<Component> lines = new ArrayList<>();
        if (scale == Scale.GALAXY) {
            starAt(mx, my).ifPresent(s -> {
                lines.add(s.title());
                if (s.system().flatMap(MapSystems::byId).isPresent()) {
                    lines.add(Component.translatableWithFallback("map.ringbearer_api.open_system",
                            "Click to open its system"));
                }
            });
            return lines;
        }
        thingAt(style.space(), mx, my).ifPresent(t -> {
            lines.add(t.title());
            if (t.body != null && playerOn(t.body)) {
                lines.add(Component.translatableWithFallback("map.ringbearer_api.here", "(you are here)"));
            }
            if (t.body != null && t.body.dimension().isPresent()) {
                lines.add(Component.translatableWithFallback("map.ringbearer_api.open_body", "Click to open its map"));
            }
        });
        return lines;
    }

    /** A click: in a galaxy, a star opens its system here; in a system, a body's world is returned to be opened. */
    Optional<ResourceKey<Level>> click(InkStyle style, double mx, double my, Runnable used) {
        if (scale == Scale.GALAXY) {
            Optional<MapSystem> s = starAt(mx, my).flatMap(MapGalaxy.Star::system).flatMap(MapSystems::byId);
            if (s.isPresent()) {
                showSystem(s.get());
                used.run();
            }
            return Optional.empty();
        }
        Optional<Thing> t = thingAt(style.space(), mx, my);
        if (t.isPresent() && t.get().body != null && t.get().body.dimension().isPresent()) {
            used.run();
            return t.get().body.dimension();
        }
        return Optional.empty();
    }

    /** Left drag turns and tips the system; right drag, and any drag on the galaxy, moves it. */
    void drag(double dx, double dy, int button) {
        if (scale == Scale.SYSTEM && button == 0) {
            yaw = GlobeCamera.wrap(yaw + dx * TURN_PER_PIXEL);
            pitch = Mth.clamp(pitch + dy * TURN_PER_PIXEL, MIN_PITCH, Math.PI / 2);
        } else {
            pan(dx, dy);
        }
    }

    void pan(double dx, double dy) {
        if (scale == Scale.GALAXY) {
            galaxyPanX += dx;
            galaxyPanY += dy;
        } else {
            panX += dx;
            panY += dy;
        }
    }

    /** Zooms at a screen point; out past the whole system goes to its galaxy. */
    void zoomBy(double by, double sx, double sy) {
        double ox = sx - view.midX();
        double oy = sy - view.midY();
        if (scale == Scale.SYSTEM) {
            double fit = systemFit();
            double want = zoom() * Math.pow(2, by);
            if (want < fit * 0.5 && toGalaxy()) {
                return;
            }
            double old = zoom();
            zoom = Mth.clamp(want, fit * 0.5, fit * 256);
            double k = zoom / old;
            panX = (panX - ox) * k + ox;
            panY = (panY - oy) * k + oy;
        } else {
            double fit = galaxyFit();
            double old = galaxyZoom();
            galaxyZoom = Mth.clamp(old * Math.pow(2, by), fit * 0.5, fit * 64);
            double k = galaxyZoom / old;
            galaxyPanX = (galaxyPanX - ox) * k + ox;
            galaxyPanY = (galaxyPanY - oy) * k + oy;
        }
    }
}
