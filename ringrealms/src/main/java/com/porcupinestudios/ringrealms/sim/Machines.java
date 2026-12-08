package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.MachinePost;
import com.porcupinestudios.ringrealms.world.MachinePostBlock;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Machine posts (the Create patch, but any redstone-stopped machine works): a post gives a redstone signal that stops
 * its machine (wired to a Create clutch) unless an operator is posted at it and its wear is under the limit. Running
 * wears a machine; mechanics take the wear off with oil from the stores.
 */
public final class Machines {
    private Machines() {}

    /** Adds a post placed near the colony. */
    public static void add(Colony colony, BlockPos pos) {
        if (colony.machines.stream().noneMatch(m -> m.pos.equals(pos))) {
            colony.machines.add(new MachinePost(pos, 0, false));
        }
    }

    public static boolean remove(Colony colony, BlockPos pos) {
        return colony.machines.removeIf(m -> m.pos.equals(pos));
    }

    /**
     * One step: operators man posts in order, running posts wear, mechanics fix the most worn, and each loaded post's
     * block shows whether its machine may run.
     *
     * @param operators operator work this step (each 1.0 is one operator present for the whole step)
     * @param repairUnits mechanic work in worker-days (times the job's per-worker oilings a day)
     */
    public static void step(ServerLevel level, Colony colony, double operators, double repairUnits, double days) {
        Settings.Machines s = Defs.settings().machines();
        int manned = (int) Math.floor(operators + 1e-6);
        for (int i = 0; i < colony.machines.size(); i++) {
            MachinePost m = colony.machines.get(i);
            m.manned = i < manned;
            if (m.running) {
                m.wear = Math.min(s.maxWear(), m.wear + s.wearPerDay() * days);
            }
        }
        repair(colony, repairUnits, s);
        for (MachinePost m : colony.machines) {
            m.running = m.manned && m.wear < s.maxWear();
            show(level, m);
        }
    }

    /** Oils the most worn machines first, one oil per {@code wearPerOil}, while oil and work last. */
    static void repair(Colony colony, double oilings, Settings.Machines s) {
        List<MachinePost> worn = colony.machines.stream().filter(m -> m.wear >= s.fixFrom())
                .sorted(Comparator.comparingDouble((MachinePost m) -> -m.wear)).toList();
        double left = oilings + colony.vars.getOrDefault("_oilings", 0.0);
        for (MachinePost m : worn) {
            while (m.wear >= s.fixFrom() && left >= 1 && colony.stock.take(s.oil(), 1) == 1) {
                m.wear = Math.max(0, m.wear - s.wearPerOil());
                left -= 1;
            }
        }
        // unused work doesn't pile up beyond one oiling
        colony.vars.put("_oilings", Math.min(1, Math.max(0, left)));
    }

    /** Sets the post block's signal: powered (machine stopped) unless it may run. */
    static void show(ServerLevel level, MachinePost m) {
        if (level == null || !level.isLoaded(m.pos)) {
            return;
        }
        BlockState st = level.getBlockState(m.pos);
        if (st.getBlock() instanceof MachinePostBlock && st.getValue(MachinePostBlock.POWERED) == m.running) {
            level.setBlock(m.pos, st.setValue(MachinePostBlock.POWERED, !m.running), 3);
        }
    }
}
