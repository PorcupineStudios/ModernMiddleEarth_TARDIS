package com.porcupinestudios.tardisrb.creature.silence.client;

import com.porcupinestudios.tardisrb.creature.silence.Playback;
import com.porcupinestudios.tardisrb.creature.silence.Recordings;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import com.porcupinestudios.tardisrb.creature.silence.SilenceNet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.lwjgl.glfw.GLFW;

/**
 * A nano recorder playing: the recorder's red lens, the voice as a trace beside it, and the words as they are spoken.
 * A click or space first finishes the words, then goes on to the next recording; the arrow keys and the ticks along
 * the bottom go to any of them. The game goes on behind it.
 */
final class PlaybackScreen extends Screen {
    private static final int W = 268;
    private static final int MIN_H = 140;
    /** Letters a tick. */
    private static final float PACE = 1.6F;
    private static final int CASE = 0xF0181518;
    private static final int COPPER = 0xFF80583F;
    private static final int COPPER_LIT = 0xFFB98460;
    private static final int COPPER_DARK = 0xFF45302A;
    private static final int PAPER = 0xFFC9C2B8;
    private static final int DIM = 0xFF7D746C;
    private static final int RED = 0xFFE0463A;
    private static final int GOLD = 0xFFE0B45A;
    private static final int GREEN = 0xFF86B57C;

    private record Line(FormattedCharSequence text, int length, int colour, int gap) {}

    private final SilenceNet.Play play;
    private final List<Line> lines = new ArrayList<>();
    private int at;
    private int ticks;
    private int length;
    /** As tall as its longest recording, so it doesn't jump about between them. */
    private int tall = MIN_H;

    private PlaybackScreen(SilenceNet.Play play) {
        super(Component.translatable("silence.tardis_rb.playback.title"));
        this.play = play;
        at = Mth.clamp(play.from(), 0, play.entries().size() - 1);
    }

    static void open(SilenceNet.Play play) {
        if (!play.entries().isEmpty()) {
            Minecraft.getInstance().setScreen(new PlaybackScreen(play));
        }
    }

    @Override
    protected void init() {
        int back = at;
        tall = MIN_H;
        for (at = 0; at < play.entries().size(); at++) {
            lay();
            tall = Math.max(tall, 48 + lines.stream().mapToInt(l -> l.gap + 11).sum() + 22);
        }
        at = back;
        lay();
    }

    private void go(int to) {
        if (to >= 0 && to < play.entries().size() && to != at) {
            at = to;
            ticks = 0;
            lay();
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(Silence.RECORDER.get(), 1.2F, 0.3F));
        }
    }

    /** Breaks the words of the recording into the lines they are shown in. */
    private void lay() {
        lines.clear();
        length = 0;
        Recordings.Entry e = play.entries().get(at);
        for (Component c : Playback.lines(e)) {
            add(c, PAPER, 0);
        }
        String said = at < play.said().size() ? play.said().get(at) : "";
        if (!said.isEmpty()) {
            add(Component.translatable("silence.tardis_rb.playback.told"), DIM, 5);
            add(quote(said), RED, 0);
            if (at >= play.from() && e.suggestion().filter(play.freed()::contains).isPresent()) {
                add(Component.translatable("silence.tardis_rb.playback.freed"), GREEN, 0);
            }
        }
        if (e.order()) {
            add(Component.translatable("silence.tardis_rb.playback.order"), DIM, 5);
            add(quote("silence.tardis_rb.order"), GOLD, 0);
        }
    }

    private static Component quote(String key) {
        return Component.translatable("silence.tardis_rb.playback.quote", Component.translatable(key));
    }

    private void add(Component c, int colour, int gap) {
        for (FormattedCharSequence s : font.split(c, W - 28)) {
            int[] n = {0};
            s.accept((i, style, code) -> {
                n[0]++;
                return true;
            });
            lines.add(new Line(s, n[0], colour, gap));
            length += n[0];
            gap = 0;
        }
    }

    private boolean speaking() {
        return ticks * PACE < length;
    }

    @Override
    public void tick() {
        ticks++;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0x60000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        int x = (width - W) / 2;
        int y = (height - tall) / 2;
        float now = ticks + partial;
        // the case: dark enamel in a worn copper frame
        g.fill(x - 3, y - 3, x + W + 3, y + tall + 3, COPPER_DARK);
        g.fill(x - 2, y - 2, x + W + 2, y + tall + 2, COPPER);
        g.fill(x - 2, y - 2, x + W + 2, y - 1, COPPER_LIT);
        g.fill(x, y, x + W, y + tall, CASE);
        for (int i = 0; i < 4; i++) {
            int sx = i % 2 == 0 ? x + 3 : x + W - 6;
            int sy = i < 2 ? y + 3 : y + tall - 6;
            g.fill(sx, sy, sx + 3, sy + 3, COPPER_DARK);
            g.fill(sx, sy, sx + 2, sy + 1, COPPER_LIT);
        }
        lens(g, x + 24, y + 24, speaking() ? 0.65F + 0.35F * Mth.sin(now * 0.9F) : 0.25F);
        trace(g, x + 46, y + 28, W - 60, now);
        Component time = Playback.time(play.entries().get(at));
        g.drawString(font, time, x + 46, y + 9, PAPER, false);
        Component count = Component.translatable("silence.tardis_rb.playback.count", at + 1, play.entries().size());
        g.drawString(font, count, x + W - 14 - font.width(count), y + 9, DIM, false);

        int left = (int) (now * PACE);
        int ly = y + 48;
        for (Line l : lines) {
            ly += l.gap;
            if (left <= 0) {
                break;
            }
            g.drawString(font, cut(l.text, left), x + 14, ly, l.colour, false);
            left -= l.length;
            ly += 11;
        }
        for (int i = 0; i < play.entries().size(); i++) {
            int tx = tick(i);
            boolean over = tickAt(mouseX, mouseY) == i;
            int c = i == at ? RED : over ? PAPER : i >= play.from() ? COPPER_LIT : DIM;
            g.fill(tx, y + tall - (i == at ? 15 : 13), tx + 2, y + tall - 6, c);
        }
    }

    private static FormattedCharSequence cut(FormattedCharSequence s, int letters) {
        return sink -> {
            int[] n = {0};
            FormattedCharSink some = (i, style, code) -> n[0]++ < letters && sink.accept(i, style, code);
            return s.accept(some);
        };
    }

    /** The recorder's red eye, brighter while it speaks. */
    private static void lens(GuiGraphics g, int cx, int cy, float lit) {
        for (int dy = -15; dy <= 15; dy++) {
            for (int dx = -15; dx <= 15; dx++) {
                float r = Mth.sqrt(dx * dx + dy * dy);
                int c;
                if (r > 15) {
                    continue;
                } else if (r > 12.5F) {
                    c = dx + dy < -4 ? COPPER_LIT : dx + dy > 6 ? COPPER_DARK : COPPER;
                } else if (r > 7) {
                    boolean hole = r > 8.6F && r < 11 && Math.floorMod((int) Math.round(Math.atan2(dy, dx) * 6
                            / Math.PI), 2) == 0;
                    c = hole ? 0xFF120E10 : 0xFF383237;
                } else {
                    float k = Mth.clamp(1.15F - r / 10, 0, 1) * (0.35F + 0.65F * lit);
                    c = 0xFF000000 | (int) (230 * k) << 16 | (int) (62 * k * k) << 8 | (int) (52 * k * k);
                }
                g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, c);
            }
        }
        g.fill(cx - 3, cy - 4, cx - 1, cy - 2, 0xB0FFD8CC);
    }

    /** The voice, drawn as it goes: syllables while it speaks, a flat hiss after. */
    private void trace(GuiGraphics g, int x, int y, int w, float now) {
        float loud = speaking() ? 1 : 0.12F;
        int head = (int) now;
        for (int i = 0; i < w; i += 2) {
            int t = head - (w - i) / 2;
            if (t < 0) {
                continue;
            }
            RandomSource r = RandomSource.create(t * 7919L + at * 31L);
            float syllable = 0.35F + 0.65F * Math.abs(Mth.sin(t * 0.55F + at) * Mth.sin(t * 0.17F));
            float then = t * PACE < length ? 1 : loud;
            int a = Math.round(8 * syllable * then * (0.4F + 0.6F * r.nextFloat()));
            g.fill(x + i, y + 4 - a, x + i + 1, y + 5 + a, 0xFF000000 | FADE[Math.min(3, i * 4 / w)]);
        }
    }

    private static final int[] FADE = {0x3E2422, 0x6E2E2A, 0xA33A32, 0xE0463A};

    private int tick(int i) {
        int n = play.entries().size();
        return width / 2 - (n * 6 - 4) / 2 + i * 6;
    }

    private int tickAt(double mx, double my) {
        int y = (height + tall) / 2;
        for (int i = 0; i < play.entries().size(); i++) {
            if (mx >= tick(i) - 2 && mx < tick(i) + 4 && my >= y - 17 && my < y - 3) {
                return i;
            }
        }
        return -1;
    }

    private void onward() {
        if (speaking()) {
            ticks = Mth.ceil(length / PACE);
        } else if (at == play.entries().size() - 1) {
            onClose();
        } else {
            go(at + 1);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int t = tickAt(mx, my);
        if (t >= 0) {
            go(t);
        } else {
            onward();
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        switch (key) {
            case GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_ENTER -> onward();
            case GLFW.GLFW_KEY_LEFT -> go(at - 1);
            case GLFW.GLFW_KEY_RIGHT -> go(at + 1);
            default -> {
                if (minecraft.options.keyInventory.matches(key, scan)) {
                    onClose();
                    return true;
                }
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
