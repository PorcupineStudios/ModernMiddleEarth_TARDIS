package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.sim.Bodies;
import com.porcupinestudios.ringrealms.state.Colony;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What other mods see of colonies: towns, strangers to look like, and a body's look in its saved data. */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TownsTests {
    private TownsTests() {}

    @GameTest(template = "field", batch = "ringrealms_towns")
    public static void coloniesAreTownsWithStrangers(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ground(h, 8);
        Colony c = colony(h);
        try {
            check(Providers.town(level, c.hall(), 1).isEmpty(), "nobody lives there yet");
            settle(c, RingRealms.id("man"), 3, level.getGameTime(), RandomSource.create(5));
            var town = Providers.town(level, c.hall().offset(5, 0, 0), 16).orElseThrow();
            check(town.id().equals(c.id()) && town.people() == 3 && town.centre().equals(c.hall()), "a town: " + town);

            var made = (ColonistEntity) Providers.stranger(level, town, RandomSource.create(7)).orElseThrow();
            check(!made.skin().isEmpty() && made.hasCustomName() && made.newcomer().isPresent(), "somebody, with a name");
            check(c.living().size() == 3 && level.getEntity(made.getUUID()) == null, "and known to nobody");
            CompoundTag saved = made.saveWithoutId(new CompoundTag());
            ColonistEntity copy = RRContent.COLONIST.get().create(level);
            copy.load(saved);
            check(copy.skin().equals(made.skin()) && copy.slim() == made.slim()
                    && copy.newcomer().equals(made.newcomer()), "the look is in the saved data: " + saved);

            Bodies.sync(level, c);
            var body = (ColonistEntity) Bodies.body(level, c, c.living().get(0).id());
            check(body != null && body.saveWithoutId(new CompoundTag()).getString("Skin").equals(body.skin())
                    && !body.shouldBeSaved(), "a colonist's own too, though it is never saved with the world");
        } finally {
            end(h, c);
        }
        h.succeed();
    }
}
