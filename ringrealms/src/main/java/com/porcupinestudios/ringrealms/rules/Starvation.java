package com.porcupinestudios.ringrealms.rules;

/**
 * Starvation in steps (Aaron, 2026-12-02): first mood (step 1, the "starving" thought), then work (step 2), then sick
 * in bed (step 3), then death (step 4). Each step after the first comes after a number of days at an empty food bar.
 */
public final class Starvation {
    public static final int FED = 0;
    public static final int MOOD = 1;
    public static final int WORK = 2;
    public static final int BED = 3;
    public static final int DEAD = 4;

    private Starvation() {}

    /**
     * The step after {@code days} more days at the current state.
     *
     * @param step the step now
     * @param daysInStep days spent in this step so far (after adding the new days)
     * @param empty whether the food bar is empty
     * @param stepDays days each step lasts before the next (index 0: MOOD -> WORK, 1: WORK -> BED, 2: BED -> DEAD)
     * @param recoverDays days of being fed to heal one step
     */
    public static int next(int step, double daysInStep, boolean empty, double[] stepDays, double recoverDays) {
        if (!empty) {
            if (step == FED || step == DEAD) {
                return step;
            }
            return daysInStep >= recoverDays ? step - 1 : step;
        }
        if (step == FED) {
            return MOOD;
        }
        if (step >= DEAD) {
            return DEAD;
        }
        double need = stepDays[Math.min(step - 1, stepDays.length - 1)];
        return daysInStep >= need ? step + 1 : step;
    }
}
