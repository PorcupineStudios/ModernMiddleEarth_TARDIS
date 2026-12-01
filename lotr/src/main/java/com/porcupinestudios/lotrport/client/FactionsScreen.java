package com.porcupinestudios.lotrport.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.faction.AlignmentHud;
import com.porcupinestudios.lotrport.net.FactionNet;
import com.porcupinestudios.lotrport.net.HudNet;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * LOTR's Factions screen (LOTRGuiFactions), on LOTR's own art from the player's LOTR jar ({@code gui/factions.png},
 * {@code gui/factions_full.png}, {@code gui/alignment.png}, the Red Book's button). Laid out as LOTR's, 256 wide:
 * <ul>
 * <li>above the page the faction's alignment bar with the ranks either side, and its subtitle;</li>
 * <li>the page: the front (alignment, rank, what you've done for or against it, the pledge seal), its ranks, its allies
 * and friends, its enemies and mortal enemies; arrows at the page's sides turn it. The front also shows a little map
 * of its lands and whether it approves of war crimes;</li>
 * <li>below the page a strip of the region's factions in their colours, to drag along (or scroll the wheel), and a
 * button that turns to the next region.</li>
 * </ul>
 * Pledging opens a page that explains it (or why not: mortal enemies you stand with, a broken pledge's cooldown with
 * its bar) with a seal to confirm; breaking a pledge likewise. The faction shown becomes the one the alignment bar
 * watches, as in LOTR. On small windows the whole screen is shrunk. Client only.
 */
public final class FactionsScreen extends Screen {
    private static final ResourceLocation PAGE = LotrPort.id("textures/gui/factions.png");
    private static final ResourceLocation PAGE_FULL = LotrPort.id("textures/gui/factions_full.png");
    private static final ResourceLocation RED_BOOK = LotrPort.id("textures/gui/quest/red_book.png");

    // LOTRGuiFactions' layout, in screen pixels from the top left of its 256-wide frame
    private static final int W = 256;
    private static final int TITLE_Y = -30;
    private static final int BOTTOM = 222;
    private static final int PAGE_Y = 46;
    private static final int PAGE_H = 128;
    private static final int BORDER_LEFT = 16;
    private static final int BORDER_TOP = 12;
    private static final int MAP_X = 159;
    private static final int MAP_Y = 22;
    private static final int MAP_SIZE = 80;
    private static final int STRIP_X = W / 2 - 120;
    private static final int STRIP_Y = 180;
    private static final int STRIP_W = 240;
    private static final int STRIP_H = 14;
    private static final int STRIP_BORDER = 1;
    private static final int KNOB_W = 17;
    private static final int KNOB_H = 12;
    private static final int LIST_LINES = 10;
    /** LOTR's page ink, faded ink, and the parchment's brightness (for faction colours that need darkening). */
    private static final int INK = 0x7A5C43;
    private static final int FADED_INK = 0x543F2E;
    private static final float PAGE_BRIGHTNESS = 0.89f;
    private static final int REFRESH_TICKS = 40;

    private enum Page { FRONT, RANKS, ALLIES, ENEMIES }

    private static Page page = Page.FRONT;

    private FactionNet.View view;
    private String region;
    private List<FactionNet.Entry> list = List.of();
    private int index;
    private boolean pledging;
    private boolean unpledging;
    private boolean draggingStrip;
    private int listScroll;
    private int ticks;
    private float scale = 1;
    private int left;
    private int top;
    /** What the mouse is over this frame, as tooltip lines. */
    private List<Component> tooltip;

    private FactionsScreen(FactionNet.View view) {
        super(Component.translatableWithFallback("ui.lotr_port.factions.title", "Factions"));
        this.view = view;
        select(view.first());
        // the faction on the page is the one the bar watches, as in LOTR
        FactionNet.Entry e = current();
        if (e != null && !e.id().equals(view.watched())) {
            PacketDistributor.sendToServer(new FactionNet.Watch(e.id()));
        }
    }

    /** Asks the server for the screen, showing {@code faction} first ("" = the watched one). */
    public static void request(String faction) {
        PacketDistributor.sendToServer(new FactionNet.Open(faction, true));
    }

    /** A view from the server: refresh the open screen, or open it when asked. */
    public static void show(FactionNet.View view) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof FactionsScreen open) {
            String keep = open.current() != null ? open.current().id() : view.first();
            open.view = view;
            open.select(view.open() ? view.first() : keep);
        } else if (view.open()) {
            mc.setScreen(new FactionsScreen(view));
        }
    }

    private void select(String id) {
        FactionNet.Entry e = view.factions().stream().filter(f -> f.id().equals(id)).findFirst()
                .orElse(view.factions().isEmpty() ? null : view.factions().get(0));
        region = e == null ? "" : e.region();
        list = view.factions().stream().filter(f -> f.region().equals(region)).toList();
        index = Math.max(0, list.indexOf(e));
    }

    private FactionNet.Entry current() {
        return list.isEmpty() ? null : list.get(Mth.clamp(index, 0, list.size() - 1));
    }

    private FactionNet.Entry byId(String id) {
        return view.factions().stream().filter(f -> f.id().equals(id)).findFirst().orElse(null);
    }

    /** A new faction on the page: it becomes the watched one, and any pledge page closes. */
    private void moveTo(int newIndex) {
        int clamped = Mth.clamp(newIndex, 0, Math.max(0, list.size() - 1));
        if (clamped != index) {
            index = clamped;
            listScroll = 0;
            pledging = false;
            unpledging = false;
            FactionNet.Entry e = current();
            if (e != null) {
                PacketDistributor.sendToServer(new FactionNet.Watch(e.id()));
            }
        }
    }

    private List<String> regions() {
        List<String> out = new ArrayList<>();
        for (String r : AlignmentHud.REGIONS) {
            if (view.factions().stream().anyMatch(f -> f.region().equals(r))) {
                out.add(r);
            }
        }
        return out;
    }

    private void nextRegion() {
        List<String> regions = regions();
        if (regions.size() < 2) {
            return;
        }
        String next = regions.get((regions.indexOf(region) + 1) % regions.size());
        list = view.factions().stream().filter(f -> f.region().equals(next)).toList();
        region = next;
        index = -1;
        moveTo(0);
    }

    @Override
    protected void init() {
        int h = BOTTOM - TITLE_Y;
        scale = Math.min(1f, Math.min((width - 8) / (float) W, (height - 8) / (float) h));
        left = Math.round((width - W * scale) / 2);
        top = Math.round((height - h * scale) / 2 - TITLE_Y * scale);
    }

    @Override
    public void tick() {
        if (++ticks % REFRESH_TICKS == 0 && current() != null) {
            PacketDistributor.sendToServer(new FactionNet.Open(current().id(), false));
        }
        FactionNet.Entry e = current();
        if (e != null && pledging && e.alignment() < e.pledgeAlignment()) {
            pledging = false;
        }
        if (e != null && unpledging && !e.id().equals(view.pledge())) {
            unpledging = false;
        }
    }

    private boolean fullPage() {
        return pledging || unpledging || page == Page.RANKS;
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        tooltip = null;
        int mx = (int) Math.floor((mouseX - left) / scale);
        int my = (int) Math.floor((mouseY - top) / scale);
        g.pose().pushPose();
        g.pose().translate(left, top, 0);
        g.pose().scale(scale, scale, 1);
        Component heading = Component.translatableWithFallback("ui.lotr_port.factions.heading",
                "Factions of Middle-earth");
        g.drawString(font, heading, W / 2 - font.width(heading) / 2, TITLE_Y, 0xFFFFFF, true);
        FactionNet.Entry e = current();
        if (e != null) {
            drawFaction(g, e, mx, my);
        } else {
            Component none = Component.translatableWithFallback("ui.lotr_port.factions.none", "There are no factions");
            g.drawString(font, none, W / 2 - font.width(none) / 2, PAGE_Y, 0xFFFFFF, true);
        }
        g.pose().popPose();
        if (tooltip != null) {
            g.renderComponentTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    private void drawFaction(GuiGraphics g, FactionNet.Entry e, int mx, int my) {
        RenderSystem.enableBlend();
        g.blit(fullPage() ? PAGE_FULL : PAGE, 0, PAGE_Y, 0, 0, W, PAGE_H, 256, 256);
        AlignmentBarArt.Bar bar = new AlignmentBarArt.Bar(e.name(), e.color(), e.id().equals(view.pledge()),
                e.ranks(), e.reach(), e.zoneFade());
        AlignmentBarArt.draw(g, font, bar, e.alignment(), W / 2f, 0, true, false, true, true, 0, 0);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Component subtitle = Component.translatableWithFallback(subtitleKey(e), "");
        g.drawString(font, subtitle, W / 2 - font.width(subtitle) / 2, font.lineHeight + 22, 0xFFFFFF, true);

        if (!fullPage()) {
            drawMap(g, e);
            int wcX = MAP_X + 3;
            int wcY = PAGE_Y + MAP_Y + MAP_SIZE + 5;
            g.blit(PAGE, wcX, wcY, e.warCrimes() ? 33 : 41, 142, 8, 8, 256, 256);
            if (inside(mx, my, wcX, wcY, 8, 8)) {
                tooltip = List.of(e.warCrimes()
                        ? Component.translatableWithFallback("ui.lotr_port.factions.war_crimes_yes",
                                "This faction approves of war crimes: killing civilians of its enemies earns its favour")
                        : Component.translatableWithFallback("ui.lotr_port.factions.war_crimes_no",
                                "This faction does not approve of war crimes: killing civilians earns nothing"));
            }
            drawReach(g, e, mx, my);
        }
        int x = BORDER_LEFT;
        int y = PAGE_Y + BORDER_TOP;
        if (pledging || unpledging) {
            drawPledgePage(g, e, x, y, mx, my);
        } else {
            switch (page) {
                case FRONT -> drawFront(g, e, x, y, mx, my);
                case RANKS -> drawLines(g, rankLines(e), x, y, mx, my, 50);
                case ALLIES -> drawLines(g, relationLines(e, "ally", "friend"), x, y, mx, my, 0);
                case ENEMIES -> drawLines(g, relationLines(e, "mortal_enemy", "enemy"), x, y, mx, my, 0);
            }
            pageArrow(g, false, page.ordinal() > 0, mx, my);
            pageArrow(g, true, page.ordinal() < Page.values().length - 1, mx, my);
        }
        drawStrip(g, mx, my);
        drawRegionButton(g, mx, my);
    }

    private static String subtitleKey(FactionNet.Entry e) {
        ResourceLocation id = ResourceLocation.tryParse(e.id());
        return id == null ? "" : "faction." + id.getNamespace() + "." + id.getPath() + ".subtitle";
    }

    /** A little map of the faction's lands, as LOTR's: the map image round its centre, with a black border. */
    private void drawMap(GuiGraphics g, FactionNet.Entry e) {
        if (e.mapRadius() <= 0) {
            return;
        }
        int x0 = MAP_X;
        int y0 = PAGE_Y + MAP_Y;
        int x1 = x0 + MAP_SIZE;
        int y1 = y0 + MAP_SIZE;
        boolean sepia = MapScreen.sepiaMap();
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xFF000000);
        g.fill(x0, y0, x1, y1, MapTextures.ocean(sepia));
        float zoom = MAP_SIZE / (float) (e.mapRadius() * 2);
        int w = MapTextures.width();
        int h = MapTextures.height();
        float u0 = Math.max(0, e.mapX() - e.mapRadius());
        float v0 = Math.max(0, e.mapZ() - e.mapRadius());
        float u1 = Math.min(w, e.mapX() + e.mapRadius());
        float v1 = Math.min(h, e.mapZ() + e.mapRadius());
        if (u1 > u0 && v1 > v0) {
            ResourceLocation tex = MapTextures.get(sepia);
            Minecraft.getInstance().getTextureManager().getTexture(tex).setFilter(false, false);
            float cx = x0 + MAP_SIZE / 2f;
            float cy = y0 + MAP_SIZE / 2f;
            MapScreen.quad(g, tex, cx + (u0 - e.mapX()) * zoom, cy + (v0 - e.mapZ()) * zoom,
                    cx + (u1 - e.mapX()) * zoom, cy + (v1 - e.mapZ()) * zoom, u0 / w, v0 / h, u1 / w, v1 / h, 1f);
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        MapScreen.quad(g, MapScreen.OVERLAY, x0, y0, x1, y1, 0, 0, 1, 1, 0.2f);
    }

    /**
     * How far past its borders the faction's word reaches (its influence range), at half size over the little map;
     * hovering it or the map says what that means.
     */
    private void drawReach(GuiGraphics g, FactionNet.Entry e, int mx, int my) {
        String blocks = java.text.NumberFormat.getIntegerInstance(java.util.Locale.ROOT).format(e.influenceBlocks());
        Component caption = Component.translatableWithFallback("ui.lotr_port.factions.reach", "Reach: %s blocks",
                blocks);
        int w = font.width(caption) / 2;
        int x = MAP_X + MAP_SIZE / 2 - w / 2;
        int y = PAGE_Y + MAP_Y - 7;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.5f, 0.5f, 1f);
        g.drawString(font, caption, 0, 0, INK, false);
        g.pose().popPose();
        boolean overCaption = inside(mx, my, x, y, w + 1, 5);
        boolean overMap = e.mapRadius() > 0 && inside(mx, my, MAP_X, PAGE_Y + MAP_Y, MAP_SIZE, MAP_SIZE);
        if (overCaption || overMap) {
            tooltip = List.of(Component.translatableWithFallback("ui.lotr_port.factions.reach_tip",
                    "Its word reaches %s blocks past its borders", blocks),
                    Component.translatableWithFallback("ui.lotr_port.factions.reach_tip2",
                            "Deeds there still count with it, less the farther out you are").withColor(0xAAAAAA));
        }
    }

    /** LOTR's front page: alignment, rank, the record, and the pledge seal. */
    private void drawFront(GuiGraphics g, FactionNet.Entry e, int x, int y, int mx, int my) {
        Component label = Component.translatableWithFallback("ui.lotr_port.factions.alignment", "Alignment:");
        g.drawString(font, label, x, y, INK, false);
        int vx = x + font.width(label) + 5;
        String value = Alignment.format(e.alignment());
        AlignmentBarArt.text(g, font, Component.literal(value), vx, y, 1f);
        if (e.enemyLimited()) {
            int lockX = vx + font.width(value) + 5;
            g.blit(PAGE, lockX, y, 0, 200, 16, 16, 256, 256);
            FactionNet.Entry pledged = byId(view.pledge());
            if (inside(mx, my, lockX, y, 16, 16) && pledged != null) {
                tooltip = List.of(Component.translatableWithFallback("ui.lotr_port.factions.locked",
                        "Your alignment here cannot rise above %s while you are pledged to %s, its mortal enemy",
                        Alignment.format(0), pledged.name()));
            }
        }
        y += font.lineHeight;
        g.drawString(font, Component.translatableWithFallback("ui.lotr_port.factions.rank", "Rank: %s",
                AlignmentBarArt.fullRankName(e.ranks(), e.alignment())), x, y, INK, false);
        y += font.lineHeight * 2;
        var s = e.stats();
        if (e.alignment() >= 0) {
            y = line(g, x, y, Component.translatableWithFallback("ui.lotr_port.factions.enemies_killed",
                    "Enemies killed: %s", s.enemiesKilled()));
            y = line(g, x, y, Component.translatableWithFallback("ui.lotr_port.factions.trades", "Trades: %s",
                    s.trades()));
            y = line(g, x, y, Component.translatableWithFallback("ui.lotr_port.factions.hires", "Units hired: %s",
                    s.hires()));
            y = line(g, x, y, Component.translatableWithFallback("ui.lotr_port.factions.miniquests",
                    "Mini-quests completed: %s", s.miniquests()));
        }
        if (e.alignment() <= 0) {
            line(g, x, y, Component.translatableWithFallback("ui.lotr_port.factions.npcs_killed", "%s killed: %s",
                    e.name(), s.npcsKilled()));
        }
        drawPledgeButton(g, e, mx, my);
    }

    private int line(GuiGraphics g, int x, int y, Component text) {
        g.drawString(font, text, x, y, INK, false);
        return y + font.lineHeight;
    }

    // the pledge seal: LOTR's 32x32 seals in alignment.png row 180 (0 dim, 1 ready, 2 hovered, 3 broken, 4 hovered)
    private static final int SEAL_X = 14;
    private static final int SEAL_Y = PAGE_Y + PAGE_H - 42;
    private static final int CONFIRM_X = W / 2 - 16;
    private static final int CONFIRM_Y = PAGE_Y + PAGE_H - 44;

    private boolean sealShown(FactionNet.Entry e) {
        if (e.id().equals(view.pledge())) {
            return true;
        }
        return view.pledge().isEmpty() && e.pledgeable() && e.alignment() >= 0;
    }

    private void drawPledgeButton(GuiGraphics g, FactionNet.Entry e, int mx, int my) {
        if (!sealShown(e)) {
            return;
        }
        boolean over = inside(mx, my, SEAL_X, SEAL_Y, 32, 32);
        boolean pledged = e.id().equals(view.pledge());
        int state;
        if (pledged) {
            state = over ? 4 : 1;
            tooltip = over ? List.of(Component.translatableWithFallback("ui.lotr_port.factions.unpledge",
                    "Break your pledge")) : tooltip;
            Component text = Component.translatableWithFallback("ui.lotr_port.factions.pledged", "Pledged");
            g.drawString(font, text, SEAL_X + 40, SEAL_Y + 16 - font.lineHeight / 2, 0xFF0000, false);
        } else {
            boolean enabled = e.alignment() >= e.pledgeAlignment();
            state = !enabled ? 0 : over ? 2 : 1;
            if (over) {
                tooltip = List.of(Component.translatableWithFallback("ui.lotr_port.factions.pledge", "Pledge"),
                        Component.translatableWithFallback("ui.lotr_port.factions.pledge_needs",
                                "Needs %s alignment", Alignment.format(e.pledgeAlignment())));
            }
        }
        g.blit(AlignmentBarArt.TEXTURE, SEAL_X, SEAL_Y, state * 32, 180, 32, 32, 256, 256);
    }

    /** The page that explains a pledge (or why not), or breaking one, with the seal that confirms it. */
    private void drawPledgePage(GuiGraphics g, FactionNet.Entry e, int x, int y, int mx, int my) {
        int width = W - BORDER_LEFT * 2;
        List<FormattedText> lines = new ArrayList<>();
        boolean canConfirm = false;
        if (pledging) {
            List<String> enemies = e.preventing();
            if (!enemies.isEmpty()) {
                lines.addAll(font.getSplitter().splitLines(Component.translatableWithFallback(
                        "ui.lotr_port.factions.pledge_enemies",
                        "You cannot pledge yourself to %s while you stand in favour with its mortal enemies: %s. "
                                + "Lose their favour first.", e.name(), names(enemies)), width,
                        net.minecraft.network.chat.Style.EMPTY));
            } else if (view.cooldownLeft() > 0) {
                lines.addAll(font.getSplitter().splitLines(Component.translatableWithFallback(
                        "ui.lotr_port.factions.pledge_cooldown",
                        "You broke your pledge to %2$s not long ago. No faction will take your oath, %1$s included, "
                                + "until the shame of it has faded.", e.name(), view.broken()), width,
                        net.minecraft.network.chat.Style.EMPTY));
                // LOTR's cooldown bar: the frame, then what is left of the wait
                g.blit(PAGE, W / 2 - 97, PAGE_Y + 56, 0, 240, 194, 16, 256, 256);
                float frac = view.cooldownLength() <= 0 ? 0f : view.cooldownLeft() / (float) view.cooldownLength();
                g.blit(PAGE, W / 2 - 75, PAGE_Y + 60, 22, 232, Mth.ceil(Mth.clamp(frac, 0f, 1f) * 150f), 8, 256,
                        256);
            } else {
                canConfirm = e.alignment() >= e.pledgeAlignment();
                lines.addAll(font.getSplitter().splitLines(Component.translatableWithFallback(
                        "ui.lotr_port.factions.pledge_desc1",
                        "You are about to pledge yourself to %s. While pledged, your gains with it are no longer "
                                + "halved, and you may hire its finest soldiers.", e.name()), width,
                        net.minecraft.network.chat.Style.EMPTY));
                lines.add(FormattedText.EMPTY);
                lines.addAll(font.getSplitter().splitLines(Component.translatableWithFallback(
                        "ui.lotr_port.factions.pledge_desc2",
                        "But its mortal enemies will never again look on you kindly while you serve it, and breaking "
                                + "the pledge will cost you dearly."), width, net.minecraft.network.chat.Style.EMPTY));
            }
            drawSeal(g, CONFIRM_X, CONFIRM_Y, canConfirm, false, mx, my,
                    Component.translatableWithFallback("ui.lotr_port.factions.pledge", "Pledge"));
        } else {
            lines.addAll(font.getSplitter().splitLines(Component.translatableWithFallback(
                    "ui.lotr_port.factions.unpledge_desc1",
                    "You are about to break your pledge to %s. You will lose much of your standing with it.",
                    e.name()), width, net.minecraft.network.chat.Style.EMPTY));
            lines.add(FormattedText.EMPTY);
            lines.addAll(font.getSplitter().splitLines(Component.translatableWithFallback(
                    "ui.lotr_port.factions.unpledge_desc2",
                    "For a time afterwards no faction will accept your pledge."), width,
                    net.minecraft.network.chat.Style.EMPTY));
            drawSeal(g, CONFIRM_X, CONFIRM_Y, true, true, mx, my,
                    Component.translatableWithFallback("ui.lotr_port.factions.unpledge", "Break your pledge"));
        }
        for (FormattedText line : lines) {
            g.drawString(font, net.minecraft.locale.Language.getInstance().getVisualOrder(line), x, y, INK, false);
            y += font.lineHeight;
        }
    }

    private void drawSeal(GuiGraphics g, int x, int y, boolean enabled, boolean broken, int mx, int my,
            Component label) {
        boolean over = inside(mx, my, x, y, 32, 32);
        int state = broken ? (over ? 4 : 3) : !enabled ? 0 : over ? 2 : 1;
        g.blit(AlignmentBarArt.TEXTURE, x, y, state * 32, 180, 32, 32, 256, 256);
        if (over) {
            tooltip = List.of(label);
        }
    }

    private Component names(List<String> ids) {
        List<Component> names = new ArrayList<>();
        for (String id : ids) {
            FactionNet.Entry f = byId(id);
            if (f != null) {
                names.add(f.name());
            }
        }
        if (names.size() > 3) {
            return Component.translatableWithFallback("ui.lotr_port.factions.and_more", "%s, %s, %s and %s more",
                    names.get(0), names.get(1), names.get(2), names.size() - 3);
        }
        return net.minecraft.network.chat.ComponentUtils.formatList(names, Component.literal(", "));
    }

    /** A list line: text in a colour, gold bordered when {@code highlight}. */
    private record Line(Component text, int colour, boolean highlight) {}

    /** LOTR's ranks page: Enemy (at or below 0), Stranger, then each rank, yours in gold; high ranks hidden. */
    private List<Line> rankLines(FactionNet.Entry e) {
        List<Line> out = new ArrayList<>();
        out.add(new Line(Component.translatableWithFallback("ui.lotr_port.factions.ranks", "Ranks:"), INK, false));
        List<HudNet.Rank> ranks = e.ranks();
        HudNet.Rank mine = AlignmentBarArt.rankAt(ranks, e.alignment());
        if (e.alignment() <= 0) {
            out.add(new Line(Component.translatableWithFallback("ui.lotr_port.factions.list_rank", "%s (%s)",
                    AlignmentBarArt.enemyRank(), "-"), INK, mine == null && e.alignment() < 0));
        }
        out.add(new Line(Component.translatableWithFallback("ui.lotr_port.factions.list_rank", "%s (%s)",
                AlignmentBarArt.neutralRank(), Alignment.format(0)), INK, mine == null && e.alignment() >= 0));
        boolean pledged = e.id().equals(view.pledge());
        int at = mine == null ? -1 : ranks.indexOf(mine);
        float next = at + 1 < ranks.size() ? ranks.get(at + 1).alignment() : Float.MAX_VALUE;
        for (HudNet.Rank r : ranks) {
            // LOTR hides what lies past both the pledge rank and the next rank up until you pledge
            boolean hidden = !pledged && e.pledgeable() && r.alignment() > e.pledgeAlignment() && r.alignment() > next;
            Component name = hidden ? Component.literal("?") : r.shortName(AlignmentBarArt.feminine());
            out.add(new Line(Component.translatableWithFallback("ui.lotr_port.factions.list_rank", "%s (%s)", name,
                    Alignment.format(r.alignment())), INK, r == mine));
        }
        return out;
    }

    /** LOTR's allies and enemies pages: a heading per relation, then the factions in their colours. */
    private List<Line> relationLines(FactionNet.Entry e, String first, String second) {
        List<Line> out = new ArrayList<>();
        for (String rel : List.of(first, second)) {
            List<String> ids = e.related(rel);
            List<FactionNet.Entry> others = ids.stream().map(this::byId).filter(java.util.Objects::nonNull).toList();
            if (others.isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.add(new Line(Component.empty(), INK, false));
            }
            out.add(new Line(Component.translatableWithFallback("ui.lotr_port.factions.relation." + rel,
                    RELATION_NAMES.get(rel)), INK, false));
            for (FactionNet.Entry o : others) {
                out.add(new Line(o.name(), contrasting(o.color()), false));
            }
        }
        if (out.isEmpty()) {
            out.add(new Line(Component.translatableWithFallback("ui.lotr_port.factions.relation.none", "None"),
                    FADED_INK, false));
        }
        return out;
    }

    private static final Map<String, String> RELATION_NAMES = Map.of("ally", "Allies:", "friend", "Friends:",
            "enemy", "Enemies:", "mortal_enemy", "Mortal enemies:");

    private void drawLines(GuiGraphics g, List<Line> lines, int x, int y, int mx, int my, int barShift) {
        int shown = Math.min(LIST_LINES, lines.size());
        int max = Math.max(0, lines.size() - shown);
        listScroll = Mth.clamp(listScroll, 0, max);
        for (int i = 0; i < shown; i++) {
            Line l = lines.get(i + listScroll);
            if (l.highlight()) {
                AlignmentBarArt.text(g, font, l.text(), x, y, 1f);
            } else {
                g.drawString(font, l.text(), x, y, l.colour(), false);
            }
            y += font.lineHeight;
        }
        if (max > 0) {
            // LOTR's scroll pane: a thin line and a 7x7 knob
            int bx = 138 + barShift;
            int y0 = PAGE_Y + BORDER_TOP;
            int y1 = y0 + font.lineHeight * shown;
            g.fill(bx + 3, y0, bx + 4, y1, 0xFF000000 | FADED_INK);
            int knob = Math.round(listScroll / (float) max * (y1 - y0 - 7));
            g.fill(bx, y0 + knob, bx + 7, y0 + knob + 7, 0xFF000000 | INK);
        }
    }

    /** LOTR's findContrastingColor: a faction colour too close to the page's brightness is darkened. */
    private static int contrasting(int rgb) {
        float[] hsb = Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
        float limit = 0.4f;
        float b = hsb[2];
        if (Math.abs(b - PAGE_BRIGHTNESS) < limit) {
            b = PAGE_BRIGHTNESS > 0.66f ? PAGE_BRIGHTNESS - limit : PAGE_BRIGHTNESS + limit;
        }
        return Color.HSBtoRGB(hsb[0], hsb[1], b) & 0xFFFFFF;
    }

    /** LOTR's page-turn arrows (factions.png rows 160 and 176) with "<-" / "->" beside them. */
    private void pageArrow(GuiGraphics g, boolean right, boolean enabled, int mx, int my) {
        int x = right ? 232 : 8;
        int y = PAGE_Y + 104;
        boolean over = enabled && inside(mx, my, x, y, 16, 16);
        int state = !enabled ? 0 : over ? 2 : 1;
        g.blit(PAGE, x, y, state * 16, right ? 176 : 160, 16, 16, 256, 256);
        if (enabled) {
            String s = right ? "->" : "<-";
            int ty = y + 8 - font.lineHeight / 2;
            g.drawString(font, s, right ? x - font.width(s) : x + 16, ty, 0, false);
        }
    }

    /** The region's factions as a strip of their colours, with LOTR's knob over the one shown. */
    private void drawStrip(GuiGraphics g, int mx, int my) {
        if (list.size() <= 1) {
            return;
        }
        g.blit(PAGE, STRIP_X, STRIP_Y, 0, 128, STRIP_W, STRIP_H, 256, 256);
        int inner = STRIP_W - STRIP_BORDER * 2;
        for (int i = 0; i < list.size(); i++) {
            int rgb = list.get(i).color();
            float shade = 0.6f;
            g.setColor((rgb >> 16 & 255) / 255f * shade, (rgb >> 8 & 255) / 255f * shade, (rgb & 255) / 255f * shade,
                    1f);
            int x0 = STRIP_X + STRIP_BORDER + Math.round(i / (float) list.size() * inner);
            int x1 = STRIP_X + STRIP_BORDER + Math.round((i + 1) / (float) list.size() * inner);
            // as LOTR's: each faction's segment is the whole strip's inside, squeezed and tinted
            g.blit(PAGE, x0, STRIP_Y + STRIP_BORDER, x1 - x0, STRIP_H - STRIP_BORDER * 2, STRIP_BORDER,
                    128 + STRIP_BORDER, inner, STRIP_H - STRIP_BORDER * 2, 256, 256);
            if (inside(mx, my, x0, STRIP_Y, x1 - x0, STRIP_H)) {
                tooltip = List.of(list.get(i).name());
            }
        }
        g.setColor(1f, 1f, 1f, 1f);
        float scroll = index / (float) (list.size() - 1);
        int knob = Math.round(scroll * (inner - KNOB_W));
        g.blit(PAGE, STRIP_X + STRIP_BORDER + knob, STRIP_Y + STRIP_BORDER, 0, 142, KNOB_W, KNOB_H, 256, 256);
    }

    private static final int REGION_X = W / 2 - 60;
    private static final int REGION_Y = 200;
    private static final int REGION_W = 120;
    private static final int REGION_H = 20;

    /** The Red Book's button (LOTRGuiButtonRedBook) naming the region; it turns to the next. */
    private void drawRegionButton(GuiGraphics g, int mx, int my) {
        if (regions().size() < 2) {
            return;
        }
        boolean over = inside(mx, my, REGION_X, REGION_Y, REGION_W, REGION_H);
        int k = over ? 2 : 1;
        g.blit(RED_BOOK, REGION_X, REGION_Y, 170, 256 + k * 20, REGION_W, REGION_H, 512, 512);
        RenderSystem.enableBlend();
        g.blit(RED_BOOK, REGION_X, REGION_Y, 170, 316, REGION_W / 2, REGION_H, 512, 512);
        g.blit(RED_BOOK, REGION_X + REGION_W / 2, REGION_Y, 370 - REGION_W / 2, 316, REGION_W / 2, REGION_H, 512,
                512);
        Component name = Component.translatableWithFallback("ui.lotr_port.factions.region." + region,
                REGION_NAMES.getOrDefault(region, region));
        g.drawString(font, name, REGION_X + REGION_W / 2 - font.width(name) / 2, REGION_Y + (REGION_H - 8) / 2, INK,
                false);
    }

    private static final Map<String, String> REGION_NAMES = Map.of("west", "The West", "east", "The East",
            "south", "The South", "realms", "Realms");

    // ---------------------------------------------------------------- input

    private static boolean inside(double x, double y, int x0, int y0, int w, int h) {
        return x >= x0 && y >= y0 && x < x0 + w && y < y0 + h;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        double x = (mouseX - left) / scale;
        double y = (mouseY - top) / scale;
        FactionNet.Entry e = current();
        if (e == null) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (inside(x, y, STRIP_X, STRIP_Y, STRIP_W, STRIP_H) && list.size() > 1) {
            draggingStrip = true;
            dragStrip(x);
            return true;
        }
        if (regions().size() > 1 && inside(x, y, REGION_X, REGION_Y, REGION_W, REGION_H)) {
            click();
            nextRegion();
            return true;
        }
        if (pledging || unpledging) {
            if (inside(x, y, CONFIRM_X, CONFIRM_Y, 32, 32)) {
                if (unpledging) {
                    click();
                    PacketDistributor.sendToServer(new FactionNet.Pledge(""));
                    unpledging = false;
                    onClose();
                } else if (e.preventing().isEmpty() && view.cooldownLeft() <= 0
                        && e.alignment() >= e.pledgeAlignment()) {
                    click();
                    PacketDistributor.sendToServer(new FactionNet.Pledge(e.id()));
                    pledging = false;
                }
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (page.ordinal() > 0 && inside(x, y, 8, PAGE_Y + 104, 16, 16)) {
            click();
            page = Page.values()[page.ordinal() - 1];
            listScroll = 0;
            return true;
        }
        if (page.ordinal() < Page.values().length - 1 && inside(x, y, 232, PAGE_Y + 104, 16, 16)) {
            click();
            page = Page.values()[page.ordinal() + 1];
            listScroll = 0;
            return true;
        }
        if (page == Page.FRONT && sealShown(e) && inside(x, y, SEAL_X, SEAL_Y, 32, 32)) {
            if (e.id().equals(view.pledge())) {
                click();
                unpledging = true;
            } else if (e.alignment() >= e.pledgeAlignment()) {
                click();
                pledging = true;
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingStrip) {
            dragStrip((mouseX - left) / scale);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingStrip = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** LOTR's strip: the knob follows the mouse, and the faction under it is shown. */
    private void dragStrip(double x) {
        float scroll = (float) ((x - STRIP_X - KNOB_W / 2.0) / (STRIP_W - KNOB_W));
        moveTo(Math.round(Mth.clamp(scroll, 0f, 1f) * (list.size() - 1)));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double x = (mouseX - left) / scale;
        double y = (mouseY - top) / scale;
        int step = scrollY > 0 ? -1 : 1;
        boolean overList = !pledging && !unpledging && page != Page.FRONT
                && inside(x, y, 0, PAGE_Y, W, PAGE_H);
        if (overList) {
            listScroll += step;
        } else {
            moveTo(index + step);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE && (pledging || unpledging)) {
            pledging = false;
            unpledging = false;
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT && !pledging && !unpledging) {
            moveTo(index - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT && !pledging && !unpledging) {
            moveTo(index + 1);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
                .forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
