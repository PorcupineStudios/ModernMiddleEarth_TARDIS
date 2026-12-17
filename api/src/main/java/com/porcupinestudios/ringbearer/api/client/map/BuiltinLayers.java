package com.porcupinestudios.ringbearer.api.client.map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The layers every map has: place names, waypoints, death points and the player. */
final class BuiltinLayers {
    static final ResourceLocation LABELS = RingBearerApi.id("labels");
    static final ResourceLocation WAYPOINTS = RingBearerApi.id("waypoints");
    static final ResourceLocation DEATHS = RingBearerApi.id("deaths");
    static final ResourceLocation PLAYER = RingBearerApi.id("player");

    private BuiltinLayers() {}

    static void register() {
        MapLayers.register(new Simple(LABELS, 100, BuiltinLayers::labels) {
            @Override
            public boolean appliesTo(MapContext ctx) {
                return !ctx.atlas().labels().isEmpty();
            }
        });
        MapLayers.register(new Simple(WAYPOINTS, 200, ctx -> points(ctx, Waypoints.Kind.WAYPOINT, "waypoint")) {
            @Override
            public Optional<Component> hover(MapContext ctx, double bx, double bz) {
                return near(ctx, Waypoints.Kind.WAYPOINT).map(p -> Component.literal(p.name()));
            }
        });
        MapLayers.register(new Simple(DEATHS, 210, ctx -> points(ctx, Waypoints.Kind.DEATH, "death")) {
            @Override
            public Optional<Component> hover(MapContext ctx, double bx, double bz) {
                return near(ctx, Waypoints.Kind.DEATH).map(p -> Component.translatableWithFallback(
                        "map.ringbearer_api.death", "You died here (%s, %s, %s)", p.x(), p.y(), p.z()));
            }
        });
        MapLayers.register(new Simple(PLAYER, 1000, BuiltinLayers::player));
    }

    /** A layer from a name and a draw function. */
    static class Simple implements MapLayer {
        private final ResourceLocation id;
        private final int order;
        private final java.util.function.Consumer<MapContext> draw;

        Simple(ResourceLocation id, int order, java.util.function.Consumer<MapContext> draw) {
            this.id = id;
            this.order = order;
            this.draw = draw;
        }

        @Override
        public ResourceLocation id() {
            return id;
        }

        @Override
        public Component name() {
            return Component.translatableWithFallback("map." + id.getNamespace() + ".layer." + id.getPath(),
                    id.getPath().substring(0, 1).toUpperCase(java.util.Locale.ROOT) + id.getPath().substring(1));
        }

        @Override
        public int order() {
            return order;
        }

        @Override
        public void draw(MapContext ctx) {
            draw.accept(ctx);
        }
    }

    /**
     * LOTR's labels: scaled with the zoom, brightest in the middle of their zoom range and fading at both ends; a
     * city is a dot with its name above.
     */
    static void labels(MapContext ctx) {
        GuiGraphics g = ctx.graphics();
        double uz = ctx.unitZoom();
        float unitScale = (float) Math.pow(2, uz);
        RenderSystem.enableBlend();
        for (MapLabel l : ctx.atlas().labels()) {
            float t = (float) ((uz - l.minZoom()) / (l.maxZoom() - l.minZoom()));
            if (t <= 0 || t >= 1) {
                continue;
            }
            double sx = ctx.screenX(ctx.atlas().blockX(l.x()));
            double sy = ctx.screenY(ctx.atlas().blockZ(l.z()));
            if (!ctx.onScreen(sx, sy, 300)) {
                continue;
            }
            int w = ctx.font().width(l.name());
            if (l.dot()) {
                int a = Mth.clamp((int) (Math.min(1, t * 6) * 255), 4, 255);
                ctx.mark("place", sx, sy, a << 24 | 0xE8D2A0, 0);
                g.pose().pushPose();
                g.pose().translate(sx, sy, 0);
                g.pose().scale(l.scale(), l.scale(), 1);
                g.drawString(ctx.font(), l.name(), -w / 2 + 1, -14 + 1, a << 24, false);
                g.drawString(ctx.font(), l.name(), -w / 2, -14, a << 24 | l.color(), false);
                g.pose().popPose();
                continue;
            }
            int alpha = Mth.clamp((int) ((0.5f - Math.abs(t - 0.5f)) / 0.5f * 0.8f * 255), 4, 255);
            float s = Mth.clamp(unitScale * l.scale(), 0.6f, 2.5f);
            g.pose().pushPose();
            g.pose().translate(sx, sy, 0);
            g.pose().scale(s, s, 1);
            g.drawString(ctx.font(), l.name(), -w / 2, -ctx.font().lineHeight / 2, alpha << 24 | l.color(), true);
            g.pose().popPose();
        }
    }

    static void points(MapContext ctx, Waypoints.Kind kind, String concept) {
        for (Waypoints.Point p : Waypoints.all()) {
            if (p.kind() != kind || !p.dimension().equals(ctx.dimension().location())) {
                continue;
            }
            double sx = ctx.screenX(p.x() + 0.5);
            double sy = ctx.screenY(p.z() + 0.5);
            if (ctx.onScreen(sx, sy, 16)) {
                ctx.mark(concept, sx, sy, p.color(), 0);
                if (kind == Waypoints.Kind.WAYPOINT && !p.name().isEmpty() && ctx.view().zoom() > -3
                        && MapClientConfig.WAYPOINT_NAMES.get()) {
                    int w = ctx.font().width(p.name());
                    ctx.graphics().drawString(ctx.font(), p.name(), (int) sx - w / 2, (int) sy + 3,
                            0xFF000000 | ctx.style().ink().line(), false);
                }
            }
        }
    }

    /** The point of a kind under the mouse, if any. */
    static Optional<Waypoints.Point> near(MapContext ctx, Waypoints.Kind kind) {
        for (Waypoints.Point p : Waypoints.all()) {
            if (p.kind() == kind && p.dimension().equals(ctx.dimension().location())) {
                double sx = ctx.screenX(p.x() + 0.5);
                double sy = ctx.screenY(p.z() + 0.5);
                double dy = kind == Waypoints.Kind.WAYPOINT ? sy - 8 : sy;
                if (Math.abs(ctx.mouseX() - sx) <= 5 && Math.abs(ctx.mouseY() - dy) <= 6) {
                    return Optional.of(p);
                }
            }
        }
        return Optional.empty();
    }

    /** The player, kept inside the window when off it, facing the way they look. */
    static void player(MapContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.level.dimension() != ctx.dimension()) {
            return;
        }
        double x = Mth.lerp(ctx.partialTick(), mc.player.xo, mc.player.getX());
        double z = Mth.lerp(ctx.partialTick(), mc.player.zo, mc.player.getZ());
        float sx = Mth.clamp((float) ctx.screenX(x), ctx.view().left + 5, ctx.view().right - 6);
        float sy = Mth.clamp((float) ctx.screenY(z), ctx.view().top + 5, ctx.view().bottom - 6);
        ctx.mark("player", sx, sy, 0xFFE8D2A0, mc.player.getYRot() + 180);
    }
}
