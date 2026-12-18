package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.content.LotrItems;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.quest.GreyWanderer;
import com.porcupinestudios.lotrport.quest.WelcomeQuest;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Grey Wanderer's welcome quest (quest/GreyWanderer) and the pouches' undyed colour. */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GreyWandererTests {
    private GreyWandererTests() {}

    private static int count(ServerPlayer p, String id) {
        Item item = BuiltInRegistries.ITEM.get(LotrPort.id(id));
        int n = 0;
        for (var s : p.getInventory().items) {
            if (s.is(item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    /** Talking him through the quest gives one Red Book, then three small pouches, and finishes it. */
    @GameTest(template = "empty")
    public static void welcomeQuestGivesTheRedBookAndThreePouches(GameTestHelper helper) {
        ServerPlayer p = (ServerPlayer) helper.makeMockServerPlayerInLevel();
        GreyWanderer.reset(p);
        Vec3 at = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
        LotrNpc gandalf = LotrNpc.spawn(helper.getLevel(), LotrPort.id("gandalf"), at.x, at.y, at.z).orElseThrow();
        gandalf.setNoAi(true);
        helper.assertTrue(GreyWanderer.talk(gandalf, p), "he has nothing to say to a new player");
        helper.assertTrue(GreyWanderer.talk(gandalf, p), "the second talk isn't part of the quest");
        helper.assertTrue(count(p, "red_book") == 1, "no Red Book after the second talk");
        helper.assertTrue(GreyWanderer.state(p).stage() == GreyWanderer.READ_BOOK, "he isn't waiting for the book");
        GreyWanderer.talk(gandalf, p);
        helper.assertTrue(GreyWanderer.state(p).stage() == GreyWanderer.READ_BOOK,
                "talking moved on before the book was opened");
        GreyWanderer.openedBook(p);
        helper.assertTrue(GreyWanderer.state(p).stage() == GreyWanderer.BOOK_READ, "opening the book didn't count");
        for (int i = 0; i < 20 && !GreyWanderer.state(p).done(); i++) {
            GreyWanderer.talk(gandalf, p);
        }
        helper.assertTrue(GreyWanderer.state(p).done(), "the quest never finished");
        helper.assertTrue(count(p, "small_pouch") == 3, count(p, "small_pouch") + " small pouches, not 3");
        helper.assertTrue(count(p, "red_book") == 1, "more than one Red Book");
        helper.assertTrue(!GreyWanderer.talk(gandalf, p), "the quest goes on after it was done");
        helper.assertTrue(count(p, "small_pouch") == 3, "he gave pouches again");
        gandalf.discard();
        helper.succeed();
    }

    /** He comes after the first spawn's delay, not again while he's here, and 10 minutes after he left. */
    @GameTest(template = "empty")
    public static void wandererComesFirstThenReturnsUntilDone(GameTestHelper helper) {
        ServerPlayer p = (ServerPlayer) helper.makeMockServerPlayerInLevel();
        GreyWanderer.reset(p);
        GreyWanderer.Settings d = GreyWanderer.Settings.DEFAULT;
        helper.assertTrue(d.returnTicks() == 12000, "he comes back after " + d.returnTicks() + " ticks, not 10 min");
        var s = new GreyWanderer.Settings(d.npc(), List.of(), d.firstDelayTicks(), d.returnTicks(), d.minDistance(),
                d.maxDistance(), d.speech(), d.bookGifts(), d.pouchGifts());
        AtomicInteger arrivals = new AtomicInteger();
        LotrNpc[] last = new LotrNpc[1];
        Vec3 at = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
        java.util.function.Function<ServerPlayer, Optional<LotrNpc>> arrive = pl -> {
            arrivals.incrementAndGet();
            last[0] = LotrNpc.spawn(helper.getLevel(), d.npc(), at.x, at.y, at.z).orElseThrow();
            last[0].setNoAi(true);
            return Optional.of(last[0]);
        };
        long now = helper.getLevel().getServer().overworld().getGameTime();
        GreyWanderer.tick(p, s, arrive);
        helper.assertTrue(arrivals.get() == 0, "he came before the first spawn's delay");
        helper.assertTrue(GreyWanderer.state(p).nextVisit() == now + d.firstDelayTicks(), "first visit not planned");
        GreyWanderer.setState(p, GreyWanderer.state(p).withVisit(now, Optional.empty()));
        GreyWanderer.tick(p, s, arrive);
        helper.assertTrue(arrivals.get() == 1, "he didn't come on the first spawn");
        GreyWanderer.tick(p, s, arrive);
        helper.assertTrue(arrivals.get() == 1, "a second one came while he was here");
        last[0].discard();
        GreyWanderer.tick(p, s, arrive);
        helper.assertTrue(arrivals.get() == 1 && GreyWanderer.state(p).wanderer().isEmpty(),
                "he came straight back after leaving");
        helper.assertTrue(GreyWanderer.state(p).nextVisit() == now + d.returnTicks(), "his return isn't planned");
        GreyWanderer.setState(p, GreyWanderer.state(p).withVisit(now, Optional.empty()));
        GreyWanderer.tick(p, s, arrive);
        helper.assertTrue(arrivals.get() == 2, "he didn't come back while the quest wasn't done");
        last[0].discard();
        GreyWanderer.setState(p, new WelcomeQuest(WelcomeQuest.DATA_VERSION, GreyWanderer.DONE, now,
                Optional.empty()));
        GreyWanderer.tick(p, s, arrive);
        helper.assertTrue(arrivals.get() == 2, "he came back after the quest was done");
        helper.succeed();
    }

    /** Undyed pouches are LOTR's light brown (LOTRItemPouch.getPouchColor), not white. */
    @GameTest(template = "empty")
    public static void undyedPouchesAreLightBrown(GameTestHelper helper) {
        for (String id : new String[] { "small_pouch", "medium_pouch", "large_pouch" }) {
            int c = LotrItems.dyeDefault(BuiltInRegistries.ITEM.get(LotrPort.id(id)));
            helper.assertTrue(c == 0xFFA56E4C, id + " starts as " + Integer.toHexString(c) + ", not a56e4c");
        }
        helper.assertTrue(LotrItems.dyeDefault(BuiltInRegistries.ITEM.get(LotrPort.id("party_hat"))) == -1,
                "an undyed party hat isn't white");
        helper.succeed();
    }
}
