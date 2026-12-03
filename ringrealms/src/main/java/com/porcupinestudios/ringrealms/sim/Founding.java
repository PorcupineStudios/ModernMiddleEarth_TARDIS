package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RRConfig;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/**
 * Founding a colony with a Town Hall (Aaron, 2026-12-02: cheap, gated by prestige, best on unclaimed land). Claims
 * and realms' reactions come with influence in a later phase.
 */
public final class Founding {
    /** The new colony, or why not. */
    public record Result(Colony colony, Component problem) {
        public boolean ok() {
            return colony != null;
        }
    }

    private Founding() {}

    public static Result found(ServerLevel level, BlockPos hall, UUID owner, String name, boolean ignoreLimits) {
        Colonies all = Colonies.get(level.getServer());
        Settings s = Defs.settings();
        if (!ignoreLimits) {
            if (Prestige.get(level.getServer()).of(owner) < RRConfig.FOUNDING_PRESTIGE.get()) {
                return new Result(null, Component.translatable("ringrealms.found.prestige",
                        RRConfig.FOUNDING_PRESTIGE.get()));
            }
            if (all.ownedBy(owner).size() >= RRConfig.MAX_COLONIES.get()) {
                return new Result(null, Component.translatable("ringrealms.found.too_many",
                        RRConfig.MAX_COLONIES.get()));
            }
        }
        if (all.near(level.dimension(), hall, s.sim().hallGap()).isPresent()) {
            return new Result(null, Component.translatable("ringrealms.found.too_close", s.sim().hallGap()));
        }
        long now = level.getServer().overworld().getGameTime();
        Colony colony = new Colony(new Colony.Charter(UUID.randomUUID(), owner, level.dimension(), hall.immutable(),
                now), name);
        for (Map.Entry<String, Integer> e : s.sim().starterFood().entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            if (id != null) {
                colony.stock.add(id, e.getValue());
            }
        }
        RandomSource random = RandomSource.create(colony.id().getMostSignificantBits());
        for (int i = 0; i < s.sim().firstSettlers(); i++) {
            Recruit.roll(level, colony, now, random).ifPresent(colony.colonists::add);
        }
        colony.nextImmigrant = now + (long) (s.immigration().everyDays() * ColonySim.DAY);
        all.add(colony);
        Events.log(level.getServer(), colony, Events.FOUNDED, null, name);
        for (var c : colony.colonists) {
            Events.log(level.getServer(), colony, Events.ARRIVED, c, c.who.race().toString());
        }
        return new Result(colony, null);
    }

    /** The colony ends (its Town Hall broken by its owner): its people leave. */
    public static void disband(ServerLevel level, Colony colony) {
        Bodies.remove(level, colony);
        Colonies.get(level.getServer()).remove(colony.id());
        Events.log(level.getServer(), colony, Events.FOUNDED, null, "disbanded");
    }
}
