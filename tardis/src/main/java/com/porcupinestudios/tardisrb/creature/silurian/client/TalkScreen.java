package com.porcupinestudios.tardisrb.creature.silurian.client;

import com.porcupinestudios.tardisrb.creature.silurian.ShelterPhase;
import com.porcupinestudios.tardisrb.creature.silurian.SilurianNet;
import com.porcupinestudios.tardisrb.creature.silurian.SilurianTalk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/** Talking to an elder: what they say, what the shelter thinks of you, and what you can ask. */
final class TalkScreen extends Screen {
    private static final int WIDTH = 236;
    private static final int HEIGHT = 158;
    private SilurianNet.Talk talk;

    private TalkScreen(SilurianNet.Talk talk) {
        super(Component.translatable("entity.tardis_rb.silurian.elder"));
        this.talk = talk;
    }

    static void show(SilurianNet.Talk talk) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TalkScreen open) {
            open.talk = talk;
            open.rebuildWidgets();
        } else {
            mc.setScreen(new TalkScreen(talk));
        }
    }

    @Override
    protected void init() {
        int x = (width - WIDTH) / 2 + 10;
        int y = (height - HEIGHT) / 2 + 106;
        for (SilurianTalk.Choice choice : SilurianTalk.Choice.values()) {
            int i = choice.ordinal();
            String key = "tardis_rb.silurian.ask." + choice.name().toLowerCase(java.util.Locale.ROOT);
            Button b = Button.builder(Component.translatable(key),
                            w -> PacketDistributor.sendToServer(new SilurianNet.Choose(talk.elder(), i)))
                    .bounds(x + i % 2 * 110, y + i / 2 * 22, 106, 20)
                    .tooltip(Tooltip.create(Component.translatable(key + ".tip", talk.needs().get(i) - 100))).build();
            b.active = (talk.allowed() & 1 << i) != 0;
            addRenderableWidget(b);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.renderBackground(g, mouseX, mouseY, partial);
        int x = (width - WIDTH) / 2;
        int y = (height - HEIGHT) / 2;
        // a slab of their stone: dark, with a bronze inlay
        g.fill(x - 2, y - 2, x + WIDTH + 2, y + HEIGHT + 2, 0xFF0B1411);
        g.fillGradient(x, y, x + WIDTH, y + HEIGHT, 0xFF22352E, 0xFF14211C);
        g.renderOutline(x + 3, y + 3, WIDTH - 6, HEIGHT - 6, 0xFF8A6A34);
        g.renderOutline(x + 4, y + 4, WIDTH - 8, HEIGHT - 8, 0xFF3E2F18);
        g.drawString(font, title, x + 12, y + 12, 0xE8D9A8, false);
        Component phase = Component.translatable("tardis_rb.silurian.phase." + ShelterPhase.values()[talk.phase()].getSerializedName());
        g.drawString(font, phase, x + WIDTH - 12 - font.width(phase), y + 12, 0x9FB8A4, false);
        int line = y + 28;
        for (FormattedCharSequence s : font.split(Component.translatable("tardis_rb.silurian.say." + talk.line()), WIDTH - 24)) {
            g.drawString(font, s, x + 12, line, 0xD5E2D2, false);
            line += 10;
        }
        bar(g, x + 12, y + 88, WIDTH - 24);
    }

    /** Standing from hated to trusted, with a mark where each thing you can ask for begins. */
    private void bar(GuiGraphics g, int x, int y, int w) {
        int standing = talk.standing() - 100;
        g.drawString(font, Component.translatable(talk.treaty() ? "tardis_rb.silurian.standing_treaty" : "tardis_rb.silurian.standing",
                standing), x, y - 11, 0xC9B27A, false);
        g.fill(x, y, x + w, y + 7, 0xFF0C1512);
        int zero = x + w / 2;
        int now = x + talk.standing() * w / 200;
        g.fill(Math.min(zero, now), y + 1, Math.max(zero, now), y + 6, standing < 0 ? 0xFFA23A2A : 0xFF5E9E52);
        for (int need : talk.needs()) {
            if (need > 0) {
                g.fill(x + need * w / 200, y, x + need * w / 200 + 1, y + 7, 0xFFC9B27A);
            }
        }
        g.fill(zero, y - 1, zero + 1, y + 8, 0xFFE8D9A8);
    }

    @Override
    public void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(talk.elder()) instanceof net.minecraft.world.entity.LivingEntity e) || !e.isAlive()) {
            onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
