package com.porcupinestudios.stormlight.radiant;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.spren.RadiantSpren;
import com.porcupinestudios.stormlight.entity.spren.SprenBonds;
import com.porcupinestudios.stormlight.entity.spren.SprenCompanions;
import com.porcupinestudios.stormlight.entity.spren.SprenInteractEvent;
import com.porcupinestudios.stormlight.entity.spren.SprenKind;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** The spren entities follow the oaths: courting, bonded, betrayed, laid down (docs/plans/roshar-spren.md). */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BondSprenTests {
    private static final ResourceLocation WINDRUNNER = StormlightArchive.id("windrunner");
    private static final ResourceLocation DUSTBRINGER = StormlightArchive.id("dustbringer");

    private BondSprenTests() {}

    private static ServerPlayer player(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(p.connection.getConnection()); // or the synced bond can't be sent
        var at = h.absolutePos(new BlockPos(1, 2, 1)).getBottomCenter();
        p.moveTo(at.x, at.y, at.z);
        return p;
    }

    private static RadiantSpren only(GameTestHelper h, ServerPlayer p, SprenKind kind) {
        List<RadiantSpren> all = SprenCompanions.of(p);
        h.assertTrue(all.size() == 1 && all.get(0).kind() == kind, "not one " + kind + ": " + all);
        return all.get(0);
    }

    @GameTest(template = "empty", batch = "radiant")
    public static void theSprenLivesThroughTheOaths(GameTestHelper h) {
        ServerPlayer p = player(h);
        Bond.court(p, WINDRUNNER);
        RadiantSpren spren = only(h, p, SprenKind.HONORSPREN);
        String name = spren.getName().getString();
        h.assertTrue(spren.isPrivateToCompanion() && Radiant.order(p) == null, "others see it before it is welcomed");

        spren.interact(p, InteractionHand.MAIN_HAND);
        h.assertTrue(WINDRUNNER.equals(Radiant.order(p)), "speaking to it didn't welcome it");
        h.assertTrue(only(h, p, SprenKind.HONORSPREN) == spren && !spren.isPrivateToCompanion(), "not the same spren, seen by all");

        Radiant.data(p).sworn = 4;
        Deeds.done(p, "stood_by", UUID.randomUUID());
        Deeds.done(p, "defended_helpless", UUID.randomUUID());
        h.assertTrue(Radiant.ideal(p) == 3, "no lapse to mend: " + Radiant.ideal(p));
        h.assertTrue(NeoForge.EVENT_BUS.post(new SprenInteractEvent(p, spren)).isCanceled() && Radiant.ideal(p) == 4,
                "speaking to it didn't mend the bond");

        spren.setForm(RadiantSpren.Form.SHADESMAR); // the test server has no Shadesmar: the Nether stands for it
        Bond.betray(p);
        h.assertTrue(spren.isDeadeye(), "it outlived the oaths");
        ServerLevel other = h.getLevel().getServer().getLevel(Level.NETHER);
        p.teleportTo(other, 0.5, 120, 0.5, 0, 0);
        SprenBonds.sync(p);
        SprenCompanions.tick(p);
        RadiantSpren dead = only(h, p, SprenKind.HONORSPREN);
        h.assertTrue(dead.isDeadeye() && dead.getUUID().equals(spren.getUUID()) && dead.getName().getString().equals(name),
                "the deadeye is not the spren they killed");

        Radiant.data(p).broken.remove(0); // what laying the Blade down does
        Bond.refresh(p);
        SprenBonds.sync(p);
        SprenCompanions.tick(p);
        h.assertTrue(SprenCompanions.of(p).isEmpty() && !dead.isRemoved() && dead.companionId() == null,
                "not left in peace");
        dead.discard();
        h.succeed();
    }

    /** Bonds made with no courting, changed, or taken away without an event: the spren still match. */
    @GameTest(template = "empty", batch = "radiant")
    public static void theSprenMatchesTheSavedBond(GameTestHelper h) {
        ServerPlayer p = player(h);
        Bond.bond(p, WINDRUNNER);
        only(h, p, SprenKind.HONORSPREN);
        Bond.bond(p, DUSTBRINGER);
        RadiantSpren ash = only(h, p, SprenKind.ASHSPREN);
        SprenBonds.sync(p);
        h.assertTrue(only(h, p, SprenKind.ASHSPREN) == ash, "replaced for nothing");
        p.setData(Radiant.DATA, new RadiantData());
        Bond.refresh(p);
        SprenBonds.sync(p);
        SprenCompanions.tick(p);
        h.assertTrue(SprenCompanions.of(p).isEmpty() && ash.isRemoved(), "a spren without a bond");
        h.succeed();
    }
}
