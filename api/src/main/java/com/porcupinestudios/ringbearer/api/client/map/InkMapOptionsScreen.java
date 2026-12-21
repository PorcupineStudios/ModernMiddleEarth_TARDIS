package com.porcupinestudios.ringbearer.api.client.map;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The map's options, laid out like JourneyMap's: categories that open and close, each with a Reset button, and one
 * row per setting with its value on a button. Layers, the look, the map screen, how fast the map fills in, and (read
 * only) what the server allows. Everything is kept in the client config. Opened from the map's gear button or O.
 */
public class InkMapOptionsScreen extends Screen {
    private static final int ROW = 22;
    private static final int WIDTH = 320;
    private static final Set<String> OPEN = new LinkedHashSet<>(List.of("layers"));

    private final InkMapScreen map;
    private final List<Category> categories = new ArrayList<>();
    private final List<Text> texts = new ArrayList<>();
    private double scroll;
    private int contentHeight;

    /** A setting: its name, its value as shown, what a click does. */
    private record Option(Component name, Supplier<Component> value, Runnable click, Component tip) {
    }

    private record Category(String id, Component name, List<Option> options, List<Component> notes, Runnable reset) {
    }

    private record Text(Component text, int x, int y, int color) {
    }

    public InkMapOptionsScreen(InkMapScreen map) {
        super(Component.translatableWithFallback("map.ringbearer_api.options", "Map options"));
        this.map = map;
    }

    private static Component onOff(boolean on) {
        return on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
    }

    private static Component tr(String key, String fallback) {
        return Component.translatableWithFallback("map.ringbearer_api.options." + key, fallback);
    }

    private static Option toggle(String key, String fallback, String tip, BooleanSupplier get, Consumer<Boolean> set) {
        return new Option(tr(key, fallback), () -> onOff(get.getAsBoolean()), () -> set.accept(!get.getAsBoolean()),
                tr(key + ".tip", tip));
    }

    private static Option config(String key, String fallback, String tip, ModConfigSpec.BooleanValue v) {
        return toggle(key, fallback, tip, v::get, b -> {
            v.set(b);
            MapClientConfig.SPEC.save();
        });
    }

    /** Steps through fixed values, wrapping round. */
    private static Option steps(String key, String fallback, String tip, ModConfigSpec.IntValue v, int... values) {
        return new Option(tr(key, fallback), () -> Component.literal(String.valueOf(v.get())), () -> {
            int next = values[0];
            for (int i = 0; i < values.length; i++) {
                if (values[i] > v.get()) {
                    next = values[i];
                    break;
                }
            }
            v.set(next);
            MapClientConfig.SPEC.save();
        }, tr(key + ".tip", tip));
    }

    private void build() {
        categories.clear();
        MapContext ctx = map.context(null, 0, 0, 0);

        List<Option> layers = new ArrayList<>();
        for (MapLayer l : MapLayers.all()) {
            if (!ctx.rules().shows(l.id())) {
                continue;
            }
            boolean here = l.appliesTo(ctx);
            Component name = here ? l.name() : l.name().copy().append(tr("elsewhere", " (not on this map)"));
            layers.add(new Option(name, () -> onOff(MapLayers.shown(l)), () -> MapLayers.toggle(l),
                    tr("layer.tip", "Show or hide this layer on the map")));
        }
        categories.add(new Category("layers", tr("layers", "Layers"), layers, List.of(), () -> {
            for (MapLayer l : MapLayers.all()) {
                MapLayers.set(l, l.shownByDefault());
            }
        }));

        List<Option> look = new ArrayList<>();
        look.add(new Option(tr("style", "Style"), InkMapOptionsScreen::styleName, InkMapOptionsScreen::nextStyle,
                tr("style.tip", "How the map is drawn. The world's own style unless you pick another.")));
        categories.add(new Category("look", tr("look", "Look"), look, List.of(), () -> {
            MapClientConfig.STYLE.set("");
            MapClientConfig.SPEC.save();
        }));

        List<Option> screen = new ArrayList<>();
        screen.add(config("fullscreen", "Open fullscreen", "The map opens without its frame", MapClientConfig.FULLSCREEN));
        screen.add(config("cursor_info", "Biome and coordinates", "Show what is under the mouse",
                MapClientConfig.SHOW_CURSOR_INFO));
        screen.add(config("waypoint_names", "Waypoint names", "Write waypoints' names beside them",
                MapClientConfig.WAYPOINT_NAMES));
        categories.add(new Category("screen", tr("screen", "Map screen"), screen, List.of(), () -> {
            MapClientConfig.FULLSCREEN.set(false);
            MapClientConfig.SHOW_CURSOR_INFO.set(true);
            MapClientConfig.WAYPOINT_NAMES.set(true);
            MapClientConfig.SPEC.save();
        }));

        List<Option> mapping = new ArrayList<>();
        mapping.add(steps("chunks_per_tick", "Chunks read per tick", "More fills the map faster but costs frame time",
                MapClientConfig.CHUNKS_PER_TICK, 1, 2, 4, 8, 16, 32));
        mapping.add(steps("rescan_radius", "Re-read round you (chunks)", "So your building shows on the map; 0 only "
                + "reads chunks as they arrive", MapClientConfig.RESCAN_RADIUS, 0, 1, 2, 3, 4, 6, 8));
        mapping.add(steps("tile_textures", "Detailed tiles kept", "Each is 1 MB of graphics memory",
                MapClientConfig.TILE_TEXTURES, 16, 32, 48, 64, 96, 128, 192, 256));
        categories.add(new Category("mapping", tr("mapping", "Mapping"), mapping, List.of(), () -> {
            MapClientConfig.CHUNKS_PER_TICK.set(4);
            MapClientConfig.RESCAN_RADIUS.set(2);
            MapClientConfig.TILE_TEXTURES.set(48);
            MapClientConfig.SPEC.save();
        }));

        var rules = ctx.rules();
        List<Component> notes = List.of(
                Component.translatableWithFallback("map.ringbearer_api.options.fog", "Fog of war: %s",
                        tr("fog." + rules.fog().name().toLowerCase(java.util.Locale.ROOT), rules.fog().name())),
                Component.translatableWithFallback("map.ringbearer_api.options.see_all", "You see the whole map: %s",
                        onOff(rules.seeAll())),
                Component.translatableWithFallback("map.ringbearer_api.options.deaths", "Death points kept: %s",
                        rules.deathPoints()));
        categories.add(new Category("server", tr("server", "Server rules"), List.of(), notes, null));
    }

    private static Component styleName() {
        String s = MapClientConfig.STYLE.get();
        if (s.isEmpty()) {
            return tr("style.world", "The world's");
        }
        ResourceLocation id = ResourceLocation.tryParse(s);
        return id == null ? Component.literal(s) : Component.translatableWithFallback(
                "map_style." + id.getNamespace() + "." + id.getPath(), id.getPath().replace('_', ' '));
    }

    private static void nextStyle() {
        List<String> order = new ArrayList<>();
        order.add("");
        MapStyles.ids().forEach(id -> order.add(id.toString()));
        int i = order.indexOf(MapClientConfig.STYLE.get());
        MapClientConfig.STYLE.set(order.get((i + 1) % order.size()));
        MapClientConfig.SPEC.save();
    }

    @Override
    protected void init() {
        build();
        texts.clear();
        int left = width / 2 - WIDTH / 2;
        int top = 32;
        int bottom = height - 32;
        int y = top + 4 - (int) scroll;
        for (Category c : categories) {
            boolean open = OPEN.contains(c.id());
            if (y >= top && y + 20 <= bottom) {
                addRenderableWidget(Button.builder(Component.literal(open ? "▾ " : "▸ ").append(c.name()), b -> {
                    if (!OPEN.remove(c.id())) {
                        OPEN.add(c.id());
                    }
                    rebuildWidgets();
                }).bounds(left, y, c.reset() == null ? WIDTH : WIDTH - 64, 20).build());
                if (c.reset() != null) {
                    addRenderableWidget(Button.builder(tr("reset", "Reset"), b -> {
                        c.reset().run();
                        rebuildWidgets();
                    }).bounds(left + WIDTH - 60, y, 60, 20).build());
                }
            }
            y += ROW + 2;
            if (!open) {
                continue;
            }
            for (Option o : c.options()) {
                if (y >= top && y + 20 <= bottom) {
                    texts.add(new Text(o.name(), left + 12, y + 6, 0xFFE0E0E0));
                    Button b = Button.builder(o.value().get(), btn -> {
                        o.click().run();
                        btn.setMessage(o.value().get());
                    }).bounds(left + WIDTH - 110, y, 110, 20).build();
                    b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(o.tip()));
                    addRenderableWidget(b);
                }
                y += ROW;
            }
            for (Component n : c.notes()) {
                if (y >= top && y + 12 <= bottom) {
                    texts.add(new Text(n, left + 12, y + 2, 0xFFB0B0B0));
                }
                y += 14;
            }
            y += 4;
        }
        contentHeight = y + (int) scroll - top;
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 - 100, height - 26, 200, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        super.render(g, mouseX, mouseY, pt);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        for (Text t : texts) {
            g.drawString(font, t.text(), t.x(), t.y(), t.color(), false);
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        double max = Math.max(0, contentHeight - (height - 64) + 8);
        double next = Math.max(0, Math.min(max, scroll - sy * ROW));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void onClose() {
        InkMapScreen.resetFullscreen();
        Minecraft.getInstance().setScreen(map);
    }
}
