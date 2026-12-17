package com.porcupinestudios.tardisrb.client;

import com.porcupinestudios.tardisrb.interior.Regenerator;
import com.porcupinestudios.tardisrb.net.RegenNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Regenerator (docs/regenerator.md): pick the console room version to rebuild into (Kayla 2026-12-10: "select
 * between each version (original, broken, create)"; the one the TARDIS is now is marked), then Check (what would change, and which of your blocks are in the way, outlined
 * red), Regenerate (only when nothing is in the way) and Force (replaces the blocks in the way and deletes what they
 * hold; asks once more first).
 */
public final class RegenScreen extends Screen {
    private RegenNet.State state;
    private boolean confirmForce;
    private String selected;

    private RegenScreen(RegenNet.State state) {
        super(Component.translatableWithFallback("tardis_rb.regenerator.title", "Regenerator"));
        this.state = state;
        this.selected = state.current();
    }

    /** Opens the screen, or brings the open one up to date; outlines the blocks in the way either way. */
    public static void show(RegenNet.State state) {
        Minecraft mc = Minecraft.getInstance();
        if (!state.busy() && state.changes() >= 0) {
            RegenHighlights.show(state.positions(), state.highlightSeconds());
        }
        if (mc.screen instanceof RegenScreen open) {
            open.state = state;
            open.confirmForce = false;
            open.rebuildWidgets();
        } else if (state.open()) {
            mc.setScreen(new RegenScreen(state));
        } else if (mc.player != null && !state.message().isEmpty()) {
            mc.player.displayClientMessage(Component.literal(state.message()), true);
        }
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int y = height / 2 + 24;
        int n = state.versions().size() / 2;
        int w = 96;
        int x0 = cx - (n * (w + 4) - 4) / 2;
        for (int i = 0; i < n; i++) {
            String id = state.versions().get(i * 2);
            Component name = Component.literal(state.versions().get(i * 2 + 1)
                    + (id.equals(state.current()) ? " (now)" : ""));
            Button b = addRenderableWidget(Button.builder(name, btn -> {
                selected = id;
                confirmForce = false;
                rebuildWidgets();
            }).bounds(x0 + i * (w + 4), y - 28, w, 20).build());
            b.active = !id.equals(selected);
        }
        Button check = addRenderableWidget(Button.builder(Component.translatableWithFallback(
                "tardis_rb.regenerator.scan", "Check"), b -> run(Regenerator.Mode.SCAN))
                .bounds(cx - 154, y, 100, 20).build());
        Button regen = addRenderableWidget(Button.builder(Component.translatableWithFallback(
                "tardis_rb.regenerator.regenerate", "Regenerate"), b -> run(Regenerator.Mode.REGENERATE))
                .bounds(cx - 50, y, 100, 20).build());
        Button force = addRenderableWidget(Button.builder(confirmForce
                ? Component.translatableWithFallback("tardis_rb.regenerator.force_confirm", "Sure? Items are lost")
                : Component.translatableWithFallback("tardis_rb.regenerator.force", "Force Regenerate"), b -> {
                    if (confirmForce) {
                        run(Regenerator.Mode.FORCE);
                    } else {
                        confirmForce = true;
                        rebuildWidgets();
                    }
                }).bounds(cx + 54, y, 100, 20).build());
        check.active = !state.busy();
        regen.active = !state.busy();
        force.active = !state.busy();
        addRenderableWidget(Button.builder(Component.translatableWithFallback("gui.done", "Done"), b -> onClose())
                .bounds(cx - 50, y + 30, 100, 20).build());
    }

    private void run(Regenerator.Mode mode) {
        PacketDistributor.sendToServer(new RegenNet.Run(mode.ordinal(), selected == null ? "" : selected));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int cx = width / 2;
        int y = height / 2 - 76;
        g.drawCenteredString(font, title, cx, y, 0xFFFFFF);
        g.drawCenteredString(font, Component.translatableWithFallback("tardis_rb.regenerator.help",
                "Rebuilds the console room as the version picked below. Your own blocks stay,"), cx, y + 18,
                0xB0B0B0);
        g.drawCenteredString(font, Component.translatableWithFallback("tardis_rb.regenerator.help2",
                "unless one stands where a room's block belongs: then it is outlined red."), cx, y + 30, 0xB0B0B0);
        g.drawCenteredString(font, Component.translatableWithFallback("tardis_rb.regenerator.energy", "%s: %s",
                state.energy(), state.has()), cx, y + 48, 0xF0A030);
        if (!state.message().isEmpty()) {
            boolean bad = !state.positions().isEmpty();
            g.drawCenteredString(font, state.message(), cx, y + 60, bad ? 0xFF6050 : 0x90E090);
        }
        if (state.changes() >= 0 && state.cost() > 0) {
            g.drawCenteredString(font, Component.translatableWithFallback("tardis_rb.regenerator.cost",
                    "Cost: %s %s", state.cost(), state.energy()), cx, y + 72, 0xC0C0C0);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
