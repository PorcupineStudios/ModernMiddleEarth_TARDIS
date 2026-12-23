package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringbearer.api.people.Hold;
import com.porcupinestudios.ringbearer.api.people.People;
import com.porcupinestudios.ringbearer.api.people.PeopleProvider;
import com.porcupinestudios.ringbearer.api.people.Person;
import com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent;
import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.NeedState;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;

/**
 * Colonists that something outside the colony has ({@link Colonist.Held}): other mods take them and give them back
 * through the API's {@link People}. A held colonist keeps their bed and stands still in time: no needs, no work, no
 * body, no part in quarrels or crimes. While the hold is secret the colony shows them as if they were there, with
 * their job and no work done; once it is known they are missing and the job goes to someone else.
 */
public final class Taken implements PeopleProvider {
    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterProvidersEvent e) -> e.people(new Taken()));
    }

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /** Runs {@code f} on a living colonist and their colony; empty if there is none by that id. */
    private static <T> Optional<T> with(MinecraftServer server, UUID id, BiFunction<Colony, Colonist, T> f) {
        for (Colony colony : Colonies.get(server).all()) {
            Colonist c = colony.colonist(id).orElse(null);
            if (c != null && c.alive) {
                return Optional.ofNullable(f.apply(colony, c));
            }
        }
        return Optional.empty();
    }

    private static Person person(Colony colony, Colonist c) {
        return new Person(c.id(), Component.literal(c.name()), Optional.ofNullable(colony.charter.owner()),
                GlobalPos.of(colony.charter.dimension(), colony.hall()), Map.copyOf(c.skills));
    }

    @Override
    public Optional<Person> person(LivingEntity body) {
        return body instanceof ColonistEntity e && body.getServer() != null && e.colonistId() != null
                ? person(body.getServer(), e.colonistId()) : Optional.empty();
    }

    @Override
    public Optional<Person> person(MinecraftServer server, UUID id) {
        return with(server, id, Taken::person);
    }

    @Override
    public boolean hold(MinecraftServer server, UUID id, Hold hold) {
        return with(server, id, (colony, c) -> {
            if (c.held != null) {
                return false;
            }
            long now = now(server);
            c.held = new Colonist.Held(hold.reason(), now, hold.secret());
            for (NeedState need : c.needs.values()) {
                need.set(now, need.at(now, ColonySim.DAY), 0);
            }
            Bodies.release(colony, id);
            if (!hold.secret()) {
                missing(server, colony, c);
            }
            Colonies.get(server).setDirty();
            return true;
        }).orElse(false);
    }

    @Override
    public void noticed(MinecraftServer server, UUID id) {
        with(server, id, (colony, c) -> {
            if (c.held != null && c.held.secret()) {
                c.held = new Colonist.Held(c.held.reason(), c.held.since(), false);
                missing(server, colony, c);
                Colonies.get(server).setDirty();
            }
            return true;
        });
    }

    private static void missing(MinecraftServer server, Colony colony, Colonist c) {
        tell(colony, c, "colonist_missing", now(server));
        Events.log(server, colony, Events.MISSING, c, c.held.reason());
    }

    /** Everyone else in the colony remembers it. */
    private static void tell(Colony colony, Colonist about, String thought, long now) {
        for (Colonist o : colony.colonists) {
            if (o != about && o.present()) {
                ColonySim.remember(o, RingRealms.id(thought), now);
            }
        }
    }

    @Override
    public boolean giveBack(ServerLevel level, UUID id, Vec3 at, float yaw, boolean rescued) {
        MinecraftServer server = level.getServer();
        return with(server, id, (colony, c) -> {
            if (c.held == null) {
                return false;
            }
            // the same world: they stand there and walk home; from anywhere else they are home at the next step
            boolean near = level.dimension().equals(colony.charter.dimension());
            back(server, colony, c, now(server), rescued, () -> {
                if (near) {
                    Bodies.spawn(level, colony, c, at, yaw);
                }
            });
            return true;
        }).orElse(false);
    }

    private static void back(MinecraftServer server, Colony colony, Colonist c, long now, boolean rescued,
            Runnable body) {
        boolean known = !c.held.secret();
        c.starvationSince += now - c.held.since(); // no time passed for them
        c.held = null;
        body.run();
        if (rescued) {
            ColonySim.remember(c, RingRealms.id("rescued"), now);
        }
        if (known || rescued) {
            tell(colony, c, "colonist_found", now);
            Events.log(server, colony, Events.FOUND, c, "");
        }
        Colonies.get(server).setDirty();
    }

    @Override
    public boolean died(MinecraftServer server, UUID id, String cause) {
        return with(server, id, (colony, c) -> {
            ServerLevel level = server.getLevel(colony.charter.dimension());
            if (level == null) {
                return false;
            }
            ColonySim.die(level, colony, c, now(server), cause);
            Colonies.get(server).setDirty();
            return true;
        }).orElse(false);
    }

    @Override
    public Optional<LivingEntity> stranger(ServerLevel level, BlockPos near, RandomSource random) {
        // rolled as if a colony stood there, so they are of the peoples who live around it
        Colony there = new Colony(new Colony.Charter(UUID.randomUUID(), Util.NIL_UUID, level.dimension(), near, 0), "");
        ColonistEntity body = RRContent.COLONIST.get().create(level);
        return body == null ? Optional.empty() : Recruit.roll(level, there, now(level.getServer()), random).map(c -> {
            Bodies.look(body, there, c);
            body.setNewcomer(c.who);
            return body;
        });
    }

    @Override
    public boolean settle(ServerLevel level, LivingEntity stranger, Player host) {
        Colonist.Who who = stranger instanceof ColonistEntity e ? e.newcomer().orElse(null) : null;
        Colony colony = Colonies.get(level.getServer()).ownedBy(host.getUUID()).stream()
                .filter(c -> c.charter.dimension().equals(level.dimension()))
                .min(Comparator.comparingDouble(c -> c.hall().distSqr(stranger.blockPosition()))).orElse(null);
        if (who == null || colony == null) {
            return false;
        }
        long now = now(level.getServer());
        long decide = (long) (Defs.settings().immigration().decideDays() * ColonySim.DAY);
        return Recruit.known(who, colony, now, level.random).map(c -> {
            colony.applicants.add(new Colony.Applicant(c, now, now + decide));
            Events.log(level.getServer(), colony, Events.APPLIED, c, c.who.race().toString());
            Colonies.get(level.getServer()).setDirty();
            return true;
        }).orElse(false);
    }

    /** Whoever nobody has any more (the pod is gone, the mod is gone) comes home by themselves. */
    static void recheck(ServerLevel level, Colony colony, long now) {
        for (Colonist c : colony.colonists) {
            if (c.alive && c.held != null && !People.isHeld(level.getServer(), c.id())) {
                back(level.getServer(), colony, c, Math.max(now, c.held.since()), false, () -> {});
            }
        }
    }

    /** Someone {@code c} lives or works with who has been secretly replaced, or null: people notice, and say so. */
    static Colonist oddNeighbour(Colony colony, Colonist c) {
        for (Colonist o : colony.colonists) {
            if (o != c && o.alive && o.held != null && o.held.secret()
                    && (o.home >= 0 && o.home == c.home || o.job != null && o.job.equals(c.job))) {
                return o;
            }
        }
        return null;
    }
}
