package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.ringbearer.api.ApiComponents;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.Cost;
import com.porcupinestudios.tardisrb.repair.Repairs;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A TARDIS cost in time energy is paid from whatever the player carries that holds the shared API's time charge
 * (the LOTR port's charge cells; here a plain item given the component, since the TARDIS never names them): short is
 * refused with nothing taken, enough is taken from the right tier only.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TimeEnergyTests {
    private TimeEnergyTests() {}

    @GameTest(template = "platform")
    public static void aCostIsPaidInTimeEnergy(GameTestHelper helper) {
        TardisRecord t = WreckTests.onPlatform(helper, Optional.empty());
        ServerPlayer player = TimeTravelTests.mockPlayer(helper);
        try {
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); // creative pays nothing
            player.getInventory().clearContent();
            ItemStack tier2 = new ItemStack(Items.ECHO_SHARD);
            tier2.set(ApiComponents.TIME_CHARGE.get(), new TimeCharge(2, 300, 1000));
            ItemStack tier3 = new ItemStack(Items.AMETHYST_SHARD);
            tier3.set(ApiComponents.TIME_CHARGE.get(), new TimeCharge(3, 900, 1000));
            player.getInventory().add(tier2);
            player.getInventory().add(tier3);
            Cost cost = new Cost(List.of(), 0, List.of(new Cost.EnergyCost(2, 500)));
            Optional<Component> why = Repairs.pay(t, cost, Optional.of(player));
            helper.assertTrue(why.isPresent(), "paid 500 tier 2 energy with only 300");
            helper.assertTrue(TimeCharge.total(player.getInventory(), 2) == 300, "something was taken when short");
            Cost fits = new Cost(List.of(), 0, List.of(new Cost.EnergyCost(2, 250)));
            helper.assertTrue(Repairs.pay(t, fits, Optional.of(player)).isEmpty(), "refused a cost it could pay");
            long left2 = TimeCharge.total(player.getInventory(), 2);
            long left3 = TimeCharge.total(player.getInventory(), 3);
            helper.assertTrue(left2 == 50, "tier 2 left: " + left2);
            helper.assertTrue(left3 == 900, "another tier was spent: " + left3);
            helper.succeed();
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }
}
