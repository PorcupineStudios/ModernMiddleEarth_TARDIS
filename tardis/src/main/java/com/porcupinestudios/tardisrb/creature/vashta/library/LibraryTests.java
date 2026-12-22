package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.vashta.HiveMemory;
import com.porcupinestudios.tardisrb.creature.vashta.Hives;
import com.porcupinestudios.tardisrb.creature.vashta.SwarmSuit;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaSwarm;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryMemory.Phase;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Cell;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Room;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Great Library (docs/plans/great-library.md), built whole far from the other tests: every room can be walked to and
 * the vault can't, the lights come and go, the index opens the vault, the core saves, and both endings hold.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LibraryTests {
    private static final String ROOM = "dark_room";
    private static final String BATCH = "great_library";

    private LibraryTests() {}

    /** Each test has a library of its own, a long way off. */
    private static Library library(GameTestHelper helper, int n) {
        return LibraryCommand.build(helper.getLevel(), new BlockPos(20_008 + n * 256, 150, 20_008), 77 + n);
    }

    private static ServerPlayer reader(GameTestHelper helper, Library lib, Cell c, String name) {
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(
                ("library-" + name).getBytes()), name));
        p.getInventory().clearContent();
        put(p, lib.at(c, 2, 1, 2));
        return p;
    }

    private static void put(ServerPlayer p, BlockPos at) {
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
    }

    private static boolean clear(ServerLevel level, BlockPos at) {
        var shape = level.getBlockState(at).getCollisionShape(level, at);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.1;
    }

    /** Everywhere someone can walk from {@code from}: up a step, down three, two blocks tall, no jumping rails. */
    private static Set<BlockPos> walk(ServerLevel level, Library lib, BlockPos from) {
        AABB all = AABB.of(lib.rooms()).inflate(6, 0, 6).setMaxY(lib.surface() + 4);
        Set<BlockPos> seen = new HashSet<>(Set.of(from));
        ArrayDeque<BlockPos> next = new ArrayDeque<>(seen);
        while (!next.isEmpty()) {
            BlockPos at = next.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos to = at.relative(d);
                if (!clear(level, to)) {
                    var step = level.getBlockState(to).getCollisionShape(level, to);
                    if (step.max(Direction.Axis.Y) > 1 || !clear(level, at.above(2))) {
                        continue;
                    }
                    to = to.above();
                }
                for (int fall = 0; fall < 3 && clear(level, to.below()); fall++) {
                    to = to.below();
                }
                if (clear(level, to) && clear(level, to.above()) && !clear(level, to.below())
                        && all.contains(Vec3.atCenterOf(to)) && seen.add(to)) {
                    next.add(to);
                }
            }
        }
        return seen;
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 2400)
    public static void everyRoomCanBeWalkedTo(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int n = 0; n < 2; n++) {
            Library lib = library(helper, n);
            LibraryPlan plan = lib.plan();
            // from the ground outside the south door
            BlockPos out = new BlockPos(lib.at(plan.middle(0), 8, 0, 17).getX(), lib.surface(),
                    lib.at(plan.middle(0), 8, 0, 17).getZ());
            Set<BlockPos> walked = walk(level, lib, out);
            for (int f = 0; f < plan.floors(); f++) {
                for (int x = 0; x < plan.size(); x++) {
                    for (int z = 0; z < plan.size(); z++) {
                        Cell c = new Cell(f, x, z);
                        boolean there = walked.contains(lib.at(c, 2, 1, 2)) || walked.contains(lib.at(c, 1, 1, 7));
                        helper.assertTrue(there != c.equals(plan.vault()), plan.room(c) + " " + c.number()
                                + (there ? " is open" : " can't be walked to"));
                    }
                }
                Cell c = plan.volumes().get(f).cell();
                BlockPos shelf = lib.shelf(plan.volumes().get(f));
                helper.assertTrue(level.getBlockState(shelf).is(LibraryContent.SHELF.get()), "no shelf " + c.number());
                helper.assertTrue(BlockPos.betweenClosedStream(shelf.offset(-2, -1, -2), shelf.offset(2, 0, 2))
                        .anyMatch(walked::contains), "shelf out of reach");
                Cell camp = plan.find(f, Room.CAMP).orElseThrow();
                helper.assertTrue(level.getBlockEntity(lib.at(camp, 10, 1, 9)) instanceof Container b
                        && b.getItem(13).is(Items.WRITTEN_BOOK), "no log in the camp");
            }
            // the vault has no gap in it
            BlockPos a = lib.at(plan.vault(), 0, 0, 0);
            BlockPos.betweenClosedStream(a, a.offset(15, 7, 15)).filter(b -> b.getX() == a.getX()
                    || b.getX() == a.getX() + 15 || b.getZ() == a.getZ() || b.getZ() == a.getZ() + 15
                    || b.getY() == a.getY() || b.getY() == a.getY() + 7).forEach(b -> helper.assertTrue(
                    level.getBlockState(b).getDestroySpeed(level, b) < 0, "a gap in the vault at " + b.subtract(a)));
        }
        helper.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 2400)
    public static void theLightsComeOnAndFail(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Library lib = library(helper, 2);
        LibraryPlan plan = lib.plan();
        LibraryMemory memory = LibraryMemory.get(level.getServer());
        memory.forget(lib);
        Cell desk = plan.find(1, Room.LIGHTS).orElseThrow(), nest = plan.find(1, Room.NEST).orElseThrow();
        ServerPlayer p = reader(helper, lib, desk, "evangelista");
        helper.assertTrue(Libraries.at(level, p.blockPosition()).filter(lib::equals).isPresent(), "not found by place");
        helper.assertTrue(Libraries.at(level, helper.absolutePos(BlockPos.ZERO)).isEmpty(), "a library everywhere");
        var hive = Hives.place(level, p.blockPosition()).orElseThrow();
        helper.assertTrue(hive.id() == lib.id() && hive.strength() > 0.5, "its hive: " + hive);
        Libraries.switchOn(p, lib, 1);
        long now = Libraries.now(level);
        LibraryTuning.Lights t = LibraryTuning.get().lights();
        helper.assertTrue(LibraryLights.lit(lib, memory.of(lib), desk, now), "the desk's room is not lit");
        helper.assertFalse(LibraryLights.lit(lib, memory.of(lib), nest, now), "light is not that fast");
        helper.assertTrue(LibraryLights.lit(lib, memory.of(lib), nest, now + t.hold() / 4), "the nest never lit");
        helper.assertFalse(LibraryLights.lit(lib, memory.of(lib), nest, now + t.hold() / 2 + 1), "the nest stays lit");
        helper.assertFalse(LibraryLights.lit(lib, memory.of(lib), plan.middle(0), now + 100), "another floor lit");
        Libraries.visited(p, lib);
        helper.assertTrue(lib.lamps(desk).stream().allMatch(b -> level.getBlockState(b)
                .getValue(BlockStateProperties.LIT)), "the lamps did not follow");
        memory.change(lib).lights.put(1, now - t.hold());
        Libraries.visited(p, lib);
        helper.assertTrue(lib.lamps(desk).stream().noneMatch(b -> level.getBlockState(b)
                .getValue(BlockStateProperties.LIT)), "the lamps stayed on");
        helper.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 2400)
    public static void theIndexOpensTheVaultAndTheCoreSaves(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Library lib = library(helper, 3);
        LibraryPlan plan = lib.plan();
        LibraryMemory memory = LibraryMemory.get(level.getServer());
        memory.forget(lib);
        ServerPlayer p = reader(helper, lib, plan.middle(0), "anita");
        for (var v : plan.volumes()) {
            helper.assertTrue(lib.shelfNumber(lib.shelf(v)).orElse("").equals(v.number()), "a shelf mislabelled");
            LibraryContent.shelf(p, lib.shelf(v));
            LibraryContent.shelf(p, lib.shelf(v));
        }
        helper.assertTrue(p.getInventory().countItem(LibraryContent.VOLUME.get()) == plan.volumes().size(),
                "volumes: " + p.getInventory().items);
        // dying before the core wakes is dying
        helper.assertTrue(memory.of(lib).phase() == Phase.SEALED, "sealed");
        helper.assertTrue(lib.door().stream().allMatch(b -> level.getBlockState(b).is(LibraryContent.DOOR.get())), "shut");
        LibraryContent.desk(p, lib.at(plan.vault().to(plan.vaultDoor()), 7, 1, 7));
        helper.assertTrue(p.getInventory().countItem(LibraryContent.VOLUME.get()) == 0, "the desk kept none");
        helper.assertTrue(memory.of(lib).phase() == Phase.AWAKE, "the core sleeps on");
        helper.assertTrue(lib.door().stream().allMatch(b -> level.getBlockState(b).isAir()), "the vault is shut");
        int saves = memory.of(lib).saves();
        put(p, lib.at(new Cell(1, 0, 0), 2, 1, 2));
        p.setHealth(1);
        var death = new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(p, level.damageSources().starve());
        Libraries.died(death);
        helper.assertTrue(death.isCanceled() && memory.of(lib).saves() == saves - 1, "not saved");
        helper.assertTrue(p.getHealth() > 1, "saved, but dead");
        memory.change(lib).saves = 0;
        var again = new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(p, level.damageSources().starve());
        Libraries.died(again);
        helper.assertFalse(again.isCanceled(), "saved with no room left");
        // a book a day
        var titles = LibraryTalk.titles(level, lib);
        helper.assertTrue(titles.size() == LibraryTuning.get().request().titles()
                && titles.equals(LibraryTalk.titles(level, lib)), "titles: " + titles);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        put(p, lib.beforeCore());
        p.getInventory().add(new ItemStack(Items.BOOK, 1 + LibraryTuning.get().core().books()));
        p.setExperienceLevels(titles.getFirst().cost());
        LibraryTalk.choose(p, lib.core(), "title/" + titles.getFirst().id());
        helper.assertTrue(p.getInventory().countItem(Items.ENCHANTED_BOOK) == 1 && p.experienceLevel == 0,
                "no book lent; levels " + p.experienceLevel);
        LibraryTalk.choose(p, lib.core(), "books");
        helper.assertTrue(memory.of(lib).saves() == 1 && p.getInventory().countItem(Items.BOOK) == 0, "no room made");
        helper.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 2400)
    public static void bothEndingsHold(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Library lib = library(helper, 4);
        LibraryMemory memory = LibraryMemory.get(level.getServer());
        HiveMemory hives = HiveMemory.get(level.getServer());
        memory.forget(lib);
        ServerPlayer p = reader(helper, lib, lib.plan().vault(), "lux");
        Libraries.light(p, lib);
        helper.assertTrue(memory.of(lib).phase() == Phase.SEALED, "lit before the core woke");
        lib.plan().volumes().forEach(v -> Libraries.bringBack(p, lib, v.index()));
        put(p, lib.beforeCore());
        LibraryTalk.choose(p, lib.core(), "light");
        helper.assertTrue(memory.of(lib).phase() == Phase.AWAKE, "asking is not doing");
        LibraryTalk.choose(p, lib.core(), "light!");
        helper.assertTrue(memory.of(lib).phase() == Phase.PURGING && hives.anger(lib.id()) > 99, "no purge");
        // left alone too long, it fails
        memory.change(lib).seen -= LibraryTuning.get().purge().grace() + 1;
        Libraries.visited(p, lib);
        helper.assertTrue(memory.of(lib).phase() == Phase.AWAKE, "it went on without anyone");
        LibraryTalk.choose(p, lib.core(), "light!");
        VashtaSwarm swarm = VashtaSwarm.release(level, Vec3.atBottomCenterOf(lib.at(new Cell(0, 0, 0), 2, 1, 2)), 9,
                lib.id());
        memory.change(lib).since -= LibraryTuning.get().purge().ticks();
        Libraries.visited(p, lib);
        helper.assertTrue(memory.of(lib).phase() == Phase.LIT, "never finished");
        helper.assertFalse(swarm.isAlive(), "a swarm outlived it");
        helper.assertTrue(Hives.place(level, lib.at(new Cell(2, 0, 0), 2, 1, 2)).orElseThrow().strength() == 0,
                "still a hive");
        memory.forget(lib);
        lib.plan().volumes().forEach(v -> Libraries.bringBack(p, lib, v.index()));
        LibraryTalk.choose(p, lib.core(), "leave!");
        helper.assertTrue(memory.of(lib).phase() == Phase.THEIRS, "not left to them");
        LibraryTalk.choose(p, lib.core(), "leave!");
        helper.assertTrue(hives.spares(lib.id(), p), "no pact");
        Libraries.switchOn(p, lib, 0);
        helper.assertFalse(LibraryLights.lit(lib, memory.of(lib), lib.plan().find(0, Room.LIGHTS).orElseThrow(),
                Libraries.now(level) + 1), "their dark was lit");
        helper.succeed();
    }

    /** The data: the structure is in the world's registry with places to be, and its tables hold something. */
    @GameTest(template = ROOM, batch = BATCH)
    public static void theDataLoads(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var structure = access.registryOrThrow(Registries.STRUCTURE).get(TardisRB.id("great_library"));
        helper.assertTrue(structure instanceof LibraryStructure && structure.biomes().size() > 0, "no structure");
        helper.assertTrue(access.registryOrThrow(Registries.STRUCTURE_SET).containsKey(TardisRB.id("great_library")),
                "no structure set");
        helper.assertTrue(LibraryTuning.get().crew().size() == 3, "no crew: settings.json didn't load");
        for (String t : new String[] {"camp", "archive", "nest", "vault", "lit", "theirs"}) {
            helper.assertTrue(helper.getLevel().getServer().reloadableRegistries().getLootTable(LibraryContent.loot(t))
                    != net.minecraft.world.level.storage.loot.LootTable.EMPTY, "no loot table " + t);
        }
        SwarmSuit suit = SwarmSuit.expedition(helper.getLevel(), helper.absolutePos(new BlockPos(3, 2, 4)),
                LibraryTuning.get().crew().getFirst().name(), java.util.List.of("hello"), 5);
        helper.assertTrue(suit.wearer().equals("Ansa Verrel") && suit.hive() == 5, "whose suit: " + suit.wearer());
        helper.succeed();
    }
}
