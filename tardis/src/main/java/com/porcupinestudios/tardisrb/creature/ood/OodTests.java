package com.porcupinestudios.tardisrb.creature.ood;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.ood.task.OodTask;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * The Ood's done-when (docs/plans/ood.md). Each test has a batch of its own: grief is felt 48 blocks off, so two running
 * side by side would hear each other.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OodTests {
    private static final String EMPTY = "empty";
    private static final BlockPos A = new BlockPos(-6, 0, -6);
    private static final BlockPos B = new BlockPos(14, 6, 14);
    private static final ResourceLocation RED_EYE = TardisRB.id("red_eye");

    private OodTests() {}

    /** A floor, a clear field and nothing left over from the test before. */
    private static ServerLevel fresh(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        OodSong.calm(level);
        for (BlockPos p : BlockPos.betweenClosed(A, new BlockPos(B.getX(), 6, B.getZ()))) {
            h.setBlock(p, p.getY() == 0 ? Blocks.STONE : Blocks.AIR);
        }
        level.getEntitiesOfClass(Ood.class, new net.minecraft.world.phys.AABB(h.absolutePos(BlockPos.ZERO)).inflate(80))
                .forEach(Ood::discard);
        return level;
    }

    private static Ood ood(GameTestHelper h, int x, int z, Condition c) {
        Ood o = h.spawn(OodContent.OOD.get(), new BlockPos(x, 1, z));
        o.setRole(OodData.WORKER);
        o.setCondition(c);
        return o;
    }

    /** A survival player in the level whose connection takes mod payloads (Immersive Portals sends one on join). */
    private static ServerPlayer player(GameTestHelper h, int standing) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "ood-test"),
                false);
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), cookie.gameProfile(),
                cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        h.getLevel().getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 1, 3.5)));
        if (standing != 0) {
            OodSong.change(h.getLevel(), p.getUUID(), standing);
        }
        return p;
    }

    @GameTest(template = EMPTY, batch = "ood_data")
    public static void dataLoads(GameTestHelper h) {
        for (var l : List.of(OodData.ROLES, OodData.INFLUENCES, OodData.ORDERS, OodData.DREAMS)) {
            h.assertTrue(l.lastErrors().isEmpty() && !l.entries().isEmpty(), "bad data: " + l.lastErrors());
        }
        h.assertTrue(OodTask.REGISTRY.size() >= 6, "task types: " + OodTask.REGISTRY.keySet());
        ServerLevel sphere = h.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,
                TardisRB.id("ood_sphere")));
        h.assertTrue(sphere != null, "the Ood Sphere exists");
        var structures = sphere.registryAccess().registryOrThrow(Registries.STRUCTURE);
        // a traveller must be able to walk to them: the slope a site may have decides how rare they really are
        for (String name : List.of("ood_circle", "ood_compound")) {
            var holder = structures.getHolder(TardisRB.id(name));
            h.assertTrue(holder.isPresent(), name + " exists");
            var gen = sphere.getChunkSource().getGenerator();
            var state = sphere.getChunkSource().getGeneratorState();
            var spread = (net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement)
                    state.getPlacementsForStructure(holder.get()).getFirst();
            int sites = 0;
            BlockPos nearest = null;
            for (int cx = -3; cx < 3; cx++) { // this test world makes no structures, so ask for each site by hand
                for (int cz = -3; cz < 3; cz++) {
                    var chunk = spread.getPotentialStructureChunk(sphere.getSeed(), cx * spread.spacing(), cz * spread.spacing());
                    var site = holder.get().value().findValidGenerationPoint(new net.minecraft.world.level.levelgen.structure.Structure
                            .GenerationContext(sphere.registryAccess(), gen, gen.getBiomeSource(), state.randomState(),
                            sphere.getStructureManager(), sphere.getSeed(), chunk, sphere, b -> true));
                    if (site.isPresent()) {
                        sites++;
                        BlockPos at = site.get().position();
                        if (nearest == null || at.distSqr(BlockPos.ZERO) < nearest.distSqr(BlockPos.ZERO)) {
                            nearest = at;
                        }
                    }
                }
            }
            com.mojang.logging.LogUtils.getLogger().info("Nearest {}: {}, sites {} of 36", name,
                    nearest == null ? "none" : nearest.toShortString(), sites);
            h.assertTrue(sites >= 8, name + " fits only " + sites + " of 36 sites in the middle of the Ood Sphere");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "ood_field")
    public static void griefIsFeltNearAndLifted(GameTestHelper h) {
        ServerLevel level = fresh(h);
        BlockPos at = h.absolutePos(new BlockPos(2, 1, 2));
        double rest = OodData.tuning().field().resting();
        h.assertTrue(OodSong.felt(level, at) == rest, "at rest: " + OodSong.felt(level, at));
        OodSong.grieve(level, at, 20);
        OodSong.grieve(level, at.offset(3, 0, 0), 20);
        double here = OodSong.felt(level, at), there = OodSong.felt(level, at.offset(24, 0, 0));
        h.assertTrue(Math.abs(here - rest - 40) < 0.5, "two near griefs are one: " + here);
        h.assertTrue(Math.abs(there - rest - 20) < 0.5, "half as strong half way out: " + there);
        h.assertTrue(OodSong.felt(level, at.offset(60, 0, 0)) == rest, "not felt far off");
        OodSong.soothe(level, at, 30);
        h.assertTrue(Math.abs(OodSong.felt(level, at) - rest - 10) < 0.5, "lifted: " + OodSong.felt(level, at));
        OodSong.calm(level);
        h.succeed();
    }

    /** What is done under a damper isn't heard, but it is all felt when the damper goes off. */
    @GameTest(template = EMPTY, batch = "ood_damper")
    public static void damperHidesUntilItGoesOff(GameTestHelper h) {
        ServerLevel level = fresh(h);
        BlockPos damper = new BlockPos(6, 1, 6);
        h.setBlock(damper, OodContent.DAMPER.get());
        Ood o = ood(h, 2, 2, Condition.CAPTIVE);
        ServerPlayer p = player(h, 0);
        o.hurt(level.damageSources().playerAttack(p), 1);
        h.assertTrue(OodSong.score(level, p.getUUID()) == 0, "heard through the damper");
        h.assertTrue(OodSong.felt(level, o.blockPosition()) == 0, "nothing is felt inside");
        h.assertTrue(OodSong.pent(level, o.blockPosition()) > OodData.tuning().field().resting(), "it is still there");
        h.setBlock(damper.above(2), Blocks.AIR);
        h.setBlock(damper.east(), Blocks.REDSTONE_BLOCK);
        h.assertBlockProperty(damper, DamperBlock.POWERED, true);
        h.assertTrue(OodSong.felt(level, o.blockPosition()) > OodData.tuning().field().resting(), "felt now it is off");
        o.invulnerableTime = 0;
        o.hurt(level.damageSources().playerAttack(p), 1);
        h.assertTrue(OodSong.score(level, p.getUUID()) < 0, "and heard");
        h.setBlock(damper, Blocks.AIR); // or it would start again and deafen the tests after this one
        h.setBlock(damper.east(), Blocks.AIR);
        level.getServer().getPlayerList().remove(p);
        OodSong.calm(level);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "ood_red_eye", timeoutTicks = 600)
    public static void griefTurnsCaptivesNotTheFree(GameTestHelper h) {
        ServerLevel level = fresh(h);
        Ood captive = ood(h, 1, 1, Condition.CAPTIVE), other = ood(h, 4, 4, Condition.CAPTIVE);
        Ood free = ood(h, 4, 1, Condition.FREE);
        boolean[] calmed = {false};
        TestArea.whenLoaded(h, A, B, 1, () -> OodSong.grieve(level, captive.blockPosition(), 45));
        h.onEachTick(() -> {
            h.assertFalse(free.possessed(), "a free mind held out");
            if (!calmed[0] && captive.possessed() && other.possessed()) {
                h.assertTrue(captive.influence().equals(Optional.of(RED_EYE)), "red-eye: " + captive.influence());
                calmed[0] = true;
                OodSong.calm(level);
            }
        });
        h.succeedWhen(() -> h.assertTrue(calmed[0] && !captive.possessed() && !other.possessed(), "turned, then let go"));
    }

    /** A red-eyed Ood hunts and shocks. */
    @GameTest(template = EMPTY, batch = "ood_hunt", timeoutTicks = 600)
    public static void redEyeHuntsButSparesOod(GameTestHelper h) {
        ServerLevel level = fresh(h);
        Ood captive = ood(h, 1, 1, Condition.CAPTIVE);
        Ood free = ood(h, 1, 3, Condition.FREE);
        var villager = h.spawn(EntityType.VILLAGER, new BlockPos(6, 1, 6));
        TestArea.whenLoaded(h, A, B, 1, () -> OodSong.grieve(level, captive.blockPosition(), 45));
        h.succeedWhen(() -> {
            h.assertTrue(villager.getHealth() < villager.getMaxHealth(), "villager not shocked");
            h.assertTrue(free.getHealth() == free.getMaxHealth(), "it hurt an Ood");
            OodSong.calm(level);
        });
    }

    @GameTest(template = EMPTY, batch = "ood_orders")
    public static void captivesObeyFreeOnesChoose(GameTestHelper h) {
        ServerLevel level = fresh(h);
        Ood captive = ood(h, 1, 1, Condition.CAPTIVE), free = ood(h, 3, 1, Condition.FREE);
        ServerPlayer stranger = player(h, 0), friend = player(h, OodData.tuning().regard().friend());
        ResourceLocation wait = TardisRB.id("wait"), sing = TardisRB.id("sing");
        double before = OodSong.felt(level, captive.blockPosition());
        h.assertTrue(captive.command(stranger, wait).isEmpty(), "a captive obeys anyone");
        h.assertTrue(OodSong.felt(level, captive.blockPosition()) > before, "and it grieves");
        h.assertTrue(OodSong.score(level, stranger.getUUID()) < 0, "and is remembered");
        h.assertTrue(captive.command(stranger, sing).isPresent(), "a captive has no song");
        double after = OodSong.felt(level, free.blockPosition());
        h.assertTrue(free.command(stranger, wait).isPresent(), "a free one refuses a stranger");
        h.assertTrue(free.command(friend, wait).isEmpty() && free.order().equals(Optional.of(wait)), "not a friend");
        h.assertTrue(OodSong.felt(level, free.blockPosition()) <= after, "no grief in a favour");
        // the colony hook answers from the same standing
        ResourceLocation race = OodContent.RACE;
        h.assertTrue(Providers.colonistWilling(level, friend.getUUID(), race) == 1
                && Providers.colonistWilling(level, stranger.getUUID(), race) < 1
                && Providers.colonistWilling(level, stranger.getUUID(), TardisRB.id("other")) == 1, "colonist hook");
        level.getServer().getPlayerList().remove(stranger);
        level.getServer().getPlayerList().remove(friend);
        OodSong.calm(level);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "ood_gather", timeoutTicks = 800)
    public static void gathersIntoAChest(GameTestHelper h) {
        ServerLevel level = fresh(h);
        Ood o = ood(h, 1, 1, Condition.FREE);
        ServerPlayer p = player(h, 50);
        BlockPos chest = new BlockPos(6, 1, 1);
        h.setBlock(chest, Blocks.CHEST);
        TestArea.whenLoaded(h, A, B, 1, () -> {
            h.spawnItem(Items.APPLE, new BlockPos(3, 1, 5));
            h.spawnItem(Items.DIAMOND, new BlockPos(7, 1, 6));
            h.assertTrue(o.command(p, TardisRB.id("gather")).isEmpty(), "refused");
        });
        h.succeedWhen(() -> {
            ChestBlockEntity c = h.getBlockEntity(chest);
            h.assertTrue(c.countItem(Items.APPLE) == 1 && c.countItem(Items.DIAMOND) == 1, "chest: " + c.countItem(
                    Items.APPLE) + " apples, " + c.countItem(Items.DIAMOND) + " diamonds");
            level.getServer().getPlayerList().remove(p);
        });
    }

    @GameTest(template = EMPTY, batch = "ood_farm", timeoutTicks = 1000)
    public static void farmsAndSowsAgain(GameTestHelper h) {
        ServerLevel level = fresh(h);
        Ood o = ood(h, 1, 1, Condition.FREE);
        ServerPlayer p = player(h, 50);
        BlockPos chest = new BlockPos(6, 1, 1);
        h.setBlock(chest, Blocks.CHEST);
        CropBlock wheat = (CropBlock) Blocks.WHEAT;
        for (int x = 2; x <= 4; x++) {
            h.setBlock(new BlockPos(x, 0, 5), Blocks.FARMLAND.defaultBlockState().setValue(
                    net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
            h.setBlock(new BlockPos(x, 1, 5), wheat.getStateForAge(7));
            h.setBlock(new BlockPos(x, 3, 5), Blocks.GLOWSTONE);
        }
        TestArea.whenLoaded(h, A, B, 1, () -> h.assertTrue(o.command(p, TardisRB.id("farm")).isEmpty(), "refused"));
        h.succeedWhen(() -> {
            ChestBlockEntity c = h.getBlockEntity(chest);
            h.assertTrue(c.countItem(Items.WHEAT) == 3, "wheat stored: " + c.countItem(Items.WHEAT));
            for (int x = 2; x <= 4; x++) {
                h.assertTrue(h.getBlockState(new BlockPos(x, 1, 5)).getBlock() instanceof CropBlock, "sown again at " + x);
            }
            level.getServer().getPlayerList().remove(p);
        });
    }

    @GameTest(template = EMPTY, batch = "ood_sing", timeoutTicks = 600)
    public static void songCalmsMonsters(GameTestHelper h) {
        ServerLevel level = fresh(h);
        Ood o = ood(h, 1, 1, Condition.FREE);
        ServerPlayer p = player(h, 50);
        Zombie z = h.spawn(EntityType.ZOMBIE, new BlockPos(4, 1, 4));
        TestArea.whenLoaded(h, A, B, 1, () -> h.assertTrue(o.command(p, TardisRB.id("sing")).isEmpty(), "refused"));
        h.succeedWhen(() -> {
            h.assertTrue(o.singing(), "not singing");
            h.assertTrue(z.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS), "zombie not calmed");
            z.discard();
            level.getServer().getPlayerList().remove(p);
        });
    }

    /** Three free Ood and a friend: grief is lifted, a captive is freed, red-eye clears, the friend sees minds. */
    @GameTest(template = EMPTY, batch = "ood_communion", timeoutTicks = 1200)
    public static void communionFrees(GameTestHelper h) {
        ServerLevel level = fresh(h);
        Ood lead = ood(h, 4, 4, Condition.FREE);
        ood(h, 1, 4, Condition.FREE);
        Ood captive = ood(h, 10, 10, Condition.CAPTIVE);
        ServerPlayer p = player(h, 50);
        p.moveTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 1, 5.5)));
        int score = OodSong.score(level, p.getUUID());
        h.assertTrue(Communion.ask(captive, p).isPresent(), "a captive can't begin one");
        h.assertTrue(Communion.ask(lead, p).isPresent(), "two are too few");
        ood(h, 6, 2, Condition.WILD);
        TestArea.whenLoaded(h, A, B, 1, () -> {
            OodSong.grieve(level, lead.blockPosition(), 40);
            captive.possess(RED_EYE);
            var no = Communion.ask(lead, p);
            h.assertTrue(no.isEmpty(), "refused: " + no.map(c -> c.getString()).orElse(""));
        });
        h.succeedWhen(() -> {
            h.assertTrue(captive.condition() == Condition.FREE && !captive.possessed(), "still " + captive.condition());
            h.assertTrue(OodSong.felt(level, lead.blockPosition()) < 10, "grief left");
            h.assertTrue(OodSong.score(level, p.getUUID()) > score, "not remembered");
            h.assertTrue(p.hasEffect(OodContent.SONG_SIGHT), "no song sight");
            level.getServer().getPlayerList().remove(p);
        });
    }

    /** The Ood Brain stands in for every singer, and needs no friend; a damper silences it. */
    @GameTest(template = EMPTY, batch = "ood_brain", timeoutTicks = 1200)
    public static void brainFreesCaptivesOnceTheDamperIsOff(GameTestHelper h) {
        ServerLevel level = fresh(h);
        BlockPos brain = new BlockPos(4, 1, 4), damper = new BlockPos(9, 1, 9);
        h.setBlock(brain, OodContent.BRAIN.get());
        h.setBlock(damper, OodContent.DAMPER.get());
        Ood captive = ood(h, 1, 1, Condition.CAPTIVE);
        ServerPlayer p = player(h, 0);
        BlockPos at = h.absolutePos(brain);
        h.assertTrue(Communion.begin(level, at, p.getUUID()).isPresent(), "began under a damper");
        h.setBlock(damper, Blocks.AIR);
        TestArea.whenLoaded(h, A, B, 1, () -> h.assertTrue(Communion.begin(level, at, p.getUUID()).isEmpty(), "refused"));
        h.succeedWhen(() -> {
            h.assertTrue(captive.condition() == Condition.FREE, "still captive");
            h.setBlock(brain, Blocks.AIR);
            level.getServer().getPlayerList().remove(p);
        });
    }

    @GameTest(template = EMPTY, batch = "ood_kindness")
    public static void foodAndASphere(GameTestHelper h) {
        ServerLevel level = fresh(h);
        Ood o = ood(h, 2, 2, Condition.WILD);
        ServerPlayer p = player(h, 0);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 4));
        o.mobInteract(p, InteractionHand.MAIN_HAND);
        o.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(p.getMainHandItem().getCount() == 3, "one meal a day when well");
        h.assertTrue(OodSong.score(level, p.getUUID()) == OodData.tuning().regard().fed(), "one kindness a day");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(OodContent.SPHERE.get()));
        o.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(o.condition() == Condition.WILD, "took a sphere from a stranger");
        OodSong.change(level, p.getUUID(), 50);
        o.mobInteract(p, InteractionHand.MAIN_HAND);
        h.assertTrue(o.condition() == Condition.FREE && p.getMainHandItem().isEmpty(), "didn't take a friend's sphere");
        level.getServer().getPlayerList().remove(p);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "ood_save")
    public static void survivesASave(GameTestHelper h) {
        ServerLevel level = fresh(h);
        Ood o = ood(h, 2, 2, Condition.CAPTIVE);
        ServerPlayer p = player(h, 0);
        o.setRole(TardisRB.id("elder"));
        o.command(p, TardisRB.id("gather"));
        o.carried().addItem(new ItemStack(Items.EMERALD, 5));
        String name = o.getName().getString();
        CompoundTag tag = new CompoundTag();
        o.saveWithoutId(tag);
        Ood back = OodContent.OOD.get().create(level);
        back.load(tag);
        h.assertTrue(back.condition() == Condition.CAPTIVE && back.role().equals(TardisRB.id("elder"))
                && back.greatBrain() && back.order().equals(o.order()) && back.anchor().equals(o.anchor())
                && back.carried().countItem(Items.EMERALD) == 5 && back.getName().getString().equals(name),
                "came back different: " + tag);
        level.getServer().getPlayerList().remove(p);
        OodSong.calm(level);
        h.succeed();
    }

    /** The Beast reaches Ood deep down; a damper keeps it out. */
    @GameTest(template = EMPTY, batch = "ood_beast")
    public static void outsideMindsAndDreams(GameTestHelper h) {
        ServerLevel level = fresh(h);
        Ood o = ood(h, 2, 2, Condition.FREE);
        var beast = OodData.influence(TardisRB.id("beast")).orElseThrow();
        h.assertTrue(beast.reach().orElseThrow().maxY() < 0 && !beast.grief(), "the Beast is deep down");
        h.assertFalse(beast.reach().orElseThrow().covers(o), "not under open sky, however low the ground is");
        h.assertTrue("n".equals(Dream.Way.direction(0, -10)) && "e".equals(Dream.Way.direction(10, 0))
                && "sw".equals(Dream.Way.direction(-10, 10)), "directions");
        ServerPlayer p = player(h, 100);
        o.setRole(TardisRB.id("elder"));
        h.assertTrue(OodNet.choices(o, p).stream().anyMatch(c -> c.id().equals(OodNet.DREAM) && c.why().isEmpty()),
                "an elder tells kin its dream");
        OodSong.dreamt(level, p);
        h.assertTrue(OodNet.choices(o, p).stream().anyMatch(c -> c.id().equals(OodNet.DREAM) && c.why().isPresent()),
                "once a day");
        level.getServer().getPlayerList().remove(p);
        h.succeed();
    }
}
