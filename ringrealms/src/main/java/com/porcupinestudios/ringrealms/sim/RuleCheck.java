package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.rules.block.RuleProgram;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.List;

/** Rule blocks unlock by colony level (and later research): a program using a locked block doesn't run. */
public final class RuleCheck {
    /** Most programs a colony keeps, and most blocks in one. */
    public static final int MAX_PROGRAMS = 32;
    public static final int MAX_BLOCKS = 256;

    private RuleCheck() {}

    /** Why the program can't run in this colony, or null. */
    public static String allowed(Colony colony, RuleProgram program) {
        List<String> blocks = program.blocks();
        if (blocks.size() > MAX_BLOCKS) {
            return "too many blocks (" + blocks.size() + " of " + MAX_BLOCKS + ")";
        }
        for (String b : blocks) {
            int need = Defs.ruleBlockLevel(b);
            if (need > colony.level) {
                return "the " + b + " block needs colony level " + need;
            }
            if (!Research.unlocked(colony, "rule_block:" + b)) {
                return "the " + b + " block needs research first";
            }
        }
        return null;
    }
}
