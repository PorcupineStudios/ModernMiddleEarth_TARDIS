package com.porcupinestudios.ringrealms.body;

import com.porcupinestudios.ringrealms.def.CropDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.ScheduleDef.Activity;
import com.porcupinestudios.ringrealms.sim.Building;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Schedules;
import com.porcupinestudios.ringrealms.state.BuildOrder;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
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
 * and work there. Harvests go to the colony's stores, so a seen colony's food really comes from these hands.
 */
public class ActivityGoal extends Goal {
    private static final double SPEED = 0.6;
    private final ColonistEntity body;
    private BlockPos target;
    private BlockPos job;
    private int think;
    private int cooldown;

    public ActivityGoal(ColonistEntity body) {
        this.body = body;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return body.level() instanceof ServerLevel && body.colonyId() != null;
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
    public void tick() {
        ServerLevel level = (ServerLevel) body.level();
        Optional<Colony> colonyOpt = body.colony();
        Optional<Colonist> cOpt = body.colonist();
        if (colonyOpt.isEmpty() || cOpt.isEmpty()) {
            wake();
            return;
        }
        Colony colony = colonyOpt.get();
        Colonist c = cOpt.get();
        if (body.isSleeping() && (body.getNavigation().isInProgress()
                || Schedules.activity(c, level.getServer().overworld().getDayTime()) != Activity.SLEEP)) {
            wake();
        }
        if (cooldown > 0) {
            cooldown--;
        }
        if (--think > 0) {
            if (target != null && body.getNavigation().isDone() && far(target, 2.5)) {
                walk(target);
            }
            if (job != null && !far(job, 2.6) && cooldown == 0) {
                act(level, colony, c);
            }
            return;
        }
        think = 20;
        Activity a = Schedules.activity(c, level.getServer().overworld().getDayTime());
        if (a != Activity.SLEEP) {
            wake();
        }
        job = null;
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
            default -> {
                BlockPos p = Schedules.place(colony, c, a);
                if (target == null || far(target, 8) || body.getRandom().nextInt(4) == 0) {
                    target = p.offset(body.getRandom().nextInt(7) - 3, 0, body.getRandom().nextInt(7) - 3);
                    walk(target);
                }
            }
        }
    }

    @Override
    public void stop() {
        wake();
    }

    /** Gets the body out of the sleep pose: it must never stay asleep once its goal stops or it walks. */
    private void wake() {
        if (body.isSleeping()) {
            body.stopSleeping();
        }
        if (body.getPose() == net.minecraft.world.entity.Pose.SLEEPING) {
            body.setPose(net.minecraft.world.entity.Pose.STANDING);
        }
    }

    private boolean far(BlockPos p, double d) {
        return body.distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5) > d * d;
    }

    private void walk(BlockPos p) {
        body.getNavigation().moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, SPEED);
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
        switch (def.work()) {
            case "farm" -> job = findCell(level, colony, def, this::farmWork);
            case "chop" -> job = findCell(level, colony, def, this::chopWork);
            case "build" -> {
                if (!colony.builds.isEmpty()) {
                    job = Building.nextPiece(level, colony, colony.builds.get(0)).map(Building.Piece::pos).orElse(null);
                }
            }
            default -> { }
        }
        target = job != null ? job : place;
        if (job == null && !far(place, 3) && body.getRandom().nextInt(3) == 0) {
            body.swing(InteractionHand.MAIN_HAND);
        }
        walk(target);
    }

    private interface CellTest {
        boolean wants(ServerLevel level, Colony colony, BlockPos floor);
    }

    /** A cell of one of the job's sites with work to do, tried a few at random (cheap each tick). */
    private BlockPos findCell(ServerLevel level, Colony colony, JobDef def, CellTest test) {
        ResourceLocation type = def.placeType().orElse(null);
        List<Site> sites = colony.sites.stream().filter(s -> s.type.equals(type)).toList();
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

    private boolean farmWork(ServerLevel level, Colony colony, BlockPos floor) {
        BlockState ground = level.getBlockState(floor);
        BlockState above = level.getBlockState(floor.above());
        if (above.getBlock() instanceof CropBlock crop) {
            return crop.isMaxAge(above);
        }
        return ground.getBlock() instanceof FarmBlock && above.isAir() && seedFor(colony, null) != null;
    }

    private boolean chopWork(ServerLevel level, Colony colony, BlockPos floor) {
        return log(level, floor) != null || level.getBlockState(floor.above()).isAir()
                && level.getBlockState(floor).is(BlockTags.DIRT) && sapling(colony) != null;
    }

    private static BlockPos log(ServerLevel level, BlockPos floor) {
        for (int dy = 1; dy <= 8; dy++) {
            if (level.getBlockState(floor.above(dy)).is(BlockTags.LOGS)) {
                return floor.above(dy);
            }
        }
        return null;
    }

    /** Does the job at {@link #job}, at the worker's speed. */
    private void act(ServerLevel level, Colony colony, Colonist c) {
        JobDef def = jobDef(c);
        if (def == null) {
            return;
        }
        double speed = Math.max(0.1, ColonySim.speed(colony, c, def, Defs.settings()));
        cooldown = (int) Math.max(5, 40 / speed);
        body.swing(InteractionHand.MAIN_HAND);
        body.getLookControl().setLookAt(job.getX() + 0.5, job.getY() + 0.5, job.getZ() + 0.5);
        BlockPos floor = job.below();
        switch (def.work()) {
            case "farm" -> harvest(level, colony, floor);
            case "chop" -> chop(level, colony, floor);
            case "build" -> {
                if (!colony.builds.isEmpty()) {
                    BuildOrder b = colony.builds.get(0);
                    Building.nextPiece(level, colony, b).filter(p -> p.pos().equals(job))
                            .ifPresent(p -> Building.place(level, colony, b, p));
                }
            }
            default -> { }
        }
        job = null;
        think = 0;
        Colonies.get(level.getServer()).setDirty();
    }

    private void harvest(ServerLevel level, Colony colony, BlockPos floor) {
        BlockPos at = floor.above();
        BlockState above = level.getBlockState(at);
        if (above.getBlock() instanceof CropBlock crop && crop.isMaxAge(above)) {
            for (ItemStack drop : Block.getDrops(above, level, at, null)) {
                colony.stock.add(BuiltInRegistries.ITEM.getKey(drop.getItem()), drop.getCount());
            }
            level.levelEvent(2001, at, Block.getId(above));
            Item seed = seedFor(colony, above.getBlock());
            if (seed != null && colony.stock.take(BuiltInRegistries.ITEM.getKey(seed), 1) == 1) {
                level.setBlock(at, crop.getStateForAge(0), 3);
            } else {
                level.removeBlock(at, false);
            }
            return;
        }
        if (above.isAir() && level.getBlockState(floor).getBlock() instanceof FarmBlock) {
            Item seed = seedFor(colony, null);
            if (seed instanceof BlockItem bi && colony.stock.take(BuiltInRegistries.ITEM.getKey(seed), 1) == 1) {
                level.setBlock(at, bi.getBlock().defaultBlockState(), 3);
            }
        }
    }

    /** The seed to plant: the crop's own, else any crop's seed the stores hold. */
    private static Item seedFor(Colony colony, Block crop) {
        if (crop != null) {
            Optional<CropDef> def = Defs.crop(BuiltInRegistries.BLOCK.getKey(crop));
            if (def.isPresent() && colony.stock.count(def.get().seed()) > 0) {
                return BuiltInRegistries.ITEM.get(def.get().seed());
            }
        }
        for (CropDef d : Defs.CROPS.entries().values()) {
            if (colony.stock.count(d.seed()) > 0) {
                return BuiltInRegistries.ITEM.get(d.seed());
            }
        }
        return null;
    }

    private static Item sapling(Colony colony) {
        for (var e : colony.stock.view().entrySet()) {
            Item it = BuiltInRegistries.ITEM.get(e.getKey());
            if (new ItemStack(it).is(ItemTags.SAPLINGS)) {
                return it;
            }
        }
        return null;
    }

    private void chop(ServerLevel level, Colony colony, BlockPos floor) {
        BlockPos log = log(level, floor);
        if (log != null) {
            BlockState s = level.getBlockState(log);
            for (ItemStack drop : Block.getDrops(s, level, log, null)) {
                colony.stock.add(BuiltInRegistries.ITEM.getKey(drop.getItem()), drop.getCount());
            }
            level.levelEvent(2001, log, Block.getId(s));
            level.removeBlock(log, false);
            return;
        }
        Item sap = sapling(colony);
        if (sap instanceof BlockItem bi && level.getBlockState(floor.above()).isAir()
                && colony.stock.take(BuiltInRegistries.ITEM.getKey(sap), 1) == 1) {
            level.setBlock(floor.above(), bi.getBlock().defaultBlockState(), 3);
        }
    }
}
