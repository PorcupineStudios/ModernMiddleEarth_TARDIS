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
 * The rule-block editor, Scratch style: programs as stacks of coloured blocks, value blocks nested inside them. Click
 * a block to select it, click a block in the palette to put it there (values replace a value, commands go after the
 * selected command, or into a selected empty slot), and type into the field box to change a number, name or item.
 * Copy and Paste move programs as JSON through the clipboard. The editor works on the JSON itself, so what it saves
 * is exactly what export gives.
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
        canvasTop = 24;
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
        field.setMaxLength(128);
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
        if (selected.parent() instanceof JsonArray a && selected.index() < a.size()) {
            a.remove(selected.index());
        } else if (selected.parent() instanceof JsonObject o && !selected.statement()) {
            o.add(selected.key(), template("num"));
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
            case "read", "get", "set_var" -> "name";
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
            default -> { }
        }
        return o;
    }

    private void insert(String type) {
        boolean statement = RuleBlocks.COMMANDS.contains(type);
        if (selected == null) {
            message = "Select a block or a slot first.";
            return;
        }
        if (statement) {
            if (!selected.statement()) {
                message = "A command goes in a stack, not in a value slot.";
                return;
            }
            JsonArray list;
            int at;
            if (selected.parent() instanceof JsonArray a) {
                list = a;
                at = Math.min(a.size(), selected.index() + (selected.get() == null ? 0 : 1));
            } else {
                list = ((JsonObject) selected.parent()).getAsJsonArray(selected.key());
                at = list.size();
            }
            JsonArray copy = new JsonArray();
            for (int i = 0; i < list.size(); i++) {
                if (i == at) {
                    copy.add(template(type));
                }
                copy.add(list.get(i));
            }
            if (at >= list.size()) {
                copy.add(template(type));
            }
            while (list.size() > 0) {
                list.remove(0);
            }
            list.addAll(copy);
            selected = new Ref(list, null, at, true);
        } else {
            if (selected.statement()) {
                message = "A value goes in a value slot.";
                return;
            }
            selected.set(template(type));
        }
    }

    // ---- layout

    private int color(String type) {
        return switch (type) {
            case "if" -> C_CONTROL;
            case "set_var", "set_quota", "set_target" -> C_ACTION;
            case "read", "stock", "get" -> C_READ;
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
            switch (t) {
                case "if" -> {
                    chip("if", C_CONTROL, ref);
                    layoutValue(new Ref(s, "cond", 0, false));
                    chip("then", C_CONTROL, ref);
                    layoutStack(arr(s, "then"), indent + 1);
                    newLine(indent);
                    chip("else", C_CONTROL, new Ref(s, "else", 0, true));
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
                default -> chip(t, C_SLOT, ref);
            }
        }
        newLine(indent);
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
        y = canvasTop - scroll * LINE - LINE;
        for (int i = 0; i < programs.size(); i++) {
            if (!programs.get(i).isJsonObject()) {
                continue;
            }
            JsonObject p = programs.get(i).getAsJsonObject();
            newLine(0);
            Ref head = new Ref(programs, null, i, false);
            boolean on = !p.has("enabled") || p.get("enabled").getAsBoolean();
            chip((on ? "▶ " : "⏸ ") + str(p, "name") + "  every " + fmt(p.get("every_periods")), C_HEAD,
                    head);
            layoutStack(arr(p, "body"), 1);
            y += 4;
        }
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
    public void render(GuiGraphics g, int mx, int my, float pt) {
        layout();
        super.render(g, mx, my, pt);
        g.drawString(font, title, 8, 8, 0xFFE8C060);
        g.drawString(font, Component.translatable("ringrealms.rules.help"), canvasX, 8, 0xFF9A9486);
        g.enableScissor(canvasX - 2, canvasTop - 2, width - 4, canvasBottom);
        for (Chip c : chips) {
            if (c.y() < canvasTop - LINE || c.y() > canvasBottom) {
                continue;
            }
            boolean sel = c.ref() != null && c.ref().same(selected);
            g.fill(c.x(), c.y(), c.x() + c.w(), c.y() + LINE - 2, c.color());
            if (sel) {
                g.renderOutline(c.x() - 1, c.y() - 1, c.w() + 2, LINE, 0xFFFFFFFF);
            }
            g.drawString(font, c.text(), c.x() + 3, c.y() + 2, 0xFFFFFFFF);
        }
        g.disableScissor();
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
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        for (Chip c : palette) {
            if (hit(c, mx, my)) {
                if (c.locked()) {
                    message = "That block unlocks at a higher colony level.";
                } else {
                    insert(c.template());
                }
                return true;
            }
        }
        if (my < canvasTop || my > canvasBottom) {
            return false;
        }
        for (Chip c : chips) {
            if (c.ref() != null && hit(c, mx, my)) {
                if (selected != null && c.ref().same(selected)) {
                    cycle(c.ref());
                }
                selected = c.ref();
                if (selected.get() instanceof JsonObject o && fieldKey(o) != null && o.has(fieldKey(o))) {
                    field.setValue(o.get(fieldKey(o)).getAsString());
                }
                return true;
            }
        }
        return false;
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
            default -> null;
        };
        if (ops == null) {
            return;
        }
        String key = t.equals("read") ? "name" : "op";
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

    @SuppressWarnings("unused")
    private static Map<String, String> none() {
        return Map.of();
    }
}
