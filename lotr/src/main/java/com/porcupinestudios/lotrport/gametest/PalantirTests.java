package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.palantir.Gazes;
import com.porcupinestudios.lotrport.palantir.Palantiri;
import com.porcupinestudios.lotrport.palantir.Vision;
import com.porcupinestudios.lotrport.palantir.WillBattle;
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
            helper.assertTrue(Gazes.start(gazer, Gazes.Target.player(seen.getUUID())), "couldn't gaze");
            Vision vague = Gazes.visionNow(gazer).orElseThrow();
            helper.assertTrue(!vague.clear(), "a player without a stone was seen clearly");
            helper.assertTrue(vague.figures().stream().allMatch(f -> f.name().isEmpty() && f.detail().isEmpty()),
                    "a vague vision carried names");

            seen.setItemInHand(InteractionHand.MAIN_HAND, Palantiri.stack(ANOR));
            Vision clear = Gazes.visionNow(gazer).orElseThrow();
            helper.assertTrue(clear.clear() && clear.clarity() >= 0.99f, "a stone-bearer wasn't seen clearly");
            helper.assertTrue(named(clear, seen), "the clear vision didn't name the one seen");
            helper.assertTrue(clear.size() > vague.size(), "the clear vision isn't finer than the vague one");
        } finally {
            Gazes.resetForTest(gazer);
            Gazes.resetForTest(seen);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void resistingStartsABattleOfWills(GameTestHelper helper) {
        ServerPlayer attacker = withStone(helper, QUIET);
        ServerPlayer defender = withStone(helper, ANOR);
        try {
            Gazes.start(attacker, Gazes.Target.player(defender.getUUID()));
            helper.assertTrue(!Gazes.inBattle(attacker), "a battle began before anyone resisted");
            Gazes.use(defender, defender.getMainHandItem()); // takes up the stone against the gaze
            helper.assertTrue(Gazes.inBattle(attacker) && Gazes.inBattle(defender), "resisting began no battle");
            helper.assertTrue(Gazes.lead(attacker).orElseThrow() == 0.0, "the battle didn't start even");

            Gazes.settleForTest(defender, WillBattle.Side.DEFENDER);
            helper.assertTrue(!Gazes.inBattle(defender), "the battle didn't end");
            helper.assertTrue(Gazes.cooldown(attacker) > 0, "the loser can gaze again at once");
            helper.assertTrue(attacker.hasEffect(MobEffects.DARKNESS), "the loser wasn't hurt (loser_effects)");
            helper.assertTrue(!Gazes.start(attacker, Gazes.Target.player(defender.getUUID())),
                    "the loser could gaze during the cooldown");
            attacker.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); // even without a stone...
            Vision won = Gazes.visionNow(defender).orElseThrow();
            helper.assertTrue(won.clear() && named(won, attacker), "the winner doesn't see the loser clearly");
        } finally {
            Gazes.resetForTest(attacker);
            Gazes.resetForTest(defender);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theEyeCanBeBeaten(GameTestHelper helper) {
        ServerPlayer gazer = withStone(helper, QUIET);
        ServerPlayer seen = withStone(helper, null);
        try {
            Gazes.start(gazer, Gazes.Target.player(seen.getUUID()));
            Gazes.seizeByEyeForTest(gazer);
            helper.assertTrue(Gazes.inBattle(gazer), "the Eye seized nothing");
            Gazes.settleForTest(gazer, WillBattle.Side.DEFENDER);
            helper.assertTrue(Gazes.cooldown(gazer) == 0, "beating the Eye was punished");
            Vision v = Gazes.visionNow(gazer).orElseThrow();
            helper.assertTrue(v.clear(), "beating the Eye didn't make visions clear");

            Gazes.seizeByEyeForTest(gazer);
            Gazes.settleForTest(gazer, WillBattle.Side.ATTACKER);
            helper.assertTrue(Gazes.cooldown(gazer) > 0 && Gazes.visionNow(gazer).isEmpty(),
                    "losing to the Eye didn't cast the gazer out");
        } finally {
            Gazes.resetForTest(gazer);
            Gazes.resetForTest(seen);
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
