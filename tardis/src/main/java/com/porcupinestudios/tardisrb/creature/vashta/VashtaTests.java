package com.porcupinestudios.tardisrb.creature.vashta;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.vashta.gear.ContainmentJarItem;
import com.porcupinestudios.tardisrb.creature.vashta.gear.ExpeditionSuit;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Vashta Nerada (docs/plans/vashta-nerada.md): they eat in the dark and not in the light, light burns them and
 * swords don't, the extra shadow runs out of patience and can be starved or bottled, the armoured dead get up and give
 * the armour back, libraries hatch them, and a hive keeps its word as long as you do. In {@code dark_room}, a sealed
 * stone box of 11 x 4 x 7 (its floor is at y 1: a test's y 0 is under the template).
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VashtaTests {
    private static final String ROOM = "dark_room";
    private static final String BATCH = "vashta";
    private static final int TIMEOUT = 1200;
    private static final BlockPos WEST = new BlockPos(2, 2, 4);
    private static final BlockPos EAST = new BlockPos(10, 2, 4);

    private VashtaTests() {}

    /**
     * Runs steps in order, each once its condition holds. Light is worked out on another thread while a test server
     * ticks as fast as it can, so how many ticks a lamp takes to light a room (or a sealed room to go dark) is
     * anyone's guess: wait for the light, never for a number of ticks.
     */
    private static final class Steps {
        private record Step(String waitingFor, BooleanSupplier ready, Runnable then) {}

        private final GameTestHelper helper;
        private final Deque<Step> steps = new ArrayDeque<>();

        Steps(GameTestHelper helper) {
            this.helper = helper;
            TestArea.load(helper, BlockPos.ZERO, new BlockPos(12, 0, 8));
        }

        /** First the room is dark from end to end and its chunks tick. */
        static Steps inTheDark(GameTestHelper helper, Runnable then) {
            return new Steps(helper).when("the dark", () -> light(helper, WEST) == 0 && light(helper, EAST) == 0
                    && TestArea.ticking(helper, BlockPos.ZERO, new BlockPos(12, 0, 8)), then);
        }

        Steps when(String waitingFor, BooleanSupplier ready, Runnable then) {
            steps.add(new Step(waitingFor, ready, then));
            return this;
        }

        Steps after(int ticks, Runnable then) {
            int[] left = {ticks};
            return when(ticks + " ticks", () -> left[0]-- <= 0, then);
        }

        void run() {
            int[] tick = {0};
            helper.onEachTick(() -> {
                if (steps.isEmpty()) {
                    return;
                }
                if (steps.peek().ready.getAsBoolean()) {
                    steps.poll().then.run();
                    if (steps.isEmpty()) {
                        helper.succeed();
                    }
                } else if (++tick[0] > TIMEOUT - 100) {
                    helper.fail("still waiting for " + steps.peek().waitingFor + "; light " + light(helper, WEST)
                            + " west, " + light(helper, EAST) + " east; " + helper.getLevel()
                            .getEntitiesOfClass(net.minecraft.world.entity.Entity.class, helper.getBounds()).stream()
                            .map(e -> e.getType().toShortString() + "@" + helper.relativePos(e.blockPosition()).toShortString()
                                    + (e instanceof VashtaSwarm s ? " mass " + s.mass() : "")).toList());
                }
            });
        }
    }

    private static double light(GameTestHelper helper, BlockPos at) {
        return Shade.light(helper.getLevel(), helper.absolutePos(at));
    }

    private static VashtaSwarm swarm(GameTestHelper helper, BlockPos at, float mass) {
        return VashtaSwarm.release(helper.getLevel(), Vec3.atBottomCenterOf(helper.absolutePos(at)), mass, 0);
    }

    private static ServerPlayer player(GameTestHelper helper, BlockPos at, String name) {
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(
                ("vashta-" + name).getBytes()), name));
        Vec3 v = Vec3.atBottomCenterOf(helper.absolutePos(at));
        p.setPos(v.x, v.y, v.z);
        p.getInventory().clearContent();
        Shadowed.remove(p);
        return p;
    }

    private static void ticks(ServerPlayer p, int n) {
        for (int i = 0; i < n; i++) {
            p.tickCount++;
            Shadowed.tick(p);
        }
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void eatsInTheDarkAndLeavesBones(GameTestHelper helper) {
        VashtaSwarm[] swarm = new VashtaSwarm[1];
        Pig[] pig = new Pig[1];
        Steps.inTheDark(helper, () -> {
            swarm[0] = swarm(helper, WEST, 6);
            pig[0] = helper.spawn(EntityType.PIG, WEST.east());
        }).when("the pig to be eaten", () -> !pig[0].isAlive(), () -> {
            helper.assertTrue(swarm[0].mass() > 6, "it grew: " + swarm[0].mass());
            helper.assertItemEntityPresent(Items.BONE);
            helper.assertItemEntityNotPresent(Items.PORKCHOP);
        }).run();
    }

    /** Hungry, with prey in plain sight across a lit floor: it waits at the edge of the light. */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void staysOutOfTheLight(GameTestHelper helper) {
        VashtaSwarm[] swarm = new VashtaSwarm[1];
        Pig[] pig = new Pig[1];
        double[] brightest = {0};
        Steps.inTheDark(helper, () -> {
            // a wall with a gap, so that the west end stays dark
            for (int z = 1; z <= 7; z++) {
                for (int y = 2; y <= 5; y++) {
                    if (z != 7 || y > 2) {
                        helper.setBlock(new BlockPos(5, y, z), Blocks.STONE);
                    }
                }
            }
            helper.setBlock(new BlockPos(10, 4, 1), Blocks.GLOWSTONE);
        }).when("light in the east, dark in the west", () -> light(helper, EAST) >= 10
                && light(helper, new BlockPos(2, 2, 2)) <= 4, () -> {
            swarm[0] = swarm(helper, new BlockPos(2, 2, 2), 3);
            pig[0] = helper.spawnWithNoFreeWill(EntityType.PIG, EAST);
        }).after(200, () -> {
            helper.assertTrue(swarm[0].isAlive() && swarm[0].mass() > 2.5, "it burned: " + swarm[0].mass());
            helper.assertTrue(pig[0].getHealth() == pig[0].getMaxHealth(), "the pig in the light was hurt");
            helper.assertTrue(brightest[0] < VashtaTuning.get().light().burn(), "it went into light " + brightest[0]);
        }).run();
        helper.onEachTick(() -> {
            if (swarm[0] != null) {
                brightest[0] = Math.max(brightest[0], Shade.light(helper.getLevel(), swarm[0].blockPosition()));
            }
        });
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void lightBurnsItAndSwordsDont(GameTestHelper helper) {
        VashtaSwarm[] swarm = new VashtaSwarm[1];
        Steps.inTheDark(helper, () -> {
            VashtaSwarm s = swarm[0] = swarm(helper, WEST, 4);
            Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, EAST);
            helper.assertFalse(s.hurt(helper.getLevel().damageSources().mobAttack(zombie), 100), "a blow landed");
            helper.assertTrue(s.mass() == 4, "a blow cost it mass");
            helper.assertTrue(s.hurt(helper.getLevel().damageSources().inFire(), 1), "fire did nothing");
            helper.assertTrue(s.mass() == 3, "fire cost " + (4 - s.mass()));
            for (int x = 1; x <= 11; x += 3) {
                helper.setBlock(new BlockPos(x, 5, 2), Blocks.GLOWSTONE);
                helper.setBlock(new BlockPos(x, 5, 6), Blocks.GLOWSTONE);
            }
        }).when("light to burn it away", () -> !swarm[0].isAlive(), () -> { }).run();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void meatFillsIt(GameTestHelper helper) {
        VashtaSwarm[] swarm = new VashtaSwarm[1];
        ItemEntity[] chicken = new ItemEntity[1];
        Steps.inTheDark(helper, () -> {
            swarm[0] = swarm(helper, WEST, 6);
            chicken[0] = helper.spawnItem(Items.CHICKEN, Vec3.atBottomCenterOf(WEST));
        }).when("the chicken leg to be a bone", () -> chicken[0].getItem().is(Items.BONE),
                () -> helper.assertTrue(swarm[0].full(), "it is not full")).run();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void bigOnesPutLightsOut(GameTestHelper helper) {
        BlockPos lamp = new BlockPos(6, 5, 4);
        Steps.inTheDark(helper, () -> {
            helper.setBlock(lamp, Blocks.SOUL_LANTERN.defaultBlockState().setValue(
                    net.minecraft.world.level.block.LanternBlock.HANGING, true));
            swarm(helper, WEST, 23);
        }).when("the lantern to go out", () -> !helper.getBlockState(lamp).is(Blocks.SOUL_LANTERN), () -> { }).run();
    }

    /** A second shadow: in the dark its patience runs out and it chews on the suit; bright light starves it. */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void theExtraShadow(GameTestHelper helper) {
        ServerPlayer p = player(helper, WEST, "donna");
        Steps.inTheDark(helper, () -> {
            VashtaTuning.Latch t = VashtaTuning.get().latch();
            VashtaSwarm swarm = swarm(helper, EAST, 6);
            Shadowed.touch(p, swarm, t.contact() - 1);
            helper.assertTrue(Shadowed.get(p).none(), "too soon");
            Shadowed.touch(p, swarm, 1);
            helper.assertFalse(Shadowed.get(p).none(), "no shadow followed");
            helper.assertTrue(swarm.mass() == 6 - t.mass(), "it left part of itself: " + swarm.mass());
            swarm.discard();
            helper.assertTrue(Shadowed.stage(Shadowed.get(p)) == 1, "stage 1");
            ticks(p, t.patience() - 1);
            helper.assertTrue(Shadowed.stage(Shadowed.get(p)) == 3, "about to feed");
            p.setItemSlot(EquipmentSlot.HEAD, VashtaContent.HELMET.toStack());
            p.setItemSlot(EquipmentSlot.CHEST, VashtaContent.CHEST.toStack());
            p.setItemSlot(EquipmentSlot.LEGS, VashtaContent.LEGS.toStack());
            helper.assertFalse(ExpeditionSuit.sealed(p), "no boots, no seal");
            p.setItemSlot(EquipmentSlot.FEET, VashtaContent.BOOTS.toStack());
            helper.assertTrue(ExpeditionSuit.sealed(p), "sealed");
            ticks(p, (int) (t.suitPatience() * 2 + t.biteTicks()) + 10);
            helper.assertTrue(Shadowed.stage(Shadowed.get(p)) == 4, "feeding");
            helper.assertTrue(p.getInventory().armor.stream().anyMatch(ItemStack::isDamaged), "the suit took the bites");
            helper.setBlock(WEST.above(2), Blocks.GLOWSTONE);
        }).when("light", () -> light(helper, WEST) >= 13, () -> {
            ticks(p, VashtaTuning.get().latch().starve() + 1);
            helper.assertTrue(Shadowed.get(p).none(), "still there after " + Shadowed.get(p).starved() + " ticks");
        }).run();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void aJarTakesTheShadow(GameTestHelper helper) {
        ServerPlayer p = player(helper, WEST, "river");
        Steps.inTheDark(helper, () -> {
            Shadowed.latch(p, 4, 0);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VashtaContent.JAR.get(), 2));
            p.getMainHandItem().use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
            helper.assertFalse(Shadowed.get(p).none(), "it came off in the dark");
            helper.setBlock(WEST.above(2), Blocks.GLOWSTONE);
        }).when("light", () -> light(helper, WEST) >= 13, () -> {
            p.getMainHandItem().use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
            helper.assertTrue(Shadowed.get(p).none(), "it is not in the jar");
            helper.assertTrue(p.getInventory().items.stream().anyMatch(s -> ContainmentJarItem.mass(s) == 4),
                    "no full jar: " + p.getInventory().items);
        }).run();
    }

    /** Eaten in armour, a body gets up; beaten, it gives the armour back and the swarm comes out. */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void theArmouredDeadGetUp(GameTestHelper helper) {
        Steps.inTheDark(helper, () -> {
            Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, WEST);
            zombie.setBaby(false);
            zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            zombie.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            zombie.setGuaranteedDrop(EquipmentSlot.HEAD);
            zombie.setGuaranteedDrop(EquipmentSlot.CHEST);
            VashtaSwarm swarm = swarm(helper, WEST, 8);
            zombie.hurt(Prey.damage(swarm), 1000);
            swarm.discard();
            helper.assertEntityPresent(VashtaContent.SUIT.get());
            helper.assertItemEntityNotPresent(Items.IRON_CHESTPLATE);
            SwarmSuit suit = helper.getEntities(VashtaContent.SUIT.get()).getFirst();
            helper.assertTrue(suit.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "in its armour");
            suit.hurt(helper.getLevel().damageSources().generic(), 1000);
            suit.hurt(helper.getLevel().damageSources().genericKill(), 1000);
            helper.assertEntityPresent(VashtaContent.SWARM.get());
            helper.assertItemEntityPresent(Items.IRON_CHESTPLATE);
            helper.assertItemEntityPresent(Items.IRON_HELMET);
        }).run();
    }

    /** Dark books hatch a hive; the same library is the same hive. */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void booksAreForests(GameTestHelper helper) {
        Steps.inTheDark(helper, () -> {
            BlockPos at = helper.absolutePos(new BlockPos(6, 2, 4));
            helper.assertTrue(Hives.library(helper.getLevel(), at).isEmpty(), "no books, no hive");
            int left = VashtaTuning.get().hive().shelves();
            for (int x = 1; x <= 11 && left > 0; x++) {
                for (int y = 2; y <= 5 && left > 0; y++, left--) {
                    helper.setBlock(new BlockPos(x, y, 1), Blocks.BOOKSHELF);
                }
            }
            var hive = Hives.library(helper.getLevel(), at);
            helper.assertTrue(hive.isPresent() && hive.get().library(), "a library is a hive");
            helper.assertTrue(hive.get().id() == Hives.library(helper.getLevel(), at).get().id(), "the same one");
            helper.assertTrue(HiveDirector.darkSpot(helper.getLevel(), Vec3.atBottomCenterOf(at), 1, 4).isPresent(),
                    "nowhere for a swarm to come out");
        }).run();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void aHiveKeepsItsWordWhileYouDo(GameTestHelper helper) {
        Steps.inTheDark(helper, () -> {
            VashtaTuning.Treaty t = VashtaTuning.get().treaty();
            ServerPlayer p = player(helper, WEST, "lux");
            HiveMemory m = HiveMemory.get(helper.getLevel().getServer());
            long hive = 0x5EED0000L + helper.absolutePos(BlockPos.ZERO).asLong();
            var gear = new EnumMap<EquipmentSlot, SwarmSuit.Worn>(EquipmentSlot.class);
            SwarmSuit suit = SwarmSuit.raise(helper.getLevel(), p, gear, 6, hive);
            suit.setNoAi(true);
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(VashtaContent.RELAY.get()));
            m.addAnger(hive, t.offeringCalm() + 5);
            Parley.say(p, suit.getId(), Parley.Topic.PLEDGE.ordinal());
            helper.assertFalse(m.pledged(hive, p.getUUID()), "too angry to listen");
            p.getInventory().add(new ItemStack(Items.BEEF, t.offering()));
            Parley.say(p, suit.getId(), Parley.Topic.OFFER.ordinal());
            helper.assertTrue(p.getInventory().countItem(Items.BEEF) == 0, "it took the meat");
            helper.assertTrue(Math.abs(m.anger(hive) - 5) < 0.1, "calmer: " + m.anger(hive));
            helper.assertFalse(m.spares(hive, p), "no promise yet");
            Parley.say(p, suit.getId(), Parley.Topic.PLEDGE.ordinal());
            helper.assertTrue(m.spares(hive, p), "pledged");
            helper.assertFalse(suit.canAttack((LivingEntity) p), "the suit keeps the word too");
            for (int i = 0; i < t.logs(); i++) {
                helper.assertFalse(m.felled(hive, p.getUUID()), "log " + i + " is forgiven");
            }
            helper.assertTrue(m.felled(hive, p.getUUID()), "one too many");
            helper.assertFalse(m.spares(hive, p), "the pledge is off");
            helper.assertTrue(m.anger(hive) == 100, "and it is furious");
        }).run();
    }

    /** Hives come from the seed alone: asking again after forgetting everything gives the same answer. */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = TIMEOUT)
    public static void hivesAreWorkedOutNotStored(GameTestHelper helper) {
        BlockPos.betweenClosedStream(-3, 0, -3, 3, 0, 3).forEach(c -> {
            BlockPos at = new BlockPos(c.getX() * 500, 64, c.getZ() * 500);
            var first = Hives.forest(helper.getLevel(), at);
            Hives.clear();
            helper.assertTrue(first.equals(Hives.forest(helper.getLevel(), at)), "a hive moved at " + at);
        });
        helper.assertTrue(VashtaTuning.get() != VashtaTuning.DEFAULT, "settings.json loaded");
        helper.succeed();
    }
}
