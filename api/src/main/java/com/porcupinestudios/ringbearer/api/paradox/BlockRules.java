package com.porcupinestudios.ringbearer.api.paradox;

import com.porcupinestudios.ringbearer.api.record.BlockChange;
import com.porcupinestudios.ringbearer.api.record.BlockLog;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/**
 * The built-in rules, read from the block recorder (what happens to the block later, in the present's record):
 * <ul>
 * <li><b>duplicate</b>: breaking a block, or taking from a container, that a player changes later: they would have it
 * twice. {@code duplicate} + the value of what comes of it.
 * <li><b>contradiction</b>: placing or breaking where a player builds later. {@code contradiction}.
 * <li><b>natural contradiction</b>: a change the world itself undoes later (water, growth). {@code
 * natural_contradiction}.
 * <li><b>drained twice</b>: draining a fading block someone drains later: {@code drain_per_unit} x the energy.
 * </ul>
 * Blocks nobody touches again are free (the change carries on into what is to come).
 */
public final class BlockRules {
    public static final String DUPLICATE = "ringbearer_api.paradox.duplicate";
    public static final String CONTRADICTION = "ringbearer_api.paradox.contradiction";
    public static final String NATURAL = "ringbearer_api.paradox.natural";
    public static final String DRAINED = "ringbearer_api.paradox.drained";

    private BlockRules() {}

    public static List<ParadoxRule> rules() {
        return List.of(BlockRules::judge);
    }

    static ParadoxRule.Verdict judge(ParadoxAction a, ParadoxSettings s) {
        if (a.pos().isEmpty()) {
            return ParadoxRule.Verdict.FREE;
        }
        MinecraftServer server = a.level().getServer();
        BlockLog log = BlockLog.get(server);
        BlockChange later = log.firstChangeAfter(a.past().source(), a.pos().get(), a.past().moment());
        if (later == null) {
            return ParadoxRule.Verdict.FREE;
        }
        boolean byPlayer = later.byPlayer();
        if (a.kind().equals(ParadoxAction.BREAK) || a.kind().equals(ParadoxAction.TAKE)) {
            return byPlayer ? new ParadoxRule.Verdict(s.duplicate() + value(a.items(), s), DUPLICATE)
                    : new ParadoxRule.Verdict(s.naturalContradiction(), NATURAL);
        }
        if (a.kind().equals(ParadoxAction.PLACE)) {
            return byPlayer ? new ParadoxRule.Verdict(s.contradiction(), CONTRADICTION)
                    : new ParadoxRule.Verdict(s.naturalContradiction(), NATURAL);
        }
        if (a.kind().equals(ParadoxAction.DRAIN)) {
            return byPlayer ? new ParadoxRule.Verdict(a.amount() * s.drainPerUnit(), DRAINED)
                    : ParadoxRule.Verdict.FREE;
        }
        return ParadoxRule.Verdict.FREE;
    }

    static double value(List<ItemStack> items, ParadoxSettings s) {
        double v = 0;
        for (ItemStack i : items) {
            v += s.value(i);
        }
        return v;
    }

}
