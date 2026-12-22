package com.porcupinestudios.ringbearer.api.client.scry;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.ringbearer.api.scry.ScryNet;
import com.porcupinestudios.ringbearer.api.scry.Vision;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/**
 * Scrying (a palantír, a Radiant's sight). On the left, what can be looked at (places, players, others' stones; type
 * to filter); in the middle, an orb: a small turning model of the land and the figures on it, sharp when the vision is clear,
 * coarse, swirling and misted when it is vague. In a battle of wills a bar shows who is winning and a ring pulses with
 * it; press Space (or click the orb) on the pulse. Closing the screen looks away (and loses a battle).
 * Everything shown comes from the server ({@code scry/Scrying}).
 */
public class ScryScreen extends Screen {
    private static final int BG = 0xFF07080C;
    private static final int LIST_W = 150;
    private static final int ROW = 11;

    private final ResourceLocation art;
    private final Component hint;
    private final int glow;
    private final List<ScryNet.Entry> targets;
    private List<ScryNet.Entry> shown = List.of();
    private EditBox filter;
    private int scroll;
    private int selected = -1;
    private Vision vision;
    private ScryNet.BattleState battle;
    private boolean closedByServer;
    private long flashUntil;

    private ScryScreen(ResourceLocation art, Component title, Component hint, int glow,
            List<ScryNet.Entry> targets) {
        super(title);
        this.art = art;
        this.hint = hint;
        this.glow = glow;
        this.targets = targets;
    }

    /** Hooks the screen up to the server's packets. */
    public static void register() {
        ScryNet.openHandler = ScryScreen::open;
        ScryNet.visionHandler = ScryScreen::see;
        ScryNet.battleHandler = ScryScreen::battle;
        ScryNet.closedHandler = ScryScreen::closed;
    }

    public static void open(ScryNet.Open open) {
        Minecraft.getInstance().setScreen(new ScryScreen(open.art(), open.title(), open.hint(), open.glow(),
                open.targets()));
    }

    public static void see(Vision v) {
        if (Minecraft.getInstance().screen instanceof ScryScreen s) {
            s.vision = v;
        }
    }

    public static void battle(ScryNet.BattleState b) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ScryScreen s) {
            s.battle = b;
        } else if (!b.over()) { // you gazed back at one who looks on you: straight into the battle
            ScryScreen s = new ScryScreen(null, b.title(), Component.empty(), b.glow(), List.of()); // nothing to pick
            s.battle = b;
            mc.setScreen(s);
        }
    }

    public static void closed(Component why) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ScryScreen s) {
            s.closedByServer = true;
            mc.setScreen(null);
        }
    }

    @Override
    protected void init() {
        filter = new EditBox(font, 8, 22, LIST_W - 8, 14, Component.translatableWithFallback(
                "screen.ringbearer_api.scry.filter", "Search"));
        filter.setHint(Component.translatableWithFallback("screen.ringbearer_api.scry.filter", "Search"));
        filter.setResponder(s -> applyFilter());
        if (!targets.isEmpty()) {
            addRenderableWidget(filter);
        }
        applyFilter();
    }

    private void applyFilter() {
        String q = filter == null ? "" : filter.getValue().toLowerCase(Locale.ROOT);
        shown = targets.stream().filter(e -> q.isEmpty()
                || e.label().getString().toLowerCase(Locale.ROOT).contains(q)).toList();
        scroll = 0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        if (!closedByServer) {
            PacketDistributor.sendToServer(new ScryNet.Stop());
        }
        super.removed();
    }

    // --- layout ---

    private int listW() {
        return targets.isEmpty() ? 0 : LIST_W;
    }

    private int orbX() {
        return listW() + (width - listW()) / 2;
    }

    private int orbY() {
        return height / 2 - 6;
    }

    private int orbR() {
        return Math.max(20, Math.min((width - listW()) / 2 - 16, height / 2 - 34));
    }

    // --- input ---

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_SPACE && battle != null && !battle.over()) {
            push();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        double dx = mx - orbX();
        double dy = my - orbY();
        if (battle != null && !battle.over() && dx * dx + dy * dy <= orbR() * orbR()) {
            push();
            return true;
        }
        if (mx < listW() && my >= 40) {
            int i = scroll + (int) ((my - 40) / ROW);
            if (i >= 0 && i < shown.size()) {
                selected = targets.indexOf(shown.get(i));
                vision = null;
                PacketDistributor.sendToServer(new ScryNet.Gaze(art, shown.get(i).target()));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx < listW()) {
            int rows = Math.max(1, (height - 48) / ROW);
            scroll = Mth.clamp(scroll - (int) Math.signum(sy) * 3, 0, Math.max(0, shown.size() - rows));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    private void push() {
        PacketDistributor.sendToServer(new ScryNet.Push());
        flashUntil = System.currentTimeMillis() + 120;
    }

    // --- drawing ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, BG);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        if (!targets.isEmpty()) {
            drawList(g, mx, my);
        }
        float t = (Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime()) + partial;
        drawOrb(g, t);
        int cx = orbX();
        int r = orbR();
        g.drawCenteredString(font, title, cx, 8, 0xFFE0D8B0);
        if (vision != null) {
            g.drawCenteredString(font, vision.label(), cx, orbY() + r + 8, 0xFFC8C8D8);
        } else if (battle == null) {
            g.drawCenteredString(font, hint, cx, orbY() + r + 8, 0xFF808090);
        }
        if (battle != null) {
            drawBattle(g, t);
        }
    }

    private void drawList(GuiGraphics g, int mx, int my) {
        g.fill(0, 0, LIST_W + 4, height, 0xC0101018);
        g.drawString(font, Component.translatableWithFallback("screen.ringbearer_api.scry.look_at", "Look upon"),
                8, 8, 0xFFE0D8B0);
        int rows = Math.max(1, (height - 48) / ROW);
        for (int i = 0; i < rows && scroll + i < shown.size(); i++) {
            ScryNet.Entry e = shown.get(scroll + i);
            int y = 40 + i * ROW;
            boolean sel = targets.indexOf(e) == selected;
            boolean hover = mx < LIST_W && my >= y && my < y + ROW;
            if (sel || hover) {
                g.fill(4, y - 1, LIST_W, y + ROW - 1, sel ? 0x80405080 : 0x40303040);
            }
            String kind = switch (e.target().kind()) {
                case PLACE -> "◇ ";
                case PLAYER -> "☺ ";
                case FOCUS -> "● ";
            };
            g.drawString(font, font.plainSubstrByWidth(kind + e.label().getString(), LIST_W - 12), 8, y,
                    sel ? 0xFFFFFFFF : 0xFFB0B0C0);
        }
    }

    private void drawOrb(GuiGraphics g, float t) {
        int cx = orbX();
        int cy = orbY();
        int r = orbR();
        int color = vision != null ? vision.glow() : glow;
        g.enableScissor(cx - r, cy - r, cx + r, cy + r);
        g.fill(cx - r, cy - r, cx + r, cy + r, 0xFF0A0C12);
        float clarity = vision == null ? 0f : vision.clarity();
        if (vision != null && vision.size() > 0) {
            drawLand(g, vision, cx, cy, r, t);
        }
        drawMist(g, cx, cy, r, t, 1 - clarity, color, vision == null ? 0 : vision.seed());
        // the orb's own glow, stronger the less it shows
        int a = (int) (40 + 80 * (1 - clarity));
        g.fill(cx - r, cy - r, cx + r, cy + r, (a << 24) | (color & 0xFFFFFF));
        // round the square into an orb: paint the corners back
        for (int y = -r; y < r; y++) {
            int w = (int) Math.sqrt(Math.max(0, r * r - (y + 0.5) * (y + 0.5)));
            g.fill(cx - r, cy + y, cx - w, cy + y + 1, BG);
            g.fill(cx + w, cy + y, cx + r, cy + y + 1, BG);
        }
        g.disableScissor();
        ring(g, cx, cy, r + 1, 0xFF20232E, 2);
    }

    /** The land as turning columns, back to front; figures on top. */
    private void drawLand(GuiGraphics g, Vision v, int cx, int cy, int r, float t) {
        int n = v.size();
        float vague = 1 - v.clarity();
        double half = (n - 1) * v.step() / 2.0 + v.step() / 2.0;
        float s = (float) (r * 0.92 / (half * Math.sqrt(2)));
        float hs = s * 0.75f;
        double angle = t * 0.004;
        float sin = (float) Math.sin(angle);
        float cos = (float) Math.cos(angle);
        int floor = 0;
        for (short h : v.heights()) {
            floor = Math.min(floor, h);
        }
        floor -= 3;
        Integer[] order = new Integer[n * n];
        float[] depth = new float[n * n];
        for (int i = 0; i < n * n; i++) {
            order[i] = i;
            float dx = (i % n - (n - 1) / 2f) * v.step();
            float dz = (i / n - (n - 1) / 2f) * v.step();
            depth[i] = dx * sin + dz * cos;
        }
        Arrays.sort(order, (a, b) -> Float.compare(depth[a], depth[b]));
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        float hw = v.step() / 2f;
        float[][] corners = {{-hw, -hw}, {hw, -hw}, {hw, hw}, {-hw, hw}};
        float[] px = new float[4];
        float[] pyTop = new float[4];
        float[] pyBot = new float[4];
        for (int i : order) {
            int col = i % n;
            int row = i / n;
            float dx = (col - (n - 1) / 2f) * v.step();
            float dz = (row - (n - 1) / 2f) * v.step();
            float h = v.heights()[i];
            if (vague > 0) { // the land breathes and blurs in a vague vision
                h += (float) Math.sin(t * 0.05 + col * 0.7 + row * 0.4 + v.seed()) * vague * 1.5f;
            }
            for (int c = 0; c < 4; c++) {
                float wx = dx + corners[c][0];
                float wz = dz + corners[c][1];
                float rx = wx * cos - wz * sin;
                float rz = wx * sin + wz * cos;
                px[c] = cx + rx * s;
                pyTop[c] = cy + rz * s * 0.5f - h * hs;
                pyBot[c] = cy + rz * s * 0.5f - floor * hs;
            }
            int base = tint(v.colors()[i], vague, col, row, t, v.seed(), v.glow());
            quad(vc, m, px[0], pyTop[0], px[1], pyTop[1], px[2], pyTop[2], px[3], pyTop[3], base);
            // the two sides that face the viewer: edges whose outward normal points to +rz
            for (int c = 0; c < 4; c++) {
                int d = (c + 1) % 4;
                float nx = corners[c][0] + corners[d][0];
                float nz = corners[c][1] + corners[d][1];
                if (nx * sin + nz * cos > 0.01f) {
                    quad(vc, m, px[c], pyTop[c], px[d], pyTop[d], px[d], pyBot[d], px[c], pyBot[c],
                            shade(base, Math.abs(nx) > 0 ? 0.72f : 0.58f));
                }
            }
        }
        g.flush();
        // figures
        List<Vision.Figure> named = new ArrayList<>();
        for (Vision.Figure f : v.figures()) {
            float rx = f.x() * cos - f.z() * sin;
            float rz = f.x() * sin + f.z() * cos;
            float fx = cx + rx * s;
            float fy = cy + rz * s * 0.5f - (f.y()) * hs;
            int fc = switch (f.kind()) {
                case 0 -> 0xFFF4F0E0;
                case 2 -> 0xFFD04030;
                case 3 -> 0xFF80B060;
                default -> 0xFFE0B050;
            };
            int w = Math.max(1, Math.round(s * 0.5f));
            int hgt = Math.max(3, Math.round(hs * 1.8f));
            if (vague > 0.25f) { // a smudge, not a shape
                fc = (fc & 0xFFFFFF) | ((int) (255 * (0.35 + 0.4 * Math.abs(Math.sin(t * 0.1 + f.x())))) << 24);
                w += 1;
            }
            g.fill(Math.round(fx - w / 2f), Math.round(fy - hgt), Math.round(fx + w / 2f + 0.5f), Math.round(fy), fc);
            if (!f.name().isEmpty() && named.size() < 12) {
                named.add(f);
                g.pose().pushPose();
                g.pose().translate(fx, fy - hgt - 6, 0);
                g.pose().scale(0.5f, 0.5f, 1);
                String text = f.name() + (f.detail().isEmpty() ? "" : " · " + f.detail());
                g.drawCenteredString(font, text, 0, 0, 0xFFFFFFFF);
                g.pose().popPose();
            }
        }
    }

    /** Swirling motes of mist; {@code amount} 0 (none) to 1 (thick). */
    private void drawMist(GuiGraphics g, int cx, int cy, int r, float t, float amount, int color, int seed) {
        int motes = (int) (amount * 160);
        for (int i = 0; i < motes; i++) {
            double k = i * 2.39996 + seed;
            double rad = r * (0.15 + 0.85 * ((i * 0.61803) % 1.0));
            double a = k + t * (0.01 + 0.02 * ((i * 0.37) % 1.0)) * (i % 2 == 0 ? 1 : -1);
            int x = cx + (int) (Math.cos(a) * rad);
            int y = cy + (int) (Math.sin(a) * rad * 0.8);
            int size = 2 + (int) (amount * 6 * ((i * 0.13) % 1.0));
            int alpha = (int) (amount * 120 * (0.4 + 0.6 * Math.abs(Math.sin(t * 0.03 + i))));
            int c = mix(color, 0xC0C8D8, 0.5f);
            g.fill(x - size, y - size / 2, x + size, y + size / 2, (alpha << 24) | c);
        }
    }

    private void drawBattle(GuiGraphics g, float t) {
        int cx = orbX();
        int cy = orbY();
        int r = orbR();
        double phase = ((t - battle.start()) % battle.period() + battle.period()) % battle.period() / battle.period();
        double fromBeat = Math.min(phase, 1 - phase);
        boolean onBeat = fromBeat <= battle.window() / 2;
        // the pulse: a ring that closes on the orb and flares on the beat
        int pr = r + 4 + (int) ((1 - phase) * 14);
        int alpha = onBeat ? 255 : (int) (70 + 100 * (1 - fromBeat * 2));
        ring(g, cx, cy, pr, (alpha << 24) | (onBeat ? 0xFFE080 : 0xA090C0), onBeat ? 3 : 1);
        if (System.currentTimeMillis() < flashUntil) {
            ring(g, cx, cy, r + 3, 0xFFFFFFFF, 2);
        }
        // the balance
        int bw = Math.min(2 * r, 220);
        int by = cy + r + 22;
        g.fill(cx - bw / 2 - 1, by - 1, cx + bw / 2 + 1, by + 7, 0xFF000000);
        g.fill(cx - bw / 2, by, cx + bw / 2, by + 6, 0xFF2A2030);
        int len = (int) (battle.lead() * bw / 2);
        if (len > 0) {
            g.fill(cx, by, cx + len, by + 6, 0xFFE0B040);
        } else if (len < 0) {
            g.fill(cx + len, by, cx, by + 6, 0xFF9030A0);
        }
        g.fill(cx, by - 2, cx + 1, by + 8, 0xFFFFFFFF);
        Component line;
        if (battle.over()) {
            line = battle.won() ? Component.translatableWithFallback("screen.ringbearer_api.scry.won", "Your will prevails")
                    : Component.translatableWithFallback("screen.ringbearer_api.scry.lost", "Your will breaks");
        } else {
            line = Component.translatableWithFallback("screen.ringbearer_api.scry.battle",
                    "%s presses on your mind. Space on the pulse", battle.foe());
        }
        g.drawCenteredString(font, line, cx, by + 12, battle.over() ? 0xFFFFE080 : 0xFFE0A0A0);
    }

    // --- helpers ---

    private static void ring(GuiGraphics g, int cx, int cy, int r, int argb, int thick) {
        int steps = Math.max(24, r * 3);
        for (int i = 0; i < steps; i++) {
            double a = i * Math.PI * 2 / steps;
            int x = cx + (int) Math.round(Math.cos(a) * r);
            int y = cy + (int) Math.round(Math.sin(a) * r);
            g.fill(x, y, x + thick, y + thick, argb);
        }
    }

    /** One quad, wound as GuiGraphics.fill winds its own. */
    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2,
            float x3, float y3, int argb) {
        float area = (x0 * y1 - x1 * y0) + (x1 * y2 - x2 * y1) + (x2 * y3 - x3 * y2) + (x3 * y0 - x0 * y3);
        if (area > 0) {
            vc.addVertex(m, x3, y3, 0).setColor(argb);
            vc.addVertex(m, x2, y2, 0).setColor(argb);
            vc.addVertex(m, x1, y1, 0).setColor(argb);
            vc.addVertex(m, x0, y0, 0).setColor(argb);
        } else {
            vc.addVertex(m, x0, y0, 0).setColor(argb);
            vc.addVertex(m, x1, y1, 0).setColor(argb);
            vc.addVertex(m, x2, y2, 0).setColor(argb);
            vc.addVertex(m, x3, y3, 0).setColor(argb);
        }
    }

    /** A column's colour: its own when clear; washed toward the stone's glow and flickering when vague. */
    private static int tint(int rgb, float vague, int col, int row, float t, int seed, int glow) {
        if (rgb == 0) {
            rgb = 0x303038;
        }
        float n = (float) Math.sin(col * 12.9898 + row * 78.233 + seed + t * 0.04) * 0.5f + 0.5f;
        int c = mix(rgb, mix(glow, 0x8890A0, 0.5f), vague * (0.45f + 0.35f * n));
        return 0xFF000000 | c;
    }

    private static int shade(int argb, float f) {
        int r = (int) (((argb >> 16) & 0xFF) * f);
        int gr = (int) (((argb >> 8) & 0xFF) * f);
        int b = (int) ((argb & 0xFF) * f);
        return (argb & 0xFF000000) | (r << 16) | (gr << 8) | b;
    }

    private static int mix(int a, int b, float f) {
        f = Mth.clamp(f, 0, 1);
        int r = (int) (((a >> 16) & 0xFF) * (1 - f) + ((b >> 16) & 0xFF) * f);
        int gr = (int) (((a >> 8) & 0xFF) * (1 - f) + ((b >> 8) & 0xFF) * f);
        int bl = (int) ((a & 0xFF) * (1 - f) + (b & 0xFF) * f);
        return (r << 16) | (gr << 8) | bl;
    }
}
