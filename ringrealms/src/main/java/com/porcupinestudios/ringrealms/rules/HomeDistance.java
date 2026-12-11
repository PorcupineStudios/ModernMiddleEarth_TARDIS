package com.porcupinestudios.ringrealms.rules;

/**
 * How much likelier a people's newcomers are the nearer a colony is to their home ({@code Settings.Immigration}):
 * 1 within {@code near} blocks, then {@code floor + (1 - floor) / (1 + (past / half)^2)} where {@code past} is how
 * far beyond {@code near} it is, so half way down {@code half} blocks further on, never under {@code floor}.
 */
public final class HomeDistance {
    private HomeDistance() {}

    public static double factor(double distance, double near, double half, double floor) {
        double f = Math.max(0, Math.min(1, floor));
        double past = Math.max(0, distance - Math.max(0, near));
        if (past <= 0) {
            return 1;
        }
        double h = Math.max(1, half);
        return f + (1 - f) / (1 + (past / h) * (past / h));
    }
}
