package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.ringbearer.api.disguise.Disguise;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The shared disguise system (api/docs/disguises.md): copies, sizes, saving, and mobs believing what they see. */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DisguiseTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "disguises";

    private DisguiseTests() {}

    @GameTest(template = EMPTY, batch = BATCH)
    public static void copiesALookNotALife(GameTestHelper helper) {
        Sheep sheep = helper.spawn(EntityType.SHEEP, new BlockPos(1, 2, 1));
        sheep.setColor(DyeColor.BLUE);
        sheep.setCustomName(Component.literal("Dolly"));
        Disguise d = Disguises.of(sheep).orElseThrow();
        helper.assertTrue(d.look().getByte("Color") == DyeColor.BLUE.getId(), "keeps the colour: " + d.look());
        helper.assertFalse(d.look().contains("Pos") || d.look().contains("UUID") || d.look().contains("Health"),
                "leaves out where and who it is: " + d.look());
        helper.assertTrue(d.name().isPresent(), "keeps a given name");
        var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        Disguise back = Disguise.CODEC.parse(ops, Disguise.CODEC.encodeStart(ops, d).getOrThrow()).getOrThrow();
        helper.assertTrue(back.equals(d), "saves and loads the same");
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void wearerTakesTheSize(GameTestHelper helper) {
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        float height = zombie.getBbHeight();
        Disguises.apply(zombie, Disguises.of(EntityType.PIG));
        helper.assertTrue(zombie.getBbHeight() == EntityType.PIG.getHeight(), "pig sized: " + zombie.getBbHeight());
        CompoundTag saved = new CompoundTag();
        zombie.save(saved);
        zombie.discard();
        var loaded = EntityType.loadEntityRecursive(saved, helper.getLevel(), e -> e);
        helper.assertTrue(Disguises.get(loaded).equals(Disguises.of(EntityType.PIG)), "saved with the wearer");
        Zombie again = (Zombie) loaded;
        Disguises.clear(again);
        helper.assertTrue(again.getBbHeight() == height, "its own size back: " + again.getBbHeight());
        again.discard();
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 400)
    public static void golemHuntsWhatLooksLikeAZombie(GameTestHelper helper) {
        // the golem only looks about once its chunk ticks
        TestArea.whenLoaded(helper, BlockPos.ZERO, new BlockPos(4, 0, 4), 1, () -> {
            IronGolem golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(1, 2, 1));
            Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(3, 2, 3));
            Disguises.apply(pig, Disguises.of(EntityType.ZOMBIE));
            helper.onEachTick(() -> {
                if (golem.getTarget() != null && golem.getTarget() != pig) {
                    golem.setTarget(null); // a real zombie in a test next door
                }
            });
            helper.succeedWhen(() -> helper.assertTrue(golem.getTarget() == pig || pig.isDeadOrDying(),
                    "the golem goes for the pig that looks like a zombie, not " + golem.getTarget()));
        });
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public static void zombieLeavesAVillagerThatLooksLikeAPig(GameTestHelper helper) {
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(3, 2, 3));
        Disguises.apply(villager, Disguises.of(EntityType.PIG));
        zombie.setTarget(villager);
        helper.assertTrue(zombie.getTarget() == null, "a zombie won't pick a pig");
        Disguises.clear(villager);
        zombie.setTarget(villager);
        helper.assertTrue(zombie.getTarget() == villager, "but it does pick a villager");
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void bornSmallIsCopiedSmall(GameTestHelper helper) {
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 2, 1));
        pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(0.5);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 2, 3));
        Disguises.apply(zombie, Disguises.of(pig).orElseThrow());
        helper.assertTrue(Math.abs(zombie.getBbHeight() - EntityType.PIG.getHeight() / 2) < 0.01,
                "as small as that pig: " + zombie.getBbHeight());
        zombie.discard();
        helper.succeed();
    }
}
