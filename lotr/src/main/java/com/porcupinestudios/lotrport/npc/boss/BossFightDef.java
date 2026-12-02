package com.porcupinestudios.lotrport.npc.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * A boss fight as data: {@code data/<ns>/boss_fights/<name>.json} (a reload listener, so {@code /reload} and KubeJS
 * apply changes live). Plan: {@code docs/plans/goblin-king-fight.md}; notes: {@code lotr/docs/boss-fights.md}.
 *
 * @param npc the NPC type this fight is for
 * @param arenaRadius how far from the arena's centre the fight reaches; players within it + 8 take part
 * @param leashTicks how long the fight waits with no one in it before it ends (WIPED) and the boss resets
 * @param healthPerPlayer each player beyond the first adds this much of his base health
 * @param maxHitFraction no single hit takes more than this much of a player's max health
 * @param retargetTicks how often he picks whom to go for (by threat)
 * @param speed his speed walking at a target (navigation speed factor)
 * @param phases from the first: each starts when his health falls below its {@code below}
 * @param attacks what he can do
 * @param horde the goblins that climb in
 * @param stagger when he reels and his weak spots take extra damage
 * @param grab holding and throwing a player
 * @param lines what he says, by moment (start, phase_2, phase_3, roar, grab, stagger, death, win)
 * @param bar the boss bar's colour (a vanilla boss bar colour name)
 */
public record BossFightDef(ResourceLocation npc, float arenaRadius, int leashTicks, float healthPerPlayer,
        float maxHitFraction, int retargetTicks, float speed, List<Phase> phases, List<Attack> attacks, Horde horde,
        Stagger stagger, Grab grab, Map<String, List<String>> lines, String bar) {

    /**
     * A phase of the fight.
     *
     * @param below it starts when his health falls below this fraction (the first phase: 1)
     * @param cooldown attack cooldowns are multiplied by this
     * @param speed his walking speed is multiplied by this
     * @param waveInterval a horde wave every this many ticks (0 = only from roars and phase changes)
     * @param chain the chance an attack runs straight into another
     * @param pause ticks he waits between one attack and the next
     */
    public record Phase(float below, float cooldown, float speed, int waveInterval, float chain, int pause) {
        public static final Codec<Phase> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("below").forGetter(Phase::below),
                Codec.FLOAT.optionalFieldOf("cooldown", 1f).forGetter(Phase::cooldown),
                Codec.FLOAT.optionalFieldOf("speed", 1f).forGetter(Phase::speed),
                Codec.INT.optionalFieldOf("wave_interval", 0).forGetter(Phase::waveInterval),
                Codec.FLOAT.optionalFieldOf("chain", 0f).forGetter(Phase::chain),
                Codec.INT.optionalFieldOf("pause", 20).forGetter(Phase::pause))
                .apply(i, Phase::new));
    }

    /**
     * Where an attack hits, resolved at the attack's {@code hit_tick}.
     *
     * @param shape {@code arc} (a sweep: {@code radius} out, {@code arc} degrees wide), {@code ring} (a slam: a
     *        ring spreading from {@code offset} blocks in front, from {@code ring_start} out to {@code radius} at
     *        {@code ring_speed} blocks a tick, {@code ring_width} thick; anyone within {@code ring_start} of the
     *        impact is hit at once), {@code line} (a thrust: {@code radius} long, {@code width} wide), {@code grab}
     *        (the nearest target in front within {@code radius}), {@code roar} (calls a wave, slows everyone within
     *        {@code radius} for {@code slow_ticks}), {@code none}
     * @param height how far above his feet the hit reaches: a target higher (jumping) is missed when
     *        {@code jump_dodges}
     * @param lift how much of the knock-back goes upward
     */
    public record Hit(String shape, float radius, float arc, float width, float offset, float height, float damage,
            float knockback, float lift, boolean jumpDodges, float ringStart, float ringSpeed, float ringWidth,
            int slowTicks) {
        public static final Codec<Hit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("shape").forGetter(Hit::shape),
                Codec.FLOAT.optionalFieldOf("radius", 5f).forGetter(Hit::radius),
                Codec.FLOAT.optionalFieldOf("arc", 180f).forGetter(Hit::arc),
                Codec.FLOAT.optionalFieldOf("width", 1.5f).forGetter(Hit::width),
                Codec.FLOAT.optionalFieldOf("offset", 2.5f).forGetter(Hit::offset),
                Codec.FLOAT.optionalFieldOf("height", 2f).forGetter(Hit::height),
                Codec.FLOAT.optionalFieldOf("damage", 6f).forGetter(Hit::damage),
                Codec.FLOAT.optionalFieldOf("knockback", 1f).forGetter(Hit::knockback),
                Codec.FLOAT.optionalFieldOf("lift", 0.35f).forGetter(Hit::lift),
                Codec.BOOL.optionalFieldOf("jump_dodges", false).forGetter(Hit::jumpDodges),
                Codec.FLOAT.optionalFieldOf("ring_start", 1.5f).forGetter(Hit::ringStart),
                Codec.FLOAT.optionalFieldOf("ring_speed", 0.45f).forGetter(Hit::ringSpeed),
                Codec.FLOAT.optionalFieldOf("ring_width", 0.9f).forGetter(Hit::ringWidth),
                Codec.INT.optionalFieldOf("slow_ticks", 0).forGetter(Hit::slowTicks))
                .apply(i, Hit::new));
    }

    /**
     * An attack.
     *
     * @param action the rig action it plays
     * @param phases the phases (1, 2, 3...) it is used in
     * @param range [min, max] distance to his target for him to choose it
     * @param cooldown ticks before he uses it again
     * @param hitTick when in the action it lands
     * @param turnUntil he turns to follow his target until this tick, then the swing is committed
     * @param sound played as it lands (a sound event id)
     * @param exposed a hit on him after it has landed (while he recovers) staggers him
     * @param chains whether, in a phase with {@code chain}, it can run straight into another of itself
     */
    public record Attack(String name, String action, float weight, List<Integer> phases, List<Float> range,
            int cooldown, int hitTick, int turnUntil, String sound, boolean exposed, boolean chains, Hit hit) {
        public static final Codec<Attack> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Attack::name),
                Codec.STRING.fieldOf("action").forGetter(Attack::action),
                Codec.FLOAT.optionalFieldOf("weight", 1f).forGetter(Attack::weight),
                Codec.INT.listOf().optionalFieldOf("phases", List.of(1, 2, 3)).forGetter(Attack::phases),
                Codec.FLOAT.listOf().optionalFieldOf("range", List.of(0f, 6f)).forGetter(Attack::range),
                Codec.INT.optionalFieldOf("cooldown", 60).forGetter(Attack::cooldown),
                Codec.INT.optionalFieldOf("hit_tick", 20).forGetter(Attack::hitTick),
                Codec.INT.optionalFieldOf("turn_until", 12).forGetter(Attack::turnUntil),
                Codec.STRING.optionalFieldOf("sound", "minecraft:entity.player.attack.sweep").forGetter(Attack::sound),
                Codec.BOOL.optionalFieldOf("exposed", false).forGetter(Attack::exposed),
                Codec.BOOL.optionalFieldOf("chains", false).forGetter(Attack::chains),
                Hit.CODEC.fieldOf("hit").forGetter(Attack::hit))
                .apply(i, Attack::new));
    }

    public record Weighted(ResourceLocation npc, int weight) {
        public static final Codec<Weighted> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("npc").forGetter(Weighted::npc),
                Codec.INT.optionalFieldOf("weight", 1).forGetter(Weighted::weight))
                .apply(i, Weighted::new));
    }

    /**
     * The horde.
     *
     * @param base goblins in a wave with one player
     * @param perPlayer more for each further player
     * @param maxAlive no wave tops the horde past this many alive
     * @param climbDepth how far below the arena's edge they start climbing
     * @param climbSpeed blocks a tick up the face (on average: they climb in lurches, hand over hand)
     * @param leap how hard they jump in over the edge
     * @param spread a wave pours in over this many ticks, not all at once
     * @param towardPlayers the chance a goblin climbs at the place on the edge nearest a player, not anywhere
     * @param swarmSpeed how fast they run at the players (navigation speed factor)
     * @param maxPerTarget they spread over the players, no more than this many on one while another has fewer
     * @param pounceChance a tick's chance that one a few blocks off leaps at its player
     * @param pounceSpeed how hard it leaps
     * @param regrip ticks a goblin knocked off the face (or fallen) lies below before it climbs again
     */
    public record Horde(List<Weighted> npcs, int base, float perPlayer, int maxAlive, int climbDepth,
            float climbSpeed, float leap, int spread, float towardPlayers, float swarmSpeed, int maxPerTarget,
            float pounceChance, float pounceSpeed, int regrip) {
        public static final Horde NONE = new Horde(List.of(), 0, 0, 0, 5, 0.18f, 0.45f, 60, 0.6f, 1.35f, 4, 0.03f,
                0.6f, 60);
        public static final Codec<Horde> CODEC = RecordCodecBuilder.create(i -> i.group(
                Weighted.CODEC.listOf().optionalFieldOf("npcs", List.of()).forGetter(Horde::npcs),
                Codec.INT.optionalFieldOf("wave_base", 3).forGetter(Horde::base),
                Codec.FLOAT.optionalFieldOf("wave_per_player", 2f).forGetter(Horde::perPlayer),
                Codec.INT.optionalFieldOf("wave_max_alive", 16).forGetter(Horde::maxAlive),
                Codec.INT.optionalFieldOf("climb_depth", 5).forGetter(Horde::climbDepth),
                Codec.FLOAT.optionalFieldOf("climb_speed", 0.18f).forGetter(Horde::climbSpeed),
                Codec.FLOAT.optionalFieldOf("leap", 0.45f).forGetter(Horde::leap),
                Codec.INT.optionalFieldOf("wave_spread", 60).forGetter(Horde::spread),
                Codec.FLOAT.optionalFieldOf("toward_players", 0.6f).forGetter(Horde::towardPlayers),
                Codec.FLOAT.optionalFieldOf("swarm_speed", 1.35f).forGetter(Horde::swarmSpeed),
                Codec.INT.optionalFieldOf("max_per_target", 4).forGetter(Horde::maxPerTarget),
                Codec.FLOAT.optionalFieldOf("pounce_chance", 0.03f).forGetter(Horde::pounceChance),
                Codec.FLOAT.optionalFieldOf("pounce_speed", 0.6f).forGetter(Horde::pounceSpeed),
                Codec.INT.optionalFieldOf("regrip_ticks", 60).forGetter(Horde::regrip))
                .apply(i, Horde::new));
    }

    /**
     * Staggering: {@code damage} taken within {@code window} ticks (or his grab broken) makes him reel ({@code action})
     * for {@code ticks}, during which hits on {@code parts} do {@code crit} times the damage. Not again within
     * {@code rest} ticks.
     */
    public record Stagger(float damage, int window, int ticks, float crit, List<String> parts, String action, int rest) {
        public static final Stagger NONE = new Stagger(Float.MAX_VALUE, 60, 0, 1, List.of(), "", 200);
        public static final Codec<Stagger> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("damage", 40f).forGetter(Stagger::damage),
                Codec.INT.optionalFieldOf("window", 60).forGetter(Stagger::window),
                Codec.INT.optionalFieldOf("ticks", 60).forGetter(Stagger::ticks),
                Codec.FLOAT.optionalFieldOf("crit", 2f).forGetter(Stagger::crit),
                Codec.STRING.listOf().optionalFieldOf("parts", List.of()).forGetter(Stagger::parts),
                Codec.STRING.optionalFieldOf("action", "stagger").forGetter(Stagger::action),
                Codec.INT.optionalFieldOf("rest", 200).forGetter(Stagger::rest))
                .apply(i, Stagger::new));
    }

    /**
     * Holding a player: held at {@code hold_point} (model pixels at rest) of {@code hold_bone}, squeezed for
     * {@code squeeze} every {@code squeeze_every} ticks, thrown at {@code throw_tick} of the grab's action at
     * {@code throw_speed}. The others free them by doing {@code break_damage} to him meanwhile (he staggers).
     */
    public record Grab(String holdBone, List<Float> holdPoint, float squeeze, int squeezeEvery, int throwTick,
            float throwSpeed, float breakDamage) {
        public static final Grab NONE = new Grab("", List.of(0f, 0f, 0f), 0, 20, 60, 1.2f, 20f);
        public static final Codec<Grab> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("hold_bone").forGetter(Grab::holdBone),
                Codec.FLOAT.listOf().fieldOf("hold_point").forGetter(Grab::holdPoint),
                Codec.FLOAT.optionalFieldOf("squeeze", 2f).forGetter(Grab::squeeze),
                Codec.INT.optionalFieldOf("squeeze_every", 20).forGetter(Grab::squeezeEvery),
                Codec.INT.optionalFieldOf("throw_tick", 60).forGetter(Grab::throwTick),
                Codec.FLOAT.optionalFieldOf("throw_speed", 1.2f).forGetter(Grab::throwSpeed),
                Codec.FLOAT.optionalFieldOf("break_damage", 20f).forGetter(Grab::breakDamage))
                .apply(i, Grab::new));
    }

    public static final Codec<BossFightDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("npc").forGetter(BossFightDef::npc),
            Codec.FLOAT.optionalFieldOf("arena_radius", 14f).forGetter(BossFightDef::arenaRadius),
            Codec.INT.optionalFieldOf("leash_ticks", 600).forGetter(BossFightDef::leashTicks),
            Codec.FLOAT.optionalFieldOf("health_per_player", 0.5f).forGetter(BossFightDef::healthPerPlayer),
            Codec.FLOAT.optionalFieldOf("max_hit_fraction", 0.45f).forGetter(BossFightDef::maxHitFraction),
            Codec.INT.optionalFieldOf("retarget_ticks", 160).forGetter(BossFightDef::retargetTicks),
            Codec.FLOAT.optionalFieldOf("speed", 1f).forGetter(BossFightDef::speed),
            Phase.CODEC.listOf().optionalFieldOf("phases", List.of(new Phase(1, 1, 1, 0, 0, 20))).forGetter(BossFightDef::phases),
            Attack.CODEC.listOf().optionalFieldOf("attacks", List.of()).forGetter(BossFightDef::attacks),
            Horde.CODEC.optionalFieldOf("horde", Horde.NONE).forGetter(BossFightDef::horde),
            Stagger.CODEC.optionalFieldOf("stagger", Stagger.NONE).forGetter(BossFightDef::stagger),
            Grab.CODEC.optionalFieldOf("grab", Grab.NONE).forGetter(BossFightDef::grab),
            Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf()).optionalFieldOf("lines", Map.of())
                    .forGetter(BossFightDef::lines),
            Codec.STRING.optionalFieldOf("bar", "red").forGetter(BossFightDef::bar))
            .apply(i, BossFightDef::new));

    /** An attack by name, or null. */
    public Attack attack(String name) {
        for (Attack a : attacks) {
            if (a.name().equals(name)) {
                return a;
            }
        }
        return null;
    }
}
