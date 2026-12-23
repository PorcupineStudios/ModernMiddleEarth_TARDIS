package com.porcupinestudios.ringrealms.body;

import com.porcupinestudios.ringrealms.def.CropDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import com.porcupinestudios.ringrealms.def.ScheduleDef.Activity;
import com.porcupinestudios.ringrealms.sim.Bodies;
import com.porcupinestudios.ringrealms.sim.Building;
import com.porcupinestudios.ringrealms.sim.Fields;
import com.porcupinestudios.ringrealms.sim.Herds;
import com.porcupinestudios.ringrealms.sim.Logistics;
import com.porcupinestudios.ringrealms.sim.Pickup;
import com.porcupinestudios.ringrealms.sim.Quarry;
import com.porcupinestudios.ringrealms.sim.WorkLedger;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Schedules;
import com.porcupinestudios.ringrealms.state.BuildOrder;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a body does: its colonist's activity for the hour, at its place. At work, farmers harvest ripe crops and
 * replant, foresters fell logs and plant saplings, builders put up the blueprint, and the rest go to their workplace
 * and work there, beside their job's station (an anvil, a loom, the water's edge) when it names one. At their work
 * they hold the job's tool and play its animation ({@code client/ColonistAnimations}). Harvests go to the colony's stores, so a seen colony's food really comes from these hands.
 */
public class ActivityGoal extends Goal {
    private static final double SPEED = 0.6;
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private final ColonistEntity body;
    private BlockPos target;
    private BlockPos job;
    private int think;
    private int cooldown;
    private boolean working;
    /** Where a job without cells to work stands, and the station it faces; found again now and then. */
    private Spot spot;
    private String spotKey = "";
    private int spotAge;
    /** Where the body was when it last made headway, and for how many ticks it hasn't since. */
    private net.minecraft.world.phys.Vec3 lastPos;
    private int stillTicks;
    /** Where the navigation is taking the body, and the trunk it is on ({@link Routes}), if any. */
    private BlockPos navTarget;
    /** Fence gates this body opened, to shut once it is past them. */
    private final java.util.Set<BlockPos> opened = new java.util.HashSet<>();
    private String trunkKey;
    private net.minecraft.world.level.pathfinder.Path trunkPath;
    private Colony colony;
    /** The animal a herder or butcher is after, if any. */
    private Herds.Task task;
    /** The block this body is cracking now, and the ticks a stroke takes. */
    private BlockPos cracking;
    private BlockPos lastCracked;
    /** The depot of the site this body works at (its goods go there, its seeds come from there). */
    private com.porcupinestudios.ringrealms.state.Stock workDepot;
    /** A chest this body opened, and when to shut it. */
    private BlockPos openChest;
    private long shutAt;
    private int crackTicks;
    /** Off work: what the body is about ({@link OffWork}), the seat it is going to or sits on, its walking speed. */
    private OffWork.Plan plan;
    private BlockPos seat;
    private double speed = SPEED;

    private record Spot(BlockPos stand, BlockPos face) {}

    /** What the body is about, for a failing test's message. */
    /** What the last decision was (for test failures). */
    private String why = "";

    public String debug() {
        return "last " + why + ", job " + (job == null ? "-" : job.toShortString()) + ", target "
                + (target == null ? "-" : target.toShortString()) + ", nav "
                + (navTarget == null ? "-" : navTarget.toShortString()) + ", still " + stillTicks + ", cracking "
                + (cracking == null ? "-" : cracking.toShortString()) + ", nav done " + body.getNavigation().isDone();
    }

    public ActivityGoal(ColonistEntity body) {
        this.body = body;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        // carried off by something: nothing to walk to or teleport back to until it lets go
        return body.level() instanceof ServerLevel && body.colonyId() != null && !body.isPassenger();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        wake();
        body.setSitting(false);
    }

    /** Gets the body out of the sleep pose: it must never stay lying down once its goal stops or it walks (#180). */
    private void wake() {
        if (body.isSleeping()) {
            body.stopSleeping();
        }
        if (body.getPose() == net.minecraft.world.entity.Pose.SLEEPING) {
            body.setPose(net.minecraft.world.entity.Pose.STANDING);
        }
    }

    @Override
    public void tick() {
        ServerLevel level = (ServerLevel) body.level();
        Optional<Colony> colonyOpt = body.colony();
        Optional<Colonist> cOpt = body.colonist();
        if (colonyOpt.isEmpty() || cOpt.isEmpty()) {
            wake();
            return;
        }
        Colony colony = colonyOpt.get();
        this.colony = colony;
        Colonist c = cOpt.get();
        // a body walking, or whose hour isn't sleep, gets up at once, not at the next think (#180: colonists walked
        // about lying down)
        if (body.isSleeping() && (body.getNavigation().isInProgress()
                || Schedules.activity(c, level.getServer().overworld().getDayTime()) != Activity.SLEEP)) {
            wake();
        }
        if (cooldown > 0) {
            cooldown--;
        }
        gates(level);
        if (openChest != null && level.getGameTime() >= shutAt) {
            if (level.getBlockEntity(openChest) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity) {
                level.blockEvent(openChest, level.getBlockState(openChest).getBlock(), 1, 0);
                level.playSound(null, openChest, net.minecraft.sounds.SoundEvents.CHEST_CLOSE,
                        net.minecraft.sounds.SoundSource.BLOCKS, 0.5f, 1);
            }
            openChest = null;
        }
        if (c.state.equals(com.porcupinestudios.ringrealms.sim.Caravans.AWAY)) {
            standUp(colony, c);
            caravan(level, colony, c);
            return;
        }
        if (rescue(level, colony)) {
            standUp(colony, c);
            return;
        }
        if (--think > 0) {
            checkTrunk();
            if (task != null) {
                // the animal walks about: follow it
                if (!task.animal().isAlive()) {
                    task = null;
                    job = null;
                } else {
                    job = task.animal().blockPosition();
                    if (target != null && job.distSqr(target) > 4) {
                        target = job;
                        walk(target);
                    }
                }
            }
            if (target != null && body.getNavigation().isDone() && far(target, 2.5)) {
                navTarget = null; // arrived at a trunk's end, or the last search fell short: plan again
                walk(target);
            }
            animate(c);
            seated(level, colony, c);
            crack(level, colony, c);
            if (job != null && !far(job, 2.6) && cooldown == 0) {
                act(level, colony, c);
            }
            return;
        }
        think = 20;
        Activity a = Schedules.activity(c, level.getServer().overworld().getDayTime());
        why = a.name().toLowerCase(java.util.Locale.ROOT);
        working = a == Activity.WORK;
        hold(working ? jobDef(c) : null);
        if (!working) {
            body.setAnimation("");
        }
        if (a != Activity.SLEEP) {
            wake();
        }
        job = null;
        task = null;
        if (a != Activity.EAT && a != Activity.LEISURE) {
            standUp(colony, c);
            plan = null;
            speed = SPEED;
        }
        switch (a) {
            case SLEEP -> {
                BlockPos bed = Schedules.place(colony, c, a);
                boolean isBed = level.getBlockState(bed).is(BlockTags.BEDS);
                if (isBed && !far(bed, 2.0)) {
                    if (!body.isSleeping()) {
                        body.getNavigation().stop();
                        body.startSleeping(bed);
                    }
                    target = null;
                } else {
                    target = bed;
                    walk(bed);
                }
            }
            case WORK -> work(level, colony, c);
            default -> offWork(level, colony, c, a);
        }
    }

    /**
     * Free hours ({@link OffWork}): to a seat to sit on, someone to talk to, the feast at the Hall, or about a spot.
     * A sad colonist walks slowly and a happy one briskly, off work only (work is the simulation's to time).
     */
    private void offWork(ServerLevel level, Colony colony, Colonist c, Activity a) {
        var life = Defs.settings().life();
        var mood = Defs.settings().mood();
        speed = SPEED * (c.mood < mood.minorBreak() ? life.sadSpeed() : c.mood > mood.inspire() ? life.happySpeed() : 1);
        OffWork.Plan p = OffWork.plan(level, colony, c, a, body);
        plan = p;
        why += " " + (p.seat() != null ? "seat " + p.seat().toShortString() : p.face() != null ? "with others"
                : "about");
        if (!p.hold().isEmpty() && !ItemStack.matches(body.getMainHandItem(), p.hold())) {
            body.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, p.hold().copy());
        }
        if (p.seat() != null) {
            if (body.sitting() && p.seat().equals(seat)) {
                target = seat;
                return;
            }
            standUp(colony, c);
            seat = p.seat();
            target = seat;
            walk(target);
            return;
        }
        standUp(colony, c);
        if (!p.roam()) {
            target = p.go();
            walk(target);
        } else if (target == null || far(target, 8) || body.getRandom().nextInt(8) == 0) {
            target = p.go().offset(body.getRandom().nextInt(5) - 2, 0, body.getRandom().nextInt(5) - 2);
            walk(target);
        }
    }

    /** Between thinks: sit down on reaching the seat, stay put on it, eat at a meal, face whoever is talked to. */
    private void seated(ServerLevel level, Colony colony, Colonist c) {
        if (plan == null) {
            return;
        }
        if (seat != null && plan.seat() != null) {
            net.minecraft.world.phys.Vec3 at = OffWork.sitAt(seat);
            if (!body.sitting()) {
                if (body.position().distanceToSqr(at) <= 1.8 * 1.8 && OffWork.seatable(level, seat)) {
                    body.getNavigation().stop();
                    Float yaw = OffWork.sitYaw(level, seat);
                    float y = yaw == null ? body.getYRot() : yaw;
                    body.moveTo(at.x, at.y, at.z, y, 0);
                    body.setYHeadRot(y);
                    body.yBodyRot = y;
                    body.setSitting(true);
                }
                return;
            }
            if (!OffWork.seatable(level, seat)) {
                standUp(colony, c); // the seat was broken or built over
                return;
            }
            if (body.position().distanceToSqr(at) > 0.09) {
                body.setPos(at.x, at.y, at.z);
            }
            body.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            long now = level.getGameTime();
            if (now % 20 == 0) {
                OffWork.keep(colony, c, seat, now);
                if (!plan.hold().isEmpty() && body.getRandom().nextInt(3) == 0) {
                    eatBite(level, plan.hold());
                }
            }
        } else if (plan.face() != null && target != null && !far(target, 2.5)) {
            body.getLookControl().setLookAt(plan.face().x, plan.face().y, plan.face().z);
            if (!plan.hold().isEmpty() && level.getGameTime() % 60 == 0 && body.getRandom().nextInt(2) == 0) {
                eatBite(level, plan.hold());
            }
        }
    }

    /** A bite of what is held: a swing, the sound and crumbs (only shown; the simulation ate the meal). */
    private void eatBite(ServerLevel level, ItemStack food) {
        body.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, body.getX(), body.getY(), body.getZ(), net.minecraft.sounds.SoundEvents.GENERIC_EAT,
                net.minecraft.sounds.SoundSource.NEUTRAL, 0.4f, 0.9f + body.getRandom().nextFloat() * 0.2f);
        net.minecraft.world.phys.Vec3 look = body.getLookAngle();
        level.sendParticles(new net.minecraft.core.particles.ItemParticleOption(
                net.minecraft.core.particles.ParticleTypes.ITEM, food), body.getX() + look.x * 0.4,
                body.getEyeY() - 0.15, body.getZ() + look.z * 0.4, 4, 0.08, 0.08, 0.08, 0.04);
    }

    /** Off the seat, standing on top of it, its claim let go. */
    private void standUp(Colony colony, Colonist c) {
        if (body.sitting()) {
            body.setSitting(false);
            if (seat != null) {
                body.setPos(seat.getX() + 0.5, seat.getY() + 1, seat.getZ() + 0.5);
            }
        }
        if (seat != null) {
            OffWork.release(colony, c.id());
            seat = null;
        }
    }

    /** Opens a shut fence gate on the body's way (where it stands or its next step) and shuts those it has passed. */
    private void gates(ServerLevel level) {
        var path = body.getNavigation().getPath();
        if (path != null && !path.isDone()) {
            for (BlockPos p : new BlockPos[] {body.blockPosition(), path.getNextNodePos()}) {
                BlockState s = level.getBlockState(p);
                if (ColonistNavigation.shutGate(s) && !far(p, 2.0)) {
                    level.setBlock(p, s.setValue(net.minecraft.world.level.block.FenceGateBlock.OPEN, true), 10);
                    level.playSound(null, p, net.minecraft.sounds.SoundEvents.FENCE_GATE_OPEN,
                            net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
                    opened.add(p.immutable());
                }
            }
        }
        if (!opened.isEmpty()) {
            opened.removeIf(p -> {
                if (!far(p, 2.5)) {
                    return false;
                }
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock
                        && s.getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN)) {
                    level.setBlock(p, s.setValue(net.minecraft.world.level.block.FenceGateBlock.OPEN, false), 10);
                    level.playSound(null, p, net.minecraft.sounds.SoundEvents.FENCE_GATE_CLOSE,
                            net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
                }
                return true;
            });
        }
    }

    /**
     * A trunk the body was following that let it down: the navigation gave up on it, or swapped it for a path of
     * its own around something in the way, short of the trunk's end. It is dropped for the next body to learn anew.
     */
    private void checkTrunk() {
        if (trunkKey == null || trunkPath == null) {
            return;
        }
        var nav = body.getNavigation();
        BlockPos end = trunkPath.getTarget();
        boolean swapped = nav.getPath() != trunkPath && nav.getPath() != null;
        if ((swapped || nav.isDone()) && far(end, 2.5)) {
            Routes.broken(colony, trunkKey);
        }
        if (swapped || nav.isDone()) {
            trunkKey = null;
            trunkPath = null;
        }
    }

    /**
     * A body that is lost (fell out of the world, wandered past the colony) or has made no headway towards its
     * target for {@code stuck_ticks} (walled in, no path, caught on a fence) is put down where it was going, with a
     * puff of smoke: the colony's simulation, not the pathfinder, decides where colonists are.
     */
    private boolean rescue(ServerLevel level, Colony colony) {
        var sim = Defs.settings().sim();
        BlockPos hall = colony.hall();
        boolean lost = body.getY() < level.getMinBuildHeight()
                || body.distanceToSqr(hall.getX(), hall.getY(), hall.getZ())
                        > Math.pow(sim.colonyRadius() + sim.lostDistance(), 2);
        if (!lost) {
            if (target == null || body.isSleeping() || !far(target, 2.5)) {
                stillTicks = 0;
                lastPos = body.position();
                return false;
            }
            if (lastPos == null || body.position().distanceToSqr(lastPos) > 1.0) {
                lastPos = body.position();
                stillTicks = 0;
                return false;
            }
            if (++stillTicks < sim.stuckTicks()) {
                return false;
            }
        }
        if (trunkKey != null) {
            Routes.broken(colony, trunkKey);
            trunkKey = null;
        }
        navTarget = null;
        Routes.stats(colony).rescued++;
        BlockPos to = Bodies.standable(level, target != null && !lost ? target : hall.above());
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, body.getX(), body.getY() + 1, body.getZ(),
                8, 0.3, 0.5, 0.3, 0.02);
        body.getNavigation().stop();
        body.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        body.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        body.fallDistance = 0;
        lastPos = body.position();
        stillTicks = 0;
        think = 0;
        return true;
    }

    /** Plays the job's animation while the body is at its work, facing what it works on. */
    private void animate(Colonist c) {
        if (!working) {
            return;
        }
        JobDef def = jobDef(c);
        boolean at = job != null ? !far(job, 2.6) : target != null && !far(target, 1.6);
        body.setAnimation(def != null && at ? def.animation() : "");
        if (at && job == null && spot != null && spot.face() != null && spot.stand().equals(target)) {
            BlockPos f = spot.face();
            body.getLookControl().setLookAt(f.getX() + 0.5, f.getY() + 0.5, f.getZ() + 0.5);
        }
    }

    /** Ticks between two strokes of work at the worker's speed. */
    private int actTicks(Colony colony, Colonist c, JobDef def) {
        double speed = Math.max(0.1, ColonySim.speed(colony, c, def, Defs.settings()));
        return (int) Math.max(5, Defs.settings().sim().bodyActTicks() / speed);
    }

    /** The block a stroke of work breaks: the rock being dug, the log being chopped. */
    private BlockPos breaking(ServerLevel level, JobDef def) {
        if (job == null || def == null) {
            return null;
        }
        return switch (def.work()) {
            case "dig" -> job;
            case "chop" -> Fields.log(level, job.below());
            default -> null;
        };
    }

    /** A block being dug or chopped cracks bit by bit until the stroke that breaks it, as when a player mines it. */
    private void crack(ServerLevel level, Colony colony, Colonist c) {
        JobDef def = jobDef(c);
        BlockPos b = !working || job == null || far(job, 2.6) ? null : breaking(level, def);
        if (b == null) {
            // stepped back or turned to something else: the cracks go, the stroke's time is kept
            if (cracking != null) {
                level.destroyBlockProgress(body.getId(), cracking, -1);
                cracking = null;
            }
            return;
        }
        if (!b.equals(lastCracked)) {
            // a new block: a whole stroke to break it
            if (cracking != null) {
                level.destroyBlockProgress(body.getId(), cracking, -1);
            }
            lastCracked = b;
            crackTicks = actTicks(colony, c, def);
            cooldown = Math.max(cooldown, crackTicks);
        }
        cracking = b;
        int stage = (int) Math.min(9, 10 * (1 - cooldown / (double) Math.max(1, crackTicks)));
        level.destroyBlockProgress(body.getId(), b, stage);
    }

    /** The job's tool in the main hand (or nothing). */
    private void hold(JobDef def) {
        ItemStack want = def == null ? ItemStack.EMPTY
                : def.tool().map(id -> new ItemStack(BuiltInRegistries.ITEM.get(id))).orElse(ItemStack.EMPTY);
        // a tool the colonist was given is the one they work with
        ItemStack own = colony == null ? ItemStack.EMPTY : colony.colonist(body.colonistId())
                .map(p -> p.inventory.get(com.porcupinestudios.ringrealms.state.Colonist.MAIN_HAND))
                .orElse(ItemStack.EMPTY);
        if (def != null && !own.isEmpty()) {
            want = own.copy();
        }
        var trip = def != null && def.work().equals("haul") && colony != null
                ? Logistics.trip(colony, body.colonistId()) : null;
        if (trip != null && !trip.carry.isEmpty()) {
            // a courier carries its load: the most of it shows in hand
            var most = trip.carry.view().entrySet().stream().max(java.util.Map.Entry.comparingByValue()).get();
            want = new ItemStack(BuiltInRegistries.ITEM.get(most.getKey()), Math.min(64, most.getValue()));
        }
        ItemStack has = body.getMainHandItem();
        if (!ItemStack.matches(has, want)) {
            body.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, want);
        }
    }

    /**
     * Out with a caravan: walk a little ahead of where its schedule puts it, along its route; put down where the
     * schedule says if fallen more than {@code catch_up} behind. The schedule, never the walking, decides the trip.
     */
    private void caravan(ServerLevel level, Colony colony, Colonist c) {
        var car = com.porcupinestudios.ringrealms.sim.CaravanBodies.of(colony, c.id());
        if (car == null) {
            return;
        }
        body.setAnimation("");
        hold(null);
        if (body.isSleeping()) {
            body.stopSleeping();
        }
        long now = level.getServer().overworld().getGameTime();
        var s = Defs.settings().trade().caravan();
        net.minecraft.world.phys.Vec3 at = com.porcupinestudios.ringrealms.sim.CaravanBodies.at(colony, car, now);
        why = "caravan " + car.name;
        if (body.distanceToSqr(at.x, body.getY(), at.z) > s.catchUp() * s.catchUp()) {
            BlockPos g = com.porcupinestudios.ringrealms.sim.CaravanBodies.groundAt(level, at);
            if (g != null) {
                body.getNavigation().stop();
                body.teleportTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5);
            }
            return;
        }
        if (--think > 0 && !body.getNavigation().isDone()) {
            return;
        }
        think = 10;
        net.minecraft.world.phys.Vec3 ahead = com.porcupinestudios.ringrealms.sim.CaravanBodies.at(colony, car,
                now + com.porcupinestudios.ringrealms.sim.CaravanBodies.lead(car));
        BlockPos g = com.porcupinestudios.ringrealms.sim.CaravanBodies.groundAt(level, ahead);
        if (g != null && far(g, 1.5)) {
            body.getNavigation().moveTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, SPEED);
        }
    }

    private boolean far(BlockPos p, double d) {
        return body.distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5) > d * d;
    }

    /**
     * Sets off for {@code p}, unless already on the way there. Into a room or site from outside it, the body joins
     * the place's trunk route if one passes within {@code join_distance} (a short search onto it), else searches in
     * full to the place's way in and leaves that path as the trunk; inside, or at the trunk's end, it searches in full
     * to {@code p}. Searches beyond the tick's {@code path_budget} wait for the next tick.
     */
    private void walk(BlockPos p) {
        var nav = body.getNavigation();
        if (p.equals(navTarget) && !nav.isDone()) {
            return;
        }
        ServerLevel level = (ServerLevel) body.level();
        var sim = Defs.settings().sim();
        // no search can start in mid-air (just put down, falling): wait for the ground
        if (colony == null || !body.onGround() && !body.isInWater() || !PathBudget.take(level, sim.pathBudget())) {
            navTarget = null;
            return;
        }
        navTarget = p;
        trunkKey = null;
        trunkPath = null;
        Routes.Place place = Routes.placeOf(level, colony, p);
        int join = sim.joinDistance();
        if (place != null && far(place.anchor(), join)) {
            Routes.Place here = Routes.placeOf(level, colony, body.blockPosition());
            if (here == null || !here.key().equals(place.key())) {
                long now = level.getGameTime();
                Routes.Trunk trunk = Routes.trunk(colony, place.key(), now, (long) (sim.trunkMaxAgeDays() * ColonySim.DAY));
                if (trunk != null) {
                    int i = trunk.nearest(body.getX(), body.getY(), body.getZ());
                    BlockPos node = trunk.nodes().get(i).asBlockPos();
                    if (!far(node, join)) {
                        List<net.minecraft.world.level.pathfinder.Node> lead = new java.util.ArrayList<>();
                        if (far(node, 1.5)) {
                            var leg = nav.createPath(node, 0);
                            if (leg == null || !leg.canReach()) {
                                Routes.broken(colony, place.key());
                                trunk = null;
                            } else {
                                for (int k = 0; k < leg.getNodeCount() - 1; k++) {
                                    lead.add(leg.getNode(k));
                                }
                            }
                        }
                        if (trunk != null) {
                            trunkPath = trunk.from(i, lead);
                            nav.moveTo(trunkPath, speed);
                            trunkKey = place.key();
                            Routes.joined(colony);
                            return;
                        }
                    }
                } else {
                    var full = nav.createPath(place.anchor(), 0);
                    if (LOGGER.isDebugEnabled()) {
                        LOGGER.debug("trunk search {} -> {}: {}", body.blockPosition(), place, full);
                    }
                    if (full != null && full.canReach()) {
                        Routes.learn(colony, place.key(), full, now);
                        nav.moveTo(full, speed);
                        trunkPath = nav.getPath();
                        trunkKey = place.key();
                        return;
                    }
                }
            }
        }
        nav.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, speed);
    }

    private JobDef jobDef(Colonist c) {
        return c.job == null ? null : Defs.JOBS.entries().get(c.job);
    }

    /** Picks the next thing to do at work and walks to it. */
    private void work(ServerLevel level, Colony colony, Colonist c) {
        JobDef def = jobDef(c);
        BlockPos place = Schedules.place(colony, c, Activity.WORK);
        if (def == null) {
            target = place;
            walk(place);
            return;
        }
        workDepot = colony.stock;
        if (def.atSite()) {
            var site = siteOf(colony, def, place);
            if (site != null) {
                workDepot = Logistics.depot(colony, site);
                if (Logistics.full(level, colony, Logistics.key(site))) {
                    // its chest is full: nothing to do until a courier comes, but they stay at their work
                    target = idle(level, colony, c, def, place);
                    walk(target);
                    return;
                }
                if (!def.work().equals("fish") && !WorkLedger.owed(colony, site, def)) {
                    // the work owed so far is done: watching gets no more done than not (the step fills the ledger);
                    // they wait at their station, not wandering off
                    why += " waiting: nothing owed";
                    target = idle(level, colony, c, def, place);
                    walk(target);
                    return;
                }
            }
        }
        switch (def.work()) {
            case "haul" -> {
                var trip = Logistics.claim(level, colony, c.id(), body.position());
                why += trip == null ? " no trip" : trip.next() == null ? " trip " + trip.id + " has no stop" : " trip";
                if (trip != null && trip.next() != null) {
                    BlockPos chest = Logistics.where(level, colony, trip.next().key());
                    BlockPos stand = beside(level, chest);
                    job = chest;
                    target = stand == null ? chest : stand;
                    walk(target);
                    return;
                }
            }
            case "farm" -> job = findCell(level, colony, def, this::farmWork);
            case "chop" -> job = findCell(level, colony, def, this::chopWork);
            case "dig" -> {
                job = nextDig(level, colony, c, def);
                if (job != null) {
                    BlockPos stand = standFor(level, job);
                    target = stand;
                    walk(stand);
                    return;
                }
            }
            case "fish" -> {
                Spot s = spot(level, colony, c, def);
                if (s != null) {
                    place = s.stand();
                    if (s.face() != null && level.getFluidState(s.face()).is(net.minecraft.tags.FluidTags.WATER)) {
                        job = s.face();
                        target = place;
                        walk(place);
                        return;
                    }
                }
            }
            case "hive" -> {
                BlockPos hive = fullHive(level, colony, def);
                BlockPos stand = hive == null ? null : beside(level, hive);
                if (stand != null) {
                    job = hive;
                    target = stand;
                    walk(stand);
                    return;
                }
                Spot s = spot(level, colony, c, def);
                if (s != null) {
                    place = s.stand();
                }
            }
            case "herd", "butcher" -> {
                task = herdTask(level, colony, c, def);
                if (task != null) {
                    job = task.animal().blockPosition();
                } else {
                    Spot s = spot(level, colony, c, def);
                    if (s != null) {
                        place = s.stand();
                    }
                }
            }
            case "build" -> {
                // a placement each, of those the builders have earned
                if (!colony.builds.isEmpty() && colony.builds.get(0).owed >= 1) {
                    job = Building.nextPiece(level, colony, colony.builds.get(0)).map(Building.Piece::pos).orElse(null);
                }
            }
            default -> {
                Spot s = spot(level, colony, c, def);
                if (s != null) {
                    place = s.stand();
                }
            }
        }
        target = job != null ? job : place;
        if (job == null && def.animation().isEmpty() && !far(place, 3) && body.getRandom().nextInt(3) == 0) {
            body.swing(InteractionHand.MAIN_HAND);
        }
        walk(target);
    }

    /** Where a worker with nothing to do waits: at their station in their workplace, else its spot for them. */
    private BlockPos idle(ServerLevel level, Colony colony, Colonist c, JobDef def, BlockPos place) {
        Spot s = spot(level, colony, c, def);
        return s != null ? s.stand() : place;
    }

    /**
     * Where to stand for a job worked in place: beside one of its station blocks in its room or site (the colonist's
     * own pick when there are several), else on a dry cell of its site; null for the place's middle.
     */
    private Spot spot(ServerLevel level, Colony colony, Colonist c, JobDef def) {
        ResourceLocation type = def.placeType().orElse(null);
        if (type == null) {
            return null;
        }
        String key = c.job + "|" + def.place();
        if (key.equals(spotKey) && spotAge-- > 0) {
            return spot;
        }
        spotKey = key;
        spotAge = 10;
        long seed = c.id().getLeastSignificantBits() >>> 1;
        Optional<RoomTypeDef.Requirement> station = def.station().map(b -> new RoomTypeDef.Requirement(b, 1));
        List<BlockPos> blocks = new java.util.ArrayList<>();
        List<BlockPos> dry = new java.util.ArrayList<>();
        if (def.atRoom()) {
            List<Room> rooms = colony.openRooms().stream().filter(r -> r.type().equals(type)).toList();
            if (rooms.isEmpty() || station.isEmpty()) {
                return spot = null;
            }
            Room r = rooms.get((int) (seed % rooms.size()));
            for (BlockPos p : BlockPos.betweenClosed(r.min(), r.max())) {
                if (level.isLoaded(p) && station.get().matches(level.getBlockState(p))) {
                    blocks.add(p.immutable());
                }
            }
        } else {
            List<Site> sites = colony.openSites().stream().filter(x -> x.type.equals(type)).toList();
            if (sites.isEmpty()) {
                return spot = null;
            }
            Site site = sites.get((int) (seed % sites.size()));
            for (int i = 0; i < site.cells.size(); i++) {
                BlockPos floor = site.cell(i);
                if (!level.isLoaded(floor)) {
                    continue;
                }
                BlockState above = level.getBlockState(floor.above());
                if (station.isPresent() && station.get().matches(above)) {
                    blocks.add(floor.above());
                } else if (station.isPresent() && station.get().matches(level.getBlockState(floor))) {
                    blocks.add(floor);
                } else if (above.getCollisionShape(level, floor.above()).isEmpty() && above.getFluidState().isEmpty()) {
                    dry.add(floor.above());
                }
            }
            if (blocks.isEmpty()) {
                return spot = dry.isEmpty() ? null : new Spot(dry.get((int) (seed % dry.size())), null);
            }
        }
        // the colonist's own station, then the first of the others with room to stand beside it
        for (int k = 0; k < blocks.size(); k++) {
            BlockPos b = blocks.get((int) ((seed + k) % blocks.size()));
            BlockPos stand = beside(level, b);
            if (stand != null) {
                return spot = new Spot(stand, b);
            }
        }
        return spot = null;
    }

    /** A place to stand next to {@code b}: open at feet and head, solid (not water) underfoot. */
    private static BlockPos beside(ServerLevel level, BlockPos b) {
        for (int dy = 0; dy >= -1; dy--) {
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos p = b.relative(d).above(dy);
                if (open(level, p) && open(level, p.above())
                        && !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty()) {
                    return p;
                }
            }
        }
        return null;
    }

    private static boolean open(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty();
    }

    /** The quarry block to mine next, for this colonist's quarry (its own pick when there are several). */
    private BlockPos nextDig(ServerLevel level, Colony colony, Colonist c, JobDef def) {
        ResourceLocation type = def.placeType().orElse(null);
        var siteDef = type == null ? null : Defs.SITES.entries().get(type);
        if (siteDef == null || siteDef.dig().isEmpty()) {
            return null;
        }
        List<Site> sites = colony.openSites().stream().filter(s -> s.type.equals(type)).toList();
        if (sites.isEmpty()) {
            return null;
        }
        Site site = sites.get((int) ((c.id().getLeastSignificantBits() >>> 1) % sites.size()));
        return Quarry.next(level, colony, site, siteDef.dig().get(), body.blockPosition());
    }

    /** Where to stand to mine {@code b}: beside it on the same layer, else on the rim above, else on it. */
    private static BlockPos standFor(ServerLevel level, BlockPos b) {
        for (int dy = 0; dy <= 1; dy++) {
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos floor = b.relative(d).above(dy);
                BlockPos feet = floor.above();
                if (!level.getBlockState(floor).getCollisionShape(level, floor).isEmpty() && open(level, feet)
                        && open(level, feet.above())) {
                    return feet;
                }
            }
        }
        return b.above();
    }

    private interface CellTest {
        boolean wants(ServerLevel level, Colony colony, BlockPos floor);
    }

    /** A cell of one of the job's sites with work to do, tried a few at random (cheap each tick). */
    private BlockPos findCell(ServerLevel level, Colony colony, JobDef def, CellTest test) {
        ResourceLocation type = def.placeType().orElse(null);
        List<Site> sites = colony.openSites().stream().filter(s -> s.type.equals(type)).toList();
        if (sites.isEmpty()) {
            return null;
        }
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < 24; i++) {
            Site s = sites.get(body.getRandom().nextInt(sites.size()));
            if (s.cells.isEmpty()) {
                continue;
            }
            BlockPos floor = s.cell(body.getRandom().nextInt(s.cells.size()));
            if (level.isLoaded(floor) && test.wants(level, colony, floor)) {
                double d = body.distanceToSqr(floor.getX(), floor.getY(), floor.getZ());
                if (d < bestD) {
                    bestD = d;
                    best = floor.above();
                }
            }
        }
        return best;
    }

    /** The full hive nearest the body in its job's apiaries, if any. */
    private BlockPos fullHive(ServerLevel level, Colony colony, JobDef def) {
        BlockPos best = null;
        for (com.porcupinestudios.ringrealms.state.Site site : colony.openSites()) {
            if (!def.placeType().map(site.type::equals).orElse(false)) {
                continue;
            }
            for (BlockPos p : com.porcupinestudios.ringrealms.sim.Gather.fullHives(level, site)) {
                if (best == null || p.distSqr(body.blockPosition()) < best.distSqr(body.blockPosition())) {
                    best = p;
                }
            }
        }
        return best;
    }

    /** A site of the job's type its body works at, with its definition. */
    private com.porcupinestudios.ringrealms.state.Site siteOf(Colony colony, JobDef def, BlockPos near) {
        com.porcupinestudios.ringrealms.state.Site best = null;
        for (com.porcupinestudios.ringrealms.state.Site site : colony.openSites()) {
            if (def.placeType().map(site.type::equals).orElse(false)
                    && (best == null || site.marker.distSqr(near) < best.marker.distSqr(near))) {
                best = site;
            }
        }
        return best;
    }

    /** A herder's or butcher's next animal, in the pasture of its work place. */
    private Herds.Task herdTask(ServerLevel level, Colony colony, Colonist c, JobDef def) {
        BlockPos place = Schedules.place(colony, c, Activity.WORK);
        for (com.porcupinestudios.ringrealms.state.Site site : colony.openSites()) {
            var sd = Defs.SITES.entries().get(site.type);
            if (sd == null || sd.herd().isEmpty() || !def.placeType().map(site.type::equals).orElse(false)) {
                continue;
            }
            if (site.marker.distSqr(place) > 64 * 64) {
                continue;
            }
            return def.work().equals("butcher") ? Herds.nextSlaughter(level, colony, site, sd.herd().get(), body.position())
                    : Herds.nextTend(level, colony, site, sd.herd().get(), body.position());
        }
        return null;
    }

    private boolean farmWork(ServerLevel level, Colony colony, BlockPos floor) {
        BlockState ground = level.getBlockState(floor);
        BlockState above = level.getBlockState(floor.above());
        if (above.getBlock() instanceof CropBlock crop) {
            return crop.isMaxAge(above);
        }
        return ground.getBlock() instanceof FarmBlock && above.isAir() && Fields.seedFor(colony, workDepot == null ? colony.stock : workDepot, null) != null;
    }

    private boolean chopWork(ServerLevel level, Colony colony, BlockPos floor) {
        return Fields.log(level, floor) != null || Fields.canPlant(level, floor) && Fields.sapling(workDepot == null ? colony.stock : workDepot) != null;
    }

    /** Does the job at {@link #job}, at the worker's speed. */
    private void act(ServerLevel level, Colony colony, Colonist c) {
        JobDef def = jobDef(c);
        if (def == null) {
            return;
        }
        cooldown = actTicks(colony, c, def);
        Pickup.by(body);
        try {
            doAct(level, colony, c, def);
        } finally {
            Pickup.by(null);
        }
        job = null;
        think = 0;
        Colonies.get(level.getServer()).setDirty();
    }

    private void doAct(ServerLevel level, Colony colony, Colonist c, JobDef def) {
        com.porcupinestudios.ringrealms.state.Stock depot = workDepot == null ? colony.stock : workDepot;
        if (def.animation().isEmpty()) {
            body.swing(InteractionHand.MAIN_HAND);
        }
        body.getLookControl().setLookAt(job.getX() + 0.5, job.getY() + 0.5, job.getZ() + 0.5);
        BlockPos floor = job.below();
        switch (def.work()) {
            case "farm" -> {
                if (Fields.reap(level, colony, depot, floor)) {
                    WorkLedger.spend(colony, siteOf(colony, def, job), def);
                }
            }
            case "chop" -> {
                // a whole tree felled (or a sapling planted) is one cell's work, as unwatched
                boolean tree = Fields.log(level, floor) != null;
                if (Fields.chop(level, depot, floor) && (!tree || Fields.log(level, floor) == null)) {
                    WorkLedger.spend(colony, siteOf(colony, def, job), def);
                }
            }
            case "haul" -> {
                var trip = Logistics.trip(colony, c.id());
                if (trip != null && trip.next() != null) {
                    if (level.getBlockEntity(job) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity) {
                        level.blockEvent(job, level.getBlockState(job).getBlock(), 1, 1);
                        level.playSound(null, job, net.minecraft.sounds.SoundEvents.CHEST_OPEN,
                                net.minecraft.sounds.SoundSource.BLOCKS, 0.5f, 1);
                        openChest = job;
                        shutAt = level.getGameTime() + 20;
                    }
                    Logistics.arrive(colony, trip);
                    hold(def);
                }
            }
            case "fish" -> {
                body.swing(InteractionHand.MAIN_HAND);
                var site = siteOf(colony, def, job);
                var sd = site == null ? null : Defs.SITES.entries().get(site.type);
                if (sd != null && sd.fish().isPresent()
                        && level.getFluidState(job).is(net.minecraft.tags.FluidTags.WATER)) {
                    var fish = sd.fish().get();
                    // a cast catches only while a catch is owed (the step fills it at catches_per_day)
                    if (WorkLedger.owed(colony, site, def) && body.getRandom().nextDouble() < fish.biteChance()
                            && com.porcupinestudios.ringrealms.sim.Gather.water(level, site).size() >= fish.minWater()) {
                        com.porcupinestudios.ringrealms.sim.Gather.catchAt(level, colony, depot, job, body.getMainHandItem(),
                                fish);
                        WorkLedger.spend(colony, site, def);
                    }
                }
            }
            case "hive" -> {
                var site = siteOf(colony, def, job);
                var sd = site == null ? null : Defs.SITES.entries().get(site.type);
                if (sd != null && sd.hive().isPresent()
                        && com.porcupinestudios.ringrealms.sim.Gather.harvest(level, depot, job, sd.hive().get())) {
                    WorkLedger.spend(colony, site, def);
                }
            }
            case "herd", "butcher" -> {
                if (task != null && task.animal().distanceToSqr(body) < 3.0 * 3.0) {
                    if (task.what().equals("slaughter")) {
                        body.swing(InteractionHand.MAIN_HAND);
                    }
                    if (Herds.act(level, depot, task)) {
                        WorkLedger.spend(colony, siteOf(colony, def, job), def);
                    }
                }
                task = null;
            }
            case "dig" -> {
                if (Quarry.minable(level, job)) {
                    Quarry.mine(level, depot, job, body.getMainHandItem());
                    WorkLedger.spend(colony, siteOf(colony, def, job), def);
                }
            }
            case "build" -> {
                if (!colony.builds.isEmpty()) {
                    BuildOrder b = colony.builds.get(0);
                    if (b.owed >= 1 && Building.nextPiece(level, colony, b).filter(p -> p.pos().equals(job))
                            .map(p -> Building.place(level, colony, b, p)).orElse(false)) {
                        b.owed -= 1;
                    }
                }
            }
            default -> { }
        }
    }
}
