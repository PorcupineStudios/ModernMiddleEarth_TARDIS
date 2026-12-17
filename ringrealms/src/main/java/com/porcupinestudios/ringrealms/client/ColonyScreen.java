package com.porcupinestudios.ringrealms.client;

import com.porcupinestudios.ringrealms.net.ColonyView;
import com.porcupinestudios.ringrealms.net.RRNet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The colony screen, the colony's hub (plan {@code ring-realms-ux.md}): a sidebar of pages (Overview with the
 * first-steps list, People, Buildings, Work, Goods, Laws, Research, Justice, Caravans) whose rows link through: a
 * building opens its plaque's screen or is marked in the world, a colonist is found or their card opened. Opened by
 * the Steward's Ledger, the colony key or the Town Hall. Everything shown comes from the server's {@link ColonyView};
 * every change goes back as an action and the server answers with a new view.
 */
public class ColonyScreen extends Screen {
    private static final String[] TABS = {"overview", "journal", "people", "buildings", "work", "goods", "laws",
        "research", "justice", "caravans"};
    /** The sidebar's width. */
    private static final int SIDE = 84;
    private static final int BG = 0xE0101418;
    private static final int PANEL = 0xC0202830;
    private static final int TEXT = 0xFFE8E2D0;
    private static final int DIM = 0xFF9A9486;
    private static final int GOOD = 0xFF7FD07F;
    private static final int BAD = 0xFFE07060;
    private static final int GOLD = 0xFFE8C060;

    private ColonyView view;
    private int tab;
    private int scroll;
    private int selected;
    private EditBox nameBox;
    /** The page's area, right of the sidebar ({@link #frameLeft} and {@link #frameW} are the whole screen's). */
    private int left;
    private int top;
    private int w;
    private int h;
    private int frameLeft;
    private int frameW;
    /** Buildings page: the selected row. */
    private int building;
    /** Clickable links drawn this frame: {y, x0, x1, action}. */
    private final List<Object[]> links = new ArrayList<>();
    /** Caravans tab: the roles picked for the caravan being formed (colonist id -> role), its animals, its boxes. */
    private final Map<String, String> picks = new java.util.LinkedHashMap<>();
    private int animals;
    private EditBox caravanName;
    private EditBox orders;
    private static final List<String> ROLES = List.of("merchant", "guard", "drover");
    /** Policy rows on screen: y and policy id, for clicks. */
    private final List<Object[]> rows = new ArrayList<>();

    public ColonyScreen(ColonyView view) {
        super(Component.literal(view.head().name()));
        this.view = view;
    }

    public UUID colonyId() {
        return view.head().id();
    }

    public void update(ColonyView v) {
        this.view = v;
        rebuildWidgets();
    }

    private void send(String action, String arg) {
        PacketDistributor.sendToServer(new RRNet.ActionPayload(colonyId(), action, arg));
    }

    @Override
    protected void init() {
        frameW = Math.min(width - 20, 420 + SIDE);
        h = Math.min(height - 20, 270);
        frameLeft = (width - frameW) / 2;
        top = (height - h) / 2;
        left = frameLeft + SIDE;
        w = frameW - SIDE;
        int bh = Math.min(20, (h - 30) / TABS.length);
        for (int i = 0; i < TABS.length; i++) {
            int idx = i;
            Component label = Component.translatable("ringrealms.screen.tab." + TABS[i]);
            if (TABS[i].equals("buildings") && view.hub().buildings().stream().anyMatch(b -> b.state()
                    .equals("broken"))) {
                label = label.copy().append(Component.literal(" !").withColor(BAD));
            }
            Button b = Button.builder(label, x -> {
                tab = idx;
                scroll = 0;
                rebuildWidgets();
            }).bounds(frameLeft + 4, top + 24 + i * bh, SIDE - 8, bh - 2).build();
            b.active = tab != i;
            addRenderableWidget(b);
        }
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.screen.refresh"), b -> send("refresh", ""))
                .bounds(left + w - 64, top + h - 22, 60, 18).build());
        nameBox = null;
        if (TABS[tab].equals("overview") && view.head().owner()) {
            nameBox = new EditBox(font, left + 8, top + h - 22, 160, 18, Component.literal("name"));
            nameBox.setMaxLength(48);
            nameBox.setValue(view.head().name());
            addRenderableWidget(nameBox);
            addRenderableWidget(Button.builder(Component.translatable("ringrealms.screen.rename"),
                    b -> send("rename", nameBox.getValue())).bounds(left + 172, top + h - 22, 60, 18).build());
        }
        if (TABS[tab].equals("caravans") && view.head().owner()) {
            initCaravans();
        }
        if (TABS[tab].equals("laws")) {
            addRenderableWidget(Button.builder(Component.translatable("ringrealms.screen.open_editor"),
                    b -> minecraft.setScreen(new RuleEditorScreen(view, this)))
                    .bounds(left + 8, top + h - 22, 140, 18).build());
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        links.clear();
        g.drawString(font, font.plainSubstrByWidth(view.head().name(), SIDE - 8), frameLeft + 6, top + 8, GOLD);
        g.drawString(font, Component.translatable("ringrealms.screen.tab." + TABS[tab]), left + 8, top + 8, GOLD);
        int y = top + 28;
        switch (TABS[tab]) {
            case "overview" -> overview(g, y, mx, my);
            case "journal" -> journal(g, y);
            case "people" -> people(g, y, mx, my);
            case "buildings" -> buildings(g, y, mx, my);
            case "work" -> work(g, y);
            case "goods" -> goods(g, y);
            case "laws" -> {
                policies(g, y, mx, my);
                rules(g, top + h - 17);
            }
            case "research" -> research(g, y, mx, my);
            case "justice" -> justice(g, y, mx, my);
            case "caravans" -> caravans(g, y, mx, my);
            default -> { }
        }
        if (!view.head().problem().isEmpty()) {
            g.drawString(font, view.head().problem(), left + 8, top + h - 34, BAD);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(frameLeft, top, frameLeft + frameW, top + h, BG);
        g.renderOutline(frameLeft, top, frameW, h, 0xFF5A5040);
        g.fill(left - 1, top + 4, left, top + h - 4, 0xFF5A5040);
    }

    private void overview(GuiGraphics g, int y, int mx, int my) {
        ColonyView.Head hd = view.head();
        g.drawString(font, hd.name(), left + 8, y, GOLD);
        g.drawString(font, Component.translatable("ringrealms.screen.level", hd.level(), hd.levelName()),
                left + 8, y + 12, TEXT);
        g.drawString(font, Component.translatable("ringrealms.screen.people", hd.population(), hd.beds()),
                left + 8, y + 24, TEXT);
        g.drawString(font, Component.translatable("ringrealms.screen.mood", Math.round(hd.mood())), left + 8, y + 36,
                hd.mood() < 30 ? BAD : hd.mood() > 65 ? GOOD : TEXT);
        g.drawString(font, Component.translatable("ringrealms.screen.food", String.format("%.1f", hd.foodDays())),
                left + 8, y + 48, hd.foodDays() < 2 ? BAD : TEXT);
        // the left column stops short of the first steps beside it
        var budget = font.split(Component.translatable("ringrealms.screen.policy_budget", hd.complexity(),
                hd.complexityCap(), hd.points()), w / 2 - 12);
        for (int i = 0; i < Math.min(2, budget.size()); i++) {
            g.drawString(font, budget.get(i), left + 8, y + 60 + i * 10, TEXT);
        }
        firstSteps(g, left + w / 2, y, mx, my);
        int by = y + 84;
        for (String b : view.lists().builds()) {
            g.drawString(font, font.plainSubstrByWidth(b, w / 2 - 12), left + 8, by, DIM);
            by += 10;
        }
    }

    /** The Goods page: everything in the stores, most first. */
    private void goods(GuiGraphics g, int y) {
        int x2 = left + 8;
        g.drawString(font, Component.translatable("ringrealms.screen.stores"), x2, y, GOLD);
        int i = 0;
        int colW = (left + w - 8 - x2) / 3;
        List<Map.Entry<String, Integer>> stock = new ArrayList<>(view.lists().stock().entrySet());
        stock.sort(Map.Entry.<String, Integer>comparingByValue().reversed());
        if (stock.isEmpty()) {
            g.drawString(font, Component.translatable("ringrealms.screen.stores_empty"), x2, y + 14, DIM);
        }
        for (Map.Entry<String, Integer> e : stock) {
            int row = i / 3;
            int col = i % 3;
            int ry = y + 12 + row * 18;
            if (ry + 16 > top + h - 30) {
                String more = "+" + (stock.size() - i);
                g.drawString(font, more, left + w - 10 - font.width(more), ry, DIM);
                break;
            }
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    net.minecraft.resources.ResourceLocation.tryParse(e.getKey()));
            var stack = new net.minecraft.world.item.ItemStack(item);
            int ix = x2 + col * colW;
            g.renderItem(stack, ix, ry);
            String count = compact(e.getValue());
            g.drawString(font, count, ix + 18, ry + 4, GOLD);
            g.drawString(font, font.plainSubstrByWidth(stack.getHoverName().getString(), colW - 22 - font.width(count)),
                    ix + 22 + font.width(count), ry + 4, TEXT);
            i++;
        }
    }

    /**
     * The first-steps list (plan slice 5): each line ticks itself off; the first not done shows how to do it. Hover a
     * line for its hint.
     */
    private void firstSteps(GuiGraphics g, int x, int y, int mx, int my) {
        List<ColonyView.Step> steps = view.hub().steps();
        if (steps.isEmpty()) {
            return;
        }
        int width = left + w - 8 - x;
        long done = steps.stream().filter(ColonyView.Step::done).count();
        g.drawString(font, Component.translatable("ringrealms.screen.first_steps", done, steps.size()), x, y, GOLD);
        int ry = y + 13;
        boolean shownHint = false;
        ColonyView.Step hover = null;
        for (ColonyView.Step st : steps) {
            if (ry > top + h - 36) {
                break;
            }
            if (mx >= x && mx < x + width && my >= ry - 1 && my < ry + 10) {
                hover = st;
            }
            g.drawString(font, st.done() ? "✔" : "○", x, ry, st.done() ? GOOD : GOLD);
            g.drawString(font, font.plainSubstrByWidth(st.text(), width - 12), x + 11, ry, st.done() ? DIM : TEXT);
            ry += 11;
            if (!st.done() && !shownHint && !st.hint().isEmpty()) {
                shownHint = true;
                for (var l : font.split(Component.literal(st.hint()), width - 12)) {
                    if (ry > top + h - 36) {
                        break;
                    }
                    g.drawString(font, l, x + 11, ry, DIM);
                    ry += 10;
                }
                ry += 2;
            }
        }
        if (hover != null && !hover.hint().isEmpty()) {
            g.renderTooltip(font, font.split(Component.literal(hover.hint()), 220), mx, my);
        }
    }

    /**
     * The Buildings page: every building with its state (broken first), the selected one's details, what to mend and
     * who is there, and links: open its plaque's screen from here, or mark it in the world.
     */
    private void buildings(GuiGraphics g, int y, int mx, int my) {
        List<ColonyView.BuildingRow> bs = view.hub().buildings();
        if (bs.isEmpty()) {
            g.drawWordWrap(font, Component.translatable("ringrealms.screen.no_buildings"), left + 8, y, w - 16, DIM);
            return;
        }
        int listW = w / 2 - 8;
        int rowsFit = (top + h - 30 - y) / 12;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, bs.size() - rowsFit)));
        building = Math.max(0, Math.min(building, bs.size() - 1));
        for (int i = 0; i < rowsFit && i + scroll < bs.size(); i++) {
            int idx = i + scroll;
            ColonyView.BuildingRow b = bs.get(idx);
            int ry = y + i * 12;
            boolean over = mx >= left + 6 && mx < left + 6 + listW && my >= ry - 1 && my < ry + 11;
            if (idx == building || over) {
                g.fill(left + 6, ry - 1, left + 6 + listW, ry + 10, idx == building ? PANEL : 0x30FFFFFF);
            }
            String mark = switch (b.state()) {
                case "broken" -> "!";
                case "planned" -> "◆";
                case "closed" -> "■";
                default -> "✔";
            };
            g.drawString(font, mark, left + 8, ry, stateColor(b.state()));
            g.drawString(font, font.plainSubstrByWidth(b.name(), listW - 16), left + 18, ry,
                    b.state().equals("closed") ? DIM : TEXT);
            links.add(new Object[] {ry, left + 6, left + 6 + listW, (Runnable) () -> building = idx});
        }
        if (scroll + rowsFit < bs.size()) {
            more(g);
        }
        ColonyView.BuildingRow b = bs.get(building);
        int x = left + w / 2 + 4;
        int pw = left + w - 10 - x;
        g.fill(x - 2, y - 2, left + w - 6, top + h - 28, PANEL);
        g.drawString(font, font.plainSubstrByWidth(b.name(), pw), x, y, GOLD);
        int ty = y + 10;
        if (!b.type().equals(b.name())) {
            g.drawString(font, b.type(), x, ty, DIM);
            ty += 10;
        }
        g.drawString(font, Component.translatable("ringrealms.screen.building_state." + b.state()), x, ty,
                stateColor(b.state()));
        ty += 12;
        for (var l : font.split(Component.literal(b.detail()), pw)) {
            if (ty > top + h - 60) {
                break;
            }
            g.drawString(font, l, x, ty, b.state().equals("ok") || b.state().equals("closed") ? TEXT : BAD);
            ty += 10;
        }
        ty += 4;
        for (String person : b.people()) {
            if (ty > top + h - 50) {
                g.drawString(font, Component.translatable("ringrealms.plaque.more", b.people().size()), x, ty, DIM);
                break;
            }
            g.drawString(font, font.plainSubstrByWidth(person, pw), x, ty, DIM);
            ty += 10;
        }
        int by = top + h - 44;
        String plaque = Long.toString(b.plaque());
        int bx = x;
        bx += link(g, bx, by, Component.translatable("ringrealms.screen.open_plaque").getString(), GOLD, mx, my,
                () -> send("open_plaque", plaque)) + 4;
        link(g, bx, by, Component.translatable("ringrealms.screen.show").getString(), TEXT, mx, my,
                () -> send("show_place", plaque));
    }

    private static int stateColor(String state) {
        return switch (state) {
            case "broken" -> BAD;
            case "planned" -> GOLD;
            case "closed" -> DIM;
            default -> GOOD;
        };
    }

    /** A drawn button that runs {@code action} when clicked; returns its width. */
    private int link(GuiGraphics g, int x, int y, String label, int color, int mx, int my, Runnable action) {
        int bw = Math.max(24, font.width(label) + 8);
        boolean over = mx >= x && mx < x + bw && my >= y - 2 && my < y + 11;
        g.fill(x, y - 2, x + bw, y + 11, over ? 0xFF4A4A3A : 0xFF2A2C30);
        g.renderOutline(x, y - 2, bw, 13, 0xFF5A5040);
        g.drawString(font, label, x + (bw - font.width(label)) / 2, y + 1, color);
        links.add(new Object[] {y - 1, x, x + bw, action});
        return bw;
    }

    /** A list goes on below: scroll for the rest. */
    private void more(GuiGraphics g) {
        Component c = Component.translatable("ringrealms.screen.more");
        g.drawString(font, c, left + (w - font.width(c)) / 2, top + h - 36, DIM);
    }

    /** 12, 1.2k, 34k: a count that fits beside an icon. */
    private static String compact(int n) {
        return n < 1000 ? Integer.toString(n) : n < 10000 ? String.format("%.1fk", n / 1000.0) : (n / 1000) + "k";
    }

    private void bar(GuiGraphics g, int x, int y, int width, double v) {
        g.fill(x, y, x + width, y + 5, 0xFF303030);
        int c = v < 25 ? BAD : v < 50 ? 0xFFE0C060 : GOOD;
        g.fill(x, y, x + (int) (width * Math.max(0, Math.min(100, v)) / 100), y + 5, c);
    }

    private void people(GuiGraphics g, int y, int mx, int my) {
        List<ColonyView.Person> ps = view.lists().people();
        int listW = w / 2 - 8;
        int rowsFit = (top + h - 30 - y) / 12;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, ps.size() - rowsFit)));
        for (int i = 0; i < rowsFit && i + scroll < ps.size(); i++) {
            ColonyView.Person p = ps.get(i + scroll);
            int ry = y + i * 12;
            if (i + scroll == selected) {
                g.fill(left + 6, ry - 1, left + 6 + listW, ry + 10, PANEL);
            }
            boolean newcomer = p.state().equals("applicant");
            g.drawString(font, font.plainSubstrByWidth(p.name(), 70), left + 8, ry, newcomer ? GOLD : TEXT);
            g.drawString(font, newcomer ? Component.translatable("ringrealms.screen.newcomer").getString()
                    : font.plainSubstrByWidth(p.job(), 60), left + 80, ry, newcomer ? GOLD : DIM);
            if (!newcomer) {
                bar(g, left + 144, ry + 2, listW - 140, p.mood());
            }
        }
        if (selected >= ps.size()) {
            return;
        }
        ColonyView.Person p = ps.get(selected);
        int x = left + w / 2 + 4;
        g.fill(x - 2, y - 2, left + w - 6, top + h - 28, PANEL);
        g.drawString(font, p.name(), x, y, GOLD);
        g.drawString(font, font.plainSubstrByWidth(p.race(), w / 2 - 14), x, y + 10, TEXT);
        boolean waiting = p.state().equals("applicant");
        g.drawString(font, font.plainSubstrByWidth(Component.translatable("ringrealms.screen.person", p.age(),
                Math.round(p.health()), waiting ? Component.translatable("ringrealms.screen.applicant").getString()
                        : p.state()).getString(), w / 2 - 14), x, y + 20,
                waiting ? GOLD : p.starvation() > 0 || !p.state().equals("ok") ? BAD : DIM);
        int ty = y + 30;
        for (String text : new String[] {p.skills(), p.social()}) {
            var lines = font.split(Component.literal(text), w / 2 - 14);
            for (int k = 0; k < Math.min(2, lines.size()); k++) {
                g.drawString(font, lines.get(k), x, ty, DIM);
                ty += 10;
            }
        }
        int ny = ty + 2;
        for (Map.Entry<String, Double> n : new java.util.TreeMap<>(p.needs()).entrySet()) {
            g.drawString(font, n.getKey(), x, ny, TEXT);
            bar(g, x + 70, ny + 2, w / 2 - 90, n.getValue());
            ny += 10;
        }
        ny += 2;
        for (String t : p.thoughts()) {
            if (ny > top + h - 50) {
                break;
            }
            g.drawString(font, font.plainSubstrByWidth(t, w / 2 - 14), x, ny, t.contains(" -") ? BAD : GOOD);
            ny += 10;
        }
        if (p.state().equals("applicant") && !p.id().isEmpty()) {
            // a newcomer waiting at the Hall: let them in now, or turn them away
            int by = top + h - 42;
            g.drawString(font, font.plainSubstrByWidth(p.job(), w / 2 - 14), x, by - 12, DIM);
            int bx = x + link(g, x, by, Component.translatable("ringrealms.screen.welcome").getString(), GOOD, mx, my,
                    () -> send("welcome", p.id())) + 8;
            link(g, bx, by, Component.translatable("ringrealms.screen.turn_away").getString(), BAD, mx, my,
                    () -> send("reject", p.id()));
        } else if (!p.id().isEmpty()) {
            int by = top + h - 42;
            int bx = x + link(g, x, by, Component.translatable("ringrealms.screen.card").getString(), GOLD, mx, my,
                    () -> send("card", p.id())) + 4;
            link(g, bx, by, Component.translatable("ringrealms.screen.find").getString(), TEXT, mx, my,
                    () -> send("find", p.id()));
        }
    }

    private void work(GuiGraphics g, int y) {
        g.drawString(font, Component.translatable("ringrealms.screen.jobs"), left + 8, y, GOLD);
        int ry = y + 12;
        int idle = 0;
        for (ColonyView.Job j : view.lists().jobs()) {
            if (j.workers() == 0 && j.wanted() == 0) {
                idle++;
                continue;
            }
            if (ry > top + h - 40) {
                continue;
            }
            g.drawString(font, j.name(), left + 8, ry, TEXT);
            String n = j.workers() + " / " + j.wanted();
            g.drawString(font, n, left + w / 2 - 12 - font.width(n), ry, j.workers() < j.wanted() ? BAD : GOOD);
            ry += 11;
        }
        if (idle > 0) {
            int ly = ry + 4;
            for (var line : font.split(Component.translatable("ringrealms.screen.jobs_unplaced", idle), w / 2 - 16)) {
                g.drawString(font, line, left + 8, ly, DIM);
                ly += 10;
            }
        }
        int x2 = left + w / 2;
        g.drawString(font, Component.translatable("ringrealms.screen.places"), x2, y, GOLD);
        ry = y + 12;
        for (String p : view.lists().places()) {
            if (ry > top + h - 36) {
                break;
            }
            g.drawString(font, font.plainSubstrByWidth(p, w / 2 - 10), x2, ry, TEXT);
            ry += 10;
        }
    }

    private void policies(GuiGraphics g, int y, int mx, int my) {
        rows.clear();
        List<ColonyView.Policy> ps = view.lists().policies();
        int rowsFit = (top + h - 40 - y) / 11;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, ps.size() - rowsFit)));
        String category = "";
        int ry = y;
        ColonyView.Policy hover = null;
        for (int i = scroll; i < ps.size() && ry < top + h - 40; i++) {
            ColonyView.Policy p = ps.get(i);
            if (!p.category().equals(category)) {
                category = p.category();
                g.drawString(font, category.toUpperCase(java.util.Locale.ROOT), left + 8, ry, GOLD);
                ry += 11;
                if (ry >= top + h - 40) {
                    break;
                }
            }
            boolean locked = p.minLevel() > view.head().level();
            if (mx >= left + 6 && mx < left + w - 6 && my >= ry - 1 && my < ry + 10) {
                g.fill(left + 6, ry - 1, left + w - 6, ry + 10, PANEL);
                hover = p;
            }
            g.drawString(font, (p.active() ? "■ " : "□ ") + p.name(), left + 12, ry,
                    locked ? DIM : p.active() ? GOOD : TEXT);
            String cost = "cx " + p.complexity() + "   " + (p.points() > 0 ? "+" : "") + p.points() + " pts"
                    + (locked ? "   level " + p.minLevel() : "");
            g.drawString(font, cost, left + w - 12 - font.width(cost), ry, p.points() < 0 ? BAD : DIM);
            rows.add(new Object[] {ry, p.id()});
            ry += 11;
        }
        if (ry >= top + h - 40) {
            more(g);
        }
        if (scroll > 0) {
            String up = "▲";
            g.drawString(font, up, left + w / 2 - font.width(up) / 2, top + 26, DIM);
        }
        if (hover != null && !hover.description().isEmpty()) {
            g.renderTooltip(font, font.split(Component.literal(hover.description()), 200), mx, my);
        }
    }

    private void research(GuiGraphics g, int y, int mx, int my) {
        rows.clear();
        boolean creative = minecraft != null && minecraft.player != null && minecraft.player.isCreative();
        for (var line : font.split(Component.translatable(creative ? "ringrealms.screen.research_intro_creative"
                : "ringrealms.screen.research_intro"), w - 16)) {
            g.drawString(font, line, left + 8, y, creative ? GOLD : DIM);
            y += 10;
        }
        y += 2;
        List<ColonyView.Project> ps = view.lists().research();
        int rowsFit = (top + h - 40 - y) / 11;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, ps.size() - rowsFit)));
        String lane = "";
        int ry = y;
        ColonyView.Project hover = null;
        for (int i = scroll; i < ps.size() && ry < top + h - 40; i++) {
            ColonyView.Project p = ps.get(i);
            if (!p.lane().equals(lane)) {
                lane = p.lane();
                g.drawString(font, lane.toUpperCase(java.util.Locale.ROOT), left + 8, ry, GOLD);
                ry += 11;
                if (ry >= top + h - 40) {
                    break;
                }
            }
            if (mx >= left + 6 && mx < left + w - 6 && my >= ry - 1 && my < ry + 10) {
                g.fill(left + 6, ry - 1, left + w - 6, ry + 10, PANEL);
                hover = p;
            }
            int color = switch (p.state()) {
                case "DONE" -> GOOD;
                case "QUEUED" -> GOLD;
                case "CLOSED", "BLOCKED" -> DIM;
                default -> TEXT;
            };
            String mark = switch (p.state()) {
                case "DONE" -> "✔ ";
                case "QUEUED" -> "▶ ";
                case "CLOSED" -> "✖ ";
                default -> "□ ";
            };
            g.drawString(font, mark + p.name() + "  (tier " + p.tier() + ")", left + 12, ry, color);
            String right = p.state().equals("DONE") ? "done" : Math.round(p.progress()) + " / " + Math.round(p.cost())
                    + (p.reason().isEmpty() ? "" : "   " + p.reason());
            g.drawString(font, font.plainSubstrByWidth(right, w / 2 - 12), left + w - 12
                    - font.width(font.plainSubstrByWidth(right, w / 2 - 12)), ry, DIM);
            rows.add(new Object[] {ry, p.id()});
            ry += 11;
        }
        if (ry >= top + h - 40) {
            more(g);
        }
        if (scroll > 0) {
            String up = "▲";
            g.drawString(font, up, left + w / 2 - font.width(up) / 2, top + 26, DIM);
        }
        if (hover != null && !hover.description().isEmpty()) {
            g.renderTooltip(font, font.split(Component.literal(hover.description()), 200), mx, my);
        }
    }

    /**
     * Cases (open first; Guilty and Innocent buttons while the owner judges by hand) and the held: prisoners,
     * labourers and slaves, each with a Free button. Rows: {y, action, arg, x0, x1}.
     */
    private void justice(GuiGraphics g, int y, int mx, int my) {
        rows.clear();
        ColonyView.Justice j = view.lists().justice();
        boolean byHand = j.mode().equals("owner");
        g.drawString(font, Component.translatable("ringrealms.screen.justice_mode",
                Component.translatable("ringrealms.justice.mode." + j.mode())), left + 8, y, GOLD);
        int ry = y + 14;
        int colW = w * 3 / 5;
        int rowsFit = (top + h - 40 - ry) / 11;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, j.cases().size() - rowsFit)));
        if (j.cases().isEmpty()) {
            g.drawString(font, Component.translatable("ringrealms.screen.no_cases"), left + 8, ry, DIM);
        }
        for (int i = scroll; i < j.cases().size() && ry < top + h - 40; i++) {
            ColonyView.CaseRow c = j.cases().get(i);
            int textW = colW - (c.open() && byHand && view.head().owner() ? 64 : 8);
            g.drawString(font, font.plainSubstrByWidth(c.text(), textW), left + 8, ry, c.open() ? TEXT : DIM);
            if (c.open() && byHand && view.head().owner()) {
                int bx = left + colW - 58;
                button(g, bx, ry, "✔", GOOD, mx, my);
                button(g, bx + 28, ry, "✖", BAD, mx, my);
                rows.add(new Object[] {ry, "verdict", c.id() + ":guilty", bx, bx + 24});
                rows.add(new Object[] {ry, "verdict", c.id() + ":innocent", bx + 28, bx + 52});
            }
            ry += 11;
        }
        int x2 = left + colW + 6;
        g.drawString(font, Component.translatable("ringrealms.screen.held"), x2, y + 14, GOLD);
        int hy = y + 26;
        if (j.held().isEmpty()) {
            g.drawString(font, Component.translatable("ringrealms.screen.none_held"), x2, hy, DIM);
        }
        for (ColonyView.Held held : j.held()) {
            if (hy > top + h - 40) {
                break;
            }
            int textW = w - colW - (view.head().owner() ? 44 : 14);
            g.drawString(font, font.plainSubstrByWidth(held.text(), textW), x2, hy, TEXT);
            if (view.head().owner()) {
                int bx = left + w - 36;
                button(g, bx, hy, Component.translatable("ringrealms.screen.free").getString(), GOOD, mx, my);
                rows.add(new Object[] {hy, "free", held.id(), bx, bx + 30});
            }
            hy += 11;
        }
    }

    private void button(GuiGraphics g, int x, int y, String label, int color, int mx, int my) {
        int bw = Math.max(24, font.width(label) + 6);
        boolean over = mx >= x && mx < x + bw && my >= y - 1 && my < y + 10;
        g.fill(x, y - 1, x + bw, y + 10, over ? 0xFF4A4A3A : PANEL);
        g.drawString(font, label, x + (bw - font.width(label)) / 2, y + 1, color);
    }

    /** What happened lately in the colony ({@link JournalPanel}); the mouse wheel scrolls it. */
    private void journal(GuiGraphics g, int y) {
        // stop above the bottom row (Refresh), so a long line never runs under it
        int total = JournalPanel.render(g, font, left + 8, y, w - 16, top + h - 26 - y, view.journal(), scroll);
        scroll = Math.min(scroll, Math.max(0, total - 1));
    }

    /** Beside the Laws page's rule editor button: how many rule programs there are. */
    private void rules(GuiGraphics g, int y) {
        int n = view.lists().rules().split("\"name\"", -1).length - 1;
        g.drawString(font, Component.translatable("ringrealms.screen.rules_count", n), left + 154, y, DIM);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        for (Object[] l : new ArrayList<>(links)) {
            int ly = (int) l[0];
            if (my >= ly - 1 && my < ly + 11 && mx >= (int) l[1] && mx < (int) l[2]) {
                ((Runnable) l[3]).run();
                return true;
            }
        }
        int y = top + 28;
        if (TABS[tab].equals("people") && mx < left + w / 2) {
            int i = (int) ((my - y + 1) / 12) + scroll;
            if (my >= y - 1 && i >= 0 && i < view.lists().people().size()) {
                selected = i;
                return true;
            }
        }
        if (TABS[tab].equals("caravans")) {
            for (Object[] r : rows) {
                int ry = (int) r[0];
                if (my >= ry - 1 && my < ry + 10 && mx >= (int) r[3] && mx < (int) r[4]) {
                    caravanClick((String) r[1], (String) r[2]);
                    return true;
                }
            }
        }
        if (TABS[tab].equals("justice") && view.head().owner()) {
            for (Object[] r : rows) {
                int ry = (int) r[0];
                if (my >= ry - 1 && my < ry + 10 && mx >= (int) r[3] && mx < (int) r[4]) {
                    send((String) r[1], (String) r[2]);
                    return true;
                }
            }
        }
        if (TABS[tab].equals("research") && view.head().owner()) {
            for (Object[] r : rows) {
                int ry = (int) r[0];
                if (my >= ry - 1 && my < ry + 10 && mx >= left + 6 && mx < left + w - 6) {
                    send("research", (String) r[1]);
                    return true;
                }
            }
        }
        if (TABS[tab].equals("laws") && view.head().owner()) {
            for (Object[] r : rows) {
                int ry = (int) r[0];
                if (my >= ry - 1 && my < ry + 10 && mx >= left + 6 && mx < left + w - 6) {
                    send("policy", (String) r[1]);
                    return true;
                }
            }
        }
        return false;
    }

    // ---- caravans

    private int half() {
        return left + w / 2 + 4;
    }

    private void initCaravans() {
        int x = half();
        int rw = left + w - 8 - x;
        String keepName = caravanName == null ? "" : caravanName.getValue();
        String keepOrders = orders == null ? "" : orders.getValue();
        caravanName = new EditBox(font, x, top + 40, rw - 64, 16, Component.literal("caravan"));
        caravanName.setMaxLength(32);
        caravanName.setHint(Component.translatable("ringrealms.caravan.name_hint"));
        caravanName.setValue(keepName);
        addRenderableWidget(caravanName);
        addRenderableWidget(Button.builder(Component.literal("-"), b -> {
            animals = Math.max(0, animals - 1);
        }).bounds(x + rw - 60, top + 40, 16, 16).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> {
            animals = Math.min(view.lists().caravans().packAnimals(), animals + 1);
        }).bounds(x + rw - 16, top + 40, 16, 16).build());
        int by = top + h - 84;
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.caravan.form"), b -> {
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            o.addProperty("name", caravanName.getValue());
            com.google.gson.JsonObject m = new com.google.gson.JsonObject();
            picks.forEach(m::addProperty);
            o.add("members", m);
            o.addProperty("animals", animals);
            send("caravan_form", o.toString());
        }).bounds(x, by, (rw - 4) / 2, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.caravan.disband"),
                b -> send("caravan_disband", caravanName.getValue())).bounds(x + (rw + 4) / 2, by, (rw - 4) / 2, 18)
                .build());
        orders = new EditBox(font, left + 8, by + 22, w - 16 - 54, 16, Component.literal("orders"));
        orders.setMaxLength(512);
        orders.setHint(Component.translatable("ringrealms.caravan.orders_hint"));
        orders.setValue(keepOrders);
        addRenderableWidget(orders);
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.caravan.send"),
                b -> send("caravan_send", orders.getValue())).bounds(left + w - 58, by + 22, 50, 16).build());
    }

    private void caravanClick(String kind, String arg) {
        if (kind.equals("pick") && view.head().owner()) {
            String now = picks.get(arg);
            int i = now == null ? 0 : ROLES.indexOf(now) + 1;
            if (i >= ROLES.size()) {
                picks.remove(arg);
            } else {
                picks.put(arg, ROLES.get(i));
            }
        } else if (kind.equals("caravan") && caravanName != null) {
            caravanName.setValue(arg);
            if (orders != null && orders.getValue().isBlank()) {
                orders.setValue(arg + " > ");
            }
        }
    }

    private void caravans(GuiGraphics g, int y, int mx, int my) {
        rows.clear();
        ColonyView.Caravans cv = view.lists().caravans();
        int x = left + 8;
        int colW = w / 2 - 12;
        int bottom = top + h - (view.head().owner() ? 90 : 36);
        if (cv.rows().isEmpty()) {
            g.drawWordWrap(font, Component.translatable("ringrealms.caravan.none"), x, y, colW, DIM);
        }
        int ry = y;
        for (ColonyView.CaravanRow r : cv.rows()) {
            if (ry > bottom - 10) {
                break;
            }
            g.drawString(font, r.name(), x, ry, GOLD);
            rows.add(new Object[] {ry, "caravan", r.name(), x, x + colW});
            g.drawString(font, font.plainSubstrByWidth(r.status(), colW), x, ry + 10,
                    r.status().equals("home") ? GOOD : TEXT);
            String who = String.join(", ", r.members()) + (r.animals() > 0 ? ", " + r.animals() + " animals" : "");
            g.drawString(font, font.plainSubstrByWidth(who, colW), x, ry + 20, DIM);
            String last = Component.translatable("ringrealms.caravan.profit", Math.round(r.lastProfit()), r.trips())
                    .getString() + (r.report().isEmpty() ? "" : ": " + r.report());
            g.drawString(font, font.plainSubstrByWidth(last, colW), x, ry + 30, r.lastProfit() < 0 ? BAD : DIM);
            ry += 44;
        }
        if (!view.head().owner()) {
            return;
        }
        int hx = half();
        int rw = left + w - 8 - hx;
        g.drawString(font, font.plainSubstrByWidth(Component.translatable("ringrealms.caravan.form_title").getString(),
                rw), hx, y, GOLD);
        // the pack animals picked, between the - and + buttons
        String count = Component.translatable("ringrealms.caravan.animals", animals, cv.packAnimals()).getString();
        g.drawString(font, count, hx + rw - 30 - font.width(count) / 2, top + 44, DIM);
        int cy = top + 60;
        for (ColonyView.Candidate c : cv.candidates()) {
            if (cy > top + h - 96) {
                break;
            }
            String role = picks.get(c.id());
            String line = c.name() + ", " + c.job() + (c.caravan().isEmpty() ? "" : " [" + c.caravan() + "]");
            boolean hover = mx >= hx && mx < hx + rw && my >= cy - 1 && my < cy + 10;
            if (hover) {
                g.fill(hx - 2, cy - 1, hx + rw, cy + 10, 0x30FFFFFF);
            }
            g.drawString(font, font.plainSubstrByWidth(line, rw - 54), hx, cy, role == null ? TEXT : GOLD);
            if (role != null) {
                g.drawString(font, role, hx + rw - font.width(role), cy, GOLD);
            }
            rows.add(new Object[] {cy, "pick", c.id(), hx, hx + rw});
            cy += 11;
        }
        String dests = cv.destinations().isEmpty()
                ? Component.translatable("ringrealms.caravan.no_destinations").getString()
                : Component.translatable("ringrealms.caravan.destinations", String.join(", ", cv.destinations()))
                        .getString();
        g.drawString(font, font.plainSubstrByWidth(dests, w - 16), left + 8, top + h - 26 - 18, DIM);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, scroll - (int) Math.signum(sy));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
