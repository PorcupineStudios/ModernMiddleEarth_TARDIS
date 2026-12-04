package com.porcupinestudios.ringrealms.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.ringrealms.net.ColonyView;
import com.porcupinestudios.ringrealms.net.RRNet;
import com.porcupinestudios.ringrealms.rules.block.RuleBlocks;
import com.porcupinestudios.ringrealms.rules.block.RuleProgram;
import com.porcupinestudios.ringrealms.rules.block.RuleTreeEdit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The rule-block editor, Scratch style: programs as stacks of coloured blocks, value blocks nested inside them. Drag
 * a block from the palette onto a program (a command onto a line of a stack, a value onto a value slot), drag blocks
 * around inside the programs, drag a program's header onto another to reorder them, and drag anything back onto the
 * palette to throw it away. Clicking a block selects it to type its number, name or item in the field box; clicking
 * a selected operator again cycles it. Copy and Paste move programs as JSON through the clipboard. The editor works
 * on the JSON itself ({@link RuleTreeEdit}), so what it saves is exactly what export gives.
 */
public class RuleEditorScreen extends Screen {
    private static final int LINE = 13;
    private static final int C_CONTROL = 0xFFD09030;
    private static final int C_ACTION = 0xFF4C8CD0;
    private static final int C_VALUE = 0xFF50A060;
    private static final int C_READ = 0xFF3AA0A0;
    private static final int C_OP = 0xFF8A64C0;
    private static final int C_HEAD = 0xFF6A5A40;
    private static final int C_SLOT = 0xFF404040;
    private static final int C_LOCKED = 0xFF505050;

    private final Screen parent;
    private ColonyView view;
    private JsonArray programs;
    private Ref selected;
    private int scroll;
    private String message = "";
    private EditBox field;
    private final List<Chip> chips = new ArrayList<>();
    private final List<Chip> palette = new ArrayList<>();
    private int canvasX;
    private int canvasTop;
    private int canvasBottom;
    /** Lines a dragged command can be dropped on (before {@code list[index]}), and program headers. */
    private final List<Row> rows = new ArrayList<>();
    private final List<Row> heads = new ArrayList<>();
    /** The block pressed on, before the mouse moves far enough to drag it. */
    private Chip pressed;
    private double pressX;
    private double pressY;
    private Drag drag;

    /** A line of a stack: dropping a command here puts it before {@code list[index]}. */
    private record Row(int x, int y, JsonArray list, int index) {}

    /**
     * A block being dragged: what it is, where it came from (null parent: new from the palette) and its kind:
     * "command", "value" or "program".
     */
    private record Drag(JsonElement element, JsonElement parent, String key, int index, String kind, String label,
            int color) {
        boolean fresh() {
            return parent == null;
        }
    }

    /** Where a block lives: a field of an object, or an index of an array. */
    private record Ref(JsonElement parent, String key, int index, boolean statement) {
        JsonElement get() {
            if (parent instanceof JsonObject o) {
                return o.get(key);
            }
            JsonArray a = (JsonArray) parent;
            return index < a.size() ? a.get(index) : null;
        }

        void set(JsonElement v) {
            if (parent instanceof JsonObject o) {
                o.add(key, v);
            } else {
                JsonArray a = (JsonArray) parent;
                if (index < a.size()) {
                    a.set(index, v);
                } else {
                    a.add(v);
                }
            }
        }

        boolean same(Ref o) {
            return o != null && parent == o.parent && index == o.index && java.util.Objects.equals(key, o.key);
        }
    }

    /** A drawn block: its box, text, colour, and what it refers to (a palette entry has a template instead). */
    private record Chip(int x, int y, int w, String text, int color, Ref ref, String template, boolean locked) {}

    public RuleEditorScreen(ColonyView view, Screen parent) {
        super(Component.translatable("ringrealms.rules.title"));
        this.parent = parent;
        this.view = view;
        load(view.lists().rules());
    }

    public UUID colonyId() {
        return view.head().id();
    }

    public void update(ColonyView v) {
        this.view = v;
        message = v.head().problem().isEmpty() ? message : v.head().problem();
    }

    private void load(String json) {
        try {
            JsonElement e = JsonParser.parseString(json);
            programs = e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
            if (e.isJsonObject()) {
                programs.add(e);
            }
        } catch (RuntimeException ex) {
            programs = new JsonArray();
            message = "Not JSON: " + ex.getMessage();
        }
        selected = null;
    }

    private String json() {
        return new GsonBuilder().setPrettyPrinting().create().toJson(programs);
    }

    @Override
    protected void init() {
        canvasX = 118;
        canvasTop = 34;
        canvasBottom = height - 52;
        int y = height - 46;
        int x = 8;
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.rules.new"), b -> newProgram())
                .bounds(x, y, 70, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.rules.delete"), b -> delete())
                .bounds(x + 72, y, 70, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.rules.copy"), b -> {
            minecraft.keyboardHandler.setClipboard(json());
            message = "Copied " + programs.size() + " program(s) as JSON.";
        }).bounds(x + 144, y, 70, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.rules.paste"), b -> paste())
                .bounds(x + 216, y, 70, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.rules.save"), b -> save())
                .bounds(x + 288, y, 70, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> minecraft.setScreen(parent))
                .bounds(x + 360, y, 70, 18).build());
        field = new EditBox(font, x, y + 22, 240, 18, Component.literal("field"));
        field.setMaxLength(512);
        addRenderableWidget(field);
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.rules.set"), b -> setField())
                .bounds(x + 244, y + 22, 50, 18).build());
    }

    private void newProgram() {
        JsonObject p = new JsonObject();
        p.addProperty("name", "Program " + (programs.size() + 1));
        p.addProperty("enabled", true);
        p.addProperty("every_periods", 1);
        p.add("body", new JsonArray());
        programs.add(p);
        selected = new Ref(p, "body", 0, true);
    }

    private void paste() {
        String text = minecraft.keyboardHandler.getClipboard();
        var parsed = RuleProgram.fromJson(text);
        if (parsed.error().isPresent()) {
            message = "Paste failed: " + parsed.error().get().message();
            return;
        }
        load(RuleProgram.toJson(parsed.getOrThrow()));
        message = "Pasted " + programs.size() + " program(s). Save to keep them.";
    }

    private void save() {
        var parsed = RuleProgram.fromJson(json());
        if (parsed.error().isPresent()) {
            message = "Can't save: " + parsed.error().get().message();
            return;
        }
        PacketDistributor.sendToServer(new RRNet.ActionPayload(colonyId(), "rules", json()));
        message = "Saved.";
    }

    private void delete() {
        if (selected == null) {
            return;
        }
        JsonElement e = selected.get();
        if (e != null) {
            RuleTreeEdit.remove(selected.parent(), selected.key(), e);
        }
        selected = null;
    }

    /** The field a selected block lets you type: its number, name, item, job or the program's name. */
    private String fieldKey(JsonObject o) {
        if (o.has("body")) {
            return "name";
        }
        return switch (o.has("type") ? o.get("type").getAsString() : "") {
            case "num" -> "value";
            case "read", "get", "set_var", "caravan" -> "name";
            case "send_caravan" -> "orders";
            case "stock", "set_target" -> "item";
            case "set_quota" -> "job";
            default -> null;
        };
    }

    private void setField() {
        if (selected == null || !(selected.get() instanceof JsonObject o)) {
            return;
        }
        String key = fieldKey(o);
        if (key == null) {
            return;
        }
        String v = field.getValue().strip();
        if (key.equals("orders")) {
            String why = com.porcupinestudios.ringrealms.rules.block.CaravanOrders.parse(v, o);
            if (why != null) {
                message = why;
            }
            return;
        }
        if (key.equals("value")) {
            try {
                o.addProperty(key, Double.parseDouble(v));
            } catch (NumberFormatException e) {
                message = "Not a number: " + v;
            }
        } else {
            o.addProperty(key, v);
        }
    }

    private static JsonObject template(String type) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        switch (type) {
            case "num" -> o.addProperty("value", 0);
            case "read" -> o.addProperty("name", "population");
            case "stock" -> o.addProperty("item", "minecraft:bread");
            case "get" -> o.addProperty("name", "x");
            case "math" -> {
                o.addProperty("op", "+");
                o.add("a", template("num"));
                o.add("b", template("num"));
            }
            case "compare" -> {
                o.addProperty("op", "<");
                o.add("a", template("stock"));
                o.add("b", template("num"));
            }
            case "logic" -> {
                o.addProperty("op", "and");
                o.add("a", template("compare"));
                o.add("b", template("compare"));
            }
            case "not" -> o.add("a", template("compare"));
            case "if" -> {
                o.add("cond", template("compare"));
                o.add("then", new JsonArray());
                o.add("else", new JsonArray());
            }
            case "set_var" -> {
                o.addProperty("name", "x");
                o.add("value", template("num"));
            }
            case "set_quota" -> {
                o.addProperty("job", "ringrealms:farmer");
                o.add("value", template("num"));
            }
            case "set_target" -> {
                o.addProperty("item", "minecraft:bread");
                o.add("value", template("num"));
            }
            case "caravan" -> {
                o.addProperty("name", "Traders");
                o.addProperty("reading", "home");
            }
            case "send_caravan" -> {
                o.addProperty("name", "Traders");
                o.addProperty("to", "");
                o.add("sell", new JsonArray());
                o.add("buy", new JsonArray());
            }
            default -> { }
        }
        return o;
    }

    // ---- layout

    private int color(String type) {
        return switch (type) {
            case "if" -> C_CONTROL;
            case "set_var", "set_quota", "set_target", "send_caravan" -> C_ACTION;
            case "read", "stock", "get", "caravan" -> C_READ;
            case "math", "compare", "logic", "not" -> C_OP;
            default -> C_VALUE;
        };
    }

    private int x;
    private int y;

    private void chip(String text, int color, Ref ref) {
        int w = font.width(text) + 6;
        chips.add(new Chip(x, y, w, text, color, ref, null, false));
        x += w + 2;
    }

    private void layoutValue(Ref ref) {
        JsonElement e = ref.get();
        if (!(e instanceof JsonObject o) || !o.has("type")) {
            chip("?", C_SLOT, ref);
            return;
        }
        String t = o.get("type").getAsString();
        switch (t) {
            case "num" -> chip(fmt(o.get("value")), C_VALUE, ref);
            case "read" -> chip("read " + str(o, "name"), C_READ, ref);
            case "stock" -> chip("stock " + str(o, "item"), C_READ, ref);
            case "get" -> chip("var " + str(o, "name"), C_READ, ref);
            case "caravan" -> chip("caravan " + str(o, "name") + ": " + str(o, "reading"), C_READ, ref);
            case "not" -> {
                chip("not", C_OP, ref);
                layoutValue(new Ref(o, "a", 0, false));
            }
            case "math", "compare", "logic" -> {
                chip("(", C_OP, ref);
                layoutValue(new Ref(o, "a", 0, false));
                chip(str(o, "op"), C_OP, ref);
                layoutValue(new Ref(o, "b", 0, false));
                chip(")", C_OP, ref);
            }
            default -> chip(t, C_SLOT, ref);
        }
    }

    private void newLine(int indent) {
        x = canvasX + indent * 14;
        y += LINE;
    }

    private void layoutStack(JsonArray list, int indent) {
        for (int i = 0; i < list.size(); i++) {
            Ref ref = new Ref(list, null, i, true);
            JsonObject s = list.get(i).isJsonObject() ? list.get(i).getAsJsonObject() : new JsonObject();
            String t = s.has("type") ? s.get("type").getAsString() : "?";
            newLine(indent);
            rows.add(new Row(x, y, list, i));
            switch (t) {
                case "if" -> {
                    chip("if", C_CONTROL, ref);
                    layoutValue(new Ref(s, "cond", 0, false));
                    chip("then", C_CONTROL, ref);
                    layoutStack(arr(s, "then"), indent + 1);
                    newLine(indent);
                    chip("else", C_CONTROL, ref);
                    layoutStack(arr(s, "else"), indent + 1);
                    newLine(indent);
                    chip("end", C_CONTROL, ref);
                }
                case "set_var" -> {
                    chip("set var " + str(s, "name") + " to", C_ACTION, ref);
                    layoutValue(new Ref(s, "value", 0, false));
                }
                case "set_quota" -> {
                    chip("workers for " + str(s, "job") + " =", C_ACTION, ref);
                    layoutValue(new Ref(s, "value", 0, false));
                }
                case "set_target" -> {
                    chip("keep " + str(s, "item") + " at", C_ACTION, ref);
                    layoutValue(new Ref(s, "value", 0, false));
                }
                case "send_caravan" -> chip("send caravan " + str(s, "name") + " to " + str(s, "to")
                        + (arr(s, "sell").isEmpty() ? "" : ", selling " + arr(s, "sell").size())
                        + (arr(s, "buy").isEmpty() ? "" : ", buying " + arr(s, "buy").size()), C_ACTION, ref);
                default -> chip(t, C_SLOT, ref);
            }
        }
        newLine(indent);
        rows.add(new Row(x, y, list, list.size()));
        chip("+", C_SLOT, new Ref(list, null, list.size(), true));
    }

    private static JsonArray arr(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonArray()) {
            o.add(key, new JsonArray());
        }
        return o.getAsJsonArray(key);
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsString() : "?";
    }

    private static String fmt(JsonElement e) {
        if (e == null) {
            return "0";
        }
        double d = e.getAsDouble();
        return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d);
    }

    private void layout() {
        chips.clear();
        rows.clear();
        heads.clear();
        y = canvasTop - scroll * LINE - LINE;
        for (int i = 0; i < programs.size(); i++) {
            if (!programs.get(i).isJsonObject()) {
                continue;
            }
            JsonObject p = programs.get(i).getAsJsonObject();
            newLine(0);
            Ref head = new Ref(programs, null, i, false);
            heads.add(new Row(x, y, programs, i));
            // a command dropped on the header goes first in the program
            rows.add(new Row(x, y, arr(p, "body"), 0));
            boolean on = !p.has("enabled") || p.get("enabled").getAsBoolean();
            chip((on ? "▶ " : "⏸ ") + str(p, "name") + "  every " + fmt(p.get("every_periods")), C_HEAD,
                    head);
            layoutStack(arr(p, "body"), 1);
            y += 4;
        }
        heads.add(new Row(canvasX, y + LINE, programs, programs.size()));
        palette.clear();
        int py = canvasTop;
        for (String b : RuleBlocks.COMMANDS) {
            palette.add(paletteChip(b, py));
            py += LINE;
        }
        py += 4;
        for (String b : RuleBlocks.VALUES) {
            palette.add(paletteChip(b, py));
            py += LINE;
        }
    }

    private Chip paletteChip(String type, int py) {
        int need = view.lists().blockLevels().getOrDefault(type, 1);
        boolean locked = need > view.head().level();
        String label = type.replace('_', ' ') + (locked ? " (lvl " + need + ")" : "");
        return new Chip(8, py, 100, label, locked ? C_LOCKED : color(type), null, type, locked);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        // the palette and the canvas each on a panel, the controls on a bar below
        g.fill(4, canvasTop - 6, canvasX - 8, canvasBottom + 2, 0xD0101418);
        g.renderOutline(4, canvasTop - 6, canvasX - 12, canvasBottom - canvasTop + 8, 0xFF5A5040);
        g.fill(canvasX - 4, canvasTop - 6, width - 4, canvasBottom + 2, 0xD0101418);
        g.renderOutline(canvasX - 4, canvasTop - 6, width - canvasX, canvasBottom - canvasTop + 8, 0xFF5A5040);
        g.fill(4, height - 50, width - 4, height - 4, 0xD0101418);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        layout();
        super.render(g, mx, my, pt);
        g.drawString(font, title, 8, 8, 0xFFE8C060);
        int hy = 6;
        for (var line : font.split(Component.translatable("ringrealms.rules.help"), width - canvasX - 8)) {
            if (hy > canvasTop - 14) {
                break;
            }
            g.drawString(font, line, canvasX, hy, 0xFF9A9486);
            hy += 10;
        }
        if (programs.isEmpty()) {
            Component none = Component.translatable("ringrealms.rules.none");
            g.drawString(font, none, canvasX + (width - canvasX - font.width(none)) / 2, (canvasTop + canvasBottom) / 2,
                    0xFF9A9486);
        }
        Object target = drag == null ? null : target(mx, my);
        g.enableScissor(canvasX - 2, canvasTop - 2, width - 4, canvasBottom);
        for (Chip c : chips) {
            if (c.y() < canvasTop - LINE || c.y() > canvasBottom) {
                continue;
            }
            boolean sel = drag == null && c.ref() != null && c.ref().same(selected);
            boolean lifted = drag != null && c.ref() != null && !drag.fresh() && c.ref().get() == drag.element();
            g.fill(c.x(), c.y(), c.x() + c.w(), c.y() + LINE - 2, lifted ? (c.color() & 0x00FFFFFF) | 0x60000000
                    : c.color());
            if (sel || (target instanceof Ref r && c.ref() != null && r.same(c.ref()))) {
                g.renderOutline(c.x() - 1, c.y() - 1, c.w() + 2, LINE, 0xFFFFFFFF);
            }
            g.drawString(font, c.text(), c.x() + 3, c.y() + 2, 0xFFFFFFFF);
        }
        if (target instanceof Row r) {
            // where the block will land
            g.fill(r.x() - 2, r.y() - 2, Math.min(width - 6, r.x() + 140), r.y(), 0xFFFFFFFF);
        }
        g.disableScissor();
        if (target == TRASH) {
            g.fill(4, canvasTop - 2, canvasX - 6, canvasBottom, 0x40E07060);
        }
        for (Chip c : palette) {
            g.fill(c.x(), c.y(), c.x() + c.w(), c.y() + LINE - 2, c.color());
            g.drawString(font, c.text(), c.x() + 3, c.y() + 2, c.locked() ? 0xFF909090 : 0xFFFFFFFF);
        }
        if (!message.isEmpty()) {
            g.drawString(font, font.plainSubstrByWidth(message, width - 320), 304, height - 18, 0xFFE07060);
        }
        if (selected != null && selected.get() instanceof JsonObject o && fieldKey(o) != null) {
            g.drawString(font, Component.translatable("ringrealms.rules.field", fieldKey(o)), 304, height - 30,
                    0xFF9A9486);
        }
        if (drag != null) {
            // the block follows the mouse
            int w = font.width(drag.label()) + 6;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(mx + 4, my + 4, mx + 4 + w, my + 4 + LINE - 2, (drag.color() & 0x00FFFFFF) | 0xD0000000);
            g.drawString(font, drag.label(), mx + 7, my + 6, 0xFFFFFFFF);
            g.pose().popPose();
        }
    }

    /** The palette, as a drop target: whatever is dropped there is thrown away. */
    private static final Object TRASH = new Object();

    /** Where the dragged block would go: a {@link Row}, a value slot {@link Ref}, {@link #TRASH} or null. */
    private Object target(double mx, double my) {
        if (mx < canvasX - 4) {
            return drag.fresh() ? null : TRASH;
        }
        if (my < canvasTop || my > canvasBottom) {
            return null;
        }
        switch (drag.kind()) {
            case "command" -> {
                for (Row r : rows) {
                    if (my >= r.y() && my < r.y() + LINE && mx >= r.x() - 6) {
                        return RuleTreeEdit.contains(drag.element(), r.list()) ? null : r;
                    }
                }
            }
            case "program" -> {
                for (Row r : heads) {
                    if (my >= r.y() - 2 && my < r.y() + LINE) {
                        return r;
                    }
                }
            }
            default -> {
                for (Chip c : chips) {
                    Ref ref = c.ref();
                    if (ref != null && !ref.statement() && ref.parent() instanceof JsonObject o && hit(c, mx, my)) {
                        return RuleTreeEdit.contains(drag.element(), o) ? null : ref;
                    }
                }
            }
        }
        return null;
    }

    private void drop(double mx, double my) {
        Object t = target(mx, my);
        Drag d = drag;
        drag = null;
        if (t == null) {
            return;
        }
        selected = null;
        if (t == TRASH) {
            RuleTreeEdit.remove(d.parent(), d.key(), d.element());
            message = "Thrown away.";
            return;
        }
        boolean ok;
        if (t instanceof Row r) {
            ok = RuleTreeEdit.move(d.fresh() ? null : (JsonArray) d.parent(), d.index(), d.element(), r.list(),
                    r.index());
        } else {
            Ref r = (Ref) t;
            ok = RuleTreeEdit.setValue(d.parent() instanceof JsonObject o ? o : null, d.key(), d.element(),
                    (JsonObject) r.parent(), r.key());
            if (ok) {
                selected = r;
            }
        }
        message = ok ? "" : "A block can't go inside itself.";
    }

    /** Starts dragging what was pressed on, once the mouse has moved a little. */
    private Drag lift(Chip c) {
        if (c.template() != null) {
            if (c.locked()) {
                message = "That block unlocks at a higher colony level.";
                return null;
            }
            String kind = RuleBlocks.COMMANDS.contains(c.template()) ? "command" : "value";
            return new Drag(template(c.template()), null, null, -1, kind, c.text(), c.color());
        }
        Ref ref = c.ref();
        JsonElement e = ref == null ? null : ref.get();
        if (e == null) {
            return null;
        }
        String label = c.text();
        if (ref.parent() == programs) {
            return new Drag(e, programs, null, ref.index(), "program", label, C_HEAD);
        }
        if (ref.statement() && ref.parent() instanceof JsonArray) {
            return new Drag(e, ref.parent(), null, ref.index(), "command", label, c.color());
        }
        if (ref.parent() instanceof JsonObject) {
            return new Drag(e, ref.parent(), ref.key(), -1, "value", label, c.color());
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        pressed = null;
        for (Chip c : palette) {
            if (hit(c, mx, my)) {
                pressed = c;
            }
        }
        if (pressed == null && my >= canvasTop && my <= canvasBottom) {
            for (Chip c : chips) {
                if (c.ref() != null && hit(c, mx, my)) {
                    pressed = c;
                    break;
                }
            }
        }
        pressX = mx;
        pressY = my;
        return pressed != null;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (drag == null && pressed != null && Math.abs(mx - pressX) + Math.abs(my - pressY) > 3) {
            drag = lift(pressed);
            pressed = null;
        }
        return drag != null || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (drag != null) {
            drop(mx, my);
            return true;
        }
        Chip c = pressed;
        pressed = null;
        if (c != null) {
            click(c);
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    /** A click without a drag: select a block to type into it; a second click cycles an operator. */
    private void click(Chip c) {
        if (c.template() != null) {
            message = c.locked() ? "That block unlocks at a higher colony level."
                    : "Drag it onto a program: commands onto a line, values onto a value.";
            return;
        }
        if (selected != null && c.ref().same(selected)) {
            cycle(c.ref());
        }
        selected = c.ref();
        if (selected.get() instanceof JsonObject o && "orders".equals(fieldKey(o))) {
            field.setValue(com.porcupinestudios.ringrealms.rules.block.CaravanOrders.format(o));
        } else if (selected.get() instanceof JsonObject o && fieldKey(o) != null && o.has(fieldKey(o))) {
            field.setValue(o.get(fieldKey(o)).getAsString());
        }
    }

    /** Clicking a selected operator or program header again cycles it (op, or on/off). */
    private void cycle(Ref ref) {
        if (!(ref.get() instanceof JsonObject o)) {
            return;
        }
        if (o.has("body")) {
            boolean on = !o.has("enabled") || o.get("enabled").getAsBoolean();
            o.addProperty("enabled", !on);
            return;
        }
        String t = o.has("type") ? o.get("type").getAsString() : "";
        List<String> ops = switch (t) {
            case "math" -> RuleBlocks.MATH_OPS;
            case "compare" -> RuleBlocks.COMPARE_OPS;
            case "logic" -> RuleBlocks.LOGIC_OPS;
            case "read" -> RuleBlocks.READINGS;
            case "caravan" -> RuleBlocks.CARAVAN_READINGS;
            default -> null;
        };
        if (ops == null) {
            return;
        }
        String key = t.equals("read") ? "name" : t.equals("caravan") ? "reading" : "op";
        int i = ops.indexOf(str(o, key));
        o.addProperty(key, ops.get((i + 1) % ops.size()));
    }

    private static boolean hit(Chip c, double mx, double my) {
        return mx >= c.x() && mx < c.x() + c.w() && my >= c.y() && my < c.y() + LINE - 2;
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
