package com.porcupinestudios.tardisrb.client.wiring;

import com.porcupinestudios.ringbearer.api.logic.Circuit;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.tardisrb.net.WiringNet;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity;
import com.porcupinestudios.tardisrb.wiring.DisplayBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;

/** Names and colours a control on a console or a value on a screen, and says how a screen shows it. */
public final class ControlScreen extends Screen {
    private static final int WIDTH = 196;

    private final BlockPos pos;
    private final int line;
    private final DisplayBlockEntity.Shown shown;
    private String name;
    private int color;
    private DisplayBlockEntity.Style style;
    private final String[] range = new String[3];
    private boolean off;
    private int top;
    private int high;

    private ControlScreen(BlockPos pos, int line, String name, int color, DisplayBlockEntity.Shown shown, Component title) {
        super(title);
        this.pos = pos;
        this.line = line;
        this.name = name;
        this.color = color;
        this.shown = shown;
        if (shown != null) {
            style = shown.style();
            range[0] = plain(shown.low());
            range[1] = plain(shown.high());
            range[2] = plain(shown.warn());
        }
    }

    static void open(WiringNet.OpenControl p) {
        Minecraft mc = Minecraft.getInstance();
        BlockEntity be = mc.level == null ? null : mc.level.getBlockEntity(p.pos());
        if (be instanceof DeskBlockEntity d && d.line(p.line()) != null) {
            DeskBlockEntity.Fitted f = d.line(p.line());
            mc.setScreen(new ControlScreen(p.pos(), p.line(), f.name(), f.color(), null, f.control().title()));
        } else if (be instanceof DisplayBlockEntity d && d.line(p.line()) != null) {
            DisplayBlockEntity.Shown s = d.line(p.line());
            mc.setScreen(new ControlScreen(p.pos(), p.line(), s.name(), s.color(), s,
                    Component.translatable("tardis_rb.display.value", p.line() + 1)));
        }
    }

    private static String plain(double v) {
        return Signal.none(v) ? "" : v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString((long) v) : Double.toString(v);
    }

    private static double number(String s) {
        try {
            return s.isBlank() ? Signal.NONE : Double.parseDouble(s.strip());
        } catch (NumberFormatException e) {
            return Signal.NONE;
        }
    }

    @Override
    protected void init() {
        high = shown == null ? 98 : 158;
        int x = (width - WIDTH) / 2 + 10;
        top = (height - high) / 2;
        int y = top + 22;
        EditBox box = new EditBox(font, x, y, WIDTH - 20, 18, Component.translatable("tardis_rb.control.name"));
        box.setMaxLength(Circuit.LABEL);
        box.setValue(name);
        box.setResponder(v -> name = v);
        addRenderableWidget(box);
        setInitialFocus(box);
        y += 48;
        if (shown != null) {
            addRenderableWidget(CycleButton.<DisplayBlockEntity.Style>builder(s -> Component.translatable(
                    "tardis_rb.display.style." + s.getSerializedName())).withValues(DisplayBlockEntity.Style.values())
                    .withInitialValue(style).create(x, y, WIDTH - 20, 18, Component.translatable("tardis_rb.display.style"),
                            (b, s) -> style = s));
            y += 32;
            for (int i = 0; i < 3; i++) {
                int n = i;
                EditBox r = new EditBox(font, x + i * 60, y, 56, 16, label(i));
                r.setFilter(v -> v.isEmpty() || v.matches("-?[0-9]*\\.?[0-9]*"));
                r.setMaxLength(12);
                r.setValue(range[i]);
                r.setHint(Component.translatable("tardis_rb.display.none"));
                r.setResponder(v -> range[n] = v);
                addRenderableWidget(r);
            }
            y += 28;
        }
        addRenderableWidget(Button.builder(Component.translatable("tardis_rb.control.off"), b -> {
            off = true;
            onClose();
        }).bounds(x, y, 84, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(x + WIDTH - 20 - 84, y, 84, 18).build());
    }

    private static Component label(int i) {
        return Component.translatable("tardis_rb.display." + new String[] {"low", "high", "warn"}[i]);
    }

    private int[] swatch(int i) {
        return new int[] {(width - WIDTH) / 2 + 10 + i % 16 * 11, top + 46};
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        super.renderBackground(g, mx, my, partial);
        int x = (width - WIDTH) / 2;
        g.fill(x - 3, top - 3, x + WIDTH + 3, top + high + 3, 0xFF7C5430);
        g.fill(x - 2, top - 2, x + WIDTH + 2, top + high + 2, 0xFFA87A42);
        g.fill(x, top, x + WIDTH, top + high, 0xFF26222B);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        g.drawString(font, title, (width - WIDTH) / 2 + 10, top + 8, 0xFFEFE6D6, false);
        for (int i = 0; i < 16; i++) {
            int[] p = swatch(i);
            g.fill(p[0], p[1], p[0] + 10, p[1] + 14, i == color ? 0xFFFFFFFF : 0xFF110E14);
            g.fill(p[0] + 1, p[1] + 1, p[0] + 9, p[1] + 13, WireLook.rgb(i));
            if (over(i, mx, my)) {
                g.renderTooltip(font, Component.translatable("color.minecraft." + DyeColor.byId(i).getName()), mx, my);
            }
        }
        if (shown != null) {
            for (int i = 0; i < 3; i++) {
                g.drawString(font, label(i), (width - WIDTH) / 2 + 10 + i * 60, top + 91, 0xFFB9B1C4, false);
            }
        }
    }

    private boolean over(int i, double mx, double my) {
        int[] p = swatch(i);
        return mx >= p[0] && mx < p[0] + 11 && my >= p[1] && my < p[1] + 14;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < 16; i++) {
            if (over(i, mx, my)) {
                color = i;
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    /** Closing keeps what was changed. */
    @Override
    public void onClose() {
        PacketDistributor.sendToServer(new WiringNet.Label(pos, line, name, color, off));
        if (shown != null && !off) {
            double low = number(range[0]);
            double to = number(range[1]);
            PacketDistributor.sendToServer(new WiringNet.Look(pos, line, style.ordinal(), new double[] {
                Signal.none(low) ? 0 : low, Signal.none(to) ? shown.high() : to, number(range[2])}));
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
