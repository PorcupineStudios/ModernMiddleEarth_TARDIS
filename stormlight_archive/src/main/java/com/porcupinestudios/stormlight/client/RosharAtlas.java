package com.porcupinestudios.stormlight.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.porcupinestudios.ringbearer.api.client.map.InkMapScreen;
import com.porcupinestudios.ringbearer.api.client.map.MapAtlas;
import com.porcupinestudios.ringbearer.api.client.map.MapGlobe;
import com.porcupinestudios.ringbearer.api.client.map.MapAtlases;
import com.porcupinestudios.ringbearer.api.client.map.MapContext;
import com.porcupinestudios.ringbearer.api.client.map.MapLabel;
import com.porcupinestudios.ringbearer.api.client.map.MapLayer;
import com.porcupinestudios.ringbearer.api.client.map.MapLayers;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.net.MapNet;
import com.porcupinestudios.stormlight.world.Realms;
import com.porcupinestudios.stormlight.world.RosharMap;
import com.porcupinestudios.stormlight.world.ShadesmarMap;
import com.porcupinestudios.stormlight.world.ShatteredPlains;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Roshar's and Shadesmar's painted maps for the API's ink map ({@code client/map}): the sheets and place names from
 * {@code map/labels.json}, lined up with the world by {@link RosharMap} and {@link ShadesmarMap} (Roshar goes on round
 * east and west), the biome under the cursor from the world's map, the Shattered Plains' chasms as a layer, and the
 * map's teleport for those allowed. The server opens it ({@link MapNet.MapData}).
 */
public final class RosharAtlas {
    private static final ResourceLocation SETTINGS = StormlightArchive.id("map/labels.json");
    private static final ResourceLocation PLAINS_TEX = StormlightArchive.id("map/plains_overlay");
    public static final ResourceLocation PLAINS_LAYER = StormlightArchive.id("plains");

    private static Settings settings;
    /** The plains overlay this client has, and for which world. */
    private static MapNet.Plains plains = MapNet.Plains.NONE;
    private static int plainsTextureFor;
    private static boolean canTeleport;

    record Sheet(ResourceLocation texture, int width, int height, List<MapLabel> labels) {
    }

    record Settings(Sheet roshar, Sheet shadesmar, int chasm, int low, int high, int core, int rim, double minZoom,
            double maxZoom, double startZoom) {
    }

    private RosharAtlas() {}

    public static void register() {
        MapAtlases.register(new Atlas(Realms.ROSHAR));
        MapAtlases.register(new Atlas(Realms.SHADESMAR));
        MapLayers.register(new PlainsLayer());
    }

    /** From the server: open the map, keeping a plains overlay that came with it. */
    public static void open(MapNet.MapData data) {
        if (data.plains().hasCodes()) {
            plains = data.plains();
        }
        canTeleport = data.canTeleport();
        InkMapScreen.open(data.realm() == MapNet.REALM_SHADESMAR ? Realms.SHADESMAR : Realms.ROSHAR);
    }

    static Settings settings() {
        if (settings == null) {
            settings = load();
        }
        return settings;
    }

    private static Settings load() {
        JsonObject j;
        try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(SETTINGS)) {
            j = JsonParser.parseReader(r).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalStateException("Could not read the map settings " + SETTINGS, e);
        }
        JsonObject p = j.getAsJsonObject("plains");
        JsonObject z = j.getAsJsonObject("zoom");
        return new Settings(sheet(j.getAsJsonObject("roshar")), sheet(j.getAsJsonObject("shadesmar")),
                argb(p, "chasm"), argb(p, "plateau_low"), argb(p, "plateau_high"), argb(p, "core"), argb(p, "rim"),
                z.get("min").getAsDouble(), z.get("max").getAsDouble(), z.get("start").getAsDouble());
    }

    private static int argb(JsonObject o, String key) {
        return (int) Long.parseLong(o.get(key).getAsString(), 16);
    }

    private static Sheet sheet(JsonObject o) {
        List<MapLabel> labels = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("labels")) {
            JsonObject l = e.getAsJsonObject();
            labels.add(new MapLabel(Component.literal(l.get("name").getAsString()), l.get("x").getAsFloat(),
                    l.get("z").getAsFloat(), l.get("scale").getAsFloat(), l.get("min_zoom").getAsFloat(),
                    l.get("max_zoom").getAsFloat(), Integer.parseInt(l.get("color").getAsString(), 16),
                    l.get("dot").getAsBoolean()));
        }
        return new Sheet(ResourceLocation.parse(o.get("texture").getAsString()), o.get("width").getAsInt(),
                o.get("height").getAsInt(), labels);
    }

    private static int bpp() {
        return RosharMap.get().blocksPerPixel();
    }

    /** Roshar's or Shadesmar's sheet. Zooms in labels.json are per map pixel; the ink map's are per block. */
    private record Atlas(ResourceKey<Level> dimension) implements MapAtlas {
        private boolean shadesmar() {
            return dimension == Realms.SHADESMAR;
        }

        private Sheet sheet() {
            return shadesmar() ? settings().shadesmar() : settings().roshar();
        }

        private double log2bpp() {
            return Math.log(bpp()) / Math.log(2);
        }

        @Override
        public Component title() {
            return shadesmar() ? Component.translatableWithFallback("screen.stormlight_archive.map.shadesmar", "Shadesmar")
                    : Component.translatableWithFallback("screen.stormlight_archive.map.roshar", "Roshar");
        }

        @Override
        public Optional<ResourceLocation> texture() {
            return Optional.of(sheet().texture());
        }

        @Override
        public float width() {
            return sheet().width();
        }

        @Override
        public float height() {
            return sheet().height();
        }

        @Override
        public double blocksPerUnit() {
            return bpp();
        }

        @Override
        public double originX() {
            return shadesmar() ? ShadesmarMap.get().mapX(0) : RosharMap.get().mapX(0);
        }

        @Override
        public double originZ() {
            return shadesmar() ? ShadesmarMap.get().mapZ(0) : RosharMap.get().mapZ(0);
        }

        /** Roshar loops east and west; Shadesmar is flat and stops at its edges (world/ShadesmarMap). */
        @Override
        public boolean wrapX() {
            return !shadesmar();
        }

        /** Roshar's painted map is the whole planet (equirectangular, pole to pole), so it wraps round a globe. */
        @Override
        public Optional<MapGlobe> globe() {
            if (shadesmar()) {
                return MapAtlas.super.globe();
            }
            return Optional.of(new MapGlobe(blockX(0), blockZ(0), width() * blocksPerUnit(), height() * blocksPerUnit(),
                    texture()));
        }

        @Override
        public List<MapLabel> labels() {
            return sheet().labels();
        }

        @Override
        public double minZoom() {
            return settings().minZoom() - log2bpp();
        }

        @Override
        public double maxZoom() {
            return 3;
        }

        @Override
        public double startZoom() {
            return settings().startZoom() - log2bpp();
        }

        @Override
        public Optional<Component> describe(int bx, int bz) {
            ResourceLocation biome = shadesmar() ? shadesmarBiome(bx, bz) : rosharBiome(bx, bz);
            return Optional.of(Component.translatable("biome." + biome.getNamespace() + "."
                    + biome.getPath().replace('/', '.')));
        }

        @Override
        public boolean canTeleport() {
            return canTeleport;
        }

        @Override
        public void teleport(int bx, int bz) {
            PacketDistributor.sendToServer(new MapNet.Teleport(bx, bz));
        }
    }

    private static ResourceLocation shadesmarBiome(int bx, int bz) {
        ShadesmarMap sm = ShadesmarMap.get();
        return sm.entries().get(sm.biomeIndexAt(bx, bz)).biome();
    }

    private static ResourceLocation rosharBiome(int bx, int bz) {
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

    /** This world's Shattered Plains: chasms dark, plateaus lighter the higher they stand. */
    private static final class PlainsLayer implements MapLayer {
        @Override
        public ResourceLocation id() {
            return PLAINS_LAYER;
        }

        @Override
        public Component name() {
            return Component.translatableWithFallback("map.stormlight_archive.layer.plains", "Shattered Plains");
        }

        @Override
        public int order() {
            return 50;
        }

        @Override
        public boolean appliesTo(MapContext ctx) {
            return ctx.dimension() == Realms.ROSHAR && plains.hasCodes();
        }

        @Override
        public void draw(MapContext ctx) {
            Minecraft mc = Minecraft.getInstance();
            if (plainsTextureFor != plains.seedHash()) {
                mc.getTextureManager().register(PLAINS_TEX, new DynamicTexture(image(plains)));
                plainsTextureFor = plains.seedHash();
            }
            mc.getTextureManager().getTexture(PLAINS_TEX).setFilter(false, false);
            double span = (double) plains.size() * plains.cell();
            double sx = ctx.screenX(plains.originX());
            double sy = ctx.screenY(plains.originZ());
            double scale = ctx.view().scale();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            // the plains overlay is a map-scale guide: it fades out as the explored blocks take over
            float alpha = 1 - ctx.style().detail().alpha(ctx.view().zoom()) * 0.85f;
            InkMapScreen.quad(ctx.graphics(), PLAINS_TEX, sx, sy, sx + span * scale, sy + span * scale, 0, 0, 1, 1,
                    alpha, false);
            RenderSystem.disableBlend();
        }
    }

    private static NativeImage image(MapNet.Plains p) {
        Settings s = settings();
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
                    case ShatteredPlains.CODE_CHASM -> s.chasm();
                    case ShatteredPlains.CODE_CORE -> s.core();
                    case ShatteredPlains.CODE_RIM -> s.rim();
                    default -> lerp(s.low(), s.high(), (c - ShatteredPlains.CODE_PLATEAU) % 16 / (float) maxTier);
                };
                // NativeImage is ABGR
                img.setPixelRGBA(i, j, (argb & 0xFF00FF00) | (argb & 0xFF) << 16 | (argb >> 16) & 0xFF);
            }
        }
        return img;
    }

    private static int lerp(int a, int b, float t) {
        int al = Math.round(((a >>> 24) & 0xFF) + (((b >>> 24) & 0xFF) - ((a >>> 24) & 0xFF)) * t);
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int gr = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return al << 24 | r << 16 | gr << 8 | bl;
    }
}
