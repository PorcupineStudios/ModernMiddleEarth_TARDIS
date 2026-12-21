package com.porcupinestudios.ringbearer.api.rig;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A procedurally animated creature body: {@code data/<ns>/rig/<name>.json}, reloaded with {@code /reload} and sent
 * to clients. It holds the skeleton and its boxes (model pixels, as Blockbench and LOTR's models: y down, ground at
 * y 24, the head towards -z; bone pivots absolute, cube origins relative to their bone's pivot), which bones are legs,
 * how they step, what sways and lags, and the hitbox parts. See {@code docs/rig.md}.
 *
 * @param npcTypes the NPC types that use this body (their spawns become rigged creatures)
 * @param texture texture size in pixels (the NPC type's skins are drawn on it)
 * @param scale size against the model's pixels (1 = 16 pixels a block)
 * @param scaleState an NPC state value the size is multiplied by (a spider's {@code getSpiderScaleAmount})
 * @param bones the skeleton, parents before children
 * @param body the bone the body tilt and lift move (usually the root; empty = all root bones)
 * @param look the bone that turns to where the creature looks
 * @param legs legs placed by IK on the ground
 * @param gait how legs step and the body follows them
 * @param sways idle and walking motion of single bones (breathing, ears, abdomen)
 * @param chains bone chains that lag behind turns (necks, tails, trunks)
 * @param parts hitboxes that follow bones
 * @param hide what the creature turns into while it hides (empty = it can't)
 * @param seat how it sits down on a seat and gets up again (empty = it can't sit)
 * @param actions keyframed moves its behaviour plays by name (a boss's attacks), see {@link Action}
 * @param flinch how a part's bone recoils when that part is hit (empty = it doesn't)
 */
public record RigDef(List<String> npcTypes, List<Integer> texture, float scale, Optional<String> scaleState,
        Map<String, Bone> bones, Optional<String> body, Optional<String> look, List<Leg> legs, Gait gait,
        List<Sway> sways, List<Chain> chains, List<Part> parts, Optional<Hide> hide, Optional<Seat> seat,
        Map<String, Action> actions, Optional<Flinch> flinch, Map<String, Stance> stances) {

    /** Three numbers. In its own holder so the nested codecs never wait on this record's class init. */
    private static final class V {
        static final Codec<List<Float>> VEC = Codec.FLOAT.listOf().validate(l -> l.size() == 3
                ? com.mojang.serialization.DataResult.success(l)
                : com.mojang.serialization.DataResult.error(() -> "need 3 numbers, got " + l.size()));
    }

    /**
     * One box of a bone, as LOTR's and Blockbench's Java models: origin relative to the bone pivot.
     *
     * @param block a block whose texture tiles this box at real block size (a stone giant's stone) instead of the
     *        skin at {@code uv}; it is also the block this part becomes when the creature hides
     */
    public record Cube(List<Integer> uv, List<Float> origin, List<Float> size, float inflate, boolean mirror,
            Optional<String> block) {
        public static final Codec<Cube> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.listOf().optionalFieldOf("uv", List.of(0, 0)).forGetter(Cube::uv),
                V.VEC.fieldOf("origin").forGetter(Cube::origin),
                V.VEC.fieldOf("size").forGetter(Cube::size),
                Codec.FLOAT.optionalFieldOf("inflate", 0f).forGetter(Cube::inflate),
                Codec.BOOL.optionalFieldOf("mirror", false).forGetter(Cube::mirror),
                Codec.STRING.optionalFieldOf("block").forGetter(Cube::block))
                .apply(i, Cube::new));
    }

    /**
     * A bone.
     *
     * @param parent its parent bone; empty for a root
     * @param pivot absolute pivot in model pixels
     * @param rotation rest rotation in degrees (x, y, z; applied z, y, x as Minecraft does)
     * @param carry how it is held while the creature goes about (degrees on top of the rest rotation, as an action's
     *        key): a mantis's claws carried up off the ground. Actions play from the rest rotation; the carry eases
     *        out as one begins and back in as it ends, and goes while it hides or sits
     */
    public record Bone(Optional<String> parent, List<Float> pivot, List<Float> rotation, List<Cube> cubes,
            List<Float> carry) {
        public static final Codec<Bone> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("parent").forGetter(Bone::parent),
                V.VEC.fieldOf("pivot").forGetter(Bone::pivot),
                V.VEC.optionalFieldOf("rotation", List.of(0f, 0f, 0f)).forGetter(Bone::rotation),
                Cube.CODEC.listOf().optionalFieldOf("cubes", List.of()).forGetter(Bone::cubes),
                V.VEC.optionalFieldOf("carry", List.of(0f, 0f, 0f)).forGetter(Bone::carry))
                .apply(i, Bone::new));

        public Bone(Optional<String> parent, List<Float> pivot, List<Float> rotation, List<Cube> cubes) {
            this(parent, pivot, rotation, cubes, List.of(0f, 0f, 0f));
        }
    }

    /**
     * A two-bone leg: hip at {@code upper}'s pivot, knee at {@code lower}'s pivot, the foot tip at {@code foot}.
     *
     * @param foot the foot tip at rest, absolute model pixels (on the ground: y 24 for a creature standing at rest)
     * @param group legs of one group step together; groups take turns
     * @param bend which way the knee points when the leg is straight at rest (model pixels direction); empty = the
     *        way the rest pose already bends
     * @param spread where the foot plants, as a multiple of the hip-to-foot distance across the ground at rest (1.4 =
     *        feet set wider than the model's rest pose, knees rising higher)
     * @param brace whether it plants on a wall beside the body when one is within the gait's {@code brace} reach
     *        (a chasmfiend's legs up on the chasm sides), instead of on the ground
     * @param phase where in the gait cycle (0..1) this leg starts its swing; empty = its group's turn (groups in number
     *        order, evenly spaced: with four groups 0, 0.25, 0.5, 0.75, so number a quadruped's legs in the order they
     *        lift, e.g. a lateral-sequence walk left hind, left fore, right hind, right fore)
     */
    public record Leg(String upper, String lower, List<Float> foot, int group, Optional<List<Float>> bend,
            float spread, boolean brace, Optional<Float> phase, Optional<List<Float>> tuck) {
        public static final Codec<Leg> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("upper").forGetter(Leg::upper),
                Codec.STRING.fieldOf("lower").forGetter(Leg::lower),
                V.VEC.fieldOf("foot").forGetter(Leg::foot),
                Codec.INT.optionalFieldOf("group", 0).forGetter(Leg::group),
                V.VEC.optionalFieldOf("bend").forGetter(Leg::bend),
                Codec.FLOAT.optionalFieldOf("spread", 1f).forGetter(Leg::spread),
                Codec.BOOL.optionalFieldOf("brace", false).forGetter(Leg::brace),
                Codec.FLOAT.optionalFieldOf("phase").forGetter(Leg::phase),
                V.VEC.optionalFieldOf("tuck").forGetter(Leg::tuck))
                .apply(i, Leg::new));

        /** A leg with no tuck spot (it tucks as a stump does when a stance lifts it). */
        public Leg(String upper, String lower, List<Float> foot, int group, Optional<List<Float>> bend, float spread,
                boolean brace, Optional<Float> phase) {
            this(upper, lower, foot, group, bend, spread, brace, phase, Optional.empty());
        }
    }

    /**
     * A way of standing ({@link RigDriver#setStance}): the legs it lifts off the ground (by their upper bone) stop
     * walking and hold their foot at the leg's {@code tuck} spot (model pixels, absolute at rest; without one, tucked
     * as a stump is), and {@code pose} turns bones on top of everything else, eased in and out over {@code ticks}. A
     * whitespine walks upright on its hind legs with its four forelimbs held up (a stance) and drops onto all six
     * (another stance, {@code move}d lower) to run. {@code move} shifts the body (model pixels, y down, like an action
     * key's), the planted feet staying put.
     */
    public record Stance(List<String> lifted, Map<String, List<Float>> pose, int ticks, List<Float> move) {
        public static final Codec<Stance> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().optionalFieldOf("lifted", List.of()).forGetter(Stance::lifted),
                Codec.unboundedMap(Codec.STRING, V.VEC).optionalFieldOf("pose", Map.of()).forGetter(Stance::pose),
                Codec.INT.optionalFieldOf("ticks", 10).forGetter(Stance::ticks),
                V.VEC.optionalFieldOf("move", List.of(0f, 0f, 0f)).forGetter(Stance::move))
                .apply(i, Stance::new));
    }

    /** The fields past the sixteen one record codec can take. */
    private record Tail(Optional<Flinch> flinch, Map<String, Stance> stances) {
        static final com.mojang.serialization.MapCodec<Tail> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Flinch.CODEC.optionalFieldOf("flinch").forGetter(Tail::flinch),
                Codec.unboundedMap(Codec.STRING, Stance.CODEC).optionalFieldOf("stances", Map.of())
                        .forGetter(Tail::stances))
                .apply(i, Tail::new));
    }

    /** A rig with no stances. */
    public RigDef(List<String> npcTypes, List<Integer> texture, float scale, Optional<String> scaleState,
            Map<String, Bone> bones, Optional<String> body, Optional<String> look, List<Leg> legs, Gait gait,
            List<Sway> sways, List<Chain> chains, List<Part> parts, Optional<Hide> hide, Optional<Seat> seat,
            Map<String, Action> actions, Optional<Flinch> flinch) {
        this(npcTypes, texture, scale, scaleState, bones, body, look, legs, gait, sways, chains, parts, hide, seat,
                actions, flinch, Map.of());
    }

    /**
     * Stepping and body numbers, in blocks at scale 1 (they grow with the creature).
     *
     * @param stepDistance a planted foot steps once its spot has moved this far away
     * @param stepTicks how long a step takes at walking speed
     * @param stepHeight how high a foot lifts mid-step
     * @param lead how many ticks of movement a step lands ahead, so feet land in front instead of trailing
     * @param reachUp how far above the hip line a foot may find ground (climbing a step)
     * @param reachDown how far below the feet a foot searches for ground
     * @param maxTilt the most the body pitches or rolls to fit its feet, degrees
     * @param bodySpring how fast body height and tilt follow the feet (0..1 per tick)
     * @param heavy camera shake and dust on each footfall (0 = none; 1 = a mumak)
     * @param stomp damage to small creatures under a landing foot (0 = none)
     * @param overlap how far through its step a group must be before the next group may lift (1 = never two groups
     *        off the ground at once; 0.5 = an elephant's overlapping walk)
     * @param brace how far out from the hip a {@link Leg#brace} leg reaches for a wall (0 = never)
     * @param braceRise how high on the wall it plants, per block out from the hip (0.3 = a little above the hip line)
     * @param braceLift how much higher the body rides with every leg braced (blocks at scale 1; a share of it for some;
     *        negative sinks it, as a chasmfiend hangs low between the walls)
     * @param climbTilt from this body pitch up (degrees, set by {@link RigHost#rigTilt}) every leg reaches ahead for the
     *        wall the body is climbing instead of the ground (0 = never)
     */
    public record Gait(float stepDistance, int stepTicks, float stepHeight, float lead, float reachUp,
            float reachDown, float maxTilt, float bodySpring, float heavy, float stomp, float overlap, float brace,
            float braceRise, float braceLift, float climbTilt, Motion motion) {
        public static final Gait DEFAULT = new Gait(0.6f, 5, 0.25f, 3f, 0.6f, 1.2f, 20f, 0.35f, 0f, 0f, 1f, 0f, 0.3f,
                0f, 0f, Motion.DEFAULT);
        public static final Codec<Gait> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("step_distance", DEFAULT.stepDistance).forGetter(Gait::stepDistance),
                Codec.INT.optionalFieldOf("step_ticks", DEFAULT.stepTicks).forGetter(Gait::stepTicks),
                Codec.FLOAT.optionalFieldOf("step_height", DEFAULT.stepHeight).forGetter(Gait::stepHeight),
                Codec.FLOAT.optionalFieldOf("lead", DEFAULT.lead).forGetter(Gait::lead),
                Codec.FLOAT.optionalFieldOf("reach_up", DEFAULT.reachUp).forGetter(Gait::reachUp),
                Codec.FLOAT.optionalFieldOf("reach_down", DEFAULT.reachDown).forGetter(Gait::reachDown),
                Codec.FLOAT.optionalFieldOf("max_tilt", DEFAULT.maxTilt).forGetter(Gait::maxTilt),
                Codec.FLOAT.optionalFieldOf("body_spring", DEFAULT.bodySpring).forGetter(Gait::bodySpring),
                Codec.FLOAT.optionalFieldOf("heavy", DEFAULT.heavy).forGetter(Gait::heavy),
                Codec.FLOAT.optionalFieldOf("stomp", DEFAULT.stomp).forGetter(Gait::stomp),
                Codec.FLOAT.optionalFieldOf("overlap", DEFAULT.overlap).forGetter(Gait::overlap),
                Codec.FLOAT.optionalFieldOf("brace", DEFAULT.brace).forGetter(Gait::brace),
                Codec.FLOAT.optionalFieldOf("brace_rise", DEFAULT.braceRise).forGetter(Gait::braceRise),
                Codec.FLOAT.optionalFieldOf("brace_lift", DEFAULT.braceLift).forGetter(Gait::braceLift),
                Codec.FLOAT.optionalFieldOf("climb_tilt", DEFAULT.climbTilt).forGetter(Gait::climbTilt),
                Motion.MAP_CODEC.forGetter(Gait::motion))
                .apply(i, Gait::new));
    }

    /**
     * The gait cycle and the body's spring (2026-12-18), read from the same {@code gait} object as {@link Gait}. The legs
     * follow one cycle driven by the distance walked (David Rosen's procedural gait, GDC 2014), each leg's swing
     * starting at its phase; each foot lands half a stance ahead of its rest spot (Raibert's foot placement); the body's
     * height and tilt follow the planted feet by second-order dynamics ({@link SecondOrder}). See {@code api/docs/rigs.md}.
     *
     * @param duty the share of the cycle each foot stands on the ground (0.5 a trot or a biped's walk, 0.65 to 0.75 a
     *        heavy walk with three feet down); 0 = from the groups and {@code overlap}: 1 - min(0.5, 1 / (groups x overlap))
     * @param bodyFrequency how fast the body follows its feet, Hz (0 = from {@code body_spring})
     * @param bodyDamping the body's damping: under 1 it overshoots a little and settles (a heavy body), 1 or more it
     *        never overshoots
     * @param bodyResponse how it starts: 0 eases in, over 1 anticipates, under 0 sags the wrong way first
     * @param wallGap climbing ({@code climb_tilt}), how far its spine (the tilt centre and the joints of chains with
     *        {@code clear}) keeps from the wall, rig blocks: the body is held off the rock by as much as it takes, so it
     *        doesn't sink into the wall it climbs (0 = not held off)
     * @param wallSplay climbing, how far out to the side each foot grips the wall, times its rest spot's distance from
     *        the midline (1 = as on the ground; over 1 the legs splay out like a climbing insect's)
     * @param wallHip climbing, how high off the body's plane each foot's hold is sought, times the hip's height (1 = as
     *        on the ground; under 1 the body hugs the rock with its knees up)
     * @param wallFan climbing, how far the feet fan out along the body from its tilt centre, times the rest spots'
     *        (1 = as on the ground; over 1 the front feet reach ahead up the wall and the back ones push from behind)
     * @param neighbourWait walking, a leg that is due to lift waits while the leg in front of or behind it on the same
     *        side is in the air (as Cymaera's procedural spider does), unless it has been left this many steps behind
     *        (0 = never waits); for many-legged bodies whose neighbouring legs otherwise swing through each other
     * @param lossShift with legs lost (cut off), how far the body moves over to the side that still has them, rig
     *        blocks for each leg more lost on one side than the other: its weight over the legs it has left
     * @param lossSpread with a leg lost, how far its neighbours on that side reach toward the gap it left, as a share of
     *        the way to its rest spot: they share its load
     * @param lossLimp with legs lost, how far the weak side drops (degrees of roll) while a leg on it is in the air,
     *        for each leg more lost on that side: the limp
     * @param fallReach falling, how far each free foot reaches down under its hip, times the leg's length (0 = the
     *        feet stay where they last stood until the body lands): legs out for the ground, as a falling animal's
     * @param landGive landing from a fall, how much of its speed the body gives at the hips before it stops, a share:
     *        the legs bend and take the weight, then push it back up (0 = it stops dead)
     * @param climbSurge climbing, how far the body sags back down its wall while more of its feet than usual are off
     *        the rock, and pulls up past where it was once they grip again: rig blocks for a share of 1 more of its
     *        legs in the air than its average (0 = it glides up at an even speed)
     */
    public record Motion(float duty, float bodyFrequency, float bodyDamping, float bodyResponse, float wallGap,
            float wallSplay, float wallHip, float wallFan, float neighbourWait, float lossShift, float lossSpread,
            float lossLimp, float fallReach, float landGive, float climbSurge) {
        public static final Motion DEFAULT = new Motion(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);

        public Motion(float duty, float bodyFrequency, float bodyDamping, float bodyResponse) {
            this(duty, bodyFrequency, bodyDamping, bodyResponse, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f);
        }

        public static final com.mojang.serialization.MapCodec<Motion> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.FLOAT.optionalFieldOf("duty", DEFAULT.duty).forGetter(Motion::duty),
                Codec.FLOAT.optionalFieldOf("body_frequency", DEFAULT.bodyFrequency).forGetter(Motion::bodyFrequency),
                Codec.FLOAT.optionalFieldOf("body_damping", DEFAULT.bodyDamping).forGetter(Motion::bodyDamping),
                Codec.FLOAT.optionalFieldOf("body_response", DEFAULT.bodyResponse).forGetter(Motion::bodyResponse),
                Codec.FLOAT.optionalFieldOf("wall_gap", DEFAULT.wallGap).forGetter(Motion::wallGap),
                Codec.FLOAT.optionalFieldOf("wall_splay", DEFAULT.wallSplay).forGetter(Motion::wallSplay),
                Codec.FLOAT.optionalFieldOf("wall_hip", DEFAULT.wallHip).forGetter(Motion::wallHip),
                Codec.FLOAT.optionalFieldOf("wall_fan", DEFAULT.wallFan).forGetter(Motion::wallFan),
                Codec.FLOAT.optionalFieldOf("neighbour_wait", DEFAULT.neighbourWait).forGetter(Motion::neighbourWait),
                Codec.FLOAT.optionalFieldOf("loss_shift", DEFAULT.lossShift).forGetter(Motion::lossShift),
                Codec.FLOAT.optionalFieldOf("loss_spread", DEFAULT.lossSpread).forGetter(Motion::lossSpread),
                Codec.FLOAT.optionalFieldOf("loss_limp", DEFAULT.lossLimp).forGetter(Motion::lossLimp),
                Codec.FLOAT.optionalFieldOf("fall_reach", DEFAULT.fallReach).forGetter(Motion::fallReach),
                Codec.FLOAT.optionalFieldOf("land_give", DEFAULT.landGive).forGetter(Motion::landGive),
                Codec.FLOAT.optionalFieldOf("climb_surge", DEFAULT.climbSurge).forGetter(Motion::climbSurge))
                .apply(i, Motion::new));
    }

    /**
     * A bone rocking on one axis: {@code amount} degrees, {@code speed} radians a tick, times {@code walk} more while
     * walking at full speed.
     */
    public record Sway(String bone, String axis, float amount, float speed, float phase, float walk) {
        public static final Codec<Sway> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("bone").forGetter(Sway::bone),
                Codec.STRING.optionalFieldOf("axis", "x").forGetter(Sway::axis),
                Codec.FLOAT.optionalFieldOf("amount", 3f).forGetter(Sway::amount),
                Codec.FLOAT.optionalFieldOf("speed", 0.08f).forGetter(Sway::speed),
                Codec.FLOAT.optionalFieldOf("phase", 0f).forGetter(Sway::phase),
                Codec.FLOAT.optionalFieldOf("walk", 1f).forGetter(Sway::walk))
                .apply(i, Sway::new));
    }

    /**
     * Bones that swing behind the body when it turns and settle back on a spring: each bone takes {@code drag} of the
     * turn and returns {@code stiffness} of its bend a tick. {@code droop} degrees of pitch per bone while walking.
     * {@code wobble} (0..1, default 0) makes it a real spring with momentum: it overshoots and swings back before it
     * settles, more the higher (a tail, antennae, an ent's branches). {@code bounce} (degrees per block a tick of the
     * body's rise or fall) pitches the chain against the body's up and down, on the same spring: a tail that lags each
     * heavy step, a dragon's neck that dips as it lands. {@code clear} (blocks) bends it out of the rock, {@code follow}
     * (0..1) lays it along the path it took, and {@code hug} (blocks, with {@code clear}) bends it back toward the
     * ground when the ground falls away more than that below a joint: a front that curls over a cliff's top.
     * {@code conform} (0..1, with {@code clear}) bends each joint, up or down, so the joint after it keeps its rest
     * height over the ground under it: a long body that flexes over the bumps and steps it walks across.
     * {@code anticipate} (blocks at scale 1, with {@code clear}) is how far ahead of itself a chain that leads (a neck,
     * a forebody) looks while it walks: it rears back before the rock that rises ahead and curls forward before the top
     * it is about to go over, instead of reacting once it is there.
     */
    public record Chain(List<String> bones, float drag, float stiffness, float droop, float wobble, float bounce,
            float clear, float follow, float hug, float conform, float anticipate) {
        /** A chain that doesn't keep clear of rock nor follow the path. */
        public Chain(List<String> bones, float drag, float stiffness, float droop, float wobble, float bounce) {
            this(bones, drag, stiffness, droop, wobble, bounce, 0f, 0f, 0f, 0f, 0f);
        }

        public static final Codec<Chain> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().fieldOf("bones").forGetter(Chain::bones),
                Codec.FLOAT.optionalFieldOf("drag", 0.4f).forGetter(Chain::drag),
                Codec.FLOAT.optionalFieldOf("stiffness", 0.15f).forGetter(Chain::stiffness),
                Codec.FLOAT.optionalFieldOf("droop", 0f).forGetter(Chain::droop),
                Codec.FLOAT.optionalFieldOf("wobble", 0f).forGetter(Chain::wobble),
                Codec.FLOAT.optionalFieldOf("bounce", 0f).forGetter(Chain::bounce),
                Codec.FLOAT.optionalFieldOf("clear", 0f).forGetter(Chain::clear),
                Codec.FLOAT.optionalFieldOf("follow", 0f).forGetter(Chain::follow),
                Codec.FLOAT.optionalFieldOf("hug", 0f).forGetter(Chain::hug),
                Codec.FLOAT.optionalFieldOf("conform", 0f).forGetter(Chain::conform),
                Codec.FLOAT.optionalFieldOf("anticipate", 0f).forGetter(Chain::anticipate))
                .apply(i, Chain::new));
    }

    /**
     * A hitbox on a bone: centred on {@code center} (absolute model pixels at rest), {@code width} x {@code height}
     * blocks at scale 1, {@code damage} times the hit's damage reaches the creature, {@code solid} ones can be stood on.
     */
    public record Part(String name, String bone, List<Float> center, float width, float height, float damage,
            boolean solid) {
        public static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Part::name),
                Codec.STRING.fieldOf("bone").forGetter(Part::bone),
                V.VEC.fieldOf("center").forGetter(Part::center),
                Codec.FLOAT.fieldOf("width").forGetter(Part::width),
                Codec.FLOAT.fieldOf("height").forGetter(Part::height),
                Codec.FLOAT.optionalFieldOf("damage", 1f).forGetter(Part::damage),
                Codec.BOOL.optionalFieldOf("solid", false).forGetter(Part::solid))
                .apply(i, Part::new));
    }

    /**
     * Hiding as blocks (stone giants, as huorns hide as trees). With nothing to fight it settles: over {@code ticks}
     * it sinks {@code drop} model pixels and turns its bones to {@code pose} (degrees, like a bone's rotation; the legs
     * kneel by IK), then becomes blocks on the grid. The blocks are its own boxes in that pose, filled into whole blocks
     * ({@code RigVoxels}), each of its box's {@code block} or else {@code block}; {@code blocks} (offsets from its feet)
     * replaces them when given (a fourth number in a cell picks block n of {@code palette}, 0 or none = {@code block}).
     * It wakes the same way back when a target comes within {@code wake} blocks or it is hurt,
     * and hides again after {@code settle} ticks with nothing to fight.
     */
    public record Hide(String block, List<List<Integer>> blocks, float wake, int settle, int ticks, float drop,
            Map<String, List<Float>> pose, List<String> palette) {
        public static final Codec<Hide> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("block", "minecraft:stone").forGetter(Hide::block),
                Codec.INT.listOf().listOf().optionalFieldOf("blocks", List.of()).forGetter(Hide::blocks),
                Codec.FLOAT.optionalFieldOf("wake", 6f).forGetter(Hide::wake),
                Codec.INT.optionalFieldOf("settle", 100).forGetter(Hide::settle),
                Codec.INT.optionalFieldOf("ticks", 40).forGetter(Hide::ticks),
                Codec.FLOAT.optionalFieldOf("drop", 0f).forGetter(Hide::drop),
                Codec.unboundedMap(Codec.STRING, V.VEC).optionalFieldOf("pose", Map.of()).forGetter(Hide::pose),
                Codec.STRING.listOf().optionalFieldOf("palette", List.of()).forGetter(Hide::palette))
                .apply(i, Hide::new));
    }

    /**
     * Sitting on a seat (the Goblin King on his throne). The creature stands in front of the seat, its feet planted;
     * over {@code ticks} its body moves {@code back} model pixels and sinks {@code drop} onto the seat while its bones
     * turn to {@code pose} (degrees, like a bone's rotation). Its feet move by {@code feet} (model pixels from where
     * they stand: x away from the middle, z forward when negative; zero keeps them planted) onto whatever ground is
     * within {@code reach} blocks under it; the legs bend by IK. On the way it leans into {@code rise} (a heavy body
     * leans forward over its feet before it lifts off the seat, and keeps leaning until it is down), peaking near the
     * seated end and gone at either end. Getting up is the same played back: lean, lift and come forward, straighten.
     */
    public record Seat(int ticks, float drop, float back, List<Float> feet, float reach, Map<String, List<Float>> pose,
            Map<String, List<Float>> rise) {
        public static final Codec<Seat> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("ticks", 40).forGetter(Seat::ticks),
                Codec.FLOAT.optionalFieldOf("drop", 0f).forGetter(Seat::drop),
                Codec.FLOAT.optionalFieldOf("back", 0f).forGetter(Seat::back),
                V.VEC.optionalFieldOf("feet", List.of(0f, 0f, 0f)).forGetter(Seat::feet),
                Codec.FLOAT.optionalFieldOf("reach", 1f).forGetter(Seat::reach),
                Codec.unboundedMap(Codec.STRING, V.VEC).optionalFieldOf("pose", Map.of()).forGetter(Seat::pose),
                Codec.unboundedMap(Codec.STRING, V.VEC).optionalFieldOf("rise", Map.of()).forGetter(Seat::rise))
                .apply(i, Seat::new));
    }

    /**
     * One pose of an action at {@code t} ticks: bone rotations on top of everything else (degrees, like a bone's
     * rotation; a bone not named is at its rest) and the body moved by {@code move} model pixels (x, y down, z back).
     */
    public record Key(float t, Map<String, List<Float>> pose, List<Float> move) {
        public static final Codec<Key> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("t").forGetter(Key::t),
                Codec.unboundedMap(Codec.STRING, V.VEC).optionalFieldOf("pose", Map.of()).forGetter(Key::pose),
                V.VEC.optionalFieldOf("move", List.of(0f, 0f, 0f)).forGetter(Key::move))
                .apply(i, Key::new));
    }

    /**
     * At {@code t} ticks into an action: a thud the client feels, camera shake {@code shake} (0..1, as a footfall's
     * {@code heavy}) and dust at {@code at} (model pixels at rest, e.g. where the staff hits the floor).
     */
    public record Cue(float t, float shake, List<Float> at) {
        public static final Codec<Cue> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("t").forGetter(Cue::t),
                Codec.FLOAT.optionalFieldOf("shake", 0.5f).forGetter(Cue::shake),
                V.VEC.optionalFieldOf("at", List.of(0f, 24f, 0f)).forGetter(Cue::at))
                .apply(i, Cue::new));
    }

    /**
     * A keyframed move (an attack, a roar, a stagger) over {@code ticks}: between keys the pose eases from one to the
     * next (smoothstep, so it comes to rest on each key: hold a key by repeating it). Before the first key and after
     * the last it blends from and back to no pose. The behaviour starts it by name ({@code RiggedNpc.playAction}); both
     * sides play it from the same tick. {@code lock} keeps the creature from turning on its own while it plays.
     */
    public record Action(int ticks, List<Key> keys, List<Cue> cues, boolean lock) {
        public static final Codec<Action> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("ticks").forGetter(Action::ticks),
                Key.CODEC.listOf().fieldOf("keys").forGetter(Action::keys),
                Cue.CODEC.listOf().optionalFieldOf("cues", List.of()).forGetter(Action::cues),
                Codec.BOOL.optionalFieldOf("lock", true).forGetter(Action::lock))
                .apply(i, Action::new));
    }

    /** A hit part's bone (and the body's {@code body_bone}) recoils {@code degrees} back and settles over {@code ticks}. */
    public record Flinch(float degrees, int ticks, Optional<String> bodyBone) {
        public static final Codec<Flinch> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("degrees", 10f).forGetter(Flinch::degrees),
                Codec.INT.optionalFieldOf("ticks", 10).forGetter(Flinch::ticks),
                Codec.STRING.optionalFieldOf("body_bone").forGetter(Flinch::bodyBone))
                .apply(i, Flinch::new));
    }

    public static final Codec<RigDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("npc_types", List.of()).forGetter(RigDef::npcTypes),
            Codec.INT.listOf().optionalFieldOf("texture", List.of(64, 32)).forGetter(RigDef::texture),
            Codec.FLOAT.optionalFieldOf("scale", 1f).forGetter(RigDef::scale),
            Codec.STRING.optionalFieldOf("scale_state").forGetter(RigDef::scaleState),
            Codec.unboundedMap(Codec.STRING, Bone.CODEC).fieldOf("bones").forGetter(RigDef::bones),
            Codec.STRING.optionalFieldOf("body").forGetter(RigDef::body),
            Codec.STRING.optionalFieldOf("look").forGetter(RigDef::look),
            Leg.CODEC.listOf().optionalFieldOf("legs", List.of()).forGetter(RigDef::legs),
            Gait.CODEC.optionalFieldOf("gait", Gait.DEFAULT).forGetter(RigDef::gait),
            Sway.CODEC.listOf().optionalFieldOf("sways", List.of()).forGetter(RigDef::sways),
            Chain.CODEC.listOf().optionalFieldOf("chains", List.of()).forGetter(RigDef::chains),
            Part.CODEC.listOf().optionalFieldOf("parts", List.of()).forGetter(RigDef::parts),
            Hide.CODEC.optionalFieldOf("hide").forGetter(RigDef::hide),
            Seat.CODEC.optionalFieldOf("seat").forGetter(RigDef::seat),
            Codec.unboundedMap(Codec.STRING, Action.CODEC).optionalFieldOf("actions", Map.of()).forGetter(RigDef::actions),
            Tail.MAP_CODEC.forGetter(d -> new Tail(d.flinch(), d.stances())))
            .apply(i, (npc, tex, sc, ss, bones, body, look, legs, gait, sways, chains, parts, hide, seat, actions, tail)
                    -> new RigDef(npc, tex, sc, ss, bones, body, look, legs, gait, sways, chains, parts, hide, seat,
                    actions, tail.flinch(), tail.stances())));
}
