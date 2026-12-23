package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.disguise.Disguise;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import java.util.EnumSet;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * What a Justice Department crew came for: they watch the target in a local shape, walk up, turn into the target
 * itself and carry out the sentence, or introduce themselves to someone with a good record. Saved with the machine.
 */
public final class Mission {
    public enum Kind {
        /** A wanted player. */
        ARREST,
        /** A war criminal near a player. */
        PATROL,
        /** A commended player. */
        INVITE
    }

    public enum Phase {
        WATCH, APPROACH, REVEAL, SENTENCE, GREET, HOLD, DEPART
    }

    private final Kind kind;
    private final UUID target;
    private Phase phase = Phase.WATCH;
    private int inPhase;
    private int age;
    private int missing;
    /** Ticks it has had someone to sentence and no way to reach them. */
    private int blocked;

    public Mission(Kind kind, UUID target) {
        this.kind = kind;
        this.target = target;
    }

    public Kind kind() {
        return kind;
    }

    public UUID target() {
        return target;
    }

    public Phase phase() {
        return phase;
    }

    public void enter(Phase next) {
        phase = next;
        inPhase = 0;
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("kind", kind.name());
        t.putUUID("target", target);
        t.putString("phase", phase.name());
        t.putInt("in_phase", inPhase);
        t.putInt("age", age);
        return t;
    }

    @Nullable
    static Mission load(CompoundTag t) {
        try {
            Mission m = new Mission(Kind.valueOf(t.getString("kind")), t.getUUID("target"));
            m.phase = Phase.valueOf(t.getString("phase"));
            m.inPhase = t.getInt("in_phase");
            m.age = t.getInt("age");
            return m;
        } catch (IllegalArgumentException e) {
            return null; // from a newer version: the crew goes home
        }
    }

    @Nullable
    private LivingEntity find(Teselecta machine) {
        return ((ServerLevel) machine.level()).getEntity(target) instanceof LivingEntity l && l.isAlive() ? l : null;
    }

    /** Someone struck the machine. */
    void attacked(Teselecta machine, LivingEntity attacker) {
        if (attacker.getUUID().equals(target) && (phase == Phase.WATCH || phase == Phase.APPROACH)) {
            enter(kind == Kind.INVITE ? Phase.DEPART : Phase.REVEAL); // it knows it is found out
        }
    }

    /** The one it came to praise uses it: they are asked aboard. */
    boolean greeted(Teselecta machine, Player player) {
        if (phase != Phase.GREET || !player.getUUID().equals(target)) {
            return false;
        }
        Fleet.Vessel v = machine.vessel();
        v.allow(player.getUUID());
        Fleet.get(machine.getServer()).beamAboard(player, machine);
        enter(Phase.HOLD);
        return true;
    }

    void tick(Teselecta machine) {
        TeselectaTuning.Law law = TeselectaTuning.get().law();
        LivingEntity t = find(machine);
        inPhase++;
        age++;
        if (phase != Phase.HOLD && phase != Phase.DEPART) {
            if (t == null && inPhase % 5 == 0 && Fleet.get(machine.getServer()).aboard(machine.getServer(),
                    machine.vessel()).stream().anyMatch(e -> e.getUUID().equals(target))) {
                enter(Phase.HOLD); // it has them
                return;
            }
            missing = t == null ? missing + 1 : 0;
            if (missing > 100 || age > law.giveUpTicks()) {
                enter(Phase.DEPART);
            }
            if (t == null) {
                return;
            }
        }
        switch (phase) {
            case WATCH -> {
                double d = machine.distanceTo(t);
                if (d > 14 && inPhase % 20 == 1) {
                    machine.getNavigation().moveTo(t, 0.9);
                } else if (d < 9) {
                    machine.getNavigation().stop();
                }
                if (d < 20) {
                    machine.getLookControl().setLookAt(t, 20, 20);
                }
                if (inPhase > (kind == Kind.ARREST ? law.watchTicks() : 100) && d < 32) {
                    enter(Phase.APPROACH);
                }
            }
            case APPROACH -> {
                machine.getLookControl().setLookAt(t, 30, 30);
                if (inPhase % 10 == 1) {
                    machine.getNavigation().moveTo(t, 1.15);
                }
                if (machine.distanceTo(t) < 5 && machine.hasLineOfSight(t)) {
                    enter(Phase.REVEAL);
                } else if (inPhase % 240 == 239) {
                    closeIn(machine, t);
                }
            }
            case REVEAL -> reveal(machine, t);
            case SENTENCE -> sentence(machine, t);
            case GREET -> {
                machine.getLookControl().setLookAt(t, 30, 30);
                if (inPhase > 2400) {
                    enter(Phase.DEPART);
                }
            }
            case HOLD -> hold(machine);
            case DEPART -> depart(machine);
        }
    }

    private void reveal(Teselecta machine, LivingEntity t) {
        machine.getNavigation().stop();
        machine.getLookControl().setLookAt(t, 30, 30);
        if (inPhase == 1) {
            // into the accused's own face, or its own form for a friend
            machine.shift(kind == Kind.INVITE ? Disguise.NONE : Disguises.of(t).filter(machine::fits)
                    .orElse(Disguise.NONE), machine);
            if (t instanceof ServerPlayer p) {
                p.displayClientMessage(Component.translatable(
                        kind == Kind.INVITE ? "teselecta.say.commended" : "teselecta.say.guilty"), false);
                if (kind == Kind.ARREST) {
                    var charges = Justice.charges(p);
                    charges.forEach(c -> p.displayClientMessage(c, false));
                    if (charges.isEmpty()) {
                        p.displayClientMessage(Component.translatable("teselecta.say.sealed"), false);
                    }
                }
            }
        }
        if (inPhase > TeselectaTuning.get().shape().shiftTicks() + 20) {
            enter(kind == Kind.INVITE ? Phase.GREET : Phase.SENTENCE);
        }
    }

    private void sentence(Teselecta machine, LivingEntity t) {
        if (Fleet.isShrinking(t)) {
            machine.stopBeam();
            return;
        }
        machine.getLookControl().setLookAt(t, 60, 60);
        TeselectaTuning tune = TeselectaTuning.get();
        // enough to go on with; the rest of the sentence is served inside
        if (t instanceof Player && inPhase >= tune.law().captureAfter() && inPhase % 40 == 0
                && machine.distanceTo(t) < tune.weapons().shrinkRange() * 0.8 && Fleet.canShrink(t)) {
            machine.stopBeam();
            machine.miniaturise(t, machine);
            return;
        }
        if (machine.canBeam(t)) {
            blocked = 0;
            machine.beam(t);
            if (machine.distanceTo(t) < 7) {
                machine.getNavigation().stop();
            }
        } else {
            if (inPhase % 5 == 0) {
                machine.getNavigation().moveTo(t, 1.35);
            }
            if (++blocked >= 160) {
                blocked = 0;
                closeIn(machine, t);
            }
        }
    }

    /** It can't find a way there on foot (walls, water, a box in the way): its ship's receiver sets it down nearer. */
    private static void closeIn(Teselecta machine, LivingEntity t) {
        Vec3 at = Justice.spot((ServerLevel) machine.level(), t, 9);
        if (at != null) {
            machine.playSound(TeselectaSounds.RECEIVE.get(), 0.6F, 0.8F);
            machine.getNavigation().stop();
            machine.teleportTo(at.x, at.y, at.z);
        }
    }

    /** Somebody is aboard: walk about as a local until they are done for, or gone. */
    private void hold(Teselecta machine) {
        if (inPhase == 60) {
            machine.shift(Justice.localShape(machine, machine), machine);
        }
        if (inPhase % 160 == 100) {
            Vec3 to = DefaultRandomPos.getPos(machine, 8, 4);
            if (to != null) {
                machine.getNavigation().moveTo(to.x, to.y, to.z, 0.7);
            }
        }
        if (inPhase % 40 == 39 && Fleet.get(machine.getServer()).aboard(machine.getServer(), machine.vessel()).stream()
                .noneMatch(e -> e instanceof Player)) {
            enter(Phase.DEPART);
        }
    }

    private void depart(Teselecta machine) {
        if (inPhase == 1) {
            machine.stopBeam();
            machine.getNavigation().stop();
            machine.shift(Disguise.NONE, machine);
            machine.playSound(TeselectaSounds.START.get(), 1, 1.2F);
        }
        ServerLevel level = (ServerLevel) machine.level();
        level.sendParticles(ParticleTypes.END_ROD, machine.getX(), machine.getY() + inPhase * 0.03, machine.getZ(), 3,
                0.35, 0.1, 0.35, 0.01);
        if (inPhase > 70) {
            Fleet fleet = Fleet.get(machine.getServer());
            fleet.evacuate(machine.vessel(), Component.translatable("teselecta.departing"));
            fleet.retire(machine.vessel());
            machine.playSound(TeselectaSounds.RECEIVE.get(), 1.2F, 0.7F);
            machine.discard();
        }
    }

    /** The target is dead or has served its time. */
    void done() {
        enter(Phase.DEPART);
    }

    /** Runs the machine's mission while officers have it. */
    static final class MissionGoal extends Goal {
        private final Teselecta machine;

        MissionGoal(Teselecta machine) {
            this.machine = machine;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return machine.mission() != null && machine.aiFree();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (machine.mission() != null) {
                machine.mission().tick(machine);
            }
        }
    }
}
