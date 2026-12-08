package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.IShearable;

/**
 * A pasture's real animals, worked by herders and butchers. Herders shear what is ready, gather from animals with a
 * container from the stores (milk with a bucket, {@code collect}) and breed a kind on its own food from the stores
 * while it has fewer than {@code breed_up_to}; butchers slaughter the adults of a kind beyond {@code keep}, for the
 * animal's own loot. Nothing comes from anywhere but the animals in the fence: a pasture with none gives nothing, and
 * a kind needs two to breed. Bodies do this while a player is near; otherwise it is owed and done at the colony's
 * step, the pasture's chunks kept loaded for it ({@code work_unloaded_land}) so the animals live, eat and grow.
 */
public final class Herds {
    /** Keeps an unwatched pasture's chunks loaded between steps, so its animals are there and live. */
    private static final TicketType<ChunkPos> WORK = TicketType.create("ringrealms_herd",
            Comparator.comparingLong(ChunkPos::toLong), 1200);
    private static final String COLLECTED = "ringrealms_collected";
    private static final ItemStack SHEARS = new ItemStack(Items.SHEARS);

    /** One piece of work: what, on which animal (a breeding's mate, a gathering's rule). */
    public record Task(String what, Animal animal, Animal mate, SiteTypeDef.Collect collect) {}

    private Herds() {}

    /** The animals standing in the pasture's fence. */
    public static List<Animal> animals(ServerLevel level, Site site) {
        if (site.cells.isEmpty()) {
            return List.of();
        }
        Set<Long> columns = new HashSet<>();
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE;
        for (int i = 0; i < site.cells.size(); i++) {
            BlockPos p = site.cell(i);
            columns.add(ChunkPos.asLong(p.getX(), p.getZ()));
            x0 = Math.min(x0, p.getX());
            z0 = Math.min(z0, p.getZ());
            y0 = Math.min(y0, p.getY());
            x1 = Math.max(x1, p.getX());
            z1 = Math.max(z1, p.getZ());
            y1 = Math.max(y1, p.getY());
        }
        AABB box = new AABB(x0, y0 - 1, z0, x1 + 1, y1 + 4, z1 + 1);
        return level.getEntitiesOfClass(Animal.class, box, a -> a.isAlive()
                && columns.contains(ChunkPos.asLong(a.getBlockX(), a.getBlockZ())));
    }

    /**
     * Whether the pasture's animals are loaded now. Unwatched, its chunks are asked for (and kept) when
     * {@code work_unloaded_land} allows it; the animals come in a few ticks later, so the work waits a step.
     */
    public static boolean ready(ServerLevel level, Site site) {
        Set<Long> chunks = new HashSet<>();
        for (int i = 0; i < site.cells.size(); i++) {
            BlockPos p = site.cell(i);
            chunks.add(ChunkPos.asLong(p.getX() >> 4, p.getZ() >> 4));
        }
        boolean all = true;
        boolean keep = Defs.settings().sim().workUnloadedLand();
        for (long ch : chunks) {
            all &= level.areEntitiesLoaded(ch);
            if (keep) {
                ChunkPos cp = new ChunkPos(ch);
                level.getChunkSource().addRegionTicket(WORK, cp, 2, cp);
            }
        }
        return all;
    }

    /** The food in the stores this animal breeds on, if there are two of it. */
    static ResourceLocation food(com.porcupinestudios.ringrealms.state.Stock store, Animal a) {
        for (var e : store.view().entrySet()) {
            if (e.getValue() >= 2 && a.isFood(new ItemStack(BuiltInRegistries.ITEM.get(e.getKey())))) {
                return e.getKey();
            }
        }
        return null;
    }

    private static ResourceLocation kind(Entity e) {
        return EntityType.getKey(e.getType());
    }

    private static boolean shearable(ServerLevel level, Animal a) {
        return a instanceof IShearable sh && !(a instanceof MushroomCow) && !a.isBaby()
                && sh.isShearable(null, SHEARS, level, a.blockPosition());
    }

    private static SiteTypeDef.Collect collectFrom(ServerLevel level, com.porcupinestudios.ringrealms.state.Stock store, SiteTypeDef.Herd herd, Animal a) {
        if (a.isBaby()) {
            return null;
        }
        for (SiteTypeDef.Collect c : herd.collect()) {
            if (c.entity().equals(kind(a)) && store.count(c.takes()) > 0) {
                long last = a.getPersistentData().contains(COLLECTED) ? a.getPersistentData().getLong(COLLECTED)
                        : Long.MIN_VALUE / 2;
                if (level.getGameTime() - last >= c.everyDays() * ColonySim.DAY) {
                    return c;
                }
            }
        }
        return null;
    }

    private static <T> T nearest(List<T> xs, java.util.function.Function<T, Vec3> at, Vec3 near) {
        T best = null;
        double bestD = Double.MAX_VALUE;
        for (T x : xs) {
            double d = at.apply(x).distanceToSqr(near);
            if (d < bestD) {
                bestD = d;
                best = x;
            }
        }
        return best;
    }

    /** A herder's next piece of work nearest {@code near}: shearing, gathering or breeding; null when there is none. */
    public static Task nextTend(ServerLevel level, Colony colony, Site site, SiteTypeDef.Herd herd, Vec3 near) {
        var store = Logistics.depot(colony, site);
        List<Animal> all = animals(level, site);
        Map<ResourceLocation, List<Animal>> byKind = new HashMap<>();
        for (Animal a : all) {
            byKind.computeIfAbsent(kind(a), k -> new ArrayList<>()).add(a);
        }
        List<Task> tasks = new ArrayList<>();
        for (Animal a : all) {
            if (shearable(level, a)) {
                tasks.add(new Task("shear", a, null, null));
                continue;
            }
            SiteTypeDef.Collect c = collectFrom(level, store, herd, a);
            if (c != null) {
                tasks.add(new Task("collect", a, null, c));
                continue;
            }
            List<Animal> same = byKind.get(kind(a));
            if (same.size() < herd.breedUpTo() && !a.isBaby() && a.getAge() == 0 && food(store, a) != null) {
                for (Animal m : same) {
                    if (m != a && !m.isBaby() && m.getAge() == 0) {
                        tasks.add(new Task("breed", a, m, null));
                        break;
                    }
                }
            }
        }
        return nearest(tasks, t -> t.animal().position(), near);
    }

    /** A butcher's next animal nearest {@code near}: an adult of a kind with more than {@code keep} adults. */
    public static Task nextSlaughter(ServerLevel level, Colony colony, Site site, SiteTypeDef.Herd herd, Vec3 near) {
        Map<ResourceLocation, List<Animal>> adults = new HashMap<>();
        for (Animal a : animals(level, site)) {
            if (!a.isBaby()) {
                adults.computeIfAbsent(kind(a), k -> new ArrayList<>()).add(a);
            }
        }
        List<Animal> over = new ArrayList<>();
        for (List<Animal> xs : adults.values()) {
            if (xs.size() > herd.keep()) {
                over.addAll(xs);
            }
        }
        Animal a = nearest(over, Animal::position, near);
        return a == null ? null : new Task("slaughter", a, null, null);
    }

    private static void keep(com.porcupinestudios.ringrealms.state.Stock store, Animal from, List<ItemStack> items) {
        for (ItemStack s : items) {
            if (!s.isEmpty()) {
                store.add(BuiltInRegistries.ITEM.getKey(s.getItem()), s.getCount());
                Pickup.show((ServerLevel) from.level(), from.position().add(0, 0.6, 0), s);
            }
        }
    }

    /** Does a piece of work for real. Whether it was done (the animal may have gone or changed meanwhile). */
    public static boolean act(ServerLevel level, com.porcupinestudios.ringrealms.state.Stock store, Task t) {
        Animal a = t.animal();
        if (!a.isAlive()) {
            return false;
        }
        switch (t.what()) {
            case "shear" -> {
                if (!shearable(level, a)) {
                    return false;
                }
                keep(store, a, ((IShearable) a).onSheared(null, SHEARS, level, a.blockPosition()));
                return true;
            }
            case "collect" -> {
                SiteTypeDef.Collect c = t.collect();
                if (store.take(c.takes(), 1) != 1) {
                    return false;
                }
                store.add(c.gives(), 1);
                Pickup.show(level, a.position().add(0, 0.6, 0), new ItemStack(BuiltInRegistries.ITEM.get(c.gives())));
                a.getPersistentData().putLong(COLLECTED, level.getGameTime());
                level.playSound(null, a, SoundEvents.COW_MILK, SoundSource.NEUTRAL, 1, 1);
                return true;
            }
            case "breed" -> {
                Animal m = t.mate();
                ResourceLocation food = food(store, a);
                if (m == null || !m.isAlive() || a.getAge() != 0 || m.getAge() != 0 || food == null) {
                    return false;
                }
                var baby = a.getBreedOffspring(level, m);
                if (baby == null) {
                    return false;
                }
                store.take(food, 2);
                baby.setBaby(true);
                baby.moveTo(a.getX(), a.getY(), a.getZ(), a.getYRot(), 0);
                level.addFreshEntityWithPassengers(baby);
                a.setAge(6000);
                m.setAge(6000);
                level.broadcastEntityEvent(a, (byte) 18);
                level.broadcastEntityEvent(m, (byte) 18);
                return true;
            }
            case "slaughter" -> {
                LootTable table = level.getServer().reloadableRegistries().getLootTable(a.getLootTable());
                LootParams params = new LootParams.Builder(level)
                        .withParameter(LootContextParams.THIS_ENTITY, a)
                        .withParameter(LootContextParams.ORIGIN, a.position())
                        .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic())
                        .create(LootContextParamSets.ENTITY);
                keep(store, a, table.getRandomItems(params));
                level.sendParticles(ParticleTypes.POOF, a.getX(), a.getY() + 0.5, a.getZ(), 12, 0.3, 0.3, 0.3, 0.02);
                level.playSound(null, a, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.NEUTRAL, 1, 1);
                a.remove(Entity.RemovalReason.KILLED);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** Owed work done now: up to {@code actions} pieces of herding or butchering. Returns how many were done. */
    public static int work(ServerLevel level, Colony colony, Site site, SiteTypeDef.Herd herd, boolean butcher,
            int actions) {
        Vec3 from = Vec3.atCenterOf(site.marker);
        int done = 0;
        while (done < actions) {
            Task t = butcher ? nextSlaughter(level, colony, site, herd, from)
                    : nextTend(level, colony, site, herd, from);
            if (t == null || !act(level, Logistics.depot(colony, site), t)) {
                break;
            }
            done++;
        }
        return done;
    }

    /** Wool grows back on a sheared sheep left alone for {@code days} (a sheep regrows it by grazing). */
    public static void regrow(ServerLevel level, Site site, double days) {
        for (Animal a : animals(level, site)) {
            if (a instanceof Sheep s && s.isSheared() && level.random.nextDouble() < Math.min(1, days)) {
                s.setSheared(false);
            }
        }
    }
}
