package com.porcupinestudios.ringbearer.api.people;

import com.porcupinestudios.ringbearer.api.provider.Providers;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Asks every {@link PeopleProvider}. How to take somebody and give them back: api/docs/people.md. */
public final class People {
    private static final List<BiPredicate<MinecraftServer, UUID>> HOLDERS = new CopyOnWriteArrayList<>();

    private People() {}

    /** Whether any installed mod has such people at all. */
    public static boolean exist() {
        return !Providers.people().isEmpty();
    }

    public static Optional<Person> of(LivingEntity body) {
        if (!body.level().isClientSide) {
            for (PeopleProvider p : Providers.people()) {
                Optional<Person> who = p.person(body);
                if (who.isPresent()) {
                    return who;
                }
            }
        }
        return Optional.empty();
    }

    public static Optional<Person> of(MinecraftServer server, UUID id) {
        return Providers.people().stream().flatMap(p -> p.person(server, id).stream()).findFirst();
    }

    /** The id to remember somebody by: the person's, or for a creature without a life as data, its own. */
    public static UUID idOf(LivingEntity body) {
        return of(body).map(Person::id).orElseGet(body::getUUID);
    }

    public static boolean hold(MinecraftServer server, UUID id, Hold hold) {
        return Providers.people().stream().anyMatch(p -> p.hold(server, id, hold));
    }

    public static void noticed(MinecraftServer server, UUID id) {
        Providers.people().forEach(p -> p.noticed(server, id));
    }

    public static boolean giveBack(ServerLevel level, UUID id, Vec3 at, float yaw, boolean rescued) {
        return Providers.people().stream().anyMatch(p -> p.giveBack(level, id, at, yaw, rescued));
    }

    public static boolean died(MinecraftServer server, UUID id, String cause) {
        return Providers.people().stream().anyMatch(p -> p.died(server, id, cause));
    }

    public static Optional<LivingEntity> stranger(ServerLevel level, BlockPos near, RandomSource random) {
        return Providers.people().stream().flatMap(p -> p.stranger(level, near, random).stream()).findFirst();
    }

    public static boolean settle(ServerLevel level, LivingEntity stranger, Player host) {
        return Providers.people().stream().anyMatch(p -> p.settle(level, stranger, host));
    }

    /**
     * Every mod that holds people registers this at start-up: whether it still has somebody. Providers ask now and
     * then, and whoever nobody has any more goes home, so no lost pod, ship or uninstalled mod can cost a person.
     */
    public static void addHolder(BiPredicate<MinecraftServer, UUID> holds) {
        HOLDERS.add(holds);
    }

    public static boolean isHeld(MinecraftServer server, UUID id) {
        return HOLDERS.stream().anyMatch(h -> h.test(server, id));
    }
}
