package com.porcupinestudios.ringrealms.rules.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;

/**
 * The drag-and-drop edits of the rule editor, on the programs' JSON: move or drop a command into a stack, a value
 * into a value slot, reorder programs, throw a block away. Pure, so it is unit-tested without a client.
 */
public final class RuleTreeEdit {
    private RuleTreeEdit() {}

    /** Whether {@code node} is {@code tree} or anywhere inside it (by identity). */
    public static boolean contains(JsonElement tree, JsonElement node) {
        if (tree == node) {
            return true;
        }
        if (tree instanceof JsonArray a) {
            for (JsonElement e : a) {
                if (contains(e, node)) {
                    return true;
                }
            }
        } else if (tree instanceof JsonObject o) {
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                if (contains(e.getValue(), node)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Index of {@code e} in {@code list} by identity, or -1. */
    public static int indexOf(JsonArray list, JsonElement e) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == e) {
                return i;
            }
        }
        return -1;
    }

    /** Puts {@code e} into {@code list} before {@code at} (at the end when {@code at} is past it). */
    public static void insert(JsonArray list, int at, JsonElement e) {
        at = Math.max(0, Math.min(at, list.size()));
        JsonArray copy = new JsonArray();
        for (int i = 0; i < list.size(); i++) {
            if (i == at) {
                copy.add(e);
            }
            copy.add(list.get(i));
        }
        if (at >= list.size()) {
            copy.add(e);
        }
        while (!list.isEmpty()) {
            list.remove(0);
        }
        list.addAll(copy);
    }

    /**
     * Moves the element at {@code from[fromIndex]} to before {@code to[toIndex]} (or drops a new one when
     * {@code from} is null). Refuses to put a block inside itself. Returns whether it moved.
     */
    public static boolean move(JsonArray from, int fromIndex, JsonElement element, JsonArray to, int toIndex) {
        if (contains(element, to)) {
            return false;
        }
        if (from != null) {
            int i = indexOf(from, element);
            if (i < 0) {
                i = fromIndex;
            }
            from.remove(i);
            if (from == to && i < toIndex) {
                toIndex--;
            }
        }
        insert(to, toIndex, element);
        return true;
    }

    /**
     * Drops a value into a slot ({@code slotOwner.slotKey}); a value dragged out of another slot leaves a 0 behind.
     * Refuses to put a value inside itself. Returns whether it moved.
     */
    public static boolean setValue(JsonObject from, String fromKey, JsonElement value, JsonObject slotOwner,
            String slotKey) {
        if (contains(value, slotOwner)) {
            return false;
        }
        if (from != null && from.get(fromKey) == value) {
            from.add(fromKey, zero());
        }
        slotOwner.add(slotKey, value);
        return true;
    }

    /** Takes a block away: a command or program leaves its list, a value leaves a 0 in its slot. */
    public static void remove(JsonElement parent, String key, JsonElement element) {
        if (parent instanceof JsonArray a) {
            int i = indexOf(a, element);
            if (i >= 0) {
                a.remove(i);
            }
        } else if (parent instanceof JsonObject o && o.get(key) == element) {
            o.add(key, zero());
        }
    }

    public static JsonObject zero() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "num");
        o.addProperty("value", 0);
        return o;
    }
}
