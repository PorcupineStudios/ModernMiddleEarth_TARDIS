package com.porcupinestudios.tardisrb.creature.silurian;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.tardisrb.TardisRB;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * The Silurians (docs/plans/silurians.md): cold folds them up and warmth rouses them, noise wakes a shelter and an elder's
 * word puts it back, the ground takes people to the cells, trust is earned and lost, eggs hatch only in the warm, and
 * every pod and cell of a generated shelter can be walked to. Tests with a core run one at a time: shelters hear far.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SilurianTests {
    private static final String EMPTY = "empty";
    private static final BlockPos CORE = new BlockPos(4, 2, 4);

    private SilurianTests() {}

    /** Clears shelters left by earlier tests, lays a floor and puts a core on it. */
    private static ShelterCoreEntity shelter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (ShelterCoreEntity old : Shelters.loaded(level)) {
            old.survey(true);
            old.pods().forEach(p -> level.removeBlock(p, false));
            old.cells().forEach(p -> level.removeBlock(p, false));
            level.removeBlock(old.getBlockPos(), false);
        }
        floor(helper);
        helper.setBlock(CORE, Silurians.CORE.get());
        return (ShelterCoreEntity) helper.getBlockEntity(CORE);
    }

    private static void floor(GameTestHelper helper) {
        for (int x = -2; x <= 10; x++) {
            for (int z = -2; z <= 10; z++) {
                helper.setBlock(x, 1, z, Blocks.DIRT);
                boolean edge = x == -2 || x == 10 || z == -2 || z == 10;
                for (int y = 2; y <= 5; y++) {
                    // walled in: they stroll, and can't climb back up
                    helper.setBlock(x, y, z, edge && y <= 3 ? Blocks.STONE : Blocks.AIR);
                }
            }
        }
    }

    private static PodEntity pod(GameTestHelper helper, BlockPos at, ResourceLocation caste) {
        BlockState s = Silurians.POD.get().defaultBlockState().setValue(PodBlock.FACING, Direction.SOUTH);
        helper.setBlock(at, s);
        helper.setBlock(at.above(), s.setValue(PodBlock.HALF, DoubleBlockHalf.UPPER));
        PodEntity pod = (PodEntity) helper.getBlockEntity(at);
        pod.setOccupant(Optional.ofNullable(caste));
        return pod;
    }

    private static Silurian silurian(GameTestHelper helper, BlockPos at, ResourceLocation caste) {
        Silurian s = helper.spawn(Silurians.SILURIAN.get(), at);
        s.setCaste(caste);
        return s;
    }

    /** A connected player in survival; {@link #leave} takes them out again. */
    private static ServerPlayer player(GameTestHelper helper, BlockPos at) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "silurian-test"), false);
        ServerPlayer p = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        p.server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        Vec3 v = helper.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(v.x, v.y, v.z, 0, 0);
        return p;
    }

    private static void leave(ServerPlayer p) {
        p.server.getPlayerList().remove(p);
    }

    // ---- data and bodies

    @GameTest(template = EMPTY, batch = "silurian")
    public static void silurianDataLoads(GameTestHelper helper) {
        for (ResourceLocation id : List.of(Silurians.WARRIOR, Silurians.SCHOLAR, Silurians.ELDER)) {
            helper.assertTrue(SilurianData.castes().containsKey(id), "caste missing: " + id);
        }
        helper.assertTrue(SilurianData.trades().size() >= 9, "trades: " + SilurianData.trades().size());
        helper.assertTrue(SilurianData.settings().trust().gifts().size() > 5, "gifts from the settings file");
        Silurian s = silurian(helper, new BlockPos(1, 2, 1), Silurians.WARRIOR);
        helper.assertTrue(s.masked() && s.getMainHandItem().is(Silurians.HEAT_RAY.get()), "a warrior is masked and armed");
        s.hurt(s.damageSources().magic(), s.getMaxHealth() * 0.6F);
        helper.assertFalse(s.masked(), "its mask breaks off under half health");
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = "silurian")
    public static void coldFoldsThemAndWarmthRouses(GameTestHelper helper) {
        floor(helper);
        Silurian s = silurian(helper, new BlockPos(2, 2, 2), Silurians.WARRIOR);
        s.heat().set(5);
        double before = s.heat().degrees();
        var ball = EntityType.SNOWBALL.create(helper.getLevel());
        s.hurt(s.damageSources().thrown(ball, null), 0);
        helper.assertTrue(s.heat().degrees() < before && s.heat().torpid(), "a snowball chills it into torpor");
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(4, 2, 2));
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(s.torpid() && s.canBeLeashed(), "torpid, and can be led");
            s.setTarget(pig);
            helper.assertTrue(s.getTarget() == null, "torpid, it takes no target");
            s.heat().set(6);
            helper.assertTrue(s.heat().torpid(), "it needs more warmth to get up than it lost to fold");
            s.heat().set(30);
            helper.assertTrue(s.heat().vigour() == 1, "full of vigour when warm");
        });
        helper.runAfterDelay(4, () -> {
            helper.assertFalse(s.torpid(), "up again");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = "silurian")
    public static void venomRunsItsCourse(GameTestHelper helper) {
        helper.assertTrue(Venom.stage(3600, 3600) == 0 && Venom.stage(2000, 3600) == 1 && Venom.stage(500, 3600) == 2,
                "three stages");
        floor(helper);
        ServerPlayer p = player(helper, new BlockPos(2, 2, 2));
        p.addEffect(new MobEffectInstance(Silurians.VENOM, 600));
        p.removeEffectsCuredBy(net.neoforged.neoforge.common.EffectCures.MILK);
        helper.assertTrue(p.hasEffect(Silurians.VENOM), "milk is no cure");
        new ItemStack(Silurians.ANTIDOTE.get()).finishUsingItem(helper.getLevel(), p);
        helper.assertFalse(p.hasEffect(Silurians.VENOM), "the antidote is");
        p.addEffect(new MobEffectInstance(Silurians.VENOM, 2));
        for (int i = 0; i < 4; i++) {
            p.doTick();
        }
        helper.assertTrue(p.hasEffect(Silurians.BLOOD), "outlived, it leaves Silurian blood");
        leave(p);
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = "silurian")
    public static void heatRayBurnsAndWarms(GameTestHelper helper) {
        floor(helper);
        Silurian s = silurian(helper, new BlockPos(1, 2, 2), Silurians.WARRIOR);
        s.setNoAi(true);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(6, 2, 2));
        Vec3 from = s.getEyePosition();
        var hit = HeatRay.fire(helper.getLevel(), s, from, pig.getBoundingBox().getCenter().subtract(from).normalize(), 4);
        helper.assertTrue(hit == pig && pig.getHealth() < pig.getMaxHealth() && pig.isOnFire(), "the pig burns");
        Silurian cold = silurian(helper, new BlockPos(1, 2, 6), Silurians.WARRIOR);
        cold.heat().set(0);
        cold.setNoAi(true);
        Vec3 way = cold.getBoundingBox().getCenter().subtract(from).normalize();
        HeatRay.fire(helper.getLevel(), s, from, way, 4);
        helper.assertTrue(cold.heat().degrees() >= 9 && cold.getHealth() == cold.getMaxHealth(), "a ray warms one of its own");
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = "silurian")
    public static void theEyeNeedsYourGaze(GameTestHelper helper) {
        Vec3 at = new Vec3(0, 0, 8);
        helper.assertTrue(SilurianGoals.meets(new Vec3(0, 0, 1), Vec3.ZERO, at, 0.94), "looking at it");
        helper.assertFalse(SilurianGoals.meets(new Vec3(1, 0, 1), Vec3.ZERO, at, 0.94), "looking away");
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = "silurian")
    public static void eggsHatchOnlyWarm(GameTestHelper helper) {
        floor(helper);
        BlockPos egg = new BlockPos(3, 2, 3);
        helper.setBlock(egg, Silurians.EGG.get());
        for (Direction d : Direction.values()) {
            helper.setBlock(egg.relative(d), Blocks.STONE);
        }
        // light is worked out a little after blocks change, so both readings are waited for
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(warmth(helper, egg) < RaptorEggBlock.WARM, "too cold by itself: " + warmth(helper, egg)))
                .thenExecute(() -> helper.setBlock(egg.north(), Silurians.LAMP.get()))
                .thenWaitUntil(() -> helper.assertTrue(warmth(helper, egg) >= RaptorEggBlock.WARM, "warm by a lamp: " + warmth(helper, egg)))
                .thenExecute(() -> {
                    ServerPlayer p = player(helper, new BlockPos(5, 2, 3));
                    for (int i = 0; i < 3; i++) {
                        RaptorEggBlock.grow(helper.getBlockState(egg), helper.getLevel(), helper.absolutePos(egg));
                    }
                    helper.assertBlockPresent(Blocks.AIR, egg);
                    ShelterRaptor r = helper.getEntities(Silurians.RAPTOR.get(), egg, 3).get(0);
                    helper.assertTrue(r.isBaby() && r.isOwnedBy(p), "the hatchling takes to the player beside it");
                    leave(p);
                })
                .thenSucceed();
    }

    private static float warmth(GameTestHelper helper, BlockPos at) {
        return BodyHeat.ambient(helper.getLevel(), helper.absolutePos(at));
    }

    // ---- the shelter

    @GameTest(template = EMPTY, batch = "silurian_noise")
    public static void noiseWakesAndFades(GameTestHelper helper) {
        ShelterCoreEntity core = shelter(helper);
        helper.assertTrue(core.phase() == ShelterPhase.DORMANT, "quiet at first");
        core.disturb(50);
        helper.assertTrue(core.phase() == ShelterPhase.STIRRING, "stirring: " + core.noise());
        core.disturb(60);
        helper.assertTrue(core.phase() == ShelterPhase.AWAKE, "awake: " + core.noise());
        helper.assertTrue(Math.abs(new Noise(100, 0).at(6000, 6000) - 50) < 0.01, "half of it is gone after a half life");
        helper.assertTrue(Noise.heard(1, 24, 48) == 0.5F && Noise.heard(1, 50, 48) == 0, "loudness falls with distance");
        core.sleep();
        core.disturb(500);
        helper.assertTrue(core.phase() == ShelterPhase.SLEEPING, "deaf once put to sleep");
        core.rouse();
        // a block broken by its door is heard through the game's own events
        helper.getLevel().destroyBlock(helper.absolutePos(new BlockPos(6, 1, 6)), false);
        helper.assertTrue(core.noise() > 0.5F, "it heard a block break: " + core.noise());
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = "silurian_pods", timeoutTicks = 900)
    public static void podsOpenAndFillAgain(GameTestHelper helper) {
        ShelterCoreEntity core = shelter(helper);
        PodEntity warrior = pod(helper, new BlockPos(1, 2, 1), Silurians.WARRIOR);
        PodEntity elder = pod(helper, new BlockPos(7, 2, 1), Silurians.ELDER);
        core.survey(true);
        TestArea.whenLoaded(helper, new BlockPos(-2, 0, -2), new BlockPos(10, 0, 10), 1, () -> {
            core.disturb(60);
            long start = helper.getTick();
            helper.startSequence()
                    .thenWaitUntil(() -> helper.assertTrue(elder.occupant().isEmpty(), "the elder gets up first"))
                    .thenExecute(() -> helper.assertTrue(warrior.occupant().isPresent(), "warriors sleep on while it only stirs"))
                    .thenExecute(() -> core.disturb(60))
                    .thenWaitUntil(() -> helper.assertTrue(warrior.occupant().isEmpty(), "now the warrior"))
                    .thenExecute(core::sleep)
                    .thenWaitUntil(() -> helper.assertTrue(warrior.occupant().isPresent() && elder.occupant().isPresent()
                            && helper.getEntities(Silurians.SILURIAN.get(), CORE, 12).isEmpty(), "both back in their pods: "
                            + warrior.occupant() + elder.occupant() + " after " + (helper.getTick() - start) + ", "
                            + helper.getEntities(Silurians.SILURIAN.get(), CORE, 12).stream().map(s -> s.casteId().getPath() + " at "
                                    + helper.relativePos(s.blockPosition()) + " heat " + s.heat().degrees() + " " + s.getTarget()).toList()))
                    .thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "silurian_snare", timeoutTicks = 400)
    public static void theGroundTakesYouToTheCells(GameTestHelper helper) {
        ShelterCoreEntity core = shelter(helper);
        BlockPos cell = new BlockPos(9, 2, 9);
        helper.setBlock(cell, Silurians.RESTRAINT.get());
        core.survey(true);
        TestArea.whenLoaded(helper, new BlockPos(-2, 0, -2), new BlockPos(10, 0, 10), 1, () -> {
            Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 2, 1));
            core.take(helper.getLevel(), pig);
            helper.succeedWhen(() -> helper.assertTrue(pig.blockPosition().closerThan(helper.absolutePos(cell), 1.6),
                    "in the cells: " + pig.position()));
        });
    }

    @GameTest(template = EMPTY, batch = "silurian_trust", timeoutTicks = 400)
    public static void trustIsEarnedAndLost(GameTestHelper helper) {
        ShelterCoreEntity core = shelter(helper);
        ServerPlayer p = player(helper, new BlockPos(2, 2, 4));
        Silurian elder = silurian(helper, new BlockPos(2, 2, 2), Silurians.ELDER);
        elder.setHome(core.getBlockPos());
        Silurian warrior = silurian(helper, new BlockPos(7, 2, 7), Silurians.WARRIOR);
        warrior.setHome(core.getBlockPos());
        warrior.setNoAi(true);
        helper.assertTrue(Shelters.enemy(warrior, core, p), "a stranger is an enemy");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.WHITE_BANNER));
        helper.assertFalse(Shelters.enemy(warrior, core, p), "a white banner asks to talk");
        ask(p, elder, SilurianTalk.Choice.TREATY);
        helper.assertFalse(core.treaty(p), "no treaty for a stranger");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND, 8));
        for (int i = 0; i < 4; i++) {
            ask(p, elder, SilurianTalk.Choice.GIFT);
        }
        helper.assertTrue(core.standing(p) == 25 && p.getMainHandItem().getCount() == 5,
                "gifts count up to the day's limit: " + core.standing(p) + ", " + p.getMainHandItem());
        core.change(p, 20);
        ask(p, elder, SilurianTalk.Choice.TREATY);
        helper.assertTrue(core.treaty(p) && Shelters.passes(p), "a treaty, and the seal that opens doors");
        core.change(p, 30);
        SilurianTalk.askToSwear(p, warrior);
        helper.assertTrue(warrior.sworn().filter(p.getUUID()::equals).isPresent(), "a warrior swears");
        elder.hurt(p.damageSources().playerAttack(p), 1);
        helper.assertTrue(core.standing(p) == 71, "a blow costs some: " + core.standing(p));
        core.change(p, -100);
        helper.assertFalse(core.treaty(p), "blood ends the treaty");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.WHITE_BANNER));
        p.getInventory().clearOrCountMatchingItems(i -> i.is(Silurians.SEAL.get()), -1, p.inventoryMenu.getCraftSlots());
        helper.assertTrue(Shelters.enemy(warrior, core, p), "and no banner helps right after");
        // brought home alive, a prisoner is worth something, once
        int before = core.standing(p);
        Silurian captive = silurian(helper, new BlockPos(5, 2, 5), Silurians.WARRIOR);
        captive.heat().set(0);
        TestArea.whenLoaded(helper, new BlockPos(-2, 0, -2), new BlockPos(10, 0, 10), 1, () -> helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(captive.torpid(), "it folds up"))
                .thenExecute(() -> {
                    captive.setLeashedTo(p, true);
                    helper.assertTrue(captive.ransom(), "led away torpid");
                })
                .thenWaitUntil(() -> helper.assertTrue(core.standing(p) >= before + 30, "home again: " + core.standing(p)))
                .thenExecute(() -> {
                    helper.assertFalse(captive.ransom() || captive.isLeashed(), "only once");
                    leave(p);
                })
                .thenSucceed());
    }

    private static void ask(ServerPlayer p, Silurian elder, SilurianTalk.Choice choice) {
        SilurianTalk.choose(p, new SilurianNet.Choose(elder.getId(), choice.ordinal()));
    }

    /** Any seed's shelter has what it needs, and all of it can be walked to from the lift. */
    @GameTest(template = EMPTY, batch = "silurian")
    public static void everySheltersPlanHoldsTogether(GameTestHelper helper) {
        for (long seed = 1; seed <= 20; seed++) {
            ShelterPlan plan = new ShelterPlan(seed * 7919);
            int r = ShelterPlan.REACH;
            Set<BlockPos> pods = new HashSet<>();
            int cells = 0;
            int chests = 0;
            int eggs = 0;
            for (int x = -r; x <= r; x++) {
                for (int y = 1; y <= 3; y++) {
                    for (int z = -r; z <= r; z++) {
                        BlockState s = plan.at(x, y, z);
                        if (s == null) {
                            continue;
                        }
                        helper.assertTrue(Math.max(Math.abs(x), Math.abs(z)) < r, "walls inside the piece's box");
                        if (s.is(Silurians.POD.get()) && s.getValue(PodBlock.HALF) == DoubleBlockHalf.LOWER) {
                            BlockPos front = new BlockPos(x, y, z).relative(s.getValue(PodBlock.FACING));
                            pods.add(front);
                        }
                        cells += s.is(Silurians.RESTRAINT.get()) ? 1 : 0;
                        chests += s.is(Blocks.CHEST) ? 1 : 0;
                        eggs += s.is(Silurians.EGG.get()) ? 1 : 0;
                    }
                }
            }
            helper.assertTrue(plan.at(0, 1, 0).is(Silurians.CORE.get()), "the core in the middle");
            helper.assertTrue(plan.at(ShelterPlan.LIFT_X, 1, ShelterPlan.LIFT_Z).is(Silurians.LIFT.get()), "the lift");
            helper.assertTrue(pods.size() >= 15 && cells == 3 && chests == 3 && eggs > 0, "seed " + seed + ": " + pods.size()
                    + " pods, " + cells + " cells, " + chests + " chests, " + eggs + " eggs");
            Set<BlockPos> walked = walk(plan);
            for (BlockPos p : pods) {
                helper.assertTrue(walked.contains(p), "seed " + seed + ": nobody can reach the pod at " + p);
            }
        }
        helper.succeed();
    }

    private static Set<BlockPos> walk(ShelterPlan plan) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(new BlockPos(3, 1, 3)));
        while (!next.isEmpty()) {
            BlockPos p = next.poll();
            if (!seen.add(p)) {
                continue;
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = p.relative(d);
                if (open(plan.at(n.getX(), 1, n.getZ())) && open(plan.at(n.getX(), 2, n.getZ()))) {
                    next.add(n);
                }
            }
        }
        return seen;
    }

    private static boolean open(BlockState s) {
        return s != null && (s.isAir() || s.is(Silurians.BARRIER.get()) || s.is(Blocks.MOSS_CARPET) || s.is(Silurians.EGG.get())
                || s.is(Silurians.LIFT.get()) || s.is(Silurians.SLAB.get()));
    }
}
