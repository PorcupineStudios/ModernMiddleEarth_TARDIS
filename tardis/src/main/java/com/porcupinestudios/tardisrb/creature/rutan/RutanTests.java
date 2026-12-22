package com.porcupinestudios.tardisrb.creature.rutan;

import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.Honour;
import com.porcupinestudios.tardisrb.creature.sontaran.Mustering;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What a Rutan does to others, and what undoes it. */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RutanTests {
    private static final String BATCH = "sontarans_rutans";

    private RutanTests() {}

    private static <T extends Mob> T put(GameTestHelper helper, EntityType<T> type, double x, double z) {
        T made = type.create(helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(x, 2, z));
        made.moveTo(at.x, at.y, at.z, 0, 0);
        made.setNoAi(true);
        made.setPersistenceRequired();
        helper.getLevel().addFreshEntity(made);
        return made;
    }

    private static void stage(GameTestHelper helper, Runnable test) {
        TestArea.whenLoaded(helper, new BlockPos(-2, 0, -2), new BlockPos(10, 0, 4), 1, () -> {
            for (BlockPos p : BlockPos.betweenClosed(-2, 1, -2, 10, 1, 4)) {
                helper.setBlock(p, Blocks.STONE);
            }
            test.run();
        });
    }

    private static float lost(LivingEntity e) {
        return e.getMaxHealth() - e.getHealth();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void theChargeLeapsAndARodTakesIt(GameTestHelper helper) {
        stage(helper, () -> {
            ServerLevel level = helper.getLevel();
            Rutan rutan = put(helper, Rutans.RUTAN.get(), 0, 1);
            var first = put(helper, EntityType.COW, 4, 1);
            var second = put(helper, EntityType.COW, 6.5, 1);
            BlockPos rod = new BlockPos(4, 2, 3);
            helper.setBlock(rod, Blocks.LIGHTNING_ROD);
            helper.assertValueEqual(Discharge.at(level, rutan, first).size(), 2, "points to the rod");
            helper.assertTrue(lost(first) == 0, "the rod took it");
            helper.setBlock(rod, Blocks.AIR);
            helper.assertValueEqual(Discharge.at(level, rutan, first).size(), 3, "points through both");
            helper.assertTrue(lost(first) > lost(second) && lost(second) > 0, "it fades: " + lost(first) + ", "
                    + lost(second));
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void metalConducts(GameTestHelper helper) {
        stage(helper, () -> {
            var z = put(helper, EntityType.ZOMBIE, 2, 1);
            var rules = RutanSettings.get().shock();
            for (EquipmentSlot s : EquipmentSlot.values()) {
                z.setItemSlot(s, net.minecraft.world.item.ItemStack.EMPTY);
            }
            float bare = Discharge.conducts(z, rules);
            z.setItemSlot(EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE.getDefaultInstance());
            helper.assertTrue(Discharge.conducts(z, rules) == bare, "leather");
            z.setItemSlot(EquipmentSlot.CHEST, Items.IRON_CHESTPLATE.getDefaultInstance());
            helper.assertTrue(Discharge.conducts(z, rules) > bare, "iron");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void fireUndoesItAndColdDoesNot(GameTestHelper helper) {
        stage(helper, () -> {
            Rutan rutan = put(helper, Rutans.RUTAN.get(), 2, 1);
            var by = rutan.damageSources();
            helper.assertFalse(rutan.hurt(by.freeze(), 5), "cold");
            rutan.hurt(by.generic(), 4);
            float plain = lost(rutan);
            rutan.invulnerableTime = 0;
            rutan.hurt(by.inFire(), 4);
            helper.assertTrue(lost(rutan) - plain > plain * 1.4f, "fire " + (lost(rutan) - plain) + " over " + plain);
            Player p = helper.makeMockPlayer(GameType.SURVIVAL);
            int before = Honour.of(p);
            rutan.invulnerableTime = 0;
            rutan.hurt(by.playerAttack(p), 1000);
            helper.assertValueEqual(Honour.of(p), before + RutanSettings.get().honour(), "honour");
            helper.succeed();
        });
    }

    /** Left alone together, a Rutan and a Sontaran fight without being told to. */
    @GameTest(template = "arena", batch = "sontarans_war", timeoutTicks = 300)
    public static void theyAreAtWar(GameTestHelper helper) {
        TestArea.whenLoaded(helper, BlockPos.ZERO, new BlockPos(25, 0, 19), 1, () -> {
            Rutan rutan = put(helper, Rutans.RUTAN.get(), 6, 10);
            rutan.setNoAi(false);
            Sontaran s = Mustering.soldier(helper.getLevel(), helper.absoluteVec(new Vec3(13, 2, 10)),
                    TardisRB.id("trooper"), UUID.randomUUID());
            boolean[] struck = new boolean[2]; // the fight may be over before both are looked at together
            helper.succeedWhen(() -> { // looked at every tick; onEachTick can't be used from inside a running callback
                struck[0] |= s.getLastHurtByMob() == rutan && lost(s) > 0;
                struck[1] |= rutan.getLastHurtByMob() == s && lost(rutan) > 0;
                helper.assertTrue(struck[0], "the Rutan strikes");
                helper.assertTrue(struck[1], "the Sontaran strikes");
                s.discard();
                rutan.discard();
            });
        });
    }
}
