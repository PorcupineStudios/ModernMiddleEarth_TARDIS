package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.flight.FlightEnergy;
import com.porcupinestudios.tardisrb.progression.Cost;
import com.porcupinestudios.tardisrb.progression.Energy;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.repair.Repairs;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Every cost is energy (docs/plans/tardis-energy.md, Kayla 2026-12-09). */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EnergyTests {
    private static final String EMPTY = "empty";

    private EnergyTests() {}

    /** The three energies load; no shipped cost names items any more; costs say which energy they need. */
    @GameTest(template = EMPTY)
    public static void everyShippedCostIsEnergy(GameTestHelper helper) {
        var data = TardisContent.get();
        helper.assertTrue(data.energies().keySet().containsAll(java.util.List.of(Energy.KINETIC, Energy.ARTRON,
                Energy.RIFT)), "energies: " + data.energies().keySet());
        data.repairs().forEach((id, r) -> helper.assertTrue(data.cost(r.cost()).items().isEmpty()
                && !data.cost(r.cost()).needs().isEmpty(), "repair " + id + " isn't paid in energy"));
        data.rooms().forEach((id, r) -> helper.assertTrue(data.cost(r.cost()).items().isEmpty()
                && !data.cost(r.cost()).needs().isEmpty(), "room " + id + " isn't paid in energy"));
        helper.assertTrue(data.problems().stream().noneMatch(p -> p.contains("energy")), "problems: " + data.problems());
        helper.succeed();
    }

    /** Flight burns kinetic and the TARDIS makes artron for it; a cost in artron is paid from the artron store. */
    @GameTest(template = EMPTY)
    public static void flyingBurnsKineticAndMakesArtron(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TardisRecord t = TardisManager.get(server).create(server, "Energy", Optional.empty());
        t.addCharge(80);
        helper.assertTrue(t.energy(Energy.KINETIC) == 80, "kinetic " + t.energy(Energy.KINETIC));
        FlightEnergy.burn(t, 40, false);
        double per = TardisContent.tuning().energy().artron().perKinetic();
        helper.assertTrue(t.charge() == 40, "kinetic after the burn " + t.charge());
        helper.assertTrue(t.energy(Energy.ARTRON) == (long) Math.floor(40 * per),
                "artron made " + t.energy(Energy.ARTRON) + ", expected " + 40 * per);
        long artron = t.energy(Energy.ARTRON);
        helper.assertTrue(Repairs.pay(t, Cost.of(Energy.ARTRON, artron + 1), Optional.empty()).isPresent(),
                "paid more artron than it had");
        helper.assertTrue(Repairs.pay(t, Cost.of(Energy.ARTRON, artron), Optional.empty()).isEmpty()
                && t.energy(Energy.ARTRON) == 0 && t.charge() == 40, "the artron cost wasn't taken from artron");
        helper.succeed();
    }

    /** A save from before (data version 1, one "charge" store) loads with that charge as kinetic energy. */
    @GameTest(template = EMPTY)
    public static void anOldChargeLoadsAsKinetic(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TardisRecord t = TardisManager.get(server).create(server, "Old save", Optional.empty());
        CompoundTag saved = (CompoundTag) TardisRecord.CODEC.encodeStart(NbtOps.INSTANCE, t).getOrThrow();
        saved.remove("energy");
        saved.putInt("data_version", 1);
        saved.putLong("charge", 70);
        TardisRecord back = TardisRecord.CODEC.parse(NbtOps.INSTANCE, (Tag) saved).getOrThrow();
        helper.assertTrue(back.energy(Energy.KINETIC) == 70 && back.charge() == 70, "kinetic " + back.charge());
        CompoundTag again = (CompoundTag) TardisRecord.CODEC.encodeStart(NbtOps.INSTANCE, back).getOrThrow();
        helper.assertTrue(again.getLong("charge") == 0, "the old charge was saved again");
        helper.succeed();
    }
}
