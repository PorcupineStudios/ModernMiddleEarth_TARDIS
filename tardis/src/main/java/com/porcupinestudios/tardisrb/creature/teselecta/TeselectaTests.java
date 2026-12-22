package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.gametest.TimeTravelTests;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Teselecta, mechanic by mechanic (docs/plans/teselecta.md). */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TeselectaTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "teselecta";

    private TeselectaTests() {}

    private static Teselecta machine(GameTestHelper helper, int x, int z) {
        Teselecta m = helper.spawn(TeselectaContent.TESELECTA.get(), new BlockPos(x, 2, z));
        m.setHealth(m.getMaxHealth());
        m.setPower(TeselectaTuning.get().power().max());
        return m;
    }

    private static ServerPlayer player(GameTestHelper helper, int x, int z) {
        ServerPlayer p = TimeTravelTests.mockPlayer(helper);
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(helper.absoluteVec(new Vec3(x + 0.5, 2, z + 0.5)));
        return p;
    }

    /** No player is near a test: keeps the chunks round {@code at} ticking for those who move about. */
    private static void keepGoing(ServerLevel level, BlockPos at) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                level.setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, true);
            }
        }
    }

    private static void goHome(ServerPlayer p) {
        p.getServer().getPlayerList().remove(p);
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void dataLoads(GameTestHelper helper) {
        helper.assertTrue(TeselectaTuning.get().repairs(new ItemStack(TeselectaContent.TILE.get())) > 0,
                "tuning.json read: tiles mend it");
        helper.assertTrue(TeselectaTuning.get().inside().eyes().windows().size() == 2, "two eyes");
        helper.assertTrue(Justice.CRIMES.entries().size() >= 8 && Justice.CRIMES.lastErrors().isEmpty(),
                "crimes read: " + Justice.CRIMES.lastErrors());
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void takesAndRemembersAShape(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(4, 2, 4));
        int at = m.remember(Disguises.of(pig).orElseThrow());
        int before = m.power();
        m.shiftTo(at, null);
        helper.assertTrue(m.getBbHeight() == pig.getBbHeight(), "as tall as the pig: " + m.getBbHeight());
        helper.assertTrue(m.power() == before - TeselectaTuning.get().power().shift(), "it cost power");
        CompoundTag saved = new CompoundTag();
        m.addAdditionalSaveData(saved);
        Teselecta other = machine(helper, 1, 4);
        other.readAdditionalSaveData(saved);
        helper.assertTrue(other.shapes().equals(m.shapes()) && other.shapes().size() == 1, "shapes are saved");
        m.toggleShape(null);
        helper.assertFalse(Disguises.isDisguised(m), "and back into itself");
        helper.assertFalse(m.fits(Disguises.of(EntityType.GHAST)), "a ghast is too big for it");
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void shutsDownAndIsMended(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        m.setCrew(Teselecta.Crew.JUSTICE);
        m.shift(Disguises.of(EntityType.VILLAGER), null);
        m.hurt(helper.getLevel().damageSources().magic(), 10000);
        helper.assertTrue(m.isAlive() && m.offline(), "beaten, it shuts down instead of dying");
        helper.assertTrue(m.crew() == Teselecta.Crew.ADRIFT, "its officers leave it");
        helper.assertFalse(Disguises.isDisguised(m), "its shape drops");
        m.setPower(TeselectaTuning.get().power().rebootAt());
        ServerPlayer p = player(helper, 3, 3);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TeselectaContent.TILE.get(), 16));
        for (int i = 0; i < 6 && m.offline(); i++) {
            m.interact(p, InteractionHand.MAIN_HAND);
        }
        helper.assertFalse(m.offline(), "mended and powered, it starts");
        helper.assertTrue(m.crew() == Teselecta.Crew.OWNED && p.getUUID().equals(m.vessel().captain()),
                "for whoever mended it");
        goHome(p);
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void beamGivesThemHell(GameTestHelper helper) {
        Teselecta m = machine(helper, 1, 1);
        keepGoing(helper.getLevel(), m.blockPosition());
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 4));
        helper.onEachTick(() -> {
            if (zombie.isAlive()) {
                m.beam(zombie);
            }
        });
        // however long the chunks take to start ticking
        helper.succeedWhen(() -> {
            helper.assertTrue(zombie.getLastDamageSource() != null
                    && zombie.getLastDamageSource().getDirectEntity() == m, "it burns");
            helper.assertTrue(m.power() < TeselectaTuning.get().power().max(), "and drains the machine");
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void miniaturisesIntoItsInside(GameTestHelper helper) {
        Teselecta m = machine(helper, 1, 1);
        keepGoing(helper.getLevel(), m.blockPosition());
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(4, 2, 4));
        var id = pig.getUUID();
        m.miniaturise(pig, null);
        helper.assertTrue(Fleet.isShrinking(pig), "shrinking");
        helper.succeedWhen(() -> {
            List<LivingEntity> aboard = Fleet.get(m.getServer()).aboard(m.getServer(), m.vessel());
            LivingEntity there = aboard.stream().filter(e -> e.getUUID().equals(id)).findFirst().orElse(null);
            helper.assertTrue(there != null, "the pig is aboard: " + aboard);
            helper.assertTrue(there.getBbHeight() == EntityType.PIG.getHeight(), "its own size again, in there");
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void pilotSeesThroughItsEyesAndIsSafe(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        keepGoing(helper.getLevel(), m.blockPosition());
        ServerPlayer p = player(helper, 3, 3);
        helper.assertTrue(m.mobInteract(p, InteractionHand.MAIN_HAND)
                == net.minecraft.world.InteractionResult.PASS && !m.isVehicle(), "a stranger can't get in");
        m.claim(p);
        m.mobInteract(p, InteractionHand.MAIN_HAND);
        helper.assertTrue(m.getControllingPassenger() == p, "its captain is at the controls");
        m.positionRider(p);
        helper.assertTrue(Math.abs(p.getEyeY() - m.getEyeY()) < 0.01, "looking out of its eyes");
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 4));
        zombie.setTarget(p);
        helper.assertTrue(zombie.getTarget() == null, "nobody can see the pilot");
        float hull = m.getHealth();
        helper.succeedWhen(() -> { // the first blow to land, once a new player's three safe seconds are over
            p.hurt(helper.getLevel().damageSources().mobAttack(zombie), 12);
            helper.assertTrue(p.getHealth() == p.getMaxHealth() && m.getHealth() < hull,
                    "the hull takes the blow: " + p.getHealth() + ", " + hull + " to " + m.getHealth());
            m.shutDown();
            helper.assertFalse(p.isPassenger(), "a dead machine lets its pilot out");
            goHome(p);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void antibodiesKillTheUnauthorised(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        Fleet fleet = Fleet.get(m.getServer());
        ServerLevel inside = fleet.ensure(m.getServer(), m.vessel()).orElseThrow();
        Vec3 at = Vec3.atBottomCenterOf(m.vessel().corner().offset(TeselectaTuning.get().inside().receiver()));
        Villager stranger = EntityType.VILLAGER.create(inside);
        Villager guest = EntityType.VILLAGER.create(inside);
        guest.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TeselectaContent.WRISTBAND.get()));
        helper.assertTrue(Fleet.cleared(guest, m.vessel()) && !Fleet.cleared(stranger, m.vessel()),
                "a wristband is what counts");
        Antibody antibody = TeselectaContent.ANTIBODY.get().create(inside);
        stranger.moveTo(at.add(1, 0, -2));
        guest.moveTo(at.add(-1, 0, -2));
        antibody.moveTo(at.add(0, 2, -4));
        stranger.setNoAi(true);
        guest.setNoAi(true);
        keepGoing(inside, BlockPos.containing(at));
        for (LivingEntity e : List.of(stranger, guest, antibody)) {
            inside.addFreshEntity(e);
        }
        helper.succeedWhen(() -> {
            helper.assertTrue(stranger.isDeadOrDying(), "the stranger is destroyed: " + stranger.getHealth()
                    + ", antibody on " + antibody.intruder());
            helper.assertTrue(guest.getHealth() == guest.getMaxHealth(), "the guest is left alone");
            antibody.discard();
            guest.discard();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void officersPunishAWarCriminal(GameTestHelper helper) {
        Teselecta m = machine(helper, 1, 1);
        Pillager criminal = helper.spawnWithNoFreeWill(EntityType.PILLAGER, new BlockPos(4, 2, 4));
        criminal.setNoAi(true);
        keepGoing(helper.getLevel(), m.blockPosition());
        helper.assertTrue(criminal.getType().is(Crime.WAR_CRIMINALS), "a pillager is one");
        m.setCrew(Teselecta.Crew.JUSTICE);
        m.shift(Disguises.of(EntityType.VILLAGER), null);
        Mission mission = new Mission(Mission.Kind.PATROL, criminal.getUUID());
        m.setMission(mission);
        boolean[] face = new boolean[1];
        helper.onEachTick(() -> face[0] |= Disguises.get(m).type().getPath().equals("pillager"));
        helper.succeedWhen(() -> {
            helper.assertTrue(criminal.isDeadOrDying(), "sentence carried out; phase " + mission.phase() + ", health "
                    + criminal.getHealth() + ", " + m.distanceTo(criminal) + " away, beam on " + m.beamTarget()
                    + ", power " + m.power() + ", can " + m.canBeam(criminal));
            helper.assertTrue(face[0], "wearing its face");
            helper.assertTrue(mission.phase() == Mission.Phase.DEPART, "and leaving");
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void officersAreSetDownNearerWhenStuck(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // on a floor of its own, over the other tests' heads
        BlockPos floor = helper.absolutePos(new BlockPos(1, 30, 1));
        List<BlockPos> built = new java.util.ArrayList<>();
        BlockPos.betweenClosed(floor.offset(-12, 0, -12), floor.offset(12, 0, 12)).forEach(p -> built.add(p.immutable()));
        // a ring round the criminal, too high to climb and open at the top
        for (BlockPos p : BlockPos.betweenClosed(floor.offset(-1, 1, -1), floor.offset(1, 3, 1))) {
            if (p.getX() != floor.getX() || p.getZ() != floor.getZ()) {
                built.add(p.immutable());
            }
        }
        built.forEach(p -> level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState()));
        keepGoing(level, floor);
        Pillager criminal = EntityType.PILLAGER.create(level);
        criminal.setNoAi(true);
        criminal.moveTo(Vec3.atBottomCenterOf(floor.above()));
        level.addFreshEntity(criminal);
        Teselecta m = machine(helper, 1, 1);
        m.moveTo(Vec3.atBottomCenterOf(floor.offset(11, 1, 0)));
        m.setCrew(Teselecta.Crew.JUSTICE);
        m.setMission(new Mission(Mission.Kind.PATROL, criminal.getUUID()));
        Vec3[] last = {m.position()};
        boolean[] setDown = new boolean[1];
        helper.onEachTick(() -> {
            // further than it can walk in a tick
            setDown[0] |= m.position().distanceTo(last[0]) > 1.5 && m.distanceTo(criminal) < 10;
            last[0] = m.position();
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(setDown[0], "still stuck: " + (m.mission() == null ? "no mission" : m.mission().phase())
                    + " at " + m.position().subtract(criminal.position()) + ", criminal alive " + criminal.isAlive());
            criminal.discard();
            m.discard();
            built.forEach(p -> level.removeBlock(p, false));
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void recordsWeighAndFade(GameTestHelper helper) {
        ServerPlayer p = player(helper, 2, 2);
        JusticeRecords records = JusticeRecords.get(p.server);
        records.set(p.getUUID(), 0, 0);
        Villager child = EntityType.VILLAGER.create(helper.getLevel());
        child.setBaby(true);
        Justice.record(p, child);
        double after = Justice.standing(p);
        helper.assertTrue(after == 45, "the heaviest charge counts, once: " + after);
        Justice.record(p, EntityType.PILLAGER.create(helper.getLevel()));
        helper.assertTrue(Justice.standing(p) == 40, "justice done weighs against it: " + Justice.standing(p));
        helper.assertTrue(JusticeRecords.faded(40, 24000 * 5, 4) == 20 && JusticeRecords.faded(-3, 24000, 4) == 0,
                "time brings it back to nothing and no further");
        helper.assertTrue(Justice.charges(p).size() == 2, "both on file");
        JusticeRecords.get(p.server).set(p.getUUID(), 0, 0);
        goHome(p);
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void insideIsSoundAndSeizable(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        m.setCrew(Teselecta.Crew.JUSTICE);
        Fleet fleet = Fleet.get(m.getServer());
        Fleet.Vessel v = m.vessel();
        ServerLevel inside = fleet.ensure(m.getServer(), v).orElseThrow();
        TeselectaTuning.Inside t = TeselectaTuning.get().inside();
        for (BlockPos p : List.of(t.receiver(), t.helm().south(), t.docks().get(0))) {
            BlockPos at = v.corner().offset(p);
            helper.assertTrue(inside.getBlockState(at).getCollisionShape(inside, at).isEmpty()
                    && inside.getBlockState(at.above()).getCollisionShape(inside, at.above()).isEmpty(),
                    "room to be at " + p + ": " + inside.getBlockState(at) + " " + inside.getBlockState(at.above()));
        }
        helper.assertTrue(inside.getBlockState(v.corner().offset(t.helm())).is(TeselectaContent.HELM.get()),
                "the helm is where the data says: " + inside.getBlockState(v.corner().offset(t.helm())));
        helper.assertTrue(Fleet.at(inside, v.corner().offset(t.helm())).orElse(null) == v, "and knows its ship");
        ServerPlayer p = player(helper, 3, 3);
        p.getInventory().add(new ItemStack(TeselectaContent.WRISTBAND.get()));
        List<LivingEntity> crew = fleet.aboard(m.getServer(), v);
        helper.assertTrue(crew.size() == TeselectaTuning.get().crew().posts().size(), "officers at their posts: " + crew);
        StationBlock.security(p, v, ItemStack.EMPTY);
        helper.assertTrue(m.crew() == Teselecta.Crew.JUSTICE, "not while they are aboard");
        crew.forEach(e -> e.kill());
        helper.assertTrue(v.crew().isEmpty(), "a dead crew does no work");
        StationBlock.security(p, v, ItemStack.EMPTY);
        helper.assertTrue(m.crew() == Teselecta.Crew.OWNED && v.allows(p.getUUID()), "then she's yours");
        goHome(p);
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void everyPostCanBeWorkedAt(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        ServerLevel inside = Fleet.get(m.getServer()).ensure(m.getServer(), m.vessel()).orElseThrow();
        for (TeselectaTuning.Post p : TeselectaTuning.get().crew().posts()) {
            BlockPos at = m.vessel().corner().offset(p.at());
            BlockPos desk = m.vessel().corner().offset(p.desk());
            helper.assertTrue(inside.getBlockState(at).getCollisionShape(inside, at).isEmpty()
                    && inside.getBlockState(at.above()).getCollisionShape(inside, at.above()).isEmpty()
                    && !inside.getBlockState(at.below()).getCollisionShape(inside, at.below()).isEmpty(),
                    "somewhere to stand for the " + p.id());
            helper.assertTrue(inside.getBlockState(desk).getBlock() instanceof StationBlock,
                    "a station in front of the " + p.id() + ": " + inside.getBlockState(desk));
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void crewWalkToTheirPosts(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        m.setCrew(Teselecta.Crew.JUSTICE);
        java.util.UUID id = java.util.UUID.randomUUID();
        while (JusticeOfficer.intoRound(id, helper.getLevel().getGameTime()) > 200) {
            id = java.util.UUID.randomUUID(); // one whose shift has just begun
        }
        m.vessel().crew().put("engineer", new Fleet.Member(id, null));
        ServerLevel inside = Fleet.get(m.getServer()).ensure(m.getServer(), m.vessel()).orElseThrow();
        BlockPos at = m.vessel().corner().offset(TeselectaTuning.get().crew().post("engineer").at());
        keepGoing(inside, at);
        Entity engineer = inside.getEntity(id);
        engineer.moveTo(Vec3.atBottomCenterOf(at.offset(-3, 0, -5)));
        helper.succeedWhen(() -> helper.assertTrue(engineer.distanceToSqr(Vec3.atBottomCenterOf(at)) < 0.7,
                "at the reactor: " + engineer.position().subtract(Vec3.atBottomCenterOf(at))));
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void aCrewOfYourOwn(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        ServerPlayer p = player(helper, 3, 3);
        m.claim(p);
        Fleet fleet = Fleet.get(m.getServer());
        Fleet.Vessel v = m.vessel();
        ServerLevel inside = fleet.ensure(m.getServer(), v).orElseThrow();
        helper.assertTrue(v.crew().isEmpty() && v.gives(TeselectaTuning.Post.BEAM) == 0, "an empty ship");
        Vec3 at = Vec3.atBottomCenterOf(v.corner().offset(TeselectaTuning.get().inside().receiver()));
        inside.getChunkAt(BlockPos.containing(at));
        Villager hand = EntityType.VILLAGER.create(inside);
        hand.setCustomName(net.minecraft.network.chat.Component.literal("Rita"));
        hand.moveTo(at);
        inside.addFreshEntity(hand);
        helper.assertTrue(!Fleet.cleared(hand, v), "a stranger on their own");
        p.teleportTo(inside, at.x + 1, at.y, at.z, 0, 0);
        helper.assertTrue(Fleet.cleared(hand, v), "but not beside their host");
        TeselectaContent.hire(p, v, hand, new ItemStack(TeselectaContent.WRISTBAND.get()));
        helper.assertTrue(v.crew().size() == 1 && v.crew().containsKey("gunner"), "the first free post: " + v.crew());
        helper.assertTrue(v.gives(TeselectaTuning.Post.BEAM) > 0, "whose work counts");
        JusticeOfficer o = (JusticeOfficer) inside.getEntity(v.crew().get("gunner").officer());
        helper.assertTrue(o != null && Disguises.get(o).type().getPath().equals("villager"), "looking like themselves");
        fleet.reassign(v, o);
        helper.assertTrue(o.post().equals("tailor") && v.crew().containsKey("tailor") && v.crew().size() == 1,
                "moved on: " + v.crew());
        m.setPower(5000);
        m.shift(Disguises.of(EntityType.VILLAGER), null);
        helper.assertTrue(m.power() == 5000 - TeselectaTuning.get().power().shift() * 6 / 10,
                "a wardrobe officer saves power: " + m.power());
        CompoundTag saved = fleet.save(new CompoundTag(), inside.registryAccess());
        helper.assertTrue(saved.toString().contains("Rita") && saved.toString().contains("tailor"), "saved");
        fleet.evacuate(v, net.minecraft.network.chat.Component.empty());
        helper.assertTrue(v.crew().isEmpty(), "everyone out");
        List<Villager> out = helper.getLevel().getEntitiesOfClass(Villager.class, m.getBoundingBox().inflate(3),
                e -> e.hasCustomName() && e.getCustomName().getString().equals("Rita"));
        helper.assertTrue(out.size() == 1, "and Rita is Rita again: " + out);
        goHome(p);
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void sabotageBringsHerDown(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        m.setCrew(Teselecta.Crew.JUSTICE);
        Fleet fleet = Fleet.get(m.getServer());
        Fleet.Vessel v = m.vessel();
        ServerLevel inside = fleet.ensure(m.getServer(), v).orElseThrow();
        ServerPlayer p = player(helper, 3, 3);
        p.setShiftKeyDown(true);
        TeselectaTuning.Post post = TeselectaTuning.get().crew().post("engineer");
        Vec3 at = Vec3.atBottomCenterOf(v.corner().offset(post.at()));
        p.teleportTo(inside, at.x, at.y, at.z, 0, 0);
        StationBlock.reactor(p, v, ItemStack.EMPTY);
        helper.assertTrue(m.power() == TeselectaTuning.get().power().max(), "not under the engineer's nose");
        inside.getEntity(v.crew().get("engineer").officer()).kill();
        for (int i = 0; i < 4; i++) {
            StationBlock.reactor(p, v, ItemStack.EMPTY);
        }
        helper.assertTrue(m.offline() && m.crew() == Teselecta.Crew.ADRIFT, "out of power, she shuts down");
        helper.assertTrue(p.level() == helper.getLevel() && p.distanceTo(m) < 4, "and you are outside, beside her");
        goHome(p);
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void commissionUnfolds(GameTestHelper helper) {
        ServerPlayer p = player(helper, 1, 1);
        JusticeRecords.get(p.server).set(p.getUUID(), p.server.overworld().getGameTime(), -500);
        JusticeOfficer captain = helper.spawnWithNoFreeWill(TeselectaContent.OFFICER.get(), new BlockPos(3, 2, 3));
        captain.setPost(JusticeOfficer.CAPTAIN);
        captain.mobInteract(p, InteractionHand.MAIN_HAND);
        captain.mobInteract(p, InteractionHand.MAIN_HAND);
        helper.assertTrue(p.getInventory().countItem(TeselectaContent.CORE.get()) == 1, "one commission, once");
        JusticeRecords.get(p.server).set(p.getUUID(), 0, 0);
        goHome(p);
        helper.succeed();
    }
}
