package com.porcupinestudios.tardisrb.creature.zygon;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.ringbearer.api.people.People;
import com.porcupinestudios.ringbearer.api.people.Person;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Zygons among Ring Realms' colonists. Ring Realms is only there in runs with {@code -PwithRingRealms} (CI's are) and
 * is reached through its commands; without it these tests have nothing to do.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ZygonColonistTests {
    private ZygonColonistTests() {}

    private static void run(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4)
                .withSuppressedOutput(), command);
    }

    private static List<LivingEntity> bodies(ServerLevel level, BlockPos hall) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(hall).inflate(48), e -> People.of(e).isPresent());
    }

    private static List<LivingEntity> bodies(ServerLevel level, BlockPos hall, UUID who) {
        return bodies(level, hall).stream().filter(e -> People.idOf(e).equals(who)).toList();
    }

    /** Taken, replaced by a look-alike with their name, no second body made; freed, they are themselves again. */
    @GameTest(template = "empty", batch = "zygon_colonist", timeoutTicks = 2400)
    public static void zygonTakesAColonistsPlace(GameTestHelper helper) {
        if (!People.exist()) {
            helper.succeed();
            return;
        }
        ServerLevel level = helper.getLevel();
        BlockPos hall = helper.absolutePos(new BlockPos(2, 2, 2));
        TestArea.whenLoaded(helper, new BlockPos(-16, 0, -16), new BlockPos(24, 0, 24), 1, () -> {
            ZygonTests.clearOthers(helper);
            // (not a mock player: Immersive Portals' packets fail on one)
            ServerPlayer owner = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "zygon_owner"));
            owner.setPos(hall.getBottomCenter());
            run(owner, "ringrealms colony found Zygontest");
            owner.setPos(hall.getBottomCenter().add(0, 50, 0)); // near enough for the colony, but no witness
            level.addNewPlayer(owner);
            Zygon z = helper.spawn(Zygons.ZYGON.get(), new BlockPos(7, 2, 7));
            z.setCaste(ZygonCaste.ZYGON);
            z.setSplinter(false);
            Person[] taken = {null};
            long[] since = {0};
            boolean[] freed = {false};
            helper.succeedWhen(() -> {
                if (taken[0] == null) {
                    helper.assertTrue(z.print() != null, "it has taken someone (carrying: " + z.isVehicle()
                            + ", colonists about: " + bodies(level, hall).size() + ")");
                    taken[0] = People.of(level.getServer(), z.print().original()).orElseThrow();
                    since[0] = level.getGameTime();
                    helper.assertTrue(Disguises.get(z).type().toString().equals("ringrealms:colonist"), "looks like one");
                    helper.assertTrue(Disguises.shownName(z).getString().equals(taken[0].name().getString()), "by name");
                }
                UUID id = taken[0].id();
                if (!freed[0]) {
                    helper.assertTrue(bodies(level, hall, id).isEmpty(), "the original is nowhere else");
                    helper.assertTrue(ZygonWorld.get(level.getServer()).inPod(id), "but in the pod");
                    helper.assertTrue(level.getGameTime() > since[0] + 700, "past the colony's next step");
                    level.destroyBlock(ZygonWorld.get(level.getServer()).podOf(id).orElseThrow().pos(), false);
                    freed[0] = true;
                }
                helper.assertTrue(bodies(level, hall, id).size() == 1, "the original is out, once");
                helper.assertFalse(z.isDisguised(), "the form is gone");
                z.discard();
                owner.gameMode.destroyBlock(hall); // the owner breaking the Town Hall ends the colony
                bodies(level, hall).forEach(LivingEntity::discard);
                level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            });
        });
    }

    /** A ship's sleeper is somebody made up, not a villager. */
    @GameTest(template = "empty", batch = "zygon_colonist_sleeper", timeoutTicks = 100)
    public static void sleepersAreStrangers(GameTestHelper helper) {
        TestArea.whenLoaded(helper, BlockPos.ZERO, new BlockPos(4, 0, 4), 1, () -> {
            BlockPos at = helper.absolutePos(new BlockPos(3, 2, 3));
            SpecimenPodBlock.place(helper.getLevel(), at, Direction.NORTH);
            SpecimenPodBlockEntity pod = (SpecimenPodBlockEntity) helper.getLevel().getBlockEntity(at);
            pod.awaitStranger();
            helper.succeedWhen(() -> {
                UUID id = pod.occupantId().orElse(null);
                helper.assertTrue(id != null, "somebody is made up");
                String type = pod.look().type().toString();
                helper.assertTrue(type.equals(People.exist() ? "ringrealms:colonist" : "minecraft:villager"), type);
                pod.release(helper.getLevel(), null);
                helper.assertTrue(helper.getLevel().getEntity(id) instanceof LivingEntity e && e.isAlive()
                        && (!People.exist() || e.hasCustomName()), "and they come out alive, with a name");
            });
        });
    }
}
