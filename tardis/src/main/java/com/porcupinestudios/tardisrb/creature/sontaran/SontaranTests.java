package com.porcupinestudios.tardisrb.creature.sontaran;

import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.BlasterItem;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.Suit;
import com.porcupinestudios.tardisrb.creature.sontaran.vat.CloneVatBlock;
import com.porcupinestudios.tardisrb.creature.sontaran.vat.CloneVatBlockEntity;
import com.porcupinestudios.tardisrb.creature.sontaran.war.Campaign;
import com.porcupinestudios.tardisrb.creature.sontaran.war.EmitterBlockEntity;
import com.porcupinestudios.tardisrb.creature.sontaran.war.EmitterField;
import com.porcupinestudios.tardisrb.creature.sontaran.war.ScoutSphere;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Sontarans, done-when of docs/plans/sontarans.md. */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SontaranTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "sontarans";
    /** Apart from the rest, whose soldiers would count as guards. */
    private static final String VATS = "sontarans_vats";

    private SontaranTests() {}

    private static Sontaran soldier(GameTestHelper helper, String rank, double x, double z, UUID squad) {
        Vec3 at = helper.absoluteVec(new Vec3(x, 2, z));
        Sontaran s = Mustering.soldier(helper.getLevel(), at, TardisRB.id(rank), squad);
        helper.assertTrue(s != null && s.rankId().equals(TardisRB.id(rank)), "a " + rank);
        return s;
    }

    /** Stands it still, facing south (+z). */
    private static void face(Sontaran s) {
        s.setNoAi(true);
        s.setYRot(0);
        s.yHeadRot = 0;
        s.yBodyRot = 0;
    }

    private static Player player(GameTestHelper helper, double x, double z) {
        Player p = helper.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(helper.absoluteVec(new Vec3(x, 2, z)));
        return p;
    }

    /** A blow of 4 from a player at this place, looking level at the Sontaran; what it took. */
    private static float blow(Player from, Sontaran s) {
        from.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                s.position().add(0, s.getBbHeight() * 0.8, 0));
        s.invulnerableTime = 0;
        float before = s.getHealth();
        s.hurt(s.damageSources().playerAttack(from), 4);
        return before - s.getHealth();
    }

    private static void floor(GameTestHelper helper, int r) {
        for (BlockPos p : BlockPos.betweenClosed(-r, 1, -r, r, 1, r)) {
            helper.setBlock(p, Blocks.STONE);
        }
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void ranksAndSettingsLoad(GameTestHelper helper) {
        for (String r : List.of("trooper", "grenadier", "medic", "commander", "general")) {
            helper.assertTrue(SontaranData.rank(TardisRB.id(r)).isPresent(), "rank " + r);
        }
        helper.assertTrue(SontaranData.settings().vent().damage() > 1, "settings");
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void theVentStunsAndTheArmourHolds(GameTestHelper helper) {
        Sontaran s = soldier(helper, "commander", 1.5, 1.5, UUID.randomUUID());
        face(s);
        Player front = player(helper, 1.5, 3.5);
        Player back = player(helper, 1.5, -0.5);
        float ahead = blow(front, s);
        helper.assertFalse(s.isStunned(), "a blow from the front doesn't stun");
        int honour = Honour.of(back);
        float behind = blow(back, s);
        helper.assertTrue(s.isStunned(), "a blow to the vent stuns");
        helper.assertTrue(behind > ahead * 3, "vent " + behind + " against front " + ahead);
        helper.assertTrue(Honour.of(back) < honour, "striking the vent costs honour");
        s.discard();
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void aFairKillEarnsHonour(GameTestHelper helper) {
        Sontaran s = soldier(helper, "trooper", 1.5, 1.5, UUID.randomUUID());
        face(s);
        Player p = player(helper, 1.5, 3.5);
        s.setHealth(0.5f);
        blow(p, s);
        helper.assertFalse(s.isAlive(), "dead");
        helper.assertTrue(Honour.of(p) > 0, "honour " + Honour.of(p));
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void aSoldierComesBackFromDiskAsItWas(GameTestHelper helper) {
        UUID squad = UUID.randomUUID();
        Sontaran s = soldier(helper, "grenadier", 1.5, 1.5, squad);
        s.setHealth(11);
        s.useGrenade();
        UUID owner = UUID.randomUUID();
        s.setOwner(owner);
        CompoundTag tag = new CompoundTag();
        s.saveWithoutId(tag);
        Sontaran back = Sontarans.SONTARAN.get().create(helper.getLevel());
        back.load(tag);
        helper.assertValueEqual(back.rankId(), s.rankId(), "rank");
        helper.assertValueEqual(back.getHealth(), 11f, "health");
        helper.assertValueEqual(back.grenades(), s.grenades(), "grenades");
        helper.assertValueEqual(back.ownerId(), owner, "owner");
        helper.assertValueEqual(back.squadId(), s.squadId(), "squad");
        s.discard();
        helper.succeed();
    }

    /** A squad reports in as one, the commander leads, and it brings down a golem between them. In a batch of its own:
     * neighbouring tests' mobs would join in. */
    @GameTest(template = "arena", batch = "sontarans_squad", timeoutTicks = 900)
    public static void aSquadFightsTogether(GameTestHelper helper) {
        BlockPos a = BlockPos.ZERO;
        BlockPos b = new BlockPos(25, 0, 19);
        TestArea.whenLoaded(helper, a, b, 1, () -> {
            UUID id = UUID.randomUUID();
            Sontaran leader = soldier(helper, "commander", 6, 10, id);
            Sontaran trooper = soldier(helper, "trooper", 6, 12, id);
            soldier(helper, "trooper", 6, 8, id);
            soldier(helper, "medic", 4, 10, id);
            IronGolem golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(17, 2, 10));
            helper.succeedWhen(() -> {
                helper.assertTrue(trooper.squad() != null && trooper.squad().leader() == leader || !leader.isAlive(),
                        "the commander leads");
                helper.assertFalse(golem.isAlive(), "golem at " + golem.getHealth() + ", order "
                        + leader.order() + ", foe " + (leader.squad() == null ? null : leader.squad().foe()));
                leader.squad();
                helper.getLevel().getEntitiesOfClass(Sontaran.class, leader.getBoundingBox().inflate(40),
                        s -> s.squadId().equals(id)).forEach(Sontaran::discard);
            });
        });
    }

    /** Losing its leader throws a squad into disarray; the next in rank then leads. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void theNextInRankTakesOver(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(0, 0, 0), new BlockPos(3, 0, 3), 1, () -> {
            UUID id = UUID.randomUUID();
            Sontaran leader = soldier(helper, "commander", 1.5, 1.5, id);
            Sontaran medic = soldier(helper, "medic", 2.5, 1.5, id);
            Sontaran trooper = soldier(helper, "trooper", 0.5, 1.5, id);
            boolean[] killed = {false};
            helper.succeedWhen(() -> {
                helper.assertTrue(trooper.squad() != null && medic.squad() == trooper.squad()
                        && trooper.squad().members().size() >= 2, "reported in");
                if (!killed[0]) {
                    helper.assertTrue(trooper.squad().leader() == leader, "the commander leads");
                    killed[0] = true;
                    leader.kill();
                }
                helper.assertTrue(trooper.squad().leader() == medic, "the medic outranks the trooper");
                medic.discard();
                trooper.discard();
            });
        });
    }

    /** A duel won fairly: the champion yields alive, honour is earned and the squad is beamed away. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void aDuelWonSendsThemHome(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(0, 0, 0), new BlockPos(3, 0, 3), 1, () -> {
            UUID id = UUID.randomUUID();
            Sontaran champion = soldier(helper, "commander", 1.5, 1.5, id);
            Sontaran trooper = soldier(helper, "trooper", 0.5, 0.5, id);
            Player p = player(helper, 1.5, 3.5);
            Honour.set(p, 100);
            face(champion);
            face(trooper);
            int[] stage = {0};
            helper.succeedWhen(() -> {
                if (stage[0] == 0) {
                    helper.assertTrue(trooper.squad() != null && trooper.squad().members().size() == 2, "reported in");
                    p.setShiftKeyDown(true);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Sontarans.BATON.get()));
                    p.interactOn(champion, InteractionHand.MAIN_HAND);
                    helper.assertTrue(champion.squad().duel() != null, "challenge accepted");
                    helper.assertValueEqual(trooper.order(), Order.WITNESS, "the squad watches");
                    champion.setHealth(champion.getMaxHealth() * 0.2f + 0.1f);
                    blow(p, champion);
                    helper.assertTrue(champion.isAlive(), "yields alive");
                    helper.assertValueEqual(trooper.order(), Order.WITHDRAW, "the squad withdraws");
                    helper.assertValueEqual(Honour.of(p), 100 + SontaranData.settings().honour().duelWon(), "honour");
                    stage[0] = 1;
                }
                helper.assertTrue(champion.isRemoved() && trooper.isRemoved(), "beamed away");
            });
        });
    }

    /** Striking the vent in a duel is a foul: the squad attacks and honour is lost. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 200)
    public static void aFoulEndsTheDuel(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(0, 0, 0), new BlockPos(3, 0, 3), 1, () -> {
            UUID id = UUID.randomUUID();
            Sontaran champion = soldier(helper, "commander", 1.5, 1.5, id);
            Sontaran trooper = soldier(helper, "trooper", 0.5, 2.5, id);
            face(champion);
            face(trooper);
            Player p = player(helper, 1.5, -0.5);
            helper.succeedWhen(() -> {
                helper.assertTrue(trooper.squad() != null && trooper.squad().members().size() == 2, "reported in");
                helper.assertTrue(champion.squad().accept(p, champion), "accepted");
                blow(p, champion);
                helper.assertTrue(champion.squad().duel() == null, "the duel is over");
                helper.assertTrue(champion.squad().holdsGrudge(p), "the squad holds a grudge");
                helper.assertTrue(Honour.of(p) < 0, "honour lost: " + Honour.of(p));
                champion.discard();
                trooper.discard();
            });
        });
    }

    /** A medic gets a stunned comrade back up long before the stun would end. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void aMedicRevivesTheStunned(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(-6, 0, -6), new BlockPos(6, 0, 6), 1, () -> {
            floor(helper, 6);
            UUID id = UUID.randomUUID();
            Sontaran medic = soldier(helper, "medic", -3, 0, id);
            Sontaran down = soldier(helper, "trooper", 3, 0, id);
            down.stun(100_000);
            helper.succeedWhen(() -> {
                helper.assertFalse(down.isStunned(), "still down; medic " + medic.position() + " " + medic.gesture());
                medic.discard();
                down.discard();
            });
        });
    }

    /** Respected players are left alone until they strike. */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void respectHoldsUntilTheFirstBlow(GameTestHelper helper) {
        Sontaran s = soldier(helper, "trooper", 1.5, 1.5, UUID.randomUUID());
        s.setOwner(null);
        Player p = player(helper, 1.5, 3.5);
        Honour.set(p, SontaranData.settings().honour().respectedAt());
        helper.assertTrue(Honour.respected(p), "respected");
        Honour.set(p, 0);
        helper.assertFalse(Honour.respected(p), "not respected");
        Sontaran loyal = soldier(helper, "trooper", 2.5, 1.5, UUID.randomUUID());
        loyal.setOwner(p.getUUID());
        helper.assertFalse(loyal.canAttack(p), "a loyal soldier never attacks its owner");
        helper.assertFalse(loyal.isAlliedTo(s), "nor sides with the Empire");
        s.discard();
        loyal.discard();
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void aPlayersBlasterUsesCells(GameTestHelper helper) {
        Player p = player(helper, 1.5, 1.5);
        ItemStack gun = new ItemStack(Sontarans.BLASTER.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, gun);
        BlasterItem item = Sontarans.BLASTER.get();
        helper.assertFalse(item.use(helper.getLevel(), p, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "no cells, no shot");
        p.getInventory().add(new ItemStack(Sontarans.CELL.get(), 2));
        item.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
        int full = SontaranData.settings().blaster().charge();
        helper.assertValueEqual(gun.get(Sontarans.CHARGE.get()).left(), full, "loaded");
        item.use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
        helper.assertValueEqual(gun.get(Sontarans.CHARGE.get()).left(), full - 1, "one shot fired");
        helper.assertValueEqual(p.getInventory().countItem(Sontarans.CELL.get()), 1, "one cell used");
        helper.succeed();
    }

    /** A sphere lands, opens, lets its crew out and calls; broken, it goes quiet and gives up its stores. */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 600)
    public static void aSphereLandsAndCanBeSilenced(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(-8, 0, -8), new BlockPos(8, 0, 8), 1, () -> {
            floor(helper, 8);
            ScoutSphere sphere = ScoutSphere.drop(helper.getLevel(), helper.absolutePos(new BlockPos(0, 2, 0)),
                    List.of(TardisRB.id("commander"), TardisRB.id("trooper")));
            helper.succeedWhen(() -> {
                helper.assertTrue(sphere.state() == ScoutSphere.State.CALLING, "calling, not " + sphere.state() + " at "
                        + sphere.position());
                var crew = helper.getLevel().getEntitiesOfClass(Sontaran.class, sphere.getBoundingBox().inflate(16),
                        s -> s.squadId().equals(sphere.squadId()));
                helper.assertValueEqual(crew.size(), 2, "crew");
                crew.forEach(Sontaran::discard);
                Player p = player(helper, 0, 3);
                sphere.hurt(sphere.damageSources().playerAttack(p), 1000);
                helper.assertValueEqual(sphere.state(), ScoutSphere.State.WRECK, "wrecked");
                sphere.discard();
            });
        });
    }

    /** Only a report that gets out brings the next stage; silence ends it. */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void theCampaignFollowsTheReports(GameTestHelper helper) {
        var stages = SontaranData.campaign().stages();
        helper.assertTrue(stages.size() >= 2, "stages");
        for (var stage : stages) {
            helper.assertFalse(stage.spheres().isEmpty(), stage.name() + " lands nothing");
            java.util.stream.Stream.concat(stage.spheres().stream(), stage.beamed().stream()).flatMap(List::stream)
                    .forEach(r -> helper.assertTrue(SontaranData.rank(r).isPresent(), stage.name() + ": no rank " + r));
        }
        helper.assertValueEqual(stages.getLast().report(), 0, "the last stage sends no report");
        Campaign c = new Campaign();
        c.begin(helper.getLevel(), 0, helper.absolutePos(BlockPos.ZERO));
        c.landedForTest(2);
        c.silenced(helper.getLevel());
        helper.assertTrue(c.running(), "one of two still calls");
        c.reported(helper.getLevel());
        helper.assertValueEqual(c.stage(), 1, "a report brings the next stage");
        c.landedForTest(1);
        c.silenced(helper.getLevel());
        helper.assertFalse(c.running(), "silence ends it");
        helper.succeed();
    }

    /** The emitter jams other people's bows, spares its owner, and a redstone signal turns it off. */
    @GameTest(template = EMPTY, batch = BATCH)
    public static void theEmitterJamsBows(GameTestHelper helper) {
        BlockPos at = new BlockPos(1, 2, 1);
        helper.setBlock(at, Sontarans.EMITTER.get());
        helper.runAfterDelay(3, () -> { // a block entity reports in on the tick after it is placed
            EmitterBlockEntity be = helper.getBlockEntity(at);
            Player p = player(helper, 2.5, 2.5);
            helper.assertTrue(EmitterField.jammed(helper.getLevel(), p), "jammed");
            be.setOwner(p.getUUID());
            helper.assertFalse(EmitterField.jammed(helper.getLevel(), p), "its owner is spared");
            be.setOwner(null);
            helper.setBlock(at.above(), Blocks.REDSTONE_BLOCK);
            helper.assertFalse(EmitterField.jammed(helper.getLevel(), p), "off with a redstone signal");
            helper.setBlock(at.above(), Blocks.AIR);
            helper.assertTrue(EmitterField.jammed(helper.getLevel(), p), "on again");
            helper.setBlock(at, Blocks.AIR);
            helper.assertFalse(EmitterField.jammed(helper.getLevel(), p), "gone");
            helper.succeed();
        });
    }

    /** Fed and shown what to grow, a vat hatches a soldier loyal to whoever set it up. */
    @GameTest(template = EMPTY, batch = VATS, timeoutTicks = 300)
    public static void aVatGrowsALoyalSoldier(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(-2, 0, -2), new BlockPos(4, 0, 4), 1, () -> {
            floor(helper, 4);
            BlockPos at = new BlockPos(1, 2, 1);
            CloneVatBlock.place(helper.getLevel(), helper.absolutePos(at), Direction.SOUTH);
            CloneVatBlockEntity vat = helper.getBlockEntity(at);
            Player p = player(helper, 3, 3);
            vat.setOwner(p.getUUID());
            var medic = SontaranData.clones().get(TardisRB.id("medic"));
            use(helper, p, at, new ItemStack(Items.HONEY_BOTTLE));
            use(helper, p, at, new ItemStack(Sontarans.PASTE.get(), medic.paste()));
            helper.assertTrue(vat.growth(0) < 0, "not fed yet");
            use(helper, p, at.above(), new ItemStack(Sontarans.CELL.get(), medic.cells()));
            helper.assertTrue(vat.growth(0) >= 0, "growing: " + vat.status().getString());
            // as if it had been left alone for as long as it takes
            CompoundTag tag = vat.saveCustomOnly(helper.getLevel().registryAccess());
            tag.putLong("began", helper.getLevel().getGameTime() - medic.ticks());
            vat.loadCustomOnly(tag, helper.getLevel().registryAccess());
            helper.succeedWhen(() -> {
                var out = helper.getLevel().getEntitiesOfClass(Sontaran.class, new net.minecraft.world.phys.AABB(
                        helper.absolutePos(at)).inflate(6), s -> p.getUUID().equals(s.ownerId()));
                helper.assertValueEqual(out.size(), 1, "loyal soldiers");
                helper.assertValueEqual(out.getFirst().rankId(), TardisRB.id("medic"), "rank");
                helper.assertFalse(out.getFirst().canAttack(p), "loyal");
                out.getFirst().discard();
            });
        });
    }

    /** The Empire's vat sends out hostile soldiers by itself, and a swagger stick takes it over when it is unguarded. */
    @GameTest(template = EMPTY, batch = VATS, timeoutTicks = 300)
    public static void anImperialVatCanBeTaken(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(-2, 0, -2), new BlockPos(4, 0, 4), 1, () -> {
            floor(helper, 4);
            BlockPos at = new BlockPos(1, 2, 1);
            CloneVatBlock.place(helper.getLevel(), helper.absolutePos(at), Direction.SOUTH);
            CloneVatBlockEntity vat = helper.getBlockEntity(at);
            vat.enlist(2);
            Player p = player(helper, 3, 3);
            helper.succeedWhen(() -> {
                helper.assertTrue(vat.growth(0) >= 0, "it starts by itself");
                Sontaran guard = soldier(helper, "trooper", 3, -1, UUID.randomUUID());
                use(helper, p, at, new ItemStack(Sontarans.BATON.get()));
                String guarded = vat.saveCustomOnly(helper.getLevel().registryAccess()).toString();
                guard.discard();
                helper.assertFalse(guarded.contains("owner"), "guarded");
                use(helper, p, at, new ItemStack(Sontarans.BATON.get()));
                helper.assertTrue(vat.saveCustomOnly(helper.getLevel().registryAccess()).hasUUID("owner"), "taken over");
            });
        });
    }

    private static void use(GameTestHelper helper, Player p, BlockPos at, ItemStack with) {
        p.setItemInHand(InteractionHand.MAIN_HAND, with);
        BlockPos abs = helper.absolutePos(at);
        helper.getLevel().getBlockState(abs).useItemOn(with, helper.getLevel(), p, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.SOUTH, abs, false));
    }

    /** Their armour fools them from afar, not from near, and its vent is as weak as theirs. */
    @GameTest(template = EMPTY, batch = VATS)
    public static void theSuitHasTheirStrengthAndTheirWeakness(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(-2, 0, -2), new BlockPos(12, 0, 4), 1, () -> {
            var suit = SontaranData.settings().suit();
            Player p = player(helper, 1, 1);
            Sontaran s = soldier(helper, "trooper", 1 + suit.notice() + 1, 1, UUID.randomUUID());
            face(s);
            helper.assertFalse(Suit.passes(p, s), "no suit");
            Sontarans.SUIT.forEach((type, item) -> p.setItemSlot(type.getSlot(), item.get().getDefaultInstance()));
            helper.assertTrue(Suit.passes(p, s), "fooled from afar");
            s.setPos(p.position().add(0, 0, 2));
            helper.assertFalse(Suit.passes(p, s), "not from near");
            s.discard();
            p.setYRot(0);
            p.yBodyRot = 0;
            float front = wound(helper, p, 0, 2);
            float back = wound(helper, p, 0, -2);
            helper.assertTrue(back > front * 1.5f, "vent " + back + ", front " + front);
            helper.succeed();
        });
    }

    /** What a blow of 10 costs this player, from a zombie standing this far off and looking at the neck. */
    private static float wound(GameTestHelper helper, Player p, double dx, double dz) {
        var z = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
        z.setPos(p.position().add(dx, 0, dz));
        z.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                p.position().add(0, p.getBbHeight() * 0.8, 0));
        p.setHealth(p.getMaxHealth());
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().mobAttack(z), 10);
        return p.getMaxHealth() - p.getHealth();
    }

    /** Faces are seen: nobody wears a helmet on arrival, officers only once hurt, and a vent blow knocks it off. */
    @GameTest(template = "arena", batch = "sontarans_helmets", timeoutTicks = 500)
    public static void helmetsComeOff(GameTestHelper helper) {
        TestArea.whenLoaded(helper, BlockPos.ZERO, new BlockPos(25, 0, 19), 1, () -> {
            Sontaran officer = soldier(helper, "commander", 6, 10, UUID.randomUUID());
            helper.assertFalse(officer.hasHelmet(), "bareheaded on arrival");
            Player p = player(helper, 6, 13);
            boolean[] worn = {false};
            officer.hurt(officer.damageSources().playerAttack(p), 1);
            helper.succeedWhen(() -> {
                worn[0] |= officer.hasHelmet();
                helper.assertTrue(worn[0], "on once hurt");
                helper.assertFalse(officer.hasHelmet(), "off again");
            });
        });
    }
}
