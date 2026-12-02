package com.porcupinestudios.tardisrb.client.time;

import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.time.gear.TimeText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The Time Watch's face: a brass-bezelled dial whose hands show the clock of the moment you are in (the seconds hand
 * runs backwards in the past), with the paradox meter and the time energy you carry as rings round the face. Wind
 * the bezel (scroll, or drag round it) by minutes, hours or days to choose how far back to go; the target's clock
 * shows as a violet hand, its cost under it. Jump, go home, or open the timeline to pick a moment there.
 */
public class WatchScreen extends Screen {
    private static final long[] UNITS = {1200, 1000, 24000};
    private static final String[] UNIT_KEYS = {"min", "hour", "day"};
    private static final String[] UNIT_TEXT = {"Minutes", "Hours", "Days"};

    private TimeNet.Watch w;
    private long received;
    /** Ticks to wind back from the moment you are in (negative: forward, towards the present). */
    private long back;
    private int unit = 2;
    private final List<Pill> pills = new ArrayList<>();
    private final Pill[] unitPills = new Pill[3];
    private Pill jump;
    private Pill home;
    private int cx;
    private int cy;
    private int radius;
    private double dragAngle = Double.NaN;

    protected WatchScreen(TimeNet.Watch w) {
        super(Component.translatableWithFallback("item.tardis_rb.time_watch", "Time Watch"));
        this.w = w;
        this.received = TimeClient.ticks;
    }

    static void show(TimeNet.Watch w) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof WatchScreen s) {
            s.w = w;
            s.received = TimeClient.ticks;
            s.back = Math.max(s.back, -(w.now() - w.moment()));
        } else {
            mc.setScreen(new WatchScreen(w));
        }
    }

    /** The side panel's rows, from its top. */
    private static final int ROW_UNITS = 70;
    private static final int ROW_WIND = 92;
    private static final int ROW_COST = 116;
    private static final int ROW_RINGS = 142;
    private static final int ROW_NOTE = 156;
    private static final int ROW_BUTTONS = 170;
    private static final int PANEL_H = 188;
    private static final int PANEL_W = 196;

    private int top;

    @Override
    protected void init() {
        radius = Math.min(80, (height - 40) / 2 - 18);
        int total = radius * 2 + 32 + PANEL_W;
        cx = (width - total) / 2 + radius + 4;
        cy = height / 2;
        top = cy - PANEL_H / 2;
        int x = cx + radius + 32;
        pills.clear();
        for (int i = 0; i < 3; i++) {
            int u = i;
            unitPills[i] = new Pill(Component.translatableWithFallback("tardis_rb.watch.unit." + UNIT_KEYS[i],
                    UNIT_TEXT[i]), false, () -> unit = u);
            pills.add(unitPills[i].at(x + i * 64, top + ROW_UNITS, 60));
        }
        pills.add(new Pill(Component.literal("−"), false, () -> wind(1)).at(x, top + ROW_WIND, 28));
        pills.add(new Pill(Component.literal("+"), false, () -> wind(-1)).at(x + 32, top + ROW_WIND, 28));
        pills.add(new Pill(Component.translatableWithFallback("tardis_rb.watch.reset", "Reset"), false,
                () -> back = 0).at(x + 64, top + ROW_WIND, 60));
        jump = new Pill(Component.translatableWithFallback("tardis_rb.watch.jump", "Jump"), true,
                () -> TimeClient.send(TimeNet.Control.JUMP, target()));
        pills.add(jump.at(x, top + ROW_BUTTONS, 76));
        home = new Pill(Component.translatableWithFallback("tardis_rb.watch.home_button", "Home"), false,
                () -> TimeClient.send(TimeNet.Control.HOME, 0));
        pills.add(home.at(x + 80, top + ROW_BUTTONS, 52));
        pills.add(new Pill(Component.translatableWithFallback("tardis_rb.watch.timeline", "Timeline"), false,
                () -> TimeClient.send(TimeNet.Control.TIMELINE, TimeNet.Timeline.FROM_WATCH))
                .at(x + 136, top + ROW_BUTTONS, 60));
    }

    private long run() {
        return TimeClient.ticks - received;
    }

    private long now() {
        return w.now() + run();
    }

    private long moment() {
        return w.moment() + run();
    }

    /** The moment the watch is wound to. */
    private long target() {
        long t = Math.min(now(), moment() - back);
        if (!w.deepTime()) {
            t = Math.max(0, t);
        }
        if (w.maxBack() > 0) {
            t = Math.max(now() - w.maxBack(), t);
        }
        return t;
    }

    private void wind(int notches) {
        long step = UNITS[unit];
        back = Math.max(-(now() - moment()), back + notches * step);
        // stop where the limits are, so unwinding answers at once
        back = moment() - target();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fillGradient(0, 0, width, height, 0xD0080A0E, 0xE806080B);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        strap(g);
        dial(g, partial);
        side(g, mx, my);
    }

    /** The strap above and below the case. */
    private void strap(GuiGraphics g) {
        int sw = radius;
        for (int dir = -1; dir <= 1; dir += 2) {
            int y0 = dir < 0 ? cy - radius - 26 : cy + radius - 6;
            int y1 = y0 + 32;
            TimeUi.round(g, cx - sw / 2, y0, cx + sw / 2, y1, 3, 0xFF2B2118);
            g.fill(cx - sw / 2 + 2, dir < 0 ? y0 : y1 - 1, cx + sw / 2 - 2, dir < 0 ? y0 + 1 : y1, 0x30FFFFFF);
            for (int y = y0 + 4; y < y1 - 2; y += 4) {
                g.fill(cx - sw / 2 + 4, y, cx - sw / 2 + 5, y + 2, 0x60D9B862);
                g.fill(cx + sw / 2 - 5, y, cx + sw / 2 - 4, y + 2, 0x60D9B862);
            }
        }
    }

    private void dial(GuiGraphics g, float partial) {
        float r = radius;
        // shadow, the case, the bezel's brass (lit from the top left), its notches
        TimeUi.disc(g, cx + 2, cy + 3, r + 2, 0x80000000);
        TimeUi.disc(g, cx, cy, r + 1, 0xFF4A3A1A);
        TimeUi.arcFade(g, cx, cy, r - 9, r, -Math.PI * 0.75, Math.PI * 0.25, 0xFFF0D488, 0xFF7A5A22);
        TimeUi.arcFade(g, cx, cy, r - 9, r, Math.PI * 0.25, Math.PI * 1.25, 0xFF7A5A22, 0xFFF0D488);
        double wind = -back / (double) UNITS[unit] * Math.PI * 2 / 60;
        for (int i = 0; i < 60; i++) {
            double a = wind + i * Math.PI * 2 / 60;
            float len = i % 5 == 0 ? 6 : 3;
            float sx = (float) Math.sin(a);
            float sy = (float) -Math.cos(a);
            TimeUi.line(g, cx + sx * (r - 1), cy + sy * (r - 1), cx + sx * (r - 1 - len), cy + sy * (r - 1 - len),
                    i % 5 == 0 ? 1.4F : 0.8F, 0xA0302008);
        }
        TimeUi.arc(g, cx, cy, r - 10, r - 9, 0, Math.PI * 2, 0xFF2A2010);
        // the face
        float face = r - 10;
        TimeUi.disc(g, cx, cy, face, 0xFF0B0F17);
        TimeUi.arcFade(g, cx, cy, face * 0.55F, face, -Math.PI * 0.75, Math.PI * 0.25, 0xFF131A26, 0xFF0B0F17);
        TimeUi.arcFade(g, cx, cy, face * 0.55F, face, Math.PI * 0.25, Math.PI * 1.25, 0xFF0B0F17, 0xFF131A26);
        // paradox ring (outer) and time energy ring (inner)
        float pr = face - 4;
        TimeUi.arc(g, cx, cy, pr - 2.5F, pr, 0, Math.PI * 2, 0xFF1A2030);
        float pf = Math.max(0, Math.min(1, w.paradox() / Math.max(1, w.max())));
        if (pf > 0) {
            TimeUi.arc(g, cx, cy, pr - 2.5F, pr, 0, pf * Math.PI * 2, TimeUi.STAGE[Math.min(5, w.stage())]);
        }
        float er = pr - 5;
        TimeUi.arc(g, cx, cy, er - 2.5F, er, 0, Math.PI * 2, 0xFF141B26);
        float ef = energyShare();
        if (ef > 0) {
            TimeUi.arc(g, cx, cy, er - 2.5F, er, 0, ef * Math.PI * 2, ef >= 1 ? TimeUi.CYAN
                    : TimeUi.mix(TimeUi.CYAN, TimeUi.STAGE[3], 0.6F));
        }
        // hour marks
        float mr = er - 6;
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            float sx = (float) Math.sin(a);
            float sy = (float) -Math.cos(a);
            if (i % 3 == 0) {
                TimeUi.line(g, cx + sx * mr, cy + sy * mr, cx + sx * (mr - 6), cy + sy * (mr - 6), 2, TimeUi.GOLD);
            } else {
                TimeUi.disc(g, cx + sx * (mr - 2), cy + sy * (mr - 2), 1.1F, TimeUi.DIM);
            }
        }
        // the date window at three o'clock, as on a real watch; the clock itself is in the side panel
        long moment = moment();
        long day = w.momentDay() + run();
        String date = String.valueOf(TimeText.day(day));
        int dw = Math.max(14, font.width(date) + 6);
        int dx = (int) (cx + mr * 0.62F - dw / 2F);
        int dy = (int) cy - 6;
        TimeUi.round(g, dx - 1, dy - 1, dx + dw + 1, dy + 13, 2, w.inPast() ? TimeUi.VIOLET : 0xFF3A3020);
        TimeUi.round(g, dx, dy, dx + dw, dy + 12, 2, 0xFFE9E2CF);
        g.drawString(font, date, dx + (dw - font.width(date)) / 2 + 1, dy + 2, 0xFF1A1A1A, false);
        // the maker's line under twelve
        String maker = Component.translatableWithFallback("tardis_rb.watch.maker", "TEMPORAL").getString();
        TimeUi.small(g, font, maker, cx - TimeUi.smallWidth(font, maker) / 2F, cy - mr * 0.5F,
                w.inPast() ? TimeUi.alpha(TimeUi.VIOLET, 0.8F) : TimeUi.alpha(TimeUi.GOLD, 0.6F));
        // hands: the target (violet, when wound), hour, minute, seconds (backwards in the past)
        long t = target();
        if (t != moment) {
            long td = day + (t - moment);
            hand(g, hourAngle(td), mr * 0.7F, 1.6F, TimeUi.alpha(TimeUi.VIOLET, 0.9F));
            hand(g, minuteAngle(td), mr * 0.92F, 1, TimeUi.alpha(TimeUi.VIOLET, 0.6F));
        }
        hand(g, hourAngle(day), mr * 0.55F, 3, TimeUi.GOLD);
        hand(g, minuteAngle(day), mr * 0.85F, 1.8F, 0xFFF4F0E4);
        float sec = (TimeClient.ticks + partial) / 20F;
        double sa = (w.inPast() ? -sec : sec) * Math.PI * 2 / 60;
        hand(g, sa, mr * 0.9F, 0.8F, TimeUi.STAGE[3]);
        TimeUi.disc(g, cx, cy, 3.5F, TimeUi.GOLD);
        TimeUi.disc(g, cx, cy, 1.5F, 0xFF2A2010);
        // the crown
        g.fill(cx + (int) r, cy - 4, cx + (int) r + 5, cy + 4, 0xFF8C6A2A);
        g.fill(cx + (int) r + 1, cy - 4, cx + (int) r + 5, cy - 3, 0x60FFFFFF);
    }

    private static double hourAngle(long dayTime) {
        double h = ((Math.floorMod(dayTime, 24000) / 1000.0) + 6) % 12;
        return h / 12 * Math.PI * 2;
    }

    private static double minuteAngle(long dayTime) {
        double m = Math.floorMod(dayTime, 1000) / 1000.0;
        return m * Math.PI * 2;
    }

    private void hand(GuiGraphics g, double a, float len, float width, int color) {
        float sx = (float) Math.sin(a);
        float sy = (float) -Math.cos(a);
        TimeUi.line(g, cx - sx * len * 0.12F, cy - sy * len * 0.12F, cx + sx * len, cy + sy * len, width, color);
    }

    /** The legend for the rings: the paradox meter (outer) and the energy for the jump (inner). */
    private void rings(GuiGraphics g, int x, int y) {
        int stage = Math.max(0, Math.min(5, w.stage()));
        int pct = Math.round(100 * Math.max(0, Math.min(1, w.paradox() / Math.max(1, w.max()))));
        String paradox = Component.translatableWithFallback("tardis_rb.watch.ring_paradox", "Paradox %s%% · %s",
                pct, TimeHud.stageName(stage)).getString();
        TimeUi.arc(g, x + 3.5F, y + 3, 1.5F, 3.5F, 0, Math.PI * 2, TimeUi.STAGE[stage]);
        TimeUi.small(g, font, paradox, x + 10, y + 1, TimeUi.DIM);
        int ex = x + 14 + TimeUi.smallWidth(font, paradox) + 10;
        float share = energyShare();
        String energy = (w.creative() ? Component.translatableWithFallback("tardis_rb.watch.ring_creative",
                "Energy · creative") : share >= 1 ? Component.translatableWithFallback("tardis_rb.watch.ring_ready",
                        "Energy · ready") : Component.translatableWithFallback("tardis_rb.watch.ring_short",
                                "Energy · %s%%", Math.round(share * 100))).getString();
        int ec = share >= 1 ? TimeUi.CYAN : TimeUi.mix(TimeUi.CYAN, TimeUi.STAGE[3], 0.6F);
        TimeUi.arc(g, ex + 3.5F, y + 3, 1.5F, 3.5F, 0, Math.PI * 2, ec);
        TimeUi.small(g, font, energy, ex + 10, y + 1, TimeUi.DIM);
    }

    /** The share of the jump's cost the cells carried cover (1 when enough, or creative, or free). */
    private float energyShare() {
        if (w.creative()) {
            return 1;
        }
        float share = 1;
        for (long[] c : w.cost(target())) {
            long have = c[0] < w.charge().length ? w.charge()[(int) c[0]] : 0;
            share = Math.min(share, have / (float) Math.max(1, c[1]));
        }
        return Math.max(0, Math.min(1, share));
    }

    private void side(GuiGraphics g, int mx, int my) {
        int x = cx + radius + 32;
        long t = target();
        long moment = moment();
        long day = w.momentDay() + run();
        // the title and where you are: present, or in the past
        g.drawString(font, title, x, top, TimeUi.TEXT, false);
        Component state = w.inPast() ? Component.translatableWithFallback("tardis_rb.watch.in_past", "IN THE PAST")
                : Component.translatableWithFallback("tardis_rb.watch.present", "PRESENT");
        int sw = font.width(state) + 8;
        TimeUi.pill(g, font, x + PANEL_W - sw, top - 2, state, w.inPast() ? 0xFF1A1030 : 0xFF0E2016,
                w.inPast() ? TimeUi.VIOLET : TimeUi.STAGE[0]);
        TimeUi.small(g, font, Component.translatableWithFallback("tardis_rb.watch.sub", "A time machine for one")
                .getString(), x, top + 11, TimeUi.FAINT);
        // the moment you are in, its clock large
        String clock = TimeText.clock(day);
        g.pose().pushPose();
        g.pose().translate(x, top + 24, 0);
        g.pose().scale(2F, 2F, 1);
        g.drawString(font, clock, 0, 0, TimeUi.TEXT, false);
        g.pose().popPose();
        Component dayText = Component.translatableWithFallback("tardis_rb.time.day_n", "Day %s", TimeText.day(day));
        int clockW = font.width(clock) * 2;
        g.drawString(font, dayText, x + clockW + 8, top + 24, TimeUi.DIM, false);
        if (w.inPast()) {
            TimeUi.small(g, font, TimeText.ago(moment, now()).getString(), x + clockW + 8, top + 35,
                    TimeUi.alpha(TimeUi.VIOLET, 0.9F));
        }
        TimeUi.rule(g, x, x + PANEL_W, top + 44);
        // how far the bezel is wound, and to when
        if (t == moment) {
            g.drawString(font, Component.translatableWithFallback("tardis_rb.watch.wind",
                    "Wind the bezel to choose a moment"), x, top + 50, TimeUi.DIM, false);
        } else {
            Component amount = Component.literal(t < moment ? "◀ " : "▶ ").append(TimeText.span(moment - t));
            g.drawString(font, amount, x, top + 50, TimeUi.VIOLET, false);
            Component to = Component.translatableWithFallback("tardis_rb.watch.to", "to %s",
                    TimeText.stamp(day + (t - moment)));
            g.drawString(font, to, x + font.width(amount) + 6, top + 50, TimeUi.DIM, false);
        }
        // units and the cost
        for (int i = 0; i < 3; i++) {
            unitPills[i].label = unitPills[i].label.copy().withStyle(s -> s.withColor(TimeUi.TEXT));
        }
        for (Pill p : pills) {
            p.render(g, font, mx, my);
        }
        int sel = unitPills[unit].x;
        g.fill(sel + 6, top + ROW_UNITS + 15, sel + 54, top + ROW_UNITS + 16, TimeUi.GOLD);
        // the cost, one line a tier: what it takes and what you carry
        int y = top + ROW_COST;
        List<long[]> cost = w.cost(t);
        if (t == moment) {
            g.drawString(font, Component.translatableWithFallback("tardis_rb.watch.hint",
                    "Scroll, or drag the bezel"), x, y, TimeUi.FAINT, false);
        } else if (w.creative() || cost.isEmpty() || t >= now() - 100) {
            Component free = t >= now() - 100 ? Component.translatableWithFallback("tardis_rb.watch.free_home",
                    "Home costs nothing") : Component.translatableWithFallback("tardis_rb.watch.free",
                            "Creative: jumps cost nothing");
            g.drawString(font, free, x, y, TimeUi.DIM, false);
        } else {
            for (long[] c : cost) {
                long have = c[0] < w.charge().length ? w.charge()[(int) c[0]] : 0;
                boolean ok = have >= c[1];
                g.drawString(font, Component.translatableWithFallback("tardis_rb.watch.cost",
                        "Costs %s energy of tier %s", c[1], c[0]), x, y, TimeUi.TEXT, false);
                String carry = Component.translatableWithFallback("tardis_rb.watch.carry", "you carry %s", have)
                        .getString();
                TimeUi.small(g, font, carry, x + PANEL_W - TimeUi.smallWidth(font, carry), y + 2,
                        ok ? TimeUi.CYAN : TimeUi.STAGE[3]);
                y += 11;
            }
        }
        // what the two rings round the face mean
        rings(g, x, top + ROW_RINGS);
        // what stops it, the cooldown, the last answer
        Component note = null;
        int noteColour = TimeUi.DIM;
        if (!w.canEscape()) {
            note = Component.translatableWithFallback("tardis_rb.watch.held_short",
                    "The past holds on: only a TARDIS can pull you out");
            noteColour = TimeUi.STAGE[3];
        } else if (w.cooldown() > run()) {
            note = Component.translatableWithFallback("tardis_rb.watch.winding", "Winding itself up… %s s",
                    (w.cooldown() - run() + 19) / 20);
        } else if (!w.message().isEmpty()) {
            note = Component.literal(w.message());
        }
        if (note != null) {
            TimeUi.small(g, font, TimeUi.fit(font, note.getString(), (int) (PANEL_W / 0.75F)), x,
                    top + ROW_NOTE, noteColour);
        }
        jump.enabled = w.canEscape() && w.cooldown() <= run() && t != moment && energyShare() >= 1;
        home.enabled = w.inPast() && w.canEscape() && w.cooldown() <= run();
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy != 0) {
            wind(sy > 0 ? -1 : 1);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (Pill p : pills) {
            if (p.click(mx, my)) {
                return true;
            }
        }
        double dx = mx - cx;
        double dy = my - cy;
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (button == 0 && dist <= radius + 2 && dist >= radius - 14) {
            dragAngle = Math.atan2(dx, -dy);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double ddx, double ddy) {
        if (!Double.isNaN(dragAngle)) {
            double a = Math.atan2(mx - cx, -(my - cy));
            double turn = a - dragAngle;
            if (turn > Math.PI) {
                turn -= Math.PI * 2;
            } else if (turn < -Math.PI) {
                turn += Math.PI * 2;
            }
            int notches = (int) (turn / (Math.PI * 2 / 60));
            if (notches != 0) {
                wind(-notches); // turning anticlockwise winds back
                dragAngle += notches * Math.PI * 2 / 60;
            }
            return true;
        }
        return super.mouseDragged(mx, my, button, ddx, ddy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragAngle = Double.NaN;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
