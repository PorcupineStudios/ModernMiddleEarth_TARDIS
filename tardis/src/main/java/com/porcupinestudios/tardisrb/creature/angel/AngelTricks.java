package com.porcupinestudios.tardisrb.creature.angel;

import com.porcupinestudios.ringbearer.api.ApiComponents;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * What angels do besides the touch, all of it unseen: drink the time energy out of cells and TARDISes, put out lights,
 * call in the voice of someone they killed, wake statues, and come at night to whoever has time about them.
 */
public final class AngelTricks {
    private static final int VOICE_LINES = 6;
    /** When each TARDIS's crew was last told something drinks from it. */
    private static final Map<UUID, Long> WARNED = new HashMap<>();

    private AngelTricks() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            int every = AngelTuning.get().hunts().every();
            if (every > 0 && e.getServer().getTickCount() % every == 0) {
                draw(e.getServer());
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> WARNED.clear());
    }

    // ---------------------------------------------------------------- on the hunt

    /** Each tick an angel hunts unseen. */
    static void hunting(WeepingAngel a, ServerLevel level, AngelTuning t) {
        ServerPlayer prey = a.prey();
        if (prey == null) {
            return;
        }
        int tick = a.tickCount + a.getId();
        if (tick % 20 == 0) {
            drinkCells(a, prey, t.hunger());
            drinkTardis(a, level, t.hunger());
        }
        AngelTuning.Tricks k = t.tricks();
        if (k.lightTicks() > 0 && tick % k.lightTicks() == 0 && prey.distanceToSqr(a) < 24 * 24) {
            putOut(a, level, k.lightRadius());
        }
        if (k.voiceTicks() > 0 && !a.voice().isEmpty() && a.getRandom().nextInt(k.voiceTicks()) == 0) {
            call(a, prey);
        }
    }

    /** What a unit of a tier's time energy is worth in tier 1's: each tier up is twice as strong. */
    static double worth(int tier) {
        return Math.pow(2, Math.max(0, tier - 1));
    }

    private static void drinkCells(WeepingAngel a, ServerPlayer p, AngelTuning.Hunger h) {
        if (p.distanceToSqr(a) > h.cellRange() * h.cellRange()) {
            return;
        }
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            TimeCharge c = TimeCharge.of(s);
            if (c.energy() > 0 && s.getCount() == 1) {
                long take = Math.min(c.energy(), h.cellPerSecond());
                s.set(ApiComponents.TIME_CHARGE.get(), c.withEnergy(c.energy() - take));
                a.setFed((float) (a.fed() + take * worth(c.tier()) / h.cellFull()));
                a.level().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                        SoundSource.HOSTILE, 0.4F, 0.5F);
                return;
            }
        }
    }

    /** The nearest TARDIS standing in this level within {@code range} of a place. */
    private static Optional<TardisRecord> tardis(ServerLevel level, BlockPos at, double range) {
        TardisRecord best = null;
        double nearest = range * range;
        for (TardisRecord r : TardisManager.get(level.getServer()).all()) {
            var loc = r.location();
            if (loc.isPresent() && loc.get().dimension().equals(level.dimension())) {
                double d = loc.get().pos().distSqr(at);
                if (d <= nearest) {
                    nearest = d;
                    best = r;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** Drinks from a TARDIS it stands by. True if there was anything in it. */
    static boolean drinkTardis(WeepingAngel a, ServerLevel level, AngelTuning.Hunger h) {
        Optional<TardisRecord> at = tardis(level, a.blockPosition(), h.tardisRange());
        if (at.isEmpty()) {
            return false;
        }
        TardisRecord r = at.get();
        long got = draw(r, h.tardisPerSecond());
        if (got == 0) {
            return false;
        }
        a.setFed((float) (a.fed() + got / h.tardisFull()));
        long now = level.getGameTime();
        if (now - WARNED.getOrDefault(r.id(), -10_000L) > 1200) {
            WARNED.put(r.id(), now);
            for (ServerPlayer p : Interiors.aboard(level.getServer(), r)) {
                p.sendSystemMessage(Component.translatable("tardis_angels.drinking").withStyle(ChatFormatting.RED));
                p.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1, 0.5F);
            }
        }
        return true;
    }

    /** Takes up to {@code most} from each of a TARDIS's stores. */
    private static long draw(TardisRecord r, long most) {
        long got = 0;
        for (var e : List.copyOf(r.energies().entrySet())) {
            long take = Math.min(e.getValue(), most);
            if (take > 0 && r.useEnergy(e.getKey(), take)) {
                got += take;
            }
        }
        return got;
    }

    /** What a statue draws in a second from a TARDIS close by, in tier 1 cells' units. */
    static double soak(ServerLevel level, BlockPos at, AngelTuning t) {
        if (t.statue().soakPerSecond() <= 0) {
            return 0;
        }
        return tardis(level, at, t.hunger().tardisRange()).map(r -> draw(r, t.statue().soakPerSecond())).orElse(0L)
                * t.hunger().cellFull() / t.hunger().tardisFull();
    }

    /** What draws an awake angel with no prey: a TARDIS with something in it, or someone else to take. */
    static Optional<BlockPos> lure(WeepingAngel a, ServerLevel level, AngelTuning t) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return Optional.empty();
        }
        if (drinkTardis(a, level, t.hunger())) {
            return Optional.of(a.blockPosition());
        }
        Optional<LivingEntity> prey = prey(a, level, 24);
        if (prey.isPresent()) {
            return prey.map(LivingEntity::blockPosition);
        }
        return tardis(level, a.blockPosition(), t.body().hunt())
                .filter(r -> r.energies().values().stream().anyMatch(v -> v > 0))
                .flatMap(TardisRecord::location).map(net.minecraft.core.GlobalPos::pos);
    }

    private static Optional<LivingEntity> prey(WeepingAngel a, ServerLevel level, double range) {
        return level.getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(range), e -> e.isAlive()
                        && e.getType().is(AngelContent.PREY) && !e.hasCustomName()
                        && !(e instanceof TamableAnimal pet && pet.isTame()))
                .stream().min(java.util.Comparator.comparingDouble(a::distanceToSqr));
    }

    /** A villager or the like within reach is gone, to live out their life somewhen else. */
    static void takePrey(WeepingAngel a, ServerLevel level, AngelTuning t) {
        prey(a, level, 1.6).ifPresent(e -> {
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, e.getX(), e.getY(0.5), e.getZ(), 40, 0.3, 0.7, 0.3,
                    0.05);
            level.playSound(null, e.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 1, 0.5F);
            e.discard();
            a.setFed((float) (a.fed() + t.hunger().prey()));
            a.setPause(t.touch().pause());
        });
    }

    /** Puts out or knocks down the nearest light round an angel. */
    static boolean putOut(WeepingAngel a, ServerLevel level, int radius) {
        if (!EventHooks.canEntityGrief(level, a)) {
            return false;
        }
        Optional<BlockPos> light = BlockPos.findClosestMatch(a.blockPosition(), radius, radius / 2 + 1, at -> {
            BlockState s = level.getBlockState(at);
            return s.is(AngelContent.PUT_OUT) && s.hasProperty(BlockStateProperties.LIT)
                    && s.getValue(BlockStateProperties.LIT) || s.is(AngelContent.KNOCK_DOWN);
        });
        light.ifPresent(at -> {
            BlockState s = level.getBlockState(at);
            if (s.is(AngelContent.KNOCK_DOWN)) {
                level.destroyBlock(at, true, a);
            } else {
                level.setBlock(at, s.setValue(BlockStateProperties.LIT, false), Block.UPDATE_ALL);
                level.playSound(null, at, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 1, 0.7F);
            }
        });
        return light.isPresent();
    }

    /** Someone they know calls to them from where the angel is. */
    private static void call(WeepingAngel a, ServerPlayer prey) {
        prey.sendSystemMessage(Component.translatable("tardis_angels.says", a.voice(), Component.translatable(
                "tardis_angels.voice." + a.getRandom().nextInt(VOICE_LINES), prey.getDisplayName()))
                .withStyle(ChatFormatting.ITALIC));
    }

    /** An angel that can hold no more time wakes a statue nobody is looking at with some of it. */
    static boolean wakeStatue(WeepingAngel a, ServerLevel level, AngelTuning.Tricks k) {
        if (a.fed() < k.wakeStatuesAt() || a.kin(level, 48).size() + 1 >= k.most()) {
            return false;
        }
        int r = (int) Math.ceil(k.wakeStatueRadius());
        Optional<BlockPos> found = BlockPos.findClosestMatch(a.blockPosition(), r, Math.min(r, 6), at ->
                level.getBlockState(at).is(AngelContent.STATUE_BLOCK.get())
                        && level.getBlockEntity(at) instanceof AngelStatueBlockEntity s && !s.seen(level));
        if (found.isEmpty() || !(level.getBlockEntity(found.get()) instanceof AngelStatueBlockEntity s)) {
            return false;
        }
        s.wake(level, (float) k.wakeStatueCost() / 2);
        a.setFed((float) (a.fed() - k.wakeStatueCost()));
        return true;
    }

    // ---------------------------------------------------------------- drawn to time

    private static void draw(MinecraftServer server) {
        AngelTuning t = AngelTuning.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ServerLevel level = p.serverLevel();
            if (level.getDifficulty() != Difficulty.PEACEFUL && AngelTouch.canTake(p) && !level.isDay()
                    && level.dimensionType().hasSkyLight() && !PastWorlds.isPast(level.dimension())
                    && !PastWorlds.timeless(server, level) && level.random.nextFloat() < t.hunts().chance()
                    && timeAbout(p, t.hunts())) {
                come(p, t);
            }
        }
    }

    /** Whether a player has enough time about them to draw an angel. */
    static boolean timeAbout(ServerPlayer p, AngelTuning.Hunts h) {
        if (h.cells() > 0) {
            long carried = 0;
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                carried += TimeCharge.of(inv.getItem(i)).energy();
            }
            if (carried >= h.cells()) {
                return true;
            }
        }
        return h.tardis() > 0 && tardis(p.serverLevel(), p.blockPosition(), h.tardis()).isPresent();
    }

    /** A hungry angel comes for a player, out of their sight. */
    static Optional<WeepingAngel> come(ServerPlayer p, AngelTuning t) {
        ServerLevel level = p.serverLevel();
        AABB round = p.getBoundingBox().inflate(64);
        if (level.getEntitiesOfClass(WeepingAngel.class, round).size() >= t.tricks().most()) {
            return Optional.empty();
        }
        RandomSource random = level.random;
        for (int i = 0; i < 12; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double d = t.hunts().from() + random.nextDouble() * Math.max(0, t.hunts().to() - t.hunts().from());
            int x = (int) Math.floor(p.getX() + Math.cos(angle) * d);
            int z = (int) Math.floor(p.getZ() + Math.sin(angle) * d);
            if (!level.hasChunk(x >> 4, z >> 4)) {
                continue;
            }
            BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            WeepingAngel a = AngelContent.ANGEL.get().create(level);
            if (a == null || !level.getFluidState(at.below()).isEmpty()) {
                continue;
            }
            a.moveTo(x + 0.5, at.getY(), z + 0.5, random.nextFloat() * 360, 0);
            if (!level.noCollision(a) || level.players().stream().anyMatch(o -> AngelSight.sees(o, a,
                    t.sight().range()))) {
                continue;
            }
            a.setFed(t.hunts().fed());
            a.setDrawn();
            a.wake();
            level.addFreshEntity(a);
            return Optional.of(a);
        }
        return Optional.empty();
    }
}
