package com.porcupinestudios.tardisrb.client.wiring;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.Customs;
import com.porcupinestudios.ringbearer.api.logic.PartType;
import com.porcupinestudios.tardisrb.TardisRB;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The player's own nodes: made on a breadboard, put down on any other, in any world. Each is a file of its own in
 * {@code ringbearer/logic_groups} that holds the custom node and those inside it, so they can be passed on. A file from
 * before custom nodes, a frame with loose nodes in it, is read as one node.
 */
public final class LogicGroups extends Screen {
    private static final int ROW = 30;

    /** One saved node: a circuit with only that on it. */
    record Saved(Path file, Circuit circuit) {
        PartType type() {
            return circuit.parts().get(0).type();
        }

        /** Whether a board has this node just as it was saved, those inside it included. */
        boolean same(Customs on) {
            return circuit.customs().all().stream().allMatch(c -> on.get(c.kind()) != null && on.get(c.kind()).same(c));
        }
    }

    /** What the folder held when it was last read; null after a change. */
    private static List<Saved> library;

    private final LogicScreen back;
    private int scroll;
    /** The one whose Delete was clicked once. */
    private Path sure;

    LogicGroups(LogicScreen back) {
        super(Component.translatable("tardis_rb.logic.groups"));
        this.back = back;
        library = null; // files may have been put there since
    }

    private static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("ringbearer").resolve("logic_groups");
    }

    static List<Saved> library() {
        if (library == null) {
            library = List.copyOf(read());
        }
        return library;
    }

    static Saved of(ResourceLocation kind) {
        return library().stream().filter(s -> s.type().id().equals(kind)).findFirst().orElse(null);
    }

    private static List<Saved> read() {
        List<Saved> out = new ArrayList<>();
        if (Files.isDirectory(folder())) {
            try (Stream<Path> files = Files.list(folder())) {
                for (Path f : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                    try {
                        String text = Files.readString(f);
                        Circuit.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(text))
                                .ifSuccess(c -> node(c.sound(), f, text).filter(n -> out.stream().noneMatch(o -> o.type().id()
                                        .equals(n.parts().get(0).kind()))).ifPresent(n -> out.add(new Saved(f, n))))
                                .ifError(e -> TardisRB.LOG.error("[wiring] saved node {}: {}", f, e.message()));
                    } catch (IOException | com.google.gson.JsonParseException e) {
                        TardisRB.LOG.error("[wiring] saved node {}: {}", f, e.toString());
                    }
                }
            } catch (IOException e) {
                TardisRB.LOG.error("[wiring] can't read the saved nodes: {}", e.toString());
            }
        }
        return out;
    }

    /** The one custom node a file holds; the loose nodes of an old group made into one. */
    private static Optional<Circuit> node(Circuit c, Path file, String text) {
        if (c.parts().size() == 1 && c.parts().get(0).type().custom() != null) {
            return Optional.of(Circuit.holding(c.customs(), c.parts().get(0).kind()));
        }
        if (c.parts().isEmpty()) {
            return Optional.empty();
        }
        Circuit.Frame f = c.frames().isEmpty() ? null : c.frames().get(0);
        // always the same kind for the same file, so that copies made of it before stay copies of it
        ResourceLocation kind = ResourceLocation.fromNamespaceAndPath(Customs.SPACE, Long.toHexString(UUID
                .nameUUIDFromBytes(text.getBytes(StandardCharsets.UTF_8)).getMostSignificantBits()));
        String name = f != null && !f.title().isBlank() ? f.title() : file.getFileName().toString().replace(".json", "");
        Set<Integer> all = c.parts().stream().map(Circuit.Part::id).collect(Collectors.toSet());
        return c.framed(List.of()).packed(all, kind, name.substring(0, Math.min(name.length(), Circuit.LABEL)),
                f == null ? 0 : f.color()).map(p -> Circuit.holding(p.circuit().customs(), kind));
    }

    /** Keeps a node of a board; the file it had is replaced. False when it could not be written. */
    static boolean save(Customs from, ResourceLocation kind) {
        Circuit node = Circuit.holding(from, kind);
        String title = from.get(kind).name();
        String name = title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        Path f = folder().resolve((name.isEmpty() ? "node" : name) + "_" + kind.getPath() + ".json");
        Saved was = of(kind);
        try {
            Files.createDirectories(folder());
            Files.writeString(f, new GsonBuilder().setPrettyPrinting().create()
                    .toJson(Circuit.CODEC.encodeStart(JsonOps.INSTANCE, node).getOrThrow()));
            if (was != null && !was.file().equals(f)) {
                Files.deleteIfExists(was.file());
            }
            return true;
        } catch (IOException | IllegalStateException e) {
            TardisRB.LOG.error("[wiring] can't save the node {}: {}", title, e.toString());
            return false;
        } finally {
            library = null;
        }
    }

    @Override
    protected void init() {
        int y = 34 - scroll;
        for (Saved e : library()) {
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

    private void delete(Saved e) {
        if (e.file().equals(sure)) {
            try {
                Files.deleteIfExists(e.file());
            } catch (IOException x) {
                TardisRB.LOG.error("[wiring] can't delete {}: {}", e.file(), x.toString());
            }
            library = null;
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
        if (library().isEmpty()) {
            int y = height / 2 - 20;
            for (var l : font.split(Component.translatable("tardis_rb.logic.groups.none"), 300)) {
                g.drawString(font, l, width / 2 - 150, y, 0xFF9C9284, false);
                y += 11;
            }
        }
        int y = 34 - scroll;
        for (Saved e : library()) {
            if (y >= 30 && y + 26 < height - 28) {
                g.fill(width / 2 - 162, y + 3, width / 2 - 158, y + 23, WireLook.tint(e.type()));
                g.drawString(font, font.plainSubstrByWidth(e.type().title().getString(), 156), width / 2 - 152, y + 3, 0xFFEFE6D6, false);
                g.drawString(font, Component.translatable("tardis_rb.logic.groups.size", e.type().custom().inside().cost(),
                        e.type().inputs(new double[0]).size(), e.type().outputs(new double[0]).size()), width / 2 - 152, y + 14, 0xFF9C9284, false);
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
        scroll = Math.max(0, Math.min(scroll - (int) sy * ROW, Math.max(0, library().size() * ROW - (height - 70))));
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
