package com.porcupinestudios.ringbearer.api.provider;

import com.porcupinestudios.ringbearer.api.time.DayModel;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;

/**
 * How this world's days and years run ({@link DayModel}: day length, its swing with the seasons, the calendar year,
 * the latitude the sun is seen from). Asked on the server about once a second; the first answer wins, else
 * {@link DayModel#VANILLA}. A changed answer starts a new stretch of the clock from that tick on, so the past keeps the
 * days it had ({@code time.WorldClock}). The LOTR port answers for a Middle-earth world.
 */
@FunctionalInterface
public interface DayModelProvider {
    Optional<DayModel> model(MinecraftServer server);
}
