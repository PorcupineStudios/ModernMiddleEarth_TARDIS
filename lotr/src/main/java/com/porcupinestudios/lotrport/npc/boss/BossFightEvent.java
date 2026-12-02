package com.porcupinestudios.lotrport.npc.boss;

import com.porcupinestudios.lotrport.npc.LotrNpc;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * Boss fight events, posted on {@code NeoForge.EVENT_BUS} (Java listeners and KubeJS alike): the fight starting (it
 * can be cancelled), changing phase and ending. How a fight starts is up to whoever calls
 * {@link BossFights#start}; these let other systems react (music, quests, a door that bars the way out...).
 */
public abstract class BossFightEvent extends Event {
    private final BossFight fight;

    protected BossFightEvent(BossFight fight) {
        this.fight = fight;
    }

    public BossFight fight() {
        return fight;
    }

    public LotrNpc boss() {
        return fight.boss();
    }

    /** About to start; cancel to keep it from starting. {@code reason} is whatever the caller passed. */
    public static final class Start extends BossFightEvent implements ICancellableEvent {
        private final String reason;

        public Start(BossFight fight, String reason) {
            super(fight);
            this.reason = reason;
        }

        public String reason() {
            return reason;
        }
    }

    /** Went into another phase (1-based, as in the data). */
    public static final class PhaseChange extends BossFightEvent {
        private final int phase;

        public PhaseChange(BossFight fight, int phase) {
            super(fight);
            this.phase = phase;
        }

        public int phase() {
            return phase;
        }
    }

    /** Over. */
    public static final class End extends BossFightEvent {
        private final BossFight.Outcome outcome;

        public End(BossFight fight, BossFight.Outcome outcome) {
            super(fight);
            this.outcome = outcome;
        }

        public BossFight.Outcome outcome() {
            return outcome;
        }
    }
}
