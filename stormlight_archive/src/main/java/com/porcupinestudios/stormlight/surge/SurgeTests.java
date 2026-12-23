package com.porcupinestudios.stormlight.surge;

import com.porcupinestudios.ringbearer.api.weather.StormWalls;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.fauna.Chasmfiend;
import com.porcupinestudios.stormlight.entity.fauna.Fauna;
import com.porcupinestudios.stormlight.weather.RosharWeather;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Surges' done-when: each does its work, costs Stormlight, and an order's tier changes numbers and nothing else. */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurgeTests {
    private SurgeTests() {}

    /** Bonds the tests hand out, over whatever the game's own source says. */
    private static final class Pretend implements SurgeUser.Source {
        private record Bond(SurgeUser.Access access, List<Surge> surges, double[] light) {}

        private static final Map<UUID, Bond> BONDS = new ConcurrentHashMap<>();
        private final SurgeUser.Source real;

        private Pretend(SurgeUser.Source real) {
            this.real = real;
        }

        @Override
        public Optional<SurgeUser.Access> access(ServerPlayer player, Surge surge) {
            Bond b = BONDS.get(player.getUUID());
            return b == null ? real.access(player, surge)
                    : b.surges.contains(surge) ? Optional.of(b.access) : Optional.empty();
        }

        @Override
        public double held(ServerPlayer player) {
            Bond b = BONDS.get(player.getUUID());
            return b == null ? real.held(player) : b.light[0];
        }

        @Override
        public boolean spend(ServerPlayer player, double amount) {
            Bond b = BONDS.get(player.getUUID());
            if (b == null) {
                return real.spend(player, amount);
            }
            if (b.light[0] < amount) {
                return false;
            }
            b.light[0] -= amount;
            return true;
        }
    }

    private static SurgeUser.Access access(String order, int ideal) {
        return new SurgeUser.Access(StormlightArchive.id(order), ideal, false);
    }

    private static SurgeTier tier(Surge surge, String order, int ideal) {
        return SurgeData.tier(surge, access(order, ideal));
    }

    /** A Radiant at a block of the test, looking somewhere. */
    private static ServerPlayer radiant(GameTestHelper helper, Vec3 feet, Vec3 lookAt, String order, int ideal, double light,
            Surge... surges) {
        if (!(SurgeUser.source() instanceof Pretend)) {
            SurgeUser.setSource(new Pretend(SurgeUser.source()));
        }
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        Pretend.BONDS.put(p.getUUID(), new Pretend.Bond(access(order, ideal), List.of(surges), new double[] {light}));
        Vec3 at = helper.absoluteVec(feet);
        p.moveTo(at.x, at.y, at.z, 0, 0);
        look(helper, p, lookAt);
        SurgeState s = Surges.state(p);
        Surges.refresh(p, s);
        helper.assertTrue(s.slots.size() == surges.length, "Surges at hand: " + s.slots);
        return p;
    }

    private static void look(GameTestHelper helper, ServerPlayer p, Vec3 lookAt) {
        Vec3 d = helper.absoluteVec(lookAt).subtract(p.getEyePosition());
        p.setYRot((float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90));
        p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        p.setYHeadRot(p.getYRot());
    }

    private static boolean use(ServerPlayer p, Surge surge, String mode) {
        SurgeState s = Surges.state(p);
        for (SurgeState.Slot slot : s.slots) {
            if (slot.surge() == surge) {
                return Surges.press(p, s, slot, mode);
            }
        }
        throw new IllegalStateException("no " + surge);
    }

    private static void floor(GameTestHelper helper, int size) {
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
    }

    private static Vec3 middle(int x, int y, int z) {
        return new Vec3(x + 0.5, y + 0.5, z + 0.5);
    }

    private static void near(GameTestHelper helper, double got, double want, String what) {
        helper.assertTrue(Math.abs(got - want) < 1e-6, what + ": " + got + ", not " + want);
    }

    /** One Surge, one file: orders and Ideals only lay numbers over it. */
    @GameTest(template = "empty", batch = "surges")
    public static void ordersLayNumbersOverOneSharedSurge(GameTestHelper helper) {
        near(helper, tier(Surge.DIVISION, "dustbringer", 2).num("spill", -1), 0.3, "a new Dustbringer spills");
        near(helper, tier(Surge.DIVISION, "dustbringer", 4).num("spill", -1), 0, "precise at the Fourth");
        near(helper, tier(Surge.DIVISION, "skybreaker", 2).num("heat_per_second", -1), 0, "Skybreakers have the base");
        near(helper, tier(Surge.DIVISION, "dustbringer", 4).num("damage", -1),
                tier(Surge.DIVISION, "skybreaker", 4).num("damage", -2), "what an order doesn't set is shared");
        helper.assertTrue(tier(Surge.DIVISION, "dustbringer", 5).num("scorch_chance", 1)
                < tier(Surge.DIVISION, "dustbringer", 2).num("scorch_chance", 0) / 10, "the risk almost goes at the Fifth");
        helper.assertTrue(tier(Surge.ILLUMINATION, "truthwatcher", 2).modes().equals(List.of("sight")), "sight first");
        helper.assertTrue(tier(Surge.ILLUMINATION, "truthwatcher", 5).modes().contains("foresight"), "foresight at the Fifth");
        helper.assertTrue(!tier(Surge.ILLUMINATION, "lightweaver", 5).modes().contains("sight"), "Lightweavers show, not see");
        // an order's file may name it in the plural
        near(helper, tier(Surge.DIVISION, "dustbringers", 2).num("spill", -1), 0.3, "plural order id");
        SurgeTier squire = SurgeData.tier(Surge.GRAVITATION, new SurgeUser.Access(StormlightArchive.id("windrunner"), 5, true));
        near(helper, squire.num("max_lashings", 0), 1, "a squire's lesser Lashing");
        helper.succeed();
    }

    /** Without a bond there are no Surges; without Stormlight they do nothing. */
    @GameTest(template = "empty", batch = "surges")
    public static void surgesNeedABondAndStormlight(GameTestHelper helper) {
        floor(helper, 5);
        ServerPlayer nobody = radiant(helper, new Vec3(2.5, 2, 1.5), middle(2, 1, 3), "windrunner", 0, 100);
        Surges.key(nobody, 0, true);
        helper.assertTrue(Surges.state(nobody).lash == null, "no bond, no Lashing");
        ServerPlayer dun = radiant(helper, new Vec3(2.5, 2, 1.5), middle(2, 1, 3), "windrunner", 2, 0, Surge.ADHESION,
                Surge.GRAVITATION);
        helper.assertTrue(!use(dun, Surge.ADHESION, "stick") && !use(dun, Surge.GRAVITATION, "lash"), "no light, no Surge");
        helper.succeed();
    }

    /** A coated block holds a zombie, slows a golem, and does not hold a chasmfiend. */
    @GameTest(template = "empty", batch = "surges", timeoutTicks = 100)
    public static void aFullLashingHoldsWhatItCan(GameTestHelper helper) {
        floor(helper, 9);
        ServerPlayer p = radiant(helper, new Vec3(4.5, 2, 1.5), middle(4, 1, 3), "windrunner", 2, 100, Surge.ADHESION);
        helper.assertTrue(use(p, Surge.ADHESION, "stick"), "coated");
        near(helper, SurgeUser.held(p), 94, "Stormlight left");
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 3));
        z.setNoAi(false);
        z.goalSelector.removeAllGoals(g -> true);
        z.targetSelector.removeAllGoals(g -> true);
        var golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new BlockPos(7, 2, 7));
        helper.assertTrue(Adhesion.grip(z) == Adhesion.Grip.HELD, "a zombie is held");
        helper.assertTrue(Adhesion.grip(golem) == Adhesion.Grip.SLOWED, "a golem is slowed: " + Adhesion.grip(golem));
        Chasmfiend f = Fauna.CHASMFIEND.get().create(helper.getLevel());
        helper.assertTrue(f != null && Adhesion.grip(f) == Adhesion.Grip.RIPS_FREE, "a chasmfiend rips free");
        Vec3[] was = new Vec3[1];
        helper.runAfterDelay(10, () -> was[0] = z.position());
        helper.onEachTick(() -> z.push(was[0] == null ? 0 : 0.2, 0, 0));
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(z.position().distanceTo(was[0]) < 0.2, "held fast, moved " + z.position().distanceTo(was[0]));
            helper.succeed();
        });
    }

    /** Lashed, the world's pull is gone; let go, it is back; and it ends when the Stormlight does. */
    @GameTest(template = "empty", batch = "surges")
    public static void aBasicLashingTakesTheWorldsPullAway(GameTestHelper helper) {
        ServerPlayer p = radiant(helper, new Vec3(2.5, 2, 2.5), new Vec3(2.5, 12, 2.5), "windrunner", 3, 7, Surge.GRAVITATION);
        double before = p.getAttributeValue(Attributes.GRAVITY);
        SurgeState s = Surges.state(p);
        helper.assertTrue(use(p, Surge.GRAVITATION, "lash") && s.lash != null && s.lash.y > 0.9, "lashed up: " + s.lash);
        near(helper, p.getAttributeValue(Attributes.GRAVITY), 0, "gravity while lashed");
        use(p, Surge.GRAVITATION, "lash");
        use(p, Surge.GRAVITATION, "lash");
        helper.assertTrue(s.lashings == 2, "two Lashings at the Third Ideal, not " + s.lashings);
        // 1 Stormlight is left and two Lashings ask for 2 a second
        p.tickCount = 20;
        Gravitation.tick(p, s);
        helper.assertTrue(s.lash == null, "the Lashing ends with the light");
        near(helper, p.getAttributeValue(Attributes.GRAVITY), before, "gravity after");
        helper.succeed();
    }

    /** A Reverse Lashing bends an arrow's flight to its point. */
    @GameTest(template = "empty", batch = "surges", timeoutTicks = 60)
    public static void aReverseLashingDrawsArrowsIn(GameTestHelper helper) {
        floor(helper, 12);
        ServerPlayer p = radiant(helper, new Vec3(1.5, 2, 1.5), new Vec3(8.5, 2, 8.5), "windrunner", 2, 100, Surge.GRAVITATION);
        helper.assertTrue(use(p, Surge.GRAVITATION, "pull"), "the pull is set");
        SurgeField f = SurgeFields.in(helper.getLevel()).stream().filter(x -> x.owner().equals(p.getUUID())).findFirst()
                .orElseThrow();
        Arrow arrow = new Arrow(helper.getLevel(), 0, 0, 0, new ItemStack(Items.ARROW), null);
        Vec3 c = Vec3.atCenterOf(f.pos());
        arrow.setPos(c.x - 3, c.y + 3, c.z);
        arrow.setDeltaMovement(1, 0, 0); // flying past over it
        Gravitation.drawIn(arrow, f);
        helper.assertTrue(arrow.getDeltaMovement().y < -0.2, "bent down to it: " + arrow.getDeltaMovement());
        near(helper, arrow.getDeltaMovement().length(), 1, "its speed is its own");
        helper.succeed();
    }

    /** Sliding gains speed downhill, loses it uphill, turns only so fast and has a limit. */
    @GameTest(template = "empty", batch = "surges")
    public static void slidingKeepsItsSpeed(GameTestHelper helper) {
        SurgeTier t = tier(Surge.ABRASION, "dustbringer", 2);
        Vec3 south = new Vec3(0, 0, 0.5); // yaw 0 looks south
        double flat = SlideMath.step(south, 0, 0, false, t).length();
        helper.assertTrue(flat > 0.49 && flat < 0.5, "keeps its speed on the flat: " + flat);
        helper.assertTrue(SlideMath.step(south, 0, 1, false, t).length() > 0.55, "faster downhill");
        helper.assertTrue(SlideMath.step(south, 0, -1, false, t).length() < 0.45, "slower uphill");
        helper.assertTrue(SlideMath.step(south, 0, 100, false, t).length() <= t.num("max_speed", 0) + 1e-9, "has a limit");
        Vec3 turned = SlideMath.step(south, 90, 0, false, t);
        double deg = Math.toDegrees(Math.atan2(-turned.x, turned.z));
        near(helper, Math.round(deg * 1000) / 1000.0, t.num("turn", 0), "carves toward the look");
        helper.assertTrue(tier(Surge.ABRASION, "edgedancer", 2).num("cost_per_second", 9) < t.num("cost_per_second", 0),
                "an Edgedancer slides cheaper");
        helper.succeed();
    }

    /** Slick ground throws a creature off its feet, and not its maker. */
    @GameTest(template = "empty", batch = "surges", timeoutTicks = 300)
    public static void slickGroundFellsEnemies(GameTestHelper helper) {
        floor(helper, 9);
        ServerPlayer p = radiant(helper, new Vec3(4.5, 2, 0.5), middle(4, 1, 5), "edgedancer", 2, 100, Surge.ABRASION);
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 5));
        helper.assertTrue(use(p, Surge.ABRASION, "slick"), "the ground is slick");
        helper.succeedWhen(() -> {
            helper.assertTrue(Abrasion.fallen(z), "the zombie should fall");
            helper.assertTrue(!Abrasion.fallen(p), "its maker keeps their feet");
        });
    }

    /** Division unmakes a block with nothing dropped, leaves bedrock, and smelts by touch. */
    @GameTest(template = "empty", batch = "surges")
    public static void divisionUnmakesAndSmelts(GameTestHelper helper) {
        BlockPos at = new BlockPos(2, 3, 4);
        helper.setBlock(at, Blocks.STONE);
        ServerPlayer p = radiant(helper, new Vec3(2.5, 2, 1.5), middle(2, 3, 4), "skybreaker", 2, 100, Surge.DIVISION);
        SurgeState s = Surges.state(p);
        SurgeTier t = s.slots.get(0).tier();
        int ticks = 0;
        while (ticks++ < 40 && !helper.getBlockState(at).isAir()) {
            Division.unmake(p, s, t);
        }
        helper.assertBlockPresent(Blocks.AIR, at);
        helper.assertTrue(ticks < 10, "quick, not " + ticks + " ticks");
        helper.assertItemEntityNotPresent(Items.COBBLESTONE, at, 4);
        helper.assertTrue(SurgeUser.held(p) < 100, "it costs Stormlight");
        helper.setBlock(at, Blocks.BEDROCK);
        for (int i = 0; i < 100; i++) {
            Division.unmake(p, s, t);
        }
        helper.assertBlockPresent(Blocks.BEDROCK, at);
        helper.setBlock(at, Blocks.IRON_ORE);
        s.heldTicks = t.count("smelt_ticks", 8) - 1;
        Division.smelt(p, s, t);
        helper.assertBlockPresent(Blocks.AIR, at);
        helper.assertItemEntityPresent(Items.IRON_INGOT, at, 2);
        helper.setBlock(at, Blocks.OAK_LOG);
        Division.smelt(p, s, t);
        helper.assertItemEntityPresent(Items.CHARCOAL, at, 2);
        helper.setBlock(at, Blocks.SAND);
        Division.smelt(p, s, t);
        helper.assertBlockPresent(Blocks.GLASS, at);
        helper.succeed();
    }

    /** A Dustbringer who holds Division too long loses control of it; a Skybreaker does not. */
    @GameTest(template = "empty", batch = "surges")
    public static void divisionSlipsFromADustbringer(GameTestHelper helper) {
        ServerPlayer d = radiant(helper, new Vec3(2.5, 2, 2.5), middle(2, 2, 5), "dustbringer", 2, 100, Surge.DIVISION);
        ServerPlayer k = radiant(helper, new Vec3(2.5, 2, 2.5), middle(2, 2, 5), "skybreaker", 2, 100, Surge.DIVISION);
        for (ServerPlayer p : List.of(d, k)) {
            SurgeState s = Surges.state(p);
            for (int i = 0; i < 80; i++) { // four seconds held
                Division.strain(p, s, s.slots.get(0).tier(), 1);
                Division.cool(p, s);
            }
        }
        helper.assertTrue(Surges.state(d).heat > 1, "slipped: " + Surges.state(d).heat);
        near(helper, Surges.state(k).heat, 0, "a Skybreaker's heat");
        for (int i = 0; i < 120; i++) {
            Division.cool(d, Surges.state(d));
        }
        near(helper, Surges.state(d).heat, 0, "cooled");
        helper.succeed();
    }

    /** Division burns a chasmfiend through the part it touches. */
    @GameTest(template = "empty", batch = "surges", timeoutTicks = 60)
    public static void divisionBurnsTheVeryPart(GameTestHelper helper) {
        floor(helper, 16);
        Chasmfiend f = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(8, 2, 10));
        f.setNoAi(true);
        helper.runAfterDelay(5, () -> {
            float was = f.getHealth();
            var part = java.util.Arrays.stream(f.getParts()).filter(x -> x.isPickable()).findFirst().orElseThrow();
            part.hurt(Surges.damage(helper.getLevel(), "division", null), 9);
            helper.assertTrue(f.getHealth() < was, "hurt through " + part);
            helper.assertTrue(Surges.damage(helper.getLevel(), "division", null).is(net.minecraft.tags.TagKey.create(
                    Registries.DAMAGE_TYPE, StormlightArchive.id("divides_carapace"))), "carapace gives way to it");
            helper.succeed();
        });
    }

    /** Edgedancers heal in quick small pulses; a Truthwatcher's fewer, deeper ones cure poison and lift a curse. */
    @GameTest(template = "empty", batch = "surges")
    public static void progressionHealsAtTwoDepths(GameTestHelper helper) {
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(4, 2, 4));
        pig.setHealth(2);
        pig.addEffect(new MobEffectInstance(MobEffects.POISON, 2000));
        ServerPlayer e = radiant(helper, new Vec3(2.5, 2, 2.5), middle(4, 2, 4), "edgedancer", 4, 100, Surge.PROGRESSION);
        SurgeState s = Surges.state(e);
        SurgeTier quick = s.slots.get(0).tier();
        Progression.mend(e, pig, s, quick, quick.count("pulse_ticks", 0));
        near(helper, pig.getHealth(), 2 + quick.num("heal", 0), "one quick pulse");
        near(helper, SurgeUser.held(e), 100 - quick.num("heal", 0), "health for Stormlight");
        helper.assertTrue(pig.hasEffect(MobEffects.POISON), "field healing doesn't cure");
        ServerPlayer w = radiant(helper, new Vec3(2.5, 2, 2.5), middle(4, 2, 4), "truthwatcher", 4, 100, Surge.PROGRESSION);
        SurgeTier deep = Surges.state(w).slots.get(0).tier();
        helper.assertTrue(deep.num("pulse_ticks", 0) > quick.num("pulse_ticks", 0)
                && deep.num("heal", 0) > quick.num("heal", 0), "slower and stronger");
        ItemStack helm = new ItemStack(Items.IRON_HELMET);
        helm.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.BINDING_CURSE), 1);
        LivingEntity zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(5, 2, 2));
        zombie.setItemSlot(EquipmentSlot.HEAD, helm);
        Progression.mend(w, pig, Surges.state(w), deep, 30);
        helper.assertTrue(!pig.hasEffect(MobEffects.POISON), "deep healing cures");
        Progression.mend(w, zombie, Surges.state(w), deep, 30);
        helper.assertTrue(zombie.getItemBySlot(EquipmentSlot.HEAD).getEnchantments().isEmpty(), "and lifts a curse");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "surges")
    public static void progressionGrowsCrops(GameTestHelper helper) {
        BlockPos crop = new BlockPos(2, 2, 3);
        helper.setBlock(crop.below(), Blocks.FARMLAND);
        helper.setBlock(crop, Blocks.WHEAT);
        ServerPlayer p = radiant(helper, new Vec3(2.5, 2, 1.5), new Vec3(2.5, 2.05, 3.5), "edgedancer", 2, 100,
                Surge.PROGRESSION);
        helper.assertTrue(use(p, Surge.PROGRESSION, "grow"), "something grew");
        helper.assertTrue(helper.getBlockState(crop).getValue(CropBlock.AGE) > 0, "the wheat is older");
        helper.succeed();
    }

    /** True sight shows the invisible, unopened loot, a chasmfiend's weak points and a Lightweaver's double. */
    @GameTest(template = "empty", batch = "surges", timeoutTicks = 60)
    public static void trueSightShowsWhatIsHidden(GameTestHelper helper) {
        floor(helper, 14);
        ServerPlayer p = radiant(helper, new Vec3(2.5, 2, 2.5), middle(6, 2, 6), "truthwatcher", 3, 100, Surge.ILLUMINATION);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(4, 2, 2));
        pig.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 2000));
        Pig plain = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(2, 2, 5));
        Chasmfiend f = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(9, 2, 10));
        f.setNoAi(true);
        BlockPos chest = new BlockPos(1, 2, 7);
        helper.setBlock(chest, Blocks.CHEST);
        ((ChestBlockEntity) helper.getBlockEntity(chest)).setLootTable(BuiltInLootTables.SIMPLE_DUNGEON, 1);
        BlockPos empty = new BlockPos(3, 2, 7);
        helper.setBlock(empty, Blocks.CHEST);
        ServerPlayer weaver = radiant(helper, new Vec3(5.5, 2, 4.5), middle(6, 2, 6), "lightweaver", 2, 100,
                Surge.ILLUMINATION);
        helper.assertTrue(use(weaver, Surge.ILLUMINATION, "decoy"), "a double");
        helper.runAfterDelay(5, () -> {
            SurgeNet.Seen seen = Illumination.look(p, Surges.state(p).slots.get(0).tier());
            helper.assertTrue(seen.marks().contains(new SurgeNet.Seen.Mark(SurgeNet.Seen.Kind.INVISIBLE, pig.getId(), -1)),
                    "the invisible pig");
            helper.assertTrue(seen.marks().stream().noneMatch(m -> m.entity() == plain.getId()), "not the plain one");
            helper.assertTrue(seen.marks().stream().anyMatch(m -> m.kind() == SurgeNet.Seen.Kind.WEAK_POINT
                    && m.entity() == f.getId()), "the chasmfiend's weak points");
            helper.assertTrue(seen.marks().stream().anyMatch(m -> m.kind() == SurgeNet.Seen.Kind.ILLUSION), "the double");
            helper.assertTrue(seen.loot().contains(helper.absolutePos(chest))
                    && !seen.loot().contains(helper.absolutePos(empty)), "unopened loot only: " + seen.loot());
            helper.succeed();
        });
    }

    /** A Lightweaver's double draws what hunts them, and a wall of light hides them, with no block placed. */
    @GameTest(template = "empty", batch = "surges", timeoutTicks = 100)
    public static void illusionsFoolHunters(GameTestHelper helper) {
        floor(helper, 12);
        ServerPlayer p = radiant(helper, new Vec3(5.5, 2, 2.5), middle(5, 1, 5), "lightweaver", 2, 100, Surge.ILLUMINATION);
        Zombie z = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(5, 2, 9));
        helper.assertTrue(use(p, Surge.ILLUMINATION, "wall"), "a wall of light");
        helper.assertTrue(Illumination.hidden(helper.getLevel(), z, p), "it stands between them");
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(5, 2, 5));
        z.setTarget(p);
        helper.assertTrue(z.getTarget() == null, "it can't pick out who it can't see");
        Illumination.dispel(p, Surges.state(p));
        helper.assertFalse(Illumination.hidden(helper.getLevel(), z, p), "the wall was let go");
        helper.assertTrue(use(p, Surge.ILLUMINATION, "decoy"), "a double");
        LightDecoy d = Surges.state(p).decoys.get(0);
        d.moveTo(d.getX() + 2, d.getY(), d.getZ());
        z.setTarget(p);
        helper.succeedWhen(() -> helper.assertTrue(z.getTarget() == d, "it hunts the double, not " + z.getTarget()));
    }

    /** Below the Third Ideal a cast is won by its rhythm; from there, enough persuasion skips it. */
    @GameTest(template = "empty", batch = "surges")
    public static void soulcastingPersuades(GameTestHelper helper) {
        BlockPos at = new BlockPos(2, 3, 4);
        helper.setBlock(at, Blocks.DIRT);
        ServerPlayer p = radiant(helper, new Vec3(2.5, 2, 1.5), middle(2, 3, 4), "lightweaver", 2, 500, Surge.TRANSFORMATION);
        SurgeState s = Surges.state(p);
        helper.assertTrue(use(p, Surge.TRANSFORMATION, "talus") && s.casting != null, "a rhythm to play");
        helper.assertBlockPresent(Blocks.DIRT, at);
        Soulcasting.played(p, s, s.casting.id(), List.of()); // not a beat
        helper.assertBlockPresent(Blocks.DIRT, at);
        double before = SurgeUser.held(p);
        helper.assertTrue(before < 500, "failing costs too");
        use(p, Surge.TRANSFORMATION, "talus");
        Soulcasting.played(p, s, s.casting.id(), s.casting.beats().stream().map(b -> b * 10 + 5).toList());
        helper.assertBlockPresent(Blocks.STONE, at);
        near(helper, p.getData(Soulcasting.FAMILIARITY.get()).made().getOrDefault("minecraft:stone", 0), 1, "one stone made");

        helper.setBlock(at, Blocks.DIRT);
        ServerPlayer sure = radiant(helper, new Vec3(2.5, 2, 1.5), middle(2, 3, 4), "elsecaller", 3, 500,
                Surge.TRANSFORMATION);
        helper.assertTrue(use(sure, Surge.TRANSFORMATION, "lucentia"), "persuaded at once");
        helper.assertTrue(Surges.state(sure).casting == null, "no rhythm");
        helper.assertBlockPresent(Blocks.GLASS, at);
        helper.succeed();
    }

    /** Making something more valuable costs many times more; sideways and down stay cheap; the living refuse. */
    @GameTest(template = "empty", batch = "surges")
    public static void soulcastingValueCostsExponentially(GameTestHelper helper) {
        SurgeTier t = tier(Surge.TRANSFORMATION, "lightweaver", 2);
        BlockPos at = new BlockPos(2, 3, 4);
        helper.setBlock(at, Blocks.STONE);
        Soulcasting.Target stone = new Soulcasting.Target(helper.absolutePos(at), Blocks.STONE.defaultBlockState(), null);
        Soulcasting.Target gold = new Soulcasting.Target(helper.absolutePos(at), Blocks.GOLD_BLOCK.defaultBlockState(), null);
        near(helper, Soulcasting.cost(gold, "minecraft:stone", t), t.num("cost", 0), "gold to stone");
        near(helper, Soulcasting.cost(stone, "minecraft:glass", t), t.num("cost", 0) * 3, "one step up");
        near(helper, Soulcasting.cost(stone, "minecraft:iron_block", t), t.num("cost", 0) * 729, "six steps up");
        ServerPlayer p = radiant(helper, new Vec3(2.5, 2, 1.5), middle(2, 3, 4), "lightweaver", 5, 500, Surge.TRANSFORMATION);
        helper.assertTrue(!use(p, Surge.TRANSFORMATION, "foil"), "stone to iron is out of reach");
        helper.assertBlockPresent(Blocks.STONE, at);
        helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(2, 2, 3));
        look(helper, p, new Vec3(2.5, 2.4, 3.5));
        helper.assertTrue(!use(p, Surge.TRANSFORMATION, "talus"), "the living refuse");
        helper.assertTrue(Soulcasting.score(List.of(20, 34, 48), List.of(200, 340, 480), 2) == 1, "all in time");
        helper.assertTrue(Soulcasting.score(List.of(20, 34), List.of(200, 250, 270, 340), 2) == 0, "mashing doesn't pay");
        helper.succeed();
    }

    /** The next highstorm is foreseen from Roshar's own weather: when its wall comes, and how strong. */
    @GameTest(template = "empty", batch = "surges")
    public static void theNextHighstormIsForeseen(GameTestHelper helper) {
        double now = 1_000_000;
        double[] next = StormWalls.next(RosharWeather.settings(), RosharWeather.map(), 12345L, 0, 0, now);
        SurgeNet.Foresight seen = Illumination.coming(RosharWeather.settings(), RosharWeather.map(), 12345L, 0, 0, now);
        helper.assertTrue(seen != null && seen.ticks() < 12 * 24000, "a storm within 12 days: " + seen);
        near(helper, seen.ticks(), next[1] - now, "when it comes");
        helper.assertTrue(seen.strength() > 0.5 && seen.strength() <= 1, "strong at Kholinar: " + seen);
        helper.succeed();
    }

    /** The real bond opens the Surges and its Stormlight pays for them. */
    @GameTest(template = "empty", batch = "surges")
    public static void theBondOpensTheSurges(GameTestHelper helper) {
        floor(helper, 5);
        ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(helper.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "surge_test"));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(new Vec3(2.5, 2, 1.5));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        look(helper, p, middle(2, 1, 3));
        SurgeState s = Surges.state(p);
        for (int ideal = 1; ideal <= 2; ideal++) {
            for (String command : List.of("reset", "bond stormlight_archive:windrunner " + ideal, "fill")) {
                helper.getLevel().getServer().getCommands().performPrefixedCommand(
                        p.createCommandSourceStack().withPermission(4), "stormlight radiant " + command);
            }
            Surges.refresh(p, s);
            helper.assertTrue(s.slots.size() == (ideal == 1 ? 0 : 2), "Surges at Ideal " + ideal + ": " + s.slots);
        }
        double before = SurgeUser.held(p);
        helper.assertTrue(before > 6 && use(p, Surge.ADHESION, "stick"), "coated with " + before);
        near(helper, Math.round(before - SurgeUser.held(p)), 6, "Stormlight paid");
        helper.succeed();
    }

    /** Truthwatchers scry from the Third Ideal, more clearly as they rise, among Roshar's cities. */
    @GameTest(template = "empty", batch = "surges")
    public static void truthwatchersScryFromTheThird(GameTestHelper helper) {
        Vec3 at = new Vec3(2.5, 2, 2.5);
        ServerPlayer two = radiant(helper, at, middle(2, 2, 5), "truthwatcher", 2, 100, Surge.ILLUMINATION);
        ServerPlayer three = radiant(helper, at, middle(2, 2, 5), "truthwatcher", 3, 100, Surge.ILLUMINATION);
        ServerPlayer five = radiant(helper, at, middle(2, 2, 5), "truthwatcher", 5, 100, Surge.ILLUMINATION);
        ServerPlayer dun = radiant(helper, at, middle(2, 2, 5), "truthwatcher", 5, 0, Surge.ILLUMINATION);
        ScryingArt art = ScryingArt.INSTANCE;
        helper.assertTrue(art.focus(two).isEmpty() && art.focus(three).isPresent(), "from the Third Ideal");
        helper.assertTrue(art.focus(dun).isEmpty(), "not without Stormlight");
        helper.assertTrue(art.settings(three).vagueClarity() < 0.75 && art.settings(five).vagueClarity() >= 0.75,
                "hazy at the Third, clear at the Fifth");
        double before = SurgeUser.held(three);
        helper.assertTrue(art.upkeep(three, 20) && SurgeUser.held(three) < before, "it costs Stormlight");
        helper.assertTrue(ScryingArt.cities().stream().anyMatch(c -> c.name().equals("Kholinar")
                && Math.hypot(c.x(), c.z()) < 200), "Kholinar at the world's middle: " + ScryingArt.cities());
        helper.succeed();
    }

    /** With no other people met there is no face to wear, and nothing is spent. */
    @GameTest(template = "empty", batch = "surges")
    public static void disguisesNeedAFaceToWear(GameTestHelper helper) {
        ServerPlayer p = radiant(helper, new Vec3(2.5, 2, 2.5), middle(2, 2, 5), "lightweaver", 2, 100, Surge.ILLUMINATION);
        helper.assertTrue(!use(p, Surge.ILLUMINATION, "disguise") && Surges.state(p).disguise == null, "no face known");
        near(helper, SurgeUser.held(p), 100, "Stormlight kept");
        helper.succeed();
    }
}
