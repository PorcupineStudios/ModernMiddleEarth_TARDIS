package com.porcupinestudios.ringrealms.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.ringrealms.rules.block.RuleProgram;
import com.porcupinestudios.ringrealms.rules.block.RuleTreeEdit;
import org.junit.jupiter.api.Test;

/** The rule editor's drag-and-drop edits. */
class RuleTreeEditTest {
    private static final String PROGRAM = """
            [{"name":"P","enabled":true,"every_periods":1,"body":[
              {"type":"set_var","name":"a","value":{"type":"num","value":1}},
              {"type":"if","cond":{"type":"compare","op":"<","a":{"type":"stock","item":"minecraft:bread"},
                "b":{"type":"num","value":10}},
               "then":[{"type":"set_var","name":"b","value":{"type":"num","value":2}}],"else":[]},
              {"type":"set_var","name":"c","value":{"type":"num","value":3}}]}]""";

    private static JsonArray programs() {
        return JsonParser.parseString(PROGRAM).getAsJsonArray();
    }

    private static JsonArray body(JsonArray p) {
        return p.get(0).getAsJsonObject().getAsJsonArray("body");
    }

    private static String name(JsonArray list, int i) {
        return list.get(i).getAsJsonObject().get("name").getAsString();
    }

    @Test
    void moveWithinAStack() {
        JsonArray p = programs();
        JsonArray body = body(p);
        // drag "a" to before "c" (index 2): it lands between the if and c
        assertTrue(RuleTreeEdit.move(body, 0, body.get(0), body, 2));
        assertEquals("if", body.get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("a", name(body, 1));
        assertEquals("c", name(body, 2));
        // and to the end
        assertTrue(RuleTreeEdit.move(body, 1, body.get(1), body, body.size()));
        assertEquals("a", name(body, 2));
        assertTrue(RuleProgram.fromJson(p.toString()).isSuccess());
    }

    @Test
    void moveIntoAnIfAndNotIntoItself() {
        JsonArray p = programs();
        JsonArray body = body(p);
        JsonObject iff = body.get(1).getAsJsonObject();
        JsonArray els = iff.getAsJsonArray("else");
        assertTrue(RuleTreeEdit.move(body, 2, body.get(2), els, 0));
        assertEquals("c", name(els, 0));
        assertEquals(2, body.size());
        // the if can't go into its own then-stack
        assertFalse(RuleTreeEdit.move(body, 1, iff, iff.getAsJsonArray("then"), 0));
        assertEquals(2, body.size());
    }

    @Test
    void dropNewAndValues() {
        JsonArray p = programs();
        JsonArray body = body(p);
        JsonObject fresh = new JsonObject();
        fresh.addProperty("type", "set_var");
        fresh.addProperty("name", "n");
        fresh.add("value", RuleTreeEdit.zero());
        assertTrue(RuleTreeEdit.move(null, -1, fresh, body, 1));
        assertEquals("n", name(body, 1));
        // drag the bread stock reading from the if's compare into "a"'s value: a 0 is left behind
        JsonObject cond = body.get(2).getAsJsonObject().getAsJsonObject("cond");
        var stock = cond.get("a");
        JsonObject setA = body.get(0).getAsJsonObject();
        assertTrue(RuleTreeEdit.setValue(cond, "a", stock, setA, "value"));
        assertEquals("stock", setA.getAsJsonObject("value").get("type").getAsString());
        assertEquals("num", cond.getAsJsonObject("a").get("type").getAsString());
        // a compare can't be dropped into its own slot
        assertFalse(RuleTreeEdit.setValue(null, null, cond, cond, "b"));
        assertTrue(RuleProgram.fromJson(p.toString()).isSuccess());
    }

    @Test
    void throwAway() {
        JsonArray p = programs();
        JsonArray body = body(p);
        RuleTreeEdit.remove(body, null, body.get(0));
        assertEquals(2, body.size());
        JsonObject cond = body.get(0).getAsJsonObject().getAsJsonObject("cond");
        RuleTreeEdit.remove(cond, "b", cond.get("b"));
        assertEquals(0, cond.getAsJsonObject("b").get("value").getAsInt());
        RuleTreeEdit.remove(p, null, p.get(0));
        assertEquals(0, p.size());
    }

    @Test
    void deepNestingIsRefused() {
        String deep = "{\"type\":\"not\",\"a\":".repeat(5000) + "{\"type\":\"num\",\"value\":1}"
                + "}".repeat(5000);
        String text = "[{\"name\":\"P\",\"body\":[{\"type\":\"set_var\",\"name\":\"x\",\"value\":" + deep
                + "}]}]";
        assertTrue(RuleProgram.fromJson(text).error().isPresent());
        assertTrue(RuleProgram.fromJson(PROGRAM).isSuccess());
    }
}
