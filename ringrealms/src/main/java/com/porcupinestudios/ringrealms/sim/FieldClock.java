package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;

/**
 * Colony farms and forestries grow by their site's clock only ({@code Fields.growSites}, every step, watched or not):
 * the game's own random growth is stopped in their cells, so a field by a watching player grows no faster than one far
 * away ({@code docs/plans/ring-realms-watch-parity.md}).
 */
public final class FieldClock {
    /** Set while {@code Fields.grow} grows saplings itself (its tree growth is let through). */
    static boolean growing;
    private static final Map<ResourceKey<Level>, Set<Long>> CELLS = new HashMap<>();
    private static long builtAt = Long.MIN_VALUE;

    private FieldClock() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((CropGrowEvent.Pre e) -> {
            if (e.getLevel() instanceof ServerLevel level && held(level, e.getPos().asLong())) {
                e.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
            }
        });
        NeoForge.EVENT_BUS.addListener((BlockGrowFeatureEvent e) -> {
            if (!growing && e.getLevel() instanceof ServerLevel level && held(level, e.getPos().asLong())) {
                e.setCanceled(true);
            }
        });
    }

    /** Forgets the cells (tests change sites within a tick). */
    public static void forget() {
        builtAt = Long.MIN_VALUE;
    }

    /** Whether a block (the one above a cell's floor) is in a colony farm or forestry. */
    public static boolean held(ServerLevel level, long pos) {
        long now = level.getServer().overworld().getGameTime();
        if (now - builtAt >= 100 || now < builtAt) {
            CELLS.clear();
            for (Colony c : Colonies.get(level.getServer()).all()) {
                for (Site s : c.openSites()) {
                    SiteTypeDef def = Defs.SITES.entries().get(s.type);
                    if (def != null && Fields.grown(def, s.type)) {
                        Set<Long> set = CELLS.computeIfAbsent(c.charter.dimension(), k -> new HashSet<>());
                        for (int i = 0; i < s.cells.size(); i++) {
                            set.add(s.cell(i).above().asLong());
                        }
                    }
                }
            }
            builtAt = now;
        }
        Set<Long> set = CELLS.get(level.dimension());
        return set != null && set.contains(pos);
    }
}
