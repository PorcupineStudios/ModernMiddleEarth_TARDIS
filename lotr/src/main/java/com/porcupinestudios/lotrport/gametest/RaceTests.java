package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.player.Races;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Player races: the shipped races load, a race's size and reach go on the player and come off again, elves fit under
 * two-block ceilings, women get their race's female skin, and races carry their climate.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RaceTests {
    private RaceTests() {}

    @GameTest(template = "empty")
    public static void hobbitIsSmallWithShortReach(GameTestHelper helper) {
        helper.assertTrue(Races.all().size() >= 6, "player_race files missing: " + Races.all().keySet());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        double reach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        player.setData(LotrRegistries.RACE, "lotr_port:hobbit");
        Races.apply(player);
        helper.assertTrue(Math.abs(player.getScale() - 0.667f) < 0.01f, "hobbit scale " + player.getScale());
        helper.assertTrue(player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) < reach, "reach not shorter");
        helper.assertTrue(player.getEyeHeight() < 1.2f, "eye height " + player.getEyeHeight());
        helper.assertTrue(Races.settlerFactor(player.getUUID(), "hobbit") > 1.0, "no settler bias for hobbits");
        helper.assertTrue(Races.settlerFactor(player.getUUID(), "orc") == 1.0, "settler bias for orcs");
        helper.assertTrue(player.getDimensions(net.minecraft.world.entity.Pose.CROUCHING).height() < 1f,
                "crouch check sees a full-height hobbit: it would crawl in 1-block gaps");
        player.setPose(net.minecraft.world.entity.Pose.CROUCHING);
        player.refreshDimensions();
        helper.assertTrue(player.getBbHeight() < 1f, "crouching hobbit " + player.getBbHeight() + " tall: no 1-block gaps");
        player.setPose(net.minecraft.world.entity.Pose.STANDING);
        var tunes = com.porcupinestudios.lotrport.player.RaceTunes.get(helper.getLevel().getServer());
        tunes.set(LotrPort.id("hobbit"), new com.porcupinestudios.lotrport.player.RaceTunes.Tune(0.5, -2, -2, 4, 0, 2));
        Races.apply(player); // an admin's tune wins over the file
        helper.assertTrue(Math.abs(player.getScale() - 0.5f) < 0.01f, "tuned hobbit scale " + player.getScale());
        helper.assertTrue(player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) == reach - 2, "tuned reach");
        helper.assertTrue(player.getMaxHealth() == 24f, "tuned health " + player.getMaxHealth());
        helper.assertTrue(Races.hunger(player) == 2f, "tuned hunger");
        tunes.set(LotrPort.id("hobbit"), null);
        player.setData(LotrRegistries.RACE, "lotr_port:man");
        Races.apply(player); // switching race removes the hobbit's modifiers
        helper.assertTrue(player.getScale() == 1f, "man scale " + player.getScale());
        player.setData(LotrRegistries.RACE_SCALE, 2f);
        Races.apply(player); // an operator's size wins over the race's
        helper.assertTrue(player.getScale() == 2f, "operator size " + player.getScale());
        player.setData(LotrRegistries.RACE_SCALE, 0f);
        Races.apply(player);
        helper.assertTrue(player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) == reach, "reach not restored");
        helper.succeed();
    }

    /**
     * Every race wears the player's own skin converted to its body: hobbits, Men, Dwarves and Elves as they are, Orcs,
     * Uruks and Goblins made orcish or goblin-like (2026-11-26; Orcs used to keep LOTR's orc skins).
     */
    @GameTest(template = "empty")
    public static void ownSkinIsSyncedPerRace(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        for (String race : java.util.List.of("hobbit", "man", "dwarf", "elf", "orc", "uruk", "goblin")) {
            player.setData(LotrRegistries.RACE, "lotr_port:" + race);
            Races.Skin skin = Races.skinOf(player);
            helper.assertTrue(skin.ownSkin(), race + " doesn't draw the player's own skin");
            helper.assertTrue(skin.skin().isPresent(), race + " has no fallback skin");
            helper.assertTrue(!skin.model().isEmpty(), race + " has no body");
        }
        player.setData(LotrRegistries.RACE, "lotr_port:orc");
        helper.assertTrue(Races.skinOf(player).model().equals("orc"), "orcs aren't on the orc body");
        player.setData(LotrRegistries.RACE, "lotr_port:uruk");
        helper.assertTrue(Races.skinOf(player).model().equals("uruk"), "Uruks aren't on the Uruk body");
        helper.succeed();
    }

    /** Elves are drawn taller than Men but their standing hitbox is capped at a Man's (2026-12-01). */
    @GameTest(template = "empty")
    public static void elvesFitUnderTwoBlocks(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setData(LotrRegistries.RACE, "lotr_port:elf");
        Races.apply(player);
        helper.assertTrue(player.getScale() > 1.0f, "elves are no longer tall: " + player.getScale());
        helper.assertTrue(player.getBbHeight() <= 1.8001f, "elf hitbox " + player.getBbHeight() + " tall");
        helper.assertTrue(player.getEyeHeight() > 1.62f, "elf eyes lowered to " + player.getEyeHeight());
        helper.assertTrue(player.getDimensions(net.minecraft.world.entity.Pose.STANDING).height() <= 1.8001f,
                "vanilla's stand-or-crouch check sees a tall elf");
        player.setData(LotrRegistries.RACE, "lotr_port:man");
        Races.apply(player);
        helper.assertTrue(Math.abs(player.getBbHeight() - 1.8f) < 0.001f, "man height " + player.getBbHeight());
        helper.succeed();
    }

    /** A woman's body: the race's female skin as the fallback, and the flag synced (2026-12-01). */
    @GameTest(template = "empty")
    public static void womenGetTheFemaleSkin(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setData(LotrRegistries.RACE, "lotr_port:dwarf");
        helper.assertTrue(!Races.skinOf(player).female(), "men by default");
        Races.setFemale(player, true);
        Races.Skin skin = Races.skinOf(player);
        helper.assertTrue(skin.female(), "not synced as a woman");
        helper.assertTrue(skin.skin().map(r -> r.getPath().contains("dwarf_female")).orElse(false),
                "dwarf women fall back to " + skin.skin());
        player.setData(LotrRegistries.RACE, "lotr_port:orc"); // no female_skin: the race's own
        helper.assertTrue(Races.skinOf(player).skin().map(r -> r.getPath().contains("orc")).orElse(false),
                "orc women fall back to the orc skin");
        helper.succeed();
    }

    /** Races carry a climate from their files, and an admin's tune of it wins (2026-12-01). */
    @GameTest(template = "empty")
    public static void racesCarryTheirClimate(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(Races.climate(player).isEmpty(), "a climate without a race");
        player.setData(LotrRegistries.RACE, "lotr_port:elf");
        Races.Climate elf = Races.climate(player).orElseThrow();
        player.setData(LotrRegistries.RACE, "lotr_port:hobbit");
        Races.Climate hobbit = Races.climate(player).orElseThrow();
        helper.assertTrue(elf.coldEdge(0) < hobbit.coldEdge(0), "elves don't bear the cold better than hobbits");
        helper.assertTrue(Races.all().get(LotrPort.id("hobbit")).hunger() > 1.0, "hobbits aren't hungrier");
        var tunes = com.porcupinestudios.lotrport.player.RaceTunes.get(helper.getLevel().getServer());
        var tune = new com.porcupinestudios.lotrport.player.RaceTunes.Tune(0.667, -1, -0.75, 0, 0, 1.25,
                java.util.Optional.of(hobbit)).with("insulation", 20);
        tunes.set(LotrPort.id("hobbit"), tune);
        helper.assertTrue(Races.climate(player).orElseThrow().insulation() == 20f, "the tuned insulation");
        tunes.set(LotrPort.id("hobbit"), null);
        helper.assertTrue(Races.climate(player).orElseThrow().insulation() == hobbit.insulation(), "tune not cleared");
        helper.assertTrue(!com.porcupinestudios.lotrport.LotrConfig.RACE_SPAWN_AT_HOME.get(),
                "choosing a race teleports players home again");
        helper.succeed();
    }
}
