package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.ringbearer.api.ApiComponents;
import com.porcupinestudios.ringbearer.api.paradox.Echo;
import com.porcupinestudios.ringbearer.api.paradox.Echoes;
import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.ringbearer.api.paradox.ParadoxAction;
import com.porcupinestudios.ringbearer.api.paradox.Past;
import com.porcupinestudios.ringbearer.api.record.BlockLog;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.time.PastTuning;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTools;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Carrying things home from a past, and the help against paradox (docs/plans/past-worlds-and-paradox.md): a free
 * container change reaches the present slot by slot, a paradoxical take makes echoes, echoes carried home are priced
 * and fade; safe travel refuses, the damper halves and wears, the Escape Capacitor burns energy.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PastToolsTests {
    private PastToolsTests() {}

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void containersCarryForwardAndTakesMakeEchoes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos free = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos later = helper.absolutePos(new BlockPos(3, 2, 1));
        level.setBlockAndUpdate(free, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(later, Blocks.CHEST.defaultBlockState());
        // built by a player, so the recorder keeps the build apart from what changes it later (natural changes merge)
        String builder = BlockLog.player(UUID.randomUUID());
        BlockLog.get(server).claim(level, free, builder);
        BlockLog.get(server).claim(level, later, builder);
        ((Container) level.getBlockEntity(free)).setItem(0, new ItemStack(Items.APPLE, 5));
        ((Container) level.getBlockEntity(later)).setItem(0, new ItemStack(Items.DIAMOND, 4));
        helper.runAfterDelay(3, () -> {
            long moment = TimeTravel.now(server) - 1;
            helper.runAfterDelay(2, () -> {
                ServerPlayer player = TimeTravelTests.mockPlayer(helper);
                player.setGameMode(GameType.SURVIVAL);
                ServerLevel past = PastWorlds.open(server, Level.OVERWORLD, UUID.randomUUID(), moment,
                        TimeTravel.now(server));
                net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(free);
                past.setChunkForced(cp.x, cp.z, true); // a mock player loads no chunks round itself
                player.teleportTo(past, free.getX() + 0.5, free.getY() + 1, free.getZ() + 2.5, 0, 0);
                Runnable cleanUp = () -> {
                    server.getPlayerList().remove(player);
                    PastWorlds.info(server, past.dimension()).ifPresent(i -> PastWorlds.close(server, i));
                };
                helper.runAfterDelay(3, () -> {
                    try {
                        helper.assertTrue(PastWorlds.isPast(past.dimension()), "not sent: " + past.dimension());
                        helper.assertTrue(past.getBlockEntity(free) instanceof Container
                                && past.getBlockEntity(later) instanceof Container, "the past has no chests: " + past.getBlockState(free)
                                + " " + past.getBlockEntity(free) + ", " + past.getBlockState(later) + " "
                                + past.getBlockEntity(later) + ", loaded " + past.isLoaded(free));
                        // leave bread in the first chest: nobody touches it later, so the present gets it too
                        Container c = (Container) past.getBlockEntity(free);
                        open(player, free);
                        c.setItem(1, new ItemStack(Items.BREAD, 2));
                        close(player);
                        ItemStack carried = ((Container) level.getBlockEntity(free)).getItem(1);
                        helper.assertTrue(carried.is(Items.BREAD) && carried.getCount() == 2,
                                "the present's chest has " + carried + " where the bread went");
                        // after the past's moment someone else changes the second chest (the past's moment moves on
                        // with the present, so "later" is now): taking from it back then is a duplicate
                        level.setBlockAndUpdate(later, Blocks.BARREL.defaultBlockState());
                        BlockLog.get(server).claim(level, later, BlockLog.player(UUID.randomUUID()));
                        // take the diamonds someone uses later: they are echoes
                        Container d = (Container) past.getBlockEntity(later);
                        helper.assertTrue(d.getItem(0).is(Items.DIAMOND), "the past chest holds " + d.getItem(0));
                        open(player, later);
                        player.getInventory().add(d.removeItemNoUpdate(0));
                        close(player);
                        int slot = -1;
                        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                            if (player.getInventory().getItem(i).is(Items.DIAMOND)) {
                                slot = i;
                            }
                        }
                        helper.assertTrue(slot >= 0 && Echoes.isEcho(player.getInventory().getItem(slot)),
                                "the diamonds taken aren't echoes");
                        ItemStack echo = player.getInventory().getItem(slot);
                        // out of the past: they come along, priced, and start to fade
                        Echoes.carryHome(player, PastWorlds.pastOf(player).orElseThrow());
                        player.teleportTo(level, free.getX() + 0.5, free.getY() + 1, free.getZ() + 2.5, 0, 0);
                        Echo e = echo.get(ApiComponents.ECHO.get());
                        helper.assertTrue(e != null && e.carried() && e.fadesAt() > server.overworld().getGameTime(),
                                "the echo didn't start to fade: " + e);
                        echo.set(ApiComponents.ECHO.get(), new Echo(e.past(), server.overworld().getGameTime()));
                        helper.runAfterDelay(25, () -> {
                            try {
                                helper.assertTrue(!player.getInventory().hasAnyMatching(s -> s.is(Items.DIAMOND)),
                                        "the echo didn't fade");
                                helper.succeed();
                            } finally {
                                cleanUp.run();
                            }
                        });
                    } catch (RuntimeException ex) {
                        cleanUp.run();
                        throw ex;
                    }
                });
            });
        });
    }

    @GameTest(template = "platform")
    public static void carryingEchoesIsPricedByValue(GameTestHelper helper) {
        ServerPlayer player = TimeTravelTests.mockPlayer(helper);
        try {
            Past past = new Past(PastWorlds.pastId(UUID.randomUUID(), 1), Level.OVERWORLD, 1);
            List<ItemStack> items = List.of(new ItemStack(Items.DIAMOND, 2));
            var settings = Paradox.settings();
            double points = Echoes.rules().get(0).judge(new ParadoxAction(player, past, ParadoxAction.CARRY,
                    helper.getLevel(), Optional.empty(), Blocks.AIR.defaultBlockState(), items, 0, ""), settings)
                    .points();
            double want = settings.value(items.get(0)) * settings.echoes().carry();
            helper.assertTrue(Math.abs(points - want) < 1e-9 && points > 0, "carrying costs " + points + ", not " + want);
            helper.succeed();
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "platform")
    public static void safeTravelRefusesAndTheDamperHalves(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerPlayer player = TimeTravelTests.mockPlayer(helper);
        player.setGameMode(GameType.SURVIVAL);
        TardisRecord tardis = TardisManager.get(server).create(server, "Safe test", Optional.of(player.getUUID()));
        BlockPos later = helper.absolutePos(new BlockPos(2, 2, 2));
        long moment = TimeTravel.now(server) - 1;
        helper.runAfterDelay(1, () -> {
            try {
                level.setBlockAndUpdate(later, Blocks.OAK_PLANKS.defaultBlockState());
                BlockLog.get(server).claim(level, later, BlockLog.player(UUID.randomUUID()));
                Past past = new Past(PastWorlds.pastId(tardis.id(), moment), Level.OVERWORLD, moment);
                Paradox paradox = Paradox.get(server);
                List<ItemStack> drops = List.of(new ItemStack(Items.DIAMOND, 8));
                TimeTools.setSafe(tardis, true);
                Paradox.Outcome refused = paradox.judge(server, ParadoxAction.block(player, past, ParadoxAction.BREAK,
                        level, later, Blocks.AIR.defaultBlockState(), drops));
                helper.assertTrue(refused.refused() && paradox.meter(past.id()) == 0,
                        "safe travel let it through: " + refused);
                TimeTools.setSafe(tardis, false);
                player.getInventory().add(new ItemStack(TardisBlocks.PARADOX_DAMPER.get()));
                var s = Paradox.settings();
                double raw = s.duplicate() + s.value(drops.get(0));
                double forgiven = raw - Math.min(raw, s.grace());
                Paradox.Outcome damped = paradox.judge(server, ParadoxAction.block(player, past, ParadoxAction.BREAK,
                        level, later, Blocks.AIR.defaultBlockState(), drops));
                PastTuning.Tools t = PastTuning.get().tools();
                double want = forgiven * (1 - t.damperShare());
                helper.assertTrue(Math.abs(damped.points() - want) < 1e-6, "damped to " + damped.points() + ", not "
                        + want);
                int wear = (int) Math.ceil(forgiven * t.damperShare() * t.damperWear());
                int worn = -1;
                for (ItemStack i : player.getInventory().items) {
                    if (i.is(TardisBlocks.PARADOX_DAMPER.get())) {
                        worn = i.getDamageValue();
                    }
                }
                helper.assertTrue(worn == wear, "the damper wore " + worn + ", not " + wear);
                paradox.close(past.id());
                // the Escape Capacitor: no energy, no leap; with Treelight it burns its price
                player.getInventory().add(new ItemStack(TardisBlocks.ESCAPE_CAPACITOR.get()));
                helper.assertTrue(!TimeTools.discharge(player), "the capacitor fired without energy");
                ItemStack cell = new ItemStack(Items.ECHO_SHARD);
                cell.set(ApiComponents.TIME_CHARGE.get(), new TimeCharge(t.capacitorTier(), t.capacitorEnergy() + 500,
                        t.capacitorEnergy() * 2));
                player.getInventory().add(cell);
                long before = TimeCharge.total(player.getInventory(), t.capacitorTier());
                helper.assertTrue(TimeTools.discharge(player), "the capacitor didn't fire");
                helper.assertTrue(TimeCharge.total(player.getInventory(), t.capacitorTier()) == before
                        - t.capacitorEnergy(), "the capacitor burnt the wrong amount");
                helper.succeed();
            } finally {
                server.getPlayerList().remove(player);
            }
        });
    }

    private static void open(ServerPlayer player, BlockPos pos) {
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
    }

    private static void close(ServerPlayer player) {
        NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Close(player, player.containerMenu));
    }
}
