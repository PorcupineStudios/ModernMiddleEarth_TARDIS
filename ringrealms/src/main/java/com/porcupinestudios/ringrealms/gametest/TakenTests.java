package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.people.Hold;
import com.porcupinestudios.ringbearer.api.people.People;
import com.porcupinestudios.ringbearer.api.people.Person;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.sim.Bodies;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Events;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Colonists taken by other mods and given back, through the API as those mods do it ({@code sim/Taken}). */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TakenTests {
    private static final String BATCH = "ringrealms_taken";
    private static final ResourceLocation MAN = RingRealms.id("man");
    private static final Set<UUID> HELD = new HashSet<>();

    static {
        People.addHolder((server, id) -> HELD.contains(id));
    }

    private TakenTests() {}

    private static Colony three(GameTestHelper h) {
        ground(h, 9);
        Colony c = colony(h);
        settle(c, MAN, 3, h.getLevel().getGameTime(), RandomSource.create(5));
        return c;
    }

    private static boolean feels(Colonist c, String thought) {
        return c.memories.stream().anyMatch(m -> m.toString().contains(thought));
    }

    private static boolean logged(Colony c, ResourceLocation type) {
        return c.journal.latest(20).stream().anyMatch(e -> e.toString().contains(type.toString()));
    }

    /** Replaced in secret, found out, and freed: needs stand still, the job is kept until the colony knows. */
    @GameTest(template = "field", batch = BATCH)
    public static void takenAndFreed(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        Colony c = three(h);
        Colonist p = c.living().get(0);
        Colonist other = c.living().get(1);
        p.job = RingRealms.id("farmer");
        Bodies.sync(level, c);
        LivingEntity body = (LivingEntity) Bodies.body(level, c, p.id());
        check(body != null, "a body is made");
        Person who = People.of(body).orElseThrow();
        check(who.id().equals(p.id()) && who.name().getString().equals(p.name()), "the body is known as its colonist");
        HELD.add(p.id());
        check(People.hold(server, p.id(), new Hold("ringrealms.held.lost", true)), "they can be taken");
        check(!People.hold(server, p.id(), new Hold("ringrealms.held.lost", true)), "but only once");
        body.discard();
        Bodies.sync(level, c);
        check(Bodies.body(level, c, p.id()) == null, "no second body is made for them");
        check(!p.working() && p.alive, "they are alive and do no work");
        check(p.shownState().equals(p.state) && p.job != null, "the colony doesn't know");
        long later = level.getGameTime() + 30 * ColonySim.DAY;
        double before = p.needs.values().stream().mapToDouble(n -> n.at(level.getGameTime(), ColonySim.DAY)).sum();
        double after = p.needs.values().stream().mapToDouble(n -> n.at(later, ColonySim.DAY)).sum();
        check(Math.abs(before - after) < 1e-6, "a month doesn't make them hungry: " + before + ", " + after);

        // saved and loaded: still held
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        Colonist read = Colonist.CODEC.parse(ops, Colonist.CODEC.encodeStart(ops, p).getOrThrow()).getOrThrow();
        check(p.held.equals(read.held), "a hold is saved");

        People.noticed(server, p.id());
        check(p.shownState().equals("missing"), "now they are missing");
        check(feels(other, "colonist_missing") && logged(c, Events.MISSING), "and the others know");

        HELD.remove(p.id());
        Vec3 at = h.absolutePos(new BlockPos(5, 2, 5)).getBottomCenter();
        check(People.giveBack(level, p.id(), at, 90, true), "they are given back");
        var back = Bodies.body(level, c, p.id());
        check(back != null && back.position().distanceTo(at) < 0.1, "standing where they were freed");
        check(p.held == null && feels(p, "rescued") && feels(other, "colonist_found"), "and everyone is glad");
        check(!People.giveBack(level, p.id(), at, 90, true), "only once");
        end(h, c);
        h.succeed();
    }

    /** Somebody the colony never knew, freed by its owner, asks to live there. */
    @GameTest(template = "field", batch = BATCH)
    public static void strangersAskToStay(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ground(h, 9);
        var owner = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var other = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        other.setUUID(UUID.randomUUID());
        Colony c = colony(h, owner.getUUID());
        LivingEntity made = People.stranger(level, c.hall(), RandomSource.create(9)).orElseThrow();
        check(made.hasCustomName() && People.of(made).isEmpty(), "somebody with a name whom nobody knows");
        check(!People.settle(level, made, other), "someone without a colony has nowhere to take them");
        check(People.settle(level, made, owner), "the owner has");
        check(c.applicants.size() == 1 && c.applicants.get(0).colonist().name().equals(made.getCustomName().getString()),
                "the same person asks to join");
        end(h, c);
        h.succeed();
    }

    /** Whoever nobody has any more comes home by themselves; who is still held doesn't. */
    @GameTest(template = "field", batch = BATCH)
    public static void lostHoldsEnd(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Colony c = three(h);
        List<Colonist> all = c.living();
        Colonist lost = all.get(0);
        Colonist kept = all.get(1);
        HELD.add(kept.id());
        People.hold(level.getServer(), lost.id(), new Hold("ringrealms.held.lost", false));
        People.hold(level.getServer(), kept.id(), new Hold("ringrealms.held.lost", false));
        check(lost.held != null && kept.held != null, "both held");
        ColonySim.step(level, c, level.getGameTime() + ColonySim.DAY);
        check(lost.held == null, "nobody has this one, so they are home");
        check(kept.held != null, "this one is still held");
        check(People.died(level.getServer(), kept.id(), "test") && !kept.alive && kept.held == null,
                "someone can die where they are held");
        HELD.remove(kept.id());
        end(h, c);
        h.succeed();
    }
}
