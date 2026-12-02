package com.porcupinestudios.ringbearer.harness;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Common settings (Mods > Config). Tuning per animal is data: {@code data/<ns>/draught/*.json}. */
public final class HarnessConfig {
    public static final ModConfigSpec SPEC;
    /** Turns all pulling off (animals stay hitched and are still held back). */
    public static final ModConfigSpec.BooleanValue PULLING;
    /** The pulling assist ("cheated" physics, 2026-11-25): see the three settings below. */
    public static final ModConfigSpec.BooleanValue ASSIST;
    /** With the assist, a team can always give its vehicle at least this acceleration (blocks/s²), however heavy. */
    public static final ModConfigSpec.DoubleValue ASSIST_ACCEL;
    /** With the assist, how fast the hitch is brought to the animal's speed along the traces (1/s). */
    public static final ModConfigSpec.DoubleValue ASSIST_MATCH;
    /** With the assist, how fast a hitched vehicle's pitch and roll spin dies away (1/s). */
    public static final ModConfigSpec.DoubleValue ASSIST_STEADY;
    public static final ModConfigSpec.BooleanValue SAILS;
    public static final ModConfigSpec.BooleanValue SABLE_SAILS_WIND;
    public static final ModConfigSpec.DoubleValue WIND_SCALE;
    public static final ModConfigSpec.DoubleValue SAIL_MAX_DV;
    public static final ModConfigSpec.DoubleValue RUDDER_DEGREES;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        PULLING = b.comment("Hitched animals pull their vehicles. Off: they stay hitched but the vehicle isn't pulled.")
                .translation("ringbearer_harness.configuration.pulling")
                .define("pulling", true);
        ASSIST = b.comment("Pulling assist: teams pull heavy vehicles reliably (strength grows with the load, the "
                        + "vehicle is matched to the animal's speed, its rocking is damped). Off: plain physics.")
                .translation("ringbearer_harness.configuration.assist")
                .define("assist", true);
        ASSIST_ACCEL = b.comment("Assist: the least acceleration (blocks/s²) a team can give its vehicle, however heavy.")
                .translation("ringbearer_harness.configuration.assist_accel")
                .defineInRange("assist_accel", 4.0, 0.0, 50.0);
        ASSIST_MATCH = b.comment("Assist: how fast the vehicle is brought to the animal's speed along the traces (1/s).")
                .translation("ringbearer_harness.configuration.assist_match")
                .defineInRange("assist_match", 1.5, 0.0, 20.0);
        ASSIST_STEADY = b.comment("Assist: how fast a hitched vehicle's pitch and roll rocking dies away (1/s).")
                .translation("ringbearer_harness.configuration.assist_steady")
                .defineInRange("assist_steady", 3.0, 0.0, 40.0);
        SAILS = b.comment("Sails drive ships by the wind (tacking, jibing); keels and rudders grip the water.")
                .translation("ringbearer_harness.configuration.sails")
                .define("sails", true);
        SABLE_SAILS_WIND = b.comment("Create's and Simulated's sails (Sable's lift) feel the wind too: the air they move "
                        + "through blows. Off: still air, as Sable has it.")
                .translation("ringbearer_harness.configuration.sable_sails_wind")
                .define("sable_sails_wind", true);
        WIND_SCALE = b.comment("The wind's strength on sails (1: as the weather has it).")
                .translation("ringbearer_harness.configuration.wind_scale")
                .defineInRange("wind_scale", 1.0, 0.0, 5.0);
        SAIL_MAX_DV = b.comment("Steadiness: the most speed (blocks/s) one sail can give its ship in one physics step.")
                .translation("ringbearer_harness.configuration.sail_max_dv")
                .defineInRange("sail_max_dv", 0.3, 0.01, 5.0);
        RUDDER_DEGREES = b.comment("How far a rudder turns at full redstone (degrees).")
                .translation("ringbearer_harness.configuration.rudder_degrees")
                .defineInRange("rudder_degrees", 35.0, 5.0, 60.0);
        SPEC = b.build();
    }

    private HarnessConfig() {}
}
