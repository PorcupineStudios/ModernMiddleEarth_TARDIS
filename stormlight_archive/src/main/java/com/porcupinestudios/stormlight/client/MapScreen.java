package com.porcupinestudios.stormlight.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.net.MapNet;
import com.porcupinestudios.stormlight.world.RosharMap;
import com.porcupinestudios.stormlight.world.ShadesmarMap;
import com.porcupinestudios.stormlight.world.ShatteredPlains;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * The map of Roshar (or of Shadesmar), built the way the LOTR port's map screen works: fullscreen or framed (30 px
 * border with LOTR's red-to-black frame), zoom in powers of two eased over 300 ms, drag or WASD/arrows to pan, labels
 * fading in and out over their zoom range, the player's head kept inside the window, and under the map the biome and
 * the block x, z under the cursor. Players allowed to (operators, creative) press the Map Teleport key (T) to go to
 * the column under the cursor. Unlike Middle-earth, Roshar loops: the map repeats east and west, and panning goes on
 * round the world. Shadesmar doesn't loop (it is flat, world/ShadesmarMap): its map is drawn once, with the dark
 * between worlds past its edges. The Shattered Plains are drawn from this world's own chasms, which the server sends.
 * <p>
 * Numbers (zoom range, label sizes and zooms, overlay colours) are in {@code assets/stormlight_archive/map/labels.json},
 * written by {@code tools/export_mod_data.py}.
 */
public final class MapScreen extends Screen {
    private static final ResourceLocation SETTINGS = StormlightArchive.id("map/labels.json");
    private static final ResourceLocation PLAINS_TEX = StormlightArchive.id("map/plains_overlay");
    private static final int BORDER = 30;
    private static final int BORDER_COLOR = 0xFFA21100;
    private static final int FRAME = 4;

    /** Kept between openings, like LOTR's. */
    private static Integer zoomPower;
    private static boolean fullscreen;
    private static boolean showLabels = true;
    private static boolean showPlains = true;
    private static Settings settings;
    /** The plains overlay this client has, and for which world. */
    private static MapNet.Plains plains = MapNet.Plains.NONE;
    private static int plainsTextureFor;

    private final MapNet.MapData data;
    /** Which map is shown: the player's realm, or the other one (the realm widget). */
    private int shown;
    private final List<Widget> widgets = new ArrayList<>();
    private float posX;
    private float posZ;
    private float prevPosX;
    private float prevPosZ;
    private float zoomFrom;
    private long zoomStart;
    private float zoomExp;
    private float zoomScale;
    private int x0;
    private int y0;
    private int x1;
    private int y1;
    private boolean dragging;

    record Label(Component name, float x, float z, float scale, float minZoom, float maxZoom, int color, boolean dot) {
    }

    record MapInfo(ResourceLocation texture, int width, int height, List<Label> labels) {
    }

    record Settings(MapInfo roshar, MapInfo shadesmar, int chasm, int low, int high, int core, int rim, int minZoom,
            int maxZoom, int startZoom, float pan, long zoomNanos) {
    }

    private record Widget(String name, int x, int y, String glyph) {
    }

    private MapScreen(MapNet.MapData data) {
        super(Component.translatableWithFallback("screen.stormlight_archive.map.roshar", "Roshar"));
        this.data = data;
        this.shown = data.realm() == MapNet.REALM_SHADESMAR ? MapNet.REALM_SHADESMAR : MapNet.REALM_ROSHAR;
        if (settings == null) {
            settings = loadSettings();
        }
        if (zoomPower == null) {
            zoomPower = settings.startZoom();
        }
        zoomFrom = zoomExp = zoomPower;
        centreOnPlayer();
    }

    /** From the server: open the map, keeping a plains overlay that came with it. */
    public static void open(MapNet.MapData data) {
        if (data.plains().hasCodes()) {
            plains = data.plains();
        }
        Minecraft.getInstance().setScreen(new MapScreen(data));
    }


    private void centreOnPlayer() {
        if (data.realm() == shown) {
            posX = prevPosX = wrapX(data.playerX());
            posZ = prevPosZ = data.playerZ();
        } else {
            MapInfo m = info();
            posX = prevPosX = m.width() / 2f;
            posZ = prevPosZ = m.height() / 2f;
        }
    }

    private MapInfo info() {
        return shown == MapNet.REALM_SHADESMAR ? settings.shadesmar() : settings.roshar();
    }

    @Override
    public Component getTitle() {
        return shown == MapNet.REALM_SHADESMAR
                ? Component.translatableWithFallback("screen.stormlight_archive.map.shadesmar", "Shadesmar")
                : Component.translatableWithFallback("screen.stormlight_archive.map.roshar", "Roshar");
    }

    @Override
    protected void init() {
        setupDimensions();
        widgets.clear();
        widgets.add(new Widget("zoom_in", 6, 6, "+"));
        widgets.add(new Widget("zoom_out", 6, 20, "-"));
        widgets.add(new Widget("fullscreen", 20, 6, "□"));
        widgets.add(new Widget("labels", -16, 6, "A"));
        widgets.add(new Widget("plains", -30, 6, "#"));
        widgets.add(new Widget("realm", -44, 6, "◐"));
    }

    private void setupDimensions() {
        int b = fullscreen ? 0 : BORDER;
        x0 = b;
        y0 = b;
        x1 = width - b;
        y1 = height - b;
    }

    // ------------------------------------------------------------------ settings

    private static Settings loadSettings() {
        JsonObject j;
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(SETTINGS)) {
            j = JsonParser.parseReader(r).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException("Could not read the map settings " + SETTINGS, e);
        }
        JsonObject p = j.getAsJsonObject("plains");
        JsonObject z = j.getAsJsonObject("zoom");
        return new Settings(mapInfo(j.getAsJsonObject("roshar")), mapInfo(j.getAsJsonObject("shadesmar")),
                argb(p, "chasm"), argb(p, "plateau_low"), argb(p, "plateau_high"), argb(p, "core"), argb(p, "rim"),
                z.get("min").getAsInt(), z.get("max").getAsInt(), z.get("start").getAsInt(),
                z.get("pan_pixels_per_tick").getAsFloat(), z.get("zoom_millis").getAsLong() * 1_000_000L);
    }

    private static int argb(JsonObject o, String key) {
        return (int) Long.parseLong(o.get(key).getAsString(), 16);
    }

    private static MapInfo mapInfo(JsonObject o) {
        List<Label> labels = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("labels")) {
            JsonObject l = e.getAsJsonObject();
            labels.add(new Label(Component.literal(l.get("name").getAsString()), l.get("x").getAsFloat(),
                    l.get("z").getAsFloat(), l.get("scale").getAsFloat(), l.get("min_zoom").getAsFloat(),
                    l.get("max_zoom").getAsFloat(), Integer.parseInt(l.get("color").getAsString(), 16),
                    l.get("dot").getAsBoolean()));
        }
        return new MapInfo(ResourceLocation.parse(o.get("texture").getAsString()), o.get("width").getAsInt(),
                o.get("height").getAsInt(), labels);
    }

    // ------------------------------------------------------------------ coordinates

    private void updateZoom() {
        boolean animating = zoomFrom != zoomPower && System.nanoTime() - zoomStart < settings.zoomNanos();
        float t = animating ? (System.nanoTime() - zoomStart) / (float) settings.zoomNanos() : 1;
        float eased = 1 - (1 - t) * (1 - t) * (1 - t);
        zoomExp = zoomFrom + (zoomPower - zoomFrom) * eased;
        zoomScale = (float) Math.pow(2, zoomExp);
    }

    private static float partialTick() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    private float cx() {
        return (x0 + x1) / 2f;
    }

    private float cy() {
        return (y0 + y1) / 2f;
    }

    private boolean inMap(double mx, double my) {
        return mx >= x0 && mx < x1 && my >= y0 && my < y1;
    }

    /** Whether the shown map loops east and west: Roshar does, Shadesmar doesn't. */
    private boolean loops() {
        return shown != MapNet.REALM_SHADESMAR;
    }

    /** A map x brought into the map's one turn (Roshar); Shadesmar's as it is, past its edges included. */
    private float wrapX(float x) {
        if (!loops()) {
            return x;
        }
        int w = info().width();
        return ((x % w) + w) % w;
    }

    /** A map x moved by whole turns of the world to the copy nearest the view's centre (Roshar only). */
    private float nearest(float x, float vx) {
        if (!loops()) {
            return x;
        }
        int w = info().width();
        return x + w * Math.round((vx - x) / w);
    }

    private float screenX(float mapX, float vx) {
        return cx() + (nearest(mapX, vx) - vx) * zoomScale;
    }

    private float screenY(float mapZ, float vz) {
        return cy() + (mapZ - vz) * zoomScale;
    }

    /** Block x, z of a map position in the shown realm (x in the world's first copy east of the seam). */
    private int[] block(float mapX, float mapZ) {
        if (shown == MapNet.REALM_SHADESMAR) {
            ShadesmarMap sm = ShadesmarMap.get();
            return new int[] {Mth.floor(sm.blockX(mapX)), Mth.floor(sm.blockZ(mapZ))};
        }
        // Roshar's map is latitude and longitude; the world is the cube-sphere (world/RosharGlobe)
        double[] b = RosharMap.get().blockAt(mapX, mapZ);
        return new int[] {Mth.floor(b[0]), Mth.floor(b[1])};
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float frameDelta) {
        updateZoom();
        float pt = partialTick();
        float vx = Mth.lerp(pt, prevPosX, posX);
        float vz = Mth.lerp(pt, prevPosZ, posZ);
        g.fill(0, 0, width, height, 0xFF000000);
        if (!fullscreen) {
            g.fill(0, 0, width, height, 0xFF2A1E14);
            for (int l = FRAME - 1; l >= 0; l--) {
                int c = lerpColor(BORDER_COLOR, 0xFF000000, (float) l / (FRAME - 1));
                g.fill(x0 - 1 - l, y0 - 1 - l, x1 + 1 + l, y1 + 1 + l, c);
            }
        }
        g.enableScissor(x0, y0, x1, y1);
        drawMap(g, vx, vz);
        if (showPlains && shown == MapNet.REALM_ROSHAR) {
            drawPlains(g, vx, vz);
        }
        if (showLabels) {
            drawLabels(g, vx, vz);
        }
        drawPlayer(g, vx, vz);
        g.disableScissor();
        Widget over = drawWidgets(g, mouseX, mouseY);
        if (!fullscreen) {
            Component t = getTitle();
            g.drawString(font, t, width / 2 - font.width(t) / 2, 10, 0xFFFFFF, false);
        }
        List<Component> lines = new ArrayList<>();
        Component tp = null;
        if (over == null && inMap(mouseX, mouseY)) {
            tp = hoverLines(lines, vx, vz, mouseX, mouseY);
        } else if (data.realm() == MapNet.REALM_NONE) {
            lines.add(Component.translatableWithFallback("screen.stormlight_archive.map.elsewhere",
                    "You are not on Roshar"));
        }
        drawSubtitles(g, lines);
        if (tp != null) {
            int ty = fullscreen ? y1 - 6 - font.lineHeight : y1 + 7 + (font.lineHeight + 3) / 2;
            g.drawString(font, tp, x1 - font.width(tp) - (fullscreen ? 6 : 0), ty, 0xFFFFFF, false);
        }
        if (over != null) {
            g.renderTooltip(font, Component.translatableWithFallback(
                    "screen.stormlight_archive.map.widget." + over.name(), over.name()), mouseX, mouseY);
        }
    }

    private static int lerpColor(int a, int b, float t) {
        int al = Math.round(((a >>> 24) & 0xFF) + (((b >>> 24) & 0xFF) - ((a >>> 24) & 0xFF)) * t);
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int gr = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return al << 24 | r << 16 | gr << 8 | bl;
    }

    /** The painted map, repeated east and west when the world loops (Roshar); beyond its edges, black. */
    private void drawMap(GuiGraphics g, float vx, float vz) {
        MapInfo m = info();
        ResourceLocation tex = m.texture();
        Minecraft.getInstance().getTextureManager().getTexture(tex).setFilter(true, false);
        float left = vx - (x1 - x0) / 2f / zoomScale;
        float right = vx + (x1 - x0) / 2f / zoomScale;
        int first = loops() ? (int) Math.floor(left / m.width()) : 0;
        int last = loops() ? (int) Math.floor(right / m.width()) : 0;
        for (int k = first; k <= last; k++) {
            float ox = k * m.width();
            quad(g, tex, cx() + (ox - vx) * zoomScale, cy() - vz * zoomScale,
                    cx() + (ox + m.width() - vx) * zoomScale, cy() + (m.height() - vz) * zoomScale, 0, 0, 1, 1, 1f);
        }
    }

    /** This world's Shattered Plains: chasms dark, plateaus lighter the higher they stand. */
    private void drawPlains(GuiGraphics g, float vx, float vz) {
        if (!plains.hasCodes()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (plainsTextureFor != plains.seedHash()) {
            mc.getTextureManager().register(PLAINS_TEX, new DynamicTexture(plainsImage(plains)));
            plainsTextureFor = plains.seedHash();
        }
        mc.getTextureManager().getTexture(PLAINS_TEX).setFilter(false, false);
        RosharMap map = RosharMap.get();
        // the plains are a square in the world; near their middle the map's pixels are near square too
        double[] corner = map.mapAt(plains.originX(), plains.originZ());
        float mx0 = (float) corner[0];
        float mz0 = (float) corner[1];
        float span = (float) plains.size() * plains.cell() / map.blocksPerPixel();
        float sx = screenX(mx0, vx);
        float sy = screenY(mz0, vz);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        quad(g, PLAINS_TEX, sx, sy, sx + span * zoomScale, sy + span * zoomScale, 0, 0, 1, 1, 1f);
        RenderSystem.disableBlend();
    }

    private static NativeImage plainsImage(MapNet.Plains p) {
        int maxTier = 1;
        for (byte b : p.codes()) {
            int c = b & 0xFF;
            if (c >= ShatteredPlains.CODE_PLATEAU && c != ShatteredPlains.CODE_RIM) {
                maxTier = Math.max(maxTier, (c - ShatteredPlains.CODE_PLATEAU) % 16);
            }
        }
        NativeImage img = new NativeImage(p.size(), p.size(), false);
        for (int j = 0; j < p.size(); j++) {
            for (int i = 0; i < p.size(); i++) {
                int c = p.codes()[j * p.size() + i] & 0xFF;
                int argb = switch (c) {
                    case ShatteredPlains.CODE_NONE -> 0;
                    case ShatteredPlains.CODE_CHASM -> settings.chasm();
                    case ShatteredPlains.CODE_CORE -> settings.core();
                    case ShatteredPlains.CODE_RIM -> settings.rim();
                    default -> lerpColor(settings.low(), settings.high(),
                            (c - ShatteredPlains.CODE_PLATEAU) % 16 / (float) maxTier);
                };
                // NativeImage is ABGR
                int abgr = (argb & 0xFF00FF00) | (argb & 0xFF) << 16 | (argb >> 16) & 0xFF;
                img.setPixelRGBA(i, j, abgr);
            }
        }
        return img;
    }

    static void quad(GuiGraphics g, ResourceLocation tex, float qx0, float qy0, float qx1, float qy1,
            float u0, float v0, float u1, float v1, float alpha) {
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(m, qx0, qy0, 0).setUv(u0, v0).setColor(1f, 1f, 1f, alpha);
        b.addVertex(m, qx0, qy1, 0).setUv(u0, v1).setColor(1f, 1f, 1f, alpha);
        b.addVertex(m, qx1, qy1, 0).setUv(u1, v1).setColor(1f, 1f, 1f, alpha);
        b.addVertex(m, qx1, qy0, 0).setUv(u1, v0).setColor(1f, 1f, 1f, alpha);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /**
     * LOTR's labels: scaled with the zoom, brightest in the middle of their zoom range and fading to nothing at both
     * ends. Cities are a dot with their name above, from their first zoom in.
     */
    private void drawLabels(GuiGraphics g, float vx, float vz) {
        RenderSystem.enableBlend();
        for (Label l : info().labels()) {
            float t = (zoomExp - l.minZoom()) / (l.maxZoom() - l.minZoom());
            if (t <= 0 || t >= 1) {
                continue;
            }
            float sx = screenX(l.x(), vx);
            float sy = screenY(l.z(), vz);
            if (sx < x0 - 300 || sx > x1 + 300 || sy < y0 - 300 || sy > y1 + 300) {
                continue;
            }
            if (l.dot()) {
                int a = Mth.clamp((int) (Math.min(1, t * 6) * 255), 4, 255);
                g.fill(Math.round(sx) - 2, Math.round(sy) - 2, Math.round(sx) + 2, Math.round(sy) + 2, a << 24 | 0x3A2412);
                g.fill(Math.round(sx) - 1, Math.round(sy) - 1, Math.round(sx) + 1, Math.round(sy) + 1, a << 24 | 0xE8D2A0);
                float s = l.scale();
                g.pose().pushPose();
                g.pose().translate(sx, sy, 0);
                g.pose().scale(s, s, 1);
                int w = font.width(l.name());
                g.drawString(font, l.name(), -w / 2 + 1, -14 + 1, a << 24, false);
                g.drawString(font, l.name(), -w / 2, -14, a << 24 | l.color(), false);
                g.pose().popPose();
                continue;
            }
            int alpha = Mth.clamp((int) ((0.5f - Math.abs(t - 0.5f)) / 0.5f * 0.8f * 255), 4, 255);
            float s = Mth.clamp(zoomScale * l.scale(), 0.6f, 2.5f);
            g.pose().pushPose();
            g.pose().translate(sx, sy, 0);
            g.pose().scale(s, s, 1);
            int w = font.width(l.name());
            g.drawString(font, l.name(), -w / 2, -font.lineHeight / 2, alpha << 24 | l.color(), true);
            g.pose().popPose();
        }
    }

    /** The player's face (8 px) and hat layer (9 px), kept inside the map window like LOTR's. */
    private void drawPlayer(GuiGraphics g, float vx, float vz) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || data.realm() != shown) {
            return;
        }
        float px = Mth.clamp(screenX(data.playerX(), vx), x0 + 5, x1 - 6) + 0.5f;
        float py = Mth.clamp(screenY(data.playerZ(), vz), y0 + 5, y1 - 6) + 0.5f;
        ResourceLocation skin = mc.player.getSkin().texture();
        RenderSystem.enableBlend();
        g.pose().pushPose();
        g.pose().translate(px - 4, py - 4, 0);
        g.blit(skin, 0, 0, 8, 8, 8, 8, 8, 8, 64, 64);
        g.pose().translate(-0.5f, -0.5f, 0);
        g.pose().scale(9 / 8f, 9 / 8f, 1);
        g.blit(skin, 0, 0, 8, 8, 40, 8, 8, 8, 64, 64);
        g.pose().popPose();
    }

    private Widget drawWidgets(GuiGraphics g, int mouseX, int mouseY) {
        Widget over = null;
        for (Widget w : widgets) {
            int x = widgetX(w);
            int y = y0 + w.y();
            boolean off = switch (w.name()) {
                case "zoom_in" -> zoomPower >= settings.maxZoom();
                case "zoom_out" -> zoomPower <= settings.minZoom();
                case "labels" -> !showLabels;
                case "plains" -> !showPlains;
                default -> false;
            };
            boolean hot = mouseX >= x && mouseX < x + 10 && mouseY >= y && mouseY < y + 10;
            g.fill(x - 1, y - 1, x + 11, y + 11, BORDER_COLOR);
            g.fill(x, y, x + 10, y + 10, hot ? 0xE0503A28 : 0xE02A1E14);
            g.drawCenteredString(font, w.glyph(), x + 5, y + 1, off ? 0xFF807060 : 0xFFF0E0C0);
            if (hot) {
                over = w;
            }
        }
        return over;
    }

    private int widgetX(Widget w) {
        return w.x() < 0 ? x1 + w.x() : x0 + w.x();
    }

    /** Biome and block coordinates under the cursor, and (for those allowed) the teleport hint. */
    private Component hoverLines(List<Component> lines, float vx, float vz, int mouseX, int mouseY) {
        float mapX = wrapX(vx + (mouseX - cx()) / zoomScale);
        float mapZ = vz + (mouseY - cy()) / zoomScale;
        int[] b = block(mapX, mapZ);
        ResourceLocation biome = biomeAt(b[0], b[1]);
        lines.add(Component.translatable("biome." + biome.getNamespace() + "." + biome.getPath().replace('/', '.')));
        lines.add(Component.translatableWithFallback("screen.stormlight_archive.map.coords", "x: %s, z: %s", b[0], b[1]));
        return canTeleportHere() ? Component.translatableWithFallback("screen.stormlight_archive.map.tp",
                "Press '%s' to /tp", SAClient.MAP_TELEPORT_KEY.getTranslatedKeyMessage()) : null;
    }

    private boolean canTeleportHere() {
        return data.canTeleport() && data.realm() == shown;
    }

    private ResourceLocation biomeAt(int bx, int bz) {
        if (shown == MapNet.REALM_SHADESMAR) {
            ShadesmarMap sm = ShadesmarMap.get();
            return sm.entries().get(sm.biomeIndexAt(bx, bz)).biome();
        }
        RosharMap map = RosharMap.get();
        if (plains.hasCodes()) {
            double ux = map.unwrapX(bx);
            int i = (int) Math.floor((ux - plains.originX()) / plains.cell());
            int j = Math.floorDiv(bz - plains.originZ(), plains.cell());
            if (i >= 0 && j >= 0 && i < plains.size() && j < plains.size()) {
                int c = plains.codes()[j * plains.size() + i] & 0xFF;
                if (c != ShatteredPlains.CODE_NONE && c != ShatteredPlains.CODE_RIM) {
                    // kinds as sent: chasm, core, then the plateau kinds
                    int k = c == ShatteredPlains.CODE_CHASM ? 0 : c == ShatteredPlains.CODE_CORE ? 1
                            : 2 + (c - ShatteredPlains.CODE_PLATEAU) / 16;
                    if (k < plains.kinds().size()) {
                        return plains.kinds().get(k);
                    }
                }
            }
        }
        return map.entries().get(map.mapBiomeIndexAt(bx, bz)).biome();
    }

    /** Text lines at the bottom, like LOTR's: in the border under the map, or on a dark band when fullscreen. */
    private void drawSubtitles(GuiGraphics g, List<Component> lines) {
        if (lines.isEmpty()) {
            return;
        }
        int lh = font.lineHeight + (fullscreen ? 1 : 3);
        int top = fullscreen ? y1 - 6 - lines.size() * lh : y1 + 7 + (lines.size() == 1 ? lh / 2 : 0);
        if (fullscreen) {
            int w = 0;
            for (Component c : lines) {
                w = Math.max(w, font.width(c));
            }
            g.fill(width / 2 - w / 2 - 4, top - 3, width / 2 + w / 2 + 4, top + lines.size() * lh + 2, 0xA0000000);
        }
        int mid = (x0 + x1) / 2;
        for (int i = 0; i < lines.size(); i++) {
            Component c = lines.get(i);
            g.drawString(font, c, mid - font.width(c) / 2, top + i * lh, 0xFFFFFF, false);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // the map fills the screen
    }

    // ------------------------------------------------------------------ input

    @Override
    public void tick() {
        prevPosX = posX;
        prevPosZ = posZ;
        long win = Minecraft.getInstance().getWindow().getWindow();
        float step = settings.pan() / (float) Math.pow(2, zoomPower);
        float dx = 0;
        float dz = 0;
        if (key(win, GLFW.GLFW_KEY_A) || key(win, GLFW.GLFW_KEY_LEFT)) {
            dx -= step;
        }
        if (key(win, GLFW.GLFW_KEY_D) || key(win, GLFW.GLFW_KEY_RIGHT)) {
            dx += step;
        }
        if (key(win, GLFW.GLFW_KEY_W) || key(win, GLFW.GLFW_KEY_UP)) {
            dz -= step;
        }
        if (key(win, GLFW.GLFW_KEY_S) || key(win, GLFW.GLFW_KEY_DOWN)) {
            dz += step;
        }
        move(dx, dz);
    }

    private static boolean key(long window, int key) {
        return GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
    }

    /**
     * Pans; on Roshar x goes on round the world (kept within one turn, moving prev with it so nothing jumps), in
     * Shadesmar it stops at the edges.
     */
    private void move(float dx, float dz) {
        posX += dx;
        posZ = Mth.clamp(posZ + dz, 0, info().height());
        if (!loops()) {
            posX = Mth.clamp(posX, 0, info().width());
            prevPosX = Mth.clamp(prevPosX, 0, info().width());
        }
        float wrapped = wrapX(posX);
        prevPosX += wrapped - posX;
        posX = wrapped;
        prevPosZ = Mth.clamp(prevPosZ, 0, info().height());
    }

    private void zoom(int by) {
        int next = Mth.clamp(zoomPower + by, settings.minZoom(), settings.maxZoom());
        if (next != zoomPower) {
            updateZoom();
            zoomFrom = zoomExp;
            zoomStart = System.nanoTime();
            zoomPower = next;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (Widget w : widgets) {
                int x = widgetX(w);
                int y = y0 + w.y();
                if (mouseX >= x && mouseX < x + 10 && mouseY >= y && mouseY < y + 10) {
                    widget(w);
                    return true;
                }
            }
            if (inMap(mouseX, mouseY)) {
                dragging = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void widget(Widget w) {
        switch (w.name()) {
            case "zoom_in" -> zoom(1);
            case "zoom_out" -> zoom(-1);
            case "fullscreen" -> {
                fullscreen = !fullscreen;
                setupDimensions();
            }
            case "labels" -> showLabels = !showLabels;
            case "plains" -> showPlains = !showPlains;
            case "realm" -> {
                shown = shown == MapNet.REALM_SHADESMAR ? MapNet.REALM_ROSHAR : MapNet.REALM_SHADESMAR;
                centreOnPlayer();
            }
            default -> { }
        }
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
                .forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging) {
            updateZoom();
            move((float) (-dragX / zoomScale), (float) (-dragY / zoomScale));
            prevPosX = posX;
            prevPosZ = posZ;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            zoom(scrollY > 0 ? 1 : -1);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        Minecraft mc = Minecraft.getInstance();
        double mx = mc.mouseHandler.xpos() * width / mc.getWindow().getScreenWidth();
        double my = mc.mouseHandler.ypos() * height / mc.getWindow().getScreenHeight();
        if (SAClient.MAP_TELEPORT_KEY.matches(keyCode, scanCode) && canTeleportHere() && inMap(mx, my)) {
            updateZoom();
            float mapX = wrapX(posX + (float) (mx - cx()) / zoomScale);
            float mapZ = posZ + (float) (my - cy()) / zoomScale;
            int[] b = block(mapX, mapZ);
            PacketDistributor.sendToServer(new MapNet.Teleport(b[0], b[1]));
            onClose();
            return true;
        }
        if (com.porcupinestudios.ringbearer.api.client.MapKey.KEY.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
