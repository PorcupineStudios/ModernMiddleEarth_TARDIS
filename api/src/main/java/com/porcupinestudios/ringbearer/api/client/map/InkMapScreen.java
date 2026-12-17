package com.porcupinestudios.ringbearer.api.client.map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.ringbearer.api.client.MapKey;
import com.porcupinestudios.ringbearer.api.map.MapFog;
import com.porcupinestudios.ringbearer.api.map.MapRules;
import com.porcupinestudios.ringbearer.api.map.ink.InkStyle;
import com.porcupinestudios.ringbearer.api.map.ink.MapRegion;
import com.porcupinestudios.ringbearer.api.map.ink.MapView;
import com.porcupinestudios.ringbearer.api.map.ink.GlobeCamera;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * The ink map: the dimension's painted map, the chunks this player has explored drawn block by block in the chosen
 * style, and the layers over them (place names, waypoints, death points, the player, any mod's). Drag or WASD to
 * move, scroll to zoom, right-click to add or remove a waypoint, the legend turns layers on and off. The fog of war
 * comes from the server's {@link MapRules}. Opened by the map key where no mod has its own map, and by mods that hand
 * their map to it (Roshar's).
 */
public class InkMapScreen extends Screen {
    private static final int BORDER = 30;
    private static final int FRAME_COLOR = 0xFF5A3A22;
    private static final float PAN_PIXELS = 12;
    private static final Map<ResourceKey<Level>, double[]> LAST = new HashMap<>();
    private static Boolean fullscreen;

    private final List<ResourceKey<Level>> dims = new ArrayList<>();
    private ResourceKey<Level> shown;
    private MapAtlas atlas;
    private MapView view;
    private boolean dragging;
    /** What the map shows: the flat map, the dimension as a globe, or its star system. */
    enum Mode { FLAT, GLOBE, SYSTEM }
    private Mode mode = Mode.FLAT;
    private GlobeCamera cam;
    private double systemZoom = 1;
    private double systemPanX;
    private double systemPanY;
    private EditBox naming;
    private int namingX;
    private int namingZ;
    private final List<Widget> widgets = new ArrayList<>();

    private record Widget(String name, int x, int y, String glyph, Runnable action) {
    }

    protected InkMapScreen(ResourceKey<Level> dimension) {
        super(Component.empty());
        Minecraft mc = Minecraft.getInstance();
        LinkedHashSet<ResourceKey<Level>> all = new LinkedHashSet<>();
        if (mc.level != null) {
            all.add(mc.level.dimension());
        }
        all.add(dimension);
        for (MapAtlas a : MapAtlases.all()) {
            all.add(a.dimension());
        }
        dims.addAll(all);
        show(dimension, true);
    }

    /** Opens the map of where the player is. */
    public static void openHere() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            open(mc.level.dimension());
        }
    }

    public static void open(ResourceKey<Level> dimension) {
        Minecraft.getInstance().setScreen(new InkMapScreen(dimension));
    }

    private void show(ResourceKey<Level> dimension, boolean first) {
        if (view != null) {
            LAST.put(shown, new double[] {view.centerX, view.centerZ, view.zoom()});
        }
        shown = dimension;
        atlas = MapAtlases.of(dimension);
        mode = Mode.FLAT;
        double[] last = LAST.get(dimension);
        view = new MapView(atlas.minZoom(), atlas.maxZoom(), last != null ? last[2] : atlas.startZoom());
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null && mc.level.dimension() == dimension) {
            view.centerX = mc.player.getX();
            view.centerZ = mc.player.getZ();
        } else if (last != null) {
            view.centerX = last[0];
            view.centerZ = last[1];
        } else if (atlas.texture().isPresent()) {
            view.centerX = atlas.blockX(atlas.width() / 2);
            view.centerZ = atlas.blockZ(atlas.height() / 2);
        }
        if (MapSystems.of(dimension).flatMap(MapSystem::space).filter(dimension::equals).isPresent()) {
            enterSystem();
        }
        if (!first) {
            init();
        }
    }

    @Override
    public Component getTitle() {
        if (atlas == null) {
            return Component.empty();
        }
        if (mode == Mode.SYSTEM) {
            return MapSystems.of(shown).map(MapSystem::title).orElse(atlas.title());
        }
        Optional<MapSystem> sys = MapSystems.of(shown);
        return sys.isPresent() ? sys.get().title().copy().append(" › ").append(atlas.title()) : atlas.title();
    }

    @Override
    protected void init() {
        layout();
        widgets.clear();
        widgets.add(new Widget("zoom_in", 6, 6, "+", () -> zoomBy(1, view.midX(), view.midY())));
        widgets.add(new Widget("zoom_out", 6, 20, "-", () -> zoomBy(-1, view.midX(), view.midY())));
        widgets.add(new Widget("up", 6, 34, "▲", this::up));
        widgets.add(new Widget("fullscreen", 20, 6, "□", () -> {
            fullscreen = !fullscreen;
            layout();
        }));
        widgets.add(new Widget("options", -16, 6, "⚙", () -> Minecraft.getInstance().setScreen(new InkMapOptionsScreen(this))));
        if (dims.size() > 1) {
            widgets.add(new Widget("world", -30, 6, "◐", () -> show(dims.get((dims.indexOf(shown) + 1) % dims.size()), false)));
        }
        if (naming != null) {
            addRenderableWidget(naming);
        }
    }

    /** The options changed the default: use it from the next layout. */
    static void resetFullscreen() {
        fullscreen = null;
    }

    private void layout() {
        if (fullscreen == null) {
            fullscreen = MapClientConfig.FULLSCREEN.get();
        }
        int b = fullscreen ? 0 : BORDER;
        view.window(b, b, width - b, height - b);
    }

    MapContext context(GuiGraphics g, int mouseX, int mouseY, float pt) {
        ResourceLocation styleId = MapStyles.chosen(atlas);
        return new MapContext(g, font, view, shown, atlas, styleId, MapStyles.get(styleId), MapStyles.json(styleId),
                MapClient.rules(), pt, mouseX, mouseY);
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        MapStore.drain();
        MapContext ctx = context(g, mouseX, mouseY, pt);
        g.fill(0, 0, width, height, 0xFF000000);
        if (!fullscreen) {
            g.fill(0, 0, width, height, 0xFF2A1E14);
            for (int l = 3; l >= 0; l--) {
                g.fill((int) view.left - 1 - l, (int) view.top - 1 - l, (int) view.right + 1 + l, (int) view.bottom + 1 + l,
                        lerp(FRAME_COLOR, 0xFF000000, l / 3f));
            }
        }
        g.enableScissor((int) view.left, (int) view.top, (int) view.right, (int) view.bottom);
        if (mode == Mode.GLOBE) {
            drawGlobe(ctx);
        } else if (mode == Mode.SYSTEM) {
            drawSystem(ctx);
        } else {
            drawBase(ctx);
            for (MapLayer layer : MapLayers.all()) {
                if (MapLayers.shown(layer) && ctx.rules().shows(layer.id()) && layer.appliesTo(ctx)) {
                    layer.draw(ctx);
                }
            }
        }
        g.disableScissor();
        Widget over = drawWidgets(g, mouseX, mouseY);
        if (!fullscreen) {
            Component t = getTitle();
            g.drawString(font, t, width / 2 - font.width(t) / 2, 10, 0xFFF0E0C0, false);
        }
        if (over != null) {
            g.renderTooltip(font, Component.translatableWithFallback("map.ringbearer_api.widget." + over.name(),
                    over.name()), mouseX, mouseY);
        } else if (view.inside(mouseX, mouseY) && naming == null && MapClientConfig.SHOW_CURSOR_INFO.get()) {
            if (mode == Mode.FLAT) {
                drawHover(ctx);
            } else {
                drawSpaceHover(ctx);
            }
        }
        super.render(g, mouseX, mouseY, pt);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // the map fills the screen
    }

    /** Paper or the painted map, the fog, and the explored tiles. */
    private void drawBase(MapContext ctx) {
        GuiGraphics g = ctx.graphics();
        InkStyle style = ctx.style();
        MapFog fog = ctx.rules().effectiveFog();
        boolean full = fog == MapFog.FULL;
        g.fill((int) view.left, (int) view.top, (int) view.right, (int) view.bottom,
                full ? style.ink().fog() : style.paper().color());
        if (!full) {
            drawAtlas(ctx, null);
        }
        MapStore store = MapStore.current();
        if (store == null) {
            return;
        }
        MapStore.Dim dim = store.dim(shown);
        double scale = view.scale();
        double[] b = view.bounds();
        float tileAlpha = atlas.texture().isPresent() ? style.detail().alpha(view.zoom()) : 1;
        boolean small = scale < 0.25;
        int size = MapRegion.SIZE;
        for (long key : new ArrayList<>(dim.known())) {
            int rx = MapRegion.keyX(key);
            int rz = MapRegion.keyZ(key);
            double sx0 = ctx.screenX(rx * (double) size);
            double sy0 = ctx.screenY(rz * (double) size);
            double sx1 = sx0 + size * scale;
            double sy1 = sy0 + size * scale;
            if (sx1 < view.left || sx0 > view.right || sy1 < view.top || sy0 > view.bottom) {
                continue;
            }
            MapRegion region = dim.get(rx, rz);
            if (region == null) {
                continue;
            }
            if (full) {
                drawAtlas(ctx, new double[] {sx0, sy0, sx1, sy1, rx * (double) size, rz * (double) size});
            }
            if (tileAlpha > 0) {
                MapTiles.Tile tile = MapTiles.get(shown, region, ctx.styleId(), !small, dim);
                ResourceLocation tex = tile.texture(small);
                if (tex == null) {
                    tex = tile.texture(!small);
                }
                if (tex != null) {
                    RenderSystem.enableBlend();
                    RenderSystem.defaultBlendFunc();
                    quad(g, tex, sx0, sy0, sx1, sy1, 0, 0, 1, 1, tileAlpha, false);
                }
            }
            if (full) {
                ResourceLocation mask = MapTiles.mask(shown, region, style.ink().fog());
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                quad(g, mask, sx0, sy0, sx1, sy1, 0, 0, 1, 1, 1, false);
            }
        }
        RenderSystem.disableBlend();
    }

    /**
     * The painted map, repeated east and west if the world wraps. With {@code clip} (screen x0, y0, x1, y1 and the
     * region's west and north block) only that region's part, for full fog.
     */
    private void drawAtlas(MapContext ctx, double[] clip) {
        Optional<ResourceLocation> tex = atlas.texture();
        if (tex.isEmpty()) {
            if (clip != null) {
                ctx.graphics().fill((int) Math.floor(clip[0]), (int) Math.floor(clip[1]), (int) Math.ceil(clip[2]),
                        (int) Math.ceil(clip[3]), ctx.style().paper().color());
            }
            return;
        }
        Minecraft.getInstance().getTextureManager().getTexture(tex.get()).setFilter(true, false);
        double bx0 = atlas.blockX(0);
        double bz0 = atlas.blockZ(0);
        double bx1 = atlas.blockX(atlas.width());
        double bz1 = atlas.blockZ(atlas.height());
        if (clip != null) {
            double size = MapRegion.SIZE;
            double ux0 = atlas.unitX(clip[4]);
            double uz0 = atlas.unitZ(clip[5]);
            double ux1 = atlas.unitX(clip[4] + size);
            double uz1 = atlas.unitZ(clip[5] + size);
            if (atlas.wrapX()) {
                double k = Math.floor(ux0 / atlas.width()) * atlas.width();
                ux0 -= k;
                ux1 -= k;
            }
            ctx.graphics().fill((int) Math.floor(clip[0]), (int) Math.floor(clip[1]), (int) Math.ceil(clip[2]),
                    (int) Math.ceil(clip[3]), ctx.style().paper().color());
            quad(ctx.graphics(), tex.get(), clip[0], clip[1], clip[2], clip[3], (float) (ux0 / atlas.width()),
                    (float) (uz0 / atlas.height()), (float) (ux1 / atlas.width()), (float) (uz1 / atlas.height()), 1, true);
            return;
        }
        double p = atlas.period();
        int first = 0;
        int last = 0;
        if (p > 0) {
            double[] b = view.bounds();
            first = (int) Math.floor((b[0] - bx0) / p);
            last = (int) Math.floor((b[2] - bx0) / p);
        }
        for (int k = first; k <= last; k++) {
            quad(ctx.graphics(), tex.get(), view.screenX(bx0 + k * p), view.screenY(bz0), view.screenX(bx1 + k * p),
                    view.screenY(bz1), 0, 0, 1, 1, 1, false);
        }
    }

    /** A textured quad; with {@code clampUv} the UVs are kept inside the texture. */
    public static void quad(GuiGraphics g, ResourceLocation tex, double x0, double y0, double x1, double y1, float u0, float v0,
            float u1, float v1, float alpha, boolean clampUv) {
        if (clampUv) {
            u0 = Mth.clamp(u0, 0, 1);
            u1 = Mth.clamp(u1, 0, 1);
            v0 = Mth.clamp(v0, 0, 1);
            v1 = Mth.clamp(v1, 0, 1);
        }
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(m, (float) x0, (float) y0, 0).setUv(u0, v0).setColor(1f, 1f, 1f, alpha);
        b.addVertex(m, (float) x0, (float) y1, 0).setUv(u0, v1).setColor(1f, 1f, 1f, alpha);
        b.addVertex(m, (float) x1, (float) y1, 0).setUv(u1, v1).setColor(1f, 1f, 1f, alpha);
        b.addVertex(m, (float) x1, (float) y0, 0).setUv(u1, v0).setColor(1f, 1f, 1f, alpha);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private Widget drawWidgets(GuiGraphics g, int mouseX, int mouseY) {
        Widget over = null;
        for (Widget w : widgets) {
            int x = widgetX(w);
            int y = (int) view.top + w.y();
            boolean hot = mouseX >= x && mouseX < x + 10 && mouseY >= y && mouseY < y + 10;
            g.fill(x - 1, y - 1, x + 11, y + 11, FRAME_COLOR);
            g.fill(x, y, x + 10, y + 10, hot ? 0xE0503A28 : 0xE02A1E14);
            g.drawCenteredString(font, w.glyph(), x + 5, y + 1, 0xFFF0E0C0);
            if (hot) {
                over = w;
            }
        }
        return over;
    }

    private int widgetX(Widget w) {
        return (int) (w.x() < 0 ? view.right + w.x() : view.left + w.x());
    }

    /** Under the cursor: the biome, the block's coordinates, what layers have there, the teleport hint. */
    // ------------------------------------------------------------------ globe and star system

    /** The globe radius that fits the window. */
    private double fitRadius() {
        return 0.42 * Math.min(view.right - view.left, view.bottom - view.top);
    }

    /** Zooms the way the mode zooms: past the flat map's widest zoom to the globe, past the globe to the system. */
    private void zoomBy(double by, double sx, double sy) {
        if (mode == Mode.FLAT) {
            if (by < 0 && view.zoom() <= view.minZoom + 1e-6 && atlas.globe().isPresent()) {
                enterGlobe(view.centerX, view.centerZ, fitRadius() * 2.5);
                return;
            }
            if (by < 0 && view.zoom() <= view.minZoom + 1e-6 && MapSystems.of(shown).isPresent()) {
                enterSystem();
                return;
            }
            view.zoomAt(by, sx, sy);
        } else if (mode == Mode.GLOBE) {
            double fit = fitRadius();
            cam.radius *= Math.pow(2, by);
            if (cam.radius > fit * 3) {
                MapGlobe globe = atlas.globe().orElseThrow();
                mode = Mode.FLAT;
                view.zoom(view.minZoom);
                view.centerX = globe.x(cam.lon);
                view.centerZ = globe.z(cam.lat);
            } else if (cam.radius < fit * 0.55) {
                if (MapSystems.of(shown).isPresent()) {
                    enterSystem();
                } else {
                    cam.radius = fit * 0.55;
                }
            }
        } else {
            double fit = systemFit();
            double old = systemZoom();
            systemZoom = Mth.clamp(systemZoom * Math.pow(2, by), fit * 0.5, fit * 256);
            double k = systemZoom / old;
            systemPanX = (systemPanX - (sx - view.midX())) * k + (sx - view.midX());
            systemPanY = (systemPanY - (sy - view.midY())) * k + (sy - view.midY());
        }
    }

    /** One level out: flat map to globe, globe to system. */
    private void up() {
        if (mode == Mode.FLAT && atlas.globe().isPresent()) {
            enterGlobe(view.centerX, view.centerZ, fitRadius());
        } else if (mode != Mode.SYSTEM && MapSystems.of(shown).isPresent()) {
            enterSystem();
        }
    }

    private void enterGlobe(double blockX, double blockZ, double radius) {
        MapGlobe globe = atlas.globe().orElseThrow();
        cam = new GlobeCamera(globe.lon(blockX), GlobeCamera.clampLat(globe.lat(blockZ)), radius);
        mode = Mode.GLOBE;
    }

    private void enterSystem() {
        mode = Mode.SYSTEM;
        systemZoom = 0;
        systemPanX = 0;
        systemPanY = 0;
    }

    /** Opens a body of the system: its globe if it has one, else its map. */
    private void enterBody(ResourceKey<Level> dimension) {
        show(dimension, false);
        Minecraft mc = Minecraft.getInstance();
        boolean here = mc.player != null && mc.level != null && mc.level.dimension() == dimension;
        if (atlas.globe().isPresent()) {
            MapGlobe g = atlas.globe().get();
            enterGlobe(here ? mc.player.getX() : g.x(0), here ? mc.player.getZ() : g.z(0), fitRadius());
        }
    }

    private void panSpace(double dx, double dy) {
        if (mode == Mode.GLOBE) {
            cam.drag(dx, dy);
        } else {
            systemPanX += dx;
            systemPanY += dy;
        }
    }

    /** Pixels per system unit that fit the whole system in the window. */
    private double systemFit() {
        MapSystem sys = MapSystems.of(shown).orElse(null);
        double extent = 1;
        if (sys != null) {
            for (MapSystem.Star s : sys.stars()) {
                extent = Math.max(extent, Math.hypot(s.x(), s.z()) + s.radius());
            }
            for (MapSystem.Body b : sys.bodies()) {
                double[] c = sys.orbitCenter(b, 0);
                double[] p = sys.position(b, 0);
                extent = Math.max(extent, Math.hypot(c[0], c[1]) + Math.hypot(p[0] - c[0], p[1] - c[1]) + b.radius());
            }
        }
        return 0.45 * Math.min(view.right - view.left, view.bottom - view.top) / extent;
    }

    private static double day() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getDayTime() / 24000.0;
    }

    /** Pixels per system unit; 0 until the window is laid out means fit the system. */
    private double systemZoom() {
        if (systemZoom <= 0) {
            systemZoom = systemFit();
        }
        return systemZoom;
    }

    private double sysX(double x) {
        return view.midX() + systemPanX + x * systemZoom();
    }

    private double sysY(double z) {
        return view.midY() + systemPanY + z * systemZoom();
    }

    /** The texture a globe wears: its own picture, else the dimension's painted map. */
    private static ResourceLocation globeTexture(MapAtlas a, MapGlobe globe) {
        return globe.texture().or(a::texture).orElse(null);
    }

    private void drawGlobe(MapContext ctx) {
        GuiGraphics g = ctx.graphics();
        InkStyle style = ctx.style();
        InkStyle.Space space = style.space();
        g.fill((int) view.left, (int) view.top, (int) view.right, (int) view.bottom, space.sky());
        MapGlobe globe = atlas.globe().orElseThrow();
        cam.centerX = view.midX();
        cam.centerY = view.midY();
        boolean fogged = ctx.rules().effectiveFog() == MapFog.FULL;
        ResourceLocation tex = fogged ? null : globeTexture(atlas, globe);
        double[] light = {-0.45, 0.5, 0.74};
        SpaceDraw.globe(g, cam, tex, fogged ? style.ink().fog() : style.paper().color(), light, space.ambient());
        SpaceDraw.graticule(g, cam, style.ink().line(), space.graticule());
        SpaceDraw.rim(g, cam.centerX, cam.centerY, cam.radius, style.ink().line());
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null && mc.level.dimension() == shown) {
            double[] p = cam.project(globe.lon(mc.player.getX()), globe.lat(mc.player.getZ()));
            if (p[2] > 0) {
                SpaceDraw.disc(g, p[0], p[1], 2.5, 0xFFB02020, 0.5f);
            }
        }
    }

    private void drawSystem(MapContext ctx) {
        GuiGraphics g = ctx.graphics();
        InkStyle style = ctx.style();
        InkStyle.Space space = style.space();
        g.fill((int) view.left, (int) view.top, (int) view.right, (int) view.bottom, space.sky());
        MapSystem sys = MapSystems.of(shown).orElse(null);
        if (sys == null) {
            return;
        }
        double day = day();
        for (MapSystem.Body b : sys.bodies()) {
            double[] c = sys.orbitCenter(b, day);
            double[] p = sys.position(b, day);
            double r = Math.hypot(p[0] - c[0], p[1] - c[1]) * systemZoom();
            if (r > 2) {
                SpaceDraw.orbit(g, sysX(c[0]), sysY(c[1]), r, space.orbit());
            }
        }
        double starX = 0;
        double starZ = 0;
        for (MapSystem.Star s : sys.stars()) {
            SpaceDraw.disc(g, sysX(s.x()), sysY(s.z()), Math.max(s.radius() * systemZoom(), space.minBody() * 1.4),
                    s.color(), 0.45f);
            starX = s.x();
            starZ = s.z();
        }
        if (!sys.stars().isEmpty()) {
            starX = sys.stars().get(0).x();
            starZ = sys.stars().get(0).z();
        }
        Minecraft mc = Minecraft.getInstance();
        double spin = (System.nanoTime() / 1e9) * 0.15;
        // labels after the bodies, the player's world first, each only where it has room (moons show as you zoom in)
        List<Object[]> labels = new ArrayList<>();
        for (MapSystem.Body b : sys.bodies()) {
            double[] p = sys.position(b, day);
            double sx = sysX(p[0]);
            double sy = sysY(p[1]);
            double r = Math.max(b.radius() * systemZoom(), space.minBody());
            double lx = starX - p[0];
            double lz = starZ - p[1];
            double len = Math.max(1e-6, Math.hypot(lx, lz));
            double[] light = {lx / len * 0.95, -lz / len * 0.95, 0.3};
            GlobeCamera c = new GlobeCamera(spin, 0.35, r);
            c.centerX = sx;
            c.centerY = sy;
            ResourceLocation tex = b.texture().orElse(null);
            if (tex == null && b.dimension().isPresent()) {
                MapAtlas a = MapAtlases.of(b.dimension().get());
                tex = a.globe().map(gl -> globeTexture(a, gl)).orElse(null);
            }
            SpaceDraw.globe(g, c, tex, b.color(), light, space.ambient());
            SpaceDraw.rim(g, sx, sy, r, style.ink().line());
            boolean here = mc.level != null && b.dimension().filter(d -> d == mc.level.dimension()).isPresent();
            if (here) {
                SpaceDraw.orbit(g, sx, sy, r + 3, 0xFFB02020);
            }
            Object[] label = {b.title(), sx, sy + r + 3};
            if (here) {
                labels.add(0, label);
            } else {
                labels.add(label);
            }
        }
        List<int[]> taken = new ArrayList<>();
        for (Object[] l : labels) {
            Component name = (Component) l[0];
            int w = font.width(name);
            int x = (int) ((double) l[1] - w / 2.0);
            int y = (int) (double) l[2];
            int[] box = {x - 2, y - 1, x + w + 2, y + font.lineHeight + 1};
            if (taken.stream().anyMatch(t -> t[0] < box[2] && box[0] < t[2] && t[1] < box[3] && box[1] < t[3])) {
                continue;
            }
            taken.add(box);
            g.drawString(font, name, x, y, style.ink().line(), false);
        }
    }

    /** The body under a screen point in the system view. */
    private Optional<MapSystem.Body> bodyAt(double mx, double my) {
        MapSystem sys = MapSystems.of(shown).orElse(null);
        if (sys == null) {
            return Optional.empty();
        }
        double minBody = MapStyles.get(MapStyles.chosen(atlas)).space().minBody();
        double day = day();
        MapSystem.Body best = null;
        double bestD = Double.MAX_VALUE;
        for (MapSystem.Body b : sys.bodies()) {
            double[] p = sys.position(b, day);
            double d = Math.hypot(mx - sysX(p[0]), my - sysY(p[1]));
            double r = Math.max(b.radius() * systemZoom(), minBody) + 4;
            if (d <= r && d < bestD) {
                best = b;
                bestD = d;
            }
        }
        return Optional.ofNullable(best);
    }

    private void drawSpaceHover(MapContext ctx) {
        List<Component> lines = new ArrayList<>();
        if (mode == Mode.GLOBE) {
            double[] ll = cam.unproject(ctx.mouseX(), ctx.mouseY());
            if (ll == null) {
                return;
            }
            MapGlobe globe = atlas.globe().orElseThrow();
            int bx = Mth.floor(globe.x(ll[0]));
            int bz = Mth.floor(globe.z(ll[1]));
            if (ctx.rules().effectiveFog() != MapFog.FULL) {
                atlas.describe(bx, bz).ifPresent(lines::add);
            }
            lines.add(Component.translatableWithFallback("map.ringbearer_api.coords", "x %s, z %s", bx, bz));
        } else {
            Optional<MapSystem.Body> b = bodyAt(ctx.mouseX(), ctx.mouseY());
            if (b.isEmpty()) {
                return;
            }
            lines.add(b.get().title());
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && b.get().dimension().filter(d -> d == mc.level.dimension()).isPresent()) {
                lines.add(Component.translatableWithFallback("map.ringbearer_api.here", "(you are here)"));
            }
            if (b.get().dimension().isPresent()) {
                lines.add(Component.translatableWithFallback("map.ringbearer_api.open_body", "Click to open its map"));
            }
        }
        hoverBox(ctx, lines);
    }

    private void drawHover(MapContext ctx) {
        int bx = Mth.floor(view.blockX(ctx.mouseX()));
        int bz = Mth.floor(view.blockZ(ctx.mouseY()));
        List<Component> lines = new ArrayList<>();
        MapStore store = MapStore.current();
        MapRegion r = store == null ? null : store.dim(shown).peek(MapRegion.key(bx >> MapRegion.SHIFT, bz >> MapRegion.SHIFT));
        int lx = bx & (MapRegion.SIZE - 1);
        int lz = bz & (MapRegion.SIZE - 1);
        boolean known = r != null && r.explored(lx >> 4, lz >> 4) && r.height(lx, lz) != MapRegion.UNKNOWN;
        boolean fogged = ctx.rules().effectiveFog() == MapFog.FULL && !known;
        if (known && r.biome(lx, lz) != null) {
            ResourceLocation biome = r.biome(lx, lz);
            lines.add(Component.translatable("biome." + biome.getNamespace() + "." + biome.getPath().replace('/', '.')));
        } else if (!fogged) {
            atlas.describe(bx, bz).ifPresent(lines::add);
        }
        lines.add(known ? Component.translatableWithFallback("map.ringbearer_api.coords_y", "x %s, y %s, z %s", bx,
                r.height(lx, lz), bz) : Component.translatableWithFallback("map.ringbearer_api.coords", "x %s, z %s", bx, bz));
        for (MapLayer layer : MapLayers.all()) {
            if (MapLayers.shown(layer) && ctx.rules().shows(layer.id()) && layer.appliesTo(ctx)) {
                layer.hover(ctx, bx + 0.5, bz + 0.5).ifPresent(lines::add);
            }
        }
        if (canTeleport()) {
            lines.add(Component.translatableWithFallback("map.ringbearer_api.tp", "Press '%s' to teleport here",
                    MapClient.TELEPORT_KEY.getTranslatedKeyMessage()));
        }
        hoverBox(ctx, lines);
    }

    private void hoverBox(MapContext ctx, List<Component> lines) {
        int lh = font.lineHeight + 2;
        int top = fullscreen ? (int) view.bottom - 6 - lines.size() * lh : (int) view.bottom + 4;
        if (!fullscreen && lines.size() > 2) {
            top = (int) view.bottom + 4 - (lines.size() - 2) * lh;
        }
        int w = 0;
        for (Component c : lines) {
            w = Math.max(w, font.width(c));
        }
        int mid = (int) view.midX();
        ctx.graphics().fill(mid - w / 2 - 4, top - 2, mid + w / 2 + 4, top + lines.size() * lh, 0xA0000000);
        for (int i = 0; i < lines.size(); i++) {
            Component c = lines.get(i);
            ctx.graphics().drawString(font, c, mid - font.width(c) / 2, top + i * lh, 0xFFFFFF, false);
        }
    }

    private boolean canTeleport() {
        Minecraft mc = Minecraft.getInstance();
        return atlas.canTeleport() && mc.level != null && mc.level.dimension() == shown;
    }

    private static int lerp(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int gr = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return 0xFF000000 | r << 16 | gr << 8 | bl;
    }

    // ------------------------------------------------------------------ input

    @Override
    public void tick() {
        MapStore.drain();
        if (naming != null) {
            return;
        }
        long win = Minecraft.getInstance().getWindow().getWindow();
        if (mode != Mode.FLAT) {
            double dx = (key(win, GLFW.GLFW_KEY_D) || key(win, GLFW.GLFW_KEY_RIGHT) ? 1 : 0)
                    - (key(win, GLFW.GLFW_KEY_A) || key(win, GLFW.GLFW_KEY_LEFT) ? 1 : 0);
            double dy = (key(win, GLFW.GLFW_KEY_S) || key(win, GLFW.GLFW_KEY_DOWN) ? 1 : 0)
                    - (key(win, GLFW.GLFW_KEY_W) || key(win, GLFW.GLFW_KEY_UP) ? 1 : 0);
            panSpace(-dx * PAN_PIXELS, -dy * PAN_PIXELS);
            return;
        }
        double step = PAN_PIXELS / view.scale();
        if (key(win, GLFW.GLFW_KEY_A) || key(win, GLFW.GLFW_KEY_LEFT)) {
            view.centerX -= step;
        }
        if (key(win, GLFW.GLFW_KEY_D) || key(win, GLFW.GLFW_KEY_RIGHT)) {
            view.centerX += step;
        }
        if (key(win, GLFW.GLFW_KEY_W) || key(win, GLFW.GLFW_KEY_UP)) {
            view.centerZ -= step;
        }
        if (key(win, GLFW.GLFW_KEY_S) || key(win, GLFW.GLFW_KEY_DOWN)) {
            view.centerZ += step;
        }
    }

    private static boolean key(long window, int key) {
        return GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (naming != null) {
            return super.mouseClicked(mx, my, button);
        }
        if (button == 0) {
            for (Widget w : widgets) {
                int x = widgetX(w);
                int y = (int) view.top + w.y();
                if (mx >= x && mx < x + 10 && my >= y && my < y + 10) {
                    w.action().run();
                    click();
                    return true;
                }
            }
            if (mode == Mode.SYSTEM && view.inside(mx, my)) {
                Optional<MapSystem.Body> b = bodyAt(mx, my);
                if (b.isPresent() && b.get().dimension().isPresent()) {
                    enterBody(b.get().dimension().get());
                    click();
                    return true;
                }
            }
            if (view.inside(mx, my)) {
                dragging = true;
                return true;
            }
        }
        if (button == 1 && view.inside(mx, my) && mode == Mode.FLAT) {
            MapContext ctx = context(null, (int) mx, (int) my, 0);
            Optional<Waypoints.Point> on = BuiltinLayers.near(ctx, Waypoints.Kind.WAYPOINT)
                    .or(() -> BuiltinLayers.near(ctx, Waypoints.Kind.DEATH));
            if (on.isPresent()) {
                Waypoints.remove(on.get());
            } else {
                startNaming(Mth.floor(view.blockX(mx)), Mth.floor(view.blockZ(my)));
            }
            click();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private void startNaming(int bx, int bz) {
        namingX = bx;
        namingZ = bz;
        naming = new EditBox(font, (int) view.midX() - 80, (int) view.midY() - 10, 160, 20,
                Component.translatableWithFallback("map.ringbearer_api.waypoint_name", "Waypoint name"));
        naming.setHint(Component.translatableWithFallback("map.ringbearer_api.waypoint_hint", "Name, then Enter"));
        naming.setMaxLength(40);
        addRenderableWidget(naming);
        setFocused(naming);
        naming.setFocused(true);
    }

    private void finishNaming(boolean keep) {
        if (keep) {
            MapStore store = MapStore.current();
            MapRegion r = store == null ? null : store.dim(shown).peek(MapRegion.key(namingX >> MapRegion.SHIFT, namingZ >> MapRegion.SHIFT));
            int lx = namingX & (MapRegion.SIZE - 1);
            int lz = namingZ & (MapRegion.SIZE - 1);
            Minecraft mc = Minecraft.getInstance();
            int y = r != null && r.height(lx, lz) != MapRegion.UNKNOWN ? r.height(lx, lz) + 1
                    : mc.player != null ? mc.player.getBlockY() : 64;
            int[] colors = {0xFFB0302A, 0xFF2A5AB0, 0xFF2A8A3A, 0xFFC08A20, 0xFF7A3AA0};
            int color = colors[Waypoints.all().size() % colors.length];
            Waypoints.add(new Waypoints.Point(naming.getValue().trim(), shown.location(), namingX, y, namingZ, color,
                    Waypoints.Kind.WAYPOINT, System.currentTimeMillis()));
        }
        removeWidget(naming);
        naming = null;
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
                .forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            if (mode != Mode.FLAT) {
                panSpace(dx, dy);
                return true;
            }
            view.centerX -= dx / view.scale();
            view.centerZ -= dy / view.scale();
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (scrollY != 0 && naming == null) {
            zoomBy(scrollY > 0 ? 0.5 : -0.5, view.inside(mx, my) ? mx : view.midX(), view.inside(mx, my) ? my : view.midY());
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (naming != null) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                finishNaming(true);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                finishNaming(false);
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        Minecraft mc = Minecraft.getInstance();
        double mx = mc.mouseHandler.xpos() * width / mc.getWindow().getScreenWidth();
        double my = mc.mouseHandler.ypos() * height / mc.getWindow().getScreenHeight();
        if (MapClient.TELEPORT_KEY.matches(keyCode, scanCode) && mode == Mode.FLAT && canTeleport() && view.inside(mx, my)) {
            atlas.teleport(Mth.floor(view.blockX(mx)), Mth.floor(view.blockZ(my)));
            onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_O) {
            Minecraft.getInstance().setScreen(new InkMapOptionsScreen(this));
            return true;
        }
        if (MapKey.KEY.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void removed() {
        LAST.put(shown, new double[] {view.centerX, view.centerZ, view.zoom()});
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
