package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.society.CoreComponents;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.content.ContentData;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.npc.Coins;
import com.porcupinestudios.lotrport.npc.TraderMenu;
import com.porcupinestudios.lotrport.npc.Hiring;
import com.porcupinestudios.lotrport.npc.LotrEntities;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.NpcData;
import com.porcupinestudios.lotrport.society.Owner;
import com.porcupinestudios.lotrport.society.Person;
import com.porcupinestudios.lotrport.society.Persons;
import com.porcupinestudios.lotrport.society.Society;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Phase 6 done-when: a player hires, trades with and commands NPCs from two factions (Gondor and Mordor); a hired NPC
 * keeps its record across a restart (saved and loaded again), and a random orc leaves none.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NpcTests {
    private static final String EMPTY = "empty";
    private static final ResourceLocation GONDOR = LotrPort.id("gondor");
    private static final ResourceLocation MORDOR = LotrPort.id("mordor");

    private NpcTests() {}

    private static LotrNpc spawn(GameTestHelper helper, String type) {
        Vec3 pos = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        Optional<LotrNpc> npc = LotrNpc.spawn(helper.getLevel(), LotrPort.id(type), pos.x, pos.y, pos.z);
        if (npc.isEmpty()) {
            helper.fail("could not spawn " + type);
        }
        return npc.get();
    }

    /** NPC types written by hand (the rig creatures, the goblins), not by converter/npcs.py. */
    private static final java.util.List<String> HAND_MADE = java.util.List.of("dragon", "mumak", "stone_giant",
            "great_goblin", "goblin", "goblin_archer");

    @GameTest(template = EMPTY)
    public static void everyNpcTypeLoadsFromData(GameTestHelper helper) {
        // the converter's types (summary.json) plus the hand-made ones in src/main/resources/data/lotr_port/npc
        int expected = ContentData.read("summary.json").get(0).get("npcs").getAsInt() + HAND_MADE.size();
        helper.assertTrue(NpcData.loadProblems().isEmpty(), "NPC data problems: " + NpcData.loadProblems());
        for (String id : HAND_MADE) {
            helper.assertTrue(NpcData.type(LotrPort.id(id)).isPresent(), "hand-made NPC type " + id + " didn't load");
        }
        helper.assertTrue(NpcData.types().size() == expected,
                "loaded " + NpcData.types().size() + " of " + expected + " NPC types");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void npcsTalkByMood(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        LotrNpc hobbit = spawn(helper, "hobbit");
        ResourceLocation shire = LotrPort.id("hobbit");
        ResourceLocation bank = hobbit.npcType().speech().orElseThrow();

        Alignment.set(player, shire, 100);
        helper.assertTrue(hobbit.speak(player), "a hobbit had nothing to say to a friend");
        String friendly = hobbit.speech().getString();
        helper.assertTrue(!friendly.isEmpty() && !friendly.contains("#"), "friendly line not filled in: '" + friendly
                + "'");

        Alignment.set(player, shire, -100);
        helper.assertTrue(hobbit.speak(player), "a hobbit had nothing to say to an enemy");
        String name = player.getGameProfile().getName();
        helper.assertTrue(NpcData.speech(bank, "hostile").stream()
                        .anyMatch(l -> l.replace("#", name).replace("@", "here").equals(hobbit.speech().getString())),
                "enemy got a line that isn't hostile: '" + hobbit.speech().getString() + "'");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void hiringFromTwoFactions(GameTestHelper helper) {
        hire(helper, "gondorian_captain", GONDOR);
        hire(helper, "mordor_orc_mercenary_captain", MORDOR);
        helper.succeed();
    }

    private static LotrNpc hire(GameTestHelper helper, String captainType, ResourceLocation faction) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        LotrNpc captain = spawn(helper, captainType);
        int cost = Hiring.units(captain).get(0).cost();

        Alignment.set(player, faction, 0);
        Coins.give(player, 1000);
        helper.assertTrue(Hiring.hire(player, captain, 0).unit().isEmpty(),
                captainType + " hired out a unit at 0 alignment");

        Alignment.set(player, faction, 1000);
        Hiring.Result result = Hiring.hire(player, captain, 0);
        helper.assertTrue(result.unit().isPresent(), captainType + ": " + result.problem().getString());
        LotrNpc unit = result.unit().get();
        helper.assertTrue(unit.isOwnedBy(player), "the unit is not the player's");
        helper.assertTrue(unit.faction().equals(Optional.of(faction)), "the unit fights for " + unit.faction());
        helper.assertTrue(unit.command() == CoreComponents.Order.FOLLOW, "a new unit does not follow");
        helper.assertTrue(Coins.count(player) == 1000 - cost, "paid " + (1000 - Coins.count(player)) + " not " + cost);
        helper.assertTrue(Persons.get(server).get(unit.getUUID()).map(Person::owner)
                .equals(Optional.of(Owner.player(player.getUUID())))
                && Society.unitsOf(server, player.getUUID()).stream().anyMatch(p -> p.id().equals(unit.getUUID())), "no person record for the hired unit");

        // commanding: sneak + right-click switches between guarding the spot and following
        player.setShiftKeyDown(true);
        player.interactOn(unit, InteractionHand.MAIN_HAND);
        helper.assertTrue(unit.command() == CoreComponents.Order.GUARD, "the unit did not start guarding");
        player.interactOn(unit, InteractionHand.MAIN_HAND);
        helper.assertTrue(unit.command() == CoreComponents.Order.FOLLOW, "the unit did not follow again");
        player.setShiftKeyDown(false);
        helper.assertFalse(unit.isEnemy(player), "the unit would attack its owner");
        return unit;
    }

    @GameTest(template = EMPTY)
    public static void tradingWithTwoFactions(GameTestHelper helper) {
        trade(helper, "gondor_blacksmith", GONDOR);
        trade(helper, "mordor_orc_trader", MORDOR);
        helper.succeed();
    }

    private static void trade(GameTestHelper helper, String traderType, ResourceLocation faction) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        LotrNpc trader = spawn(helper, traderType);
        Alignment.set(player, faction, -10);
        helper.assertFalse(trader.willDealWith(player), traderType + " trades at negative alignment");
        Alignment.set(player, faction, 100);
        helper.assertTrue(trader.willDealWith(player), traderType + " won't trade at 100 alignment");

        var deals = trader.deals();
        helper.assertFalse(deals.buy().isEmpty(), traderType + " sells nothing for coins");
        helper.assertFalse(deals.sell().isEmpty(), traderType + " buys nothing for coins");

        // shift-click the first Buy slot of LOTR's trade screen: pays and puts the goods in the inventory
        var buy = deals.buy().get(0);
        int uses = buy.uses;
        player.getInventory().clearContent();
        Coins.give(player, buy.cost);
        var menu = new TraderMenu(0, player.getInventory(), trader);
        menu.clicked(TraderMenu.BUY, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
        helper.assertTrue(Coins.count(player) == 0, traderType + ": the price was not taken");
        helper.assertTrue(player.getInventory().countItem(buy.item.getItem()) >= buy.item.getCount(),
                traderType + ": the goods did not arrive");
        helper.assertTrue(buy.uses == uses - 1, traderType + ": the trade was not counted");

        // put what it buys in the Sell offers and press the coin button
        var sell = deals.sell().get(0);
        menu.getSlot(TraderMenu.OFFERS).set(sell.item.copy());
        helper.assertTrue(menu.sellPrice() == sell.cost, traderType + ": wrong sell price");
        menu.clickMenuButton(player, TraderMenu.SELL_BUTTON);
        helper.assertTrue(Coins.count(player) == sell.cost, traderType + ": selling paid nothing");
    }

    @GameTest(template = EMPTY)
    public static void aHiredUnitKeepsItsRecordAndARandomOrcLeavesNone(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        LotrNpc unit = hire(helper, "gondorian_captain", GONDOR);
        unit.setCommand(CoreComponents.Order.GUARD);

        // a restart: the world's records and the entity are saved and read back
        CompoundTag saved = Persons.get(server).save(new CompoundTag(), server.registryAccess());
        Persons reloaded = Persons.load(saved, server.registryAccess());
        helper.assertTrue(reloaded.get(unit.getUUID()).isPresent(), "the record did not survive saving");
        helper.assertTrue(reloaded.get(unit.getUUID()).get().type().equals(unit.typeId()), "the record lost its type");

        CompoundTag entity = unit.saveWithoutId(new CompoundTag());
        LotrNpc copy = LotrEntities.NPC.get().create(helper.getLevel());
        helper.assertTrue(copy != null, "could not make an NPC");
        copy.load(entity);
        helper.assertTrue(copy.owner().equals(unit.owner()), "the unit forgot its owner");
        helper.assertTrue(copy.command() == CoreComponents.Order.GUARD, "the unit forgot its orders");
        helper.assertTrue(copy.typeId().equals(unit.typeId()), "the unit forgot its type");
        helper.assertTrue(copy.faction().equals(unit.faction()), "the unit forgot its faction");

        LotrNpc orc = spawn(helper, "mordor_orc");
        helper.assertTrue(Persons.get(server).get(orc.getUUID()).isEmpty(), "a random orc got a person record");
        helper.assertTrue(orc.owner().isEmpty() && orc.command() == CoreComponents.Order.NONE, "a random orc is hired");
        helper.assertFalse(orc.getMainHandItem().isEmpty(), "the orc spawned without a weapon");
        helper.succeed();
    }

    /**
     * LOTR's non-person NPCs exist: trolls, wargs, half-trolls, spiders, ents, huorns, the Balrog and the rest have
     * their creature body, LOTR's hitbox and their voice.
     */
    @GameTest(template = EMPTY)
    public static void creaturesHaveTheirBodies(GameTestHelper helper) {
        LotrNpc troll = spawn(helper, "troll");
        helper.assertTrue(troll.model().equals("lotr_port:troll"), "troll body: " + troll.model());
        helper.assertTrue(Math.abs(troll.getBbHeight() - 3.2f) < 0.01f, "troll height " + troll.getBbHeight());
        helper.assertTrue(troll.npcType().sound("ambient").isPresent(), "trolls have no voice");
        LotrNpc warg = spawn(helper, "mordor_warg");
        helper.assertTrue(Math.abs(warg.getBbWidth() - 1.5f) < 0.01f, "warg width " + warg.getBbWidth());
        helper.assertTrue(warg.skin().contains("warg/black"), "Mordor wargs are black: " + warg.skin());
        for (String type : new String[] { "half_troll", "mirkwood_spider", "ent", "huorn", "balrog", "gollum",
                "barrow_wight", "marsh_wraith", "gondor_ruins_wraith", "gandalf", "saruman" }) {
            helper.assertTrue(NpcData.type(LotrPort.id(type)).isPresent(), "missing NPC type " + type);
            helper.assertTrue(!spawn(helper, type).skin().isEmpty(), type + " has no skin");
        }
        helper.succeed();
    }

    /** LOTR's spiders come in sizes (scaling the hitbox) with a venom; Mordor's poison. */
    @GameTest(template = EMPTY)
    public static void spidersHaveSizeAndVenom(GameTestHelper helper) {
        LotrNpc spider = spawn(helper, "mordor_spider");
        float scale = spider.state("getSpiderScaleAmount");
        helper.assertTrue(scale >= 1f && scale <= 2f, "Mordor spider scale " + scale);
        // the hitbox is the type's width x the size roll, grown by the rig's own scale (spiders are rigged, rig/)
        float rig = spider instanceof com.porcupinestudios.lotrport.npc.RiggedNpc r && r.skeleton() != null
                ? r.skeleton().def.scale() : 1f;
        helper.assertTrue(Math.abs(spider.getBbWidth() - 1.4f * scale * rig) < 0.01f,
                "spider width " + spider.getBbWidth() + ", expected " + 1.4f * scale * rig);
        helper.assertTrue(spider.state("getSpiderType") == 2f, "Mordor spiders poison");
        helper.succeed();
    }

    /** Right-clicking a spider (a creature) must not make it speak, though its data names a speech bank. */
    @GameTest(template = EMPTY)
    public static void spiderStaysSilentWhenRightClicked(GameTestHelper helper) {
        LotrNpc spider = spawn(helper, "mordor_spider");
        net.minecraft.server.level.ServerPlayer sp = (net.minecraft.server.level.ServerPlayer)
                helper.makeMockServerPlayerInLevel();
        net.minecraft.world.InteractionResult r = spider.interact(sp, net.minecraft.world.InteractionHand.MAIN_HAND);
        helper.assertTrue(spider.speech().getString().isEmpty(), "spider said " + spider.speech().getString());
        helper.assertTrue(r != net.minecraft.world.InteractionResult.SUCCESS, "spider interaction consumed");
        helper.succeed();
    }

    /** A barrow-wight's touch slows, saps and withers (on normal difficulty, 7 s each). */
    @GameTest(template = EMPTY)
    public static void wightsCurseWhatTheyHit(GameTestHelper helper) {
        LotrNpc wight = spawn(helper, "barrow_wight");
        net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(wight.getX() + 1, wight.getY(), wight.getZ());
        wight.behaviours().forEach(b -> b.hit(wight, player));
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.WITHER), "no wither from the wight");
        helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "no slowness");
        helper.succeed();
    }

    /** Twenty raw fish tame Gollum, who then belongs to the one who fed him. */
    @GameTest(template = EMPTY)
    public static void gollumIsTamedByFish(GameTestHelper helper) {
        LotrNpc gollum = spawn(helper, "gollum");
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.COD, 64));
        for (int i = 0; i < 20; i++) {
            gollum.behaviours().forEach(b -> b.interact(gollum, player, InteractionHand.MAIN_HAND));
        }
        helper.assertTrue(gollum.isOwnedBy(player), "Gollum not tamed by 20 fish");
        helper.succeed();
    }

    /** A troll left in the sun burns, then turns to stone and stands still. */
    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void trollsTurnToStoneInSunlight(GameTestHelper helper) {
        helper.getLevel().setDayTime(6000);
        LotrNpc troll = spawn(helper, "troll");
        troll.setPos(troll.getX(), helper.getLevel().getMaxBuildHeight() - 10, troll.getZ());
        troll.setNoGravity(true);
        troll.setPersistenceRequired(); // no player near: it would despawn before its first tick
        troll.setState("burnTime", 2);
        // entities tick only in entity-ticking chunks; the 1-block template may sit on a chunk's edge
        ThrownTests.inLoadedArea(helper, 1, 1, () -> helper.succeedWhen(() -> {
            helper.assertTrue(troll.state("is.LOTREntityStoneTroll") > 0, "the troll did not turn to stone (burn "
                    + troll.state("burnTime") + ", day " + troll.level().isDay() + ", sky "
                    + troll.level().canSeeSky(troll.blockPosition()) + ", rain " + troll.level().isRaining()
                    + ", behaviours " + troll.behaviours().size() + ")");
            helper.assertTrue(troll.isNoAi(), "a stone troll still thinks");
        }));
    }
}
