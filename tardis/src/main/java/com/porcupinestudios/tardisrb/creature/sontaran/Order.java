package com.porcupinestudios.tardisrb.creature.sontaran;

/** What a squad is doing. Picked by {@link Tactics}, given a shape by {@link Formation}. */
public enum Order {
    /** No enemy: go with the leader, or stand post. */
    PATROL,
    /** Close in as a firing line. */
    ADVANCE,
    /** Spread round the enemy, so someone is always behind it. */
    ENCIRCLE,
    /** The enemy hides: hold the line and throw grenades at where it was. */
    FLUSH,
    /** The leader just fell: everyone for themselves until the next takes over. */
    DISARRAY,
    /** Few are left. Sontarans don't retreat: charge. */
    LAST_STAND,
    /** A duel: stand in a ring, watch, do nothing. */
    WITNESS,
    /** Honour is satisfied: stand to and be beamed away. */
    WITHDRAW;

    /** Whether soldiers fight as they please under this order. */
    public boolean fights() {
        return this != WITNESS && this != WITHDRAW && this != PATROL;
    }

    /** Whether soldiers run straight at the enemy. */
    public boolean charges() {
        return this == DISARRAY || this == LAST_STAND;
    }
}
