package com.porcupinestudios.tardisrb.client.time;

import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.time.gear.TimeText;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The timeline (1.7.10's TimelineScreen, redrawn): one lane per player with a bar for each time they were online,
 * trips through time as violet hatched spans on the traveller's lane with an arc from where they left, markers as
 * red pins, the ages as bands under the axis, and the days along the top. Stretches when nobody was on or
 * travelling are squeezed into a narrow break. Scroll to zoom, drag to move, click to pick a moment: the glasses can
 * then look at it, the watch jump to it.
 */
public class TimelineScreen extends Screen {
    private static final int MARGIN = 12;
    private static final int GAP = 10;
    private static final int LANE_MIN = 15;
    private static final int LANE_MAX = 24;
    private static final double MAX_SCALE = 1.5;
    /** Axis steps (ticks): seconds when zoomed in, then minutes, hours, days. */
    private static final long[] STEPS = {20, 100, 200, 600, 1200, 6000, 12000, 24000 / 24, 24000 / 12,
        24000 / 6, 24000 / 4, 24000 / 2, 24000, 48000, 24000 * 7, 24000 * 30, 24000 * 100, 24000 * 365};

    private final TimeNet.Timeline d;
    /** Busy pieces of time, in order: starts, ends, and the busy ticks before each. */
    private long[] pa;
    private long[] pb;
    private long[] cum;
    private long busy;
    private double scale;
    private double fit;
    private double pan;
    private int left;
    private int right;
    private int top;
    private int lanesTop;
    private int lanesBottom;
    private int nameW;
    /** Lane height: roomier when few players. */
    private int lane = LANE_MIN;
    private long picked = -1;
    private TimeNet.Timeline.Mark pickedMark;
    private boolean dragging;
    private boolean moved;
    private double downX;
    private double downPan;
    private final Map<UUID, Integer> colours = new HashMap<>();
    private final List<Pill> pills = new ArrayList<>();
    private Pill main;
    private Pill addMark;
    private Pill delMark;
    private EditBox markName;

    protected TimelineScreen(TimeNet.Timeline d) {
        super(Component.translatableWithFallback("tardis_rb.timeline.title", "Timeline"));
        this.d = d;
        for (int i = 0; i < d.rows().size(); i++) {
            colours.put(d.rows().get(i).player(), TimeUi.PLAYERS[i % TimeUi.PLAYERS.length]);
        }
        pieces();
        if (d.youAt() != Long.MIN_VALUE) {
            picked = Math.max(0, d.youAt());
        }
    }

    static void show(TimeNet.Timeline d) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TimelineScreen old) {
            TimelineScreen n = new TimelineScreen(d);
            n.scale = old.scale;
            n.pan = old.pan;
            n.picked = old.picked;
            mc.setScreen(n);
        } else {
            mc.setScreen(new TimelineScreen(d));
        }
    }

    /** Busy time: someone on, a trip's departure and its stay, markers, the last day; the rest is squeezed. */
    private void pieces() {
        List<long[]> spans = new ArrayList<>();
        for (TimeNet.Timeline.Row r : d.rows()) {
            for (int i = 0; i + 1 < r.spans().length; i += 2) {
                spans.add(new long[] {r.spans()[i], Math.max(r.spans()[i] + 20, r.spans()[i + 1])});
            }
        }
        for (TimeNet.Timeline.Trip t : d.trips()) {
            spans.add(new long[] {t.left() - 200, t.left() + 200});
            spans.add(new long[] {Math.max(0, t.moment()), Math.max(0, t.moment()) + Math.max(200, t.stayed())});
        }
        for (TimeNet.Timeline.Mark m : d.marks()) {
            spans.add(new long[] {m.tick() - 600, m.tick() + 600});
        }
        if (d.youAt() != Long.MIN_VALUE) {
            spans.add(new long[] {Math.max(0, d.youAt()) - 600, Math.max(0, d.youAt()) + 600});
        }
        spans.add(new long[] {Math.max(0, d.now() - 24000), d.now()});
        spans.replaceAll(s -> new long[] {Math.max(0, s[0]), Math.min(d.now(), s[1])});
        spans.removeIf(s -> s[1] < s[0]);
        spans.sort((a, b) -> Long.compare(a[0], b[0]));
        long merge = 2400;
        List<long[]> out = new ArrayList<>();
        for (long[] s : spans) {
            if (!out.isEmpty() && s[0] <= out.get(out.size() - 1)[1] + merge) {
                out.get(out.size() - 1)[1] = Math.max(out.get(out.size() - 1)[1], s[1]);
            } else {
                out.add(new long[] {s[0], s[1]});
            }
        }
        int n = out.size();
        pa = new long[n];
        pb = new long[n];
        cum = new long[n];
        long c = 0;
        for (int i = 0; i < n; i++) {
            pa[i] = out.get(i)[0];
            pb[i] = Math.max(out.get(i)[1], pa[i] + 1);
            cum[i] = c;
            c += pb[i] - pa[i];
        }
        busy = Math.max(1, c);
    }

    @Override
    protected void init() {
        nameW = 56;
        for (TimeNet.Timeline.Row r : d.rows()) {
            nameW = Math.max(nameW, font.width(r.name()) + 26);
        }
        nameW = Math.min(nameW, 120);
        left = MARGIN + nameW;
        right = width - MARGIN - 8;
        top = 44;
        lanesTop = top + 30 + (d.ages().isEmpty() ? 0 : 14);
        lanesBottom = height - 40;
        lane = Math.max(LANE_MIN, Math.min(LANE_MAX, (lanesBottom - lanesTop) / Math.max(1, d.rows().size())));
        int avail = right - left - (pa.length - 1) * GAP;
        fit = Math.min(MAX_SCALE, Math.max(1e-7, avail / (double) busy));
        if (scale < fit) {
            scale = fit;
            pan = 0;
        }
        clampPan();
        pills.clear();
        int y = height - 26;
        boolean watch = d.from() == TimeNet.Timeline.FROM_WATCH;
        main = new Pill(watch ? Component.translatableWithFallback("tardis_rb.timeline.jump", "Jump here")
                : Component.translatableWithFallback("tardis_rb.timeline.view", "View this moment"), true, () -> {
                    if (picked >= 0) {
                        TimeClient.send(watch ? TimeNet.Control.JUMP : TimeNet.Control.VIEW, picked);
                        onClose();
                    }
                });
        int x = MARGIN;
        pills.add(main.at(x, y, Pill.width(font, main.label) + 8));
        x += main.w + 6;
        if (!watch) {
            Pill present = new Pill(Component.translatableWithFallback("tardis_rb.timeline.present",
                    "Back to the present"), false, () -> {
                        TimeClient.send(TimeNet.Control.STOP, 0);
                        onClose();
                    });
            present.enabled = TimeClient.view.active();
            pills.add(present.at(x, y, Pill.width(font, present.label)));
        }
        Pill done = new Pill(Component.translatableWithFallback("gui.done", "Done"), false, this::onClose);
        pills.add(done.at(width - MARGIN - 64, y, 64));
        delMark = new Pill(Component.translatableWithFallback("tardis_rb.timeline.unmark", "Delete marker"), false,
                () -> {
                    if (pickedMark != null) {
                        TimeClient.send(TimeNet.Control.MARK_DELETE, pickedMark.id());
                        pickedMark = null;
                    }
                });
        int dw = Pill.width(font, delMark.label);
        pills.add(delMark.at(done.x - 6 - dw, y, dw));
        addMark = new Pill(Component.translatableWithFallback("tardis_rb.timeline.mark", "Add marker"), false,
                this::startNaming);
        int aw = Pill.width(font, addMark.label);
        pills.add(addMark.at(delMark.x - 6 - aw, y, aw));
        markName = new EditBox(font, addMark.x - 130, y + 1, 124, 16,
                Component.translatableWithFallback("tardis_rb.timeline.mark_name", "Marker name"));
        markName.setMaxLength(48);
        markName.setVisible(false);
        markName.setHint(Component.translatableWithFallback("tardis_rb.timeline.mark_hint", "Name it, then Enter")
                .withStyle(s -> s.withColor(TimeUi.FAINT)));
        addRenderableWidget(markName);
    }

    private void startNaming() {
        if (picked < 0) {
            return;
        }
        markName.setVisible(true);
        markName.setValue("");
        setFocused(markName);
        markName.setFocused(true);
    }

    // ------------------------------------------------------------------ time <-> x

    private double fullWidth() {
        return busy * scale + (pa.length - 1) * GAP;
    }

    private void clampPan() {
        double over = fullWidth() - (right - left);
        pan = over <= 0 ? over : Math.max(0, Math.min(over, pan));
    }

    /** The x of a moment (in a squeezed gap: part way across the break). */
    private double x(long t) {
        int i = piece(t);
        if (i < 0) {
            return left - pan;
        }
        if (t <= pb[i]) {
            return left + (cum[i] + Math.max(0, t - pa[i])) * scale + i * GAP - pan;
        }
        if (i + 1 >= pa.length) {
            return left + (cum[i] + pb[i] - pa[i]) * scale + i * GAP - pan;
        }
        double f = (t - pb[i]) / (double) Math.max(1, pa[i + 1] - pb[i]);
        return left + (cum[i] + pb[i] - pa[i]) * scale + i * GAP + f * GAP - pan;
    }

    /** The last piece starting at or before t (-1 before the first). */
    private int piece(long t) {
        int i = Arrays.binarySearch(pa, t);
        return i >= 0 ? i : -i - 2;
    }

    /** The moment at an x. */
    private long time(double px) {
        double v = px - left + pan;
        for (int i = 0; i < pa.length; i++) {
            double start = cum[i] * scale + i * GAP;
            double end = start + (pb[i] - pa[i]) * scale;
            if (v <= end || i == pa.length - 1) {
                if (v < start && i > 0) {
                    double f = (v - (start - GAP)) / GAP;
                    return pb[i - 1] + Math.round(f * (pa[i] - pb[i - 1]));
                }
                return Math.max(0, Math.min(d.now(), pa[i] + Math.round(Math.max(0, v - start) / scale)));
            }
        }
        return d.now();
    }

    /** The clock reading at a moment, from the days' starts (between them, evenly). */
    private long dayTime(long t) {
        long[] s = d.dayStarts();
        if (s.length == 0) {
            return t;
        }
        int i = Arrays.binarySearch(s, t);
        i = i >= 0 ? i : -i - 2;
        if (i < 0) {
            return (long) d.firstDay() * 24000 + (t - s[0]);
        }
        long start = s[i];
        long next = i + 1 < s.length ? s[i + 1] : start + 24000;
        double f = (t - start) / (double) Math.max(1, next - start);
        return (long) (d.firstDay() + i) * 24000 + Math.round(Math.min(f, i + 1 < s.length ? 1 : f) * 24000);
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fillGradient(0, 0, width, height, 0xE00A0C11, 0xF0080A0E);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        header(g);
        TimeUi.panel(g, MARGIN, top, width - MARGIN, lanesBottom + 4);
        g.enableScissor(left, top, right + 6, lanesBottom + 4);
        gaps(g);
        axis(g);
        ages(g);
        lanes(g);
        marks(g, mx, my);
        cursor(g, mx, my);
        g.disableScissor();
        names(g);
        footer(g, mx, my);
        tooltip(g, mx, my);
    }

    private void header(GuiGraphics g) {
        TimeUi.iconHourglass(g, MARGIN + 2, 15, TimeUi.GOLD);
        g.drawString(font, title, MARGIN + 14, 15, TimeUi.TEXT, false);
        Component tag = d.from() == TimeNet.Timeline.FROM_WATCH
                ? Component.translatableWithFallback("tardis_rb.timeline.by_watch", "TIME WATCH")
                : Component.translatableWithFallback("tardis_rb.timeline.by_glasses", "CHRONO-GLASSES");
        TimeUi.pill(g, font, MARGIN + 20 + font.width(title), 13, tag, TimeUi.DIM, TimeUi.RAISED);
        Component now = Component.translatableWithFallback("tardis_rb.timeline.now", "Now  %s",
                TimeText.stamp(dayTime(d.now())));
        g.drawString(font, now, width - MARGIN - font.width(now), 15, TimeUi.DIM, false);
        String help = Component.translatableWithFallback("tardis_rb.timeline.help",
                "Scroll to zoom  ·  drag to move  ·  click to pick a moment").getString();
        TimeUi.small(g, font, help, MARGIN + 1, 29, TimeUi.FAINT);
    }

    /** The squeezed breaks: a darker column with a zig-zag. */
    private void gaps(GuiGraphics g) {
        for (int i = 0; i + 1 < pa.length; i++) {
            double gx = x(pb[i]);
            if (gx + GAP < left || gx > right) {
                continue;
            }
            int x0 = (int) Math.round(gx) + 2;
            int x1 = x0 + GAP - 4;
            g.fill(x0, top + 2, x1, lanesBottom + 2, 0x60000000);
            for (int y = top + 4; y < lanesBottom; y += 6) {
                TimeUi.line(g, x0, y, x1, y + 3, 1, 0x30FFFFFF);
                TimeUi.line(g, x1, y + 3, x0, y + 6, 1, 0x30FFFFFF);
            }
        }
    }

    private void axis(GuiGraphics g) {
        int y = top + 6;
        TimeUi.rule(g, left, right, y + 12);
        long step = STEPS[STEPS.length - 1];
        for (long s : STEPS) {
            if (s * scale >= 64) {
                step = s;
                break;
            }
        }
        int lastLabel = Integer.MIN_VALUE;
        long[] days = d.dayStarts();
        if (step >= 24000) {
            long every = step / 24000;
            for (int i = 0; i < days.length; i++) {
                long dayNo = d.firstDay() + i + 1L;
                if (dayNo % every != 0 && every > 1) {
                    continue;
                }
                lastLabel = tick(g, days[i], Component.translatableWithFallback("tardis_rb.timeline.day", "Day %s",
                        dayNo).getString(), y, lastLabel, true);
            }
            return;
        }
        for (int i = 0; i < pa.length; i++) {
            if (x(pb[i]) < left - 40 || x(pa[i]) > right + 40) {
                continue;
            }
            // first tick at a round clock reading inside the piece
            long dt = dayTime(pa[i]);
            long first = pa[i] + Math.floorMod(-dt, step);
            for (long t = first; t <= pb[i]; t += step) {
                double px = x(t);
                if (px < left - 40) {
                    continue;
                }
                if (px > right + 40) {
                    break;
                }
                long dayT = dayTime(t);
                boolean dayStart = Math.floorMod(dayT, 24000) < step;
                String label = dayStart ? Component.translatableWithFallback("tardis_rb.timeline.day", "Day %s",
                        TimeText.day(dayT)).getString() : TimeText.clock(dayT);
                lastLabel = tick(g, t, label, y, lastLabel, dayStart);
            }
        }
    }

    private int tick(GuiGraphics g, long t, String label, int y, int lastLabel, boolean strong) {
        int px = (int) Math.round(x(t));
        if (px < left - 40 || px > right + 40) {
            return lastLabel;
        }
        g.fill(px, y + (strong ? 8 : 10), px + 1, y + 12, strong ? TimeUi.DIM : TimeUi.FAINT);
        g.fill(px, lanesTop - 2, px + 1, lanesBottom, strong ? 0x18FFFFFF : 0x0CFFFFFF);
        int w = font.width(label);
        int sw = TimeUi.smallWidth(font, label);
        float lx = Math.max(left + 3, Math.min(right - sw, px - sw / 2F));
        if (lx > lastLabel + 6) {
            TimeUi.small(g, font, label, lx, y, strong ? TimeUi.TEXT : TimeUi.DIM);
            return (int) lx + sw;
        }
        return lastLabel;
    }

    private static final int[] AGE_COLOURS = {0x40E8C860, 0x405FD4F4, 0x40B98CFF, 0x406FD08C};

    private void ages(GuiGraphics g) {
        int y = top + 22;
        for (int i = 0; i < d.ages().size(); i++) {
            TimeNet.Timeline.Age a = d.ages().get(i);
            int x0 = (int) Math.max(left, x(a.from()));
            int x1 = (int) Math.min(right, x(a.to()));
            if (x1 <= x0) {
                continue;
            }
            int c = AGE_COLOURS[i % AGE_COLOURS.length];
            TimeUi.round(g, x0, y, x1, y + 11, 2, c);
            g.fill(x0, y, x0 + 1, y + 11, c | 0xC0000000);
            TimeUi.small(g, font, TimeUi.fit(font, a.name(), (int) ((x1 - x0 - 6) / 0.75F)), x0 + 4, y + 3,
                    TimeUi.TEXT);
        }
    }

    private int laneY(int row) {
        return lanesTop + row * lane;
    }

    private int lanesShown() {
        return Math.max(1, (lanesBottom - lanesTop) / lane);
    }

    private void lanes(GuiGraphics g) {
        int shown = Math.min(d.rows().size(), lanesShown());
        for (int r = 0; r < shown; r++) {
            TimeNet.Timeline.Row row = d.rows().get(r);
            int y = laneY(r);
            if (r % 2 == 0) {
                g.fill(left, y, right + 6, y + lane, 0x08FFFFFF);
            }
            int c = colours.get(row.player());
            long[] s = row.spans();
            for (int i = 0; i + 1 < s.length; i += 2) {
                int x0 = (int) Math.round(x(s[i]));
                int x1 = Math.max(x0 + 2, (int) Math.round(x(s[i + 1])));
                if (x1 < left || x0 > right) {
                    continue;
                }
                int pad = Math.max(4, lane / 4);
                TimeUi.round(g, x0, y + pad, x1, y + lane - pad, 2, TimeUi.alpha(c, 0.85F));
                g.fill(x0 + 1, y + pad, x1 - 1, y + pad + 1, 0x40FFFFFF);
            }
            for (TimeNet.Timeline.Trip t : d.trips()) {
                if (t.player().equals(row.player())) {
                    trip(g, t, y);
                }
            }
        }
        if (d.rows().size() > shown) {
            String more = "+" + (d.rows().size() - shown);
            TimeUi.small(g, font, more, MARGIN + 6, lanesBottom - 8, TimeUi.FAINT);
        }
        if (d.rows().isEmpty()) {
            Component none = Component.translatableWithFallback("tardis_rb.timeline.empty",
                    "Nobody's time is on record yet");
            g.drawString(font, none, (left + right - font.width(none)) / 2, lanesTop + 10, TimeUi.FAINT, false);
        }
        // now: the right end
        int nx = (int) Math.round(x(d.now()));
        for (int y = lanesTop - 2; y < lanesBottom; y += 4) {
            g.fill(nx, y, nx + 1, y + 2, TimeUi.DIM);
        }
    }

    /** A trip: violet hatching where the traveller stayed, an arc back from where (when) they left. */
    private void trip(GuiGraphics g, TimeNet.Timeline.Trip t, int y) {
        long m = Math.max(0, t.moment());
        int x0 = (int) Math.round(x(m));
        int x1 = Math.max(x0 + 3, (int) Math.round(x(Math.min(d.now(), m + t.stayed()))));
        int y0 = y + 3;
        int y1 = y + lane - 3;
        if (x1 >= left && x0 <= right) {
            g.fill(x0, y0, x1, y1, TimeUi.alpha(TimeUi.VIOLET, 0.25F));
            for (int hx = x0 - (y1 - y0); hx < x1; hx += 4) {
                int a = Math.max(hx, x0);
                int b = Math.min(hx + (y1 - y0), x1);
                if (b > a) {
                    TimeUi.line(g, a, y1 - (a - hx), b, y1 - (b - hx), 1, TimeUi.alpha(TimeUi.VIOLET, 0.8F));
                }
            }
            g.fill(x0, y0, x0 + 1, y1, TimeUi.VIOLET);
        }
        // the arc from leaving back to arriving
        double lx = x(t.left());
        double ax = x0;
        if (Math.max(lx, ax) < left || Math.min(lx, ax) > right) {
            return;
        }
        // the arc stays inside the lanes: never up into the ages or the axis
        double rise = Math.min(Math.min(lane * 1.5, y0 - (lanesTop - 7)), Math.abs(lx - ax) / 3 + 4);
        float px = (float) lx;
        float py = y0;
        for (int i = 1; i <= 24; i++) {
            double f = i / 24.0;
            float qx = (float) (lx + (ax - lx) * f);
            float qy = (float) (y0 - Math.sin(f * Math.PI) * rise);
            TimeUi.line(g, px, py, qx, qy, 1, TimeUi.alpha(TimeUi.VIOLET, 0.75F));
            px = qx;
            py = qy;
        }
        TimeUi.triangle(g, (float) ax - 3, y0 - 4, (float) ax + 3, y0 - 4, (float) ax, y0, TimeUi.VIOLET);
    }

    private void marks(GuiGraphics g, int mx, int my) {
        for (TimeNet.Timeline.Mark m : d.marks()) {
            int px = (int) Math.round(x(m.tick()));
            if (px < left - 2 || px > right + 2) {
                continue;
            }
            boolean sel = pickedMark != null && pickedMark.id() == m.id();
            for (int y = lanesTop - 2; y < lanesBottom; y += 3) {
                g.fill(px, y, px + 1, y + 1, sel ? TimeUi.MARK : TimeUi.alpha(TimeUi.MARK, 0.6F));
            }
            TimeUi.iconPin(g, px + 0.5F, top + 20, TimeUi.MARK);
            if (sel || Math.abs(mx - px) < 4 && my > top && my < lanesBottom) {
                int w = font.width(m.name()) + 8;
                TimeUi.round(g, px + 6, top + 9, px + 6 + w, top + 20, 2, 0xF0301418);
                g.drawString(font, m.name(), px + 10, top + 11, TimeUi.MARK, false);
            }
        }
        if (d.youAt() != Long.MIN_VALUE) {
            int px = (int) Math.round(x(Math.max(0, d.youAt())));
            float cy = top + 18;
            TimeUi.quad(g, px + 0.5F, cy - 4, px + 4.5F, cy, px + 0.5F, cy + 4, px - 3.5F, cy, TimeUi.VIOLET);
        }
    }

    private void cursor(GuiGraphics g, int mx, int my) {
        if (inLanes(mx, my) && !dragging) {
            int hx = mx;
            g.fill(hx, top + 18, hx + 1, lanesBottom, 0x30FFFFFF);
        }
        if (picked < 0) {
            return;
        }
        int px = (int) Math.round(x(picked));
        if (px < left - 1 || px > right + 1) {
            return;
        }
        g.fill(px, top + 18, px + 1, lanesBottom + 2, TimeUi.GOLD);
        TimeUi.disc(g, px + 0.5F, top + 18, 3, TimeUi.GOLD);
        Component s = TimeText.stamp(dayTime(picked));
        int w = font.width(s) + 10;
        int bx = Math.max(left, Math.min(right - w, px - w / 2));
        TimeUi.panel(g, bx, lanesBottom - 14, bx + w, lanesBottom - 2, 0xF0201A0A, TimeUi.GOLD_DEEP);
        g.drawString(font, s, bx + 5, lanesBottom - 12, TimeUi.GOLD, false);
    }

    private void names(GuiGraphics g) {
        int shown = Math.min(d.rows().size(), lanesShown());
        TimeUi.small(g, font, Component.translatableWithFallback("tardis_rb.timeline.players", "PLAYERS")
                .getString(), MARGIN + 6, top + 8, TimeUi.FAINT);
        for (int r = 0; r < shown; r++) {
            TimeNet.Timeline.Row row = d.rows().get(r);
            int y = laneY(r);
            TimeUi.disc(g, MARGIN + 9, y + lane / 2F, 2.5F, colours.get(row.player()));
            g.drawString(font, TimeUi.fit(font, row.name(), nameW - 20), MARGIN + 16, y + (lane - 8) / 2,
                    TimeUi.TEXT, false);
        }
        g.fill(left - 1, top + 2, left, lanesBottom + 2, TimeUi.EDGE_SOFT);
    }

    private void footer(GuiGraphics g, int mx, int my) {
        main.enabled = picked >= 0;
        addMark.enabled = picked >= 0;
        delMark.visible = pickedMark != null && pickedMark.mine();
        addMark.visible = !markName.isVisible();
        for (Pill p : pills) {
            p.render(g, font, mx, my);
        }
        // the key, top right under "now"
        int y = 28;
        String online = Component.translatableWithFallback("tardis_rb.timeline.key_online", "online").getString();
        String trip = Component.translatableWithFallback("tardis_rb.timeline.key_trip", "in the past").getString();
        String mark = Component.translatableWithFallback("tardis_rb.timeline.key_mark", "marker").getString();
        String you = Component.translatableWithFallback("tardis_rb.timeline.key_you", "you are here").getString();
        boolean showYou = d.youAt() != Long.MIN_VALUE;
        int total = 14 + TimeUi.smallWidth(font, online) + 10 + 14 + TimeUi.smallWidth(font, trip) + 10 + 10
                + TimeUi.smallWidth(font, mark) + (showYou ? 10 + 11 + TimeUi.smallWidth(font, you) : 0);
        int x = width - MARGIN - total;
        TimeUi.round(g, x, y + 2, x + 10, y + 7, 1, TimeUi.alpha(TimeUi.PLAYERS[0], 0.85F));
        x += 14;
        x += draw(g, online, x, y) + 10;
        g.fill(x, y + 1, x + 10, y + 8, TimeUi.alpha(TimeUi.VIOLET, 0.3F));
        TimeUi.line(g, x, y + 8, x + 7, y + 1, 1, TimeUi.VIOLET);
        x += 14;
        x += draw(g, trip, x, y) + 10;
        TimeUi.iconPin(g, x + 3, y + 9, TimeUi.MARK);
        x += 10;
        x += draw(g, mark, x, y);
        if (showYou) {
            x += 10;
            TimeUi.quad(g, x + 3.5F, y + 1, x + 7, y + 4.5F, x + 3.5F, y + 8, x, y + 4.5F, TimeUi.VIOLET);
            x += 11;
            draw(g, you, x, y);
        }
    }

    private int draw(GuiGraphics g, String s, int x, int y) {
        TimeUi.small(g, font, s, x, y + 2, TimeUi.DIM);
        return TimeUi.smallWidth(font, s);
    }

    private void tooltip(GuiGraphics g, int mx, int my) {
        if (!inLanes(mx, my) || dragging) {
            return;
        }
        long t = time(mx);
        List<Component> lines = new ArrayList<>();
        lines.add(TimeText.stamp(dayTime(t)).copy().withStyle(s -> s.withColor(TimeUi.GOLD)));
        lines.add(TimeText.ago(t, d.now()).copy().withStyle(s -> s.withColor(TimeUi.DIM)));
        int r = (my - lanesTop) / lane;
        if (r >= 0 && r < Math.min(d.rows().size(), lanesShown())) {
            TimeNet.Timeline.Row row = d.rows().get(r);
            for (TimeNet.Timeline.Trip trip : d.trips()) {
                long m = Math.max(0, trip.moment());
                if (trip.player().equals(row.player()) && t >= m && t <= m + Math.max(200, trip.stayed())) {
                    lines.add(Component.translatableWithFallback("tardis_rb.timeline.tip_trip",
                            "%s travelled here from %s", row.name(), TimeText.stamp(dayTime(trip.left())))
                            .withStyle(s -> s.withColor(TimeUi.VIOLET)));
                }
            }
            long[] s = row.spans();
            for (int i = 0; i + 1 < s.length; i += 2) {
                if (t >= s[i] && t <= s[i + 1]) {
                    lines.add(Component.translatableWithFallback("tardis_rb.timeline.tip_online", "%s was on (%s)",
                            row.name(), TimeText.span(s[i + 1] - s[i])).withStyle(st -> st.withColor(
                                    colours.get(row.player()))));
                }
            }
        }
        int w = 0;
        for (Component c : lines) {
            w = Math.max(w, font.width(c));
        }
        int h = lines.size() * 10 + 6;
        int tx = mx + 10 + w + 10 > width ? mx - 10 - w - 10 : mx + 10;
        int ty = Math.max(4, Math.min(height - h - 4, my - h - 4));
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        TimeUi.panel(g, tx, ty, tx + w + 10, ty + h, 0xF2121620, TimeUi.EDGE);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), tx + 5, ty + 4 + i * 10, TimeUi.TEXT, false);
        }
        g.pose().popPose();
    }

    private boolean inLanes(double mx, double my) {
        return mx >= left && mx <= right && my >= top + 14 && my <= lanesBottom;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy == 0) {
            return false;
        }
        double anchor = mx - left + pan;
        double old = scale;
        scale = Math.max(fit, Math.min(MAX_SCALE, scale * (sy > 0 ? 1.25 : 0.8)));
        // keep the moment under the mouse where it is (gaps keep their width)
        double busyPx = anchor;
        pan = busyPx * (scale / old) - (mx - left);
        clampPan();
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (Pill p : pills) {
            if (p.click(mx, my)) {
                return true;
            }
        }
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (button == 0 && inLanes(mx, my) || button == 0 && mx >= left && mx <= right && my >= top
                && my < top + 22) {
            dragging = true;
            moved = false;
            downX = mx;
            downPan = pan;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            if (Math.abs(mx - downX) > 2) {
                moved = true;
            }
            pan = downPan - (mx - downX);
            clampPan();
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging) {
            dragging = false;
            if (!moved) {
                pick(mx, my);
            }
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    private void pick(double mx, double my) {
        pickedMark = null;
        for (TimeNet.Timeline.Mark m : d.marks()) {
            if (Math.abs(x(m.tick()) - mx) < 4) {
                pickedMark = m;
                picked = m.tick();
                return;
            }
        }
        picked = time(mx);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (markName.isVisible() && markName.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                TimeClient.send(TimeNet.Control.MARK_ADD, picked, markName.getValue());
                markName.setVisible(false);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                markName.setVisible(false);
                return true;
            }
        }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            pan += (key == GLFW.GLFW_KEY_LEFT ? -1 : 1) * (right - left) / 8.0;
            clampPan();
            return true;
        }
        if (TimeClient.TIMELINE.matches(key, scan) && !markName.isFocused()) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
