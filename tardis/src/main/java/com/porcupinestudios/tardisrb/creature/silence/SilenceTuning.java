package com.porcupinestudios.tardisrb.creature.silence;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Every number of the Silence, from {@code data/<ns>/tardis/silence/*.json} (the file {@code tardis_rb:settings}, or
 * the last one a pack adds). Reloads with {@code /reload}; anything left out keeps its default.
 */
public record SilenceTuning(Sight sight, Whisper whisper, Discharge discharge, Stalk stalk, Haunt haunt, Nest nest,
        Gear gear, Aboard aboard, Order order, Leader confessor,
        Ship ship, Cover cover, Wake wake, Camera camera) {
    /**
     * Seeing and forgetting.
     *
     * @param range blocks a Silent can be noticed from
     * @param viewAngle degrees to either side of where the player looks that count as seeing
     * @param forgetTicks ticks out of sight until it is forgotten
     * @param forgetWounds whether damage a Silent did is forgotten too (the health bar shows what you remember)
     */
    public record Sight(double range, double viewAngle, int forgetTicks, boolean forgetWounds) {
        static final Sight DEFAULT = new Sight(48, 55, 8, true);
        static final Codec<Sight> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(4, 128).optionalFieldOf("range", DEFAULT.range).forGetter(Sight::range),
                Codec.doubleRange(5, 180).optionalFieldOf("view_angle", DEFAULT.viewAngle).forGetter(Sight::viewAngle),
                Codec.intRange(1, 1200).optionalFieldOf("forget_ticks", DEFAULT.forgetTicks)
                        .forGetter(Sight::forgetTicks),
                Codec.BOOL.optionalFieldOf("forget_wounds", DEFAULT.forgetWounds).forGetter(Sight::forgetWounds))
                .apply(i, Sight::new));
    }

    /**
     * The post-hypnotic suggestion: spoken while the player looks, obeyed after they have forgotten.
     *
     * @param range blocks it speaks from
     * @param ticks how long the player has to look for the words to take
     * @param cooldown ticks until the same player can be given another
     * @param maxPending how many a player can carry at once
     * @param openings lang keys of what it says before the suggestion itself
     */
    public record Whisper(double range, int ticks, int cooldown, int maxPending, List<String> openings) {
        static final Whisper DEFAULT = new Whisper(12, 60, 2400, 3, List.of("silence.tardis_rb.opening.1"));
        static final Codec<Whisper> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(1, 64).optionalFieldOf("range", DEFAULT.range).forGetter(Whisper::range),
                Codec.intRange(1, 1200).optionalFieldOf("ticks", DEFAULT.ticks).forGetter(Whisper::ticks),
                Codec.intRange(0, 1_728_000).optionalFieldOf("cooldown", DEFAULT.cooldown).forGetter(Whisper::cooldown),
                Codec.intRange(0, 64).optionalFieldOf("max_pending", DEFAULT.maxPending)
                        .forGetter(Whisper::maxPending),
                Codec.STRING.listOf(1, 256).optionalFieldOf("openings", DEFAULT.openings).forGetter(Whisper::openings))
                .apply(i, Whisper::new));
    }

    /**
     * The electric attack: it draws the light out of the room, then lets it go.
     *
     * @param range blocks it reaches
     * @param chargeTicks the warning it gives
     * @param cooldown ticks between two
     * @param damage to the target
     * @param chain how many more it can jump to
     * @param chainRange blocks between jumps
     * @param chainShare damage kept at each jump
     * @param flinch damage in one hit that breaks the charge
     * @param lightRadius blocks round it whose lights go out while it charges
     * @param lightTicks how long they stay out
     * @param giveUpTicks ticks a victim has to keep their back turned before it lets them go
     */
    public record Discharge(double range, int chargeTicks, int cooldown, float damage, int chain, double chainRange,
            float chainShare, float flinch, int lightRadius, int lightTicks, int giveUpTicks) {
        static final Discharge DEFAULT = new Discharge(10, 40, 70, 9, 2, 5, 0.6F, 5, 9, 80, 160);
        static final Codec<Discharge> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(1, 64).optionalFieldOf("range", DEFAULT.range).forGetter(Discharge::range),
                Codec.intRange(1, 1200).optionalFieldOf("charge_ticks", DEFAULT.chargeTicks)
                        .forGetter(Discharge::chargeTicks),
                Codec.intRange(0, 12_000).optionalFieldOf("cooldown", DEFAULT.cooldown).forGetter(Discharge::cooldown),
                Codec.floatRange(0, 1000).optionalFieldOf("damage", DEFAULT.damage).forGetter(Discharge::damage),
                Codec.intRange(0, 32).optionalFieldOf("chain", DEFAULT.chain).forGetter(Discharge::chain),
                Codec.doubleRange(0, 32).optionalFieldOf("chain_range", DEFAULT.chainRange)
                        .forGetter(Discharge::chainRange),
                Codec.floatRange(0, 1).optionalFieldOf("chain_share", DEFAULT.chainShare)
                        .forGetter(Discharge::chainShare),
                Codec.floatRange(0, 1000).optionalFieldOf("flinch", DEFAULT.flinch).forGetter(Discharge::flinch),
                Codec.intRange(0, 24).optionalFieldOf("light_radius", DEFAULT.lightRadius)
                        .forGetter(Discharge::lightRadius),
                Codec.intRange(1, 12_000).optionalFieldOf("light_ticks", DEFAULT.lightTicks)
                        .forGetter(Discharge::lightTicks),
                Codec.intRange(1, 12_000).optionalFieldOf("give_up_ticks", DEFAULT.giveUpTicks)
                        .forGetter(Discharge::giveUpTicks))
                .apply(i, Discharge::new));
    }

    /**
     * What it does when nobody is looking.
     *
     * @param range blocks it picks someone to watch from
     * @param distance how close behind them it stands
     * @param speed its walk when unseen, against its normal speed
     * @param stareTicks how long it lets itself be looked at before it goes
     * @param patience ticks it haunts one player before it loses interest
     * @param prankTicks average ticks between two small things done unseen (a candle out, a door open)
     */
    public record Stalk(double range, double distance, double speed, int stareTicks, int patience, int prankTicks) {
        static final Stalk DEFAULT = new Stalk(32, 3.5, 1.25, 200, 3600, 240);
        static final Codec<Stalk> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(1, 64).optionalFieldOf("range", DEFAULT.range).forGetter(Stalk::range),
                Codec.doubleRange(1, 32).optionalFieldOf("distance", DEFAULT.distance).forGetter(Stalk::distance),
                Codec.doubleRange(0.1, 4).optionalFieldOf("speed", DEFAULT.speed).forGetter(Stalk::speed),
                Codec.intRange(1, 72_000).optionalFieldOf("stare_ticks", DEFAULT.stareTicks)
                        .forGetter(Stalk::stareTicks),
                Codec.intRange(1, 1_728_000).optionalFieldOf("patience", DEFAULT.patience).forGetter(Stalk::patience),
                Codec.intRange(1, 72_000).optionalFieldOf("prank_ticks", DEFAULT.prankTicks)
                        .forGetter(Stalk::prankTicks))
                .apply(i, Stalk::new));
    }

    /** From this much attention on, up to {@code count} Silents come at once. */
    public record Tier(float attention, int count) {
        static final Codec<Tier> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 100).fieldOf("attention").forGetter(Tier::attention),
                Codec.intRange(1, 32).fieldOf("count").forGetter(Tier::count)).apply(i, Tier::new));
    }

    /**
     * Their attention: each player's 0 to 100, which brings them.
     *
     * @param graceTicks played ticks a new player is left alone
     * @param checkTicks ticks between two rolls
     * @param perCheck attention gained each check
     * @param pastFactor times that while the player travels in the past (they have been in all of history)
     * @param nestPerCheck attention gained each check within a nest's reach
     * @param encounterCost attention an encounter uses up
     * @param chance chance per check that some come, at full attention (less attention, less chance)
     * @param tiers how many come
     * @param minDistance nearest they appear
     * @param maxDistance furthest they appear
     * @param maxLight the brightest place they appear in
     * @param notIn dimensions they never come to
     */
    public record Haunt(int graceTicks, int checkTicks, float perCheck, float pastFactor, float nestPerCheck,
            float encounterCost, double chance, List<Tier> tiers, double minDistance, double maxDistance, int maxLight,
            List<ResourceLocation> notIn) {
        static final Haunt DEFAULT = new Haunt(48_000, 600, 0.5F, 3, 2, 12, 0.35, List.of(new Tier(15, 1),
                new Tier(50, 2), new Tier(85, 3)), 12, 26, 7, List.of());
        static final Codec<Haunt> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("grace_ticks", DEFAULT.graceTicks)
                        .forGetter(Haunt::graceTicks),
                Codec.intRange(1, 1_728_000).optionalFieldOf("check_ticks", DEFAULT.checkTicks)
                        .forGetter(Haunt::checkTicks),
                Codec.floatRange(0, 100).optionalFieldOf("per_check", DEFAULT.perCheck).forGetter(Haunt::perCheck),
                Codec.floatRange(0, 100).optionalFieldOf("past_factor", DEFAULT.pastFactor)
                        .forGetter(Haunt::pastFactor),
                Codec.floatRange(0, 100).optionalFieldOf("nest_per_check", DEFAULT.nestPerCheck)
                        .forGetter(Haunt::nestPerCheck),
                Codec.floatRange(0, 100).optionalFieldOf("encounter_cost", DEFAULT.encounterCost)
                        .forGetter(Haunt::encounterCost),
                Codec.doubleRange(0, 1).optionalFieldOf("chance", DEFAULT.chance).forGetter(Haunt::chance),
                Tier.CODEC.listOf().optionalFieldOf("tiers", DEFAULT.tiers).forGetter(Haunt::tiers),
                Codec.doubleRange(1, 128).optionalFieldOf("min_distance", DEFAULT.minDistance)
                        .forGetter(Haunt::minDistance),
                Codec.doubleRange(1, 128).optionalFieldOf("max_distance", DEFAULT.maxDistance)
                        .forGetter(Haunt::maxDistance),
                Codec.intRange(0, 15).optionalFieldOf("max_light", DEFAULT.maxLight).forGetter(Haunt::maxLight),
                ResourceLocation.CODEC.listOf().optionalFieldOf("not_in", DEFAULT.notIn).forGetter(Haunt::notIn))
                .apply(i, Haunt::new));

        /** How many come at this much attention (0: none yet). */
        public int count(float attention) {
            int n = 0;
            for (Tier t : tiers) {
                if (attention >= t.attention) {
                    n = Math.max(n, t.count);
                }
            }
            return n;
        }
    }

    /**
     * A nest, kept by its filter core.
     *
     * @param size how many Silents roost in it
     * @param radius blocks round the core they roost in
     * @param reach blocks round the core whose players they notice
     * @param refillTicks ticks until a lost one is replaced
     * @param wakeDistance blocks a walking (not sneaking) player wakes a sleeper from
     */
    public record Nest(int size, int radius, double reach, int refillTicks, double wakeDistance) {
        static final Nest DEFAULT = new Nest(5, 12, 128, 6000, 6);
        static final Codec<Nest> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 64).optionalFieldOf("size", DEFAULT.size).forGetter(Nest::size),
                Codec.intRange(2, 32).optionalFieldOf("radius", DEFAULT.radius).forGetter(Nest::radius),
                Codec.doubleRange(0, 1024).optionalFieldOf("reach", DEFAULT.reach).forGetter(Nest::reach),
                Codec.intRange(20, 1_728_000).optionalFieldOf("refill_ticks", DEFAULT.refillTicks)
                        .forGetter(Nest::refillTicks),
                Codec.doubleRange(0, 32).optionalFieldOf("wake_distance", DEFAULT.wakeDistance)
                        .forGetter(Nest::wakeDistance)).apply(i, Nest::new));
    }

    /**
     * What players have against them.
     *
     * @param recordings the most encounters one recorder keeps
     * @param orderHealth share of its health below which a wounded Silent says the words that end them
     * @param driveSeconds seconds of remembering per point of an eye drive's durability
     * @param overloadWear durability an eye drive loses to a discharge
     * @param overloadDamage what that does to the wearer on top
     * @param broadcastRadius blocks a transmitter reaches
     * @param broadcastDamage times damage to Silents inside it
     * @param confessLevels experience levels (memories) a confession takes
     * @param confessShare share of the confessor's paradox instability it takes away
     */
    public record Gear(int recordings, float orderHealth, int driveSeconds,
            int overloadWear, float overloadDamage, double broadcastRadius, float broadcastDamage, int confessLevels,
            double confessShare) {
        static final Gear DEFAULT = new Gear(24, 0.35F, 4, 60, 4, 64, 1.5F, 3, 0.5);
        static final Codec<Gear> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 256).optionalFieldOf("recordings", DEFAULT.recordings).forGetter(Gear::recordings),
                Codec.floatRange(0, 1).optionalFieldOf("order_health", DEFAULT.orderHealth)
                        .forGetter(Gear::orderHealth),
                Codec.intRange(1, 72_000).optionalFieldOf("drive_seconds", DEFAULT.driveSeconds)
                        .forGetter(Gear::driveSeconds),
                Codec.intRange(0, 10_000).optionalFieldOf("overload_wear", DEFAULT.overloadWear)
                        .forGetter(Gear::overloadWear),
                Codec.floatRange(0, 1000).optionalFieldOf("overload_damage", DEFAULT.overloadDamage)
                        .forGetter(Gear::overloadDamage),
                Codec.doubleRange(1, 256).optionalFieldOf("broadcast_radius", DEFAULT.broadcastRadius)
                        .forGetter(Gear::broadcastRadius),
                Codec.floatRange(0, 100).optionalFieldOf("broadcast_damage", DEFAULT.broadcastDamage)
                        .forGetter(Gear::broadcastDamage),
                Codec.intRange(0, 1000).optionalFieldOf("confess_levels", DEFAULT.confessLevels)
                        .forGetter(Gear::confessLevels),
                Codec.doubleRange(0, 1).optionalFieldOf("confess_share", DEFAULT.confessShare)
                        .forGetter(Gear::confessShare)).apply(i, Gear::new));
    }

    /**
     * Stowaways aboard a TARDIS.
     *
     * @param max the most one TARDIS carries
     * @param range blocks from which one notices doors left open
     * @param minDistance nearest one steps out of hiding to a player
     * @param tamperChance chance per stowaway that a landing goes astray
     * @param tamperBlocks how far astray at most
     * @param nestChance chance that astray means towards a nest
     * @param meddleChance chance per stowaway, each 5 seconds with crew aboard, that a control is turned
     * @param meddleWith the controls' actions they turn (a {@code *} at the end stands for anything)
     * @param lairTicks how long they keep one hiding place under the ducts' gratings
     * @param lairHear blocks from which their breathing is heard there
     * @param lairFind blocks from it at which lifting a grating finds one
     */
    public record Aboard(int max, double range, double minDistance, double tamperChance, int tamperBlocks,
            double nestChance, double meddleChance, List<String> meddleWith, int lairTicks, double lairHear,
            double lairFind) {
        static final Aboard DEFAULT = new Aboard(3, 24, 4, 0.15, 160, 0.3, 0.02, List.of("x*", "z*"),
                12_000, 7, 1.5);
        static final Codec<Aboard> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 64).optionalFieldOf("max", DEFAULT.max).forGetter(Aboard::max),
                Codec.doubleRange(1, 64).optionalFieldOf("range", DEFAULT.range).forGetter(Aboard::range),
                Codec.doubleRange(1, 64).optionalFieldOf("min_distance", DEFAULT.minDistance)
                        .forGetter(Aboard::minDistance),
                Codec.doubleRange(0, 1).optionalFieldOf("tamper_chance", DEFAULT.tamperChance)
                        .forGetter(Aboard::tamperChance),
                Codec.intRange(0, 10_000).optionalFieldOf("tamper_blocks", DEFAULT.tamperBlocks)
                        .forGetter(Aboard::tamperBlocks),
                Codec.doubleRange(0, 1).optionalFieldOf("nest_chance", DEFAULT.nestChance)
                        .forGetter(Aboard::nestChance),
                Codec.doubleRange(0, 1).optionalFieldOf("meddle_chance", DEFAULT.meddleChance)
                        .forGetter(Aboard::meddleChance),
                Codec.STRING.listOf().optionalFieldOf("meddle_with", DEFAULT.meddleWith)
                        .forGetter(Aboard::meddleWith),
                Codec.intRange(20, 1_728_000).optionalFieldOf("lair_ticks", DEFAULT.lairTicks)
                        .forGetter(Aboard::lairTicks),
                Codec.doubleRange(0, 64).optionalFieldOf("lair_hear", DEFAULT.lairHear).forGetter(Aboard::lairHear),
                Codec.doubleRange(0, 64).optionalFieldOf("lair_find", DEFAULT.lairFind).forGetter(Aboard::lairFind))
                .apply(i, Aboard::new));

        /** Whether they turn a control with this action. */
        boolean meddles(String action) {
            return meddleWith.stream().anyMatch(m -> m.endsWith("*") ? action.startsWith(m.substring(0, m.length() - 1))
                    : m.equals(action));
        }
    }

    /**
     * The people who serve the Silence.
     *
     * @param attention attention from which a squad may come
     * @param chance chance per check that one does, for a player with evidence
     * @param squad how many come
     * @param minDistance nearest they arrive
     * @param maxDistance furthest they arrive
     * @param guards how many guard a nest
     * @param guardRange blocks from the core inside which guards go for anyone
     * @param range blocks they fire from
     * @param aimTicks the warning before a shot
     * @param cooldown ticks between two shots, a player's too
     * @param damage of a shot
     * @param burnHealth share of health below which a Silent near burns out an agent's drive
     * @param searchHealth share of a player's health at which they search instead of shoot
     * @param driveChance chance that a killed agent's drive is worth keeping
     */
    public record Order(float attention, double chance, int squad, double minDistance,
            double maxDistance, int guards, double guardRange, double range, int aimTicks, int cooldown,
            float damage, float burnHealth, float searchHealth, float driveChance) {
        static final Order DEFAULT = new Order(30, 0.2, 3, 18, 34, 2, 14, 14, 22, 26, 3, 0.4F, 0.35F, 0.35F);
        static final Codec<Order> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 100).optionalFieldOf("attention", DEFAULT.attention)
                        .forGetter(Order::attention),
                Codec.doubleRange(0, 1).optionalFieldOf("chance", DEFAULT.chance)
                        .forGetter(Order::chance),
                Codec.intRange(1, 16).optionalFieldOf("squad", DEFAULT.squad)
                        .forGetter(Order::squad),
                Codec.doubleRange(1, 128).optionalFieldOf("min_distance", DEFAULT.minDistance)
                        .forGetter(Order::minDistance),
                Codec.doubleRange(1, 128).optionalFieldOf("max_distance", DEFAULT.maxDistance)
                        .forGetter(Order::maxDistance),
                Codec.intRange(0, 32).optionalFieldOf("guards", DEFAULT.guards)
                        .forGetter(Order::guards),
                Codec.doubleRange(1, 64).optionalFieldOf("guard_range", DEFAULT.guardRange)
                        .forGetter(Order::guardRange),
                Codec.doubleRange(1, 64).optionalFieldOf("range", DEFAULT.range)
                        .forGetter(Order::range),
                Codec.intRange(1, 1200).optionalFieldOf("aim_ticks", DEFAULT.aimTicks)
                        .forGetter(Order::aimTicks),
                Codec.intRange(0, 12000).optionalFieldOf("cooldown", DEFAULT.cooldown)
                        .forGetter(Order::cooldown),
                Codec.floatRange(0, 1000).optionalFieldOf("damage", DEFAULT.damage)
                        .forGetter(Order::damage),
                Codec.floatRange(0, 1).optionalFieldOf("burn_health", DEFAULT.burnHealth)
                        .forGetter(Order::burnHealth),
                Codec.floatRange(0, 1).optionalFieldOf("search_health", DEFAULT.searchHealth)
                        .forGetter(Order::searchHealth),
                Codec.floatRange(0, 1).optionalFieldOf("drive_chance", DEFAULT.driveChance)
                        .forGetter(Order::driveChance)).apply(i, Order::new));
    }

    /**
     * The Confessor.
     *
     * @param callRange blocks from a filter core inside which a broadcast calls it
     * @param stepTicks ticks unseen until it steps up behind its target
     * @param stepCooldown ticks between two such steps
     * @param calls how many Silents it wants beside it when it calls
     * @param commandRange blocks its command reaches
     * @param commandTicks how long it speaks: look away before it is done
     * @param commandCooldown ticks between two commands
     */
    public record Leader(double callRange, int stepTicks, int stepCooldown, int calls, double commandRange,
            int commandTicks, int commandCooldown) {
        static final Leader DEFAULT = new Leader(24, 30, 80, 3, 24, 40, 240);
        static final Codec<Leader> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(1, 128).optionalFieldOf("call_range", DEFAULT.callRange)
                        .forGetter(Leader::callRange),
                Codec.intRange(1, 12000).optionalFieldOf("step_ticks", DEFAULT.stepTicks)
                        .forGetter(Leader::stepTicks),
                Codec.intRange(0, 12000).optionalFieldOf("step_cooldown", DEFAULT.stepCooldown)
                        .forGetter(Leader::stepCooldown),
                Codec.intRange(0, 16).optionalFieldOf("calls", DEFAULT.calls)
                        .forGetter(Leader::calls),
                Codec.doubleRange(1, 64).optionalFieldOf("command_range", DEFAULT.commandRange)
                        .forGetter(Leader::commandRange),
                Codec.intRange(1, 1200).optionalFieldOf("command_ticks", DEFAULT.commandTicks)
                        .forGetter(Leader::commandTicks),
                Codec.intRange(0, 72000).optionalFieldOf("command_cooldown", DEFAULT.commandCooldown)
                        .forGetter(Leader::commandCooldown)).apply(i, Leader::new));
    }

    /**
     * Their time ship, adrift, passing for the upper floor of a house.
     *
     * @param callRange blocks it calls people from
     * @param callTicks ticks between two calls (a multiple of 10)
     * @param room blocks from the console to the wall of its room
     * @param holdTicks how long it holds whoever touches the controls
     * @param damage each second of that
     * @param answer how many Silents come after it threw somebody off
     * @param homeRange blocks from it within which a bed makes a player one who wants to stay
     * @param rotorTier tier of the time energy in its rotor
     * @param rotorEnergy how much of it
     */
    public record Ship(double callRange, int callTicks, double room, int holdTicks, float damage, int answer,
            double homeRange, int rotorTier, long rotorEnergy) {
        static final Ship DEFAULT = new Ship(28, 400, 5, 60, 4, 2, 256, 3, 20_000);
        static final Codec<Ship> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(1, 128).optionalFieldOf("call_range", DEFAULT.callRange).forGetter(Ship::callRange),
                Codec.intRange(10, 72_000).optionalFieldOf("call_ticks", DEFAULT.callTicks).forGetter(Ship::callTicks),
                Codec.doubleRange(1, 32).optionalFieldOf("room", DEFAULT.room).forGetter(Ship::room),
                Codec.intRange(1, 1200).optionalFieldOf("hold_ticks", DEFAULT.holdTicks).forGetter(Ship::holdTicks),
                Codec.floatRange(0, 1000).optionalFieldOf("damage", DEFAULT.damage).forGetter(Ship::damage),
                Codec.intRange(0, 16).optionalFieldOf("answer", DEFAULT.answer).forGetter(Ship::answer),
                Codec.doubleRange(0, 1_000_000).optionalFieldOf("home_range", DEFAULT.homeRange)
                        .forGetter(Ship::homeRange),
                Codec.intRange(0, 64).optionalFieldOf("rotor_tier", DEFAULT.rotorTier).forGetter(Ship::rotorTier),
                Codec.LONG.optionalFieldOf("rotor_energy", DEFAULT.rotorEnergy).forGetter(Ship::rotorEnergy))
                .apply(i, Ship::new));
    }

    /**
     * Agents of the Order who live in a town (a Ring Realms colony) as one of its people.
     *
     * @param attention a player's attention from which one may be planted in a town they visit
     * @param chance for it at each check
     * @param range blocks from a player to the middle of a town they count as being in
     * @param people how many have to live there
     * @param max how many agents a town has at most
     * @param watchRange blocks from which one sees recordings or photographs on a player
     * @param watchTicks how long it stares before it drops its cover
     * @param alert blocks in which others drop theirs with it
     * @param reports attention a player gains at each check while one is near
     * @param keys what is copied from a townsperson's saved data to look like them
     */
    public record Cover(float attention, double chance, double range, int people, int max, double watchRange,
            int watchTicks, double alert, float reports, List<String> keys) {
        static final Cover DEFAULT = new Cover(15, 0.1, 64, 4, 1, 9, 100, 32, 0.5F, List.of("Skin", "Slim", "ArmorItems"));
        static final Codec<Cover> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 100).optionalFieldOf("attention", DEFAULT.attention).forGetter(Cover::attention),
                Codec.doubleRange(0, 1).optionalFieldOf("chance", DEFAULT.chance).forGetter(Cover::chance),
                Codec.doubleRange(1, 128).optionalFieldOf("range", DEFAULT.range).forGetter(Cover::range),
                Codec.intRange(1, 1000).optionalFieldOf("people", DEFAULT.people).forGetter(Cover::people),
                Codec.intRange(0, 64).optionalFieldOf("max", DEFAULT.max).forGetter(Cover::max),
                Codec.doubleRange(1, 64).optionalFieldOf("watch_range", DEFAULT.watchRange)
                        .forGetter(Cover::watchRange),
                Codec.intRange(1, 72_000).optionalFieldOf("watch_ticks", DEFAULT.watchTicks)
                        .forGetter(Cover::watchTicks),
                Codec.doubleRange(0, 128).optionalFieldOf("alert", DEFAULT.alert).forGetter(Cover::alert),
                Codec.floatRange(0, 100).optionalFieldOf("reports", DEFAULT.reports).forGetter(Cover::reports),
                Codec.STRING.listOf().optionalFieldOf("keys", DEFAULT.keys).forGetter(Cover::keys))
                .apply(i, Cover::new));
    }

    /**
     * Coming round somewhere else after looking at one ({@link LostTime}, {@link WakeSpots}).
     *
     * @param enabled whether it happens at all; if not, looking away is what makes people forget
     * @param glimpseTicks how long one can be looked at before everything goes dark
     * @param darkTicks how long that lasts
     * @param minDistance nearest place to come round, if there is one that far
     * @param maxDistance furthest
     * @param search how many places the search walks over
     * @param apart blocks round the place without a monster
     * @param lost what the time costs
     * @param weights what makes a place likely
     * @param spare share of health a fight nobody remembers leaves at least
     * @param whisperChance chance that a calm one near by plants a suggestion meanwhile
     * @param thoughtChance chance of a puzzled thought on coming round
     */
    public record Wake(boolean enabled, int glimpseTicks, int darkTicks, double minDistance, double maxDistance,
            int search, double apart, Lost lost, Weights weights, float spare, double whisperChance,
            double thoughtChance) {
        /**
         * What the time costs.
         *
         * @param min least time lost, in ticks
         * @param max most
         * @param clockForAll whether the world's clock moves on with other players online too
         * @param foodTicks lost ticks that cost one point of food
         * @param foodFloor food that is always left
         */
        public record Lost(int min, int max, boolean clockForAll, int foodTicks, int foodFloor) {
            static final Lost DEFAULT = new Lost(600, 2400, false, 600, 7);
            static final Codec<Lost> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.intRange(0, 1_728_000).optionalFieldOf("min", DEFAULT.min).forGetter(Lost::min),
                    Codec.intRange(0, 1_728_000).optionalFieldOf("max", DEFAULT.max).forGetter(Lost::max),
                    Codec.BOOL.optionalFieldOf("clock_for_all", DEFAULT.clockForAll).forGetter(Lost::clockForAll),
                    Codec.intRange(1, 1_728_000).optionalFieldOf("food_ticks", DEFAULT.foodTicks)
                            .forGetter(Lost::foodTicks),
                    Codec.intRange(0, 20).optionalFieldOf("food_floor", DEFAULT.foodFloor).forGetter(Lost::foodFloor))
                    .apply(i, Lost::new));
        }

        /**
         * What makes a place likely.
         *
         * @param stops in front of something people stand at (block tag {@code silence/stops_at})
         * @param familiar where they were a few minutes ago
         * @param ahead on along their way (as much against one behind them)
         * @param shelter under a roof if they were under one, under the sky if they weren't
         * @param light in the light
         * @param chance luck
         */
        public record Weights(double stops, double familiar, double ahead, double shelter, double light,
                double chance) {
            static final Weights DEFAULT = new Weights(2.5, 1.2, 0.8, 1.5, 1, 1.5);
            private static final Codec<Double> WEIGHT = Codec.doubleRange(-100, 100);
            static final Codec<Weights> CODEC = RecordCodecBuilder.create(i -> i.group(
                    WEIGHT.optionalFieldOf("stops", DEFAULT.stops).forGetter(Weights::stops),
                    WEIGHT.optionalFieldOf("familiar", DEFAULT.familiar).forGetter(Weights::familiar),
                    WEIGHT.optionalFieldOf("ahead", DEFAULT.ahead).forGetter(Weights::ahead),
                    WEIGHT.optionalFieldOf("shelter", DEFAULT.shelter).forGetter(Weights::shelter),
                    WEIGHT.optionalFieldOf("light", DEFAULT.light).forGetter(Weights::light),
                    WEIGHT.optionalFieldOf("chance", DEFAULT.chance).forGetter(Weights::chance))
                    .apply(i, Weights::new));
        }

        static final Wake DEFAULT = new Wake(true, 6, 50, 12, 36, 6000, 8, Lost.DEFAULT, Weights.DEFAULT, 0.35F, 0.6,
                0.5);
        static final Codec<Wake> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(Wake::enabled),
                Codec.intRange(0, 1200).optionalFieldOf("glimpse_ticks", DEFAULT.glimpseTicks)
                        .forGetter(Wake::glimpseTicks),
                Codec.intRange(1, 1200).optionalFieldOf("dark_ticks", DEFAULT.darkTicks).forGetter(Wake::darkTicks),
                Codec.doubleRange(3, 128).optionalFieldOf("min_distance", DEFAULT.minDistance)
                        .forGetter(Wake::minDistance),
                Codec.doubleRange(3, 128).optionalFieldOf("max_distance", DEFAULT.maxDistance)
                        .forGetter(Wake::maxDistance),
                Codec.intRange(1, 100_000).optionalFieldOf("search", DEFAULT.search).forGetter(Wake::search),
                Codec.doubleRange(0, 64).optionalFieldOf("apart", DEFAULT.apart).forGetter(Wake::apart),
                Lost.CODEC.optionalFieldOf("lost", DEFAULT.lost).forGetter(Wake::lost),
                Weights.CODEC.optionalFieldOf("weights", DEFAULT.weights).forGetter(Wake::weights),
                Codec.floatRange(0, 1).optionalFieldOf("spare", DEFAULT.spare).forGetter(Wake::spare),
                Codec.doubleRange(0, 1).optionalFieldOf("whisper_chance", DEFAULT.whisperChance)
                        .forGetter(Wake::whisperChance),
                Codec.doubleRange(0, 1).optionalFieldOf("thought_chance", DEFAULT.thoughtChance)
                        .forGetter(Wake::thoughtChance)).apply(i, Wake::new));
    }

    /**
     * The trap camera and its photographs.
     *
     * @param range blocks it sees
     * @param angle degrees to either side of where it points
     * @param film sheets of paper it holds
     */
    public record Camera(double range, double angle, int film) {
        static final Camera DEFAULT = new Camera(10, 35, 8);
        static final Codec<Camera> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(1, 64).optionalFieldOf("range", DEFAULT.range).forGetter(Camera::range),
                Codec.doubleRange(1, 90).optionalFieldOf("angle", DEFAULT.angle).forGetter(Camera::angle),
                Codec.intRange(1, 64).optionalFieldOf("film", DEFAULT.film).forGetter(Camera::film))
                .apply(i, Camera::new));
    }

    public static final SilenceTuning DEFAULT = new SilenceTuning(Sight.DEFAULT, Whisper.DEFAULT, Discharge.DEFAULT,
            Stalk.DEFAULT, Haunt.DEFAULT, Nest.DEFAULT, Gear.DEFAULT, Aboard.DEFAULT, Order.DEFAULT,
            Leader.DEFAULT, Ship.DEFAULT, Cover.DEFAULT, Wake.DEFAULT, Camera.DEFAULT);

    public static final Codec<SilenceTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Sight.CODEC.optionalFieldOf("sight", Sight.DEFAULT).forGetter(SilenceTuning::sight),
            Whisper.CODEC.optionalFieldOf("whisper", Whisper.DEFAULT).forGetter(SilenceTuning::whisper),
            Discharge.CODEC.optionalFieldOf("discharge", Discharge.DEFAULT).forGetter(SilenceTuning::discharge),
            Stalk.CODEC.optionalFieldOf("stalk", Stalk.DEFAULT).forGetter(SilenceTuning::stalk),
            Haunt.CODEC.optionalFieldOf("haunt", Haunt.DEFAULT).forGetter(SilenceTuning::haunt),
            Nest.CODEC.optionalFieldOf("nest", Nest.DEFAULT).forGetter(SilenceTuning::nest),
            Gear.CODEC.optionalFieldOf("gear", Gear.DEFAULT).forGetter(SilenceTuning::gear),
            Aboard.CODEC.optionalFieldOf("aboard", Aboard.DEFAULT).forGetter(SilenceTuning::aboard),
            Order.CODEC.optionalFieldOf("order", Order.DEFAULT).forGetter(SilenceTuning::order),
            Leader.CODEC.optionalFieldOf("confessor", Leader.DEFAULT).forGetter(SilenceTuning::confessor),
            Ship.CODEC.optionalFieldOf("ship", Ship.DEFAULT).forGetter(SilenceTuning::ship),
            Cover.CODEC.optionalFieldOf("cover", Cover.DEFAULT).forGetter(SilenceTuning::cover),
            Wake.CODEC.optionalFieldOf("wake", Wake.DEFAULT).forGetter(SilenceTuning::wake),
            Camera.CODEC.optionalFieldOf("camera", Camera.DEFAULT).forGetter(SilenceTuning::camera))
            .apply(i, SilenceTuning::new));

    private static final CodecJsonLoader<SilenceTuning> LOADER = new CodecJsonLoader<>("tardis/silence", CODEC);

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static SilenceTuning get() {
        SilenceTuning t = LOADER.entries().get(TardisRB.id("settings"));
        return t != null ? t : LOADER.entries().values().stream().reduce((a, b) -> b).orElse(DEFAULT);
    }
}
