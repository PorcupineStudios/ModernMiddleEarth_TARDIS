package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.palantir.PalantirArt;
import com.porcupinestudios.lotrport.palantir.Palantiri;
import com.porcupinestudios.ringbearer.api.scry.Scrying;
import com.porcupinestudios.ringbearer.api.scry.Vision;
import com.porcupinestudios.ringbearer.api.scry.WillBattle;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Palantíri (docs/plans/palantiri.md): a player without a stone is seen only vaguely (no names); one who carries a stone
 * is seen clearly; taking up your stone against a gaze starts a battle of wills, whose loser is cast out and must
 * wait while the winner sees them clearly; the Eye can seize a gaze and be beaten; crafted stones are stones of their
 * own.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("deprecation") // makeMockServerPlayerInLevel, as the other tests use
public final class PalantirTests {
    /** The Elostirion stone: never seized by the Eye (eye_chance 0), so tests aren't interrupted by chance. */
    private static final ResourceLocation QUIET = LotrPort.id("elostirion");
    private static final ResourceLocation ANOR = LotrPort.id("minas_anor");

    private PalantirTests() {}

    private static ServerPlayer withStone(GameTestHelper helper, ResourceLocation stone) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(8, 2, 8)));
        if (stone != null) {
            p.setItemInHand(InteractionHand.MAIN_HAND, Palantiri.stack(stone));
        }
        return p;
    }

    private static boolean named(Vision v, ServerPlayer p) {
        String name = p.getDisplayName().getString();
        return v.figures().stream().anyMatch(f -> f.name().equals(name));
    }

    @GameTest(template = "empty")
    public static void seenVaguelyUnlessTheyCarryAStone(GameTestHelper helper) {
        ServerPlayer gazer = withStone(helper, QUIET);
        ServerPlayer seen = withStone(helper, null);
        try {
            helper.assertTrue(Scrying.start(gazer, PalantirArt.ID, Scrying.Target.player(seen.getUUID())), "couldn't gaze");
            Vision vague = Scrying.visionNow(gazer).orElseThrow();
            helper.assertTrue(!vague.clear(), "a player without a stone was seen clearly");
            helper.assertTrue(vague.figures().stream().allMatch(f -> f.name().isEmpty() && f.detail().isEmpty()),
                    "a vague vision carried names");

            seen.setItemInHand(InteractionHand.MAIN_HAND, Palantiri.stack(ANOR));
            Vision clear = Scrying.visionNow(gazer).orElseThrow();
            helper.assertTrue(clear.clear() && clear.clarity() >= 0.99f, "a stone-bearer wasn't seen clearly");
            helper.assertTrue(named(clear, seen), "the clear vision didn't name the one seen");
            helper.assertTrue(clear.size() > vague.size(), "the clear vision isn't finer than the vague one");
        } finally {
            Scrying.resetForTest(gazer);
            Scrying.resetForTest(seen);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void resistingStartsABattleOfWills(GameTestHelper helper) {
        ServerPlayer attacker = withStone(helper, QUIET);
        ServerPlayer defender = withStone(helper, ANOR);
        try {
            Scrying.start(attacker, PalantirArt.ID, Scrying.Target.player(defender.getUUID()));
            helper.assertTrue(!Scrying.inBattle(attacker), "a battle began before anyone resisted");
            Scrying.use(defender, PalantirArt.INSTANCE); // takes up the stone against the gaze
            helper.assertTrue(Scrying.inBattle(attacker) && Scrying.inBattle(defender), "resisting began no battle");
            helper.assertTrue(Scrying.lead(attacker).orElseThrow() == 0.0, "the battle didn't start even");

            Scrying.settleForTest(defender, WillBattle.Side.DEFENDER);
            helper.assertTrue(!Scrying.inBattle(defender), "the battle didn't end");
            helper.assertTrue(Scrying.cooldown(attacker) > 0, "the loser can gaze again at once");
            helper.assertTrue(attacker.hasEffect(MobEffects.DARKNESS), "the loser wasn't hurt (loser_effects)");
            helper.assertTrue(!Scrying.start(attacker, PalantirArt.ID, Scrying.Target.player(defender.getUUID())),
                    "the loser could gaze during the cooldown");
            attacker.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); // even without a stone...
            Vision won = Scrying.visionNow(defender).orElseThrow();
            helper.assertTrue(won.clear() && named(won, attacker), "the winner doesn't see the loser clearly");
        } finally {
            Scrying.resetForTest(attacker);
            Scrying.resetForTest(defender);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theEyeCanBeBeaten(GameTestHelper helper) {
        ServerPlayer gazer = withStone(helper, QUIET);
        ServerPlayer seen = withStone(helper, null);
        try {
            Scrying.start(gazer, PalantirArt.ID, Scrying.Target.player(seen.getUUID()));
            Scrying.seizeForTest(gazer, PalantirArt.eye());
            helper.assertTrue(Scrying.inBattle(gazer), "the Eye seized nothing");
            Scrying.settleForTest(gazer, WillBattle.Side.DEFENDER);
            helper.assertTrue(Scrying.cooldown(gazer) == 0, "beating the Eye was punished");
            Vision v = Scrying.visionNow(gazer).orElseThrow();
            helper.assertTrue(v.clear(), "beating the Eye didn't make visions clear");

            Scrying.seizeForTest(gazer, PalantirArt.eye());
            Scrying.settleForTest(gazer, WillBattle.Side.ATTACKER);
            helper.assertTrue(Scrying.cooldown(gazer) > 0 && Scrying.visionNow(gazer).isEmpty(),
                    "losing to the Eye didn't cast the gazer out");
        } finally {
            Scrying.resetForTest(gazer);
            Scrying.resetForTest(seen);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void craftedStonesAreStonesOfTheirOwn(GameTestHelper helper) {
        ServerPlayer maker = withStone(helper, null);
        ItemStack one = new ItemStack(Palantiri.PALANTIR.get());
        ItemStack two = new ItemStack(Palantiri.PALANTIR.get());
        ResourceLocation a = Palantiri.bind(maker, one);
        ResourceLocation b = Palantiri.bind(maker, two);
        helper.assertTrue(Palantiri.isMade(a) && Palantiri.isMade(b) && !a.equals(b),
                "crafted stones aren't each their own");
        helper.assertTrue(Palantiri.bind(maker, one).equals(a), "binding again changed the stone");
        helper.assertTrue(one.getHoverName().getString().contains(maker.getGameProfile().getName()),
                "a crafted stone isn't named after its maker");
        helper.assertTrue(Palantiri.def(a).will() == Palantiri.settings().crafted().will(),
                "a crafted stone doesn't use the crafted will");
        helper.assertTrue(Palantiri.stones().size() == 7, "there aren't seven stones in data: "
                + Palantiri.stones().size());
        helper.assertTrue(Palantiri.isMade(a) && !Palantiri.isMade(QUIET), "one of the seven counts as crafted");
        helper.succeed();
    }
}
