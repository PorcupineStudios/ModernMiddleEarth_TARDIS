package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.ringbearer.api.paradox.ParadoxAction;
import com.porcupinestudios.ringbearer.api.paradox.Past;
import com.porcupinestudios.ringbearer.api.record.BlockChange;
import com.porcupinestudios.ringbearer.api.record.BlockLog;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.time.ParadoxEffects;
import com.porcupinestudios.tardisrb.time.PastTuning;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The block recorder, past worlds, portals in the past, and the paradox meter (docs/plans/past-worlds-and-paradox.md,
 * tardis/docs/time-travel.md).
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PastWorldTests {
    private PastWorldTests() {}

    /**
     * The recorder keeps every change with who made it, merges a block changed twice in one tick, and answers the
     * block as it was at any moment (the first change after it); sealing to disk keeps the answers.
     */
    @GameTest(template = "platform")
    public static void theRecorderRemembersEveryBlock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockLog log = BlockLog.get(server);
        helper.assertTrue(BlockLog.active() == log, "the recorder isn't running");
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        long t0 = TimeTravel.now(server);
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState()); // same tick: one change, air -> dirt
        UUID who = UUID.randomUUID();
        log.claim(level, pos, BlockLog.player(who));
        helper.runAfterDelay(3, () -> {
            level.setBlockAndUpdate(pos, Blocks.GOLD_BLOCK.defaultBlockState());
            long t1 = TimeTravel.now(server);
            BlockChange first = log.firstChangeAfter(Level.OVERWORLD, pos, t0 - 1);
            helper.assertTrue(first != null && first.after().is(Blocks.DIRT) && first.before().isAir(),
                    "first change: " + first);
            helper.assertTrue(first.byPlayer() && first.actor().equals(BlockLog.player(who)), "actor: " + first);
            BlockChange second = log.firstChangeAfter(Level.OVERWORLD, pos, t0);
            helper.assertTrue(second != null && second.tick() == t1 && second.before().is(Blocks.DIRT),
                    "second change: " + second);
            log.sealAll();
            BlockChange sealed = log.firstChangeAfter(Level.OVERWORLD, pos, t0);
            helper.assertTrue(sealed != null && sealed.after().is(Blocks.GOLD_BLOCK) && !sealed.byPlayer(),
                    "after sealing: " + sealed);
            helper.succeed();
        });
    }

    /**
     * Done-when (past worlds): the past of the Overworld at a moment shows a block as it was then, though the present
     * has changed it since; a past at a later moment shows the change. Each past closes and its folder goes.
     */
    @GameTest(template = "platform", timeoutTicks = 200)
    public static void aPastWorldShowsTheBlocksOfItsMoment(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        // players' changes (natural ones within recorder.mergeTicks are kept as one)
        String builder = BlockLog.player(UUID.randomUUID());
        level.setBlockAndUpdate(pos, Blocks.GLASS.defaultBlockState());
        BlockLog.get(server).claim(level, pos, builder);
        long before = TimeTravel.now(server);
        helper.runAfterDelay(2, () -> {
            level.setBlockAndUpdate(pos, Blocks.EMERALD_BLOCK.defaultBlockState());
            BlockLog.get(server).claim(level, pos, builder);
            long changed = TimeTravel.now(server);
            helper.runAfterDelay(2, () -> {
                long now = TimeTravel.now(server);
                ServerLevel then = PastWorlds.open(server, Level.OVERWORLD, UUID.randomUUID(), before, now);
                ServerLevel later = PastWorlds.open(server, Level.OVERWORLD, UUID.randomUUID(), changed, now);
                helper.assertTrue(then != null && later != null, "no past opened");
                helper.assertTrue(PastWorlds.isPast(then.dimension()), "not a past: " + then.dimension());
                then.getChunk(pos);
                later.getChunk(pos);
                helper.assertTrue(then.getBlockState(pos).is(Blocks.GLASS), "the past at " + before + " has "
                        + then.getBlockState(pos) + " where glass was");
                helper.assertTrue(later.getBlockState(pos).is(Blocks.EMERALD_BLOCK), "the past at " + changed
                        + " has " + later.getBlockState(pos));
                helper.assertTrue(level.getBlockState(pos).is(Blocks.EMERALD_BLOCK), "the present changed");
                PastWorlds.Info info = PastWorlds.info(server, then.dimension()).orElseThrow();
                PastWorlds.close(server, info);
                PastWorlds.close(server, PastWorlds.info(server, later.dimension()).orElseThrow());
                helper.assertTrue(server.getLevel(info.key()) == null, "the past is still open");
                helper.succeed();
            });
        });
    }

    /**
     * Done-when (portals): in a past Overworld, a nether portal leads to the past Nether (built there, never in the
     * present), any transition into an ordinary dimension is taken to its past, and the TARDIS interior stays itself.
     */
    @GameTest(template = "platform", timeoutTicks = 200)
    public static void portalsInThePastLeadToThePast(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        UUID crew = UUID.randomUUID();
        long now = TimeTravel.now(server);
        ServerLevel past = PastWorlds.open(server, Level.OVERWORLD, crew, Math.max(0, now - 10), now);
        helper.assertTrue(past != null, "no past");
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        past.getChunk(at);
        Entity stand = EntityType.ARMOR_STAND.create(past);
        stand.moveTo(Vec3.atBottomCenterOf(at));
        past.addFreshEntity(stand);
        DimensionTransition t = ((NetherPortalBlock) Blocks.NETHER_PORTAL).getPortalDestination(past, stand, at);
        ResourceKeyCheck.same(helper, t == null ? null : t.newLevel().dimension(),
                PastWorlds.keyOf(Level.NETHER, crew, Math.max(0, now - 10)), "the nether portal leads to");
        ServerLevel nether = server.getLevel(Level.NETHER);
        DimensionTransition plain = new DimensionTransition(nether, stand.position(), Vec3.ZERO, 0, 0,
                DimensionTransition.DO_NOTHING);
        ResourceKeyCheck.same(helper, PastWorlds.remap(stand, plain).newLevel().dimension(),
                PastWorlds.keyOf(Level.NETHER, crew, Math.max(0, now - 10)), "a transition to the Nether goes to");
        Optional<ServerLevel> interior = Interiors.level(server);
        if (interior.isPresent()) {
            DimensionTransition in = new DimensionTransition(interior.get(), Vec3.ZERO, Vec3.ZERO, 0, 0,
                    DimensionTransition.DO_NOTHING);
            ResourceKeyCheck.same(helper, PastWorlds.remap(stand, in).newLevel().dimension(), Interiors.DIMENSION,
                    "the TARDIS interior from a past is");
        }
        stand.discard();
        for (PastWorlds.Info i : PastWorlds.all(server)) {
            if (i.crew().equals(crew)) {
                PastWorlds.close(server, i);
            }
        }
        helper.succeed();
    }

    /**
     * Done-when (paradox): breaking a block a player changes later costs points (more with heat), a block nobody
     * touches again is free, the stages follow the meter, spin-up and the collapse wall grow with it, and a past at the
     * meter's max collapses (closes).
     */
    @GameTest(template = "platform", timeoutTicks = 200)
    public static void paradoxPricesWhatIsToCome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer player = TimeTravelTests.mockPlayer(helper);
        BlockPos later = helper.absolutePos(new BlockPos(1, 2, 2));
        BlockPos free = helper.absolutePos(new BlockPos(3, 2, 3));
        long moment = TimeTravel.now(server);
        // tick 1 must lie further back than time_travel.present_within, or the trip below is "the present"
        long wait = Math.max(2, TardisContent.tuning().timeTravel().presentWithin() + 10 - moment);
        helper.runAfterDelay(wait, () -> {
            level.setBlockAndUpdate(later, Blocks.OAK_PLANKS.defaultBlockState());
            BlockLog.get(server).claim(level, later, BlockLog.player(UUID.randomUUID()));
            Past past = new Past(PastWorlds.pastId(UUID.randomUUID(), moment), Level.OVERWORLD, moment);
            Paradox paradox = Paradox.get(server);
            Paradox.Outcome dup = paradox.judge(server, ParadoxAction.block(player, past, ParadoxAction.BREAK,
                    level, later, Blocks.AIR.defaultBlockState(), List.of(new ItemStack(Items.DIAMOND, 64))));
            helper.assertTrue(dup.paradoxical() && !dup.refused(), "breaking what a player changes later: " + dup);
            Paradox.Outcome dup2 = paradox.judge(server, ParadoxAction.block(player, past, ParadoxAction.BREAK,
                    level, later, Blocks.AIR.defaultBlockState(), List.of(new ItemStack(Items.DIAMOND, 64))));
            helper.assertTrue(dup2.points() > dup.points(), "heat: " + dup.points() + " then " + dup2.points());
            Paradox.Outcome ok = paradox.judge(server, ParadoxAction.block(player, past, ParadoxAction.BREAK,
                    level, free, Blocks.AIR.defaultBlockState(), List.of()));
            helper.assertTrue(!ok.paradoxical() && ok.points() == 0, "a block nobody touches again: " + ok);
            paradox.close(past.id());
            PastTuning.Stages s = PastTuning.get().stages();
            double max = Paradox.settings().max();
            helper.assertTrue(ParadoxEffects.stage(0) == 0 && ParadoxEffects.stage(s.fraying()) == 2
                    && ParadoxEffects.stage(s.collapseComing()) == 4 && ParadoxEffects.stage(max) == 5,
                    "stages don't follow the meter");
            PastTuning.Escape e = PastTuning.get().escape();
            helper.assertTrue(e.spinUp(s.unease(), max) == 0 && e.spinUp(max, max) > e.spinUp(e.spinUpFrom(), max)
                    && e.wall(e.wallFrom() - 1, max) == 0 && e.wall(max, max) > 0, "escape doesn't grow");
            // a traveller sent back stands in the past of the Overworld; at the meter's max it collapses on them
            UUID crew = UUID.randomUUID();
            TimeTravel.send(player, 1, Optional.of(crew));
            ResourceKeyCheck.same(helper, player.level().dimension(), PastWorlds.keyOf(Level.OVERWORLD, crew, 1),
                    "the traveller stands in");
            String id = PastWorlds.pastId(crew, 1);
            net.minecraft.resources.ResourceKey<Level> key = player.level().dimension();
            paradox.set(id, max);
            helper.runAfterDelay(25, () -> {
                try {
                    helper.assertTrue(server.getLevel(key) == null, "the past didn't collapse");
                    helper.assertTrue(paradox.meter(id) == 0, "the meter outlived its past");
                    helper.assertTrue(!PastWorlds.isPast(player.level().dimension()), "the traveller is still there");
                    helper.succeed();
                } finally {
                    TimeTravel.home(player);
                    server.getPlayerList().remove(player);
                }
            });
        });
    }

    /** Assertions on dimension keys with readable messages. */
    private static final class ResourceKeyCheck {
        static void same(GameTestHelper helper, Object actual, Object expected, String what) {
            helper.assertTrue(expected.equals(actual), what + " " + actual + ", not " + expected);
        }
    }
}
