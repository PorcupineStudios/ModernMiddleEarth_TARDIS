package com.porcupinestudios.stormlight.radiant;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.weather.Highstorms;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Radiants' done-whens: Ideals earned by deeds, lapses and amends, betrayal and the way back, Blade and Plate.
 * In a batch of their own: one puts a survival player in the level, which another test's chasmfiend would hunt.
 */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RadiantTests {
    private static final ResourceLocation WINDRUNNER = StormlightArchive.id("windrunner");
    private static final ResourceLocation HONORSPREN = StormlightArchive.id("honorspren");

    private RadiantTests() {}

    /** A new player, not in the world's player list. */
    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "radiant_test"));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5)));
        return p;
    }

    private static ServerPlayer sworn(GameTestHelper h, ResourceLocation order, int ideal) {
        ServerPlayer p = player(h);
        Bond.bond(p, order);
        Radiant.data(p).sworn = ideal;
        Bond.refresh(p);
        return p;
    }

    private static void deed(ServerPlayer p, String deed) {
        Deeds.done(p, deed, UUID.randomUUID());
    }

    @GameTest(template = "empty", batch = "radiant")
    public static void theFirstIdealNeedsItsQuest(GameTestHelper h) {
        h.assertTrue(RadiantDefs.orders().size() == 5 && RadiantDefs.factions().size() == 9
                && RadiantDefs.trials().size() == 10, "data missing: " + RadiantDefs.orders().keySet() + " "
                + RadiantDefs.factions().keySet() + " " + RadiantDefs.trials().keySet());
        ServerPlayer p = player(h);
        h.assertFalse(Bond.accept(p), "bonded with no spren there");
        for (int i = 0; i < 2 && Radiant.courting(p) == null; i++) {
            deed(p, "defended_helpless");
        }
        h.assertTrue(HONORSPREN.equals(Radiant.courting(p)), "courted by " + Radiant.courting(p));
        h.assertTrue(Bond.accept(p) && WINDRUNNER.equals(Radiant.order(p)), "the bond didn't form");
        h.assertFalse(Bond.swear(p), "sworn without the quest");
        h.assertTrue(Radiant.capacity(p) == 0, "Stormlight before the First Ideal");
        deed(p, "succoured_dying");
        h.assertTrue(Bond.swear(p) && Radiant.ideal(p) == 1, "not sworn with the quest done");
        h.assertTrue(Radiant.capacity(p) == 60 && Radiant.unlocked(p, "stormlight"), "no Stormlight at the First");
        h.assertTrue(Radiant.surge(p, "gravitation").isEmpty(), "a Surge before the Second Ideal");
        h.succeed();
    }

    /** Every order can be climbed to the Fifth by its own quests, and never without them. */
    @GameTest(template = "empty", batch = "radiant")
    public static void everyOrderClimbsByItsQuests(GameTestHelper h) {
        RadiantDefs.orders().forEach((id, order) -> {
            ServerPlayer p = sworn(h, id, 0);
            for (int i = 1; i <= 5; i++) {
                h.assertFalse(Bond.swear(p), id + " swore Ideal " + i + " without its quest");
                RadiantDefs.Ideal next = Bond.next(p);
                if (next.truth()) {
                    Radiant.data(p).fail("lost", "someone", i);
                    h.assertTrue(Bond.tellTruth(p, 0), id + " couldn't tell a truth");
                } else {
                    for (var d : RadiantConditions.deeds(next.condition())) {
                        for (int k = 0; k < d.count(); k++) {
                            deed(p, d.deed());
                        }
                    }
                    h.assertTrue(Bond.swear(p), id + " couldn't swear Ideal " + i);
                }
                h.assertTrue(Radiant.ideal(p) == i, id + " is at " + Radiant.ideal(p) + ", not " + i);
            }
            for (String surge : order.surges()) {
                h.assertTrue(Radiant.surge(p, surge).isPresent(), id + " never gets " + surge);
            }
            h.assertTrue(Radiant.unlocked(p, "shardblade") && Radiant.unlocked(p, "shardplate")
                    && Radiant.unlocked(p, "fifth_rule"), id + " lacks a shared unlock");
        });
        h.succeed();
    }

    @GameTest(template = "empty", batch = "radiant")
    public static void lapsesDimAndAmendsMend(GameTestHelper h) {
        ServerPlayer p = sworn(h, WINDRUNNER, 4);
        deed(p, "stood_by");
        h.assertTrue(Radiant.ideal(p) == 3 && Radiant.swornIdeal(p) == 4, "a lapse left the Ideal at " + Radiant.ideal(p));
        h.assertTrue(!Radiant.unlocked(p, "shardplate") && Radiant.unlocked(p, "shardblade"), "Plate should go dark first");
        deed(p, "defended_helpless");
        h.assertTrue(Radiant.ideal(p) == 3, "amends count before the talk");
        Bond.speak(p);
        h.assertTrue(Radiant.ideal(p) == 4, "amends didn't mend the bond");
        ServerPlayer fifth = sworn(h, WINDRUNNER, 5);
        deed(fifth, "stood_by");
        h.assertTrue(Radiant.ideal(fifth) == 5, "a small lapse counted at the Fifth");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "radiant")
    public static void betrayalKillsTheSprenAndTheWayBackIsLong(GameTestHelper h) {
        ServerPlayer p = sworn(h, WINDRUNNER, 5);
        deed(p, "killed_charge");
        h.assertTrue(Radiant.order(p) == null && Radiant.brokenBonds(p).contains(HONORSPREN), "still bonded");
        h.assertTrue(Standing.get(p, HONORSPREN) == -1000 && Standing.get(p, StormlightArchive.id("cryptic")) == -400,
                "standing " + Radiant.data(p).standing);
        h.assertTrue(Bond.interestNeeded(Radiant.data(p)) == 12, "the next spren comes as easily");
        for (int i = 0; i < 12; i++) {
            deed(p, "defended_helpless");
        }
        h.assertTrue(Standing.get(p, HONORSPREN) == -1000, "ordinary deeds climbed out of the pit");
        h.assertFalse(HONORSPREN.equals(Radiant.courting(p)), "its own people took them back");
        for (String step : new String[] {"walked_deadeye_home", "protected_enemy", "stayed_with_dying", "laid_down_blade"}) {
            h.assertTrue(Standing.inPit(p, HONORSPREN), "out of the pit before " + step);
            deed(p, step);
        }
        h.assertTrue(Standing.get(p, HONORSPREN) == -150, "the way back led to " + Standing.get(p, HONORSPREN));
        h.succeed();
    }

    @GameTest(template = "empty", batch = "radiant")
    public static void theBondIsSaved(GameTestHelper h) {
        ServerPlayer p = sworn(h, WINDRUNNER, 2);
        deed(p, "stood_by");
        Radiant.data(p).fail("stood_by", "Ana", 5);
        var tag = RadiantData.CODEC.encodeStart(NbtOps.INSTANCE, Radiant.data(p)).getOrThrow();
        RadiantData back = RadiantData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        h.assertTrue(back.sworn == 2 && back.strain == 2 && back.order.equals(Radiant.data(p).order)
                && back.count("stood_by", false) == 1 && back.failures.size() == 1
                && back.standing.equals(Radiant.data(p).standing), "read back as " + tag);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "radiant")
    public static void foodGivenUpSavesTheDying(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
        ServerPlayer p = player(h);
        var person = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(1, 2, 1));
        person.setHealth(4);
        ItemStack bread = new ItemStack(Items.BREAD, 3);
        h.assertTrue(Deeds.feed(p, person, bread, 5) && Radiant.data(p).count("succoured_dying", true) == 0,
                "one loaf was enough");
        h.assertTrue(Deeds.feed(p, person, bread, 5) && Radiant.data(p).count("succoured_dying", true) == 1
                && bread.getCount() == 1, "not saved: health " + person.getHealth() + ", bread left " + bread.getCount());
        h.assertTrue(Radiant.data(p).count("tended_forgotten", true) == 0, "saving the dying counted as company for the lonely too");
        h.succeed();
    }

    /** The people trials place stand where a player can get to them: a street between houses, never a roof. */
    @GameTest(template = "empty", batch = "radiant")
    public static void trialsKeepOffRoofs(GameTestHelper h) {
        for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                for (int y = 2; y <= 12; y++) {
                    boolean house = y <= 6 && x >= 3 && x <= 6;
                    h.setBlock(new BlockPos(x, y, z), house ? Blocks.STONE : Blocks.AIR);
                }
            }
        }
        h.assertFalse(Trials.byDrop(h.getLevel(), h.absolutePos(new BlockPos(0, 2, 0))), "a street by a house was refused");
        h.assertTrue(Trials.byDrop(h.getLevel(), h.absolutePos(new BlockPos(4, 7, 0))), "a roof was taken");
        for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
                for (int y = 1; y <= 6; y++) {
                    h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        h.succeed();
    }

    /** Someone set upon, and a player who steps in: through the real events, with a player in the world. */
    @GameTest(template = "empty", batch = "radiant", timeoutTicks = 200)
    public static void steppingInDefendsTheHelpless(GameTestHelper h) {
        defends(h, true);
    }

    /** The attacker cut down before it has landed a blow: as good a defence. */
    @GameTest(template = "empty", batch = "radiant", timeoutTicks = 200)
    public static void stoppingItBeforeTheFirstBlowDefendsToo(GameTestHelper h) {
        defends(h, false);
    }

    private static void defends(GameTestHelper h, boolean struckFirst) {
        h.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
        var server = h.getLevel().getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), struckFirst ? "radiant_guard" : "radiant_early");
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer p = new ServerPlayer(server, h.getLevel(), profile, cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        var at = h.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 2.5));
        p.moveTo(at.x, at.y, at.z);
        var person = h.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(1, 2, 1));
        var foe = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        if (struckFirst) {
            person.hurt(foe.damageSources().mobAttack(foe), 2);
        } else {
            foe.setTarget(person);
        }
        foe.hurt(p.damageSources().playerAttack(p), 1000);
        h.succeedWhen(() -> {
            int n = Radiant.data(p).count("defended_helpless", true);
            h.assertTrue(n == 1, "defended " + n);
            h.assertTrue(Radiant.data(p).charges.contains(person.getUUID()), "not under their protection");
            server.getPlayerList().remove(p);
        });
    }

    @GameTest(template = "empty", batch = "radiant")
    public static void theBladeIsOnlyItsOwners(GameTestHelper h) {
        ServerPlayer p = sworn(h, WINDRUNNER, 3);
        p.getInventory().clearContent();
        p.getInventory().setItem(p.getInventory().selected, new ItemStack(Items.APPLE));
        Blade.call(p, false);
        ItemStack first = p.getMainHandItem().copy();
        h.assertTrue(first.is(Blade.ITEM.get()) && Blade.real(p, first), "no Blade in hand");
        h.assertTrue(p.getInventory().contains(new ItemStack(Items.APPLE)), "what was held is gone");
        h.assertFalse(Blade.real(sworn(h, WINDRUNNER, 3), first), "someone else can hold it");
        Blade.call(p, false);
        h.assertTrue(p.getMainHandItem().isEmpty(), "not dismissed");
        Blade.call(p, false);
        h.assertFalse(Blade.real(p, first), "two Blades at once");
        deed(p, "killed_charge");
        h.assertTrue(p.getInventory().countItem(Blade.ITEM.get()) == 0, "a living Blade outlived its spren");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "radiant")
    public static void plateTakesTheBlowUntilItBreaks(GameTestHelper h) {
        ServerPlayer p = sworn(h, WINDRUNNER, 4);
        Plate.toggle(p);
        h.assertTrue(Radiant.view(p).plate(), "no Plate");
        float through = Plate.absorb(p, 20);
        h.assertTrue(Math.abs(through - 3) < 0.01, through + " of 20 got through");
        Plate.absorb(p, 1000);
        h.assertFalse(Radiant.view(p).plate(), "broken Plate still worn");
        Plate.toggle(p);
        h.assertFalse(Radiant.view(p).plate(), "broken Plate worn again");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "radiant")
    public static void stormlightComesOutOfSpheres(GameTestHelper h) {
        ServerPlayer p = sworn(h, WINDRUNNER, 1);
        p.getInventory().clearContent();
        long now = h.getLevel().getGameTime();
        ItemStack spheres = new ItemStack(Highstorms.SPHERE.get(), 4);
        Highstorms.infuse(spheres, now);
        p.getInventory().add(spheres);
        float in = Stormlight.inhale(p, 1000);
        h.assertTrue(Math.abs(in - 60) < 0.5, "breathed in " + in + ", not a full 60");
        double left = 0;
        int count = 0;
        for (ItemStack s : p.getInventory().items) {
            if (s.is(Highstorms.SPHERE.get())) {
                count += s.getCount();
                left += Highstorms.charge(s, now) * 25 * s.getCount();
            }
        }
        h.assertTrue(count == 4 && Math.abs(left - 40) < 0.5, count + " spheres with " + left + " left, not 4 with 40");
        h.assertTrue(Radiant.spend(p, 50) && !Radiant.spend(p, 50), "spending is wrong");
        h.succeed();
    }
}
