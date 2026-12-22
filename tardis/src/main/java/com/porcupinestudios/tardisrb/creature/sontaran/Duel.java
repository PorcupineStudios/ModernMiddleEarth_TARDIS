package com.porcupinestudios.tardisrb.creature.sontaran;

import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran.Gesture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Single combat between a player and a squad's leader, the rest standing round in a ring. It ends when the champion
 * yields, the challenger dies or walks off, or someone breaks the rules: strikes the vent, or steps in from outside.
 */
public final class Duel {
    private final Squad squad;
    private final Player challenger;
    private final Sontaran champion;
    private final Vec3 middle;
    private boolean over;

    Duel(Squad squad, Player challenger, Sontaran champion) {
        this.squad = squad;
        this.challenger = challenger;
        this.champion = champion;
        this.middle = champion.position().add(challenger.position()).scale(0.5);
        Barks.say(champion, "duel_accept", challenger.getDisplayName());
        champion.playSound(Sontarans.WAR_CRY.get(), 2f, 1.1f);
        champion.takeUpBaton();
    }

    public Vec3 middle() {
        return middle;
    }

    public Player challenger() {
        return challenger;
    }

    public Sontaran champion() {
        return champion;
    }

    void tick() {
        if (over) {
            return;
        }
        var rules = SontaranData.settings();
        if (!challenger.isAlive()) {
            over = true;
            Barks.say(champion, "duel_won", challenger.getDisplayName());
            Honour.add(challenger, rules.honour().duelLost());
            squad.stoodDown();
        } else if (challenger.isRemoved() || challenger.level() != champion.level()
                || challenger.position().distanceTo(middle) > rules.duel().leave()) {
            foul("duel_fled", challenger);
        } else if (champion.getTarget() != challenger) {
            champion.setTarget(challenger);
        }
    }

    /** A blow landed on the champion. @return whether the champion yields instead of taking it */
    boolean struck(LivingEntity by, boolean vent, float healthAfter) {
        if (over) {
            return false;
        }
        if (by != challenger) {
            foul("duel_meddled", by);
            return false;
        }
        if (vent) {
            foul("duel_vent", by);
            return false;
        }
        var rules = SontaranData.settings();
        if (healthAfter > champion.getMaxHealth() * rules.duel().yield()) {
            return false;
        }
        over = true;
        champion.gesture(Gesture.YIELD, rules.duel().withdrawTicks());
        Barks.say(champion, "duel_yield", challenger.getDisplayName());
        Honour.add(challenger, rules.honour().duelWon());
        champion.surrenderKit();
        squad.withdraw();
        champion.gesture(Gesture.YIELD, rules.duel().withdrawTicks());
        return true;
    }

    /** One of the squad fell while it should have been safe. */
    void fallen(Sontaran soldier) {
        if (!over) {
            foul("duel_meddled", challenger);
        }
    }

    private void foul(String how, LivingEntity by) {
        over = true;
        Barks.say(champion, how, by.getDisplayName());
        if (by instanceof Player p) {
            Honour.add(p, SontaranData.settings().honour().duelBroken());
        }
        squad.enraged(by);
    }
}
