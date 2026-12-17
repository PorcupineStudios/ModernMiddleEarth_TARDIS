package com.porcupinestudios.ringrealms.client;

import com.porcupinestudios.ringrealms.net.PlaqueView;
import com.porcupinestudios.ringrealms.net.RRNet;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A Building Plaque's screen. Choosing: tabs of building categories, each type with a lock when research, a policy or
 * the colony's level keeps it out, and its requirements ticked against the building as it stands; the owner picks
 * one (Aaron, 2026-12-03: chosen, never detected). Controls, once registered: what the building is, who lives and
 * works there, its name, in use or closed, a worker limit, which races may live there, measure again, forget it.
 */
public class PlaqueScreen extends Screen {
    private static final int BG = 0xE0101418;
    private static final int TEXT = 0xFFE8E2D0;
    private static final int DIM = 0xFF9A9486;
    private static final int GOOD = 0xFF7FD07F;
    private static final int BAD = 0xFFE07060;
    private static final int GOLD = 0xFFE8C060;

    private static final int PANEL = 0xFF5A5040;
    private static final int ROW = 18;

    private PlaqueView view;
    private EditBox nameBox;
    /** Showing the type list (always when nothing is registered yet). */
    private boolean choosing;
    private String tab = "";
    private String selected = "";
    private int scroll;
    /** The details column scrolls when a type has more lines than fit. */
    private int detailScroll;
    private int detailHeight;
    private int barX;
    private int barY;
    private int barW;
    private int left;
    private int top;
    private int w;
    private int h;

    public PlaqueScreen(PlaqueView view) {
        super(Component.translatable("block.ringrealms.building_plaque"));
        this.view = view;
        pickDefaults();
    }

    /** Opens on the building's own type (or the first type that fits) and its tab. */
    private void pickDefaults() {
        PlaqueView.Type t = find(view.current().isEmpty() ? view.planned() : view.current());
        if (t == null) {
            t = view.types().stream().filter(x -> !x.locked() && x.fits()).findFirst()
                    .orElse(view.types().isEmpty() ? null : view.types().get(0));
        }
        if (t != null) {
            selected = t.key();
            tab = t.tab();
        }
    }

    private PlaqueView.Type find(String key) {
        for (PlaqueView.Type t : view.types()) {
            if (t.key().equals(key)) {
                return t;
            }
        }
        return null;
    }

    private boolean showTypes() {
        return view.owner() && (choosing || !view.registered() || view.planning()) && !view.types().isEmpty();
    }

    /** Planning the plaque in the hand (right-click the air), not a hung one. */
    public boolean planning() {
        return view.planning();
    }

    private List<PlaqueView.Type> inTab() {
        return view.types().stream().filter(t -> t.tab().equals(tab)).toList();
    }

    public BlockPos plaque() {
        return view.plaque();
    }

    public void update(PlaqueView v) {
        String typed = nameBox == null ? null : nameBox.getValue();
        boolean renamed = v.name().equals(typed);
        boolean wasRegistered = view.registered();
        String wasCurrent = view.current();
        this.view = v;
        if (v.registered() && (!wasRegistered || !v.current().equals(wasCurrent))) {
            choosing = false; // just registered, or changed: back to its controls
        }
        if (find(selected) == null) {
            pickDefaults();
        }
        rebuildWidgets();
        if (typed != null && nameBox != null && !renamed && !typed.equals(view.name())) {
            nameBox.setValue(typed);
        }
    }

    private int ticks;

    /** The building is measured again by itself as it changes; the screen asks for it every two seconds. */
    @Override
    public void tick() {
        super.tick();
        if (++ticks % 40 == 0) {
            send(view.planning() ? "plan_refresh" : "refresh", "");
        }
    }

    private void send(String action, String arg) {
        PacketDistributor.sendToServer(new RRNet.PlaqueActionPayload(view.colony(), view.plaque(), action, arg));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        w = Math.min(width - 20, showTypes() ? 480 : 360);
        h = Math.min(height - 16, showTypes() ? 330 : 250);
        left = (width - w) / 2;
        top = (height - h) / 2;
        nameBox = null;
        if (showTypes()) {
            initTypes();
            return;
        }
        int x = left + 8;
        int y = top + 30;
        int bw = 150;
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.plaque.colony"),
                b -> send("open_colony", "")).bounds(left + w - 98, top + h - 24, 90, 18).build());
        if (view.market()) {
            addRenderableWidget(Button.builder(Component.translatable("ringrealms.market.trade").withColor(GOLD),
                    b -> send("open_market", "")).bounds(left + w - 98, top + h - 46, 90, 18).build());
        }
        if (!view.owner()) {
            return;
        }
        if (!view.registered()) {
            return;
        }
        nameBox = new EditBox(font, x, y, bw - 44, 18, Component.literal("name"));
        nameBox.setMaxLength(32);
        nameBox.setHint(Component.literal(view.typeName()).withColor(DIM));
        nameBox.setValue(view.name());
        addRenderableWidget(nameBox);
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.screen.rename"),
                b -> send("rename", nameBox.getValue())).bounds(x + bw - 42, y, 42, 18).build());
        y += 24;
        addRenderableWidget(Button.builder(Component.translatable(view.open() ? "ringrealms.plaque.in_use"
                : "ringrealms.plaque.closed").withColor(view.open() ? GOOD : BAD),
                b -> send("open", Boolean.toString(!view.open()))).bounds(x, y, bw, 18)
                .tooltip(Tooltip.create(Component.translatable("ringrealms.plaque.open_tip"))).build());
        y += 24;
        if (view.fits() > 0) {
            int max = view.maxWorkers();
            int shown = max < 0 ? view.fits() : max;
            addRenderableWidget(Button.builder(Component.literal("-"),
                    b -> send("workers", Integer.toString(Math.max(0, shown - 1)))).bounds(x, y + 10, 18, 18).build());
            addRenderableWidget(Button.builder(Component.literal("+"),
                    b -> send("workers", Integer.toString(Math.min(view.fits(), shown + 1))))
                    .bounds(x + 60, y + 10, 18, 18).build());
            Button any = Button.builder(Component.translatable("ringrealms.plaque.no_limit"),
                    b -> send("workers", "-1")).bounds(x + 82, y + 10, bw - 82, 18).build();
            any.active = max >= 0;
            addRenderableWidget(any);
            y += 34;
        }
        if (view.home()) {
            y += 10;
            int rx = x;
            for (PlaqueView.Race r : view.races()) {
                int rw = font.width(r.name()) + 10;
                if (rx + rw > x + bw) {
                    rx = x;
                    y += 20;
                }
                addRenderableWidget(Button.builder(Component.literal(r.name()).withColor(r.allowed() ? GOOD : BAD),
                        b -> send("race", r.id())).bounds(rx, y, rw, 18)
                        .tooltip(Tooltip.create(Component.translatable(r.allowed() ? "ringrealms.plaque.race_on"
                                : "ringrealms.plaque.race_off"))).build());
                rx += rw + 2;
            }
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.plaque.change_type"),
                b -> {
                    choosing = true;
                    selected = view.current();
                    PlaqueView.Type t = find(selected);
                    tab = t == null ? tab : t.tab();
                    rebuildWidgets();
                }).bounds(x, top + h - 24, 86, 18)
                .tooltip(Tooltip.create(Component.translatable("ringrealms.plaque.change_tip"))).build());
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.plaque.forget").withColor(BAD),
                b -> send("forget", "")).bounds(x + 88, top + h - 24, 56, 18)
                .tooltip(Tooltip.create(Component.translatable("ringrealms.plaque.forget_tip"))).build());
    }

    // ---- choosing a type

    private int listX() {
        return left + 8;
    }

    private int listY() {
        return top + 52;
    }

    private int listW() {
        return 150;
    }



    private int listRows() {
        return (top + h - 30 - listY()) / ROW;
    }

    private void initTypes() {
        PlaqueView.Type t = find(selected);
        boolean current = t != null && t.key().equals(view.current());
        Component label = t == null ? Component.empty() : Component.translatable(current
                ? "ringrealms.plaque.is_current" : "ringrealms.plaque.make", t.name());
        Button make;
        if (view.planning()) {
            // the plaque in the hand remembers the type; hang it where the lines tick
            make = Button.builder(t == null ? Component.empty() : Component.translatable("ringrealms.plan.button",
                    t.name()), b -> {
                        send("plan", selected);
                        onClose();
                    }).bounds(left + w - 158, top + h - 24, 150, 18)
                    .tooltip(Tooltip.create(Component.translatable("ringrealms.plan.button_tip"))).build();
            make.active = t != null && !t.locked();
        } else if (t != null && !view.registered() && !t.locked() && !t.fits()) {
            // not met yet: plan it here, and it registers itself the moment it is
            boolean waiting = t.key().equals(view.planned());
            make = Button.builder(Component.translatable(waiting ? "ringrealms.plan.waiting"
                    : "ringrealms.plan.here", t.name()), b -> send("plan_here", selected))
                    .bounds(left + w - 158, top + h - 24, 150, 18)
                    .tooltip(Tooltip.create(Component.translatable("ringrealms.plan.here_tip"))).build();
            make.active = !waiting;
        } else {
            make = Button.builder(label, b -> send("choose", selected))
                    .bounds(left + w - 158, top + h - 24, 150, 18).build();
            make.active = t != null && !current && !t.locked() && t.fits();
        }
        addRenderableWidget(make);
        if (view.registered()) {
            addRenderableWidget(Button.builder(Component.translatable("ringrealms.plaque.back"), b -> {
                choosing = false;
                rebuildWidgets();
            }).bounds(listX(), top + h - 24, 50, 18).build());
        }
    }

    /** The tabs: x positions are worked out the same way for drawing and clicking. */
    private int tabWidth(PlaqueView.Tab t) {
        return font.width(t.name()) + 26;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (showTypes() && button == 0) {
            int tx = left + 8;
            for (PlaqueView.Tab t : view.tabs()) {
                int tw = tabWidth(t);
                if (mx >= tx && mx < tx + tw && my >= top + 28 && my < top + 48) {
                    tab = t.id();
                    scroll = 0;
                    detailScroll = 0;
                    List<PlaqueView.Type> in = inTab();
                    selected = in.stream().filter(x -> !x.locked() && x.fits()).findFirst()
                            .or(() -> in.stream().findFirst()).map(PlaqueView.Type::key).orElse("");
                    rebuildWidgets();
                    return true;
                }
                tx += tw + 2;
            }
            List<PlaqueView.Type> in = inTab();
            if (mx >= listX() && mx < listX() + listW() && my >= listY()) {
                int i = (int) ((my - listY()) / ROW) + scroll;
                if (i >= scroll && i < Math.min(in.size(), scroll + listRows())) {
                    selected = in.get(i).key();
                    detailScroll = 0;
                    rebuildWidgets();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (showTypes() && mx >= listX() + listW()) {
            int visible = top + h - 30 - (top + 54);
            int max = Math.max(0, detailHeight - visible);
            detailScroll = Math.max(0, Math.min(max, detailScroll - (int) Math.signum(dy) * 20));
            return true;
        }
        if (showTypes() && mx < listX() + listW()) {
            int max = Math.max(0, inTab().size() - listRows());
            scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(dy)));
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    private static ItemStack icon(String id) {
        ResourceLocation rl = id.isEmpty() ? null : ResourceLocation.tryParse(id);
        return new ItemStack(rl == null ? Items.PAPER : BuiltInRegistries.ITEM.get(rl));
    }

    /** A small padlock, 7 by 9. */
    private static void padlock(GuiGraphics g, int x, int y, int color) {
        g.fill(x + 1, y, x + 6, y + 1, color);
        g.fill(x + 1, y, x + 2, y + 4, color);
        g.fill(x + 5, y, x + 6, y + 4, color);
        g.fill(x, y + 4, x + 7, y + 9, color);
        g.fill(x + 3, y + 5, x + 4, y + 7, 0xFF101418);
    }

    /** One line: a mark, wrapped text, and points on the right. Returns the next line's y. */
    private int line(GuiGraphics g, String mark, int markColor, Component text, int color, String points, int x, int y,
            int width, int bottom) {
        if (y > bottom - 10) {
            return y;
        }
        int indent = mark.isEmpty() ? 4 : 11;
        int pw = points == null ? 0 : font.width(points) + 4;
        if (!mark.isEmpty()) {
            g.drawString(font, mark, x, y, markColor);
        }
        if (points != null) {
            g.drawString(font, points, x + width - pw + 4, y, GOLD);
        }
        for (FormattedCharSequence l : font.split(text, width - indent - pw)) {
            if (y > bottom - 10) {
                break;
            }
            g.drawString(font, l, x + indent, y, color);
            y += 10;
        }
        return y + 1;
    }

    /** Band colours, worst to best (more bands than colours reuse the last). */
    private static final int[] BANDS = {0xFFB04A3A, 0xFFC07A3A, 0xFFB8A040, 0xFF7FA84A, 0xFF4FB05A};

    /**
     * "Quality 61 · Good", then a bar split into the named bands with a tick at each band's start, filled to the
     * quality, with the band names under it. Returns the y below it.
     */
    private int qualityBar(GuiGraphics g, double quality, int x, int y, int width) {
        List<PlaqueView.Level> levels = view.levels();
        String band = "";
        for (PlaqueView.Level l : levels) {
            if (quality >= l.from()) {
                band = l.name();
            }
        }
        g.drawString(font, Component.translatable("ringrealms.plaque.quality"), x, y, GOLD);
        String value = Math.round(quality) + " · " + band;
        g.drawString(font, value, x + width - font.width(value), y, TEXT);
        y += 12;
        int bh = 7;
        g.fill(x - 1, y - 1, x + width + 1, y + bh + 1, 0xFF000000);
        for (int i = 0; i < levels.size(); i++) {
            int from = x + (int) (width * levels.get(i).from() / 100.0);
            int to = i + 1 < levels.size() ? x + (int) (width * levels.get(i + 1).from() / 100.0) : x + width;
            int c = BANDS[Math.min(i, BANDS.length - 1)];
            int fill = Math.max(from, Math.min(to, x + (int) (width * quality / 100.0)));
            g.fill(from, y, to, y + bh, (c & 0x00FFFFFF) | 0x50000000); // the band, dim
            g.fill(from, y, fill, y + bh, c); // the part reached
            if (i > 0) {
                g.fill(from, y - 2, from + 1, y + bh + 2, 0xFFE8E2D0); // a marker at the band's start
            }
            String name = levels.get(i).name();
            int nx = (from + to) / 2 - font.width(name) / 2;
            g.drawString(font, name, nx, y + bh + 3, name.equals(band) ? TEXT : DIM, false);
        }
        int at = x + (int) (width * Math.max(0, Math.min(100, quality)) / 100.0);
        g.fill(at - 1, y - 3, at + 1, y + bh + 3, 0xFFFFFFFF); // where this building stands
        return y + bh + 16;
    }

    private void renderTypes(GuiGraphics g, int mx, int my) {
        g.drawString(font, Component.translatable(view.planning() ? "ringrealms.plan.title"
                : "ringrealms.plaque.choose_title"), left + 8, top + 8, GOLD);
        PlaqueView.Type waiting = find(view.planned());
        Component sub = view.planning() ? Component.translatable("ringrealms.plan.subtitle", view.colonyName())
                : waiting != null ? Component.translatable("ringrealms.plan.banner", waiting.name())
                : Component.literal(view.colonyName());
        g.drawString(font, font.plainSubstrByWidth(sub.getString(), w - 16), left + 8, top + 18,
                waiting != null ? GOLD : DIM);
        // tabs
        int tx = left + 8;
        for (PlaqueView.Tab t : view.tabs()) {
            int tw = tabWidth(t);
            boolean on = t.id().equals(tab);
            boolean hover = mx >= tx && mx < tx + tw && my >= top + 28 && my < top + 48;
            g.fill(tx, top + 28, tx + tw, top + 48, on ? 0xFF2A2C30 : hover ? 0xFF22242A : 0xFF181B20);
            g.renderOutline(tx, top + 28, tw, on ? 21 : 20, on ? GOLD : PANEL);
            g.renderItem(icon(t.icon()), tx + 3, top + 30);
            g.drawString(font, t.name(), tx + 21, top + 34, on ? GOLD : TEXT);
            tx += tw + 2;
        }
        // the list
        List<PlaqueView.Type> in = inTab();
        int y = listY();
        for (int i = scroll; i < Math.min(in.size(), scroll + listRows()); i++) {
            PlaqueView.Type t = in.get(i);
            boolean sel = t.key().equals(selected);
            boolean hover = mx >= listX() && mx < listX() + listW() && my >= y && my < y + ROW;
            if (sel || hover) {
                g.fill(listX(), y, listX() + listW(), y + ROW - 1, sel ? 0xFF33302A : 0xFF23252A);
            }
            g.renderItem(icon(t.icon()), listX() + 2, y + 1);
            int nameColor = t.locked() ? DIM : TEXT;
            String name = t.name() + (t.key().equals(view.current()) ? " *" : "")
                    + (t.key().equals(view.planned()) ? " ◆" : "");
            g.drawString(font, name, listX() + 22, y + 6, nameColor);
            if (t.locked()) {
                padlock(g, listX() + listW() - 12, y + 5, DIM);
            } else {
                g.drawString(font, t.fits() ? "✔" : "✖", listX() + listW() - 12, y + 6, t.fits() ? GOOD : BAD);
            }
            y += ROW;
        }
        // details of the selected type
        PlaqueView.Type t = find(selected);
        if (t == null || !t.tab().equals(tab)) {
            return;
        }
        int dx = left + listW() + 22;
        int dw = left + w - 14 - dx;
        int bottom = top + h - 30;
        int start = top + 54;
        g.enableScissor(dx - 2, top + 50, dx + dw + 2, bottom);
        detailScroll = Math.max(0, Math.min(detailScroll, Math.max(0, detailHeight - (bottom - start))));
        int dy = start - detailScroll;
        g.renderItem(icon(t.icon()), dx, dy - 4);
        g.drawString(font, t.name(), dx + 20, dy, GOLD);
        dy += 16;
        for (FormattedCharSequence l : font.split(Component.literal(t.description()), dw)) {
            g.drawString(font, l, dx, dy, DIM);
            dy += 10;
        }
        dy += 4;
        if (t.locked()) {
            padlock(g, dx, dy, BAD);
            for (FormattedCharSequence l : font.split(t.lock(), dw - 12)) {
                g.drawString(font, l, dx + 12, dy + 1, BAD);
                dy += 10;
            }
            dy += 4;
        }
        int far = Integer.MAX_VALUE / 2; // clipped by the scissor, not cut
        if (t.rated()) {
            barY = dy;
            barX = dx;
            barW = dw;
            dy = qualityBar(g, t.quality(), dx, dy, dw);
        } else {
            barW = 0;
        }
        g.drawString(font, Component.translatable("ringrealms.plaque.requirements"), dx, dy, GOLD);
        dy += 12;
        for (PlaqueView.Req r : t.reqs()) {
            dy = line(g, r.ok() ? "✔" : "✖", r.ok() ? GOOD : BAD, r.text(), r.ok() ? TEXT : BAD, null, dx, dy, dw,
                    far);
            if (!r.ok() && !r.fix().getString().isEmpty() && !t.locked()) {
                // how to meet it, under the line it answers
                dy = line(g, "→", GOLD, r.fix(), GOLD, null, dx + 8, dy - 1, dw - 8, far);
            }
        }
        if (!t.optional().isEmpty()) {
            dy += 4;
            g.drawString(font, Component.translatable("ringrealms.plaque.optional"), dx, dy, GOLD);
            dy += 12;
            for (PlaqueView.Points o : t.optional()) {
                dy = line(g, o.ok() ? "✔" : "○", o.ok() ? GOOD : DIM, o.text(), o.ok() ? TEXT : DIM,
                        "+" + Math.round(o.points()), dx, dy, dw, far);
            }
        }
        // what makes the quality up: under the list when there is room, else at the end of this column
        int under = listY() + Math.min(inTab().size(), listRows()) * ROW + 6;
        boolean roomUnder = bottom - under >= 24 + 11 * t.breakdown().size();
        if (t.rated() && !t.breakdown().isEmpty() && !roomUnder) {
            dy += 4;
            g.drawString(font, Component.translatable("ringrealms.plaque.breakdown"), dx, dy, GOLD);
            dy += 12;
            for (PlaqueView.Points p : t.breakdown()) {
                dy = line(g, "", 0, p.text(), TEXT, "+" + Math.round(p.points()), dx - 4, dy, dw + 4, far);
            }
        }
        g.disableScissor();
        if (t.rated() && !t.breakdown().isEmpty() && roomUnder) {
            g.fill(listX(), under - 3, listX() + listW(), under - 2, PANEL);
            g.drawString(font, Component.translatable("ringrealms.plaque.breakdown"), listX(), under + 2, GOLD);
            int qy = under + 14;
            for (PlaqueView.Points p : t.breakdown()) {
                qy = line(g, "", 0, p.text(), TEXT, "+" + Math.round(p.points()), listX() - 4, qy, listW() + 4,
                        bottom);
            }
        }
        // hovering the bar shows what makes the quality up
        if (t.rated() && !t.breakdown().isEmpty() && mx >= barX && mx < barX + barW && my >= barY && my < barY + 34 && my >= top + 50
                && my < bottom) {
            List<Component> tip = new java.util.ArrayList<>();
            tip.add(Component.translatable("ringrealms.plaque.breakdown").withColor(GOLD));
            for (PlaqueView.Points p : t.breakdown()) {
                tip.add(Component.literal("+" + Math.round(p.points()) + "  ").withColor(GOLD).append(p.text()));
            }
            g.renderComponentTooltip(font, tip, mx, my);
        }
        detailHeight = dy + detailScroll - start;
        if (detailScroll + (bottom - start) < detailHeight) {
            g.drawString(font, "▼", left + listW() + 11, bottom - 9, GOLD); // more below: scroll
        }
        if (detailScroll > 0) {
            g.drawString(font, "▲", left + listW() + 11, top + 52, GOLD);
        }
        if (!view.problem().isEmpty()) {
            List<FormattedCharSequence> lines = font.split(Component.literal(view.problem()), w - 16);
            int py = top + h - 36 - 10 * (lines.size() - 1);
            for (var l : lines) {
                g.drawString(font, l, left + 8, py, BAD);
                py += 10;
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        if (showTypes()) {
            renderTypes(g, mx, my);
            return;
        }
        String title = view.registered() ? (view.name().isEmpty() ? view.typeName() : view.name())
                : Component.translatable("block.ringrealms.building_plaque").getString();
        g.drawString(font, title, left + 8, top + 8, GOLD);
        String sub = view.colonyName() + (view.registered() && !view.name().isEmpty() ? " · " + view.typeName() : "");
        g.drawString(font, sub, left + 8, top + 18, DIM);
        int x = left + 8;
        int y = top + 30;
        if (!view.registered() || !view.owner()) {
            if (!view.registered()) {
                g.drawString(font, Component.translatable("ringrealms.plaque.view_only"), x, y, DIM);
            }
        } else {
            y += 48;
            if (view.fits() > 0) {
                int max = view.maxWorkers();
                g.drawString(font, Component.translatable("ringrealms.plaque.workers_limit"), x, y, DIM);
                g.drawCenteredString(font, max < 0 ? "≤ " + view.fits() : Integer.toString(max), x + 39, y + 15, TEXT);
                y += 34;
            }
            if (view.home()) {
                g.drawString(font, Component.translatable("ringrealms.plaque.who_lives"), x, y, DIM);
            }
        }
        // right column: what the building is, who lives and works here
        int rx = left + w / 2 + 8;
        int ry = top + 30;
        int maxY = top + h - 30;
        for (String f : view.facts()) {
            g.drawString(font, f, rx, ry, TEXT);
            ry += 11;
        }
        PlaqueView.Type own = find(view.current());
        if (own != null && own.rated()) {
            ry = qualityBar(g, own.quality(), rx, ry + 4, w / 2 - 16);
        }
        if (view.registered() && !view.open()) {
            g.drawString(font, Component.translatable("ringrealms.plaque.closed_note"), rx, ry, BAD);
            ry += 11;
        }
        if (own != null && !own.fits()) {
            // out of use: exactly what to mend, each with how
            g.drawString(font, Component.translatable("ringrealms.plaque.to_mend"), rx, ry + 4, BAD);
            ry += 16;
            for (PlaqueView.Req r : own.reqs()) {
                if (!r.ok()) {
                    ry = line(g, "✖", BAD, r.text(), BAD, null, rx, ry, w / 2 - 16, maxY);
                    if (!r.fix().getString().isEmpty()) {
                        ry = line(g, "→", GOLD, r.fix(), GOLD, null, rx + 8, ry - 1, w / 2 - 24, maxY);
                    }
                }
            }
        }
        ry = section(g, "ringrealms.plaque.residents", view.home() ? view.residents() : null, rx, ry + 6, maxY);
        section(g, "ringrealms.plaque.workers", view.workers().isEmpty() ? null : view.workers(), rx, ry + 6, maxY);
        if (!view.problem().isEmpty()) {
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.literal(view.problem()),
                    w / 2 - 12);
            int py = top + h - 34 - 10 * (lines.size() - 1);
            for (var l : lines) {
                g.drawString(font, l, left + 8, py, BAD);
                py += 10;
            }
        }
    }

    private int section(GuiGraphics g, String title, List<String> rows, int x, int y, int maxY) {
        if (rows == null) {
            return y;
        }
        g.drawString(font, Component.translatable(title), x, y, GOLD);
        y += 11;
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("ringrealms.plaque.nobody"), x, y, DIM);
            return y + 11;
        }
        for (int i = 0; i < rows.size(); i++) {
            if (y > maxY - 10) {
                g.drawString(font, Component.translatable("ringrealms.plaque.more", rows.size() - i), x, y, DIM);
                return y + 11;
            }
            g.drawString(font, rows.get(i), x, y, TEXT);
            y += 10;
        }
        return y;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(left, top, left + w, top + h, BG);
        g.renderOutline(left, top, w, h, 0xFF5A5040);
        if (showTypes()) {
            g.fill(left + listW() + 13, top + 50, left + listW() + 14, top + h - 28, PANEL);
        } else {
            g.fill(left + w / 2, top + 28, left + w / 2 + 1, top + h - 28, PANEL);
        }
    }
}
