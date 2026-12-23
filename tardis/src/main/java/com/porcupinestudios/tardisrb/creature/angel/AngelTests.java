package com.porcupinestudios.tardisrb.creature.angel;

import com.porcupinestudios.ringbearer.api.ApiComponents;
import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.gametest.TimeTravelTests;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import com.porcupinestudios.tardisrb.time.gear.TimeTransit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Weeping Angels' done-when ({@code docs/plans/weeping-angels.md}): stone while seen, fast when not; two angels hold
 * each other; nothing breaks one, but it can be drained or starved to stone; the touch strands in the past and the slow
 * path leads home; statues raised from blocks and woken by time energy; stolen light and energy. Each test runs alone
 * (its own batch): an angel hunts, and is seen by, players on other tests' plots.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AngelTests {
    private static final String AREA = "platform";

    private AngelTests() {}

    /** Players and angels of one test, cleared away at its end. */
    private static final class Scene {
        final GameTestHelper helper;
        final List<ServerPlayer> players = new ArrayList<>();
        final List<WeepingAngel> angels = new ArrayList<>();
        boolean over;
        private int tick;
        private int ticks;
        private java.util.function.IntConsumer each;
        private Runnable end;

        Scene(GameTestHelper helper) {
            this.helper = helper;
            for (int x = -2; x < 14; x++) { // floor enough to run on
                for (int z = -2; z < 14; z++) {
                    helper.setBlock(x, 1, z, Blocks.STONE);
                    for (int y = 2; y < 6; y++) {
                        helper.setBlock(x, y, z, Blocks.AIR);
                    }
                }
            }
        }

        Vec3 at(double x, double z) {
            return helper.absoluteVec(new Vec3(x, 2, z));
        }

        ServerPlayer player(double x, double z, double lookX, double lookZ) {
            ServerPlayer p = TimeTravelTests.mockPlayer(helper);
            p.setGameMode(GameType.SURVIVAL);
            Vec3 at = at(x, z);
            p.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0, 0);
            look(p, lookX, lookZ);
            players.add(p);
            return p;
        }

        void look(ServerPlayer p, double x, double z) {
            Vec3 d = at(x, z).subtract(p.position());
            float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90;
            p.setYRot(yaw);
            p.setYHeadRot(yaw);
            p.setXRot(0);
        }

        WeepingAngel angel(double x, double z, float fed) {
            WeepingAngel a = AngelContent.ANGEL.get().create(helper.getLevel());
            Vec3 at = at(x, z);
            a.moveTo(at.x, at.y, at.z, 0, 0);
            a.setFed(fed);
            a.wake();
            helper.getLevel().addFreshEntity(a);
            angels.add(a);
            return a;
        }

        /** Runs {@code each} every tick (mock players don't tick themselves), then {@code end}. */
        void run(int ticks, java.util.function.IntConsumer each, Runnable end) {
            tick = 0;
            this.ticks = ticks;
            this.each = each;
            this.end = end;
        }

        /** One tick of the test. */
        void tick() {
            if (over || each == null) {
                return;
            }
            players.forEach(ServerPlayer::doTick);
            each.accept(++tick);
            if (!over && tick >= ticks) {
                each = null;
                end.run();
            }
        }

        void guard(Runnable r) {
            try {
                r.run();
            } catch (RuntimeException e) {
                clear();
                throw e;
            }
        }

        void clear() {
            over = true;
            angels.forEach(net.minecraft.world.entity.Entity::discard);
            players.forEach(p -> {
                TimeTravel.home(p);
                helper.getLevel().getServer().getPlayerList().remove(p);
            });
            players.clear();
            angels.clear();
        }

        void done() {
            clear();
            helper.succeed();
        }
    }

    /**
     * Sets a scene once the ground round the plot ticks (and the world is {@code age} ticks old), then runs it. All of
     * it hangs on one listener set at the start: the game crashes on much scheduling from inside a scheduled step.
     */
    private static void scene(GameTestHelper helper, long age, java.util.function.Consumer<Scene> body) {
        BlockPos from = new BlockPos(-2, 0, -2);
        BlockPos to = new BlockPos(14, 0, 14);
        TestArea.load(helper, from, to);
        Scene[] scene = new Scene[1];
        helper.onEachTick(() -> {
            if (scene[0] != null) {
                scene[0].guard(scene[0]::tick);
            } else if (TestArea.ticking(helper, from, to) && TimeTravel.now(helper.getLevel().getServer()) >= age) {
                helper.getLevel().setDayTime(6000);
                scene[0] = new Scene(helper);
                scene[0].guard(() -> body.accept(scene[0]));
            }
        });
    }

    private static void scene(GameTestHelper helper, java.util.function.Consumer<Scene> body) {
        scene(helper, 0, body);
    }

    @GameTest(template = AREA, batch = "angel_seen", timeoutTicks = 300)
    public static void stoneWhileSeenAndFastWhenNot(GameTestHelper helper) {
        scene(helper, s -> {
            ServerPlayer p = s.player(1, 1, 11, 1);
            WeepingAngel a = s.angel(11, 1, 0.5F);
            Vec3 from = a.position();
            s.run(20, i -> { }, () -> {
                helper.assertTrue(a.isLocked(), "seen, but not stone");
                helper.assertTrue(a.position().distanceTo(from) < 0.01, "moved while seen: " + a.position());
                s.look(p, -10, 1); // turns away
                int[] took = {0};
                s.run(60, i -> {
                    if (took[0] == 0 && a.distanceTo(p) < 3) {
                        took[0] = i;
                        s.look(p, 11, 1);
                    }
                }, () -> {
                    helper.assertTrue(took[0] > 0 && took[0] < 40, "never came, or slowly: " + took[0] + " at "
                            + a.position() + " from " + from);
                    helper.assertTrue(a.isLocked() && a.angelPose().eyesOpen(), "looked back at: locked "
                            + a.isLocked() + " " + a.angelPose());
                    helper.assertTrue(p.getHealth() == p.getMaxHealth(), "hurt though they looked back");
                    s.done();
                });
            });
        });
    }

    @GameTest(template = AREA, batch = "angel_kin", timeoutTicks = 400)
    public static void twoAngelsHoldEachOther(GameTestHelper helper) {
        scene(helper, s -> {
            ServerPlayer p = s.player(6, 6, 6, 60); // sees neither: they come from both sides
            WeepingAngel a = s.angel(1, 5.5, 0.5F);
            WeepingAngel b = s.angel(11, 5.5, 0.5F);
            boolean[] gone = {false};
            s.run(200, i -> {
                if (!gone[0]) {
                    p.setHealth(p.getMaxHealth());
                }
                if (!gone[0] && a.angelPose().eyesOpen() && b.angelPose().eyesOpen()) {
                    gone[0] = true; // slips out from between them
                    Vec3 out = s.at(6, 13);
                    p.teleportTo(out.x, out.y, out.z);
                }
            }, () -> {
                helper.assertTrue(gone[0], "they never both uncovered: " + a.angelPose() + " " + b.angelPose());
                helper.assertTrue(a.isHeldByKin() && b.isHeldByKin(), "not holding each other: " + a.isHeldByKin()
                        + " " + b.isHeldByKin() + " at " + a.position() + " " + b.position());
                s.done();
            });
        });
    }

    @GameTest(template = AREA, batch = "angel_unbreakable", timeoutTicks = 200)
    public static void nothingBreaksOne(GameTestHelper helper) {
        scene(helper, s -> {
            ServerPlayer p = s.player(3, 3, 5, 3);
            WeepingAngel a = s.angel(5, 3, 0.5F);
            float full = a.getHealth();
            for (var held : List.of(Items.NETHERITE_SWORD, Items.NETHERITE_PICKAXE, Items.MACE)) {
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(held));
                a.invulnerableTime = 0;
                a.hurt(p.damageSources().playerAttack(p), 1000);
            }
            a.hurt(p.damageSources().explosion(null, null), 1000);
            helper.assertTrue(a.isAlive() && a.getHealth() == full, "something marked it");
            s.done();
        });
    }

    /** The siphon draws an angel dry while it is looked at: a statue is left, and the time is in the siphon. */
    @GameTest(template = AREA, batch = "angel_siphon", timeoutTicks = 400)
    public static void theSiphonMakesAStatueOfIt(GameTestHelper helper) {
        scene(helper, s -> {
            var level = helper.getLevel();
            var t = AngelTuning.get();
            ServerPlayer p = s.player(2, 3, 7, 3);
            WeepingAngel a = s.angel(7.5, 3.5, 0.4F);
            s.look(p, 7.5, 3.5);
            ItemStack siphon = new ItemStack(AngelContent.SIPHON.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, siphon);
            siphon.use(level, p, InteractionHand.MAIN_HAND);
            BlockPos at = new BlockPos(7, 2, 3);
            int needs = (int) Math.ceil(0.4F / t.siphon().perSecond() * 20);
            s.run(needs / 2, i -> { }, () -> {
                helper.assertTrue(a.isAlive() && a.fed() < 0.3F && a.fed() > 0.1F, "half way it has " + a.fed());
                s.run(needs / 2 + 20, i -> { }, () -> {
                    helper.assertTrue(a.isRemoved(), "still an angel, with " + a.fed());
                    helper.assertBlockPresent(AngelContent.STATUE_BLOCK.get(), at);
                    helper.assertBlockPresent(AngelContent.STATUE_BLOCK.get(), at.above());
                    long got = TimeCharge.of(p.getMainHandItem()).energy();
                    helper.assertTrue(Math.abs(got - 0.4 * t.hunger().cellFull()) < 100, "in the siphon: " + got);
                    var statue = (AngelStatueBlockEntity) level.getBlockEntity(helper.absolutePos(at));
                    helper.assertTrue(statue.energy() == 0, "it went straight back in");
                    helper.assertItemEntityPresent(AngelContent.DUST.get(), at, 3);
                    s.done();
                });
            });
        });
    }

    /** Two that hold each other starve there, and the first to run dry is stone for good. */
    @GameTest(template = AREA, batch = "angel_starve", timeoutTicks = 500)
    public static void heldByKinTheyStarve(GameTestHelper helper) {
        scene(helper, s -> {
            WeepingAngel a = s.angel(4.5, 5.5, 0.0003F);
            WeepingAngel b = s.angel(7.5, 5.5, 0.5F);
            for (WeepingAngel each : List.of(a, b)) {
                float yaw = each == a ? -90 : 90;
                each.setYRot(yaw);
                each.setYHeadRot(yaw);
                each.setYBodyRot(yaw);
                each.setAngelPose(AngelPose.SCREAMING);
            }
            s.run(10, i -> { }, () -> {
                helper.assertTrue(a.isHeldByKin() && b.isHeldByKin(), "not holding each other");
                s.run(230, i -> { }, () -> {
                    helper.assertTrue(a.isRemoved(), "still an angel, with " + a.fed());
                    helper.assertBlockPresent(AngelContent.STATUE_BLOCK.get(), new BlockPos(4, 2, 5));
                    helper.assertTrue(b.isAlive() && b.fed() < 0.5F, "the other has " + b.fed());
                    s.done();
                });
            });
        });
    }

    /** Thrown back, the victim stands in the past; sleeping the days out brings them home. */
    @GameTest(template = AREA, batch = "angel_touch", timeoutTicks = 6000)
    public static void theTouchStrandsAndTheSlowPathLeadsHome(GameTestHelper helper) {
        scene(helper, AngelTuning.get().touch().minSpan() + 50, s -> {
            ServerPlayer p = s.player(3, 3, -10, 3);
            WeepingAngel a = s.angel(5, 3, 0);
            helper.assertTrue(AngelTouch.take(a, p, 0), "couldn't take them");
            helper.assertTrue(TimeTransit.travelling(p), "not on their way");
            helper.assertTrue(a.fed() > 0.05, "it fed on nothing: " + a.fed());
            int[] phase = {0};
            s.run(2500, i -> {
                if (phase[0] == 0 && !TimeTransit.travelling(p)) {
                    phase[0] = 1;
                    helper.assertTrue(PastWorlds.isPast(p.level().dimension()), "not in a past: "
                            + p.level().dimension().location());
                    helper.assertTrue(AngelTouch.stranded(p), "not stranded");
                    helper.assertTrue(p.onGround() || !p.level().getBlockState(p.blockPosition().below()).isAir(),
                            "left hanging in the air at " + p.position());
                    // one night in a real bed, by day: the stranded may
                    BlockPos bed = p.blockPosition().above();
                    p.serverLevel().setBlockAndUpdate(bed.north(), Blocks.RED_BED.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.BedBlock.PART,
                                    net.minecraft.world.level.block.state.properties.BedPart.HEAD));
                    p.serverLevel().setBlockAndUpdate(bed, Blocks.RED_BED.defaultBlockState());
                    p.teleportTo(bed.getX() + 0.5, bed.getY() + 1, bed.getZ() + 0.5);
                    var refused = p.startSleepInBed(bed.north()).left();
                    helper.assertTrue(refused.isEmpty(), "couldn't lie down: " + refused);
                } else if (phase[0] == 1 && !p.isSleeping() && !TimeTransit.travelling(p)) {
                    phase[0] = 2;
                    helper.assertTrue(AngelTouch.victim(p).slept() == 1, "slept " + AngelTouch.victim(p).slept());
                    int nights = AngelTouch.victim(p).nights();
                    for (int n = 1; n < nights; n++) {
                        AngelTouch.sleptANight(p);
                    }
                    helper.assertTrue(TimeTransit.travelling(p), "the slow path led nowhere");
                } else if (phase[0] == 1 && TimeTransit.travelling(p)) {
                    phase[0] = 2; // a single night was all it took
                } else if (phase[0] == 2 && !TimeTransit.travelling(p)) {
                    phase[0] = 3;
                    helper.assertTrue(TimeTravel.timeOf(p).isEmpty() && p.level() == helper.getLevel(),
                            "not home: " + p.level().dimension().location());
                    helper.assertTrue(!AngelTouch.stranded(p), "still counted as stranded");
                    s.done();
                }
            }, () -> helper.assertTrue(phase[0] == 3, "still on the way after it all: " + phase[0]));
        });
    }

    @GameTest(template = AREA, batch = "angel_tricks", timeoutTicks = 300)
    public static void stealsLightAndEnergyAndWakesStatues(GameTestHelper helper) {
        scene(helper, s -> {
            ServerPlayer p = s.player(1, 1, -10, 1);
            WeepingAngel a = s.angel(5, 5, 0.95F);
            a.setNoAi(true);
            helper.setBlock(6, 2, 6, Blocks.CAMPFIRE);
            helper.assertBlockProperty(new BlockPos(6, 2, 6), BlockStateProperties.LIT, true);
            AngelTricks.putOut(a, helper.getLevel(), 6);
            helper.assertBlockProperty(new BlockPos(6, 2, 6), BlockStateProperties.LIT, false);
            // full, it wakes a statue; seen, the statue waits
            a.setFed(1);
            BlockPos statue = helper.absolutePos(new BlockPos(5, 2, 8));
            AngelStatueBlock.raise(helper.getLevel(), statue, 0, AngelPose.WEEPING,
                    AngelStatueBlockEntity.Wear.WHOLE);
            s.look(p, 5, 8);
            helper.assertTrue(!AngelTricks.wakeStatue(a, helper.getLevel(), AngelTuning.get().tricks()),
                    "woke it before someone's eyes");
            s.look(p, -10, 1);
            helper.assertTrue(AngelTricks.wakeStatue(a, helper.getLevel(), AngelTuning.get().tricks()),
                    "a full angel woke nothing");
            helper.assertTrue(helper.getLevel().getBlockState(statue).isAir()
                    && helper.getLevel().getBlockState(statue.above()).isAir(), "the blocks are still there");
            var woken = helper.getLevel().getEntitiesOfClass(WeepingAngel.class,
                    new net.minecraft.world.phys.AABB(statue));
            helper.assertTrue(woken.size() == 1, "angels made: " + woken.size());
            woken.forEach(WeepingAngel::discard);
            helper.assertTrue(a.fed() < 0.9, "for nothing");
            // a TARDIS beside it
            var server = helper.getLevel().getServer();
            var tardises = com.porcupinestudios.tardisrb.core.TardisManager.get(server);
            var box = tardises.create(server, "Angel test", java.util.Optional.empty());
            box.setLocation(java.util.Optional.of(net.minecraft.core.GlobalPos.of(helper.getLevel().dimension(),
                    a.blockPosition().east(3))));
            var kinetic = TardisRB.id("kinetic");
            box.setEnergy(kinetic, 100);
            long had = box.energy(kinetic);
            float hungry = a.fed();
            boolean drank = AngelTricks.drinkTardis(a, helper.getLevel(), AngelTuning.get().hunger());
            long left = box.energy(kinetic);
            tardises.remove(box.id());
            helper.assertTrue(drank && left < had && a.fed() > hungry, "it left the TARDIS alone: " + had + " to " + left);
            // awake and unseen near someone carrying a cell, it drinks from it
            ItemStack cell = new ItemStack(Items.AMETHYST_SHARD);
            cell.set(ApiComponents.TIME_CHARGE.get(), new TimeCharge(1, 1000, 1000));
            p.getInventory().add(cell);
            helper.assertTrue(AngelTricks.timeAbout(p, AngelTuning.get().hunts()), "a full cell draws nothing");
            Vec3 far = s.at(1, 1);
            a.setNoAi(false);
            s.run(60, i -> {
                p.setHealth(p.getMaxHealth());
                p.teleportTo(far.x, far.y + 3, far.z); // out of its reach, not of its thirst
            }, () -> {
                helper.assertTrue(TimeCharge.total(p.getInventory(), 1) < 1000, "the cell is still full");
                s.done();
            });
        });
    }

    /** The ruined garden stands with angels among its statues; the detector dings for the angels only. */
    @GameTest(template = AREA, batch = "angel_garden", timeoutTicks = 200)
    public static void theGardenHoldsBothKinds(GameTestHelper helper) {
        scene(helper, s -> {
            var level = helper.getLevel();
            var garden = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries
                    .CONFIGURED_FEATURE).get(TardisRB.id("angel_garden"));
            helper.assertTrue(garden != null, "no garden feature");
            ServerPlayer p = s.player(6, 6, 0, 0);
            int[] kinds = new int[2];
            for (int seed = 0; seed < 12; seed++) {
                for (int x = -4; x < 17; x++) {
                    for (int z = -4; z < 17; z++) {
                        for (int y = 2; y < 9; y++) {
                            helper.setBlock(x, y, z, Blocks.AIR);
                        }
                    }
                }
                helper.assertTrue(garden.place(level, level.getChunkSource().getGenerator(),
                        net.minecraft.util.RandomSource.create(seed), helper.absolutePos(new BlockPos(6, 2, 6))),
                        "it found no room: seed " + seed);
                List<WeepingAngel> all = level.getEntitiesOfClass(WeepingAngel.class, p.getBoundingBox().inflate(14));
                kinds[1] += all.size();
                boolean real = !all.isEmpty();
                for (BlockPos at : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(-2, 2, -2)),
                        helper.absolutePos(new BlockPos(14, 2, 14)))) {
                    kinds[0] += level.getBlockEntity(at) instanceof AngelStatueBlockEntity ? 1 : 0;
                }
                helper.assertTrue(DetectorItem.nearest(level, p, 40) < 40 == real, "the detector is wrong");
                all.forEach(WeepingAngel::discard);
            }
            helper.assertTrue(kinds[0] > 0 && kinds[1] > 0, "statues " + kinds[0] + ", angels " + kinds[1]);
            s.done();
        });
    }

    /** A drawing of an angel comes on unseen until one climbs out; watched it waits, and a statue's never moves. */
    @GameTest(template = AREA, batch = "angel_drawing", timeoutTicks = 400)
    public static void theDrawingBecomesAnAngel(GameTestHelper helper) {
        scene(helper, s -> {
            var level = helper.getLevel();
            WeepingAngel a = s.angel(12, 12, 0);
            a.setNoAi(true);
            // drawn by hand first
            ServerPlayer p = s.player(8, 12, 12, 12);
            ItemStack book = new ItemStack(AngelContent.SKETCHBOOK.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, book);
            book.use(level, p, InteractionHand.MAIN_HAND);
            var quick = new AngelTuning.Drawing(16, 80, 40, 0.15F);
            s.run(AngelTuning.get().drawing().drawTicks() + 5, i -> { }, () -> {
                helper.assertTrue(p.getInventory().hasAnyMatching(i -> i.is(AngelContent.DRAWING.get())),
                        "drew nothing");
                p.getInventory().clearContent();
                a.discard();
                for (int z : new int[] {4, 8}) {
                    helper.setBlock(2, 3, z, Blocks.STONE);
                }
                var real = frame(helper, new BlockPos(3, 3, 4), SketchbookItem.drawing(level, true, quick));
                var stone = frame(helper, new BlockPos(3, 3, 8), SketchbookItem.drawing(level, false, quick));
                Vec3 at = s.at(9, 6);
                p.teleportTo(at.x, at.y, at.z);
                s.look(p, 3, 6);
                s.run(80, i -> { }, () -> {
                    helper.assertTrue(real.getItem().is(AngelContent.DRAWING.get()), "it came though it was seen");
                    s.look(p, 20, 6);
                    s.run(60, i -> p.setHealth(p.getMaxHealth()), () -> {
                        var out = level.getEntitiesOfClass(WeepingAngel.class, p.getBoundingBox().inflate(16));
                        s.angels.addAll(out);
                        boolean gone = real.getItem().isEmpty();
                        boolean kept = stone.getItem().is(AngelContent.DRAWING.get());
                        real.discard();
                        stone.discard();
                        helper.assertTrue(gone, "nothing came of the drawing");
                        helper.assertTrue(kept, "a drawing of a statue came alive");
                        helper.assertTrue(out.size() == 1, "angels out: " + out.size());
                        s.done();
                    });
                });
            });
        });
    }

    /** The maze, built high in the air: one can walk from the grass down the stair to every cell and the chamber. */
    @GameTest(template = AREA, batch = "angel_maze", timeoutTicks = 400)
    public static void theMazeOfTheDeadIsOneMaze(GameTestHelper helper) {
        var level = helper.getLevel();
        var shape = new AngelMaze.Shape(7, net.minecraft.util.valueproviders.ConstantInt.of(8), 0.12F, 0.2F, 0.1F,
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                        TardisRB.id("chests/angel_maze")));
        BlockPos corner = helper.absolutePos(BlockPos.ZERO).above(60);
        int side = AngelMazePiece.side(7);
        TestArea.load(helper, BlockPos.ZERO, new BlockPos(side, 0, side));
        int door = corner.getY() + 14;
        var piece = new AngelMazePiece(corner, door, 42, shape);
        helper.onEachTick(() -> {
            if (!TestArea.ticking(helper, BlockPos.ZERO, new BlockPos(side, 0, side)) || piece.getGenDepth() < 0) {
                return;
            }
            piece.setGenDepth(-1); // once
            var all = piece.getBoundingBox();
            // a chunk at a time, as the world does it
            net.minecraft.world.level.ChunkPos.rangeClosed(new net.minecraft.world.level.ChunkPos(corner),
                    new net.minecraft.world.level.ChunkPos(corner.offset(side, 0, side))).forEach(c -> piece.postProcess(
                            level, level.structureManager(), level.getChunkSource().getGenerator(), level.random,
                            new net.minecraft.world.level.levelgen.structure.BoundingBox(c.getMinBlockX(), all.minY(),
                                    c.getMinBlockZ(), c.getMaxBlockX(), all.maxY() + 2, c.getMaxBlockZ()), c, corner));
            var angels = level.getEntitiesOfClass(WeepingAngel.class, net.minecraft.world.phys.AABB.of(all));
            java.util.Set<BlockPos> been = new java.util.HashSet<>();
            java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>();
            BlockPos top = corner.offset(3 * 4 + 2, 14, 2 + 1);
            next.add(top);
            been.add(top);
            while (!next.isEmpty()) {
                BlockPos at = next.poll();
                for (var d : net.minecraft.core.Direction.values()) {
                    BlockPos to = at.relative(d);
                    if (all.isInside(to) && to.getY() < door + 1 && !level.getBlockState(to).isCollisionShapeFullBlock(
                            level, to) && been.add(to)) {
                        next.add(to);
                    }
                }
            }
            int cut = 0;
            for (int x = 0; x < 7; x++) {
                for (int z = 0; z < 7; z++) {
                    cut += been.contains(corner.offset(x * 4 + 1, 2, z * 4 + 2)) ? 0 : 1;
                }
            }
            boolean chest = level.getBlockState(corner.offset(3 * 4 + 3, 2, 3 * 4 + 2)).is(Blocks.CHEST);
            int count = angels.size();
            angels.forEach(WeepingAngel::discard);
            BlockPos.betweenClosed(corner, new BlockPos(all.maxX(), all.maxY(), all.maxZ())).forEach(at ->
                    level.setBlock(at, Blocks.AIR.defaultBlockState(), 2));
            helper.assertTrue(cut == 0, "cells cut off: " + cut);
            helper.assertTrue(chest, "no chest in the chamber");
            helper.assertTrue(count >= 8, "angels: " + count);
            helper.succeed();
        });
    }

    /** Raised like a golem it is blocks; fed enough time energy, and unseen, it is an angel. */
    @GameTest(template = AREA, batch = "angel_statue", timeoutTicks = 400)
    public static void theFormationMakesAStatueThatTimeWakes(GameTestHelper helper) {
        scene(helper, s -> {
            var level = helper.getLevel();
            ServerPlayer p = s.player(6, 2, 6, 6);
            BlockPos foot = new BlockPos(6, 2, 6);
            helper.setBlock(foot, Blocks.STONE_BRICKS);
            helper.setBlock(foot.above(), Blocks.SMOOTH_STONE);
            helper.setBlock(foot.above().east(), Blocks.ANDESITE);
            var face = AngelContent.FACE_BLOCK.get().defaultBlockState().setValue(AngelFaceBlock.FACING,
                    net.minecraft.core.Direction.NORTH);
            helper.setBlock(foot.above(2), face);
            helper.assertBlockPresent(AngelContent.FACE_BLOCK.get(), foot.above(2)); // a wing short
            helper.setBlock(foot.above(2), Blocks.AIR);
            helper.setBlock(foot.above().west(), Blocks.CHISELED_STONE_BRICKS);
            helper.setBlock(foot.above(2), face);
            helper.assertBlockPresent(AngelContent.STATUE_BLOCK.get(), foot);
            helper.assertBlockPresent(AngelContent.STATUE_BLOCK.get(), foot.above());
            for (BlockPos gone : List.of(foot.above(2), foot.above().east(), foot.above().west())) {
                helper.assertBlockPresent(Blocks.AIR, gone);
            }
            BlockPos at = helper.absolutePos(foot);
            var statue = (AngelStatueBlockEntity) level.getBlockEntity(at);
            // by hand: dust, then a cell, into its upper half
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AngelContent.DUST.get(), 2));
            var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at.above()),
                    net.minecraft.core.Direction.NORTH, at.above(), false);
            p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(p.getMainHandItem().getCount() == 1 && statue.energy()
                    == AngelTuning.get().statue().dust(), "the dust did nothing: " + statue.energy());
            ItemStack cell = new ItemStack(Items.AMETHYST_SHARD);
            cell.set(ApiComponents.TIME_CHARGE.get(), new TimeCharge(2, 100_000, 100_000));
            p.setItemInHand(InteractionHand.MAIN_HAND, cell);
            for (int i = 0; i < 20; i++) {
                p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            }
            helper.assertTrue(statue.wants() == 0, "still wants " + statue.wants());
            long left = TimeCharge.of(p.getMainHandItem()).energy();
            helper.assertTrue(left < 100_000 && left > 90_000, "took too much or nothing: " + left);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            var near = new net.minecraft.world.phys.AABB(at).inflate(12);
            s.run(50, i -> { }, () -> {
                helper.assertBlockPresent(AngelContent.STATUE_BLOCK.get(), foot); // it is being looked at
                s.look(p, 6, -20);
                boolean[] woke = {false};
                s.run(50, i -> {
                    p.setHealth(p.getMaxHealth());
                    var angels = level.getEntitiesOfClass(WeepingAngel.class, near);
                    if (!angels.isEmpty() && !woke[0]) {
                        woke[0] = true;
                        s.angels.addAll(angels);
                        helper.assertBlockPresent(Blocks.AIR, foot);
                        helper.assertBlockPresent(Blocks.AIR, foot.above());
                    }
                }, () -> {
                    helper.assertTrue(woke[0], "full and unseen, it only stood there");
                    s.done();
                });
            });
        });
    }

    private static net.minecraft.world.entity.decoration.ItemFrame frame(GameTestHelper helper, BlockPos at,
            ItemStack drawing) {
        var frame = new net.minecraft.world.entity.decoration.ItemFrame(helper.getLevel(), helper.absolutePos(at),
                net.minecraft.core.Direction.EAST);
        frame.setItem(drawing);
        helper.getLevel().addFreshEntity(frame);
        return frame;
    }
}
