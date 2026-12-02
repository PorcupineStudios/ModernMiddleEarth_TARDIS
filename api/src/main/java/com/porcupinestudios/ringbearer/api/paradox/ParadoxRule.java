package com.porcupinestudios.ringbearer.api.paradox;

/**
 * Prices one kind of paradoxical action. Registered with {@code RegisterProvidersEvent.paradoxRule}; every rule sees
 * every action and the points add up. A rule reads what is to come (the block recorder, the history log, its own
 * records) and answers {@link Verdict#FREE} when nothing later depends on the action.
 */
@FunctionalInterface
public interface ParadoxRule {
    Verdict judge(ParadoxAction action, ParadoxSettings settings);

    /**
     * @param points paradox points (before heat and grace)
     * @param why a translation key saying what the action contradicts, shown in the warning
     */
    record Verdict(double points, String why) {
        public static final Verdict FREE = new Verdict(0, "");

        public boolean free() {
            return points <= 0;
        }
    }
}
