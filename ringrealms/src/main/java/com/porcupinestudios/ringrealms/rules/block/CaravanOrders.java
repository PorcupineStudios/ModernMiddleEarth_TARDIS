package com.porcupinestudios.ringrealms.rules.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

/**
 * A {@code send_caravan} block as one line of text, for the rule editor's field:
 * {@code Bywater Traders > Bree | sell lotr_port:pipe_weed_leaf>100, minecraft:wheat>50 | buy lotr_port:ale*20}
 * (sell all over the number; buy that many). Parts after the first are optional.
 */
public final class CaravanOrders {
    private CaravanOrders() {}

    public static String format(JsonObject o) {
        StringBuilder s = new StringBuilder(str(o, "name")).append(" > ").append(str(o, "to"));
        s.append(" | sell ").append(list(o, "sell", ">"));
        s.append(" | buy ").append(list(o, "buy", "*"));
        return s.toString();
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsString() : "";
    }

    private static String list(JsonObject o, String key, String sep) {
        if (!o.has(key) || !o.get(key).isJsonArray()) {
            return "";
        }
        StringBuilder s = new StringBuilder();
        for (var e : o.getAsJsonArray(key)) {
            JsonObject x = e.getAsJsonObject();
            if (!s.isEmpty()) {
                s.append(", ");
            }
            s.append(str(x, "item")).append(sep).append(x.has("count") ? x.get("count").getAsInt() : 0);
        }
        return s.toString();
    }

    /** Reads the line into the block's fields. Returns why not (and leaves it unchanged), or null. */
    public static String parse(String line, JsonObject into) {
        String[] parts = line.split("\\|");
        String[] head = parts[0].split(">", 2);
        if (head.length < 2 || head[0].isBlank() || head[1].isBlank()) {
            return "Write: caravan name > colony | sell item>keep, ... | buy item*count, ...";
        }
        JsonArray sell = new JsonArray();
        JsonArray buy = new JsonArray();
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i].strip();
            boolean selling = p.startsWith("sell");
            if (!selling && !p.startsWith("buy")) {
                return "Each part after the first starts with sell or buy.";
            }
            String body = p.substring(selling ? 4 : 3).strip();
            if (body.isEmpty()) {
                continue;
            }
            for (String entry : body.split(",")) {
                String[] kv = entry.strip().split(selling ? ">" : "\\*", 2);
                ResourceLocation item = ResourceLocation.tryParse(kv[0].strip());
                int n;
                try {
                    n = kv.length < 2 ? 0 : Integer.parseInt(kv[1].strip());
                } catch (NumberFormatException e) {
                    return "Not a number: " + kv[1].strip();
                }
                if (item == null) {
                    return "Not an item: " + kv[0].strip();
                }
                JsonObject o = new JsonObject();
                o.addProperty("item", item.toString());
                o.addProperty("count", n);
                (selling ? sell : buy).add(o);
            }
        }
        into.addProperty("name", head[0].strip());
        into.addProperty("to", head[1].strip());
        into.add("sell", sell);
        into.add("buy", buy);
        return null;
    }
}
