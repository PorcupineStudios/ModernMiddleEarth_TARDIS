package com.porcupinestudios.tardisrb.client.wiring;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.tardisrb.TardisRB;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The player's own groups: saved from a breadboard, put down on any other, in any world. Each is a small circuit with one
 * frame and no terminals, a file of its own in {@code ringbearer/logic_groups}, so they can be passed on.
 */
public final class LogicGroups extends Screen {
    private static final int ROW = 30;

    private record Group(Path file, Circuit circuit) {
        String name() {
            return circuit.frames().isEmpty() || circuit.frames().get(0).title().isBlank()
                    ? file.getFileName().toString().replace(".json", "") : circuit.frames().get(0).title();
        }
    }

    private final LogicScreen back;
    private List<Group> groups;
    private int scroll;
    /** The one whose Delete was clicked once. */
    private Path sure;

    LogicGroups(LogicScreen back) {
        super(Component.translatable("tardis_rb.logic.groups"));
        this.back = back;
        groups = read();
    }

    private static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("ringbearer").resolve("logic_groups");
    }

    private static List<Group> read() {
        List<Group> out = new ArrayList<>();
        if (Files.isDirectory(folder())) {
            try (Stream<Path> files = Files.list(folder())) {
                for (Path f : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                    try {
                        Circuit.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(f)))
                                .ifSuccess(c -> out.add(new Group(f, c.sound())))
                                .ifError(e -> TardisRB.LOG.error("[wiring] group {}: {}", f, e.message()));
                    } catch (IOException | com.google.gson.JsonParseException e) {
                        TardisRB.LOG.error("[wiring] group {}: {}", f, e.toString());
                    }
                }
            } catch (IOException e) {
                TardisRB.LOG.error("[wiring] can't read the groups: {}", e.toString());
            }
        }
        return out;
    }

    /** Keeps a group under its title; one of the same title is replaced. False when it could not be written. */
    static boolean save(Circuit group) {
        String title = group.frames().get(0).title();
        String name = title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        Path f = folder().resolve((name.isEmpty() ? "group_" + Integer.toHexString(title.hashCode()) : name) + ".json");
        try {
            Files.createDirectories(folder());
            Files.writeString(f, new GsonBuilder().setPrettyPrinting().create()
                    .toJson(Circuit.CODEC.encodeStart(JsonOps.INSTANCE, group).getOrThrow()));
            return true;
        } catch (IOException | IllegalStateException e) {
            TardisRB.LOG.error("[wiring] can't save the group {}: {}", title, e.toString());
            return false;
        }
    }

    @Override
    protected void init() {
        int y = 34 - scroll;
        for (Group e : groups) {
            if (y >= 30 && y + 26 < height - 28) {
                addRenderableWidget(Button.builder(Component.translatable("tardis_rb.logic.groups.place"), b -> {
                    minecraft.setScreen(back);
                    back.hold(e.circuit());
                }).bounds(width / 2 + 10, y + 4, 46, 18).build());
                addRenderableWidget(Button.builder(Component.translatable("tardis_rb.logic.groups.share"), b -> {
                    minecraft.keyboardHandler.setClipboard(Circuit.CODEC.encodeStart(JsonOps.INSTANCE, e.circuit())
                            .getOrThrow().toString());
                    b.setMessage(Component.translatable("tardis_rb.logic.groups.shared"));
                }).bounds(width / 2 + 60, y + 4, 46, 18).build());
                addRenderableWidget(Button.builder(Component.translatable(e.file().equals(sure)
                        ? "tardis_rb.logic.groups.sure" : "tardis_rb.logic.groups.delete"), b -> delete(e))
                        .bounds(width / 2 + 110, y + 4, 50, 18).build());
            }
            y += ROW;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(width / 2 - 50, height - 24, 100, 18).build());
    }

    private void delete(Group e) {
        if (e.file().equals(sure)) {
            try {
                Files.deleteIfExists(e.file());
            } catch (IOException x) {
                TardisRB.LOG.error("[wiring] can't delete {}: {}", e.file(), x.toString());
            }
            groups = read();
            sure = null;
        } else {
            sure = e.file();
        }
        rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float t) {
        super.render(g, mx, my, t);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFC79A54);
        if (groups.isEmpty()) {
            int y = height / 2 - 20;
            for (var l : font.split(Component.translatable("tardis_rb.logic.groups.none"), 300)) {
                g.drawString(font, l, width / 2 - 150, y, 0xFF9C9284, false);
                y += 11;
            }
        }
        int y = 34 - scroll;
        for (Group e : groups) {
            if (y >= 30 && y + 26 < height - 28) {
                g.fill(width / 2 - 162, y + 3, width / 2 - 158, y + 23, e.circuit().frames().isEmpty() ? 0xFF6F4A26
                        : WireLook.rgb(e.circuit().frames().get(0).color()));
                g.drawString(font, font.plainSubstrByWidth(e.name(), 156), width / 2 - 152, y + 3, 0xFFEFE6D6, false);
                g.drawString(font, Component.translatable("tardis_rb.logic.groups.size", e.circuit().cost(),
                        e.circuit().wires().size()), width / 2 - 152, y + 14, 0xFF9C9284, false);
            }
            y += ROW;
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float t) {
        g.fill(0, 0, width, height, 0xFF17151A);
        g.fill(width / 2 - 168, 28, width / 2 + 168, height - 28, 0xFF26222A);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, Math.min(scroll - (int) sy * ROW, Math.max(0, groups.size() * ROW - (height - 70))));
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
