package com.porcupinestudios.ringrealms.client;

import com.porcupinestudios.ringrealms.RRClientConfig;
import com.porcupinestudios.ringrealms.sim.Barks;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** What colonists are saying now, by entity id, until each line's time is up ({@code sim/Barks}). */
public final class BarkBubbles {
    private record Bubble(Component text, long until) {}

    private static final Map<Integer, Bubble> SAID = new HashMap<>();

    private BarkBubbles() {}

    public static void accept(Barks.Payload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !RRClientConfig.BARKS.get()) {
            return;
        }
        Object[] args = p.args().toArray();
        SAID.put(p.entity(), new Bubble(Component.translatableWithFallback(p.key(), p.key(), args)
                .withStyle(net.minecraft.ChatFormatting.ITALIC), mc.level.getGameTime() + p.ticks()));
    }

    /** The line over this entity now, or null. */
    public static Component of(int entity) {
        Minecraft mc = Minecraft.getInstance();
        Bubble b = SAID.get(entity);
        if (b == null || mc.level == null) {
            return null;
        }
        if (mc.level.getGameTime() > b.until() || !RRClientConfig.BARKS.get()) {
            SAID.remove(entity);
            return null;
        }
        return b.text();
    }
}
