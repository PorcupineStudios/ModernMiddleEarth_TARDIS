package com.porcupinestudios.tardisrb.creature.sontaran;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * The squads of each level. Nothing here is saved: a soldier saves only its squad's id and reports in when it ticks, so
 * squads come back by themselves as chunks load.
 */
public final class Squads {
    private static final Map<ServerLevel, Map<UUID, Squad>> LEVELS = new WeakHashMap<>();

    private Squads() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                Map<UUID, Squad> squads = LEVELS.get(level);
                if (squads != null) {
                    squads.values().removeIf(squad -> !squad.tick(level));
                }
            }
        });
    }

    /** The squad a soldier belongs to; made when it is the first to report in. */
    static Squad join(ServerLevel level, Sontaran soldier) {
        Squad squad = LEVELS.computeIfAbsent(level, l -> new HashMap<>()).computeIfAbsent(soldier.squadId(), Squad::new);
        squad.add(soldier);
        return squad;
    }
}
