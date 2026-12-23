package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.people.Hold;
import com.porcupinestudios.ringbearer.api.people.PeopleProvider;
import com.porcupinestudios.ringbearer.api.people.Person;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Colonists for the GameTests, where no colony mod is installed: whichever creature a test says is one. */
final class TestPeople implements PeopleProvider {
    /** A person, and what has become of them. */
    static final class Life {
        final Person person;
        Hold held;
        String died;
        Vec3 back;
        boolean rescued;

        private Life(Person person) {
            this.person = person;
        }
    }

    private static final Map<UUID, Life> LIVES = new HashMap<>();
    /** Body to person. */
    private static final Map<UUID, UUID> BODIES = new HashMap<>();

    static Life make(LivingEntity body, String name, UUID leader, Map<String, Double> skills) {
        Life life = new Life(new Person(UUID.randomUUID(), Component.literal(name), Optional.of(leader),
                GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), skills));
        LIVES.put(life.person.id(), life);
        BODIES.put(body.getUUID(), life.person.id());
        return life;
    }

    @Override
    public Optional<Person> person(LivingEntity body) {
        return Optional.ofNullable(LIVES.get(BODIES.get(body.getUUID()))).map(l -> l.person);
    }

    @Override
    public Optional<Person> person(MinecraftServer server, UUID id) {
        return Optional.ofNullable(LIVES.get(id)).map(l -> l.person);
    }

    @Override
    public boolean hold(MinecraftServer server, UUID id, Hold hold) {
        Life life = LIVES.get(id);
        if (life == null || life.held != null) {
            return false;
        }
        life.held = hold;
        return true;
    }

    @Override
    public void noticed(MinecraftServer server, UUID id) {}

    @Override
    public boolean giveBack(ServerLevel level, UUID id, Vec3 at, float yaw, boolean rescued) {
        Life life = LIVES.get(id);
        if (life == null || life.held == null) {
            return false;
        }
        life.held = null;
        life.back = at;
        life.rescued = rescued;
        return true;
    }

    @Override
    public boolean died(MinecraftServer server, UUID id, String cause) {
        Life life = LIVES.get(id);
        if (life != null) {
            life.died = cause;
        }
        return life != null;
    }

    @Override
    public Optional<LivingEntity> stranger(ServerLevel level, BlockPos near, RandomSource random) {
        return Optional.empty();
    }

    @Override
    public boolean settle(ServerLevel level, LivingEntity stranger, Player host) {
        return false;
    }
}
