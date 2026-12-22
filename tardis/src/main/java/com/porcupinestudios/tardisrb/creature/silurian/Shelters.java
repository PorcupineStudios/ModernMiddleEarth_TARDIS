package com.porcupinestudios.tardisrb.creature.silurian;

import com.porcupinestudios.tardisrb.progression.Overrides;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * The shelters that are loaded, what they hear, and who a Silurian takes for an enemy. A shelter is its core
 * ({@link ShelterCoreEntity}); this only finds them.
 */
public final class Shelters {
    /** Held in the main hand, asks to talk. */
    public static final TagKey<Item> PARLEY = TagKey.create(Registries.ITEM,
            com.porcupinestudios.tardisrb.TardisRB.id("silurian_parley"));
    private static final Map<ResourceKey<Level>, Set<ShelterCoreEntity>> LOADED = new HashMap<>();
    /** When each player last hurt a Silurian (this run of the server only). */
    private static final Map<UUID, Long> GRUDGES = new HashMap<>();

    private Shelters() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(Shelters::hear);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            LOADED.clear();
            GRUDGES.clear();
        });
    }

    static void add(ShelterCoreEntity core) {
        LOADED.computeIfAbsent(core.getLevel().dimension(), k -> new HashSet<>()).add(core);
    }

    static void remove(ShelterCoreEntity core) {
        Set<ShelterCoreEntity> set = LOADED.get(core.getLevel().dimension());
        if (set != null) {
            set.remove(core);
        }
    }

    public static Collection<ShelterCoreEntity> loaded(Level level) {
        return level.isClientSide ? List.of() : List.copyOf(LOADED.getOrDefault(level.dimension(), Set.of()));
    }

    /** The nearest loaded shelter whose core is within a distance on the map, whatever the height. */
    public static Optional<ShelterCoreEntity> near(Level level, BlockPos pos, double distance) {
        return loaded(level).stream().filter(c -> flat(c.getBlockPos(), pos) <= distance * distance)
                .min(java.util.Comparator.comparingDouble(c -> c.getBlockPos().distSqr(pos)));
    }

    private static double flat(BlockPos a, BlockPos b) {
        double x = a.getX() - b.getX();
        double z = a.getZ() - b.getZ();
        return x * x + z * z;
    }

    private static void hear(VanillaGameEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || LOADED.getOrDefault(level.dimension(), Set.of()).isEmpty()) {
            return;
        }
        SilurianSettings.Noise noise = SilurianData.settings().noise();
        Float weight = event.getVanillaEvent().unwrapKey().map(k -> noise.weights().get(k.location())).orElse(null);
        Entity cause = event.getCause();
        if (weight == null || cause instanceof BodyHeat.ColdBlooded) {
            return;
        }
        Vec3 at = event.getEventPosition();
        for (ShelterCoreEntity core : loaded(level)) {
            if (cause instanceof ServerPlayer p && core.treaty(p)) {
                continue;
            }
            core.disturb(Noise.heard(weight, Math.sqrt(core.getBlockPos().distToCenterSqr(at)), noise.radius()));
        }
    }

    // ---- friend or enemy

    /** This player hurt a Silurian just now: no parley and no mask helps for a while. */
    static void grudge(Player player) {
        GRUDGES.put(player.getUUID(), player.level().getGameTime());
    }

    static boolean grudged(Player player) {
        Long at = GRUDGES.get(player.getUUID());
        return at != null && player.level().getGameTime() - at < SilurianData.settings().trust().grudge();
    }

    /** Whether a player carries what a shelter's doors know: a warrior's mask on, or a treaty seal. */
    public static boolean passes(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(Silurians.MASK.get())
                || player.getInventory().contains(s -> s.is(Silurians.SEAL.get()));
    }

    /** Whether a creature of this shelter (null: of none) goes for a target it wasn't hurt by. */
    static boolean enemy(LivingEntity self, ShelterCoreEntity core, LivingEntity target) {
        if (target instanceof BodyHeat.ColdBlooded || target == self) {
            return false;
        }
        if (target instanceof ServerPlayer player) {
            if (Overrides.creative(Optional.of(player)) || player.isSpectator()) {
                return false;
            }
            if (core != null && (core.treaty(player)
                    || core.standing(player) >= SilurianData.settings().trust().safe())) {
                return false;
            }
            if (grudged(player)) {
                return true;
            }
            boolean parley = player.getMainHandItem().is(PARLEY);
            boolean disguised = player.getItemBySlot(EquipmentSlot.HEAD).is(Silurians.MASK.get())
                    && self.distanceToSqr(player) > 9;
            return !parley && !disguised;
        }
        return target instanceof net.minecraft.world.entity.npc.AbstractVillager && core != null
                && core.phase() == ShelterPhase.AWAKE;
    }
}
