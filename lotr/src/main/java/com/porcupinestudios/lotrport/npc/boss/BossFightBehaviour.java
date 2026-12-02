package com.porcupinestudios.lotrport.npc.boss;

import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.behaviour.CreatureBehaviour;
import java.util.EnumSet;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * {@code boss_fight}: an NPC that can be a boss ({@link BossFights}). While his fight runs, it holds his movement and
 * looking (the fight drives them) so his usual goals (sitting his throne, plain melee) wait; damage to him goes to the
 * fight (stagger, weak spots, freeing whoever he holds), and his death ends it KILLED.
 */
public final class BossFightBehaviour implements CreatureBehaviour {
    @Override
    public void addGoals(LotrNpc npc) {
        npc.goals().addGoal(0, new Goal() {
            {
                setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
            }

            @Override
            public boolean canUse() {
                return BossFights.get(npc).isPresent();
            }

            @Override
            public boolean canContinueToUse() {
                return canUse();
            }
        });
    }

    @Override
    public float hurt(LotrNpc npc, DamageSource source, float amount) {
        return BossFights.get(npc).map(f -> f.onHurt(source, amount)).orElse(amount);
    }

    @Override
    public void died(LotrNpc npc, DamageSource source) {
        BossFights.stop(npc, BossFight.Outcome.KILLED);
    }
}
