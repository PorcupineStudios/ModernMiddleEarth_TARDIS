package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import com.porcupinestudios.ringbearer.api.variant.VariantGoals;
import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Cybermen, phase 1 done-when (docs/plans/cybermen.md): any mob can be made Cyber from data, is named "Cyber-%s",
 * gets the variant's stats and goals, hunts non-Cyber mobs but never its own kind, and what it kills gets back up as
 * Cyber. Players and bosses can't be marked.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CyberTests {
    private static final String EMPTY = "empty";
    private static final ResourceLocation CYBER = TardisRB.id("cyber");

    private CyberTests() {}

    @GameTest(template = EMPTY)
    public static void cyberLoadsFromData(GameTestHelper helper) {
        var cyber = MobVariants.definition(CYBER);
        helper.assertTrue(cyber.isPresent(), "cyber variant loaded: " + MobVariants.all().keySet());
        helper.assertTrue(cyber.get().behaviour().convertsOnKill(), "cyber converts what it kills");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void anyMobBecomesCyber(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(1, 2, 1));
        double armour = cow.getAttributeValue(Attributes.ARMOR);
        helper.assertTrue(MobVariants.apply(cow, CYBER, 1), "cow accepted the mark");
        helper.assertTrue(MobVariants.get(cow).is(CYBER), "cow is marked");
        helper.assertTrue(cow.getAttributeValue(Attributes.ARMOR) > armour, "armour went up");
        helper.assertTrue(cow.getHealth() == cow.getMaxHealth() && cow.getMaxHealth() > 10, "healed to new max");
        helper.assertTrue(VariantGoals.installed(cow), "hunting goals in");
        var contents = cow.getName().getContents();
        helper.assertTrue(contents instanceof TranslatableContents t && t.getKey().equals("variant.tardis_rb.cyber"),
                "named by the variant: " + cow.getName());
        ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, new BlockPos(2, 2, 2));
        helper.assertFalse(MobVariants.apply(stand, CYBER, 1), "armour stands are immune");
        MobVariants.clear(cow);
        helper.assertTrue(MobVariants.get(cow).isNone(), "mark cleared");
        helper.assertTrue(cow.getAttributeValue(Attributes.ARMOR) == armour, "armour back");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void gearFallsOffOnConversion(GameTestHelper helper) {
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        zombie.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        helper.assertTrue(MobVariants.apply(zombie, CYBER, 1), "zombie accepted the mark");
        helper.assertTrue(zombie.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "chestplate came off");
        helper.assertTrue(zombie.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(), "sword dropped");
        helper.assertFalse(zombie.canPickUpLoot(), "won't pick its gear back up");
        helper.succeedWhen(() -> {
            helper.assertItemEntityPresent(Items.IRON_CHESTPLATE, new BlockPos(2, 2, 2), 3);
            helper.assertItemEntityPresent(Items.IRON_SWORD, new BlockPos(2, 2, 2), 3);
        });
    }

    @GameTest(template = EMPTY)
    public static void killsConvert(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(1, 2, 1));
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(3, 2, 3));
        MobVariants.apply(cow, CYBER, 1);
        pig.hurt(cow.damageSources().mobAttack(cow), 1000);
        helper.assertTrue(pig.isAlive(), "pig got back up");
        helper.assertTrue(MobVariants.sameVariant(cow, pig), "pig is Cyber now");
        helper.assertTrue(pig.getHealth() == pig.getMaxHealth(), "pig at full health");
        helper.succeed();
    }

    /**
     * Two Cyber cows never target each other, and hunt what isn't Cyber. Not only this test's pig: with a 1-block
     * template the next plots are a few blocks off, and their mobs (another test's pig) can be the nearer prey
     * (2026-12-18: failed so about one run in thirty, a cow hunting a pig on the next plot). Waits for the ground round
     * the plot to tick: vanilla forces only the template's chunk, and a cow standing in the next chunk never moved.
     */
    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void huntsOthersNeverOwnKind(GameTestHelper helper) {
        TestArea.whenLoaded(helper, new BlockPos(-1, 0, -1), new BlockPos(5, 0, 5), 1, () -> {
            Cow a = helper.spawn(EntityType.COW, new BlockPos(1, 2, 1));
            Cow b = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
            MobVariants.apply(a, CYBER, 1);
            MobVariants.apply(b, CYBER, 2);
            a.setTarget(b);
            helper.assertTrue(a.getTarget() == null, "Cyber never targets Cyber");
            Pig pig = helper.spawn(EntityType.PIG, new BlockPos(2, 2, 3));
            helper.succeedWhen(() -> {
                helper.assertFalse(a.getTarget() == b || b.getTarget() == a, "a Cyber cow targets the other");
                helper.assertTrue(hunts(a) || hunts(b), "a Cyber cow hunts nothing: " + describe(a, pig) + "; "
                        + describe(b, pig) + "; pig " + pig.position() + " alive=" + pig.isAlive()));
            });
        });
    }

    /** Whether a Cyber mob has a living target outside its variant. */
    private static boolean hunts(net.minecraft.world.entity.Mob m) {
        var t = m.getTarget();
        return t != null && t.isAlive() && !MobVariants.sameVariant(m, t);
    }

    /** TEMPORARY: copies of the hunting test, to catch its rare failure with details. */
    @net.minecraft.gametest.framework.GameTestGenerator
    public static java.util.Collection<net.minecraft.gametest.framework.TestFunction> huntCopies() {
        var out = new java.util.ArrayList<net.minecraft.gametest.framework.TestFunction>();
        for (int i = 0; i < 40; i++) {
            out.add(new net.minecraft.gametest.framework.TestFunction("defaultBatch", "huntcopy" + i,
                    TardisRB.MOD_ID + ":" + EMPTY, 200, 0L, false, CyberTests::huntsOthersNeverOwnKind));
        }
        return out;
    }

    /** What a hunter is doing, for a failure message. */
    private static String describe(net.minecraft.world.entity.Mob m, Pig pig) {
        var t = m.getTarget();
        return m.getUUID().toString().substring(0, 4) + " at " + m.blockPosition() + " target="
                + (t == null ? "none" : t.getType().getDescriptionId() + "@" + t.blockPosition()) + " goals="
                + VariantGoals.installed(m) + " noAi=" + m.isNoAi() + " ticks=" + m.tickCount + " sees="
                + m.getSensing().hasLineOfSight(pig) + " ticking="
                + ((net.minecraft.server.level.ServerLevel) m.level()).isPositionEntityTicking(m.blockPosition())
                + " running=" + m.targetSelector.getAvailableGoals().stream()
                        .filter(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning)
                        .map(g -> g.getGoal().getClass().getSimpleName()).toList();
    }

    @GameTest(template = EMPTY)
    public static void immunityAndGold(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(1, 2, 1));
        MobVariants.apply(cow, CYBER, 1);
        float health = cow.getHealth();
        cow.hurt(cow.damageSources().drown(), 5);
        helper.assertTrue(cow.getHealth() == health, "Cyber doesn't drown");
        Cow plain = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        plain.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_SWORD));
        cow.invulnerableTime = 0;
        cow.hurt(cow.damageSources().mobAttack(plain), 2);
        // armour 6 cuts 2 damage to ~1.5; tripled by gold it is well over 2
        helper.assertTrue(health - cow.getHealth() > 2.5f, "gold hurts Cyber: lost " + (health - cow.getHealth()));
        helper.succeed();
    }
}
