package com.porcupinestudios.lotrport.npc.chase;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.npc.boss.BossFightDef;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * A chase out of a delve, as data: {@code data/<ns>/chases/<name>.json} (reloads with /reload). The goblins of a
 * town hunt the players who stirred it up until they get out ({@code docs/plans/goblin-town-chase.md}).
 *
 * @param delves    the configured delve features it runs in ({@code lotr_port:goblin_town}, {@code goblin_towns})
 * @param zones     the delve's zones the goblins hunt in and come out of (empty: the whole delve)
 * @param exits     the plan's doorways that count as out ({@code back_door}...), within {@code exit_radius}; leaving
 *                  the delve's pieces counts as out too
 * @param bar       the colour of the bar each runner sees (how near the way out is)
 * @param barTitle  its text (a {@code lotr_port.} key is translated)
 * @param sounds    by moment: {@code start}, {@code wave}, {@code cut}, {@code snap}, {@code escape} (sound ids)
 * @param lines     shouts by moment ({@code start}, {@code wave}, {@code cut}, {@code escape}, {@code caught}), shown
 *                  over the hotbar
 */
public record ChaseDef(List<ResourceLocation> delves, List<String> zones, List<String> exits, float exitRadius,
                       Start start, Pursuers pursuers, Spawn spawn, Pursuit pursuit, Bridges bridges, End end,
                       String bar, String barTitle, Map<String, String> sounds, Map<String, List<String>> lines) {
    public static final Codec<ChaseDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.listOf().fieldOf("delves").forGetter(ChaseDef::delves),
            Codec.STRING.listOf().optionalFieldOf("zones", List.of()).forGetter(ChaseDef::zones),
            Codec.STRING.listOf().optionalFieldOf("exits", List.of()).forGetter(ChaseDef::exits),
            Codec.FLOAT.optionalFieldOf("exit_radius", 4f).forGetter(ChaseDef::exitRadius),
            Start.CODEC.fieldOf("start").forGetter(ChaseDef::start),
            Pursuers.CODEC.fieldOf("pursuers").forGetter(ChaseDef::pursuers),
            Spawn.CODEC.fieldOf("spawn").forGetter(ChaseDef::spawn),
            Pursuit.CODEC.fieldOf("pursuit").forGetter(ChaseDef::pursuit),
            Bridges.CODEC.fieldOf("bridges").forGetter(ChaseDef::bridges),
            End.CODEC.fieldOf("end").forGetter(ChaseDef::end),
            Codec.STRING.optionalFieldOf("bar", "red").forGetter(ChaseDef::bar),
            Codec.STRING.optionalFieldOf("bar_title", "Escape!").forGetter(ChaseDef::barTitle),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("sounds", Map.of())
                    .forGetter(ChaseDef::sounds),
            Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf()).optionalFieldOf("lines", Map.of())
                    .forGetter(ChaseDef::lines)).apply(i, ChaseDef::new));

    /**
     * What starts one by itself. {@code after_boss}: these bosses' fights ending in their death, {@code
     * after_boss_delay} ticks later, for the fight's players. {@code alarm_kills} of the {@code alarm_npcs} killed by
     * one player inside the town within {@code alarm_window} ticks (0: never). Players in the town within {@code
     * join_radius} of a runner join it, at the start or later. A player can't set off another for {@code cooldown}
     * ticks after one ends.
     */
    public record Start(List<ResourceLocation> afterBoss, int afterBossDelay, int alarmKills, int alarmWindow,
                        List<ResourceLocation> alarmNpcs, int joinRadius, int cooldown) {
        public static final Codec<Start> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.listOf().optionalFieldOf("after_boss", List.of()).forGetter(Start::afterBoss),
                Codec.INT.optionalFieldOf("after_boss_delay", 60).forGetter(Start::afterBossDelay),
                Codec.INT.optionalFieldOf("alarm_kills", 0).forGetter(Start::alarmKills),
                Codec.INT.optionalFieldOf("alarm_window", 600).forGetter(Start::alarmWindow),
                ResourceLocation.CODEC.listOf().optionalFieldOf("alarm_npcs", List.of()).forGetter(Start::alarmNpcs),
                Codec.INT.optionalFieldOf("join_radius", 48).forGetter(Start::joinRadius),
                Codec.INT.optionalFieldOf("cooldown", 2400).forGetter(Start::cooldown)).apply(i, Start::new));
    }

    /**
     * Who hunts and how many. Waves come {@code first_wave} ticks after the start, then every {@code wave_interval}
     * ticks, times {@code wave_ramp} after each (never under {@code wave_interval_min}): {@code wave_base} + {@code
     * wave_per_player} per runner after the first + {@code wave_growth} per wave so far, spread over {@code
     * wave_spread} ticks, while at most {@code max_alive} (+ {@code max_alive_per_player}) hunt at once.
     */
    public record Pursuers(List<BossFightDef.Weighted> npcs, int waveBase, int wavePerPlayer, float waveGrowth,
                           int maxAlive, int maxAlivePerPlayer, int firstWave, int waveInterval, int waveIntervalMin,
                           float waveRamp, int waveSpread) {
        public static final Codec<Pursuers> CODEC = RecordCodecBuilder.create(i -> i.group(
                BossFightDef.Weighted.CODEC.listOf().fieldOf("npcs").forGetter(Pursuers::npcs),
                Codec.INT.optionalFieldOf("wave_base", 3).forGetter(Pursuers::waveBase),
                Codec.INT.optionalFieldOf("wave_per_player", 2).forGetter(Pursuers::wavePerPlayer),
                Codec.FLOAT.optionalFieldOf("wave_growth", 0.5f).forGetter(Pursuers::waveGrowth),
                Codec.INT.optionalFieldOf("max_alive", 16).forGetter(Pursuers::maxAlive),
                Codec.INT.optionalFieldOf("max_alive_per_player", 6).forGetter(Pursuers::maxAlivePerPlayer),
                Codec.INT.optionalFieldOf("first_wave", 20).forGetter(Pursuers::firstWave),
                Codec.INT.optionalFieldOf("wave_interval", 200).forGetter(Pursuers::waveInterval),
                Codec.INT.optionalFieldOf("wave_interval_min", 80).forGetter(Pursuers::waveIntervalMin),
                Codec.FLOAT.optionalFieldOf("wave_ramp", 0.9f).forGetter(Pursuers::waveRamp),
                Codec.INT.optionalFieldOf("wave_spread", 40).forGetter(Pursuers::waveSpread))
                .apply(i, Pursuers::new));
    }

    /**
     * Where they come from: a floor {@code min_distance} to {@code max_distance} blocks from a runner, up to {@code
     * height} up or down, {@code ahead} of the share of them in the way the runner is going (the rest behind, within
     * {@code spread} radians), out of the runner's sight if one of {@code tries} spots is. A floor {@code drop_min}
     * or more over the runner: they leap down. {@code climb} of the share comes up over a deck's edge from {@code
     * climb_depth} below at {@code climb_speed}, leaping in at {@code leap}.
     */
    public record Spawn(int minDistance, int maxDistance, int height, float ahead, float spread, int tries,
                        int dropMin, float climb, int climbDepth, float climbSpeed, float leap) {
        public static final Codec<Spawn> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("min_distance", 12).forGetter(Spawn::minDistance),
                Codec.INT.optionalFieldOf("max_distance", 28).forGetter(Spawn::maxDistance),
                Codec.INT.optionalFieldOf("height", 14).forGetter(Spawn::height),
                Codec.FLOAT.optionalFieldOf("ahead", 0.5f).forGetter(Spawn::ahead),
                Codec.FLOAT.optionalFieldOf("spread", 0.8f).forGetter(Spawn::spread),
                Codec.INT.optionalFieldOf("tries", 12).forGetter(Spawn::tries),
                Codec.INT.optionalFieldOf("drop_min", 4).forGetter(Spawn::dropMin),
                Codec.FLOAT.optionalFieldOf("climb", 0.3f).forGetter(Spawn::climb),
                Codec.INT.optionalFieldOf("climb_depth", 5).forGetter(Spawn::climbDepth),
                Codec.FLOAT.optionalFieldOf("climb_speed", 0.2f).forGetter(Spawn::climbSpeed),
                Codec.FLOAT.optionalFieldOf("leap", 0.45f).forGetter(Spawn::leap)).apply(i, Spawn::new));
    }

    /**
     * How they run. {@code speed} (navigation speed), {@code catchup_speed} beyond {@code catchup_distance}; at most
     * {@code max_per_target} on one runner while others have fewer; {@code pounce_chance} a tick of a leap at {@code
     * pounce_speed} from 3-6 blocks; {@code leap_chance} a tick of jumping down at a runner up to {@code leap_reach}
     * blocks across and {@code leap_drop} down (they take no fall damage). One farther than {@code lose_distance} from
     * every runner for {@code lose_ticks} gives up (it goes when nobody sees). {@code follow_range}: how far they
     * path.
     */
    public record Pursuit(float speed, float catchupDistance, float catchupSpeed, int maxPerTarget, float pounceChance,
                          float pounceSpeed, float leapChance, float leapReach, float leapDrop, float loseDistance,
                          int loseTicks, float followRange) {
        public static final Codec<Pursuit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("speed", 1.3f).forGetter(Pursuit::speed),
                Codec.FLOAT.optionalFieldOf("catchup_distance", 16f).forGetter(Pursuit::catchupDistance),
                Codec.FLOAT.optionalFieldOf("catchup_speed", 1.6f).forGetter(Pursuit::catchupSpeed),
                Codec.INT.optionalFieldOf("max_per_target", 6).forGetter(Pursuit::maxPerTarget),
                Codec.FLOAT.optionalFieldOf("pounce_chance", 0.04f).forGetter(Pursuit::pounceChance),
                Codec.FLOAT.optionalFieldOf("pounce_speed", 0.6f).forGetter(Pursuit::pounceSpeed),
                Codec.FLOAT.optionalFieldOf("leap_chance", 0.08f).forGetter(Pursuit::leapChance),
                Codec.FLOAT.optionalFieldOf("leap_reach", 9f).forGetter(Pursuit::leapReach),
                Codec.FLOAT.optionalFieldOf("leap_drop", 14f).forGetter(Pursuit::leapDrop),
                Codec.FLOAT.optionalFieldOf("lose_distance", 48f).forGetter(Pursuit::loseDistance),
                Codec.INT.optionalFieldOf("lose_ticks", 300).forGetter(Pursuit::loseTicks),
                Codec.FLOAT.optionalFieldOf("follow_range", 48f).forGetter(Pursuit::followRange))
                .apply(i, Pursuit::new));
    }

    /**
     * Bridges cut ahead of a runner. Each wave, with {@code chance}, a bridge of {@code deck} blocks (with the {@code
     * with} blocks joined to it, at most {@code max_blocks}, at least {@code min_length} long) {@code min_distance}
     * to {@code max_distance} ahead and up to {@code height} up or down, with nobody within {@code clear} blocks of
     * it, creaks and is hacked at for {@code warn_ticks}, then parts in the middle and each half swings down from its
     * end through {@code swing} (degrees, one per {@code step_ticks}). It is put back {@code restore_ticks} later
     * once nobody is within {@code clear} * 2. At most {@code max_cut} of a chase's bridges hang down at once.
     */
    public record Bridges(float chance, List<ResourceLocation> deck, List<ResourceLocation> with, int maxBlocks,
                          int minLength, int minDistance, int maxDistance, int height, float clear, int warnTicks,
                          List<Float> swing, int stepTicks, int restoreTicks, int maxCut) {
        public static final Bridges NONE = new Bridges(0, List.of(), List.of(), 0, 0, 0, 0, 0, 0, 0, List.of(90f), 1,
                0, 0);
        public static final Codec<Bridges> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("chance", 0.5f).forGetter(Bridges::chance),
                ResourceLocation.CODEC.listOf().optionalFieldOf("deck", List.of()).forGetter(Bridges::deck),
                ResourceLocation.CODEC.listOf().optionalFieldOf("with", List.of()).forGetter(Bridges::with),
                Codec.INT.optionalFieldOf("max_blocks", 160).forGetter(Bridges::maxBlocks),
                Codec.INT.optionalFieldOf("min_length", 5).forGetter(Bridges::minLength),
                Codec.INT.optionalFieldOf("min_distance", 8).forGetter(Bridges::minDistance),
                Codec.INT.optionalFieldOf("max_distance", 28).forGetter(Bridges::maxDistance),
                Codec.INT.optionalFieldOf("height", 6).forGetter(Bridges::height),
                Codec.FLOAT.optionalFieldOf("clear", 3f).forGetter(Bridges::clear),
                Codec.INT.optionalFieldOf("warn_ticks", 50).forGetter(Bridges::warnTicks),
                Codec.FLOAT.listOf().optionalFieldOf("swing", List.of(30f, 70f, 100f, 84f, 93f, 90f))
                        .forGetter(Bridges::swing),
                Codec.INT.optionalFieldOf("step_ticks", 3).forGetter(Bridges::stepTicks),
                Codec.INT.optionalFieldOf("restore_ticks", 3600).forGetter(Bridges::restoreTicks),
                Codec.INT.optionalFieldOf("max_cut", 2).forGetter(Bridges::maxCut)).apply(i, Bridges::new));
    }

    /**
     * When it ends: {@code max_ticks} after the start the goblins lose the trail. At the end the hunters farther than {@code keep_range} from every player go; nearer
     * ones stay as the town's goblins.
     */
    public record End(int maxTicks, int keepRange) {
        public static final Codec<End> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("max_ticks", 12000).forGetter(End::maxTicks),
                Codec.INT.optionalFieldOf("keep_range", 24).forGetter(End::keepRange)).apply(i, End::new));
    }
}
