package com.porcupinestudios.tardisrb.client.wiring;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.tardisrb.TardisRB;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

/**
 * Ready-made boards to load and take apart: every {@code assets/<ns>/logic_examples/*.json} (a circuit as the
 * breadboard's Copy button writes it), named {@code logic_example.<ns>.<name>} and explained in {@code .desc}.
 */
public final class LogicExamples extends Screen {
    private static final String FOLDER = "logic_examples";

    private record Example(ResourceLocation id, Circuit circuit) {
        Component text(String suffix) {
            return Component.translatable("logic_example." + id.getNamespace() + "." + id.getPath() + suffix);
        }
    }

    private final LogicScreen back;
    private final List<Example> examples = new ArrayList<>();
    private int scroll;

    LogicExamples(LogicScreen back) {
        super(Component.translatable("tardis_rb.logic.examples"));
        this.back = back;
        for (Map.Entry<ResourceLocation, Resource> e : new TreeMap<>(Minecraft.getInstance().getResourceManager()
                .listResources(FOLDER, id -> id.getPath().endsWith(".json"))).entrySet()) {
            String path = e.getKey().getPath();
            ResourceLocation id = e.getKey().withPath(path.substring(FOLDER.length() + 1, path.length() - 5));
            try (Reader r = e.getValue().openAsReader()) {
                Circuit.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(r))
                        .ifSuccess(c -> examples.add(new Example(id, c)))
                        .ifError(x -> TardisRB.LOG.error("[wiring] example {}: {}", id, x.message()));
            } catch (Exception x) {
                TardisRB.LOG.error("[wiring] example {}: {}", id, x.toString());
            }
        }
    }

    @Override
    protected void init() {
        int y = 34 - scroll;
        for (Example e : examples) {
            if (y >= 30 && y + 26 < height - 28) {
                addRenderableWidget(Button.builder(Component.translatable("tardis_rb.logic.load"), b -> {
                    minecraft.setScreen(back);
                    back.load(e.circuit());
                }).bounds(width / 2 + 110, y + 4, 50, 18).build());
            }
            y += 30;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(width / 2 - 50, height - 24, 100, 18).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float t) {
        super.render(g, mx, my, t);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFC79A54);
        int y = 34 - scroll;
        for (Example e : examples) {
            if (y >= 30 && y + 26 < height - 28) {
                g.drawString(font, e.text(""), width / 2 - 160, y + 3, 0xFFEFE6D6, false);
                g.drawString(font, font.plainSubstrByWidth(e.text(".desc").getString(), 264), width / 2 - 160, y + 14,
                        0xFF9C9284, false);
            }
            y += 30;
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float t) {
        g.fill(0, 0, width, height, 0xFF17151A);
        g.fill(width / 2 - 168, 28, width / 2 + 168, height - 28, 0xFF26222A);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, Math.min(scroll - (int) sy * 30, Math.max(0, examples.size() * 30 - (height - 70))));
        rebuildWidgets();
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
