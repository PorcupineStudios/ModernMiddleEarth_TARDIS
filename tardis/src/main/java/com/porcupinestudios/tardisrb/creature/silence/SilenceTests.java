package com.porcupinestudios.tardisrb.creature.silence;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.ringbearer.api.gametest.TestArea;
import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.creature.silence.block.TallyWallBlock;
import com.porcupinestudios.tardisrb.creature.silence.block.TransmitterBlock;
import com.porcupinestudios.tardisrb.creature.silence.block.TrapCameraBlock;
import com.porcupinestudios.tardisrb.creature.silence.block.TrapCameraBlockEntity;
import com.porcupinestudios.tardisrb.creature.silence.item.EyeDriveItem;
import com.porcupinestudios.tardisrb.creature.silence.item.NanoRecorderItem;
import com.porcupinestudios.tardisrb.creature.silence.item.PhotographItem;
import com.porcupinestudios.tardisrb.event.JumpEvent;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Silence, slice 1 done-when (docs/plans/silence.md): seen, forgotten, and what is left behind; suggestions
 * obeyed, resisted and exposed; the discharge and how to break it; other mobs forgetting; the broadcast; confession;
 * the nest. Every test is its own batch in a closed dark room, so no Silent is seen by another test's player.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SilenceTests {
    private static final String EMPTY = "empty";

    private SilenceTests() {}

    // ------------------------------------------------------------------ props

    /** A closed stone room round the plot: floor at y 1, 12 x 12, {@code h} high inside. */
    private static void room(GameTestHelper h, int height) {
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                for (int y = 1; y <= height + 2; y++) {
                    boolean wall = Math.abs(x) == 6 || Math.abs(z) == 6 || y == 1 || y == height + 2;
                    h.setBlock(new BlockPos(x, y, z), wall ? Blocks.STONE : Blocks.AIR);
                }
            }
        }
    }

    /** Nothing of ours stays behind: it would be saved with its chunk and turn up in a later test near by. */
    private static void clear(GameTestHelper h) {
        for (SilentEntity s : java.util.Set.copyOf(SilentEntity.in(h.getLevel()))) {
            s.discard();
        }
        h.getLevel().getEntitiesOfClass(OrderAgent.class, new net.minecraft.world.phys.AABB(h.absolutePos(
                BlockPos.ZERO)).inflate(64)).forEach(OrderAgent::discard);
    }

    private static void run(GameTestHelper h, int height, Runnable body) {
        TestArea.whenLoaded(h, new BlockPos(-6, 0, -6), new BlockPos(6, 12, 6), 1, () -> {
            clear(h);
            room(h, height);
            body.run();
        });
    }

    /** Players who stay where they are when they forget, so a test can go on looking. */
    private static final java.util.Set<UUID> STEADY = new java.util.HashSet<>();

    static {
        LostTime.unless(p -> STEADY.contains(p.getUUID()));
    }

    /** A survival player who loses no time, in the level, looking south (+z) from the room's middle. */
    private static ServerPlayer player(GameTestHelper h, String name) {
        ServerPlayer p = somebody(h, name);
        STEADY.add(p.getUUID());
        return p;
    }

    private static ServerPlayer somebody(GameTestHelper h, String name) {
        ServerLevel level = h.getLevel();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer p = new ServerPlayer(level.getServer(), level, cookie.gameProfile(),
                ClientInformation.createDefault());
        Connection c = new Connection(PacketFlow.SERVERBOUND) {
            @Override
            public void send(Packet<?> packet, net.minecraft.network.PacketSendListener listener, boolean flush) {}
        };
        new EmbeddedChannel(c);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(c);
        level.getServer().getPlayerList().placeNewPlayer(c, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        Vec3 at = h.absoluteVec(new Vec3(0.5, 2, 0.5));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        p.setYHeadRot(0);
        return p;
    }

    private static void look(ServerPlayer p, float yaw) {
        p.setYRot(yaw);
        p.setYHeadRot(yaw);
        p.setXRot(0);
    }

    /** A Silent that stands where it is put. */
    private static SilentEntity silent(GameTestHelper h, int x, int z) {
        SilentEntity s = h.spawn(Silence.SILENT.get(), new BlockPos(x, 2, z));
        s.setNoAi(true);
        return s;
    }

    private static void done(GameTestHelper h, ServerPlayer p) {
        clear(h);
        h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    private static Suggestion suggestion(String id) {
        return Suggestion.get(TardisRB.id(id)).orElseThrow(() -> new IllegalStateException("no suggestion " + id));
    }

    // ------------------------------------------------------------------ data

    @GameTest(template = EMPTY, batch = "silence_data")
    public static void silenceLoads(GameTestHelper h) {
        h.assertTrue(SilenceTuning.get().whisper().openings().size() == 6, "settings read: "
                + SilenceTuning.get().whisper());
        h.assertTrue(Suggestion.all().size() >= 8, "suggestions read: " + Suggestion.all().keySet());
        h.assertTrue(SilenceTuning.get().haunt().count(10) == 0 && SilenceTuning.get().haunt().count(60) == 2
                && SilenceTuning.get().haunt().count(100) == 3, "attention tiers");
        SilenceMemory m = new SilenceMemory();
        m.encounters = 4;
        m.pending.add(new SilenceMemory.Pending(TardisRB.id("leave"), GlobalPos.of(h.getLevel().dimension(),
                BlockPos.ZERO), 7, 0));
        var tag = SilenceMemory.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, m).getOrThrow();
        SilenceMemory back = SilenceMemory.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag).getOrThrow();
        h.assertTrue(back.encounters == 4 && back.pending.size() == 1 && back.pending.get(0).delay == 7,
                "memory survives saving");
        h.succeed();
    }

    // ------------------------------------------------------------------ seeing and forgetting

    @GameTest(template = EMPTY, batch = "silence_forget", timeoutTicks = 200)
    public static void seenThenForgotten(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Amy");
            p.getInventory().add(new ItemStack(Silence.NANO_RECORDER.get()));
            SilentEntity s = silent(h, 0, 4);
            h.startSequence().thenWaitUntil(() -> h.assertTrue(Perception.witnessing(p), "sees it"))
                    .thenExecute(() -> {
                        h.assertTrue(s.observed() || s.tickCount < 5, "it knows");
                        h.assertTrue(Silence.memory(p).encounters == 0, "not over yet");
                        look(p, 180);
                    })
                    .thenWaitUntil(() -> h.assertFalse(Perception.witnessing(p), "forgets it"))
                    .thenExecute(() -> {
                        h.assertTrue(Silence.memory(p).encounters == 1, "one encounter");
                        Recordings r = NanoRecorderItem.of(Evidence.find(p, NanoRecorderItem.class));
                        h.assertTrue(r.unheard() == 1 && r.entries().size() == 1, "recorded: " + r);
                        h.assertTrue(r.entries().get(0).distance() <= 5, "how near: " + r);
                        done(h, p);
                    });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_walls", timeoutTicks = 200)
    public static void wallsHideGlassDoesNot(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Rory");
            SilentEntity s = silent(h, 0, 4);
            for (int y = 2; y <= 5; y++) {
                for (int x = -5; x <= 5; x++) {
                    h.setBlock(new BlockPos(x, y, 2), Blocks.STONE);
                }
            }
            h.assertFalse(Perception.sees(p, s), "stone hides it");
            for (int y = 2; y <= 5; y++) {
                for (int x = -5; x <= 5; x++) {
                    h.setBlock(new BlockPos(x, y, 2), Blocks.GLASS);
                }
            }
            h.assertTrue(Perception.sees(p, s), "glass doesn't");
            look(p, 90);
            h.assertFalse(Perception.sees(p, s), "not in view");
            done(h, p);
        });
    }

    @GameTest(template = EMPTY, batch = "silence_drive", timeoutTicks = 200)
    public static void eyeDriveRemembers(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Kovarian");
            ItemStack drive = new ItemStack(Silence.EYE_DRIVE.get());
            p.setItemSlot(EquipmentSlot.HEAD, drive);
            h.assertTrue(Perception.remembers(p), "a working drive remembers");
            SilentEntity s = silent(h, 0, 4);
            p.hurt(Silence.damage(h.getLevel(), s), 1);
            EyeDriveItem.overload(p, s);
            h.assertTrue(p.getItemBySlot(EquipmentSlot.HEAD).getDamageValue() >= 60, "the discharge wears it: "
                    + p.getItemBySlot(EquipmentSlot.HEAD).getDamageValue());
            drive.setDamageValue(drive.getMaxDamage() - 1);
            h.assertFalse(Perception.remembers(p), "a dead one doesn't");
            done(h, p);
        });
    }

    @GameTest(template = EMPTY, batch = "silence_mobs", timeoutTicks = 200)
    public static void mobsForgetToo(GameTestHelper h) {
        run(h, 4, () -> {
            SilentEntity s = silent(h, 0, 4);
            IronGolem g = h.spawn(EntityType.IRON_GOLEM, new BlockPos(0, 2, -3));
            g.setNoAi(true);
            g.setTarget(s);
            h.assertTrue(g.getTarget() == s, "the golem sees it and goes for it");
            for (int y = 2; y <= 5; y++) {
                for (int x = -5; x <= 5; x++) {
                    h.setBlock(new BlockPos(x, y, 1), Blocks.STONE);
                }
            }
            h.startSequence().thenWaitUntil(() -> h.assertTrue(g.getTarget() == null, "out of sight, out of mind"))
                    .thenExecute(() -> {
                        g.setTarget(s);
                        h.assertTrue(g.getTarget() == null, "can't set out after what it can't see");
                    }).thenSucceed();
        });
    }

    // ------------------------------------------------------------------ coming round elsewhere

    @GameTest(template = EMPTY, batch = "silence_wake", timeoutTicks = 400)
    public static void aGlimpseAndYouAreSomewhereElse(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TestArea.whenLoaded(h, new BlockPos(-26, 0, -26), new BlockPos(26, 5, 26), 1, () -> {
            clear(h);
            // two halls and a door between them; the one to the north has a crafting table in a corner
            for (int x = -25; x <= 25; x++) {
                for (int z = -25; z <= 25; z++) {
                    boolean wall = Math.abs(x) == 25 || Math.abs(z) == 25 || z == -6;
                    for (int y = 1; y <= 5; y++) {
                        h.setBlock(new BlockPos(x, y, z), y == 1 || y == 5 || wall ? Blocks.STONE : Blocks.AIR);
                    }
                }
            }
            BlockState door = Blocks.OAK_DOOR.defaultBlockState();
            h.setBlock(new BlockPos(0, 2, -6), door);
            h.setBlock(new BlockPos(0, 3, -6), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
            BlockPos table = new BlockPos(20, 2, -20);
            h.setBlock(table, Blocks.CRAFTING_TABLE);
            ServerPlayer p = somebody(h, "Amelia");
            p.getInventory().add(new ItemStack(Silence.NANO_RECORDER.get()));
            Vec3 from = p.position();
            long day = level.getServer().overworld().getDayTime();
            boolean alone = level.getServer().getPlayerList().getPlayerCount() == 1;
            SilentEntity s = silent(h, 0, 5);
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(LostTime.gone(p), "a glimpse is enough"))
                    .thenExecute(() -> h.assertFalse(p.hurt(p.damageSources().generic(), 4), "nothing hurts meanwhile"))
                    .thenWaitUntil(() -> h.assertFalse(LostTime.gone(p), "comes round"))
                    .thenExecute(() -> {
                        double d = p.position().distanceTo(from);
                        h.assertTrue(d >= 11 && d <= 37, "somewhere near by: " + d);
                        h.assertTrue(p.getZ() < from.z - 6, "through the door, where it can't be seen: "
                                + p.position().subtract(from));
                        h.assertFalse(Perception.sees(p, s), "it isn't there");
                        h.assertTrue(level.noCollision(p), "there is room to stand");
                        h.assertTrue(p.getFoodData().getFoodLevel() < 20 && p.getFoodData().getFoodLevel() >= 7,
                                "hungrier: " + p.getFoodData().getFoodLevel());
                        long lost = level.getServer().overworld().getDayTime() - day;
                        h.assertTrue(!alone || lost >= 600 && lost < 3200, "later than it was: " + lost);
                        h.assertTrue(NanoRecorderItem.of(Evidence.find(p, NanoRecorderItem.class)).unheard() == 1,
                                "only the recorder knows");
                        h.assertTrue(s.leaving(), "and it goes");
                        // where people stand is likelier than the bare floor
                        int stops = 0;
                        p.moveTo(from.x, from.y, from.z, 0, 0);
                        long began = System.nanoTime();
                        for (int i = 0; i < 20; i++) {
                            WakeSpots.Spot spot = WakeSpots.find(p, List.of(s));
                            h.assertTrue(spot != null, "there is always a place here");
                            if (BlockPos.containing(spot.at()).distSqr(h.absolutePos(table)) <= 1.1
                                    || BlockPos.containing(spot.at()).distManhattan(h.absolutePos(new BlockPos(0, 2,
                                            -6))) <= 1) {
                                stops++;
                            }
                        }
                        TardisRB.LOG.info("[silence] a place to come round takes {} ms", (System.nanoTime() - began)
                                / 20 / 1_000_000.0);
                        h.assertTrue(stops >= 10, "at the table or the door: " + stops + " of 20");
                        if (alone) {
                            level.getServer().overworld().setDayTime(day);
                        }
                        done(h, p);
                    });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_shut_in", timeoutTicks = 300)
    public static void aPhotographKeepsYouThere(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = somebody(h, "Canton");
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Silence.PHOTOGRAPH.get()));
            Vec3 from = p.position();
            SilentEntity s = silent(h, 0, 4);
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(Perception.witnessing(p), "sees it"))
                    .thenIdle(40)
                    .thenExecute(() -> {
                        h.assertTrue(Perception.remembers(p) && Perception.witnessing(p) && !LostTime.gone(p)
                                && p.position().distanceTo(from) < 0.5, "and goes on seeing it");
                        for (int i = 0; i < 4; i++) {
                            PhotographItem.singe(p);
                        }
                        h.assertFalse(PhotographItem.held(p).isEmpty(), "singed");
                        // put away: gone. There is nowhere to go in here, so they only turn round
                        p.getInventory().setItem(20, p.getOffhandItem().copy());
                        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    })
                    .thenWaitUntil(() -> h.assertTrue(LostTime.gone(p), "not with it in a pocket"))
                    .thenWaitUntil(() -> h.assertFalse(LostTime.gone(p), "comes round"))
                    .thenExecute(() -> {
                        h.assertFalse(Perception.sees(p, s), "facing away");
                        s.discard();
                        done(h, p);
                    });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_struck", timeoutTicks = 300)
    public static void whatItDidInBetweenDoesNotKill(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = somebody(h, "Joy");
            p.setHealth(9);
            SilentEntity s = silent(h, 0, 4);
            s.setTarget(p);
            look(p, 180);
            h.startSequence()
                    // nothing hurts a player who has only just joined
                    .thenIdle(65)
                    .thenExecute(() -> look(p, 0))
                    .thenWaitUntil(() -> h.assertTrue(LostTime.gone(p), "gone"))
                    .thenExecute(() -> h.assertTrue(p.getHealth() < 9 && p.getHealth() >= 6.9F, "hurt, not killed: "
                            + p.getHealth()))
                    .thenWaitUntil(() -> h.assertFalse(LostTime.gone(p), "comes round"))
                    .thenExecute(() -> {
                        h.assertTrue(s.getTarget() == null, "it is done with them");
                        s.discard();
                        done(h, p);
                    });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_camera", timeoutTicks = 200)
    public static void theTrapCameraCatchesOne(GameTestHelper h) {
        run(h, 4, () -> {
            BlockPos at = new BlockPos(0, 2, 0);
            h.setBlock(at, Silence.TRAP_CAMERA.get().defaultBlockState().setValue(TrapCameraBlock.FACING,
                    net.minecraft.core.Direction.SOUTH));
            BlockPos abs = h.absolutePos(at);
            ServerPlayer p = player(h, "Melody");
            Vec3 aside = h.absoluteVec(new Vec3(-3.5, 2, -3.5));
            p.moveTo(aside.x, aside.y, aside.z, 180, 0);
            look(p, 180);
            var hit = new BlockHitResult(Vec3.atCenterOf(abs), net.minecraft.core.Direction.UP, abs, false);
            var camera = (TrapCameraBlockEntity) h.getLevel().getBlockEntity(abs);
            SilentEntity behind = silent(h, 0, -4);
            SilentEntity[] s = {null};
            h.startSequence()
                    .thenExecute(() -> {
                        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER, 10));
                        h.getBlockState(at).useItemOn(p.getMainHandItem(), h.getLevel(), p, InteractionHand.MAIN_HAND,
                                hit);
                        h.assertTrue(camera.film() == 8 && p.getMainHandItem().getCount() == 2, "eight sheets: "
                                + camera.film());
                    })
                    .thenIdle(12)
                    .thenExecute(() -> {
                        h.assertTrue(camera.print().isEmpty(), "nothing in front of it");
                        behind.discard();
                        s[0] = silent(h, 0, 4);
                    })
                    .thenWaitUntil(() -> h.assertTrue(h.getBlockState(at).getValue(TrapCameraBlock.PRINT), "click"))
                    .thenExecute(() -> {
                        h.assertTrue(camera.film() == 7 && h.getBlockState(at).getValue(TrapCameraBlock.FLASH),
                                "a flash, one sheet less");
                        h.assertTrue(s[0].leaving(), "it doesn't care to be photographed");
                        s[0].discard();
                        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                        h.getBlockState(at).useWithoutItem(h.getLevel(), p, hit);
                        h.assertTrue(p.getMainHandItem().is(Silence.PHOTOGRAPH.get()) && Perception.remembers(p),
                                "in hand, it is remembered");
                    })
                    .thenIdle(8)
                    .thenExecute(() -> {
                        BlockState b = h.getBlockState(at);
                        h.assertFalse(b.getValue(TrapCameraBlock.PRINT) || b.getValue(TrapCameraBlock.FLASH), "dark");
                        done(h, p);
                    });
        });
    }

    // ------------------------------------------------------------------ suggestions

    @GameTest(template = EMPTY, batch = "silence_whisper", timeoutTicks = 400)
    public static void whisperedSuggestionIsObeyed(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Canton");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            SilentEntity s = h.spawn(Silence.SILENT.get(), new BlockPos(0, 2, 4));
            h.startSequence()
                    .thenWaitUntil(() -> {
                        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, s.getEyePosition());
                        var w = Perception.witness(p);
                        h.assertTrue(w != null && w.suggestion != null, "it plants a suggestion; mode " + s.mode());
                    })
                    .thenExecute(() -> {
                        // which one is chance: this test wants "put that down"
                        Perception.witness(p).suggestion = TardisRB.id("put_that_down");
                        s.discard();
                    })
                    .thenWaitUntil(() -> h.assertTrue(Silence.memory(p).pending.size() == 1, "carried after forgetting"))
                    .thenExecute(() -> {
                        h.assertFalse(Suggestions.open(p), "none again so soon");
                        Silence.memory(p).pending.get(0).delay = 0;
                    })
                    .thenWaitUntil(() -> h.assertTrue(p.getMainHandItem().isEmpty(), "the sword is put down"))
                    .thenExecute(() -> {
                        h.assertTrue(Silence.memory(p).pending.isEmpty(), "obeyed once");
                        done(h, p);
                    });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_playback")
    public static void playbackFreesYou(GameTestHelper h) {
        ServerPlayer p = player(h, "River");
        ResourceLocation id = TardisRB.id("no_hand_raised");
        GlobalPos here = GlobalPos.of(h.getLevel().dimension(), p.blockPosition());
        Silence.memory(p).pending.add(new SilenceMemory.Pending(id, here, 0, 1));
        h.assertTrue(Suggestions.pacified(p), "can't raise a hand");
        SilentEntity s = silent(h, 0, 4);
        float before = s.getHealth();
        s.hurt(p.damageSources().playerAttack(p), 5);
        h.assertTrue(s.getHealth() == before, "the blow stops short");
        ItemStack rec = new ItemStack(Silence.NANO_RECORDER.get());
        rec.set(Silence.RECORDINGS.get(), Recordings.EMPTY.with(new Recordings.Entry(0, 1, 4, 3, 0, Optional.of(id),
                false), 8));
        p.setItemInHand(InteractionHand.MAIN_HAND, rec);
        rec.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        h.assertTrue(NanoRecorderItem.of(rec).unheard() == 0, "heard");
        h.assertFalse(Suggestions.pacified(p), "free of it");
        s.hurt(p.damageSources().playerAttack(p), 5);
        h.assertTrue(s.getHealth() < before, "and it bleeds");
        s.discard();
        done(h, p);
    }

    @GameTest(template = EMPTY, batch = "silence_actions")
    public static void suggestionsDoWhatTheySay(GameTestHelper h) {
        room(h, 4);
        ServerPlayer p = player(h, "Vincent");
        ServerLevel level = h.getLevel();
        GlobalPos here = GlobalPos.of(level.dimension(), p.blockPosition());
        BlockState door = Blocks.OAK_DOOR.defaultBlockState();
        h.setBlock(new BlockPos(1, 2, 0), door);
        h.setBlock(new BlockPos(1, 3, 0), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        suggestion("open_doors").action().tick(p, here, 0);
        h.assertTrue(h.getBlockState(new BlockPos(1, 2, 0)).getValue(net.minecraft.world.level.block.DoorBlock.OPEN),
                "the door is opened");
        h.setBlock(new BlockPos(-2, 2, 0), Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true));
        suggestion("put_out_lights").action().tick(p, here, 0);
        h.assertFalse(h.getBlockState(new BlockPos(-2, 2, 0)).getValue(CandleBlock.LIT), "the candle is put out");
        suggestion("sleep").action().tick(p, here, 0);
        h.assertTrue(p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "tired");
        done(h, p);
    }

    // ------------------------------------------------------------------ the fight

    @GameTest(template = EMPTY, batch = "silence_strike", timeoutTicks = 400)
    public static void dischargeDrawsTheLight(GameTestHelper h) {
        run(h, 4, () -> {
            BlockPos candle = new BlockPos(3, 2, 3);
            h.setBlock(candle, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, true));
            ServerPlayer p = player(h, "Joy");
            SilentEntity s = h.spawn(Silence.SILENT.get(), new BlockPos(0, 2, 4));
            s.setTarget(p);
            boolean[] dark = {false};
            h.startSequence()
                    .thenWaitUntil(() -> {
                        dark[0] |= !h.getBlockState(candle).getValue(CandleBlock.LIT);
                        h.assertTrue(p.getHealth() < p.getMaxHealth(), "struck; mode " + s.mode());
                    })
                    .thenExecute(() -> {
                        h.assertTrue(dark[0], "the light went out while it charged");
                        s.discard();
                    })
                    .thenWaitUntil(() -> h.assertTrue(h.getBlockState(candle).getValue(CandleBlock.LIT), "and came back"))
                    .thenExecute(() -> done(h, p));
        });
    }

    @GameTest(template = EMPTY, batch = "silence_flinch", timeoutTicks = 300)
    public static void aHardBlowBreaksTheCharge(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Danny");
            SilentEntity s = h.spawn(Silence.SILENT.get(), new BlockPos(0, 2, 4));
            s.setTarget(p);
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(s.mode() == SilentEntity.Mode.CHARGE, "charging"))
                    .thenExecute(() -> s.hurt(p.damageSources().playerAttack(p), 8))
                    .thenIdle(3)
                    .thenExecute(() -> {
                        h.assertTrue(s.mode() != SilentEntity.Mode.CHARGE || s.modeTicks() < 4, "broken off");
                        h.assertTrue(p.getHealth() == p.getMaxHealth(), "unhurt");
                        s.discard();
                        done(h, p);
                    });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_order", timeoutTicks = 400)
    public static void theOrderIsRecordedAndBroadcast(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Neil");
            ItemStack rec = new ItemStack(Silence.NANO_RECORDER.get());
            p.setItemInHand(InteractionHand.MAIN_HAND, rec);
            SilentEntity s = silent(h, 0, 4);
            BlockPos set = new BlockPos(-3, 2, 0);
            IronGolem[] golem = {null};
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(s.observed(), "seen"))
                    .thenExecute(() -> {
                        s.hurt(p.damageSources().playerAttack(p), s.getMaxHealth() * 0.8F);
                        h.assertTrue(s.isAlive(), "wounded, not dead");
                        look(p, 180);
                    })
                    .thenWaitUntil(() -> h.assertTrue(NanoRecorderItem.of(p.getMainHandItem()).hasOrder(),
                            "the words are on the recorder"))
                    .thenExecute(() -> {
                        h.setBlock(set, Silence.TRANSMITTER.get());
                        BlockPos abs = h.absolutePos(set);
                        h.getBlockState(set).useItemOn(p.getMainHandItem(), h.getLevel(), p, InteractionHand.MAIN_HAND,
                                new BlockHitResult(Vec3.atCenterOf(abs), net.minecraft.core.Direction.UP, abs, false));
                        h.assertTrue(h.getBlockState(set).getValue(TransmitterBlock.LOADED), "it takes the words");
                        h.assertFalse(h.getBlockState(set).getValue(TransmitterBlock.LIT), "but has no power");
                        h.setBlock(set.west(), Blocks.REDSTONE_BLOCK);
                        h.assertTrue(h.getBlockState(set).getValue(TransmitterBlock.LIT), "on the air");
                    })
                    .thenWaitUntil(() -> h.assertTrue(Broadcasts.reaches(h.getLevel(), s.position()), "heard here"))
                    .thenExecute(() -> {
                        golem[0] = h.spawn(EntityType.IRON_GOLEM, new BlockPos(0, 2, -2));
                        golem[0].setNoAi(true);
                    })
                    .thenWaitUntil(() -> h.assertTrue(golem[0].getTarget() == s, "the golem obeys"))
                    .thenExecute(() -> {
                        h.setBlock(set, Blocks.AIR);
                        h.assertFalse(Broadcasts.reaches(h.getLevel(), s.position()), "off the air");
                        done(h, p);
                    });
        });
    }

    // ------------------------------------------------------------------ confession, nest, haunting

    @GameTest(template = EMPTY, batch = "silence_confess")
    public static void confessionTakesParadoxAndMemory(GameTestHelper h) {
        ServerPlayer p = player(h, "Tasha");
        p.setExperienceLevels(10);
        Paradox paradox = Paradox.get(p.server);
        paradox.setInstability(p.server, p.getUUID(), 40);
        SilentEntity s = silent(h, 0, 3);
        h.assertTrue(Confession.hear(s, p), "heard");
        h.assertTrue(Math.abs(paradox.instability(p.server, p.getUUID()) - 20) < 0.5, "half the instability is gone: "
                + paradox.instability(p.server, p.getUUID()));
        h.assertTrue(p.experienceLevel == 7, "it costs memories: "
                + p.experienceLevel);
        h.assertFalse(Confession.hear(s, p), "once each");
        s.discard();
        done(h, p);
    }

    @GameTest(template = EMPTY, batch = "silence_nest", timeoutTicks = 400)
    public static void coreFillsItsNest(GameTestHelper h) {
        run(h, 6, () -> {
            BlockPos core = new BlockPos(0, 2, 0);
            h.setBlock(core, Silence.FILTER_CORE.get());
            BlockPos abs = h.absolutePos(core);
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(Nests.count(h.getLevel(), abs) >= 3, "sleepers: "
                            + Nests.count(h.getLevel(), abs)))
                    .thenExecute(() -> {
                        List<SilentEntity> sleepers = SilentEntity.in(h.getLevel()).stream()
                                .filter(s -> abs.equals(s.nest())).toList();
                        for (SilentEntity s : sleepers) {
                            h.assertTrue(s.mode() == SilentEntity.Mode.ROOST, "asleep: " + s.mode());
                            h.assertTrue(s.getY() > abs.getY() + 2, "up by the ceiling");
                        }
                        h.assertTrue(Nests.near(h.getLevel(), Vec3.atCenterOf(abs)), "a nest is here");
                        h.setBlock(core, Blocks.AIR);
                        h.assertFalse(Nests.near(h.getLevel(), Vec3.atCenterOf(abs)), "and gone");
                        for (SilentEntity s : sleepers) {
                            h.assertTrue(s.mode() != SilentEntity.Mode.ROOST && s.nest() == null, "awake, homeless");
                        }
                        clear(h);
                    }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "silence_haunt", timeoutTicks = 200)
    public static void theyComeUnseen(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TestArea.whenLoaded(h, new BlockPos(-32, 0, -32), new BlockPos(32, 4, 32), 1, () -> {
            for (int x = -28; x <= 28; x++) {
                for (int z = -28; z <= 28; z++) {
                    h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                    for (int y = 2; y <= 5; y++) {
                        h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                    }
                    h.setBlock(new BlockPos(x, 6, z), Blocks.STONE);
                }
            }
            ServerPlayer p = player(h, "Clara");
            BlockPos at = null;
            for (int i = 0; i < 20 && at == null; i++) {
                at = Haunting.spot(p);
            }
            if (at != null) {
                Vec3 spot = Vec3.atBottomCenterOf(at);
                h.assertFalse(Perception.spotSeen(level, spot, 48), "nobody is looking there");
                double d = Math.sqrt(at.distToCenterSqr(p.position()));
                h.assertTrue(d > 8 && d < 30, "near, not on top of them: " + d);
            }
            h.assertTrue(at != null, "a place to stand");
            done(h, p);
        });
    }

    @GameTest(template = EMPTY, batch = "silence_template")
    public static void nestTemplateHasItsCore(GameTestHelper h) {
        var t = h.getLevel().getStructureManager().get(TardisRB.id("silence/nest"));
        h.assertTrue(t.isPresent(), "template there");
        h.assertTrue(t.get().filterBlocks(BlockPos.ZERO, new net.minecraft.world.level.levelgen.structure.templatesystem
                .StructurePlaceSettings(), Silence.FILTER_CORE.get()).size() == 1, "one core");
        h.assertTrue(h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .containsKey(TardisRB.id("silence_nest")), "structure registered");
        h.succeed();
    }

    // ------------------------------------------------------------------ aboard a TARDIS

    /** The room round a test's plot passes for this TARDIS's interior while its test runs. */
    private static TardisRecord inside;
    private static net.minecraft.world.phys.AABB insideBox;

    static {
        com.porcupinestudios.tardisrb.interior.Interiors.addLocator((level, pos) -> inside != null
                && insideBox.contains(Vec3.atCenterOf(pos)) ? Optional.of(inside) : Optional.empty());
    }

    private static TardisRecord tardis(GameTestHelper h, String name) {
        return TardisManager.get(h.getLevel().getServer()).create(h.getLevel().getServer(), name, Optional.empty());
    }

    private static void forget(GameTestHelper h, TardisRecord t) {
        inside = null;
        TardisManager.get(h.getLevel().getServer()).remove(t.id());
    }

    @GameTest(template = EMPTY, batch = "silence_board", timeoutTicks = 400)
    public static void openDoorsLetOneIn(GameTestHelper h) {
        run(h, 4, () -> {
            TardisRecord t = tardis(h, "Doors ajar");
            t.setLocation(Optional.of(GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(-4, 2, -4)))));
            SilentEntity s = h.spawn(Silence.SILENT.get(), new BlockPos(4, 2, 4));
            h.startSequence().thenIdle(60)
                    .thenExecute(() -> {
                        h.assertTrue(s.isAlive() && Stowaways.count(t) == 0, "shut doors keep it out");
                        var tag = new net.minecraft.nbt.CompoundTag();
                        tag.putBoolean("open", true);
                        t.setModuleData(com.porcupinestudios.tardisrb.door.Doors.MODULE, tag);
                    })
                    .thenWaitUntil(() -> h.assertTrue(Stowaways.count(t) == 1 && s.isRemoved(), "it went aboard: "
                            + Stowaways.count(t) + " at " + h.relativePos(s.blockPosition())))
                    .thenExecute(() -> {
                        h.assertTrue(Stowaways.lifeSigns(h.getLevel().getServer(), t) == 1, "one life sign, no crew");
                        forget(h, t);
                    }).thenSucceed();
        });
    }

    @GameTest(template = EMPTY, batch = "silence_aboard", timeoutTicks = 400)
    public static void aStowawayShowsItselfAndCanBeKilled(GameTestHelper h) {
        run(h, 4, () -> {
            TardisRecord t = tardis(h, "Not alone");
            insideBox = new net.minecraft.world.phys.AABB(Vec3.atLowerCornerOf(h.absolutePos(new BlockPos(-6, 1, -6))),
                    Vec3.atLowerCornerOf(h.absolutePos(new BlockPos(7, 7, 7))));
            inside = t;
            Stowaways.set(t, 1);
            ServerPlayer p = player(h, "Adric");
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(Stowaways.show(p, t), "one steps out"))
                    .thenExecute(() -> h.assertFalse(Stowaways.show(p, t), "there was only one"))
                    .thenIdle(12)
                    .thenExecute(() -> {
                        SilentEntity s = SilentEntity.in(h.getLevel()).stream().findFirst().orElseThrow();
                        h.assertTrue(t.id().equals(s.tardis()) && Stowaways.count(t) == 1, "still counted once: "
                                + Stowaways.count(t));
                        s.hurt(h.getLevel().damageSources().genericKill(), 1000);
                        h.assertTrue(Stowaways.count(t) == 0, "dead, and off the count");
                        // one that walks in by itself is counted, and off the count when it is outside again
                        SilentEntity other = silent(h, 0, 4);
                        Stowaways.track(other, h.getLevel());
                        h.assertTrue(Stowaways.count(t) == 1, "walked in");
                        inside = null;
                        Stowaways.track(other, h.getLevel());
                        h.assertTrue(Stowaways.count(t) == 0 && other.tardis() == null, "walked out");
                        other.discard();
                        forget(h, t);
                        done(h, p);
                    });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_astray", timeoutTicks = 200)
    public static void landingsGoAstray(GameTestHelper h) {
        TardisRecord t = tardis(h, "Drifting");
        GlobalPos from = GlobalPos.of(h.getLevel().dimension(), h.absolutePos(new BlockPos(0, 2, 0)));
        var alone = NeoForge.EVENT_BUS.post(new JumpEvent.Land(t, from, from));
        h.assertTrue(alone.spot().equals(from), "nobody aboard, nothing moves");
        Stowaways.set(t, 40);
        var led = NeoForge.EVENT_BUS.post(new JumpEvent.Land(t, from, from));
        double d = Math.sqrt(led.spot().pos().distSqr(from.pos()));
        h.assertTrue(d > 20, "led astray: " + d);
        h.assertTrue(d <= SilenceTuning.get().aboard().tamperBlocks() + 64, "but not to the ends of the world: " + d);
        forget(h, t);
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "silence_wall", timeoutTicks = 200)
    public static void wallsKeepCount(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Lorna");
            ServerLevel level = h.getLevel();
            BlockPos wall = h.absolutePos(new BlockPos(0, 3, -6));
            BlockPos at = wall.south();
            h.assertFalse(TallyWallBlock.draw(level, wall, net.minecraft.core.Direction.UP, p), "walls only");
            h.assertTrue(TallyWallBlock.draw(level, wall, net.minecraft.core.Direction.SOUTH, p), "drawn");
            h.assertTrue(TallyWallBlock.draw(level, at, net.minecraft.core.Direction.SOUTH, p), "and one more");
            p.getInventory().add(new ItemStack(Silence.TALLY_MARKER.get()));
            h.assertFalse(TallyWallBlock.count(level, p.blockPosition().south()), "out of reach");
            Vec3 near = h.absoluteVec(new Vec3(0.5, 2, -3.5));
            p.moveTo(near.x, near.y, near.z, 0, 0);
            SilentEntity s = silent(h, 0, 4);
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(level.getBlockState(at).getValue(TallyWallBlock.MARKS) == 3,
                            "the wall counts the encounter: " + level.getBlockState(at)))
                    .thenExecute(() -> {
                        h.assertTrue(level.getBlockState(at).getAnalogOutputSignal(level, at) == 3, "a comparator reads it");
                        s.discard();
                        level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
                        h.assertTrue(level.getBlockState(at).isAir(), "gone with its wall");
                        done(h, p);
                    });
        });
    }

    // ------------------------------------------------------------------ the Order

    private static ItemStack recording() {
        ItemStack rec = new ItemStack(Silence.NANO_RECORDER.get());
        rec.set(Silence.RECORDINGS.get(), Recordings.EMPTY.with(new Recordings.Entry(0, 1, 4, 3, 0, Optional.empty(),
                false), 8));
        return rec;
    }

    @GameTest(template = EMPTY, batch = "silence_agents", timeoutTicks = 600)
    public static void agentsTakeRecordingsNotLives(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Dorium");
            p.setItemInHand(InteractionHand.MAIN_HAND, recording());
            p.getInventory().add(new ItemStack(Silence.PHOTOGRAPH.get()));
            h.assertTrue(OrderAgent.hasRecordings(p), "carries evidence");
            look(p, 180);
            h.assertTrue(Order.come(p, 2) >= 0, "asked for");
            h.getLevel().getEntitiesOfClass(OrderAgent.class, p.getBoundingBox().inflate(64)).forEach(
                    OrderAgent::discard);
            OrderAgent a = h.spawn(Silence.ORDER_AGENT.get(), new BlockPos(0, 2, 5));
            a.send(p);
            boolean[] shot = {false};
            h.startSequence()
                    .thenWaitUntil(() -> {
                        shot[0] |= p.getHealth() < p.getMaxHealth();
                        h.assertFalse(OrderAgent.hasRecordings(p), "searched; health " + p.getHealth());
                    })
                    .thenExecute(() -> {
                        h.assertTrue(shot[0] && p.isAlive() && p.getHealth() >= 4, "beaten, not killed: "
                                + p.getHealth());
                        h.assertTrue(Evidence.find(p, PhotographItem.class).isEmpty(), "the photograph is taken");
                        h.assertTrue(p.getMainHandItem().is(Silence.NANO_RECORDER.get()), "the recorder itself is left");
                    })
                    .thenIdle(60)
                    .thenExecute(() -> {
                        h.assertTrue(a.getTarget() == null, "and leaves them be: " + a.getTarget());
                        a.discard();
                        done(h, p);
                    });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_burn", timeoutTicks = 200)
    public static void agentsAreNotTakenAlive(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Strax");
            OrderAgent far = h.spawn(Silence.ORDER_AGENT.get(), new BlockPos(3, 2, 3));
            far.setNoAi(true);
            far.hurt(p.damageSources().playerAttack(p), 19);
            h.assertTrue(far.isAlive() && !far.burnt(), "alone, a wounded agent lives: " + far.getHealth());
            far.discard();
            SilentEntity s = silent(h, -3, 4);
            OrderAgent a = h.spawn(Silence.ORDER_AGENT.get(), new BlockPos(3, 2, 3));
            a.setNoAi(true);
            a.hurt(p.damageSources().playerAttack(p), 19);
            h.assertTrue(!a.isAlive() && a.burnt(), "near a Silent its drive burns");
            s.discard();
            done(h, p);
        });
    }

    @GameTest(template = EMPTY, batch = "silence_turned", timeoutTicks = 400)
    public static void theBroadcastTurnsAgents(GameTestHelper h) {
        run(h, 4, () -> {
            OrderAgent a = h.spawn(Silence.ORDER_AGENT.get(), new BlockPos(0, 2, -3));
            SilentEntity s = silent(h, 0, 4);
            h.assertTrue(a.isAlliedTo(s), "they serve them");
            BlockPos set = h.absolutePos(new BlockPos(5, 2, 5));
            Broadcasts.set(h.getLevel(), set, true);
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(s.getHealth() < s.getMaxHealth(), "until told otherwise"))
                    .thenExecute(() -> {
                        Broadcasts.set(h.getLevel(), set, false);
                        a.discard();
                        s.discard();
                    }).thenSucceed();
        });
    }

    // ------------------------------------------------------------------ the Confessor

    @GameTest(template = EMPTY, batch = "silence_confessor", timeoutTicks = 600)
    public static void theConfessorIsCalled(GameTestHelper h) {
        run(h, 5, () -> {
            ServerPlayer p = player(h, "Tasha");
            p.setInvulnerable(true);
            look(p, 180);
            BlockPos core = h.absolutePos(new BlockPos(3, 2, 3));
            h.assertFalse(Confessor.called(h.getLevel(), core), "nothing on the air");
            Broadcasts.set(h.getLevel(), core.above(), true);
            h.setBlock(new BlockPos(3, 2, 3), Silence.FILTER_CORE.get());
            Confessor[] c = {null};
            h.startSequence()
                    .thenWaitUntil(() -> {
                        for (SilentEntity s : SilentEntity.in(h.getLevel())) {
                            if (s instanceof Confessor x) {
                                c[0] = x;
                            }
                        }
                        h.assertTrue(c[0] != null, "it answers");
                    })
                    .thenExecute(() -> {
                        Broadcasts.set(h.getLevel(), core.above(), false);
                        h.setBlock(new BlockPos(3, 2, 3), Blocks.AIR);
                        for (SilentEntity s : java.util.Set.copyOf(SilentEntity.in(h.getLevel()))) {
                            if (s != c[0]) {
                                s.discard();
                            }
                        }
                        h.getLevel().getEntitiesOfClass(OrderAgent.class, p.getBoundingBox().inflate(32))
                                .forEach(OrderAgent::discard);
                        // unseen, it steps behind them
                        c[0].setNoAi(true);
                        Vec3 far = h.absoluteVec(new Vec3(4.5, 2, 4.5));
                        c[0].moveTo(far.x, far.y, far.z);
                        h.assertTrue(c[0].stepBehind(h.getLevel(), p), "room behind them");
                        Vec3 off = c[0].position().subtract(p.position());
                        h.assertTrue(off.length() < 4 && off.dot(p.getViewVector(1)) < 0, "behind: " + off);
                        // seen, it commands
                        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                        h.assertTrue(c[0].command(h.getLevel()) == 0 && !p.getMainHandItem().isEmpty(),
                                "not without being looked at");
                        look(p, 0);
                    })
                    .thenWaitUntil(() -> h.assertTrue(c[0].observed(), "seen"))
                    .thenExecute(() -> {
                        h.assertTrue(c[0].command(h.getLevel()) == 1 && p.getMainHandItem().isEmpty(), "obeyed");
                        // two thirds down it calls others
                        c[0].setTarget(p);
                        c[0].hurt(p.damageSources().genericKill(), c[0].getMaxHealth() * 0.4F);
                        h.assertTrue(c[0].isAlive(), "still standing");
                        for (SilentEntity s : java.util.Set.copyOf(SilentEntity.in(h.getLevel()))) {
                            s.discard();
                        }
                        done(h, p);
                    });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_master", timeoutTicks = 200)
    public static void theConfessorsDriveIsUnnoticed(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Madame");
            ItemStack drive = new ItemStack(Silence.CONFESSOR_DRIVE.get());
            p.setItemSlot(EquipmentSlot.HEAD, drive);
            SilentEntity s = h.spawn(Silence.SILENT.get(), new BlockPos(0, 2, 4));
            h.assertTrue(Perception.remembers(p) && EyeDriveItem.unnoticed(p), "remembers, unnoticed");
            float before = p.getHealth();
            EyeDriveItem.overload(p, s);
            h.assertTrue(p.getHealth() == before && drive.getDamageValue() == 0, "no lightning finds it");
            h.startSequence().thenIdle(60).thenExecute(() -> {
                h.assertTrue(Perception.witnessing(p), "it is looked at");
                h.assertTrue(s.getTarget() == null, "and does not mind");
                s.discard();
                done(h, p);
            });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_spared", timeoutTicks = 700)
    public static void aTurnedBackIsSpared(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Clara");
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 2000, 4));
            SilentEntity s = h.spawn(Silence.SILENT.get(), new BlockPos(0, 2, 4));
            h.startSequence().thenIdle(5)
                    .thenExecute(() -> {
                        s.hurt(p.damageSources().playerAttack(p), 1);
                        look(p, 180);
                    })
                    .thenWaitUntil(() -> h.assertTrue(s.getTarget() == p, "it fights back"))
                    .thenWaitUntil(() -> {
                        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                                p.getEyePosition().scale(2).subtract(s.getEyePosition()));
                        h.assertTrue(s.isRemoved() || s.getTarget() == null, "it lets them go");
                    })
                    .thenIdle(20)
                    .thenExecute(() -> {
                        h.assertTrue(s.isRemoved() || s.getTarget() == null, "for good");
                        s.discard();
                        done(h, p);
                    });
        });
    }

    // ------------------------------------------------------------------ slice 4

    @GameTest(template = EMPTY, batch = "silence_meddle", timeoutTicks = 200)
    public static void controlsTurnWhenNobodyLooks(GameTestHelper h) {
        run(h, 4, () -> {
            TardisRecord t = tardis(h, "Not how I left it");
            BlockPos at = new BlockPos(0, 2, 4);
            h.setBlock(at, com.porcupinestudios.tardisrb.block.TardisBlocks.CONSOLE.get());
            var console = (com.porcupinestudios.tardisrb.block.ConsoleBlockEntity) h.getLevel().getBlockEntity(
                    h.absolutePos(at));
            console.setShown(List.of(
                    new com.porcupinestudios.tardisrb.block.ConsoleBlockEntity.Shown("tardis_rb:x_lever_1", "lever", 0,
                            0, 0, 0, 1, java.util.Map.of("0", "x0"), List.of()),
                    new com.porcupinestudios.tardisrb.block.ConsoleBlockEntity.Shown("tardis_rb:demat_lever", "lever",
                            0, 0, 0, 0, 1, java.util.Map.of("0", "jump"), List.of())));
            ServerPlayer p = player(h, "Nyssa");
            var server = h.getLevel().getServer();
            h.assertTrue(Stowaways.meddle(server, t, console).isEmpty(), "not while she watches");
            look(p, 180);
            int before = console.state("x0");
            for (int i = 0; i < 3; i++) {
                h.assertTrue(Stowaways.meddle(server, t, console).equals(Optional.of("x0")),
                        "a coordinate, never the take-off lever");
            }
            h.assertTrue(console.state("x0") != before, "it stands differently: " + console.state("x0"));
            forget(h, t);
            done(h, p);
        });
    }

    // ------------------------------------------------------------------ their ship

    @GameTest(template = EMPTY, batch = "silence_ship", timeoutTicks = 500)
    public static void theShipWantsSomeoneWhoWouldLeave(GameTestHelper h) {
        run(h, 4, () -> {
            BlockPos at = new BlockPos(0, 2, 3);
            h.setBlock(at, Silence.SHIP_CONSOLE.get());
            var ship = (com.porcupinestudios.tardisrb.creature.silence.block.ShipConsoleBlockEntity) h.getLevel()
                    .getBlockEntity(h.absolutePos(at));
            ServerPlayer p = player(h, "Craig");
            var lit = com.porcupinestudios.tardisrb.creature.silence.block.ShipConsoleBlock.LIT;
            p.setRespawnPosition(null, null, 0, false, false);
            h.assertFalse(ship.stays(p), "no home, free to go");
            h.assertTrue(h.getBlockState(at).getDestroyProgress(p, h.getLevel(), h.absolutePos(at)) == 0,
                    "live, it can't be broken");
            ship.touch(p);
            h.startSequence()
                    .thenWaitUntil(() -> h.assertTrue(p.getHealth() < p.getMaxHealth(), "it burns"))
                    .thenIdle(70)
                    .thenExecute(() -> {
                        h.assertTrue(p.isAlive() && h.getBlockState(at).getValue(lit), "thrown off, still running");
                        for (SilentEntity s : java.util.Set.copyOf(SilentEntity.in(h.getLevel()))) {
                            s.discard();
                        }
                        p.setHealth(p.getMaxHealth());
                        p.setRespawnPosition(h.getLevel().dimension(), h.absolutePos(new BlockPos(2, 2, 2)), 0, true,
                                false);
                        h.assertTrue(ship.stays(p), "lives here now");
                        Vec3 back = h.absoluteVec(new Vec3(0.5, 2, 0.5));
                        p.teleportTo(back.x, back.y, back.z);
                        ship.touch(p);
                    })
                    .thenWaitUntil(() -> h.assertFalse(h.getBlockState(at).getValue(lit), "it stops"))
                    .thenExecute(() -> {
                        ItemStack rotor = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity
                                .class, p.getBoundingBox().inflate(8)).stream().map(e -> e.getItem())
                                .filter(i -> i.is(Silence.SHIP_ROTOR.get())).findFirst().orElse(ItemStack.EMPTY);
                        var charge = rotor.get(com.porcupinestudios.ringbearer.api.ApiComponents.TIME_CHARGE.get());
                        h.assertTrue(charge != null && charge.energy() == SilenceTuning.get().ship().rotorEnergy(),
                                "the rotor comes out charged: " + charge);
                        done(h, p);
                    });
        });
    }

    @GameTest(template = EMPTY, batch = "silence_house")
    public static void theHouseHasAFloorTooMany(GameTestHelper h) {
        var t = h.getLevel().getStructureManager().get(TardisRB.id("silence/house"));
        h.assertTrue(t.isPresent(), "template there");
        h.assertTrue(t.get().filterBlocks(BlockPos.ZERO, new net.minecraft.world.level.levelgen.structure.templatesystem
                .StructurePlaceSettings(), Silence.SHIP_CONSOLE.get()).size() == 1, "one set of controls");
        h.assertTrue(h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                .containsKey(TardisRB.id("silence_house")), "structure registered");
        h.succeed();
    }

    // ------------------------------------------------------------------ the Order in towns

    /** Somebody to look like: any body will do, a colonist's needs Ring Realms. */
    private static net.minecraft.world.entity.LivingEntity somebody(GameTestHelper h) {
        var who = net.minecraft.world.entity.EntityType.ZOMBIE.create(h.getLevel());
        who.setItemSlot(EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.LEATHER_HELMET));
        who.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(0.6);
        who.setCustomName(net.minecraft.network.chat.Component.literal("Bill"));
        return who;
    }

    private static OrderAgent neighbour(GameTestHelper h, int x, int z) {
        OrderAgent a = h.spawn(Silence.ORDER_AGENT.get(), new BlockPos(x, 2, z));
        a.disguise(somebody(h), a.blockPosition());
        return a;
    }

    @GameTest(template = EMPTY, batch = "silence_cover", timeoutTicks = 500)
    public static void theNeighbourSeesYourRecordings(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Nephew");
            OrderAgent a = neighbour(h, 0, 4);
            OrderAgent other = neighbour(h, 4, 4);
            h.assertTrue(a.cover().getString("id").equals("minecraft:zombie") && a.cover().getList("ArmorItems", 10)
                    .getCompound(3).getString("id").equals("minecraft:leather_helmet")
                    && a.getName().getString().equals("Bill") && Math.abs(a.getScale() - 0.6) < 0.01, "looks and is called like them: " + a.cover());
            CompoundTag saved = new CompoundTag();
            a.addAdditionalSaveData(saved);
            int ticks = SilenceTuning.get().cover().watchTicks();
            h.startSequence()
                    .thenIdle(ticks + 40)
                    .thenExecute(() -> {
                        h.assertTrue(a.covered() && a.getTarget() == null, "nothing on you, nothing happens");
                        OrderAgent back = Silence.ORDER_AGENT.get().create(h.getLevel());
                        back.readAdditionalSaveData(saved);
                        h.assertTrue(back.cover().equals(a.cover()), "its cover is saved");
                        p.setItemInHand(InteractionHand.MAIN_HAND, recording());
                    })
                    .thenIdle(20)
                    .thenExecute(() -> h.assertTrue(a.covered(), "it stares first"))
                    .thenWaitUntil(() -> h.assertTrue(!a.covered() && !other.covered(), "then both drop their cover"))
                    .thenExecute(() -> h.assertTrue(!a.hasCustomName() && a.getScale() == 1, "and the name and size"))
                    .thenWaitUntil(() -> h.assertTrue(p.getHealth() < p.getMaxHealth(), "and come for you"))
                    .thenExecute(() -> done(h, p));
        });
    }

    @GameTest(template = EMPTY, batch = "silence_cover_words", timeoutTicks = 200)
    public static void theBroadcastFindsTheNeighbour(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Dorothy");
            OrderAgent a = neighbour(h, 0, 4);
            BlockPos set = h.absolutePos(new BlockPos(5, 2, 5));
            h.startSequence()
                    .thenIdle(10)
                    .thenExecute(() -> {
                        h.assertTrue(a.covered(), "one of the people");
                        Broadcasts.set(h.getLevel(), set, true);
                    })
                    .thenWaitUntil(() -> h.assertFalse(a.covered(), "the words undo its cover"))
                    .thenIdle(20)
                    .thenExecute(() -> {
                        Broadcasts.set(h.getLevel(), set, false);
                        h.assertTrue(a.getTarget() == null && p.getHealth() == p.getMaxHealth(), "nobody is shot at");
                        done(h, p);
                    });
        });
    }

    /** A real colony needs Ring Realms ({@code -Pringrealms}); without it there are no towns, and nobody hides. */
    @GameTest(template = EMPTY, batch = "silence_cover_town", timeoutTicks = 200)
    public static void aColonyGetsOne(GameTestHelper h) {
        run(h, 4, () -> {
            ServerPlayer p = player(h, "Joy");
            look(p, 180);
            Vec3 back = h.absoluteVec(new Vec3(0.5, 2, -4.5));
            p.moveTo(back.x, back.y, back.z, 180, 0);
            boolean realms = net.neoforged.fml.ModList.get().isLoaded("ringrealms");
            var server = h.getLevel().getServer();
            var as = p.createCommandSourceStack().withPermission(4).withSuppressedOutput();
            if (realms) {
                server.getCommands().performPrefixedCommand(as, "ringrealms colony found Leadworth");
                server.getCommands().performPrefixedCommand(as, "ringrealms colony settle 6");
            }
            h.runAfterDelay(5, () -> {
                for (int i = 0; i < 400; i++) {
                    Order.plant(p, 0);
                }
                h.assertFalse(Order.watched(p), "not for somebody they don't care about");
                for (int i = 0; i < 400; i++) {
                    Order.plant(p, 100);
                }
                var there = h.getLevel().getEntitiesOfClass(OrderAgent.class, p.getBoundingBox().inflate(48));
                h.assertTrue(there.size() == (realms ? SilenceTuning.get().cover().max() : 0),
                        "one, and no more: " + there.size());
                if (realms) {
                    OrderAgent a = there.get(0);
                    h.assertTrue(a.cover().getString("id").equals("ringrealms:colonist") && !a.cover().getString("Skin")
                            .isEmpty() && a.hasCustomName(), "looks like a colonist: " + a.cover());
                    var town = com.porcupinestudios.ringbearer.api.provider.Providers.town(h.getLevel(),
                            p.blockPosition(), 64).orElseThrow();
                    // its owner breaking the Hall ends the colony
                    p.gameMode.destroyBlock(town.centre());
                    h.assertTrue(com.porcupinestudios.ringbearer.api.provider.Providers.town(h.getLevel(),
                            p.blockPosition(), 64).isEmpty(), "nothing left for later tests");
                }
                done(h, p);
            });
        });
    }

    // ------------------------------------------------------------------ under the gratings

    @GameTest(template = EMPTY, batch = "silence_lair", timeoutTicks = 200)
    public static void liftingTheRightGratingFindsOne(GameTestHelper h) {
        run(h, 7, () -> {
            var grating = com.porcupinestudios.tardisrb.block.TardisBlocks.DUCT_GRATING.get();
            TardisRecord t = tardis(h, "Something under the floor");
            insideBox = new net.minecraft.world.phys.AABB(Vec3.atLowerCornerOf(h.absolutePos(new BlockPos(-6, 1, -6))),
                    Vec3.atLowerCornerOf(h.absolutePos(new BlockPos(7, 10, 7))));
            inside = t;
            BlockPos at = new BlockPos(0, 4, 4);
            BlockPos far = new BlockPos(-5, 4, -5);
            h.setBlock(at, grating);
            h.setBlock(far, grating);
            h.setBlock(far.below(), Blocks.STONE);
            ServerPlayer p = player(h, "Teagan");
            ServerLevel level = h.getLevel();
            h.assertTrue(Stowaways.lair(level, t, p.blockPosition()).isEmpty(), "nobody aboard, nobody hides");
            Stowaways.set(t, 2);
            h.assertTrue(Stowaways.lair(level, t, p.blockPosition()).equals(Optional.of(h.absolutePos(at))),
                    "under the one with room below");
            h.assertTrue(Stowaways.listen(p, t), "breathing is heard near by");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
            p.gameMode.destroyBlock(h.absolutePos(far));
            h.startSequence()
                    .thenIdle(5)
                    .thenExecute(() -> {
                        h.assertTrue(SilentEntity.in(level).isEmpty(), "not under the wrong one");
                        h.assertTrue(p.gameMode.destroyBlock(h.absolutePos(at)), "the grating lifts");
                    })
                    .thenWaitUntil(() -> h.assertTrue(SilentEntity.in(level).stream().anyMatch(s -> t.id().equals(
                            s.tardis()) && s.distanceToSqr(Vec3.atBottomCenterOf(h.absolutePos(at.below(2)))) < 9),
                            "there it is"))
                    .thenExecute(() -> {
                        h.assertTrue(Stowaways.count(t) == 2, "counted once: " + Stowaways.count(t));
                        forget(h, t);
                        done(h, p);
                    });
        });
    }

    /** Runs its checks only with Curios loaded ({@code -Pcurios}); without it there is no slot to look at. */
    @GameTest(template = EMPTY, batch = "silence_curios")
    public static void anEyeDriveWorksInItsOwnSlot(GameTestHelper h) {
        if (!net.neoforged.fml.ModList.get().isLoaded("curios")) {
            h.succeed();
            return;
        }
        ServerPlayer p = player(h, "Canton");
        ItemStack drive = new ItemStack(Silence.EYE_DRIVE.get());
        h.assertTrue(drive.is(net.minecraft.tags.ItemTags.create(net.minecraft.resources.ResourceLocation
                .fromNamespaceAndPath("curios", "eye"))), "fits the slot");
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
        h.assertFalse(Perception.remembers(p), "a helmet doesn't remember");
        h.assertTrue(com.porcupinestudios.tardisrb.compat.curios.CuriosEyeDrive.equip(p, drive), "a player has the slot");
        h.assertTrue(Perception.remembers(p) && !EyeDriveItem.unnoticed(p), "worn beside a helmet, it works");
        drive.setDamageValue(drive.getMaxDamage() - 1);
        h.assertFalse(Perception.remembers(p), "a dead one doesn't");
        h.assertTrue(com.porcupinestudios.tardisrb.compat.curios.CuriosEyeDrive.equip(p, new ItemStack(
                Silence.CONFESSOR_DRIVE.get())) && EyeDriveItem.unnoticed(p), "the Confessor's stays unnoticed");
        done(h, p);
    }
}
