package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.DORMITORY;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.HOUSE;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.bed;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.house;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.net.PlaqueView;
import com.porcupinestudios.ringrealms.net.Plaques;
import com.porcupinestudios.ringrealms.sim.Assign;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The plaque's type list: chosen types, locks, requirements, and houses against dormitories. */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BuildingTypeTests {
    private static final ResourceLocation MAN = RingRealms.id("man");

    private BuildingTypeTests() {}

    private static PlaqueView.Type type(PlaqueView v, String key) {
        return v.types().stream().filter(t -> t.key().equals(key)).findFirst()
                .orElseThrow(() -> new AssertionError("no type " + key));
    }

    private static boolean thinks(Colony c, Colonist p, String thought, long now) {
        String id = RingRealms.id(thought).toString();
        return ColonySim.held(c, p, now).stream().anyMatch(x -> x.id().equals(id));
    }

    /**
     * Nothing is registered until a type is chosen; the list shows every type in its tab with its requirements met
     * or not and its lock; a type the room doesn't meet, or a locked one, is refused with the reason.
     */
    @GameTest(template = "field")
    public static void chosenNotDetected(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            BlockPos plaque = house(h, 4, 4, 2);
            PlaqueView v = Plaques.view(level, c, plaque, true, null);
            check(!v.registered() && c.rooms.isEmpty(), "registered without a choice");
            check(v.tabs().size() >= 5 && v.tabs().get(0).id().equals("ringrealms:housing"), "tabs " + v.tabs());
            PlaqueView.Type house = type(v, HOUSE);
            check(house.tab().equals("ringrealms:housing") && !house.locked() && house.fits(), "a house doesn't fit");
            PlaqueView.Type dorm = type(v, DORMITORY);
            check(!dorm.locked() && !dorm.fits(), "two beds make a dormitory");
            check(dorm.reqs().stream().anyMatch(r -> !r.ok() && r.text().getString().contains("3")),
                    "no unmet bed line: " + dorm.reqs().stream().map(r -> r.text().getString()).toList());
            PlaqueView.Type court = type(v, "room:ringrealms:courthouse");
            check(court.locked() && court.lock().getString().contains("Codified law"), "courthouse lock "
                    + court.lock().getString());
            PlaqueView.Type quarters = type(v, "room:ringrealms:slave_quarters");
            check(quarters.locked() && quarters.lock().getString().contains("Slavery"), "slave quarters lock "
                    + quarters.lock().getString());
            PlaqueView.Type farm = type(v, "site:ringrealms:farm");
            check(farm.tab().equals("ringrealms:land") && !farm.fits(), "a house is a farm");

            String no = Plaques.apply(level, c, plaque, "choose", DORMITORY);
            check(no != null && c.rooms.isEmpty(), "a two-bed dormitory was registered");
            no = Plaques.apply(level, c, plaque, "choose", "room:ringrealms:courthouse");
            check(no != null && no.contains("Codified law"), "a locked type was registered: " + no);
            check(Plaques.apply(level, c, plaque, "choose", HOUSE) == null, "the house was refused");
            check(c.rooms.size() == 1 && c.rooms.get(0).type().equals(RingRealms.id("house")), "not a house");
            check(Plaques.view(level, c, plaque, true, null).current().equals(HOUSE), "current type not shown");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** A sink is optional in a house: it shows as missing, then counts toward quality with its own breakdown line. */
    @GameTest(template = "field")
    public static void optionalFeaturesRaiseQuality(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            BlockPos plaque = house(h, 4, 4, 2);
            PlaqueView.Type before = type(Plaques.view(level, c, plaque, true, null), HOUSE);
            check(before.rated() && before.optional().stream().anyMatch(o -> !o.ok()
                    && o.text().getString().startsWith("Sink")), "no missing sink: " + before.optional());
            check(before.breakdown().stream().anyMatch(p -> p.text().getString().startsWith("Size")), "no size line");
            check(Plaques.view(level, c, plaque, true, null).levels().size() == 5, "not five quality bands");
            h.setBlock(5, 1, 8, net.minecraft.world.level.block.Blocks.WATER_CAULDRON.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
            PlaqueView.Type after = type(Plaques.view(level, c, plaque, true, null), HOUSE);
            check(after.optional().stream().anyMatch(o -> o.ok() && o.text().getString().startsWith("Sink")),
                    "the sink isn't seen");
            check(Math.abs(after.quality() - before.quality() - 10) < 1e-6, "quality " + before.quality() + " -> "
                    + after.quality());
            check(after.breakdown().stream().anyMatch(p -> p.text().getString().startsWith("Sink") && p.points() == 10),
                    "no sink line in the breakdown");
            double sum = after.breakdown().stream().mapToDouble(PlaqueView.Points::points).sum();
            check(Math.abs(sum - after.quality()) < 1e-6, "the breakdown doesn't add up: " + sum);
            choose(level, c, plaque, HOUSE);
            check(Math.abs(c.rooms.get(0).quality() - after.quality()) < 1e-6, "registered quality differs");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** A house holds one household (4 beds at most); more beds make it stop being one until it is mended. */
    @GameTest(template = "field")
    public static void houseStaysAHouse(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            BlockPos big = house(h, 20, 4, 6);
            check(Plaques.apply(level, c, big, "choose", HOUSE) != null, "a six-bed house was registered");
            check(Plaques.apply(level, c, big, "choose", DORMITORY) == null, "a six-bed dormitory was refused");

            BlockPos plaque = house(h, 4, 4, 4);
            choose(level, c, plaque, HOUSE);
            int id = Places.placeId(c, plaque).orElseThrow();
            bed(h, 5, 6); // a fifth bed
            Places.recheck(level, c);
            check(c.room(id).orElseThrow().type().equals(RingRealms.id("house")), "the recheck changed its type");
            check(c.control(id).problem.contains("4"), "no problem: " + c.control(id).problem);
            check(!c.control(id).usable(), "a five-bed house still in use");
            // the type can be changed on the plaque; the place keeps its id
            check(Plaques.apply(level, c, plaque, "choose", DORMITORY) == null, "change to dormitory refused");
            check(c.room(id).orElseThrow().type().equals(RingRealms.id("dormitory")) && c.control(id).usable(),
                    "not changed to a dormitory in use");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Colonists take house beds before dormitory ones, and feel the difference. */
    @GameTest(template = "field")
    public static void housesBeforeDormitories(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 4, now, RandomSource.create(12));
            // the dormitory is registered first, so everyone moves in there; then a house is built
            choose(level, c, house(h, 4, 4, 6), DORMITORY);
            Assign.homes(c);
            int dorm = c.rooms.get(0).id();
            check(c.living().stream().allMatch(p -> p.home == dorm), "not all in the dormitory");
            choose(level, c, house(h, 20, 4, 2), HOUSE);
            int home = c.rooms.get(1).id();
            Assign.homes(c);
            List<Colonist> inHouse = c.living().stream().filter(p -> p.home == home).toList();
            List<Colonist> inDorm = c.living().stream().filter(p -> p.home == dorm).toList();
            check(inHouse.size() == 2 && inDorm.size() == 2, "house " + inHouse.size() + ", dormitory " + inDorm.size());
            check(inHouse.stream().allMatch(p -> thinks(c, p, "lives_in_a_house", now)), "no house thought");
            check(inDorm.stream().allMatch(p -> thinks(c, p, "sleeps_in_a_dormitory", now)), "no dormitory thought");
            check(inHouse.stream().noneMatch(p -> thinks(c, p, "sleeps_in_a_dormitory", now)), "both thoughts");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Slave quarters need the slavery policy; slaves are put there first, and free colonists never. */
    @GameTest(template = "field")
    public static void slaveQuarters(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 2, now, RandomSource.create(13));
            Colonist slave = c.colonists.get(0);
            Colonist free = c.colonists.get(1);
            slave.status = Colonist.SLAVE;
            BlockPos q = house(h, 4, 4, 2);
            String no = Plaques.apply(level, c, q, "choose", "room:ringrealms:slave_quarters");
            check(no != null && no.contains("Slavery"), "slave quarters without the policy: " + no);
            c.policies.add(RingRealms.id("slavery"));
            check(Plaques.apply(level, c, q, "choose", "room:ringrealms:slave_quarters") == null, "refused");
            choose(level, c, house(h, 20, 4, 2), HOUSE);
            Assign.homes(c);
            int quarters = Places.placeId(c, q).orElseThrow();
            check(slave.home == quarters, "the slave isn't in the quarters");
            check(free.home >= 0 && free.home != quarters, "the free man: home " + free.home);
            // the policy repealed: the quarters stop being usable
            c.policies.remove(RingRealms.id("slavery"));
            Places.recheck(level, c);
            check(!c.control(quarters).usable() && c.control(quarters).problem.contains("Slavery"),
                    "quarters still in use: " + c.control(quarters).problem);
        } finally {
            end(h, c);
        }
        h.succeed();
    }
}
