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
    private static boolean fullscreen;

    private final List<ResourceKey<Level>> dims = new ArrayList<>();
    private ResourceKey<Level> shown;
    private MapAtlas atlas;
    private MapView view;
    private boolean dragging;
    private EditBox naming;
    private int namingX;
    private int namingZ;
    private final List<Widget> widgets = new ArrayList<>();
    private final List<int[]> legendRows = new ArrayList<>();
    private final List<MapLayer> legendLayers = new ArrayList<>();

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
        if (!first) {
            init();
        }
    }

    @Override
    public Component getTitle() {
        return atlas == null ? Component.empty() : atlas.title();
    }

    @Override
    protected void init() {
        layout();
        widgets.clear();
        widgets.add(new Widget("zoom_in", 6, 6, "+", () -> view.zoomAt(1, view.midX(), view.midY())));
        widgets.add(new Widget("zoom_out", 6, 20, "-", () -> view.zoomAt(-1, view.midX(), view.midY())));
        widgets.add(new Widget("fullscreen", 20, 6, "□", () -> {
            fullscreen = !fullscreen;
            layout();
        }));
        widgets.add(new Widget("style", -16, 6, "✎", this::nextStyle));
        if (dims.size() > 1) {
            widgets.add(new Widget("world", -30, 6, "◐", () -> show(dims.get((dims.indexOf(shown) + 1) % dims.size()), false)));
        }
        if (naming != null) {
            addRenderableWidget(naming);
        }
    }

    private void layout() {
        int b = fullscreen ? 0 : BORDER;
        view.window(b, b, width - b, height - b);
    }

    /** The world's style, then each loaded style in turn. */
    private void nextStyle() {
        List<String> order = new ArrayList<>();
        order.add("");
        MapStyles.ids().forEach(id -> order.add(id.toString()));
        int i = order.indexOf(MapClientConfig.STYLE.get());
        MapClientConfig.STYLE.set(order.get((i + 1) % order.size()));
        MapClientConfig.SPEC.save();
    }

    private MapContext context(GuiGraphics g, int mouseX, int mouseY, float pt) {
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
        drawBase(ctx);
        for (MapLayer layer : MapLayers.all()) {
            if (MapLayers.shown(layer) && ctx.rules().shows(layer.id()) && layer.appliesTo(ctx)) {
                layer.draw(ctx);
            }
        }
        g.disableScissor();
        drawLegend(ctx);
        Widget over = drawWidgets(g, mouseX, mouseY);
        if (!fullscreen) {
            Component t = getTitle();
            g.drawString(font, t, width / 2 - font.width(t) / 2, 10, 0xFFF0E0C0, false);
        }
        if (over != null) {
            g.renderTooltip(font, Component.translatableWithFallback("map.ringbearer_api.widget." + over.name(),
                    over.name()), mouseX, mouseY);
        } else if (view.inside(mouseX, mouseY) && naming == null) {
            drawHover(ctx);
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

    /** Layer toggles at the bottom left of the map. */
    private void drawLegend(MapContext ctx) {
        GuiGraphics g = ctx.graphics();
        legendRows.clear();
        legendLayers.clear();
        int x = (int) view.left + 6;
        int y = (int) view.bottom - 6;
        List<MapLayer> layers = new ArrayList<>();
        for (MapLayer l : MapLayers.all()) {
            if (ctx.rules().shows(l.id()) && l.appliesTo(ctx)) {
                layers.add(l);
            }
        }
        int w = 0;
        for (MapLayer l : layers) {
            w = Math.max(w, font.width(l.name()) + 14);
        }
        int h = layers.size() * 11 + 4;
        g.fill(x - 2, y - h, x + w + 2, y, 0xC02A1E14);
        for (int i = 0; i < layers.size(); i++) {
            MapLayer l = layers.get(i);
            int ry = y - h + 3 + i * 11;
            boolean on = MapLayers.shown(l);
            g.fill(x, ry + 1, x + 8, ry + 9, 0xFFF0E0C0);
            g.fill(x + 1, ry + 2, x + 7, ry + 8, 0xFF2A1E14);
            if (on) {
                g.fill(x + 2, ry + 3, x + 6, ry + 7, 0xFFF0E0C0); // ticked
            }
            g.drawString(font, l.name(), x + 12, ry + 1, on ? 0xFFF0E0C0 : 0xFF807060, false);
            legendRows.add(new int[] {x - 2, ry, x + w + 2, ry + 11});
            legendLayers.add(l);
        }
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
            for (int i = 0; i < legendRows.size(); i++) {
                int[] r = legendRows.get(i);
                if (mx >= r[0] && mx < r[2] && my >= r[1] && my < r[3]) {
                    MapLayers.toggle(legendLayers.get(i));
                    click();
                    return true;
                }
            }
            if (view.inside(mx, my)) {
                dragging = true;
                return true;
            }
        }
        if (button == 1 && view.inside(mx, my)) {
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
            view.centerX -= dx / view.scale();
            view.centerZ -= dy / view.scale();
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (scrollY != 0 && naming == null) {
            view.zoomAt(scrollY > 0 ? 0.5 : -0.5, view.inside(mx, my) ? mx : view.midX(), view.inside(mx, my) ? my : view.midY());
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
        if (MapClient.TELEPORT_KEY.matches(keyCode, scanCode) && canTeleport() && view.inside(mx, my)) {
            atlas.teleport(Mth.floor(view.blockX(mx)), Mth.floor(view.blockZ(my)));
            onClose();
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
