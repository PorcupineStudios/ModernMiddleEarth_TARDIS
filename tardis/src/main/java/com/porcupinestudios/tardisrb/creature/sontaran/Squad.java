package com.porcupinestudios.tardisrb.creature.sontaran;

import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran.Gesture;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * One mind for a squad: who leads, whom they fight, which {@link Order} stands and each soldier's place in it. Soldiers
 * only ask; they never decide for the others.
 */
public final class Squad {
    private final UUID id;
    /** The leader first, then by id: a soldier's index is its place in the formation. */
    private final List<Sontaran> members = new ArrayList<>();
    /** Players who struck this squad: respect doesn't protect them from it any more. */
    private final Set<UUID> grudges = new HashSet<>();
    private Order order = Order.PATROL;
    @Nullable
    private LivingEntity foe;
    @Nullable
    private Vec3 lastSeen;
    @Nullable
    private Duel duel;
    private int strength;
    private int hiddenTicks;
    private int disarray;
    private int cryCooldown;
    private int withdrawTicks;
    private int age;

    Squad(UUID id) {
        this.id = id;
    }

    void add(Sontaran soldier) {
        if (!members.contains(soldier)) {
            members.add(soldier);
            sort();
            strength = Math.max(strength, members.size());
        }
    }

    private void sort() {
        members.sort(Comparator.comparingInt((Sontaran s) -> -s.authority()).thenComparing(Sontaran::getUUID));
    }

    // ---------------------------------------------------------------- what soldiers ask

    public UUID id() {
        return id;
    }

    public Order order() {
        return order;
    }

    @Nullable
    public LivingEntity foe() {
        return foe;
    }

    @Nullable
    public Sontaran leader() {
        return members.isEmpty() ? null : members.getFirst();
    }

    public List<Sontaran> members() {
        return List.copyOf(members);
    }

    @Nullable
    public Duel duel() {
        return duel;
    }

    /** Where the enemy was last seen. */
    @Nullable
    public Vec3 lastSeen() {
        return lastSeen;
    }

    public boolean holdsGrudge(LivingEntity who) {
        return grudges.contains(who.getUUID());
    }

    /** A soldier's place under the order now. */
    @Nullable
    public Vec3 slot(Sontaran soldier) {
        Sontaran leader = leader();
        int index = members.indexOf(soldier);
        if (leader == null || index < 0) {
            return null;
        }
        var data = SontaranData.settings();
        Vec3 about = switch (order) {
            case WITNESS -> duel != null ? duel.middle() : leader.position();
            case PATROL, WITHDRAW -> leader.position().subtract(leader.getLookAngle());
            default -> foe != null && hiddenTicks == 0 ? foe.position() : lastSeen;
        };
        return about == null ? null
                : Formation.slot(order, index, members.size(), about, leader.position(), data.squad(), data.duel().ring());
    }

    // ---------------------------------------------------------------- what soldiers report

    /** A soldier found an enemy, or was struck by one. */
    public void report(Sontaran by, LivingEntity enemy, boolean struck) {
        if (struck && enemy instanceof Player) {
            grudges.add(enemy.getUUID());
        }
        if (order == Order.WITHDRAW || duel != null) {
            return;
        }
        if (foe == null || !foe.isAlive() || struck && by.distanceToSqr(enemy) < by.distanceToSqr(foe)) {
            boolean fresh = foe == null;
            foe = enemy;
            lastSeen = enemy.position();
            hiddenTicks = 0;
            if (fresh && leader() != null) {
                think();
                warCry();
            }
        }
    }

    /** A soldier is gone: the leader's death throws the squad into disarray. */
    void fallen(Sontaran soldier) {
        boolean led = leader() == soldier;
        members.remove(soldier);
        if (duel != null) {
            duel.fallen(soldier);
        }
        if (led && !members.isEmpty()) {
            disarray = SontaranData.settings().squad().disarrayTicks();
            Barks.say(members.getFirst(), "leader_down", soldier.getDisplayName());
        }
    }

    // ---------------------------------------------------------------- duels

    /** The leader takes up a challenge; false when it can't now. */
    public boolean accept(Player challenger, Sontaran champion) {
        if (duel != null || order == Order.WITHDRAW || disarray > 0) {
            return false;
        }
        duel = new Duel(this, challenger, champion);
        order = Order.WITNESS;
        foe = null;
        members.forEach(s -> s.setTarget(s == champion ? challenger : null));
        return true;
    }

    /** The duel is over with honour: the squad salutes and is beamed away. */
    void withdraw() {
        duel = null;
        foe = null;
        order = Order.WITHDRAW;
        withdrawTicks = SontaranData.settings().duel().withdrawTicks();
        for (Sontaran s : members) {
            s.setTarget(null);
            s.gesture(Gesture.SALUTE, withdrawTicks);
        }
    }

    /** The duel was won by the champion: the squad goes back to its post. */
    void stoodDown() {
        duel = null;
        order = Order.PATROL;
        members.forEach(s -> s.gesture(Gesture.CHANT, 60));
    }

    /** The duel was fouled: everyone turns on whoever did it. */
    void enraged(LivingEntity at) {
        duel = null;
        order = Order.PATROL;
        int ticks = SontaranData.settings().duel().rageTicks();
        for (Sontaran s : members) {
            s.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ticks, 0));
            s.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 0));
        }
        if (leader() != null) {
            report(leader(), at, true);
        }
    }

    // ---------------------------------------------------------------- thinking

    /** @return false once nobody is left */
    boolean tick(ServerLevel level) {
        if (members.removeIf(s -> s.isRemoved() || !s.isAlive() || s.level() != level || !s.squadId().equals(id))) {
            sort();
        }
        if (members.isEmpty()) {
            return false;
        }
        disarray = Math.max(0, disarray - 1);
        cryCooldown = Math.max(0, cryCooldown - 1);
        if (order == Order.WITHDRAW) {
            if (--withdrawTicks <= 0) {
                members.forEach(Sontaran::beamAway);
            }
            return true;
        }
        if (duel != null) {
            duel.tick();
            return true;
        }
        if (++age % SontaranData.settings().squad().thinkTicks() == 0) {
            think();
        }
        return true;
    }

    private void think() {
        var rules = SontaranData.settings().squad();
        Sontaran leader = members.getFirst();
        if (foe != null && (!foe.isAlive() || foe.isRemoved() || foe.level() != leader.level()
                || !leader.canAttack(foe) || leader.distanceToSqr(foe) > rules.range() * rules.range())) {
            boolean killed = !foe.isAlive();
            foe = null;
            lastSeen = null;
            if (killed) {
                Barks.say(leader, "victory");
                members.forEach(s -> s.gesture(Gesture.CHANT, 50));
            }
        }
        if (foe != null) {
            LivingEntity enemy = foe;
            if (members.stream().anyMatch(s -> !s.isStunned() && s.getSensing().hasLineOfSight(enemy))) {
                hiddenTicks = 0;
                lastSeen = enemy.position();
            } else {
                hiddenTicks += rules.thinkTicks();
            }
        } else {
            hiddenTicks = 0;
        }
        int standing = (int) members.stream().filter(s -> !s.isStunned()).count();
        Order next = Tactics.choose(new Tactics.Situation(standing, strength, foe != null,
                foe == null ? 0 : leader.distanceTo(foe), hiddenTicks, disarray), rules);
        if (next != order) {
            if (next.fights() && next != Order.DISARRAY && members.size() > 1 && order != Order.PATROL) {
                Barks.say(leader, "order." + next.name().toLowerCase(java.util.Locale.ROOT));
            }
            if (next == Order.LAST_STAND) {
                cryCooldown = 0;
                warCry();
            }
            order = next;
        }
        for (Sontaran s : members) {
            if (foe != null && s.getTarget() == null && s.canAttack(foe)
                    && s.distanceToSqr(foe) < rules.range() * rules.range()) {
                s.setTarget(foe);
            }
        }
        if (foe == null && members.size() < strength && age % 600 < rules.thinkTicks()) {
            strength = members.size(); // the dead are counted out once the fight is over
        }
    }

    /** "Sontar-ha!": everyone in earshot of a leading officer is quicker and harder for a while. */
    private void warCry() {
        var rules = SontaranData.settings().squad();
        Sontaran leader = members.getFirst();
        if (cryCooldown > 0 || leader.isStunned() || members.size() < 2) {
            return;
        }
        cryCooldown = rules.cryCooldown();
        leader.playSound(Sontarans.WAR_CRY.get(), 2.5f, 1f);
        Barks.say(leader, "war_cry");
        for (Sontaran s : members) {
            if (s.distanceTo(leader) <= rules.cryRange()) {
                s.gesture(Gesture.CHANT, 25);
                s.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, rules.cryTicks(), 0));
                s.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, rules.cryTicks(), 0));
            }
        }
    }
}
