package com.porcupinestudios.tardisrb.client;

import com.mojang.math.Axis;
import com.porcupinestudios.tardisrb.net.BlindNet;
import com.porcupinestudios.tardisrb.net.BlindNet.Order;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The first rough blind flight screen (docs/blind-flight.md): plain shapes, no art. On the ground it is a chart of the
 * vortex's currents to plan a route on (click to add a leg, drag to move, scroll to zoom). In flight the same chart
 * stays open without the ship on it, next to a compass, throttle and clock. After landing it shows the way the ship
 * really went over the way that was planned.
 */
public final class BlindFlightScreen extends Screen {
    private static final int PANEL = 132;
    private static final int BRIGHT = 0xFF66D9EF;
    private static final int FAINT = 0xFF56606E;
    private static final int ROUTE = 0xFFFFD866;
    private static final int TRACK = 0xFFFF6E5E;
    private static final int FIX = 0xFF8CE99A;
    private static final int TEXT = 0xFFE6E6E6;
    private static final int LABEL = 0xFF9AA4B2;

    /** The planned legs' ends (x, z), and the view: kept while the game runs, so closing the screen loses nothing. */
    private static final List<double[]> route = new ArrayList<>();
    private static String routeWorld = "";
    private static int[] routeStart;
    private static double scale = 6;

    private CompoundTag state;
    private CompoundTag chart;
    private double midX;
    private double midZ;
    private double heading;
    private int throttle;
    private String said = "";
    private int ticks;
    private boolean chartStale = true;
    private boolean moved;

    private BlindFlightScreen(CompoundTag state) {
        super(Component.translatableWithFallback("tardis_rb.blind.title", "Flight chart"));
        this.state = state;
        midX = state.getInt("start_x");
        midZ = state.getInt("start_z");
        take(state, true);
    }

    public static void state(BlindNet.State packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof BlindFlightScreen open) {
            open.take(packet.tag(), false);
        } else if (packet.tag().getBoolean("open")) {
            mc.setScreen(new BlindFlightScreen(packet.tag()));
        }
    }

    public static void chart(BlindNet.Chart packet) {
        if (Minecraft.getInstance().screen instanceof BlindFlightScreen open) {
            open.chart = packet.tag();
        }
    }

    private void take(CompoundTag now, boolean first) {
        boolean was = flying();
        state = now;
        if (first || was != flying()) {
            heading = state.getDouble("ordered");
            throttle = state.getInt("throttle");
            chartStale = true;
            if (!first) {
                rebuildWidgets();
            }
        }
        if (!state.getString("dimension").equals(routeWorld)) {
            route.clear();
            routeStart = null;
            routeWorld = state.getString("dimension");
        }
        if (state.contains("said")) {
            said = state.getString("said");
        }
    }

    private boolean flying() {
        return state.getBoolean("flying");
    }

    // ---- buttons and keys ----

    @Override
    protected void init() {
        int x = width - PANEL + 6;
        int w = PANEL - 12;
        int y = height - 24;
        if (flying()) {
            button("home", "Go back (give up)", x, y, w, () -> send(Order.HOME));
            button("land", "Come down here (L)", x, y - 22, w, () -> send(Order.LAND));
            button("fix", "Position fix (F)", x, y - 44, w, () -> send(Order.FIX));
        } else {
            button("launch", "Take off", x, y, w, () -> {
                said = "";
                send(Order.LAUNCH);
            });
            button("undo", "Undo", x, y - 22, w / 2 - 1, () -> {
                if (!route.isEmpty()) {
                    route.remove(route.size() - 1);
                }
            });
            button("clear", "Clear", x + w / 2 + 1, y - 22, w / 2 - 1, () -> {
                route.clear();
                routeStart = null;
            });
        }
    }

    private void button(String key, String text, int x, int y, int w, Runnable press) {
        addRenderableWidget(Button.builder(Component.translatableWithFallback("tardis_rb.blind." + key, text),
                b -> press.run()).bounds(x, y, w, 20).build());
    }

    private static void send(String action) {
        PacketDistributor.sendToServer(new Order(action));
    }

    private void steer(double turn, int notches) {
        heading = Mth.positiveModulo(heading + turn, 360.0);
        throttle = Mth.clamp(throttle + notches, 0, state.getInt("notches"));
        PacketDistributor.sendToServer(new Order(Order.STEER, heading, throttle, 0));
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (flying()) {
            int turn = hasShiftDown() ? 1 : 5;
            switch (key) {
                case GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_LEFT -> steer(-turn, 0);
                case GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_RIGHT -> steer(turn, 0);
                case GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_UP -> steer(0, 1);
                case GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_DOWN -> steer(0, -1);
                case GLFW.GLFW_KEY_F -> send(Order.FIX);
                case GLFW.GLFW_KEY_L -> send(Order.LAND);
                default -> {
                    return super.keyPressed(key, scan, modifiers);
                }
            }
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    // ---- the chart's mouse ----

    private boolean overChart(double mx, double my) {
        return mx < width - PANEL && my >= 0 && my < height;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        moved = false;
        return super.mouseClicked(mx, my, button) || overChart(mx, my);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!overChart(mx, my)) {
            return super.mouseDragged(mx, my, button, dx, dy);
        }
        moved = true;
        midX -= dx * scale;
        midZ -= dy * scale;
        chartStale = true;
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (!moved && !flying() && button == 0 && overChart(mx, my)) {
            addLeg(worldX(mx), worldZ(my));
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    /** For the preview: a leg that ends this far from the start. */
    void addLegFromStart(double dx, double dz) {
        addLeg(state.getInt("start_x") + dx, state.getInt("start_z") + dz);
    }

    private void addLeg(double x, double z) {
        if (routeStart == null || routeStart[0] != state.getInt("start_x") || routeStart[1] != state.getInt("start_z")) {
            route.clear(); // a new flight from somewhere else
            routeStart = new int[] {state.getInt("start_x"), state.getInt("start_z")};
        }
        route.add(new double[] {x, z});
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (!overChart(mx, my)) {
            return false;
        }
        double x = worldX(mx);
        double z = worldZ(my);
        scale = Mth.clamp(scale * Math.pow(1.25, -sy), 0.5, 64);
        midX = x - (mx - chartMidX()) * scale;
        midZ = z - (my - chartMidY()) * scale;
        chartStale = true;
        return true;
    }

    private double chartMidX() {
        return (width - PANEL) / 2.0;
    }

    private double chartMidY() {
        return height / 2.0;
    }

    private double worldX(double mx) {
        return midX + (mx - chartMidX()) * scale;
    }

    private double worldZ(double my) {
        return midZ + (my - chartMidY()) * scale;
    }

    private float screenX(double x) {
        return (float) (chartMidX() + (x - midX) / scale);
    }

    private float screenY(double z) {
        return (float) (chartMidY() + (z - midZ) / scale);
    }

    @Override
    public void tick() {
        ticks++;
        if (ticks % 20 == 0) {
            send(Order.WATCH);
        }
        if (chartStale && ticks % 4 == 0) {
            chartStale = false;
            double step = Math.max(12, Math.max((width - PANEL) / 38.0, height / 28.0)) * scale;
            PacketDistributor.sendToServer(new Order(Order.CHART, midX, midZ, step));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false; // the ship flies on
    }

    // ---- drawing ----

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xFF0C1016);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g, mouseX, mouseY, partial);
        g.enableScissor(0, 0, width - PANEL, height);
        currents(g);
        route(g);
        int[] track = state.getIntArray("last_track");
        for (int i = 0; i + 3 < track.length; i += 2) {
            line(g, track[i], track[i + 1], track[i + 2], track[i + 3], TRACK, 2);
        }
        mark(g, state.getInt("start_x"), state.getInt("start_z"), TEXT, flying() ? "Took off" : "The TARDIS");
        if (state.contains("fix_x")) {
            mark(g, state.getDouble("fix_x"), state.getDouble("fix_z"), FIX,
                    "Fix at " + clock(state.getInt("fix_ticks")));
        }
        readout(g, mouseX, mouseY);
        g.disableScissor();
        panel(g);
        for (var w : renderables) {
            w.render(g, mouseX, mouseY, partial);
        }
    }

    private void currents(GuiGraphics g) {
        if (chart == null) {
            return;
        }
        int[] vx = chart.getIntArray("vx");
        int[] vz = chart.getIntArray("vz");
        byte[] known = chart.getByteArray("known");
        int wide = com.porcupinestudios.tardisrb.flight.blind.BlindFlight.CHART_WIDE;
        double step = chart.getDouble("step");
        float cell = (float) (step / scale);
        for (int i = 0; i < vx.length; i++) {
            float x = screenX(chart.getDouble("x0") + i % wide * step);
            float y = screenY(chart.getDouble("z0") + i / wide * step);
            if (x < -cell || y < -cell || x > width - PANEL + cell || y > height + cell) {
                continue;
            }
            if (known[i] != 0) {
                int half = Mth.ceil(cell / 2);
                g.fill((int) x - half, (int) y - half, (int) x + half, (int) y + half, 0xFF14202C);
            }
        }
        for (int i = 0; i < vx.length; i++) {
            float x = screenX(chart.getDouble("x0") + i % wide * step);
            float y = screenY(chart.getDouble("z0") + i / wide * step);
            double speed = Math.hypot(vx[i], vz[i]) / 100;
            if (speed < 0.05 || x < -cell || y < -cell || x > width - PANEL + cell || y > height + cell) {
                continue;
            }
            float length = (float) Mth.clamp(cell * speed / 10, 2, cell * 0.95);
            arrow(g, x, y, (float) Math.atan2(vz[i], vx[i]), length, known[i] != 0 ? BRIGHT : FAINT);
        }
    }

    private static void arrow(GuiGraphics g, float x, float y, float angle, float length, int colour) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.mulPose(Axis.ZP.rotation(angle));
        pose.scale(length / 16, Math.max(0.5F, length / 16), 1);
        g.fill(-8, 0, 7, 1, colour);
        g.fill(4, -2, 6, 3, colour);
        g.fill(6, -1, 8, 2, colour);
        pose.popPose();
    }

    private void line(GuiGraphics g, double x1, double z1, double x2, double z2, int colour, int thick) {
        float ax = screenX(x1);
        float ay = screenY(z1);
        float bx = screenX(x2);
        float by = screenY(z2);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(ax, ay, 0);
        pose.mulPose(Axis.ZP.rotation((float) Math.atan2(by - ay, bx - ax)));
        pose.scale((float) Math.hypot(bx - ax, by - ay) / 100, thick / 2F, 1);
        g.fill(0, -1, 100, 1, colour);
        pose.popPose();
    }

    private void route(GuiGraphics g) {
        if (routeStart == null) {
            return;
        }
        double x = routeStart[0];
        double z = routeStart[1];
        for (int i = 0; i < route.size(); i++) {
            double[] p = route.get(i);
            line(g, x, z, p[0], p[1], ROUTE, 1);
            mark(g, p[0], p[1], ROUTE, String.valueOf(i + 1));
            x = p[0];
            z = p[1];
        }
    }

    private void mark(GuiGraphics g, double x, double z, int colour, String text) {
        int sx = Math.round(screenX(x));
        int sy = Math.round(screenY(z));
        g.fill(sx - 2, sy - 2, sx + 3, sy + 3, 0xFF000000);
        g.fill(sx - 1, sy - 1, sx + 2, sy + 2, colour);
        g.drawString(font, text, sx + 5, sy - 4, colour);
    }

    /** What is under the mouse: where it is, and the current there. */
    private void readout(GuiGraphics g, int mx, int my) {
        if (!overChart(mx, my)) {
            return;
        }
        String text = Mth.floor(worldX(mx)) + ", " + Mth.floor(worldZ(my));
        if (chart != null) {
            int wide = com.porcupinestudios.tardisrb.flight.blind.BlindFlight.CHART_WIDE;
            int cx = (int) Math.round((worldX(mx) - chart.getDouble("x0")) / chart.getDouble("step"));
            int cz = (int) Math.round((worldZ(my) - chart.getDouble("z0")) / chart.getDouble("step"));
            int i = cz * wide + cx;
            int[] vx = chart.getIntArray("vx");
            if (cx >= 0 && cx < wide && i >= 0 && i < vx.length) {
                double x = vx[i] / 100.0;
                double z = chart.getIntArray("vz")[i] / 100.0;
                text += "   current " + String.format("%.1f", Math.hypot(x, z)) + " blocks/s toward "
                        + bearing(x, z) + (chart.getByteArray("known")[i] != 0 ? "" : " (uncharted: a rough guess)");
            }
        }
        g.fill(4, height - 16, 10 + font.width(text), height - 4, 0xC0000000);
        g.drawString(font, text, 7, height - 14, TEXT);
    }

    private void panel(GuiGraphics g) {
        int x = width - PANEL + 6;
        g.fill(width - PANEL, 0, width, height, 0xFF1B212B);
        int y = 8;
        g.drawString(font, title, x, y, TEXT);
        y += 14;
        y = value(g, x, y, "Charge", state.getLong("charge") + " / " + state.getLong("charge_cap"));
        if (flying()) {
            double now = state.getDouble("heading");
            compass(g, width - PANEL / 2, y + 30, now);
            y += 64;
            y = value(g, x, y, "Heading", degrees(now));
            y = value(g, x, y, "Ordered (A, D)", degrees(heading));
            y = value(g, x, y, "Throttle (W, S)", throttle + " / " + state.getInt("notches"));
            y = value(g, x, y, "Engine speed", String.format("%.0f", state.getDouble("speed")));
            y = value(g, x, y, "Clock", clock(state.getInt("ticks")));
            y = value(g, x, y, "Fixes left", state.getInt("fix_level") > 0 ? "any" : "" + state.getInt("fixes"));
        }
        y += 4;
        legs(g, x, y);
        if (!said.isEmpty()) {
            int lines = font.split(Component.literal(said), PANEL - 12).size();
            g.drawWordWrap(font, Component.literal(said), x, height - (flying() ? 74 : 52) - lines * 9, PANEL - 12,
                    TRACK);
        }
    }

    /** The plan: each leg's heading, length and time at full throttle in still vortex. */
    private void legs(GuiGraphics g, int x, int y) {
        if (route.isEmpty() || routeStart == null) {
            if (!flying()) {
                g.drawWordWrap(font, Component.translatableWithFallback("tardis_rb.blind.help",
                        "Click the chart to plan a route. The arrows are currents: they will push you, so aim off."),
                        x, y, PANEL - 12, LABEL);
            }
            return;
        }
        g.drawString(font, "Plan (still vortex)", x, y, LABEL);
        y += 11;
        double px = routeStart[0];
        double pz = routeStart[1];
        double speed = Math.max(1, state.getDouble("full_speed"));
        for (int i = 0; i < route.size() && y < height - 90; i++) {
            double[] p = route.get(i);
            double length = Math.hypot(p[0] - px, p[1] - pz);
            g.drawString(font, (i + 1) + ": " + bearing(p[0] - px, p[1] - pz) + " " + Math.round(length) + " "
                    + clock((int) (length / speed * 20)), x, y, ROUTE);
            y += 10;
            px = p[0];
            pz = p[1];
        }
        int[] track = state.getIntArray("last_track");
        if (!flying() && track.length >= 2 && track[0] == routeStart[0] && track[1] == routeStart[1]) {
            double off = Math.hypot(track[track.length - 2] - px, track[track.length - 1] - pz);
            g.drawString(font, "Missed by " + Math.round(off), x, y + 2, TRACK);
        }
    }

    private int value(GuiGraphics g, int x, int y, String label, String value) {
        g.drawString(font, label, x, y, LABEL);
        g.drawString(font, value, width - 6 - font.width(value), y, TEXT);
        return y + 11;
    }

    private void compass(GuiGraphics g, int x, int y, double now) {
        for (int d = 0; d < 360; d += 15) {
            double a = Math.toRadians(d);
            int r = 26;
            int px = (int) Math.round(x + Math.sin(a) * r);
            int py = (int) Math.round(y - Math.cos(a) * r);
            g.fill(px, py, px + 1, py + 1, d % 90 == 0 ? TEXT : LABEL);
        }
        g.drawCenteredString(font, "N", x, y - 24, TEXT);
        needle(g, x, y, heading, 0xFF6A7382);
        needle(g, x, y, now, BRIGHT);
    }

    private static void needle(GuiGraphics g, int x, int y, double degrees, int colour) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + 0.5F, y + 0.5F, 0);
        pose.mulPose(Axis.ZP.rotationDegrees((float) degrees));
        g.fill(-1, -20, 1, 0, colour);
        pose.popPose();
    }

    private static String bearing(double x, double z) {
        return degrees(Math.toDegrees(Math.atan2(x, -z)));
    }

    private static String degrees(double d) {
        return String.format("%03d\u00b0", Math.floorMod(Math.round(d), 360));
    }

    private static String clock(int ticks) {
        int s = ticks / 20;
        return s / 60 + ":" + String.format("%02d", s % 60);
    }
}
