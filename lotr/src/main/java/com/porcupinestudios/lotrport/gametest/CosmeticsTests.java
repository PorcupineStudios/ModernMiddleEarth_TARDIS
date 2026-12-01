package com.porcupinestudios.lotrport.gametest;

import com.google.gson.JsonObject;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.content.LotrComponents;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.progress.Cosmetics;
import com.porcupinestudios.lotrport.progress.ShieldMenu;
import com.porcupinestudios.lotrport.progress.Titles;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.lotrport.social.Fellowships;
import com.porcupinestudios.lotrport.social.Social;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The LOTR menu's screens, server side: shields (alignment, achievement and exclusive rules, wearing one, stamping a
 * design on a real shield), capes (rules from {@code cape_unlock}), titles worn in a colour, and fellowships (create,
 * invite, accept, who may do what, PvP among members).
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("deprecation") // makeMockServerPlayerInLevel, as the other tests use
public final class CosmeticsTests {
    private CosmeticsTests() {}

    @GameTest(template = "empty")
    public static void shieldsNeedTheirAlignmentOrAchievements(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        JsonObject bree = Cosmetics.shield("alignment_bree").orElseThrow();
        ResourceLocation faction = ResourceLocation.parse(bree.get("faction").getAsString());
        Alignment.set(p, faction, 999);
        helper.assertTrue(!Cosmetics.shieldUnlocked(p, bree), "Bree's shield is open below 1000 alignment");
        helper.assertTrue(!Cosmetics.wear(p, "alignment_bree"), "a locked shield was worn");
        Alignment.set(p, faction, 1000);
        helper.assertTrue(Cosmetics.shieldUnlocked(p, bree), "Bree's shield is shut at 1000 alignment");
        helper.assertTrue(Cosmetics.wear(p, "alignment_bree") && Cosmetics.worn(p).equals("alignment_bree"),
                "an unlocked shield couldn't be worn");
        // the achievement shields come from data (shield_unlock), a new player has none of them
        helper.assertTrue(Cosmetics.unlockRule("achievement_bronze").flatMap(Cosmetics.ShieldUnlock::achievements)
                .orElse(0) == 25, "the bronze shield's rule didn't load");
        JsonObject bronze = Cosmetics.shield("achievement_bronze").orElseThrow();
        helper.assertTrue(!Cosmetics.shieldUnlocked(p, bronze), "the bronze shield is open with no achievements");
        JsonObject contest = Cosmetics.shield("elven_contest").orElseThrow();
        helper.assertTrue(Cosmetics.shieldUnlocked(p, contest) == p.hasPermissions(2),
                "an exclusive shield isn't for operators only");
        helper.assertTrue(Cosmetics.entries(p).stream().anyMatch(e -> e.id().equals("alignment_bree")
                && e.unlocked()), "the shield screen doesn't list Bree's shield as unlocked");
        Cosmetics.wear(p, "");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aDesignIsStampedOnAShield(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        Alignment.set(p, LotrPort.id("bree"), 1000);
        ItemStack shield = new ItemStack(Items.SHIELD);
        helper.assertTrue(Cosmetics.stamp(p, shield, "alignment_bree")
                && "alignment_bree".equals(shield.get(LotrComponents.SHIELD_DESIGN.get())), "no design stamped");
        helper.assertTrue(!Cosmetics.stamp(p, shield, "achievement_mithril")
                && "alignment_bree".equals(shield.get(LotrComponents.SHIELD_DESIGN.get())),
                "a locked design was stamped");
        helper.assertTrue(!Cosmetics.stamp(p, new ItemStack(Items.IRON_SWORD), "alignment_bree"),
                "a sword took a shield design");
        helper.assertTrue(Cosmetics.stamp(p, shield, "") && shield.get(LotrComponents.SHIELD_DESIGN.get()) == null,
                "the design wasn't cleared");
        // the menu's slot takes only shields, one at a time
        ShieldMenu menu = new ShieldMenu(0, p.getInventory(), Cosmetics.entries(p));
        helper.assertTrue(menu.getSlot(0).mayPlace(new ItemStack(Items.SHIELD))
                && !menu.getSlot(0).mayPlace(new ItemStack(Items.IRON_SWORD)), "the slot takes the wrong items");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void capesFollowTheirRules(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(Cosmetics.capes().size() >= 26, "LOTR's capes didn't load");
        Alignment.set(p, LotrPort.id("gondor"), 0);
        helper.assertTrue(!Cosmetics.capeUnlocked(p, "gondor") && !Cosmetics.wearCape(p, "gondor"),
                "Gondor's cape is open at no alignment");
        Alignment.set(p, LotrPort.id("gondor"), 500);
        helper.assertTrue(Cosmetics.capeUnlocked(p, "gondor"), "Gondor's cape is shut at 500 alignment");
        helper.assertTrue(!Cosmetics.capeUnlocked(p, "tower_guard"), "the Tower Guard's cape is open at 500");
        helper.assertTrue(Cosmetics.wearCape(p, "gondor") && p.getData(LotrRegistries.CAPE).equals("gondor"),
                "an unlocked cape couldn't be worn");
        helper.assertTrue(Cosmetics.capeUnlocked(p, "gandalf") == p.hasPermissions(2),
                "Gandalf's cape isn't for operators only");
        helper.assertTrue(Cosmetics.capeEntries(p).stream().noneMatch(e -> e.id().equals("galadhrim_smith")),
                "a cape with no texture is listed");
        Cosmetics.wearCape(p, "");
        helper.assertTrue(p.getData(LotrRegistries.CAPE).isEmpty(), "the cape didn't come off");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void titlesAreWornInAColour(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(Titles.wear(p, "adventurer", "dark_aqua"), "a starter title couldn't be worn");
        helper.assertTrue(p.getData(LotrRegistries.TITLE_COLOR).equals("dark_aqua"), "the colour wasn't kept");
        helper.assertTrue(Titles.wear(p, "adventurer", "bold") && p.getData(LotrRegistries.TITLE_COLOR).isEmpty(),
                "a format that isn't a colour was kept");
        Alignment.set(p, LotrPort.id("angmar"), 0);
        helper.assertTrue(!Titles.wear(p, "ANGMAR_angmar", "red")
                && p.getData(LotrRegistries.TITLE).equals("adventurer"), "an unearned title was worn");
        Titles.wear(p, "", "");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fellowshipsFollowLotrRules(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Social social = Social.get(server);
        ServerPlayer leader = helper.makeMockServerPlayerInLevel();
        ServerPlayer member = helper.makeMockServerPlayerInLevel();
        ServerPlayer outsider = helper.makeMockServerPlayerInLevel();
        String name = "Company " + UUID.randomUUID().toString().substring(0, 6);
        helper.assertTrue(Fellowships.act(leader, Fellowships.Kind.CREATE, Optional.empty(), name).ok(),
                "couldn't create a fellowship");
        Social.Group g = social.groupsOf(leader.getUUID()).stream().filter(x -> x.name().equals(name)).findFirst()
                .orElseThrow();
        Optional<UUID> id = Optional.of(g.id());
        try {
            helper.assertTrue(g.preventPvp() && g.preventHiredFf() && g.showMap(), "LOTR's defaults aren't on");
            helper.assertTrue(!Fellowships.act(leader, Fellowships.Kind.CREATE, Optional.empty(), name + "2").ok(),
                    "a player with no achievements leads two fellowships");
            helper.assertTrue(!Fellowships.act(member, Fellowships.Kind.ACCEPT, id, "").ok(),
                    "joined without an invitation");
            social.put(social.group(g.id()).orElseThrow().withInvite(member.getUUID(), true));
            helper.assertTrue(Fellowships.act(member, Fellowships.Kind.ACCEPT, id, "").ok()
                    && social.group(g.id()).orElseThrow().has(member.getUUID()), "the invitation didn't work");
            helper.assertTrue(Fellowships.pvpPrevented(server, leader.getUUID(), member.getUUID())
                    && !Fellowships.pvpPrevented(server, leader.getUUID(), outsider.getUUID()),
                    "PvP prevention covers the wrong players");
            helper.assertTrue(!Fellowships.act(member, Fellowships.Kind.TOGGLE_PVP, id, "").ok(),
                    "a plain member changed a setting");
            helper.assertTrue(Fellowships.act(leader, Fellowships.Kind.GUIDE, id, member.getUUID().toString()).ok(),
                    "the leader couldn't make a guide");
            helper.assertTrue(Fellowships.act(member, Fellowships.Kind.TOGGLE_PVP, id, "").ok()
                    && !social.group(g.id()).orElseThrow().preventPvp()
                    && !Fellowships.pvpPrevented(server, leader.getUUID(), member.getUUID()),
                    "a guide couldn't switch PvP on");
            helper.assertTrue(!Fellowships.act(member, Fellowships.Kind.DISBAND, id, "").ok(),
                    "a guide disbanded the fellowship");
            helper.assertTrue(!Fellowships.act(leader, Fellowships.Kind.LEAVE, id, "").ok(),
                    "the leader left without handing over");
            helper.assertTrue(Fellowships.act(leader, Fellowships.Kind.TRANSFER, id, member.getUUID().toString()).ok()
                    && social.group(g.id()).orElseThrow().leader().equals(member.getUUID()),
                    "the fellowship wasn't handed over");
            helper.assertTrue(Fellowships.act(leader, Fellowships.Kind.LEAVE, id, "").ok()
                    && !social.group(g.id()).orElseThrow().has(leader.getUUID()), "the old leader couldn't leave");
            helper.assertTrue(Fellowships.act(member, Fellowships.Kind.DISBAND, id, "").ok()
                    && social.group(g.id()).isEmpty(), "the new leader couldn't disband");
        } finally {
            social.remove(g.id());
        }
        helper.succeed();
    }
}
