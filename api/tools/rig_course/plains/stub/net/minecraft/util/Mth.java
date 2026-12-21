package net.minecraft.util;
/** Offline stand-in for Minecraft's Mth (only what ShatteredPlains uses, same maths). */
public final class Mth {
    public static double clamp(double v, double lo, double hi) { return v < lo ? lo : Math.min(v, hi); }
    public static int clamp(int v, int lo, int hi) { return Math.min(Math.max(v, lo), hi); }
    public static int floor(double v) { int i = (int) v; return v < i ? i - 1 : i; }
    public static double lerp(double d, double a, double b) { return a + d * (b - a); }
    public static double positiveModulo(double n, double d) { return (n % d + d) % d; }
}
