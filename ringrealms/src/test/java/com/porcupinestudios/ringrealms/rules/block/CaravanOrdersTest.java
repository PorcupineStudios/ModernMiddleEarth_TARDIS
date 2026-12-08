package com.porcupinestudios.ringrealms.rules.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class CaravanOrdersTest {
    @Test
    void parsesAndFormatsBack() {
        JsonObject o = new JsonObject();
        String line = "Bywater Traders > Bree | sell lotr_port:pipe_weed_leaf>100, minecraft:wheat>50 | buy lotr_port:ale*20";
        assertNull(CaravanOrders.parse(line, o));
        assertEquals("Bywater Traders", o.get("name").getAsString());
        assertEquals("Bree", o.get("to").getAsString());
        assertEquals(2, o.getAsJsonArray("sell").size());
        assertEquals(20, o.getAsJsonArray("buy").get(0).getAsJsonObject().get("count").getAsInt());
        assertEquals(line, CaravanOrders.format(o));
    }

    @Test
    void refusesBadLines() {
        JsonObject o = new JsonObject();
        assertNotNull(CaravanOrders.parse("no colony here", o));
        assertNotNull(CaravanOrders.parse("A > B | steal minecraft:wheat>1", o));
        assertNotNull(CaravanOrders.parse("A > B | buy minecraft:wheat*many", o));
        assertEquals(0, o.size());
    }
}
