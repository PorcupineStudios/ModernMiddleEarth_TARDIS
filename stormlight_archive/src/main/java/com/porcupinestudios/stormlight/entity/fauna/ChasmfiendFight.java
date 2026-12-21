package com.porcupinestudios.stormlight.entity.fauna;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import org.joml.Vector3f;

/**
 * A chasmfiend's limbs and its grip: the fight that takes a team (docs/plans/roshar-fauna.md).
 * <p>
 * Every leg, both great claws and both lesser arms have their own health ({@code leg_health}, {@code claw_health},
 * {@code arm_health}: shares of its max health). Cut through, the limb comes off: a leg stops walking (the rest carry
 * it, slower, listing toward the side that lost more; past {@code climb_max_lost_legs} it can't climb), a claw can't
 * slam or grab. Enough legs lost on one side topples it, its mouth open to the killing blow. Limbs grow back when it
 * pupates.
 * <p>
 * Its great claws seize: one closes on whoever is in reach and holds them up, squeezing, for {@code hold_ticks}, then
 * carries them to its jaws. The one held can't get loose alone: their own blows on the claw count for
 * {@code held_self_factor}, so it takes the others to hack at that claw ({@code grip_break} of its health frees them)
 * or cut it off, or to topple it. No single blow of its kills a player outright ({@code max_hit_share} of their health
 * at most): it is the grip and the jaws that do.
 */
final class ChasmfiendFight {
    /** A limb: the part that is hit, the bone that comes off with it, and which kind (for its health). */
    record Limb(String part, String bone, String kind, int side) {}

    static final Map<String, Limb> LIMBS = new HashMap<>();

    static {
        for (String s : new String[] {"left", "right"}) {
            int side = s.equals("left") ? 1 : -1;
            for (int i = 1; i <= 7; i++) {
                Limb leg = new Limb("legs_" + i + "_" + s, "shin" + i + "_" + s, "leg", side);
                LIMBS.put(leg.part(), leg);
                LIMBS.put("thigh_" + i + "_" + s, leg); // blows on the thigh's boxes count to the same leg
            }
            Limb claw = new Limb("claw_" + s, "forearm_upper_" + s, "claw", side);
            LIMBS.put(claw.part(), claw);
            LIMBS.put("upper_claw_" + s, claw);
            Limb arm = new Limb("arm_" + s, "forearm_lower_" + s, "arm", side);
            LIMBS.put(arm.part(), arm);
            LIMBS.put("upper_arm_" + s, arm);
        }
    }

    /**
     * Its carapace: the hit part over each body segment, and the plate bone (fauna.py {@code carapace}) that covers it
     * and comes off when cracked through or burned away, baring the flesh beneath.
     */
    static final Map<String, String> PLATES = Map.of("head", "plate_head", "shoulders", "plate_forebody",
            "shell", "plate_thorax", "back", "plate_midbody", "hind", "plate_hindbody", "abdomen_front",
            "plate_abdomen1", "abdomen", "plate_abdomen2", "abdomen_back", "plate_abdomen3", "tail", "plate_abdomen4");

    private final Chasmfiend fiend;
    /** Harm done so far to each limb (by part) and each plate (by plate bone). */
    private final Map<String, Float> damage = new HashMap<>();
    /** Who its claw holds, which claw, how long, and the harm done to that claw since. */
    @Nullable
    private UUID heldId;
    private String heldSide = "";
    private int holdTicks;
    private float gripDamage;
    /** Set while it lets go itself (so the dismount isn't stopped), or for the one it is about to seize. */
    private boolean letting;
    @Nullable
    private Entity seizing;

    ChasmfiendFight(Chasmfiend fiend) {
        this.fiend = fiend;
    }

    private static double num(String key, double fallback) {
        return Chasmfiend.T.num(key, fallback);
    }

    // ---------------------------------------------------------------- limbs

    /** A limb's whole health now. */
    float limbHealth(Limb l) {
        double share = switch (l.kind()) {
            case "claw" -> num("claw_health", 0.1);
            case "arm" -> num("arm_health", 0.07);
            default -> num("leg_health", 0.06);
        };
        return (float) (fiend.getMaxHealth() * share);
    }

    /** Whether the limb hit by part name is gone. */
    boolean lost(String part) {
        Limb l = LIMBS.get(part);
        return l != null && fiend.rig().severed(l.bone());
    }

    /** Whether a great claw ("left", "right") is still on. */
    boolean hasClaw(String side) {
        return !lost("claw_" + side);
    }

    int lostLegs(int side) {
        int n = 0;
        for (Limb l : LIMBS.values()) {
            if (l.kind().equals("leg") && (side == 0 || l.side() == side) && fiend.rig().severed(l.bone())) {
                n++;
            }
        }
        return n;
    }

    /** Whether it still has legs enough to climb a wall or crawl along one. */
    boolean canClimb() {
        return lostLegs(0) <= num("climb_max_lost_legs", 3);
    }

    /** How far it lists (degrees, positive lifting its left side) toward the side that lost more legs. */
    float list() {
        float most = (float) num("limp_roll_max", 14);
        return Math.max(-most, Math.min(most, (lostLegs(-1) - lostLegs(1)) * (float) num("limp_roll", 5)));
    }

    /**
     * A hit that landed on a part (server): its limb takes it, and comes off when its health runs out; a blow on the
     * claw that holds someone loosens its grip. Returns whether a limb came off.
     */
    boolean hit(String part, DamageSource source, float amount) {
        Limb l = LIMBS.get(part);
        if (l == null || fiend.rig().severed(l.bone())) {
            return false;
        }
        if (heldId != null && l.part().equals("claw_" + heldSide)) {
            Entity by = source.getEntity();
            gripDamage += by != null && by.getUUID().equals(heldId) ? amount * (float) num("held_self_factor", 0.4) : amount;
            if (gripDamage >= limbHealth(l) * num("grip_break", 0.25)) {
                release(false);
            }
        }
        float now = damage.getOrDefault(l.part(), 0f) + amount;
        damage.put(l.part(), now);
        if (now < limbHealth(l)) {
            return false;
        }
        sever(l);
        return true;
    }

    private void sever(Limb l) {
        if (!fiend.rig().sever(l.bone())) {
            return;
        }
        damage.remove(l.part());
        if (l.kind().equals("claw") && heldSide.equals(l.side() == 1 ? "left" : "right")) {
            release(false);
        }
        RigBits.sound(fiend, Fauna.CHASMFIEND_HURT.get(), 4f, 0.6f);
        if (fiend.level() instanceof ServerLevel sl) { // a gout of ichor where it came off
            Vec3 at = fiend.rig().bonePoint(l.bone(), 0, 0, 0);
            sl.sendParticles(new DustParticleOptions(new Vector3f(0.42f, 0.24f, 0.55f), 3f), at.x, at.y, at.z, 40,
                    0.6, 0.6, 0.6, 0.08);
        }
    }

    // ---------------------------------------------------------------- the carapace

    /** Whether the part's plate has come off (the flesh there is bare: its weak spot). */
    boolean bared(@Nullable String part) {
        String plate = part == null ? null : PLATES.get(part);
        return plate != null && fiend.rig().severed(plate);
    }

    /** Plates still on. */
    int plates() {
        int n = 0;
        for (String plate : PLATES.values()) {
            if (!fiend.rig().severed(plate)) {
                n++;
            }
        }
        return n;
    }

    float plateHealth() {
        return (float) (fiend.getMaxHealth() * num("plate_health", 0.04));
    }

    /**
     * A blow that landed on a part (server): its plate, if it still has one, takes it (fire, Division and a pickaxe
     * more), and comes off when cracked through. Returns whether a plate came off.
     */
    boolean hitPlate(String part, DamageSource source, float amount) {
        String plate = PLATES.get(part);
        if (plate == null || fiend.rig().severed(plate)) {
            return false;
        }
        double k = 1;
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)
                || source.getDirectEntity() != null && source.getDirectEntity().isOnFire()) { // a flaming arrow too
            k *= num("plate_fire", 2.5);
        }
        if (source.is(Fauna.DIVIDES_CARAPACE)) {
            k *= num("plate_division", 40);
        }
        if (source.getEntity() instanceof LivingEntity by && by.getMainHandItem().is(Fauna.CARAPACE_BREAKERS)) {
            k *= num("plate_tool", 2.0);
        }
        return wear(plate, (float) (amount * k));
    }

    /** It burns: the fire chars every plate still on. Returns whether one came off. */
    boolean burn(float amount) {
        boolean off = false;
        for (String plate : PLATES.values()) {
            if (!fiend.rig().severed(plate)) {
                off |= wear(plate, (float) (amount * num("plate_burn", 0.5)));
            }
        }
        return off;
    }

    private boolean wear(String plate, float by) {
        float now = damage.getOrDefault(plate, 0f) + by;
        damage.put(plate, now);
        if (now < plateHealth()) {
            return false;
        }
        strip(plate);
        return true;
    }

    /** The plate comes off: cut from the rig (the flesh shows), a crack, chips, and the torn carapace falls. */
    void strip(String plate) {
        Vec3 at = fiend.rig().bonePoint(plate, 0, -8, 0);
        if (!fiend.rig().sever(plate)) {
            return;
        }
        damage.remove(plate);
        RigBits.sound(fiend, Fauna.CHASMFIEND_SLAM.get(), 3f, 1.5f);
        RigBits.sound(fiend, Fauna.CHASMFIEND_HURT.get(), 3f, 0.8f);
        if (fiend.level() instanceof ServerLevel sl) {
            sl.sendParticles(new DustParticleOptions(new Vector3f(0.33f, 0.26f, 0.38f), 2.5f), at.x, at.y, at.z, 30,
                    0.8, 0.5, 0.8, 0.05);
            int n = Math.max(1, Math.round((float) num("plate_drop", 2) * fiend.getScale()));
            var item = new net.minecraft.world.entity.item.ItemEntity(sl, at.x, at.y, at.z,
                    new net.minecraft.world.item.ItemStack(Fauna.CHASMFIEND_CARAPACE.get(), n));
            item.setDeltaMovement(fiend.getRandom().nextGaussian() * 0.1, 0.25, fiend.getRandom().nextGaussian() * 0.1);
            sl.addFreshEntity(item);
        }
    }

    /** Every limb grows back, and every plate (out of the chrysalis). */
    void mend() {
        fiend.rig().mendAll();
        damage.clear();
    }

    // ---------------------------------------------------------------- the grip

    @Nullable
    Entity held() {
        if (heldId == null) {
            return null;
        }
        for (Entity e : fiend.getPassengers()) {
            if (e.getUUID().equals(heldId)) {
                return e;
            }
        }
        return null;
    }

    boolean holding() {
        return heldId != null;
    }

    String heldSide() {
        return heldSide;
    }

    /** Whether {@code e} may ride it: only the one its claw is closing on. */
    boolean mayHold(Entity e) {
        return e == seizing;
    }

    /** Its claw closes on {@code e} (server). False if it can't (that claw lost, holding already, too big). */
    boolean seize(LivingEntity e, String side) {
        if (heldId != null || !hasClaw(side) || e.isPassenger() || e.getBbWidth() > fiend.getBbWidth() * 0.8f) {
            return false;
        }
        seizing = e;
        boolean rode = e.startRiding(fiend, true);
        seizing = null;
        if (!rode) {
            return false;
        }
        heldId = e.getUUID();
        heldSide = side;
        holdTicks = 0;
        gripDamage = 0;
        RigBits.sound(fiend, Fauna.CHASMFIEND_CLICK.get(), 3f, 0.6f);
        return true;
    }

    /** Lets go (server); {@code fling} throws them clear. */
    void release(boolean fling) {
        Entity e = held();
        heldId = null;
        heldSide = "";
        holdTicks = 0;
        gripDamage = 0;
        if (e == null) {
            return;
        }
        letting = true;
        e.stopRiding();
        letting = false;
        e.fallDistance = 0;
        Vec3 away = e.position().subtract(fiend.position()).multiply(1, 0, 1);
        if (away.lengthSqr() > 1e-4) {
            double k = fling ? 1.2 : 0.4;
            away = away.normalize().scale(k);
            e.push(away.x, fling ? 0.5 : 0.2, away.z);
            e.hurtMarked = true;
        }
    }

    /** Where the one held is put: in the claw's pincer (both sides, from the rig, so it moves with the claw). */
    Vec3 holdPoint(Entity e) {
        String side = heldSide.isEmpty() ? "left" : heldSide;
        float s = side.equals("left") ? 1 : -1;
        float[] tip = Chasmfiend.T.point("claw_upper_" + side + "_grip", 26 * s, 26, -104);
        Vec3 at = fiend.rig().bonePoint("claw_upper_" + side, tip[0], tip[1], tip[2]);
        return at.subtract(0, e.getBbHeight() * 0.5, 0);
    }

    /** Each tick while it holds someone (server): squeeze, then to the jaws; let go if it can't keep them. */
    void tick() {
        if (heldId == null) {
            return;
        }
        Entity e = held();
        if (!(e instanceof LivingEntity held) || !held.isAlive() || !hasClaw(heldSide) || fiend.toppled()
                || fiend.life() != Chasmfiend.Life.PROWL || !fiend.isAlive()) {
            release(false);
            return;
        }
        holdTicks++;
        int squeeze = Chasmfiend.T.ticks("squeeze_ticks", 20);
        if (holdTicks % squeeze == 0) {
            held.hurt(fiend.damageSources().mobAttack(fiend), capped(held,
                    (float) (fiend.attackDamage() * num("squeeze_share", 0.15))));
        }
        if (holdTicks == Chasmfiend.T.ticks("hold_ticks", 100)) {
            fiend.biteHeld(); // to the jaws: the bite lands at its cue, then it lets go
        }
        if (holdTicks > Chasmfiend.T.ticks("hold_ticks", 100) + 30) {
            release(true);
        }
    }

    /** The bite at the end of a hold lands on the one held. */
    void biteHeld() {
        if (held() instanceof LivingEntity held) {
            held.hurt(fiend.damageSources().mobAttack(fiend), capped(held,
                    (float) (fiend.attackDamage() * num("held_bite", 2.0))));
            release(true);
        }
    }

    /** No one blow kills a player outright: at most {@code max_hit_share} of their max health. */
    static float capped(LivingEntity e, float damage) {
        if (e instanceof Player p) {
            return Math.min(damage, p.getMaxHealth() * (float) num("max_hit_share", 0.6));
        }
        return damage;
    }

    /** The one held can't step off it (server): only its own letting go, or death, frees them. */
    static void onMount(EntityMountEvent e) {
        if (e.isDismounting() && !e.getLevel().isClientSide() && e.getEntityBeingMounted() instanceof Chasmfiend c
                && c.fight().heldId != null && e.getEntityMounting().getUUID().equals(c.fight().heldId)
                && !c.fight().letting && e.getEntityMounting().isAlive() && c.isAlive()) {
            e.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------- saving

    void save(CompoundTag tag) {
        CompoundTag d = new CompoundTag();
        damage.forEach(d::putFloat);
        tag.put("LimbDamage", d);
        ListTag cut = new ListTag();
        for (String b : fiend.rig().severedBones()) {
            cut.add(StringTag.valueOf(b));
        }
        tag.put("Severed", cut);
    }

    void load(CompoundTag tag) {
        damage.clear();
        CompoundTag d = tag.getCompound("LimbDamage");
        for (String k : d.getAllKeys()) {
            damage.put(k, d.getFloat(k));
        }
        ListTag cut = tag.getList("Severed", Tag.TAG_STRING);
        for (int i = 0; i < cut.size(); i++) {
            fiend.rig().sever(cut.getString(i));
        }
    }
}
