package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.state.Colony;
import net.minecraft.server.level.ServerLevel;

/** Routes between colonies for caravans. For now the straight way between Town Halls; roads and bridges come next. */
public final class TradeRoutes {
    private TradeRoutes() {}

    /** The route's length in blocks, or -1 when there is no way. */
    public static double length(ServerLevel level, Colony from, Colony to) {
        return Math.sqrt(from.hall().distSqr(to.hall()));
    }

    /** Why there is no way, for the screen. */
    public static String why(ServerLevel level, Colony from, Colony to) {
        return "";
    }
}
