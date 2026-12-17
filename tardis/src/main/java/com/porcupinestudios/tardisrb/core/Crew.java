package com.porcupinestudios.tardisrb.core;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.progression.Overrides;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a player may do aboard a TARDIS, by right: {@link #CONTROLS} (the console), {@link #REPAIR} (the repair and
 * research screens), {@link #ROOMS} (the Architect and the Regenerator). With no judge the answer is the record's crew
 * ({@link TardisRecord#isCrew}); a judge (another mod's companion list, such as The Cyberman Mod's per-companion
 * permissions) can answer instead. Operators may do everything (Kayla 2026-12-10: ops override all requirements).
 * New rights are new ids: callers ask by id, so a judge that doesn't know one leaves it to the crew list.
 */
public final class Crew {
    public static final ResourceLocation CONTROLS = TardisRB.id("controls");
    public static final ResourceLocation REPAIR = TardisRB.id("repair");
    public static final ResourceLocation ROOMS = TardisRB.id("rooms");

    /** Answers for the TARDISes it knows, or empty to leave it to the next judge / the crew list. */
    public interface Judge {
        Optional<Boolean> allowed(MinecraftServer server, TardisRecord tardis, ServerPlayer player,
                ResourceLocation right);
    }

    private static final List<Judge> JUDGES = new CopyOnWriteArrayList<>();

    private Crew() {}

    public static void addJudge(Judge judge) {
        JUDGES.add(judge);
    }

    public static boolean allowed(MinecraftServer server, TardisRecord tardis, ServerPlayer player,
            ResourceLocation right) {
        if (Overrides.op(Optional.of(player))) {
            return true;
        }
        for (Judge j : JUDGES) {
            Optional<Boolean> said = j.allowed(server, tardis, player, right);
            if (said.isPresent()) {
                return said.get();
            }
        }
        return tardis.isCrew(player.getUUID());
    }
}
