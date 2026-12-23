package com.porcupinestudios.tardisrb.creature.kantrofarri;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.Dream;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.DreamEvents;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.Dreams;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.Tells;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Dream crabs, done-when (docs/plans/kantrofarri.md). Each test is its own batch: players caught near each other would
 * share a dream.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KantrofarriTests {
    private static final String PLATFORM = "platform";

    private KantrofarriTests() {}

    private static ServerPlayer player(GameTestHelper helper, BlockPos at) {
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "dreamer"), false);
        ServerPlayer p = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(),
                cookie.clientInformation()) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Vec3 v = helper.absolutePos(at).getBottomCenter();
        p.teleportTo(helper.getLevel(), v.x, v.y, v.z, 0, 0);
        return p;
    }

    private static void leave(ServerPlayer p) {
        Dreams.get(p.server).rescue(p);
        p.server.getPlayerList().remove(p);
    }

    private static boolean inDream(ServerPlayer p) {
        return p.level().dimension().equals(Dreams.DIMENSION) && !Dreams.get(p.server).between(p);
    }

    /** The settings, tells and dimension load, and a place maps into a dream and back, mirrored or not. */
    @GameTest(template = PLATFORM, batch = "kantrofarri_data")
    public static void dreamDataLoads(GameTestHelper helper) {
        helper.assertTrue(helper.getLevel().getServer().getLevel(Dreams.DIMENSION) != null, "no dream dimension");
        for (Tells.Type t : Tells.Type.values()) {
            helper.assertTrue(Tells.all().values().stream().anyMatch(x -> x.type() == t), "no tell of type " + t);
        }
        double always = Tells.all().values().stream().filter(t -> t.chance() >= 1 && t.minLayer() == 0)
                .mapToDouble(Tells.Tell::lucidity).sum();
        helper.assertTrue(always >= 1, "a dream can come up with too little wrong to wake from: " + always);
        for (List<net.minecraft.resources.ResourceLocation> tells : List.of(
                List.<net.minecraft.resources.ResourceLocation>of(), List.of(TardisRB.id("mirror")))) {
            Dream d = new Dream(0, Level.OVERWORLD, new BlockPos(10, 64, -7), new Vec3i(1024, 16, 0), 0, 0, tells, -1,
                    48, 24);
            BlockPos p = new BlockPos(17, 70, -20);
            helper.assertTrue(d.out(d.in(p)).equals(p), "there and back: " + d.out(d.in(p)));
            helper.assertTrue(BlockPos.containing(d.in(p.getCenter())).equals(d.in(p)), "blocks and places disagree");
            helper.assertTrue(d.mirrored() == !tells.isEmpty(), "mirrored: " + d.mirrored());
        }
        helper.succeed();
    }

    /** A crab takes no notice of a player who isn't thinking of crabs, and comes for one who is. */
    @GameTest(template = PLATFORM, batch = "kantrofarri_thought", timeoutTicks = 400)
    public static void aThoughtBringsIt(GameTestHelper helper) {
        ServerPlayer p = player(helper, new BlockPos(1, 2, 1));
        p.setYRot(180);
        DreamCrab crab = helper.spawn(Kantrofarri.CRAB.get(), new BlockPos(3, 2, 3));
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(crab.state() == DreamCrab.State.DORMANT, "it woke though nobody thought of it");
            Thoughts.heard(p, "Is that a CRAB?");
            helper.assertTrue(Thoughts.of(p) > 0.2, "saying its name put nothing in mind");
            Thoughts.add(p, 1);
            helper.succeedWhen(() -> {
                Thoughts.add(p, 0.1);
                helper.assertTrue(crab.getVehicle() == p || Dreams.get(p.server).asleep(p), "not on them yet: "
                        + crab.state() + " at " + crab.position() + ", player " + p.position());
                leave(p);
                crab.discard();
            });
        });
    }

    /**
     * The whole way: caught, the body stays and the player is in a copy of the place; noticing tells makes them sure;
     * eyes shut, they wake through every layer to exactly what they had, whatever they picked up in the dream.
     */
    @GameTest(template = PLATFORM, batch = "kantrofarri_wake", timeoutTicks = 1200)
    public static void intoTheDreamAndOut(GameTestHelper helper) {
        BlockPos mark = new BlockPos(2, 2, 3);
        helper.setBlock(mark, Blocks.GOLD_BLOCK);
        ServerPlayer p = player(helper, new BlockPos(1, 2, 1));
        p.getInventory().add(new ItemStack(Items.IRON_INGOT, 5));
        p.giveExperienceLevels(3);
        Vec3 lay = p.position();
        Dreams dreams = Dreams.get(p.server);
        helper.assertTrue(dreams.fallAsleep(p, true, null), "couldn't fall asleep");
        int[] seen = {-1, 0};
        helper.onEachTick(() -> {
            if (!inDream(p)) {
                return;
            }
            Dream d = dreams.dreamOf(p.getUUID()).orElseThrow();
            if (d.id() != seen[0]) {
                seen[0] = d.id();
                seen[1]++;
                ServerLevel there = p.serverLevel();
                helper.assertTrue(there.getBlockState(d.in(helper.absolutePos(mark))).is(Blocks.GOLD_BLOCK),
                        "the gold block isn't in the dream");
                helper.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 0, "diamonds came along from a dream");
                helper.assertTrue(p.getInventory().countItem(Items.IRON_INGOT) == 5, "their iron isn't in the dream");
                p.getInventory().add(new ItemStack(Items.DIAMOND, 9));
                p.getEnderChestInventory().setItem(0, new ItemStack(Items.DIAMOND, 9));
                p.giveExperienceLevels(20);
                p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.IRON_INGOT), 5, p.inventoryMenu
                        .getCraftSlots());
                dreams.notice(p, Tells.Type.LONG_STORY);
                helper.assertFalse(dreams.notice(p, Tells.Type.LONG_STORY), "one tell counted twice");
                dreams.notice(p, Tells.Type.EDGE);
                DreamEvents.page(p, 1);
                DreamEvents.page(p, 1);
            }
            p.setShiftKeyDown(true);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(seen[1] >= KantrofarriTuning.get().dream().minLayers(), "dreams so far: " + seen[1]);
            helper.assertFalse(dreams.asleep(p), "still asleep: " + dreams.describe(p).getString());
            helper.assertTrue(p.level() == helper.getLevel(), "awake somewhere else");
            helper.assertTrue(p.position().distanceTo(lay) < 0.1, "woke at " + p.position() + " not " + lay);
            helper.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 0
                    && p.getEnderChestInventory().getItem(0).isEmpty(), "diamonds came out of the dream");
            helper.assertTrue(p.getInventory().countItem(Items.IRON_INGOT) == 5, "real iron was lost");
            helper.assertTrue(p.experienceLevel == 3, "experience came out: " + p.experienceLevel);
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(Sleeper.class, p.getBoundingBox().inflate(4))
                    .isEmpty(), "the body is still there");
            p.server.getPlayerList().remove(p);
        });
    }

    /** Dying in the dream isn't dying: it is another dream, further down, and less of them left. */
    @GameTest(template = PLATFORM, batch = "kantrofarri_death", timeoutTicks = 800)
    public static void dyingInADreamGoesDeeper(GameTestHelper helper) {
        ServerPlayer p = player(helper, new BlockPos(1, 2, 1));
        Dreams dreams = Dreams.get(p.server);
        dreams.fallAsleep(p, true, null);
        int[] first = {-1};
        helper.succeedWhen(() -> {
            helper.assertTrue(inDream(p), "not dreaming yet");
            int now = dreams.dreamOf(p.getUUID()).orElseThrow().id();
            if (first[0] < 0) {
                first[0] = now;
                p.hasChangedDimension(); // what the client would answer
                p.hurt(p.damageSources().fellOutOfWorld(), 1000);
                helper.assertTrue(p.isAlive(), "they died");
            }
            helper.assertTrue(now != first[0], "still in the first dream");
            leave(p);
        });
    }

    /** Whatever an old dream left behind (on disk, perhaps) isn't in the next one made there. */
    @GameTest(template = PLATFORM, batch = "kantrofarri_leftovers", timeoutTicks = 800)
    public static void anOldDreamLeavesNothing(GameTestHelper helper) {
        ServerPlayer p = player(helper, new BlockPos(1, 2, 1));
        Dreams dreams = Dreams.get(p.server);
        dreams.fallAsleep(p, true, null);
        Sleeper[] twin = {null};
        helper.succeedWhen(() -> {
            helper.assertTrue(inDream(p), "not dreaming yet");
            if (twin[0] == null) {
                twin[0] = Sleeper.twin(p, p.position().add(1, 0, 0));
                helper.assertTrue(twin[0].isAlive() && twin[0].level() == p.level(), "the double didn't come");
                net.minecraft.nbt.CompoundTag kept = new net.minecraft.nbt.CompoundTag();
                helper.assertTrue(twin[0].save(kept), "the double can't be saved");
                kept.remove("UUID");
                dreams.rescue(p);
                dreams.fallAsleep(p, true, null);
                twin[0] = (Sleeper) EntityType.create(kept, p.server.getLevel(Dreams.DIMENSION)).orElseThrow();
            }
            helper.assertTrue(inDream(p), "not dreaming again yet");
            helper.assertTrue(dreams.dreamOf(p.getUUID()).orElseThrow().id()
                    != twin[0].getPersistentData().getInt("tardis_rb:dream"), "the same dream again");
            // its dream may still be on its way out: then it does no harm there
            boolean came = p.level().addFreshEntity(twin[0]);
            helper.assertFalse(came, "the old double is in the new dream");
            leave(p);
        });
    }

    /** Crabs come to beds only in the worlds they live in, and the one they catch wakes with no sign of it. */
    @GameTest(template = PLATFORM, batch = "kantrofarri_night", timeoutTicks = 800)
    public static void caughtInBedLooksLikeMorning(GameTestHelper helper) {
        ServerPlayer p = player(helper, new BlockPos(1, 2, 1));
        KantrofarriTuning t = KantrofarriTuning.get();
        helper.assertTrue(NightCrabs.chance(p) == 0, "crabs come to beds in the Overworld");
        for (String no : List.of("minecraft:overworld", "stormlight_archive:roshar", "lotr_port:middle_earth")) {
            helper.assertFalse(t.livesIn(world(no)), "crabs live in " + no);
        }
        helper.assertTrue(t.livesIn(world("tardis_rb:interior")) && t.livesIn(world("cybermanmod:anywhere")),
                "no crabs where they belong");
        ServerLevel inside = p.server.getLevel(world("tardis_rb:interior"));
        BlockPos bed = new BlockPos(8, 100, 8);
        inside.setBlockAndUpdate(bed.south(), Blocks.RED_BED.defaultBlockState());
        inside.setBlockAndUpdate(bed, Blocks.RED_BED.defaultBlockState().setValue(
                net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        p.teleportTo(inside, 9.5, 100, 8.5, 0, 0);
        helper.assertTrue(NightCrabs.chance(p) == t.night().chance(), "chance in a TARDIS: " + NightCrabs.chance(p));
        helper.assertTrue(p.startSleepInBed(bed).right().isPresent() && p.isSleeping(), "can't sleep in a TARDIS");
        helper.assertTrue(inside.dimension().equals(p.getRespawnDimension()), "the bed isn't theirs");
        p.stopSleepInBed(true, true);
        p.teleportTo(helper.getLevel(), helper.absoluteVec(new Vec3(1.5, 2, 1.5)).x, helper.absolutePos(BlockPos.ZERO)
                .getY() + 2, helper.absoluteVec(new Vec3(1.5, 2, 1.5)).z, 0, 0);
        inside.removeBlock(bed, false);
        inside.removeBlock(bed.south(), false);
        helper.assertTrue(Dreams.get(p.server).caughtInBed(p), "couldn't be caught");
        helper.succeedWhen(() -> {
            helper.assertTrue(inDream(p), "not dreaming yet");
            helper.assertTrue(p.getInventory().isEmpty() && p.level().getEntitiesOfClass(
                    net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(4)).isEmpty(),
                    "the crab left something behind");
            leave(p);
        });
    }

    private static net.minecraft.resources.ResourceKey<Level> world(String id) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.parse(id));
    }

    /** Staying asleep doesn't kill: what it costs is everything done meanwhile, chests and machines included. */
    @GameTest(template = PLATFORM, batch = "kantrofarri_wasted", timeoutTicks = 800)
    public static void aDreamWastesTime(GameTestHelper helper) {
        BlockPos chest = new BlockPos(2, 2, 2);
        BlockPos console = new BlockPos(0, 2, 2);
        helper.setBlock(chest, Blocks.CHEST);
        helper.setBlock(console, com.porcupinestudios.tardisrb.block.TardisBlocks.CONSOLE.get());
        net.minecraft.world.level.block.entity.ChestBlockEntity real = helper.getBlockEntity(chest);
        real.setItem(3, new ItemStack(Items.EMERALD, 7));
        ServerPlayer p = player(helper, new BlockPos(1, 2, 1));
        Dreams dreams = Dreams.get(p.server);
        dreams.fallAsleep(p, true, null);
        helper.succeedWhen(() -> {
            helper.assertTrue(inDream(p), "not dreaming yet");
            Dream d = dreams.dreamOf(p.getUUID()).orElseThrow();
            ServerLevel there = p.serverLevel();
            helper.assertTrue(there.getBlockState(d.in(helper.absolutePos(console)))
                    .is(com.porcupinestudios.tardisrb.block.TardisBlocks.CONSOLE.get()), "the console is haze");
            var dreamt = (net.minecraft.world.level.block.entity.ChestBlockEntity) there.getBlockEntity(d.in(
                    helper.absolutePos(chest)));
            helper.assertTrue(dreamt.getItem(3).getCount() == 7, "the dreamt chest gives it away: " + dreamt.getItem(3));
            p.getInventory().add(dreamt.removeItemNoUpdate(3));
            for (int i = 0; i < 1000; i++) {
                dreams.touched(p);
            }
            helper.assertTrue(p.isAlive() && dreams.asleep(p), "sleeping on killed them");
            dreams.rescue(p);
            helper.assertTrue(real.getItem(3).getCount() == 7 && p.getInventory().countItem(Items.EMERALD) == 0,
                    "emeralds came out of the dream");
            p.server.getPlayerList().remove(p);
        });
    }

    /** What happens to a sleeping body happens to its player: killed, they die; the crab cut off, they wake hurt. */
    @GameTest(template = PLATFORM, batch = "kantrofarri_body", timeoutTicks = 800)
    public static void theBodyIsTheirs(GameTestHelper helper) {
        ServerPlayer p = player(helper, new BlockPos(1, 2, 1));
        Dreams dreams = Dreams.get(p.server);
        dreams.fallAsleep(p, true, null);
        boolean[] cut = {false};
        helper.succeedWhen(() -> {
            if (!cut[0]) {
                helper.assertTrue(inDream(p), "not dreaming yet");
                Sleeper body = helper.getLevel().getEntitiesOfClass(Sleeper.class, new net.minecraft.world.phys.AABB(
                        helper.absolutePos(new BlockPos(1, 2, 1))).inflate(3)).stream()
                        .filter(s -> s.role() == Sleeper.Role.BODY).findFirst().orElseThrow();
                helper.assertTrue(body.owner().orElseThrow().equals(p.getUUID()), "somebody else's body");
                cut[0] = true;
                body.hurt(helper.getLevel().damageSources().generic(), 6);
                body.free();
                helper.assertFalse(dreams.asleep(p), "the crab is dead and they sleep on");
                helper.assertTrue(p.level() == helper.getLevel() && Math.abs(p.getHealth() - 14) < 0.5, "woke with "
                        + p.getHealth());
                dreams.fallAsleep(p, true, null);
            }
            helper.assertTrue(p.isDeadOrDying() || inDream(p), "not dreaming again yet");
            if (!p.isDeadOrDying()) {
                helper.getLevel().getEntitiesOfClass(Sleeper.class, new net.minecraft.world.phys.AABB(
                        helper.absolutePos(new BlockPos(1, 2, 1))).inflate(3)).forEach(s -> s.hurt(
                                helper.getLevel().damageSources().generic(), 1000));
            }
            helper.assertTrue(p.isDeadOrDying() && p.level() == helper.getLevel(), "outlived their body");
            p.server.getPlayerList().remove(p);
        });
    }

    /** A caught villager is kept whole under the crab, and is itself again when the crab is killed. */
    @GameTest(template = PLATFORM, batch = "kantrofarri_host", timeoutTicks = 400)
    public static void aFreedHostIsItself(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(2, 2, 2));
        UUID was = v.getUUID();
        DreamCrab crab = helper.spawn(Kantrofarri.CRAB.get(), new BlockPos(2, 2, 3));
        helper.assertTrue(crab.grab(v), "it wouldn't take a villager");
        helper.succeedWhen(() -> {
            List<Sleeper> asleep = helper.getLevel().getEntitiesOfClass(Sleeper.class,
                    new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(2, 2, 2))).inflate(4));
            helper.assertTrue(asleep.size() == 1, "sleepers: " + asleep.size());
            helper.assertTrue(v.isRemoved() && crab.isRemoved(), "the villager or crab is still about");
            asleep.getFirst().free();
            helper.assertTrue(helper.getLevel().getEntity(was) instanceof Villager back && back.isAlive(),
                    "the villager didn't come back");
            helper.getLevel().getEntity(was).discard();
        });
    }

    /** A friend can go in after a sleeper, and is out as soon as nobody is left to follow. */
    @GameTest(template = PLATFORM, batch = "kantrofarri_friend", timeoutTicks = 800)
    public static void aFriendCanFollow(GameTestHelper helper) {
        ServerPlayer p = player(helper, new BlockPos(1, 2, 1));
        ServerPlayer q = player(helper, new BlockPos(3, 2, 3));
        Dreams dreams = Dreams.get(p.server);
        dreams.fallAsleep(p, true, null);
        int[] step = {0};
        helper.succeedWhen(() -> {
            helper.assertTrue(step[0] > 0 || inDream(p), "not dreaming yet");
            if (step[0] == 0) {
                step[0] = 1;
                helper.assertTrue(dreams.goInAfter(q, p.getUUID()), "couldn't follow");
            }
            if (step[0] == 1) {
                helper.assertTrue(inDream(q) && dreams.dreamOf(q.getUUID()).orElseThrow().id()
                        == dreams.dreamOf(p.getUUID()).orElseThrow().id(), "not in the same dream");
                step[0] = 2;
                dreams.rescue(p);
            }
            helper.assertFalse(dreams.asleep(q), "still in a dream nobody is having");
            helper.assertTrue(q.level() == helper.getLevel(), "awake somewhere else");
            p.server.getPlayerList().remove(p);
            q.server.getPlayerList().remove(q);
        });
    }
}
