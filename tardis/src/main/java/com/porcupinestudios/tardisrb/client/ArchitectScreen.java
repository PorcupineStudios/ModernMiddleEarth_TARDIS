package com.porcupinestudios.tardisrb.client;

import com.porcupinestudios.tardisrb.net.ArchitectNet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The TARDIS Architect (docs/plans/tardis-architect.md; Kayla 2026-12-09: "a Tardis-Architect UI that allows you to
 * rearrange rooms using a grid-based system"): the interior from above as a blueprint, one square per grid cell (8
 * blocks). Drag rooms to move them (R turns the one picked up or picked), switch to Corridors to paint corridor tiles
 * (left) or rub them out (right); a room gets a doorway wherever a corridor or a hallway meets it. Nothing changes
 * until Apply, which the server checks again. Rooms are bought from the list on the right and placed on their own.
 * Drag empty blueprint (or WASD / arrows) to pan, scroll to zoom.
 */
public final class ArchitectScreen extends Screen {
    private static final int PANEL = 176;
    private static final int PAPER = 0xFF12304F;
    private static final int LINE = 0x223A78B5;
    private static final int LINE_MAJOR = 0x445C9BD6;
    private static final int INK = 0xFFE3F0FF;
    private static final int CONSOLE = 0xFF8A6A2E;
    private static final int BRASS = 0xFFD8B25A;
    private static final int CORRIDOR = 0xFF4E7FAE;
    /** A doorway in a room's wall: where corridors may come in (Kayla 2026-12-10). */
    private static final int DOOR = 0xFFF2B33D;
    private static final int ROOM = 0xFFB56A3E;
    private static final int SHELL = 0xFF6E8EA8;
    private static final int OLD = 0xFF55606B;
    private static final int BAD = 0xFFE5484D;
    private static final int LOOSE = 0xFFF2A33A;
    private static final int PICKED = 0xFFFFF1A8;

    private ArchitectNet.View view;
    /** Each room's spot as the player is arranging it: placed (0/1), x, z, turns. */
    private final List<int[]> spots = new ArrayList<>();
    private final Set<Long> tiles = new LinkedHashSet<>();
    private boolean corridors;
    private int picked = -1;
    private boolean draggingRoom;
    private int grabX;
    private int grabZ;
    private boolean panning;
    private int painting;
    private double camX = 0.5;
    private double camZ = 0.5;
    private double zoom = 14;
    private int buyScroll;
    private final Set<Integer> bad = new HashSet<>();
    private final Set<Integer> loose = new HashSet<>();

    private ArchitectScreen(ArchitectNet.View view) {
        super(Component.translatableWithFallback("tardis_rb.architect.title", "TARDIS Architect"));
        take(view);
    }

    public static void show(ArchitectNet.View view) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ArchitectScreen open) {
            open.take(view);
            open.rebuildWidgets();
        } else {
            mc.setScreen(new ArchitectScreen(view));
        }
    }

    private void take(ArchitectNet.View v) {
        view = v;
        spots.clear();
        for (ArchitectNet.RoomView r : v.rooms()) {
            spots.add(new int[] {r.placed() ? 1 : 0, r.x(), r.z(), r.turns()});
        }
        tiles.clear();
        for (int i = 0; i + 1 < v.tiles().size(); i += 2) {
            tiles.add(key(v.tiles().get(i), v.tiles().get(i + 1)));
        }
        if (picked >= spots.size()) {
            picked = -1;
        }
        check();
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ widgets

    private int panelX() {
        return width - PANEL;
    }

    @Override
    protected void init() {
        int x = panelX() + 8;
        int w = PANEL - 16;
        addRenderableWidget(Button.builder(Component.translatableWithFallback("tardis_rb.architect.rooms", "Rooms"),
                b -> {
                    corridors = false;
                    rebuildWidgets();
                }).bounds(x, 40, w / 2 - 2, 18).build()).active = corridors;
        addRenderableWidget(Button.builder(Component.translatableWithFallback("tardis_rb.architect.corridors",
                "Corridors"), b -> {
                    corridors = true;
                    rebuildWidgets();
                }).bounds(x + w / 2 + 2, 40, w / 2 - 2, 18).build()).active = !corridors;
        addRenderableWidget(Button.builder(Component.translatableWithFallback("tardis_rb.architect.turn", "Turn (R)"),
                b -> turn()).bounds(x, 62, w / 2 - 2, 18).build()).active = picked >= 0;
        addRenderableWidget(Button.builder(Component.translatableWithFallback("tardis_rb.architect.reset", "Reset"),
                b -> take(view)).bounds(x + w / 2 + 2, 62, w / 2 - 2, 18).build());
        Button apply = addRenderableWidget(Button.builder(view.free()
                ? Component.translatableWithFallback("tardis_rb.architect.apply_free", "Apply (free)")
                : Component.translatableWithFallback("tardis_rb.architect.apply", "Apply (%s %s)", cost(),
                        view.energy()), b -> apply())
                .bounds(x, 84, w, 20).build());
        // creative players pay nothing (Overrides), so their charge never holds a change back
        apply.active = changed() && bad.isEmpty() && loose.isEmpty() && (view.free() || cost() <= view.charge());
        int y = buyTop();
        int shown = 0;
        for (int i = buyScroll; i < view.buy().size() && y + 34 <= height - 40; i++, shown++) {
            ArchitectNet.BuyView b = view.buy().get(i);
            Button buy = addRenderableWidget(Button.builder(Component.translatableWithFallback(
                    "tardis_rb.architect.buy", "Buy"), btn -> PacketDistributor.sendToServer(new ArchitectNet.Buy(
                    b.id()))).bounds(panelX() + PANEL - 44, y + 4, 36, 16).build());
            buy.active = b.blocked().isEmpty() && !changed();
            y += 36;
        }
    }

    private int buyTop() {
        return 134;
    }

    private void turn() {
        if (picked >= 0) {
            int[] s = spots.get(picked);
            ArchitectNet.RoomView r = view.rooms().get(picked);
            if (s[0] == 0) {
                s[0] = 1;
                s[1] = r.oldX0();
                s[2] = r.oldZ0();
            }
            s[3] = (s[3] + 1) & 3;
            changedArrangement();
        }
    }

    private void apply() {
        List<ArchitectNet.RoomSpot> rooms = new ArrayList<>();
        for (int[] s : spots) {
            rooms.add(new ArchitectNet.RoomSpot(s[0] == 1, s[1], s[2], s[3]));
        }
        List<Integer> t = new ArrayList<>();
        for (long k : tiles) {
            t.add((int) (k >> 32));
            t.add((int) k);
        }
        PacketDistributor.sendToServer(new ArchitectNet.Apply(rooms, t));
    }

    private void changedArrangement() {
        check();
        rebuildWidgets();
    }

    // ------------------------------------------------------------------ the arrangement

    private int[] size(int i) {
        ArchitectNet.RoomView r = view.rooms().get(i);
        int[] s = spots.get(i);
        if (s[0] == 0) {
            return new int[] {r.oldX1() - r.oldX0() + 1, r.oldZ1() - r.oldZ0() + 1};
        }
        return (s[3] & 1) == 1 ? new int[] {r.d(), r.w()} : new int[] {r.w(), r.d()};
    }

    private int[] at(int i) {
        ArchitectNet.RoomView r = view.rooms().get(i);
        int[] s = spots.get(i);
        return s[0] == 0 ? new int[] {r.oldX0(), r.oldZ0()} : new int[] {s[1], s[2]};
    }

    private boolean shown(int i) {
        ArchitectNet.RoomView r = view.rooms().get(i);
        return spots.get(i)[0] == 1 || r.oldX1() >= r.oldX0();
    }

    private Set<Long> reserved() {
        Set<Long> out = new HashSet<>();
        for (int i = 0; i + 1 < view.reserved().size(); i += 2) {
            out.add(key(view.reserved().get(i), view.reserved().get(i + 1)));
        }
        return out;
    }

    private Map<Long, Integer> owners() {
        Map<Long, Integer> out = new HashMap<>();
        for (int i = 0; i < spots.size(); i++) {
            if (!shown(i)) {
                continue;
            }
            int[] a = at(i);
            int[] s = size(i);
            for (int x = 0; x < s[0]; x++) {
                for (int z = 0; z < s[1]; z++) {
                    out.putIfAbsent(key(a[0] + x, a[1] + z), i);
                }
            }
        }
        return out;
    }

    /** The same checks the server makes: rooms overlapping or off the plot (bad), rooms not joined (loose). */
    private void check() {
        bad.clear();
        loose.clear();
        Set<Long> reserved = reserved();
        Map<Long, Integer> owner = new HashMap<>();
        for (int i = 0; i < spots.size(); i++) {
            if (!shown(i)) {
                continue;
            }
            int[] a = at(i);
            int[] s = size(i);
            for (int x = 0; x < s[0]; x++) {
                for (int z = 0; z < s[1]; z++) {
                    long k = key(a[0] + x, a[1] + z);
                    boolean off = Math.abs(a[0] + x) > view.reach() || Math.abs(a[1] + z) > view.reach();
                    if (spots.get(i)[0] == 1 && (reserved.contains(k) || off)) {
                        bad.add(i);
                    }
                    Integer other = owner.put(k, i);
                    if (other != null) {
                        bad.add(i);
                        bad.add(other);
                    }
                }
            }
        }
        // joined through doors only, as the server checks (interior/Architect.problems)
        Set<Long> reached = new HashSet<>();
        Set<Integer> joined = new HashSet<>();
        ArrayDeque<Long> todo = new ArrayDeque<>();
        for (int i = 0; i + 2 < view.ports().size(); i += 3) {
            long c = key(view.ports().get(i), view.ports().get(i + 1));
            int back = (portDir(view.ports().get(i + 2)) + 2) % 4;      // the wall facing the console room
            if (tiles.contains(c)) {
                todo.add(c);
            } else if (owner.containsKey(c) && door(owner.get(c), back)) {
                join(owner.get(c), owner, joined, todo);
            }
        }
        while (!todo.isEmpty()) {
            long c = todo.poll();
            if (!reached.add(c)) {
                continue;
            }
            int cx = (int) (c >> 32);
            int cz = (int) c;
            for (int dir = 0; dir < 4; dir++) {
                long n = key(cx + DX[dir], cz + DZ[dir]);
                if (tiles.contains(n)) {
                    todo.add(n);
                } else if (owner.containsKey(n) && door(owner.get(n), (dir + 2) % 4)) {
                    join(owner.get(n), owner, joined, todo);
                }
            }
        }
        for (int i = 0; i < spots.size(); i++) {
            if (spots.get(i)[0] == 1 && !joined.contains(i)) {
                loose.add(i);
            }
        }
    }

    private boolean changed() {
        for (int i = 0; i < spots.size(); i++) {
            ArchitectNet.RoomView r = view.rooms().get(i);
            int[] s = spots.get(i);
            if ((s[0] == 1) != r.placed() || s[0] == 1 && (s[1] != r.x() || s[2] != r.z() || s[3] != r.turns())) {
                return true;
            }
        }
        Set<Long> before = new HashSet<>();
        for (int i = 0; i + 1 < view.tiles().size(); i += 2) {
            before.add(key(view.tiles().get(i), view.tiles().get(i + 1)));
        }
        return !before.equals(tiles);
    }

    private long cost() {
        long c = 0;
        for (int i = 0; i < spots.size(); i++) {
            ArchitectNet.RoomView r = view.rooms().get(i);
            int[] s = spots.get(i);
            boolean moved = s[0] == 1 && (!r.placed() || s[1] != r.x() || s[2] != r.z() || s[3] != r.turns());
            if (moved) {
                c += (long) view.moveCharge() * r.w() * r.d();
            }
        }
        Set<Long> before = new HashSet<>();
        for (int i = 0; i + 1 < view.tiles().size(); i += 2) {
            before.add(key(view.tiles().get(i), view.tiles().get(i + 1)));
        }
        for (long k : tiles) {
            if (!before.contains(k)) {
                c += view.corridorCharge();
            }
        }
        return c;
    }

    // ------------------------------------------------------------------ the blueprint

    private int canvasR() {
        return panelX() - 4;
    }

    private int canvasB() {
        return height - 6;
    }

    private double cellX(double mx) {
        return camX + (mx - (6 + canvasR()) / 2.0) / zoom;
    }

    private double cellZ(double my) {
        return camZ + (my - (24 + canvasB()) / 2.0) / zoom;
    }

    private int sx(double cx) {
        return (int) Math.round((6 + canvasR()) / 2.0 + (cx - camX) * zoom);
    }

    private int sz(double cz) {
        return (int) Math.round((24 + canvasB()) / 2.0 + (cz - camZ) * zoom);
    }

    private boolean onCanvas(double mx, double my) {
        return mx >= 6 && mx < canvasR() && my >= 24 && my < canvasB();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderTransparentBackground(g);
        g.fill(4, 22, canvasR() + 2, canvasB() + 2, 0xFF0A1C30);
        g.fill(6, 24, canvasR(), canvasB(), PAPER);
        g.enableScissor(6, 24, canvasR(), canvasB());
        drawGrid(g);
        Set<Long> reserved = reserved();
        for (long k : reserved) {
            cell(g, (int) (k >> 32), (int) k, CONSOLE, 0);
        }
        int[] c = bounds(reserved);
        if (c != null) {
            centred(g, Component.translatableWithFallback("tardis_rb.architect.console", "Console room").getString(),
                    (sx(c[0]) + sx(c[2] + 1)) / 2, (sz(c[1]) + sz(c[3] + 1)) / 2 - 4, BRASS);
        }
        for (long k : tiles) {
            drawTile(g, (int) (k >> 32), (int) k);
        }
        for (int i = 0; i + 2 < view.ports().size(); i += 3) {
            int px = view.ports().get(i);
            int pz = view.ports().get(i + 1);
            outline(g, sx(px), sz(pz), sx(px + 1), sz(pz + 1), BRASS);
        }
        for (int i = 0; i < spots.size(); i++) {
            if (shown(i)) {
                drawRoom(g, i, mouseX, mouseY);
            }
        }
        if (corridors && onCanvas(mouseX, mouseY)) {
            int hx = Mth.floor(cellX(mouseX));
            int hz = Mth.floor(cellZ(mouseY));
            outline(g, sx(hx), sz(hz), sx(hx + 1), sz(hz + 1), PICKED);
        }
        g.disableScissor();
        drawPanel(g, mouseX, mouseY);
        super.render(g, mouseX, mouseY, partial);
        tooltip(g, mouseX, mouseY);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // drawn in render, under the blueprint
    }

    private void drawGrid(GuiGraphics g) {
        int x0 = Mth.floor(cellX(6)) - 1;
        int x1 = Mth.ceil(cellX(canvasR())) + 1;
        int z0 = Mth.floor(cellZ(24)) - 1;
        int z1 = Mth.ceil(cellZ(canvasB())) + 1;
        for (int x = x0; x <= x1; x++) {
            g.fill(sx(x), 24, sx(x) + 1, canvasB(), x % 4 == 0 ? LINE_MAJOR : LINE);
        }
        for (int z = z0; z <= z1; z++) {
            g.fill(6, sz(z), canvasR(), sz(z) + 1, z % 4 == 0 ? LINE_MAJOR : LINE);
        }
        int r = view.reach();
        outline(g, sx(-r), sz(-r), sx(r + 1), sz(r + 1), 0x88E3F0FF);
    }

    /** Directions as indexes: 0 north, 1 east, 2 south, 3 west. */
    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DZ = {-1, 0, 1, 0};

    private static int dir(int[] d) {
        return d[1] == -1 ? 0 : d[0] == 1 ? 1 : d[1] == 1 ? 2 : 3;
    }

    /** A port's facing (2D data value: 0 south, 1 west, 2 north, 3 east) as a direction index. */
    private static int portDir(int facing) {
        return switch (facing) {
            case 0 -> 2;
            case 1 -> 3;
            case 2 -> 0;
            default -> 1;
        };
    }

    /** Whether room {@code i}, as placed now, has a door in its wall facing {@code dir} (rooms off the grid: any). */
    private boolean door(int i, int dir) {
        if (spots.get(i)[0] != 1) {
            return true;
        }
        int local = Math.floorMod(dir - spots.get(i)[3], 4);
        return (view.rooms().get(i).doors() & (1 << local)) != 0;
    }

    /** A room reached: the tiles beyond its doors are reached too. */
    private void join(int room, Map<Long, Integer> owner, Set<Integer> joined, ArrayDeque<Long> todo) {
        if (!joined.add(room)) {
            return;
        }
        owner.forEach((k, v) -> {
            if (v == room) {
                int cx = (int) (k >> 32);
                int cz = (int) (long) k;
                for (int dir = 0; dir < 4; dir++) {
                    long n = key(cx + DX[dir], cz + DZ[dir]);
                    if (tiles.contains(n) && door(room, dir)) {
                        todo.add(n);
                    }
                }
            }
        });
    }

    private void cell(GuiGraphics g, int x, int z, int colour, int inset) {
        g.fill(sx(x) + inset, sz(z) + inset, sx(x + 1) - inset, sz(z + 1) - inset, colour);
    }

    private void drawTile(GuiGraphics g, int x, int z) {
        double l0 = 2 / 8.0;
        double l1 = 6 / 8.0;
        g.fill(sx(x + l0), sz(z + l0), sx(x + l1), sz(z + l1), CORRIDOR);
        Map<Long, Integer> owner = owners();
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            long n = key(x + d[0], z + d[1]);
            boolean door = owner.containsKey(n) && door(owner.get(n), (dir(d) + 2) % 4);
            if (!tiles.contains(n) && !door && !port(x, z, d)) {
                continue;
            }
            if (d[0] == 1) {
                g.fill(sx(x + l1), sz(z + l0), sx(x + 1), sz(z + l1), CORRIDOR);
            } else if (d[0] == -1) {
                g.fill(sx(x), sz(z + l0), sx(x + l0), sz(z + l1), CORRIDOR);
            } else if (d[1] == 1) {
                g.fill(sx(x + l0), sz(z + l1), sx(x + l1), sz(z + 1), CORRIDOR);
            } else {
                g.fill(sx(x + l0), sz(z), sx(x + l1), sz(z + l0), CORRIDOR);
            }
        }
        g.fill(sx(x + 3.5 / 8), sz(z + 3.5 / 8), sx(x + 4.5 / 8), sz(z + 4.5 / 8), 0xFF9CC3E8);   // the duct
    }

    /** Whether a tile at x, z is a port's cell and d points back to the console room. */
    private boolean port(int x, int z, int[] d) {
        for (int i = 0; i + 2 < view.ports().size(); i += 3) {
            if (view.ports().get(i) == x && view.ports().get(i + 1) == z) {
                int facing = view.ports().get(i + 2);   // 2D data value: 0 south, 1 west, 2 north, 3 east
                int[] back = switch (facing) {
                    case 0 -> new int[] {0, -1};
                    case 1 -> new int[] {1, 0};
                    case 2 -> new int[] {0, 1};
                    default -> new int[] {-1, 0};
                };
                return back[0] == d[0] && back[1] == d[1];
            }
        }
        return false;
    }

    private void drawRoom(GuiGraphics g, int i, int mouseX, int mouseY) {
        ArchitectNet.RoomView r = view.rooms().get(i);
        int[] a = at(i);
        int[] s = size(i);
        int x0 = sx(a[0]) + 1;
        int z0 = sz(a[1]) + 1;
        int x1 = sx(a[0] + s[0]);
        int z1 = sz(a[1] + s[1]);
        int fill = spots.get(i)[0] == 0 ? OLD : r.shell() ? SHELL : ROOM;
        g.fill(x0, z0, x1, z1, (fill & 0x00FFFFFF) | 0xCC000000);
        int edge = bad.contains(i) ? BAD : loose.contains(i) ? LOOSE : i == picked ? PICKED : INK;
        outline(g, x0, z0, x1, z1, edge);
        if (spots.get(i)[0] == 1) {                  // a doorway on every wall a corridor may come through
            for (int dir = 0; dir < 4; dir++) {
                if (!door(i, dir)) {
                    continue;
                }
                int cells = dir % 2 == 0 ? s[0] : s[1];
                for (int k = 0; k < cells; k++) {
                    if (dir % 2 == 0) {
                        int zz = dir == 0 ? z0 - 1 : z1 - 2;
                        g.fill(sx(a[0] + k + 2 / 8.0), zz, sx(a[0] + k + 6 / 8.0), zz + 3, DOOR);
                    } else {
                        int xx = dir == 3 ? x0 - 1 : x1 - 2;
                        g.fill(xx, sz(a[1] + k + 2 / 8.0), xx + 3, sz(a[1] + k + 6 / 8.0), DOOR);
                    }
                }
            }
        }
        String name = r.name();
        if (font.width(name) < x1 - x0 - 4 && z1 - z0 > 10) {
            centred(g, name, (x0 + x1) / 2, (z0 + z1) / 2 - 4, INK);
        }
    }

    private void outline(GuiGraphics g, int x0, int z0, int x1, int z1, int colour) {
        g.fill(x0, z0, x1, z0 + 1, colour);
        g.fill(x0, z1 - 1, x1, z1, colour);
        g.fill(x0, z0, x0 + 1, z1, colour);
        g.fill(x1 - 1, z0, x1, z1, colour);
    }

    private void centred(GuiGraphics g, String text, int x, int y, int colour) {
        g.drawString(font, text, x - font.width(text) / 2, y, colour, false);
    }

    private static int[] bounds(Set<Long> cells) {
        if (cells.isEmpty()) {
            return null;
        }
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (long k : cells) {
            b[0] = Math.min(b[0], (int) (k >> 32));
            b[1] = Math.min(b[1], (int) k);
            b[2] = Math.max(b[2], (int) (k >> 32));
            b[3] = Math.max(b[3], (int) k);
        }
        return b;
    }

    private void drawPanel(GuiGraphics g, int mouseX, int mouseY) {
        int x = panelX();
        g.fill(x, 0, width, height, 0xF0101820);
        g.fill(x, 0, x + 1, height, 0xFF3A5A7A);
        g.drawString(font, title, 6, 8, INK, false);
        g.drawString(font, view.name(), x + 8, 8, BRASS, false);
        g.drawString(font, Component.translatableWithFallback("tardis_rb.architect.charge", "%s: %s",
                view.energy(), view.charge()), x + 8, 22, INK, false);
        g.drawString(font, Component.translatableWithFallback("tardis_rb.architect.buy_title", "Buy a room"),
                x + 8, buyTop() - 12, BRASS, false);
        int y = buyTop();
        for (int i = buyScroll; i < view.buy().size() && y + 34 <= height - 40; i++) {
            ArchitectNet.BuyView b = view.buy().get(i);
            g.fill(x + 6, y, width - 6, y + 32, 0x40FFFFFF);
            g.drawString(font, b.name(), x + 10, y + 3, b.blocked().isEmpty() ? INK : 0xFF8090A0, false);
            g.drawString(font, b.w() + " x " + b.d() + " cells", x + 10, y + 13, 0xFF9CC3E8, false);
            g.drawString(font, font.plainSubstrByWidth(view.free() ? "Free (creative)" : b.cost(), PANEL - 20), x + 10,
                    y + 22, 0xFFB0B8C0, false);
            y += 36;
        }
        List<String> lines = new ArrayList<>();
        if (!bad.isEmpty()) {
            lines.add("Red: overlapping or off the plot");
        }
        if (!loose.isEmpty()) {
            lines.add("Orange: not joined by a corridor");
        }
        if (!view.message().isEmpty()) {
            lines.add(view.message());
        }
        int ly = height - 12 - 10 * Math.min(lines.size(), 3);
        for (String l : lines.subList(Math.max(0, lines.size() - 3), lines.size())) {
            g.drawString(font, font.plainSubstrByWidth(l, PANEL - 14), x + 8, ly, l.startsWith("Red") ? BAD
                    : l.startsWith("Orange") ? LOOSE : INK, false);
            ly += 10;
        }
        g.drawString(font, corridors ? "Left: lay  Right: take up" : "Drag rooms, R turns", 8, height - 16,
                0xFF9CC3E8, false);
    }

    private void tooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (!onCanvas(mouseX, mouseY) || draggingRoom) {
            int y = buyTop();
            if (mouseX >= panelX()) {
                for (int i = buyScroll; i < view.buy().size() && y + 34 <= height - 40; i++) {
                    ArchitectNet.BuyView b = view.buy().get(i);
                    if (mouseY >= y && mouseY < y + 32 && !b.blocked().isEmpty()) {
                        g.renderTooltip(font, Component.literal(b.blocked()), mouseX, mouseY);
                    }
                    y += 36;
                }
            }
            return;
        }
        int i = roomAt(cellX(mouseX), cellZ(mouseY));
        if (i >= 0) {
            ArchitectNet.RoomView r = view.rooms().get(i);
            List<Component> lines = new ArrayList<>(List.of(Component.literal(r.name()),
                    Component.literal(r.w() + " x " + r.d() + " cells (" + (r.w() * 8 + 1) + " x " + (r.d() * 8 + 1)
                            + " blocks)")));
            if (spots.get(i)[0] == 0) {
                lines.add(Component.translatableWithFallback("tardis_rb.architect.old",
                        "Built before the grid: drag it to put it on the grid"));
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    private int roomAt(double cx, double cz) {
        for (int i = spots.size() - 1; i >= 0; i--) {
            if (!shown(i)) {
                continue;
            }
            int[] a = at(i);
            int[] s = size(i);
            if (cx >= a[0] && cx < a[0] + s[0] && cz >= a[1] && cz < a[1] + s[1]) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ scripted use (ArchitectPreview)

    /** The arrangement on the screen now, for a scripted preview. */
    public ArchitectNet.View view() {
        return view;
    }

    public void scriptMove(int room, int x, int z, int turns) {
        spots.set(room, new int[] {1, x, z, turns});
        picked = room;
        changedArrangement();
    }

    public void scriptTile(int x, int z) {
        tiles.add(key(x, z));
        changedArrangement();
    }

    public void scriptCorridors(boolean on) {
        corridors = on;
        rebuildWidgets();
    }

    public void scriptCentre(double x, double z, double zoom) {
        camX = x;
        camZ = z;
        this.zoom = zoom;
    }

    public void scriptApply() {
        apply();
    }

    public boolean taken(int x, int z) {
        long k = key(x, z);
        return reserved().contains(k) || owners().containsKey(k) || tiles.contains(k);
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (!onCanvas(mx, my)) {
            return false;
        }
        int cx = Mth.floor(cellX(mx));
        int cz = Mth.floor(cellZ(my));
        if (corridors && (button == 0 || button == 1)) {
            painting = button == 0 ? 1 : -1;
            paint(cx, cz);
            return true;
        }
        if (button == 0) {
            int i = roomAt(cellX(mx), cellZ(my));
            if (i >= 0) {
                picked = i;
                int[] a = at(i);
                grabX = cx - a[0];
                grabZ = cz - a[1];
                draggingRoom = true;
                rebuildWidgets();
                return true;
            }
            picked = -1;
            panning = true;
            rebuildWidgets();
            return true;
        }
        panning = true;
        return true;
    }

    private void paint(int cx, int cz) {
        long k = key(cx, cz);
        boolean changed = painting > 0 ? !reserved().contains(k) && !owners().containsKey(k) && tiles.add(k)
                : tiles.remove(k);
        if (changed) {
            changedArrangement();
        }
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (painting != 0) {
            paint(Mth.floor(cellX(mx)), Mth.floor(cellZ(my)));
            return true;
        }
        if (draggingRoom && picked >= 0) {
            int nx = Mth.floor(cellX(mx)) - grabX;
            int nz = Mth.floor(cellZ(my)) - grabZ;
            int[] s = spots.get(picked);
            int[] a = at(picked);
            if (s[0] == 0 || nx != a[0] || nz != a[1]) {
                s[0] = 1;
                s[1] = nx;
                s[2] = nz;
                changedArrangement();
            }
            return true;
        }
        if (panning) {
            camX -= dx / zoom;
            camZ -= dy / zoom;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        painting = 0;
        draggingRoom = false;
        panning = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= panelX()) {
            buyScroll = Mth.clamp(buyScroll - (int) Math.signum(sy), 0, Math.max(0, view.buy().size() - 1));
            rebuildWidgets();
            return true;
        }
        double bx = cellX(mx);
        double bz = cellZ(my);
        zoom = Mth.clamp(zoom * (sy > 0 ? 1.2 : 1 / 1.2), 3, 48);
        camX += bx - cellX(mx);
        camZ += bz - cellZ(my);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        double step = 24 / zoom;
        switch (key) {
            case GLFW.GLFW_KEY_R -> turn();
            case GLFW.GLFW_KEY_C -> {
                corridors = !corridors;
                rebuildWidgets();
            }
            case GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_UP -> camZ -= step;
            case GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_DOWN -> camZ += step;
            case GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_LEFT -> camX -= step;
            case GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_RIGHT -> camX += step;
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }
}
