package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.farm;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.house;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.net.Plaques;
import com.porcupinestudios.ringrealms.sim.Assign;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Building Plaque's controls: name, closing, worker limits and who may live there. */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PlaqueTests {
    private static final ResourceLocation MAN = RingRealms.id("man");
    private static final ResourceLocation HOBBIT = RingRealms.id("hobbit");
    private static final ResourceLocation FARMER = RingRealms.id("farmer");

    private PlaqueTests() {}

    private static long housed(Colony c, ResourceLocation race) {
        return c.living().stream().filter(p -> p.who.race().equals(race) && p.home >= 0).count();
    }

    @GameTest(template = "field")
    public static void plaqueControls(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            RandomSource random = RandomSource.create(7);
            settle(c, MAN, 2, level.getGameTime(), random);
            settle(c, HOBBIT, 2, level.getGameTime(), random);
            BlockPos home = house(h, 4, 4, 4);
            ColonyTests.choose(level, c, home, ColonyTests.HOUSE);
            BlockPos field = farm(h, 4, 22, 12, Blocks.WHEAT.defaultBlockState());
            ColonyTests.choose(level, c, field, ColonyTests.FARM);
            check(c.rooms.size() == 1 && c.sites.size() == 1, "house and farm not registered");
            Assign.homes(c);
            check(housed(c, MAN) == 2 && housed(c, HOBBIT) == 2, "not everyone housed");

            // only hobbits may live here
            check(Plaques.apply(level, c, home, "race", MAN.toString()) == null, "race toggle refused");
            check(housed(c, MAN) == 0 && housed(c, HOBBIT) == 2, "men still live in a hobbits-only house");

            // a name, kept when the house is measured again
            Plaques.apply(level, c, home, "rename", "Bag End");
            int id = c.rooms.get(0).id();
            Places.mark(level, c, home);
            check(c.rooms.get(0).id() == id, "measuring again changed the place id");
            check(Places.title(c, id, c.rooms.get(0).type(), true).equals("Bag End"), "name lost");
            check(!c.control(id).mayLive(MAN), "race rule lost on measuring again");

            // closed: nobody lives there and its beds don't count
            Plaques.apply(level, c, home, "open", "false");
            check(Assign.beds(c) == 0 && housed(c, HOBBIT) == 0, "a closed house is still lived in");
            Plaques.apply(level, c, home, "open", "true");
            Plaques.apply(level, c, home, "race", "all");
            check(housed(c, MAN) == 2 && housed(c, HOBBIT) == 2, "reopened house not lived in");

            // the farm fits 5 farmers (144 cells, 32 each); its plaque limits it to 2
            var farmer = Defs.JOBS.entries().get(FARMER);
            check(Assign.capacity(c, farmer) == 5, "farm fits " + Assign.capacity(c, farmer));
            Plaques.apply(level, c, field, "workers", "2");
            check(Assign.capacity(c, farmer) == 2, "limited farm fits " + Assign.capacity(c, farmer));
            Assign.jobs(c);
            check(c.living().stream().filter(p -> FARMER.equals(p.job)).count() <= 2, "too many farmers");

            // the settings are saved with the colony
            var json = Colony.CODEC.encodeStart(JsonOps.INSTANCE, c).getOrThrow();
            Colony back = Colony.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
            check(back.control(c.sites.get(0).id).maxWorkers == 2, "worker limit not saved");
            check(back.control(id).name.equals("Bag End"), "name not saved");

            // forgetting drops the building and its settings
            Plaques.apply(level, c, home, "forget", "");
            check(c.rooms.isEmpty() && !c.controls.containsKey(id), "forgotten house kept");
            for (Colonist p : c.living()) {
                check(p.home < 0, p.name() + " still lives in a forgotten house");
            }
        } finally {
            end(h, c);
        }
        h.succeed();
    }
}
