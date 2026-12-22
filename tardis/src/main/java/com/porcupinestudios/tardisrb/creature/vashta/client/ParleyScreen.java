package com.porcupinestudios.tardisrb.creature.vashta.client;

import com.porcupinestudios.tardisrb.creature.vashta.Parley;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaNet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/** Talking to a hive: its words coming letter by letter out of the dark, how it feels about you, and what to say. */
final class ParleyScreen extends Screen {
    private static final int WIDTH = 260;
    private static final int HEIGHT = 168;
    private VashtaNet.Talk talk;
    private int ticks;

    private ParleyScreen(VashtaNet.Talk talk) {
        super(talk.name());
        this.talk = talk;
    }

    static void show(VashtaNet.Talk talk) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ParleyScreen s && s.talk.suit() == talk.suit()) {
            s.talk = talk;
            s.ticks = 0;
            s.rebuildWidgets();
        } else {
            mc.setScreen(new ParleyScreen(talk));
        }
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    @Override
    protected void init() {
        int y = top() + 98;
        topic(Parley.Topic.ASK, left() + 10, y, Component.translatable("tardis_rb.vashta.say.ask"));
        topic(Parley.Topic.PASSAGE, left() + 134, y, Component.translatable("tardis_rb.vashta.say.passage"));
        topic(Parley.Topic.OFFER, left() + 10, y + 22, Component.translatable("tardis_rb.vashta.say.offer",
                talk.offering()));
        topic(Parley.Topic.PLEDGE, left() + 134, y + 22, Component.translatable("tardis_rb.vashta.say.pledge")).active =
                !talk.pledged();
        addRenderableWidget(Button.builder(Component.translatable("tardis_rb.vashta.say.leave"), b -> onClose())
                .bounds(left() + 80, y + 46, 100, 18).build());
    }

    private Button topic(Parley.Topic topic, int x, int y, Component text) {
        return addRenderableWidget(Button.builder(text, b -> PacketDistributor.sendToServer(
                new VashtaNet.Say(talk.suit(), topic.ordinal()))).bounds(x, y, 116, 18).build());
    }

    @Override
    public void tick() {
        ticks++;
        var suit = minecraft.level == null ? null : minecraft.level.getEntity(talk.suit());
        if (suit == null || !suit.isAlive() || suit.distanceTo(minecraft.player) > Parley.REACH) {
            onClose();
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.renderBackground(g, mouseX, mouseY, partial);
        int x = left(), y = top();
        g.fill(x, y, x + WIDTH, y + HEIGHT, 0xF0060508);
        g.renderOutline(x, y, WIDTH, HEIGHT, 0xFF2C2636);
        // shadow creeping in from the edges, further the angrier it is
        float creep = 10 + talk.anger() * 0.25F;
        for (int i = 0; i < WIDTH; i += 4) {
            float t = (ticks + partial) * 0.05F;
            int h = (int) (creep * (0.6F + 0.4F * Mth.sin(i * 0.13F + t) * Mth.sin(i * 0.05F - t * 0.7F)));
            g.fillGradient(x + i, y + 1, x + Math.min(WIDTH, i + 4), y + 1 + h, 0xFF000000, 0x00000000);
        }
        g.drawString(font, title, x + 10, y + 8, 0xFFB9B2A0, false);
        Component mood = Component.translatable(talk.pledged() ? "tardis_rb.vashta.mood.pledged"
                : talk.anger() >= 60 ? "tardis_rb.vashta.mood.furious" : talk.anger() >= 20
                ? "tardis_rb.vashta.mood.angry" : "tardis_rb.vashta.mood.hungry");
        g.drawString(font, mood, x + WIDTH - 10 - font.width(mood), y + 8,
                talk.pledged() ? 0xFF7FA88A : talk.anger() >= 20 ? 0xFFB05048 : 0xFF7A7288, false);
        int shown = ticks * 2;
        int line = y + 28;
        for (FormattedCharSequence row : lines()) {
            int[] left = {shown};
            FormattedCharSequence part = sink -> row.accept((i, style, c) -> left[0]-- > 0 && sink.accept(i, style, c));
            g.drawString(font, part, x + 14, line, 0xFFE4DECF, false);
            shown -= length(row);
            line += 11;
        }
        if (talk.passage() > 0 && !talk.pledged()) {
            g.drawString(font, Component.translatable("tardis_rb.vashta.say.left", talk.passage() / 60,
                    String.format("%02d", talk.passage() % 60)), x + 10, y + 84, 0xFF7FA88A, false);
        }
    }

    private List<FormattedCharSequence> lines() {
        return font.split(talk.said(), WIDTH - 28);
    }

    private static int length(FormattedCharSequence row) {
        int[] n = {0};
        row.accept((i, style, c) -> {
            n[0]++;
            return true;
        });
        return n[0];
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
