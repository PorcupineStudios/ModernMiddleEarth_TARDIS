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
        BlockPos down = m.blockPosition();
        while (m.level().getBlockState(down.below()).isAir() && down.getY() > m.level().getMinBuildHeight()) {
            down = down.below();
        }
        m.setPos(m.getX(), down.getY(), m.getZ()); // on its feet from the start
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

    @GameTest(template = EMPTY, batch = BATCH)
    public static void crewKeepOffTheFurniture(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        ServerLevel inside = Fleet.get(m.getServer()).ensure(m.getServer(), m.vessel()).orElseThrow();
        BlockPos corner = m.vessel().corner();
        TeselectaTuning.Post legs = TeselectaTuning.get().crew().post("helmsman");
        keepGoing(inside, corner.offset(legs.at()));
        JusticeOfficer officer = TeselectaContent.OFFICER.get().create(inside);
        officer.moveTo(Vec3.atBottomCenterOf(corner.offset(legs.at())));
        officer.setOnGround(true);
        for (BlockPos top : java.util.List.of(legs.desk().above(), new BlockPos(7, 4, 11), new BlockPos(17, 2, 7))) {
            var path = officer.getNavigation().createPath(corner.offset(top), 0);
            helper.assertTrue(path == null || !path.canReach(), "nobody climbs onto " + top);
        }
        var up = officer.getNavigation().createPath(corner.offset(9, 2, 10), 0);
        helper.assertTrue(up != null && up.canReach(), "but the captain's step is a way up");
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
        m.vessel().crew().put("engineer", Fleet.Member.officer(id));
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
        TeselectaContent.hire(p, v, hand, new ItemStack(TeselectaContent.WRISTBAND.get()));
        helper.assertTrue(v.crew().size() == 1 && v.crew().containsKey("helmsman"), "the first free post: " + v.crew());
        helper.assertTrue(v.gives(Part.LEGS.id()) > 0, "whose work counts");
        JusticeOfficer o = (JusticeOfficer) inside.getEntity(v.crew().get("helmsman").officer());
        helper.assertTrue(o != null && Disguises.get(o).type().getPath().equals("villager"), "looking like themselves");
        for (int i = 0; i < 20 && !o.post().equals("tailor"); i++) {
            fleet.reassign(v, o);
        }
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

    // ---- worked from the bridge

    /** Whoever presses the buttons, aboard; the machine is kept listening however long the chunks take. */
    private static ServerPlayer operator(GameTestHelper helper, Teselecta m) {
        ServerPlayer p = player(helper, 5, 5);
        m.claim(p);
        keepGoing(helper.getLevel(), m.blockPosition());
        helper.onEachTick(() -> m.controls().hold());
        return p;
    }

    private static Villager colonist(ServerLevel level, Vec3 at, String name, ServerPlayer leader) {
        Villager v = EntityType.VILLAGER.create(level);
        v.moveTo(at);
        v.setNoAi(true);
        level.addFreshEntity(v);
        v.setCustomName(net.minecraft.network.chat.Component.literal(name));
        return v;
    }

    private static TeselectaNet.Drive keys(int ahead, int right) {
        return TeselectaNet.Drive.of(ahead, right, -1);
    }

    /** Aboard and at a station. */
    private static void station(ServerPlayer p, Teselecta m, Part part) {
        Fleet.Vessel v = m.vessel();
        if (p.level().dimension() != Fleet.DIMENSION) {
            Fleet.get(m.getServer()).enter(p, v);
        }
        BlockPos at = TeselectaTuning.get().crew().posts().stream().filter(x -> x.gives().containsKey(part.id()))
                .findFirst().orElseThrow().desk();
        Stations.take(p, v, part, v.corner().offset(at), net.minecraft.core.Direction.SOUTH);
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void eachPlayerWorksTheirOwnStation(GameTestHelper helper) {
        Teselecta m = machine(helper, 1, 1);
        ServerPlayer legs = operator(helper, m);
        ServerPlayer neck = player(helper, 5, 4);
        Fleet.Vessel v = m.vessel();
        v.allow(neck.getUUID());
        helper.assertTrue(Fleet.get(m.getServer()).ensure(m.getServer(), v).isPresent(), "an inside");
        station(legs, m, Part.LEGS);
        station(neck, m, Part.LEGS);
        helper.assertTrue(Stations.part(legs) == Part.LEGS && !Stations.seated(neck), "one to a station");
        station(neck, m, Part.NECK);
        helper.assertTrue(Stations.part(neck) == Part.NECK, "the next one is free");
        Vec3 from = m.position();
        m.setYRot(0);
        m.setYHeadRot(0);
        float[] was = {0};
        int[] stage = new int[1];
        helper.succeedWhen(() -> {
            if (stage[0] == 0) { // both at once: one walks, the other looks about
                Stations.orders(legs, keys(1, 0));
                Stations.orders(neck, keys(0, 1));
                was[0] = Math.abs(net.minecraft.util.Mth.wrapDegrees(m.getYHeadRot() - m.yBodyRot));
                helper.assertTrue(m.position().distanceTo(from) > 1 && was[0] > 20,
                        "walking and looking: " + m.position().distanceTo(from) + ", " + was[0]);
                Stations.orders(legs, TeselectaNet.Drive.of(0, 0, -1, false, false, true, true));
                Stations.orders(legs, keys(1, 0));
                Stations.rise(legs);
                stage[0] = 1;
                return;
            }
            helper.assertTrue(stage[0]++ > 20, "a moment");
            helper.assertTrue(!Stations.seated(legs) && m.controls().walking(), "its lever stays in the notch");
            station(neck, m, Part.LEGS);
            Stations.orders(neck, keys(0, 1));
            Stations.orders(neck, keys(-1, 0));
            Stations.orders(neck, keys(0, 0));
            Stations.rise(neck);
            helper.assertTrue(!m.controls().dials().latched(), "until somebody pulls it");
            goHome(legs);
            goHome(neck);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void theCaptainTellsOneStationAtATime(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        ServerPlayer p = operator(helper, m);
        ServerPlayer other = player(helper, 5, 4);
        Fleet.Vessel v = m.vessel();
        v.allow(other.getUUID());
        Fleet.get(m.getServer()).ensure(m.getServer(), v);
        Fleet.get(m.getServer()).enter(p, v);
        Stations.sit(p, v);
        Stations.orders(p, keys(1, 0));
        helper.assertTrue(Stations.seated(p) && !m.controls().walking(), "nobody there to walk her");
        v.crew().put("helmsman", Fleet.Member.officer(java.util.UUID.randomUUID()));
        Stations.orders(p, keys(1, 0));
        helper.assertTrue(m.controls().walking(), "the helmsman does as told");
        Stations.orders(p, TeselectaNet.Drive.of(0, 0, Part.NECK.ordinal()));
        helper.assertTrue(Stations.part(p) == Part.NECK && !Stations.commands(p, v, Part.LEGS)
                && !Stations.commands(p, v, Part.NECK), "one at a time, and no lookout to tell");
        Stations.orders(p, TeselectaNet.Drive.of(0, 0, Part.LEGS.ordinal()));
        helper.assertTrue(Stations.commands(p, v, Part.LEGS), "back to the helmsman");
        station(other, m, Part.LEGS);
        helper.assertTrue(!Stations.commands(p, v, Part.LEGS) && Stations.commands(other, v, Part.LEGS),
                "a player at the levers is their own master");
        p.teleportTo(p.getX(), p.getY(), p.getZ() + 6);
        Stations.tick(m.getServer());
        helper.assertTrue(!Stations.seated(p), "walking off is getting up");
        Stations.rise(other);
        goHome(p);
        goHome(other);
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void legsAndNeckAnswerTheirButtons(GameTestHelper helper) {
        Teselecta m = machine(helper, 1, 1);
        ServerPlayer p = operator(helper, m);
        m.setYRot(0);
        m.yBodyRot = 0;
        m.setYHeadRot(0);
        Vec3 from = m.position();
        int power = m.power();
        m.controls().press(p, Controls.Act.STEP, ItemStack.EMPTY);
        helper.assertTrue(m.power() == power - TeselectaTuning.get().controls().orderPower(), "an order costs power");
        int[] stage = new int[1];
        helper.succeedWhen(() -> {
            if (stage[0] == 0) {
                double walked = m.getZ() - from.z;
                helper.assertTrue(walked > 0.8 && !m.controls().walking(), "a step forward, and it ends: " + walked);
                m.controls().press(p, Controls.Act.TURN_RIGHT, ItemStack.EMPTY);
                m.controls().press(p, Controls.Act.LOOK_DOWN, ItemStack.EMPTY);
                m.controls().press(p, Controls.Act.LOOK_LEFT, ItemStack.EMPTY);
                stage[0] = 1;
            }
            TeselectaTuning.Working t = TeselectaTuning.get().controls();
            helper.assertTrue(Math.abs(m.yBodyRot - t.turnStep()) < 0.1 && Math.abs(m.getXRot() - t.lookStep()) < 0.1
                    && Math.abs(m.getYHeadRot() - t.turnStep() + t.lookStep()) < 0.1,
                    "feet, head and eyes each where they were told: " + m.yBodyRot + " " + m.getYHeadRot() + " "
                            + m.getXRot());
            goHome(p);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void handsUseBreakAndGather(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 1);
        ServerPlayer p = operator(helper, m);
        m.setYRot(0);
        m.yBodyRot = 0;
        m.setYHeadRot(0);
        BlockPos ahead = BlockPos.containing(m.getEyePosition()).south(2);
        ServerLevel level = helper.getLevel();
        level.setBlockAndUpdate(ahead, Blocks.OAK_FENCE_GATE.defaultBlockState());
        m.controls().press(p, Controls.Act.USE, ItemStack.EMPTY);
        helper.assertTrue(level.getBlockState(ahead).getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN),
                "its hand opens a gate");
        level.setBlockAndUpdate(ahead, Blocks.DIRT.defaultBlockState());
        ItemStack stick = new ItemStack(net.minecraft.world.item.Items.STICK);
        p.setItemInHand(InteractionHand.MAIN_HAND, stick);
        m.controls().press(p, Controls.Act.HOLD, stick);
        helper.assertTrue(m.getMainHandItem().is(net.minecraft.world.item.Items.STICK)
                && p.getMainHandItem().isEmpty(), "it holds what you gave it");
        m.controls().press(p, Controls.Act.BREAK, ItemStack.EMPTY);
        helper.spawnItem(net.minecraft.world.item.Items.APPLE, new BlockPos(2, 2, 2));
        m.controls().press(p, Controls.Act.GATHER, ItemStack.EMPTY);
        ServerLevel inside = level.getServer().getLevel(Fleet.DIMENSION);
        BlockPos bay = m.vessel().corner().offset(TeselectaTuning.get().inside().receiver());
        keepGoing(inside, bay);
        helper.succeedWhen(() -> {
            helper.assertTrue(level.getBlockState(ahead).isAir(), "the block comes down");
            var there = inside.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(bay).inflate(4));
            for (var item : List.of(net.minecraft.world.item.Items.APPLE, net.minecraft.world.item.Items.DIRT)) {
                helper.assertTrue(there.stream().anyMatch(i -> i.getItem().is(item)), item + " in the bay: " + there);
            }
            helper.assertTrue(m.getMainHandItem().is(net.minecraft.world.item.Items.STICK), "still holding the stick");
            goHome(p);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void gettingInIsByTheBeamToTheBay(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        ServerPlayer p = operator(helper, m);
        ServerLevel inside = Fleet.get(m.getServer()).ensure(m.getServer(), m.vessel()).orElseThrow();
        m.mobInteract(p, InteractionHand.MAIN_HAND);
        TractorBeam beam = TractorBeam.on(p);
        helper.assertTrue(beam != null, "drawn in");
        p.hurt(helper.getLevel().damageSources().magic(), 5);
        p.stopRiding();
        helper.assertTrue(TractorBeam.on(p) == beam && p.getHealth() == p.getMaxHealth(), "no getting off, no harm");
        float[] least = {p.getScale()};
        helper.onEachTick(() -> least[0] = Math.min(least[0], p.getScale()));
        helper.succeedWhen(() -> {
            helper.assertTrue(p.level() == inside, "aboard: " + p.position() + " in " + p.level().dimension()
                    + ", on " + TractorBeam.on(p) + ", least " + least[0] + ", machine " + m.position());
            helper.assertTrue(least[0] < 0.1F && p.getScale() == 1, "tiny at the eye, full size in there: " + least[0]);
            goHome(p);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void theBeamSetsYouDownAndLetsGo(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        ServerLevel level = helper.getLevel();
        ServerPlayer p = operator(helper, m);
        Fleet fleet = Fleet.get(m.getServer());
        fleet.enter(p, m.vessel());
        fleet.beamOut(p, m.vessel());
        helper.assertTrue(p.level() == level && p.getScale() < 0.1F, "at the eye, tiny");
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(5, 2, 1));
        int[] stage = new int[1];
        helper.succeedWhen(() -> {
            if (stage[0] == 0) {
                helper.assertTrue(TractorBeam.on(p) == null && p.getScale() == 1 && p.distanceTo(m) < 3
                        && p.distanceTo(m) > 0.5, "set down beside it, full size: " + p.position().subtract(m.position())
                                + ", " + p.getScale());
                stage[0] = 1;
                helper.assertTrue(TractorBeam.in(m, pig, 1, () -> { }), "the pig next");
                m.shutDown();
            }
            helper.assertTrue(TractorBeam.on(pig) == null && pig.getScale() == 1 && pig.level() == level,
                    "a dead machine lets go: " + pig.getScale());
            goHome(p);
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 900)
    public static void colonistsServeAndComeHome(GameTestHelper helper) {
        Teselecta m = machine(helper, 2, 2);
        ServerPlayer p = operator(helper, m);
        Fleet fleet = Fleet.get(m.getServer());
        Fleet.Vessel v = m.vessel();
        ServerLevel inside = fleet.ensure(m.getServer(), v).orElseThrow();
        Villager one = colonist(helper.getLevel(), helper.absoluteVec(new Vec3(4.5, 2, 4.5)), "Ada", p);
        TestPeople.Life ada = TestPeople.make(one, "Ada", p.getUUID(), java.util.Map.of("hauling", 10.0));
        Villager two = colonist(helper.getLevel(), helper.absoluteVec(new Vec3(1.5, 2, 4.5)), "Bo", p);
        TestPeople.Life bo = TestPeople.make(two, "Bo", java.util.UUID.randomUUID(), java.util.Map.of());
        TeselectaContent.hire(p, v, two, new ItemStack(TeselectaContent.WRISTBAND.get()));
        helper.assertTrue(TractorBeam.on(two) == null && bo.held == null, "someone else's people don't follow you");
        TeselectaContent.hire(p, v, one, new ItemStack(TeselectaContent.WRISTBAND.get()));
        helper.assertTrue(TractorBeam.on(one) != null, "yours are beamed aboard");
        keepGoing(inside, v.corner().offset(TeselectaTuning.get().inside().receiver()));
        int[] stage = new int[1];
        helper.succeedWhen(() -> {
            if (stage[0] == 0) {
                helper.assertTrue(v.crew().containsKey("helmsman") && ada.held != null && !ada.held.secret()
                        && one.isRemoved(), "Ada has the wheel, and her colony knows");
                stage[0] = 1;
                helper.assertTrue(v.gives(Part.LEGS.id())
                        == 1 + 10 * TeselectaTuning.get().crew().skillBonus(), "skill tells: "
                                + v.gives(Part.LEGS.id()));
                helper.assertTrue(com.porcupinestudios.ringbearer.api.people.People.isHeld(m.getServer(),
                        ada.person.id()), "the ship says it has her");
                fleet.enter(two, v);
                helper.assertTrue(two.isRemoved() && bo.held != null && v.captives().size() == 1, "Bo is taken");
            }
            if (stage[0] == 1) { // once their bodies can be found there
                Entity captive = inside.getEntity(v.captives().keySet().iterator().next());
                Entity hired = inside.getEntity(v.crew().get("helmsman").officer());
                helper.assertTrue(captive != null && hired != null, "both have bodies aboard");
                stage[0] = 2;
                helper.assertTrue(((JusticeOfficer) captive).captive()
                        && captive.getCustomName().getString().equals("Bo"), "and Bo is himself in there");
                helper.assertTrue(!Fleet.cleared((LivingEntity) captive, v), "but not welcome");
                CompoundTag saved = fleet.save(new CompoundTag(), inside.registryAccess());
                helper.assertTrue(saved.toString().contains("captives"), "saved");
                fleet.dismiss(v, (JusticeOfficer) hired);
                captive.kill();
            }
            helper.assertTrue(ada.held == null && ada.back != null && !ada.rescued, "Ada goes home");
            helper.assertTrue(bo.died != null && v.captives().isEmpty(), "a death aboard is a death");
            goHome(p);
        });
    }
}
