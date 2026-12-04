package com.porcupinestudios.ringrealms.rules.block;

import java.util.List;

/** The catalogue the editor offers: block types and the colony readings. */
public final class RuleBlocks {
    /** Value blocks. */
    public static final List<String> VALUES = List.of("num", "read", "stock", "get", "math", "compare", "logic", "not",
            "caravan");
    /** Command blocks. */
    public static final List<String> COMMANDS = List.of("if", "set_var", "set_quota", "set_target", "send_caravan");
    /** What {@code read} can read. */
    public static final List<String> READINGS = List.of("population", "mood", "food_days", "food", "hour", "day",
            "level", "idle", "starving", "sick", "beds_free", "season_day", "research_done", "research_queued",
            "machines", "machines_running", "machine_wear", "crimes_open", "prisoners", "slaves", "guards");
    /** What a {@code caravan} block reads. */
    public static final List<String> CARAVAN_READINGS = List.of("home", "away", "members", "animals", "cargo",
            "days_out", "last_profit", "trips");
    public static final List<String> MATH_OPS = List.of("+", "-", "*", "/", "min", "max");
    public static final List<String> COMPARE_OPS = List.of("<", "<=", ">", ">=", "=", "!=");
    public static final List<String> LOGIC_OPS = List.of("and", "or");

    private RuleBlocks() {}
}
