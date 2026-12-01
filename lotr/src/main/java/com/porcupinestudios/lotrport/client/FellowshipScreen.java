package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.social.FellowshipNet;
import com.porcupinestudios.lotrport.social.Fellowships;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * LOTR's fellowship screen (LOTRGuiFellowships), page by page as LOTR had it: your fellowships (those you lead, then
 * the others), creating one, a fellowship's members with its leader's and guides' marks and the row icons to remove,
 * make guide or hand over, the option icons (invite, disband, rename, set icon from your held item, and LOTR's three
 * switches), your invitations to accept or turn down, and a check before anything that can't be undone. Icons come
 * from LOTR's {@code fellowships.png} in the player's LOTR jar. The server decides every request
 * ({@link Fellowships#act}) and sends the new state back.
 */
public class FellowshipScreen extends Screen {
    private static final ResourceLocation ICONS = LotrPort.id("textures/gui/fellowships.png");
    private static final int W = 240;
    private static final int H = 224;
    private static final int ROW = 14;
    private static final int LIST_ROWS = 9;

    private enum Page { LIST, CREATE, FELLOWSHIP, INVITE, RENAME, INVITES, CONFIRM }

    private FellowshipNet.State data;
    private Page page = Page.LIST;
    private UUID viewing;
    /** The request a CONFIRM page asks about, and the member it's about ("" if none). */
    private Fellowships.Kind confirmKind;
    private UUID confirmWho;
    private int scroll;
    private EditBox text;
    private int left;
    private int top;

    private FellowshipScreen(FellowshipNet.State data) {
        super(Component.translatableWithFallback("lotr.gui.fellowships.title", "Fellowships"));
        this.data = data;
    }

    /** From the server: opens the screen, or refreshes it if it is open. */
    public static void show(FellowshipNet.State state) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof FellowshipScreen open) {
            open.data = state;
            if (open.page != Page.LIST && open.page != Page.CREATE && open.page != Page.INVITES
                    && open.view().isEmpty()) {
                open.page = Page.LIST; // left, removed or disbanded
            } else if (state.error().isEmpty() && (open.page == Page.CREATE || open.page == Page.CONFIRM
                    || open.page == Page.INVITE || open.page == Page.RENAME)) {
                open.page = open.view().isPresent() ? Page.FELLOWSHIP : Page.LIST; // the request went through
            }
            open.rebuildWidgets();
        } else if (state.open()) {
            mc.setScreen(new FellowshipScreen(state));
        }
    }

    private Optional<FellowshipNet.View> view() {
        return data.fellowships().stream().filter(v -> v.id().equals(viewing)).findFirst();
    }

    private static Component tr(String key, String english, Object... args) {
        return Component.translatableWithFallback(key, english, args);
    }

    private void send(Fellowships.Kind kind, String arg) {
        PacketDistributor.sendToServer(new FellowshipNet.Act(kind.ordinal(),
                viewing == null || kind == Fellowships.Kind.CREATE ? "" : viewing.toString(), arg));
    }

    private void go(Page p) {
        page = p;
        scroll = 0;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = Math.max(14, (height - H) / 2);
        int cx = left + W / 2;
        int bottom = top + H - 22;
        text = null;
        addRenderableWidget(LotrWidgets.menuReturn(left, top, H));
        switch (page) {
            case LIST -> {
                Button create = addRenderableWidget(Button.builder(tr("lotr.gui.fellowships.create",
                        "Create a Fellowship"), b -> go(Page.CREATE)).bounds(cx - 102, bottom, 100, 20).build());
                create.active = data.canCreate();
                if (!data.canCreate()) {
                    create.setTooltip(Tooltip.create(tr("lotr.gui.fellowships.createLimit",
                            "Earn more achievements to lead more fellowships")));
                }
                addRenderableWidget(Button.builder(Component.literal(tr("lotr.gui.fellowships.invitesTooltip",
                        "Invitations").getString() + " (" + data.invites().size() + ")"), b -> go(Page.INVITES))
                        .bounds(cx + 2, bottom, 100, 20).build());
            }
            case CREATE, INVITE, RENAME -> {
                text = new EditBox(font, cx - 80, top + 70, 160, 20, Component.empty());
                text.setMaxLength(page == Page.INVITE ? 16 : Math.max(1, data.maxNameLength()));
                if (page == Page.RENAME) {
                    view().ifPresent(v -> text.setValue(v.name()));
                }
                addRenderableWidget(text);
                setInitialFocus(text);
                Component label = switch (page) {
                    case CREATE -> tr("lotr.gui.fellowships.createThis", "Create Fellowship");
                    case INVITE -> tr("lotr.gui.fellowships.inviteThis", "Send Invitation");
                    default -> tr("lotr.gui.fellowships.renameThis", "Rename Fellowship");
                };
                addRenderableWidget(Button.builder(label, b -> {
                    String v = text.getValue().strip();
                    if (!v.isEmpty()) {
                        send(page == Page.CREATE ? Fellowships.Kind.CREATE : page == Page.INVITE
                                ? Fellowships.Kind.INVITE : Fellowships.Kind.RENAME, v);
                    }
                }).bounds(cx - 60, top + 100, 120, 20).build());
                back(cx, bottom);
            }
            case FELLOWSHIP -> fellowshipWidgets(cx, bottom);
            case INVITES -> back(cx, bottom);
            case CONFIRM -> {
                addRenderableWidget(Button.builder(confirmLabel(), b -> send(confirmKind,
                        confirmWho == null ? "" : confirmWho.toString())).bounds(cx - 60, top + 110, 120, 20)
                        .build());
                back(cx, bottom);
            }
            default -> { }
        }
    }

    private void back(int cx, int bottom) {
        addRenderableWidget(Button.builder(tr("gui.back", "Back"), b -> go(page == Page.CREATE
                || page == Page.INVITES || view().isEmpty() ? Page.LIST : page == Page.FELLOWSHIP ? Page.LIST
                : Page.FELLOWSHIP)).bounds(cx - 40, bottom, 80, 20).build());
    }

    private void fellowshipWidgets(int cx, int bottom) {
        Optional<FellowshipNet.View> found = view();
        if (found.isEmpty()) {
            page = Page.LIST;
            init();
            return;
        }
        FellowshipNet.View v = found.get();
        boolean leader = v.myRole() == FellowshipNet.LEADER;
        boolean leads = v.myRole() >= FellowshipNet.GUIDE;
        List<AbstractButton> icons = new ArrayList<>();
        if (leads) {
            icons.add(new FsIcon(0, tr("lotr.gui.fellowships.invite", "Invite a player"), () -> go(Page.INVITE)));
        }
        if (leader) {
            icons.add(new FsIcon(16, tr("lotr.gui.fellowships.disband", "Disband the Fellowship"),
                    () -> confirm(Fellowships.Kind.DISBAND, null)));
            icons.add(new FsIcon(32, tr("lotr.gui.fellowships.rename", "Rename the Fellowship"),
                    () -> go(Page.RENAME)));
        }
        if (leads) {
            icons.add(new FsIcon(48, tr("lotr.gui.fellowships.setIcon", "Set the icon to your held item"),
                    () -> send(Fellowships.Kind.SET_ICON, "")));
            icons.add(new FsIcon(64, tr("lotr.gui.fellowships.togglePVP", "Toggle PvP among members"),
                    () -> send(Fellowships.Kind.TOGGLE_PVP, "")));
            icons.add(new FsIcon(80, tr("lotr.gui.fellowships.toggleHiredFF",
                    "Toggle friendly fire on members' hired units"), () -> send(Fellowships.Kind.TOGGLE_HIRED_FF, "")));
        }
        if (leader) {
            icons.add(new FsIcon(96, tr("lotr.gui.fellowships.toggleMapShow", "Toggle members on the map"),
                    () -> send(Fellowships.Kind.TOGGLE_MAP, "")));
        }
        int gap = 4;
        int x = cx - (icons.size() * 16 + Math.max(0, icons.size() - 1) * gap) / 2;
        for (AbstractButton b : icons) {
            b.setX(x);
            b.setY(top + 168);
            addRenderableWidget(b);
            x += 16 + gap;
        }
        if (!leader) {
            addRenderableWidget(Button.builder(tr("lotr.gui.fellowships.leave", "Leave Fellowship"),
                    b -> confirm(Fellowships.Kind.LEAVE, null)).bounds(cx + 44, bottom, 76, 20).build());
        }
        addRenderableWidget(Button.builder(tr("gui.back", "Back"), b -> go(Page.LIST))
                .bounds(cx - 40, bottom, 80, 20).build());
    }

    private void confirm(Fellowships.Kind kind, UUID who) {
        confirmKind = kind;
        confirmWho = who;
        go(Page.CONFIRM);
    }

    private Component confirmLabel() {
        return switch (confirmKind) {
            case DISBAND -> tr("lotr.gui.fellowships.disbandThis", "Disband Fellowship");
            case LEAVE -> tr("lotr.gui.fellowships.leaveThis", "Leave Fellowship");
            case REMOVE -> tr("lotr.gui.fellowships.remove", "Remove Player");
            case GUIDE -> tr("lotr.gui.fellowships.op", "Make Guide");
            case UNGUIDE -> tr("lotr.gui.fellowships.deop", "Remove Guide");
            case TRANSFER -> tr("lotr.gui.fellowships.transfer", "Transfer Fellowship");
            default -> tr("gui.yes", "Yes");
        };
    }

    private List<Component> confirmText(FellowshipNet.View v) {
        String who = v.members().stream().filter(m -> m.id().equals(confirmWho)).map(FellowshipNet.Member::name)
                .findFirst().orElse("");
        List<Component> out = new ArrayList<>();
        switch (confirmKind) {
            case DISBAND -> {
                out.add(tr("lotr.gui.fellowships.disbandCheck1", "Disband %s?", v.name()));
                out.add(tr("lotr.gui.fellowships.disbandCheck2", "It will be lost forever."));
                out.add(tr("lotr.gui.fellowships.disbandCheck3", "You could hand it over instead."));
            }
            case LEAVE -> {
                out.add(tr("lotr.gui.fellowships.leaveCheck1", "Leave %s?", v.name()));
                out.add(tr("lotr.gui.fellowships.leaveCheck2", "You can only come back if invited."));
            }
            case REMOVE -> out.add(tr("lotr.gui.fellowships.removeCheck", "Remove %2$s from %1$s?", v.name(), who));
            case GUIDE -> {
                out.add(tr("lotr.gui.fellowships.opCheck1", "Make %2$s a guide of %1$s?", v.name(), who));
                out.add(tr("lotr.gui.fellowships.opCheck2", "Guides can invite, remove and change settings."));
            }
            case UNGUIDE -> out.add(tr("lotr.gui.fellowships.deopCheck", "Remove %2$s as a guide of %1$s?",
                    v.name(), who));
            case TRANSFER -> {
                out.add(tr("lotr.gui.fellowships.transferCheck1", "Hand %1$s to %2$s?", v.name(), who));
                out.add(tr("lotr.gui.fellowships.transferCheck2", "You will no longer lead it."));
            }
            default -> { }
        }
        return out;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int cx = left + W / 2;
        g.drawCenteredString(font, title, cx, top - 10, 0xFFFFFF);
        switch (page) {
            case LIST -> renderList(g, cx, mouseX, mouseY);
            case CREATE -> g.drawCenteredString(font, tr("lotr.gui.fellowships.createName", "Name your Fellowship:"),
                    cx, top + 56, 0xFFFFFF);
            case INVITE -> view().ifPresent(v -> g.drawCenteredString(font, tr("lotr.gui.fellowships.inviteName",
                    "Invite a player to %s:", v.name()), cx, top + 56, 0xFFFFFF));
            case RENAME -> view().ifPresent(v -> g.drawCenteredString(font, tr("lotr.gui.fellowships.renameName",
                    "New name for %s:", v.name()), cx, top + 56, 0xFFFFFF));
            case FELLOWSHIP -> view().ifPresent(v -> renderFellowship(g, v, cx, mouseX, mouseY));
            case INVITES -> renderInvites(g, cx, mouseX, mouseY);
            case CONFIRM -> view().ifPresent(v -> {
                int y = top + 60;
                for (Component line : confirmText(v)) {
                    for (FormattedCharSequence s : font.split(line, W - 20)) {
                        g.drawCenteredString(font, s, cx, y, 0xFFFFFF);
                        y += 10;
                    }
                }
            });
            default -> { }
        }
        if (!data.error().isEmpty()) {
            g.drawCenteredString(font, data.error(), cx, top + H - 34, 0xFF6060);
        }
    }

    /** The rows of the list page: those you lead, then the others. Each row is a fellowship. */
    private List<FellowshipNet.View> listed() {
        List<FellowshipNet.View> out = new ArrayList<>();
        data.fellowships().stream().filter(v -> v.myRole() == FellowshipNet.LEADER).forEach(out::add);
        data.fellowships().stream().filter(v -> v.myRole() != FellowshipNet.LEADER).forEach(out::add);
        return out;
    }

    private void renderList(GuiGraphics g, int cx, int mouseX, int mouseY) {
        List<FellowshipNet.View> rows = listed();
        if (rows.isEmpty()) {
            g.drawCenteredString(font, tr("screen.lotr_port.fellowships.none", "You aren't in any fellowship"), cx,
                    top + 40, 0xA0A0A0);
            return;
        }
        int y = top + 10;
        boolean leaderHeader = false;
        boolean otherHeader = false;
        int shown = 0;
        for (int i = scroll; i < rows.size() && shown < LIST_ROWS; i++, shown++) {
            FellowshipNet.View v = rows.get(i);
            boolean leads = v.myRole() == FellowshipNet.LEADER;
            if (leads && !leaderHeader) {
                leaderHeader = true;
                g.drawString(font, tr("lotr.gui.fellowships.leading", "Leading Fellowships"), left + 10, y, 0xC0C0C0);
                y += 12;
            } else if (!leads && !otherHeader) {
                otherHeader = true;
                g.drawString(font, tr("lotr.gui.fellowships.member", "Other Fellowships"), left + 10, y, 0xC0C0C0);
                y += 12;
            }
            boolean over = mouseX >= left + 10 && mouseX < left + W - 10 && mouseY >= y && mouseY < y + ROW;
            renderEntry(g, v.icon(), tr("lotr.gui.fellowships.nameAndPlayers", "%s (%s members)", v.name(),
                    v.members().size()), left + 14, y, over);
            y += ROW;
        }
    }

    private void renderEntry(GuiGraphics g, String icon, Component name, int x, int y, boolean over) {
        ItemStack stack = iconStack(icon);
        g.pose().pushPose();
        g.pose().translate(x, y - 1, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
        g.drawString(font, name, x + 16, y + 2, over ? 0xFFFFA0 : 0xFFFFFF);
    }

    private static ItemStack iconStack(String icon) {
        ResourceLocation id = icon.isEmpty() ? null : ResourceLocation.tryParse(icon);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return new ItemStack(Items.IRON_SWORD);
        }
        return new ItemStack(BuiltInRegistries.ITEM.get(id));
    }

    private void renderFellowship(GuiGraphics g, FellowshipNet.View v, int cx, int mouseX, int mouseY) {
        renderEntry(g, v.icon(), Component.literal(v.name()), cx - font.width(v.name()) / 2 - 8, top + 4, false);
        g.drawCenteredString(font, tr("lotr.gui.fellowships.memberCount", "%s members", v.members().size()), cx,
                top + 18, 0xA0A0A0);
        Component hovered = null;
        int y = top + 32;
        for (int i = scroll; i < v.members().size() && i < scroll + LIST_ROWS; i++) {
            FellowshipNet.Member m = v.members().get(i);
            int x = left + 20;
            g.drawString(font, m.name(), x, y, m.online() ? 0xFFFFFF : 0x808080);
            int after = x + font.width(m.name() + " ");
            if (m.role() == FellowshipNet.LEADER) {
                g.blit(ICONS, after, y, 0, 0, 8, 8, 256, 256);
            } else if (m.role() == FellowshipNet.GUIDE) {
                g.blit(ICONS, after, y, 8, 0, 8, 8, 256, 256);
            }
            // the row's icons, right to left: remove, make/remove guide, hand over
            for (RowIcon icon : rowIcons(v, m)) {
                boolean over = mouseX >= icon.x && mouseX < icon.x + 8 && mouseY >= y && mouseY < y + 8;
                g.blit(ICONS, icon.x, y, icon.u, 16 + (over ? 0 : 8), 8, 8, 256, 256);
                if (over) {
                    hovered = icon.label;
                }
            }
            y += ROW - 2;
        }
        // LOTR's three switches, as text under the icons
        int ty = top + 140;
        g.drawCenteredString(font, v.preventPvp() ? tr("lotr.gui.fellowships.pvp.prevent", "PvP: Prevented")
                : tr("lotr.gui.fellowships.pvp.allow", "PvP: Allowed"), cx, ty - 10, 0xC0C0C0);
        g.drawCenteredString(font, v.preventHiredFf() ? tr("lotr.gui.fellowships.hiredFF.prevent",
                "Hired unit friendly fire: Prevented") : tr("lotr.gui.fellowships.hiredFF.allow",
                "Hired unit friendly fire: Allowed"), cx, ty, 0xC0C0C0);
        g.drawCenteredString(font, v.showMap() ? tr("lotr.gui.fellowships.mapShow.on", "Map locations: Shown")
                : tr("lotr.gui.fellowships.mapShow.off", "Map locations: Not shown"), cx, ty + 10, 0xC0C0C0);
        if (hovered != null) {
            g.renderTooltip(font, hovered, mouseX, mouseY);
        }
    }

    private record RowIcon(int x, int u, Component label, Fellowships.Kind kind) {}

    private List<RowIcon> rowIcons(FellowshipNet.View v, FellowshipNet.Member m) {
        List<RowIcon> out = new ArrayList<>();
        UUID me = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
        if (m.role() == FellowshipNet.LEADER || m.id().equals(me) || v.myRole() == FellowshipNet.MEMBER) {
            return out;
        }
        boolean leader = v.myRole() == FellowshipNet.LEADER;
        int x = left + W - 28;
        if (leader || m.role() == FellowshipNet.MEMBER) {
            out.add(new RowIcon(x, 8, tr("lotr.gui.fellowships.remove", "Remove Player"), Fellowships.Kind.REMOVE));
            x -= 10;
        }
        if (leader) {
            boolean guide = m.role() == FellowshipNet.GUIDE;
            out.add(new RowIcon(x, guide ? 32 : 24, guide ? tr("lotr.gui.fellowships.deop", "Remove Guide")
                    : tr("lotr.gui.fellowships.op", "Make Guide"), guide ? Fellowships.Kind.UNGUIDE
                    : Fellowships.Kind.GUIDE));
            x -= 10;
            out.add(new RowIcon(x, 0, tr("lotr.gui.fellowships.transfer", "Transfer Fellowship"),
                    Fellowships.Kind.TRANSFER));
        }
        return out;
    }

    private void renderInvites(GuiGraphics g, int cx, int mouseX, int mouseY) {
        g.drawCenteredString(font, tr("lotr.gui.fellowships.invites", "Fellowship Invitations"), cx, top + 6,
                0xFFFFFF);
        if (data.invites().isEmpty()) {
            g.drawCenteredString(font, tr("lotr.gui.fellowships.invitesNone", "You don't have any invitations"),
                    cx, top + 40, 0xA0A0A0);
            return;
        }
        int y = top + 24;
        for (int i = scroll; i < data.invites().size() && i < scroll + LIST_ROWS; i++) {
            FellowshipNet.Invite inv = data.invites().get(i);
            renderEntry(g, inv.icon(), Component.literal(inv.name() + " (" + inv.leader() + ", " + inv.size() + ")"),
                    left + 14, y, false);
            int ax = left + W - 38;
            int rx = left + W - 26;
            boolean overA = mouseX >= ax && mouseX < ax + 8 && mouseY >= y && mouseY < y + 8;
            boolean overR = mouseX >= rx && mouseX < rx + 8 && mouseY >= y && mouseY < y + 8;
            g.blit(ICONS, ax, y, 16, 16 + (overA ? 0 : 8), 8, 8, 256, 256);
            g.blit(ICONS, rx, y, 8, 16 + (overR ? 0 : 8), 8, 8, 256, 256);
            y += ROW;
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (page == Page.LIST) {
            List<FellowshipNet.View> rows = listed();
            int y = top + 10;
            boolean leaderHeader = false;
            boolean otherHeader = false;
            int shown = 0;
            for (int i = scroll; i < rows.size() && shown < LIST_ROWS; i++, shown++) {
                FellowshipNet.View v = rows.get(i);
                boolean leads = v.myRole() == FellowshipNet.LEADER;
                if (leads && !leaderHeader) {
                    leaderHeader = true;
                    y += 12;
                } else if (!leads && !otherHeader) {
                    otherHeader = true;
                    y += 12;
                }
                if (mx >= left + 10 && mx < left + W - 10 && my >= y && my < y + ROW) {
                    viewing = v.id();
                    go(Page.FELLOWSHIP);
                    return true;
                }
                y += ROW;
            }
        } else if (page == Page.FELLOWSHIP) {
            Optional<FellowshipNet.View> found = view();
            if (found.isPresent()) {
                FellowshipNet.View v = found.get();
                int y = top + 32;
                for (int i = scroll; i < v.members().size() && i < scroll + LIST_ROWS; i++) {
                    FellowshipNet.Member m = v.members().get(i);
                    for (RowIcon icon : rowIcons(v, m)) {
                        if (mx >= icon.x && mx < icon.x + 8 && my >= y && my < y + 8) {
                            confirm(icon.kind, m.id());
                            return true;
                        }
                    }
                    y += ROW - 2;
                }
            }
        } else if (page == Page.INVITES) {
            int y = top + 24;
            for (int i = scroll; i < data.invites().size() && i < scroll + LIST_ROWS; i++) {
                FellowshipNet.Invite inv = data.invites().get(i);
                int ax = left + W - 38;
                int rx = left + W - 26;
                if (my >= y && my < y + 8 && (mx >= ax && mx < ax + 8 || mx >= rx && mx < rx + 8)) {
                    boolean accept = mx < ax + 8;
                    PacketDistributor.sendToServer(new FellowshipNet.Act((accept ? Fellowships.Kind.ACCEPT
                            : Fellowships.Kind.DECLINE).ordinal(), inv.id().toString(), ""));
                    if (accept) {
                        viewing = inv.id();
                    }
                    return true;
                }
                y += ROW;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int size = switch (page) {
            case LIST -> listed().size();
            case FELLOWSHIP -> view().map(v -> v.members().size()).orElse(0);
            case INVITES -> data.invites().size();
            default -> 0;
        };
        int max = Math.max(0, size - LIST_ROWS);
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(dy)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (text != null && text.isFocused() && key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER) {
            String v = text.getValue().strip();
            if (!v.isEmpty()) {
                send(page == Page.CREATE ? Fellowships.Kind.CREATE : page == Page.INVITE ? Fellowships.Kind.INVITE
                        : Fellowships.Kind.RENAME, v);
            }
            return true;
        }
        if ((text == null || !text.isFocused()) && LotrClient.MENU_KEY.matches(key, scan)) {
            minecraft.setScreen(new LotrMenuScreen());
            return true;
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && page != Page.LIST) {
            go(page == Page.FELLOWSHIP || page == Page.CREATE || page == Page.INVITES || view().isEmpty()
                    ? Page.LIST : Page.FELLOWSHIP);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** One of LOTR's 16 x 16 fellowship option icons (row v = 48, hovered v = 64), its tooltip the option. */
    private static final class FsIcon extends AbstractButton {
        private final int u;
        private final Runnable press;

        FsIcon(int u, Component label, Runnable press) {
            super(0, 0, 16, 16, label);
            this.u = u;
            this.press = press;
            setTooltip(Tooltip.create(label));
        }

        @Override
        public void onPress() {
            press.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            g.blit(ICONS, getX(), getY(), u, 48 + (isHoveredOrFocused() ? 16 : 0), 16, 16, 256, 256);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }
}
