package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.player.LotrRaces;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.ringbearer.api.race.Climate;
import com.porcupinestudios.ringbearer.api.race.Disguise;
import com.porcupinestudios.ringbearer.api.race.Disguises;
import com.porcupinestudios.ringbearer.api.race.RaceDiscovery;
import com.porcupinestudios.ringbearer.api.race.RaceLook;
import com.porcupinestudios.ringbearer.api.race.RaceTunes;
import com.porcupinestudios.ringbearer.api.race.Races;
import java.util.Optional;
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
        helper.assertTrue(Races.all().size() >= 6, "race files missing: " + Races.all().keySet());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        double reach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        player.setData(Races.RACE, "lotr_port:hobbit");
        Races.apply(player);
        helper.assertTrue(Math.abs(player.getScale() - 0.667f) < 0.01f, "hobbit scale " + player.getScale());
        helper.assertTrue(player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) < reach, "reach not shorter");
        helper.assertTrue(player.getEyeHeight() < 1.2f, "eye height " + player.getEyeHeight());
        helper.assertTrue(LotrRaces.settlerFactor(player.getUUID(), "hobbit") > 1.0, "no settler bias for hobbits");
        helper.assertTrue(LotrRaces.settlerFactor(player.getUUID(), "orc") == 1.0, "settler bias for orcs");
        helper.assertTrue(player.getDimensions(net.minecraft.world.entity.Pose.CROUCHING).height() < 1f,
                "crouch check sees a full-height hobbit: it would crawl in 1-block gaps");
        player.setPose(net.minecraft.world.entity.Pose.CROUCHING);
        player.refreshDimensions();
        helper.assertTrue(player.getBbHeight() < 1f, "crouching hobbit " + player.getBbHeight() + " tall: no 1-block gaps");
        player.setPose(net.minecraft.world.entity.Pose.STANDING);
        var tunes = RaceTunes.get(helper.getLevel().getServer());
        tunes.set(LotrPort.id("hobbit"), new RaceTunes.Tune(0.5, -2, -2, 4, 0, 2));
        Races.apply(player); // an admin's tune wins over the file
        helper.assertTrue(Math.abs(player.getScale() - 0.5f) < 0.01f, "tuned hobbit scale " + player.getScale());
        helper.assertTrue(player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE) == reach - 2, "tuned reach");
        helper.assertTrue(player.getMaxHealth() == 24f, "tuned health " + player.getMaxHealth());
        helper.assertTrue(Races.hunger(player) == 2f, "tuned hunger");
        tunes.set(LotrPort.id("hobbit"), null);
        player.setData(Races.RACE, "lotr_port:man");
        Races.apply(player); // switching race removes the hobbit's modifiers
        helper.assertTrue(player.getScale() == 1f, "man scale " + player.getScale());
        player.setData(Races.SCALE, 2f);
        Races.apply(player); // an operator's size wins over the race's
        helper.assertTrue(player.getScale() == 2f, "operator size " + player.getScale());
        player.setData(Races.SCALE, 0f);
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
            player.setData(Races.RACE, "lotr_port:" + race);
            RaceLook skin = Races.look(player);
            helper.assertTrue(skin.ownSkin(), race + " doesn't draw the player's own skin");
            helper.assertTrue(skin.skin().isPresent(), race + " has no fallback skin");
            helper.assertTrue(!skin.model().isEmpty(), race + " has no body");
        }
        player.setData(Races.RACE, "lotr_port:orc");
        helper.assertTrue(Races.look(player).model().equals(Optional.of(LotrPort.id("orc"))), "orcs aren't on the orc body");
        player.setData(Races.RACE, "lotr_port:uruk");
        helper.assertTrue(Races.look(player).model().equals(Optional.of(LotrPort.id("uruk"))), "Uruks aren't on the Uruk body");
        helper.succeed();
    }

    /** Elves are drawn taller than Men but their standing hitbox is capped at a Man's (2026-12-01). */
    @GameTest(template = "empty")
    public static void elvesFitUnderTwoBlocks(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setData(Races.RACE, "lotr_port:elf");
        Races.apply(player);
        helper.assertTrue(player.getScale() > 1.0f, "elves are no longer tall: " + player.getScale());
        helper.assertTrue(player.getBbHeight() <= 1.8001f, "elf hitbox " + player.getBbHeight() + " tall");
        helper.assertTrue(player.getEyeHeight() > 1.62f, "elf eyes lowered to " + player.getEyeHeight());
        helper.assertTrue(player.getDimensions(net.minecraft.world.entity.Pose.STANDING).height() <= 1.8001f,
                "vanilla's stand-or-crouch check sees a tall elf");
        player.setData(Races.RACE, "lotr_port:man");
        Races.apply(player);
        helper.assertTrue(Math.abs(player.getBbHeight() - 1.8f) < 0.001f, "man height " + player.getBbHeight());
        helper.succeed();
    }

    /** A woman's body: the race's female skin as the fallback, and the flag synced (2026-12-01). */
    @GameTest(template = "empty")
    public static void womenGetTheFemaleSkin(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setData(Races.RACE, "lotr_port:dwarf");
        helper.assertTrue(!Races.look(player).female(), "men by default");
        Races.setFemale(player, true);
        RaceLook skin = Races.look(player);
        helper.assertTrue(skin.female(), "not synced as a woman");
        helper.assertTrue(skin.skin().map(r -> r.getPath().contains("dwarf_female")).orElse(false),
                "dwarf women fall back to " + skin.skin());
        player.setData(Races.RACE, "lotr_port:orc"); // no female_skin: the race's own
        helper.assertTrue(Races.look(player).skin().map(r -> r.getPath().contains("orc")).orElse(false),
                "orc women fall back to the orc skin");
        helper.succeed();
    }

    /** Races carry a climate from their files, and an admin's tune of it wins (2026-12-01). */
    @GameTest(template = "empty")
    public static void racesCarryTheirClimate(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(Races.climate(player).isEmpty(), "a climate without a race");
        player.setData(Races.RACE, "lotr_port:elf");
        Climate elf = Races.climate(player).orElseThrow();
        player.setData(Races.RACE, "lotr_port:hobbit");
        Climate hobbit = Races.climate(player).orElseThrow();
        helper.assertTrue(elf.coldEdge(0) < hobbit.coldEdge(0), "elves don't bear the cold better than hobbits");
        helper.assertTrue(Races.all().get(LotrPort.id("hobbit")).hunger() > 1.0, "hobbits aren't hungrier");
        var tunes = RaceTunes.get(helper.getLevel().getServer());
        var tune = new RaceTunes.Tune(0.667, -1, -0.75, 0, 0, 1.25,
                Optional.of(hobbit)).with("insulation", 20);
        tunes.set(LotrPort.id("hobbit"), tune);
        helper.assertTrue(Races.climate(player).orElseThrow().insulation() == 20f, "the tuned insulation");
        tunes.set(LotrPort.id("hobbit"), null);
        helper.assertTrue(Races.climate(player).orElseThrow().insulation() == hobbit.insulation(), "tune not cleared");
        helper.assertTrue(!com.porcupinestudios.lotrport.LotrConfig.RACE_SPAWN_AT_HOME.get(),
                "choosing a race teleports players home again");
        helper.succeed();
    }

    /** A disguise changes body and size but not what the player can do, and comes off again (2026-12-22). */
    @GameTest(template = "empty")
    public static void disguisesOnlyChangeTheLook(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ServerPlayer viewer = helper.makeMockServerPlayerInLevel();
        var source = LotrPort.id("test");
        Races.set(player, LotrPort.id("dwarf"));
        float health = player.getMaxHealth();
        float size = player.getScale();
        helper.assertTrue(Disguises.put(player, Disguise.as(source, LotrPort.id("hobbit"))), "no hobbit disguise");
        helper.assertTrue(Races.of(player).equals(Optional.of(LotrPort.id("dwarf"))), "the real race changed");
        helper.assertTrue(Races.look(player).model().equals(Optional.of(LotrPort.id("hobbit"))),
                "doesn't look like a hobbit: " + Races.look(player));
        helper.assertTrue(Math.abs(player.getScale() - 0.667f) < 0.01f, "not hobbit-sized: " + player.getScale());
        helper.assertTrue(player.getMaxHealth() == health, "a disguise changed the player's health");
        Disguises.put(player, Disguise.as(source, LotrPort.id("elf")).sized(1.5f));
        helper.assertTrue(Math.abs(player.getScale() - 1.5f) < 0.01f, "the size asked for: " + player.getScale());
        helper.assertTrue(Math.abs(player.getBbHeight() - 2.7f) < 0.01f, "hitbox " + player.getBbHeight());
        Disguises.seer((v, p) -> v == viewer && p == player);
        helper.assertTrue(Races.lookFor(viewer, player).model().equals(Optional.of(LotrPort.id("dwarf"))),
                "a seer is fooled");
        helper.assertTrue(!Disguises.put(player, Disguise.as(source, LotrPort.id("nobody"))), "an unknown race");
        helper.assertTrue(!Disguises.remove(player, LotrPort.id("other")), "another source took the disguise off");
        helper.assertTrue(Disguises.remove(player, source), "the disguise won't come off");
        helper.assertTrue(player.getScale() == size, "size not restored: " + player.getScale());
        helper.assertTrue(Races.look(player).model().equals(Optional.of(LotrPort.id("dwarf"))), "look not restored");
        helper.succeed();
    }

    /** Players know their own race and those they have learnt of (2026-12-22). */
    @GameTest(template = "empty")
    public static void racesAreDiscovered(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Races.set(player, LotrPort.id("man"));
        helper.assertTrue(RaceDiscovery.knows(player, LotrPort.id("man")), "a Man doesn't know Men");
        helper.assertTrue(!RaceDiscovery.knows(player, LotrPort.id("uruk")), "knows Uruks already");
        helper.assertTrue(RaceDiscovery.discover(player, LotrPort.id("uruk")), "couldn't learn of Uruks");
        helper.assertTrue(!RaceDiscovery.discover(player, LotrPort.id("uruk")), "learnt of Uruks twice");
        helper.assertTrue(RaceDiscovery.known(player).contains(LotrPort.id("uruk")), "Uruks aren't known");
        var at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 2, 2.5));
        var npc = com.porcupinestudios.lotrport.npc.LotrNpc.spawn(helper.getLevel(), LotrPort.id("goblin"), at.x, at.y,
                at.z).orElseThrow();
        helper.assertTrue(RaceDiscovery.raceOf(npc).equals(Optional.of(LotrPort.id("goblin"))),
                "a goblin's race: " + RaceDiscovery.raceOf(npc));
        npc.discard();
        helper.succeed();
    }

    /** A player saved before races moved to the API keeps their race, body and size (2026-12-22). */
    @GameTest(template = "empty")
    public static void oldSavesKeepTheirRace(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setData(LotrRegistries.OLD_RACE, "lotr_port:dwarf");
        player.setData(LotrRegistries.OLD_RACE_FEMALE, true);
        player.setData(LotrRegistries.OLD_RACE_SCALE, 1.2f);
        LotrRaces.takeOver(player);
        helper.assertTrue(Races.of(player).equals(Optional.of(LotrPort.id("dwarf"))) && Races.female(player)
                && player.getData(Races.SCALE) == 1.2f, "the old race was lost");
        Races.set(player, null);
        LotrRaces.takeOver(player);
        helper.assertTrue(Races.of(player).isEmpty(), "a cleared race came back");
        helper.succeed();
    }
}
