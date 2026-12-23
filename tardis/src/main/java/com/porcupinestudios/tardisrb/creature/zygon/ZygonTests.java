package com.porcupinestudios.tardisrb.creature.zygon;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Zygons' done-when (docs/plans/zygons.md): they take somebody, seal them in a pod and live as them; the form
 * follows the rules of its print; players can do the same; the Osgood boxes do what they say; the Skarasen follows the
 * signal; the ship is dry. Tests that change the server-wide state run in batches of their own and put it back.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ZygonTests {
    private static final String EMPTY = "empty";
    private static final BlockPos A = new BlockPos(1, 2, 1);
    private static final BlockPos B = new BlockPos(4, 2, 4);

    private ZygonTests() {}

    private static ZygonWorld world(GameTestHelper helper) {
        return ZygonWorld.get(helper.getLevel().getServer());
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
        p.setPos(helper.absolutePos(new BlockPos(1, 2, 3)).getCenter());
        return p;
    }

    /** A pod with a villager asleep in it. */
    private static SpecimenPodBlockEntity pod(GameTestHelper helper, BlockPos at) {
        ServerLevel level = helper.getLevel();
        SpecimenPodBlock.place(level, helper.absolutePos(at), Direction.NORTH);
        SpecimenPodBlockEntity pod = (SpecimenPodBlockEntity) level.getBlockEntity(helper.absolutePos(at));
        helper.assertTrue(pod != null && pod.seal(helper.spawn(EntityType.VILLAGER, A), false), "a villager goes into the pod");
        return pod;
    }

    private static Zygon impostor(GameTestHelper helper, SpecimenPodBlockEntity pod, BlockPos at) {
        Zygon z = helper.spawn(Zygons.ZYGON.get(), at);
        z.setHome(pod.getBlockPos());
        z.wear(pod.print(helper.getLevel()).orElseThrow(), helper.absolutePos(at));
        return z;
    }

    @GameTest(template = EMPTY, batch = "zygon")
    public static void zygonDataLoads(GameTestHelper helper) {
        helper.assertTrue(ZygonCaste.LOADER.lastErrors().isEmpty() && ZygonRules.LOADER.lastErrors().isEmpty(),
                "no errors: " + ZygonCaste.LOADER.lastErrors() + ZygonRules.LOADER.lastErrors());
        for (var id : List.of(ZygonCaste.HATCHLING, ZygonCaste.ZYGON, ZygonCaste.WARRIOR, ZygonCaste.COMMANDER)) {
            helper.assertTrue(ZygonCaste.all().containsKey(id), "caste " + id);
        }
        helper.assertTrue(ZygonRules.get().offers().size() == 6, "a commander has trades");
        Zygon z = helper.spawn(Zygons.ZYGON.get(), A);
        z.setCaste(ZygonCaste.COMMANDER);
        helper.assertTrue(z.getMaxHealth() == 90, "the caste sets its health: " + z.getMaxHealth());
        helper.succeed();
    }

    /**
     * Earlier tests leave their impostors and villagers about. Near a Zygon that is to abduct someone they fill its
     * cell's share of impostors, or get taken instead, and it then waits a minute before it tries again.
     */
    static void clearOthers(GameTestHelper helper) {
        double r = ZygonRules.get().infiltration().impostorRadius() + 16;
        var others = helper.getLevel().getEntitiesOfClass(LivingEntity.class,
                new AABB(helper.absolutePos(A)).inflate(r), e -> e instanceof Zygon || Zygons.isSpecimen(e));
        long impostors = others.stream().filter(e -> e instanceof Zygon z && z.print() != null).count();
        TardisRB.LOG.info("[zygon tests] cleared {} left by earlier tests, {} of them impostors", others.size(), impostors);
        others.stream().filter(e -> !(e instanceof Player)).forEach(LivingEntity::discard);
    }

    @GameTest(template = EMPTY, batch = "zygon_abduct", timeoutTicks = 1200)
    public static void zygonTakesAVillagersPlace(GameTestHelper helper) {
        if (com.porcupinestudios.ringbearer.api.people.People.exist()) {
            helper.succeed(); // villagers only stand in for people: ZygonColonistTests has the real thing
            return;
        }
        TestArea.whenLoaded(helper, new BlockPos(-8, 0, -8), new BlockPos(16, 0, 16), 1, () -> {
            clearOthers(helper);
            Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(7, 2, 7));
            UUID id = villager.getUUID();
            Zygon z = helper.spawn(Zygons.ZYGON.get(), A);
            z.setCaste(ZygonCaste.ZYGON);
            z.setSplinter(false);
            helper.succeedWhen(() -> {
                helper.assertTrue(world(helper).inPod(id), "the villager is in a pod (carried: " + z.isVehicle() + ")");
                helper.assertTrue(villager.isRemoved(), "and nowhere else");
                helper.assertTrue(Disguises.get(z).type().getPath().equals("villager"), "the Zygon looks like one");
            });
        });
    }

    @GameTest(template = EMPTY, batch = "zygon", timeoutTicks = 100)
    public static void breakingThePodUnmasksTheImpostor(GameTestHelper helper) {
        TestArea.whenLoaded(helper, BlockPos.ZERO, B, 1, () -> {
            SpecimenPodBlockEntity pod = pod(helper, new BlockPos(3, 2, 3));
            UUID id = pod.occupantId().orElseThrow();
            Zygon z = impostor(helper, pod, A);
            helper.assertTrue(z.isDisguised() && z.freshness() > 0.99f, "wears a fresh form");
            helper.getLevel().destroyBlock(pod.getBlockPos().above(), false); // either half will do
            helper.assertTrue(helper.getLevel().getEntity(id) instanceof Villager v && v.isAlive(), "the same villager is out");
            helper.assertFalse(world(helper).inPod(id), "and off the list");
            helper.succeedWhen(() -> helper.assertFalse(z.isDisguised(), "the form is gone"));
        });
    }

    @GameTest(template = EMPTY, batch = "zygon")
    public static void aHitDropsTheFormAndTheVictim(GameTestHelper helper) {
        SpecimenPodBlockEntity pod = pod(helper, new BlockPos(3, 2, 3));
        Zygon z = impostor(helper, pod, A);
        Villager carried = helper.spawn(EntityType.VILLAGER, A);
        carried.startRiding(z, true);
        helper.assertTrue(z.getControllingPassenger() == null, "a victim doesn't drive");
        z.hurt(z.damageSources().generic(), 6);
        helper.assertFalse(z.isDisguised(), "unmasked");
        helper.assertFalse(carried.isPassenger(), "dropped");
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = "zygon_renew", timeoutTicks = 400)
    public static void aStalePrintIsRenewedAtThePod(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(-2, 0, -2), new BlockPos(10, 0, 10), 1, () -> {
            SpecimenPodBlockEntity pod = pod(helper, new BlockPos(8, 2, 8));
            Zygon z = impostor(helper, pod, A);
            BodyPrint p = z.print();
            long old = p.taken() - (long) (ZygonRules.get().print().lifetime() * 0.75); // may be before the world began
            z.wear(new BodyPrint(p.form(), p.original(), old, true), z.blockPosition());
            helper.assertTrue(z.freshness() < 0.3f, "old: " + z.freshness());
            helper.succeedWhen(() -> helper.assertTrue(z.isDisguised() && z.freshness() > 0.9f,
                    "renewed: " + z.freshness()));
        });
    }

    @GameTest(template = EMPTY, batch = "zygon")
    public static void playersWearPrintsByTheSameRules(GameTestHelper helper) {
        ServerPlayer p = player(helper, "zygon_print");
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, A);
        ItemStack receptor = new ItemStack(Zygons.RECEPTOR.get());
        helper.assertFalse(PrintReceptorItem.takeFrom(receptor, p, pig), "nobody holds still for it");
        pig.addEffect(new MobEffectInstance(Zygons.VENOM, 100));
        helper.assertTrue(PrintReceptorItem.takeFrom(receptor, p, pig), "a stunned pig does");
        BodyPrint loose = receptor.get(Zygons.PRINT);
        helper.assertTrue(loose != null && !loose.linked(), "a loose print");

        SpecimenPodBlockEntity pod = pod(helper, new BlockPos(3, 2, 3));
        BodyPrint linked = pod.print(helper.getLevel()).orElseThrow();
        ZygonEvents.putOn(p, linked);
        ZygonEvents.check(p);
        helper.assertTrue(Disguises.get(p).type().getPath().equals("villager"), "the player looks like the villager");
        pod.release(helper.getLevel(), p);
        ZygonEvents.check(p);
        helper.assertFalse(Disguises.isDisguised(p) || ZygonEvents.wearsPrint(p), "until the villager is freed");
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = "zygon")
    public static void theScannerSeesThroughThem(GameTestHelper helper) {
        Zygon z = impostor(helper, pod(helper, new BlockPos(3, 2, 3)), A);
        ServerPlayer p = player(helper, "zygon_scan");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertFalse(Disguises.seesThrough(p, z), "bare eyes are fooled");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Zygons.SCANNER.get()));
        helper.assertTrue(Disguises.seesThrough(p, z), "the scanner isn't");
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = "zygon", timeoutTicks = 200)
    public static void aSpoiledVatPoisonsWhoeverDrinks(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(-2, 0, -2), new BlockPos(8, 0, 8), 1, () -> {
            helper.setBlock(new BlockPos(5, 2, 5), Zygons.VAT.get().defaultBlockState().setValue(LactoVatBlock.LEVEL, 3)
                    .setValue(LactoVatBlock.POISONED, true));
            Zygon z = helper.spawn(Zygons.ZYGON.get(), A);
            z.setHealth(5);
            helper.succeedWhen(() -> helper.assertTrue(z.hasEffect(net.minecraft.world.effect.MobEffects.WITHER),
                    "it drank, and it was bad"));
        });
    }

    // ---- the boxes: each in its own batch, since they change the whole server

    private static OsgoodBoxBlockEntity box(GameTestHelper helper, BlockPos at, Block box) {
        helper.setBlock(at, box.defaultBlockState().setValue(OsgoodBoxBlock.OPEN, true));
        OsgoodBoxBlockEntity be = helper.getBlockEntity(at);
        be.opened();
        return be;
    }

    /** Presses the button that does the box's first thing ({@code first}) or its second. */
    private static void press(GameTestHelper helper, BlockPos at, OsgoodBoxBlock box, boolean first) {
        OsgoodBoxBlockEntity be = box(helper, at, box);
        BlockPos p = helper.absolutePos(at);
        box.press(helper.getLevel(), p, helper.getLevel().getBlockState(p), be.swapped() != first);
        helper.assertTrue(be.spent(), "pressed");
    }

    @GameTest(template = EMPTY, batch = "zygon_box_unmask", timeoutTicks = 100)
    public static void theBlueBoxUnmasksThemAll(GameTestHelper helper) {
        TestArea.whenLoaded(helper, BlockPos.ZERO, B, 1, () -> {
            Zygon z = impostor(helper, pod(helper, new BlockPos(3, 2, 3)), A);
            press(helper, new BlockPos(1, 2, 4), Zygons.BLUE_BOX.get(), true);
            helper.succeedWhen(() -> {
                helper.assertFalse(z.isDisguised(), "unmasked");
                helper.assertFalse(z.canTakeForms(), "and can't take another form yet");
                world(helper).reset();
            });
        });
    }

    @GameTest(template = EMPTY, batch = "zygon_box_stable")
    public static void orMakesTheirFormsPermanent(GameTestHelper helper) {
        SpecimenPodBlockEntity pod = pod(helper, new BlockPos(3, 2, 3));
        BodyPrint print = pod.print(helper.getLevel()).orElseThrow();
        press(helper, new BlockPos(1, 2, 4), Zygons.BLUE_BOX.get(), false);
        pod.release(helper.getLevel(), null);
        float left = print.freshness(helper.getLevel().getServer());
        world(helper).reset();
        helper.assertTrue(left == 1, "a print needs no original any more: " + left);
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = "zygon_box_purge", timeoutTicks = 100)
    public static void theRedBoxKillsThemAll(GameTestHelper helper) {
        TestArea.whenLoaded(helper, BlockPos.ZERO, B, 1, () -> {
            Zygon z = helper.spawn(Zygons.ZYGON.get(), A);
            press(helper, new BlockPos(1, 2, 4), Zygons.RED_BOX.get(), true);
            helper.succeedWhen(() -> {
                helper.assertTrue(z.isDeadOrDying(), "dead");
                world(helper).reset();
            });
        });
    }

    @GameTest(template = EMPTY, batch = "zygon_treaty")
    public static void closingBothBoxesMakesPeace(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Zygon commander = helper.spawn(Zygons.ZYGON.get(), A);
        commander.setCaste(ZygonCaste.COMMANDER);
        ServerPlayer p = player(helper, "zygon_treaty");
        BlockPos red = new BlockPos(3, 2, 1), blue = new BlockPos(3, 2, 3);
        box(helper, red, Zygons.RED_BOX.get());
        box(helper, blue, Zygons.BLUE_BOX.get());
        BlockPos r = helper.absolutePos(red), b = helper.absolutePos(blue);
        Zygons.RED_BOX.get().close(level, r, level.getBlockState(r));
        helper.assertFalse(world(helper).treaty(), "one box closed is no treaty");
        Zygons.BLUE_BOX.get().close(level, b, level.getBlockState(b));
        boolean signed = world(helper).treaty();
        boolean calm = !commander.hostileTo(p);
        commander.hurt(level.damageSources().playerAttack(p), 1);
        boolean broken = commander.hostileTo(p) && world(helper).treaty();
        world(helper).reset();
        helper.assertTrue(signed, "both closed beside a commander is");
        helper.assertTrue(calm, "it leaves players be");
        helper.assertTrue(broken, "whoever attacks one breaks it, for themselves alone");
        helper.succeed();
    }

    // ---- the Skarasen and the ship

    @GameTest(template = EMPTY, batch = "zygon_skarasen", timeoutTicks = 200)
    public static void theSkarasenFollowsTheSignal(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(-8, 0, -8), new BlockPos(24, 0, 24), 1, () -> {
            Skarasen beast = helper.spawn(Zygons.SKARASEN.get(), A);
            LivingEntity pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(16, 2, 16));
            ServerPlayer p = player(helper, "zygon_signal");
            boolean[] calmed = {false};
            TrilanicActivatorItem.signal(pig, p);
            helper.succeedWhen(() -> {
                if (!calmed[0]) {
                    helper.assertTrue(beast.getTarget() == pig, "it goes for whoever carries the signal");
                    beast.calm();
                    calmed[0] = true;
                }
                helper.assertTrue(beast.getTarget() == null, "until it swallows an activator");
                beast.discard();
            });
        });
    }

    /** Builds a pool of its own well above the ground, away from other plots. */
    @GameTest(template = EMPTY, batch = "zygon_ship", timeoutTicks = 200)
    public static void theShipIsDryAndCrewed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        int cx = (origin.getX() & ~15) + 8, cz = (origin.getZ() & ~15) + 8;
        BlockPos bed = new BlockPos(cx, origin.getY() + 40, cz);
        TestArea.whenLoaded(helper, bed.subtract(origin).offset(-24, 0, -24), bed.subtract(origin).offset(23, 0, 23), 1, () -> {
            for (BlockPos p : BlockPos.betweenClosed(bed.offset(-20, -14, -20), bed.offset(20, 8, 20))) {
                boolean rim = Math.abs(p.getX() - cx) == 20 || Math.abs(p.getZ() - cz) == 20;
                level.setBlock(p, (rim || p.getY() < bed.getY() ? Blocks.STONE : Blocks.WATER).defaultBlockState(), 2);
            }
            boolean built = Zygons.SHIP.get().place(FeatureConfiguration.NONE, level,
                    level.getChunkSource().getGenerator(), level.random, bed);
            helper.assertTrue(built, "a ship is built");
            long from = level.getGameTime();
            String[] found = {null};
            helper.succeedWhen(() -> {
                helper.assertTrue(level.getGameTime() > from + 80, "waiting for water to find a way in");
                if (found[0] == null) {
                    found[0] = inspectShip(level, bed);
                }
                helper.assertTrue(found[0].equals("pods 8, wet 0, commanders 1, Skarasens 1"), "found " + found[0]);
            });
        });
    }

    /** Counts what is in the ship, then clears it all away. */
    private static String inspectShip(ServerLevel level, BlockPos bed) {
        AABB in = new AABB(bed).inflate(18);
        int pods = 0;
        int wet = 0;
        for (BlockPos p : BlockPos.betweenClosed(bed.offset(-8, -7, -8), bed.offset(8, 0, 8))) {
            pods += level.getBlockEntity(p) instanceof SpecimenPodBlockEntity ? 1 : 0;
            boolean inside = ZygonShipFeature.out(p.getX() - bed.getX(), p.getY() - bed.getY() + 3, p.getZ() - bed.getZ()) < 0.8;
            wet += inside && level.getFluidState(p).is(FluidTags.WATER) ? 1 : 0;
        }
        int leaders = level.getEntitiesOfClass(Zygon.class, in, z -> z.casteData().leads()).size();
        int beasts = level.getEntitiesOfClass(Skarasen.class, in).size();
        for (BlockPos p : BlockPos.betweenClosed(bed.offset(-20, -14, -20), bed.offset(20, 8, 20))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        level.getEntitiesOfClass(LivingEntity.class, in).forEach(LivingEntity::discard);
        return "pods " + pods + ", wet " + wet + ", commanders " + leaders + ", Skarasens " + beasts;
    }

    @GameTest(template = EMPTY, batch = "zygon")
    public static void milkClearsTheVenom(GameTestHelper helper) {
        ServerPlayer p = player(helper, "zygon_milk");
        p.addEffect(new MobEffectInstance(Zygons.VENOM, 100));
        ItemStack left = Zygons.MILK.get().finishUsingItem(new ItemStack(Zygons.MILK.get()), helper.getLevel(), p);
        helper.assertFalse(p.hasEffect(Zygons.VENOM), "cleared");
        helper.assertTrue(left.is(Items.GLASS_BOTTLE), "and the bottle comes back: " + left);
        helper.succeed();
    }
}
