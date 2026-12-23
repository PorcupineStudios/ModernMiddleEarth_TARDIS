package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/**
 * The machine worked from its bridge, one {@link Part} at a time: by whoever has hold of its levers ({@link Stations}) or
 * by the keys of its panel ({@link PanelBlock}). Nothing keeps going by itself except the legs, whose lever can be put in
 * a notch, which is what makes a ship without a crew hard work. Server side only.
 */
final class Controls {
    /** Everything a panel's button can do. Which panel has which is data ({@code controls.panels} in tuning.json). */
    enum Act {
        STEP, RUN, BACK, SIDE_LEFT, SIDE_RIGHT, TURN_LEFT, TURN_RIGHT, JUMP,
        LOOK_LEFT, LOOK_RIGHT, LOOK_UP, LOOK_DOWN, LEVEL, SQUARE,
        USE, BREAK, HOLD, GATHER,
        SCAN, SHAPE, SPEAK, BEAM, SHRINK, AUTOPILOT;

        @Nullable
        static Act of(String name) {
            for (Act a : values()) {
                if (a.name().equalsIgnoreCase(name)) {
                    return a;
                }
            }
            return null;
        }

        String key() {
            return "teselecta.act." + name().toLowerCase(Locale.ROOT);
        }
    }

    private static final float MAX_NECK = 80;
    private static final float MAX_PITCH = 80;
    /** How far off the eyes still name what they are on. */
    private static final double SIGHT = 32;

    private final Teselecta m;
    @Nullable
    private UUID operator;
    /** Worked from the bridge until this game tick; then it is the autopilot's again. */
    private long until;
    private int stride;
    private float forward;
    private float side;
    private boolean run;
    private boolean jump;
    private float turn;
    private float body;
    private float neck;
    private float neckTo;
    private float pitch;
    private float pitchTo;
    /** The legs' lever is in its notch: she walks on until it is pulled, or she can't. */
    private boolean latched;
    private int stuck;
    /** How long the neck has been cranked: it starts slowly. */
    private int cranked;
    private int beam;
    @Nullable
    private BlockPos breaking;
    private float broken;

    Controls(Teselecta machine) {
        m = machine;
    }

    boolean engaged() {
        return operator != null;
    }

    /** Whoever gives the orders from the bridge, while they are aboard. */
    @Nullable
    ServerPlayer operator() {
        return operator == null || m.getServer() == null ? null : m.getServer().getPlayerList().getPlayer(operator);
    }

    /** Keeps the bridge's hold on it: somebody is still aboard. */
    void hold() {
        until = m.level().getGameTime() + 60;
    }

    void release() {
        operator = null;
        latched = false;
        stride = 0;
        beam = 0;
        stopBreaking();
    }

    void engage(ServerPlayer by) {
        if (operator == null) {
            m.getNavigation().stop();
            body = m.yBodyRot;
            neck = neckTo = Mth.clamp(Mth.wrapDegrees(m.getYHeadRot() - body), -MAX_NECK, MAX_NECK);
            pitch = pitchTo = m.getXRot();
            turn = 0;
        }
        operator = by.getUUID();
        hold();
    }

    // ---- orders

    /** One press of a panel's button. {@code held}: what the player pressing it has in their hand. */
    void press(ServerPlayer by, Act act, ItemStack held) {
        TeselectaTuning.Working t = TeselectaTuning.get().controls();
        if (m.offline() || !m.spend(t.orderPower(), by)) {
            return;
        }
        engage(by);
        switch (act) {
            case STEP -> walk(1, 0, false);
            case RUN -> walk(1, 0, true);
            case BACK -> walk(-0.6F, 0, false);
            case SIDE_LEFT -> walk(0, 0.8F, false);
            case SIDE_RIGHT -> walk(0, -0.8F, false);
            case TURN_LEFT -> turn -= (float) t.turnStep();
            case TURN_RIGHT -> turn += (float) t.turnStep();
            case JUMP -> jump = true;
            case LOOK_LEFT -> look(neckTo - (float) t.lookStep(), pitchTo);
            case LOOK_RIGHT -> look(neckTo + (float) t.lookStep(), pitchTo);
            case LOOK_UP -> look(neckTo, pitchTo - (float) t.lookStep());
            case LOOK_DOWN -> look(neckTo, pitchTo + (float) t.lookStep());
            case LEVEL -> look(0, 0);
            case SQUARE -> { // the feet come round to where the eyes are
                turn += neckTo;
                neckTo = 0;
            }
            case USE -> use(by);
            case BREAK -> {
                if (breaking != null) {
                    stopBreaking();
                } else {
                    hit(by, true);
                }
            }
            case HOLD -> swapHeld(by, held);
            case GATHER -> gather(by);
            case SCAN -> TeselectaNet.fly(by, m, TeselectaNet.Order.SCAN);
            case SHAPE -> TeselectaNet.fly(by, m, TeselectaNet.Order.TOGGLE);
            case SPEAK -> TeselectaNet.fly(by, m, TeselectaNet.Order.SPEAK);
            case SHRINK -> TeselectaNet.fly(by, m, TeselectaNet.Order.MINIATURISE);
            case BEAM -> beam = t.beamTicks();
            case AUTOPILOT -> {
                release();
                m.setAutopilot(m.autopilot().next());
                Teselecta.tell(by, "teselecta.autopilot." + m.autopilot().name().toLowerCase(Locale.ROOT));
            }
        }
    }

    private void walk(float forward, float side, boolean run) {
        latched = false;
        this.forward = forward;
        this.side = side;
        this.run = run;
        stride = TeselectaTuning.get().controls().strideTicks();
    }

    private void look(float yaw, float down) {
        neckTo = Mth.clamp(yaw, -MAX_NECK, MAX_NECK);
        pitchTo = Mth.clamp(down, -MAX_PITCH, MAX_PITCH);
    }

    /** The legs' levers, held: {@code ahead} and {@code turning} are -1, 0 or 1. */
    void drive(int ahead, int turning, boolean jumping, boolean running) {
        TeselectaTuning.Working t = TeselectaTuning.get().controls();
        if (ahead != 0) {
            boolean locked = latched && ahead < 0 == backing(); // only pulling the other way takes it out of its notch
            walk(ahead < 0 ? -0.6F : 1, 0, running);
            latched = locked;
            stride = 2;
        }
        turn = turning == 0 ? turn : (float) (turning * t.turnRate());
        jump |= jumping;
    }

    /** Puts the legs' lever in its notch, so that she walks on with nobody at it, or takes it out. */
    void latch() {
        boolean on = !latched;
        if (on && !(stride > 0 && side == 0)) {
            walk(1, 0, false);
        }
        latched = on;
        stuck = 0;
        stride = on ? 2 : 0;
        m.playSound(SoundEvents.LEVER_CLICK, 0.4F, on ? 0.8F : 0.6F);
    }

    /** The neck's cranks: right and up are 1. The longer they are turned the faster it goes. */
    void crank(int right, int up) {
        if (right == 0 && up == 0) {
            cranked = 0;
            return;
        }
        float by = Math.min((float) TeselectaTuning.get().controls().turnRate(), 0.6F + 0.2F * cranked++);
        look(neckTo + right * by, pitchTo - up * by * 0.7F);
    }

    void level() {
        look(0, 0);
    }

    boolean backing() {
        return forward < 0;
    }

    /** How she stands, for the dials at every station. */
    TeselectaNet.Dials dials() {
        HitResult seen = sight(SIGHT);
        double far = seen.getType() == HitResult.Type.MISS ? 0 : seen.getLocation().distanceTo(m.getEyePosition());
        Component what = Component.empty();
        int entity = 0;
        BlockPos at = BlockPos.ZERO;
        if (seen instanceof EntityHitResult e) {
            what = e.getEntity() instanceof LivingEntity l ? Disguises.shownName(l) : e.getEntity().getName();
            entity = e.getEntity().getId();
        } else if (far > 0 && seen instanceof BlockHitResult b) {
            at = b.getBlockPos();
            what = m.level().getBlockState(at).getBlock().getName();
        }
        int flags = TeselectaNet.flags(walking(), run, latched, far > 0 && far <= TeselectaTuning.get().controls().reach(),
                breaking != null);
        return new TeselectaNet.Dials(new float[] {Mth.wrapDegrees(m.yBodyRot), Mth.wrapDegrees(m.getYHeadRot() - m.yBodyRot),
            m.getXRot(), m.getHealth() / m.getMaxHealth(),
            (float) m.power() / Math.max(1, TeselectaTuning.get().power().max()), (float) far, broken}, flags,
                Disguises.isDisguised(m) ? Disguises.shownName(m) : Component.empty(), what,
                m.level().dimension().location(), at, entity);
    }

    // ---- every tick

    void tick() {
        if (operator == null) {
            return;
        }
        if (m.offline() || m.level().getGameTime() > until) {
            release();
            return;
        }
        TeselectaTuning.Working t = TeselectaTuning.get().controls();
        float rate = (float) t.turnRate();
        float d = Mth.clamp(turn, -rate, rate);
        body = Mth.wrapDegrees(body + d);
        turn -= d;
        neck = Mth.approach(neck, neckTo, rate * 1.5F);
        pitch = Mth.approach(pitch, pitchTo, rate * 1.5F);
        if (latched) {
            stride = 2;
            stuck = m.horizontalCollision && m.getDeltaMovement().horizontalDistanceSqr() < 1.0E-3 ? stuck + 1 : 0;
            if (stuck > 12) {
                latch();
            }
        }
        if (stride > 0) {
            stride--;
        }
        if (jump) {
            jump = false;
            m.hop();
        }
        ServerPlayer by = operator();
        if (beam > 0 && by != null) {
            beam--;
            TeselectaNet.fly(by, m, TeselectaNet.Order.BEAM);
        }
        if (breaking != null) {
            if (by == null) {
                stopBreaking();
            } else {
                keepBreaking(by);
            }
        }
    }

    /** Holds the machine's body and head where the orders put them. */
    void face() {
        if (operator != null) {
            m.setYRot(body);
            m.yBodyRot = body;
            m.setYHeadRot(Mth.wrapDegrees(body + neck));
            m.setXRot(pitch);
        }
    }

    boolean walking() {
        return operator != null && stride > 0;
    }

    boolean running() {
        return run;
    }

    Vec3 input() {
        return new Vec3(side, 0, forward);
    }

    // ---- hands

    /** What the hands would touch: the nearest creature or block the eyes are on, within reach. */
    private HitResult touch() {
        return sight(TeselectaTuning.get().controls().reach());
    }

    /** The nearest creature or block straight ahead of the eyes. */
    private HitResult sight(double range) {
        Vec3 from = m.getEyePosition();
        Vec3 to = from.add(m.getViewVector(1).scale(range));
        BlockHitResult block = m.level().clip(new ClipContext(from, to, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, m));
        Vec3 end = block.getType() == HitResult.Type.MISS ? to : block.getLocation();
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(m.level(), m, from, end,
                m.getBoundingBox().expandTowards(end.subtract(from)).inflate(1),
                e -> e.isPickable() && !e.isSpectator() && e != m, 0.1F);
        return entity != null ? entity : block;
    }

    /** Somebody the world takes for {@code by}, standing in the machine's shoes with what it holds. */
    private FakePlayer hands(ServerPlayer by) {
        FakePlayer p = FakePlayerFactory.get((ServerLevel) m.level(), by.getGameProfile());
        p.gameMode.changeGameModeForPlayer(by.isCreative() ? GameType.CREATIVE : GameType.SURVIVAL);
        p.setPos(m.getX(), m.getEyeY() - p.getEyeHeight(), m.getZ());
        p.setYRot(m.getYHeadRot());
        p.setYHeadRot(m.getYHeadRot());
        p.setXRot(m.getXRot());
        p.setOnGround(true);
        p.getInventory().clearContent();
        p.getInventory().selected = 0;
        p.setItemInHand(InteractionHand.MAIN_HAND, m.getMainHandItem());
        return p;
    }

    /** Whatever the hands ended up with: what they hold stays held, the rest goes to the bay. */
    private void done(FakePlayer p) {
        m.setItemInHand(InteractionHand.MAIN_HAND, p.getMainHandItem());
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty() && s != p.getMainHandItem()) {
                Fleet.get(m.getServer()).stow(m.vessel(), s.copy());
            }
        }
        p.getInventory().clearContent();
    }

    private static boolean mayTouch(ServerPlayer by) {
        if (by.mayBuild()) {
            return true;
        }
        Teselecta.tell(by, "teselecta.no_target");
        return false;
    }

    /** What a right click would do, by the machine's hand. */
    void use(ServerPlayer by) {
        if (!mayTouch(by)) {
            return;
        }
        FakePlayer p = hands(by);
        ItemStack held = p.getMainHandItem();
        HitResult hit = touch();
        boolean worked = false;
        if (hit instanceof EntityHitResult e) {
            worked = p.interactOn(e.getEntity(), InteractionHand.MAIN_HAND).consumesAction();
        } else if (hit instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) {
            worked = p.gameMode.useItemOn(p, m.level(), held, InteractionHand.MAIN_HAND, b).consumesAction();
        }
        if (!worked && !p.getMainHandItem().isEmpty()) {
            worked = p.gameMode.useItem(p, m.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND).consumesAction();
        }
        done(p);
        if (worked) {
            m.swing(InteractionHand.MAIN_HAND, true);
        } else {
            Teselecta.tell(by, "teselecta.nothing_there");
        }
    }

    /** Strikes the creature in reach, or starts on the block; {@code fresh}: a new blow, not the same one held. */
    void hit(ServerPlayer by, boolean fresh) {
        if (!fresh && breaking == null && m.swinging) {
            return;
        }
        if (!mayTouch(by)) {
            return;
        }
        HitResult hit = touch();
        if (hit instanceof EntityHitResult e) {
            stopBreaking();
            if (m.swinging) {
                return;
            }
            m.swing(InteractionHand.MAIN_HAND, true);
            if (!(e.getEntity() instanceof LivingEntity l) || m.mayHarm(l)) {
                m.doHurtTarget(e.getEntity());
            }
        } else if (hit instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) {
            if (!b.getBlockPos().equals(breaking)) {
                stopBreaking();
                breaking = b.getBlockPos();
            }
        } else if (fresh) {
            Teselecta.tell(by, "teselecta.nothing_there");
        }
    }

    void stopBreaking() {
        if (breaking != null) {
            m.level().destroyBlockProgress(m.getId(), breaking, -1);
        }
        breaking = null;
        broken = 0;
    }

    private void keepBreaking(ServerPlayer by) {
        BlockState state = m.level().getBlockState(breaking);
        if (state.isAir() || !(touch() instanceof BlockHitResult b) || !b.getBlockPos().equals(breaking)) {
            stopBreaking(); // it moved, or looked away
            return;
        }
        FakePlayer p = hands(by);
        broken += by.isCreative() ? 1 : state.getDestroyProgress(p, m.level(), breaking);
        if (m.tickCount % 5 == 0) {
            m.swing(InteractionHand.MAIN_HAND, true);
            var sound = state.getSoundType(m.level(), breaking, m);
            m.level().playSound(null, breaking, sound.getHitSound(), net.minecraft.sounds.SoundSource.NEUTRAL,
                    (sound.getVolume() + 1) / 8, sound.getPitch() * 0.5F);
        }
        if (broken < 1) {
            m.level().destroyBlockProgress(m.getId(), breaking, (int) (broken * 10));
            p.getInventory().clearContent();
            return;
        }
        BlockPos at = breaking;
        stopBreaking();
        p.gameMode.destroyBlock(at);
        done(p);
        m.level().levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DESTROY_BLOCK, at,
                net.minecraft.world.level.block.Block.getId(state));
        collect(new AABB(at).inflate(0.5), 1);
    }

    /** Puts what the player holds in the machine's hand; empty-handed, takes back what it has. */
    private void swapHeld(ServerPlayer by, ItemStack held) {
        ItemStack had = m.getMainHandItem();
        m.setItemInHand(InteractionHand.MAIN_HAND, held.copy());
        m.setGuaranteedDrop(net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        by.setItemInHand(InteractionHand.MAIN_HAND, had);
        ItemStack now = m.getMainHandItem();
        Teselecta.tell(by, now.isEmpty() ? "teselecta.hand_empty" : "teselecta.hand_holds", now.getHoverName());
    }

    private void gather(ServerPlayer by) {
        int n = collect(m.getBoundingBox().inflate(TeselectaTuning.get().controls().gather()), Integer.MAX_VALUE);
        Teselecta.tell(by, n > 0 ? "teselecta.gathered" : "teselecta.nothing_there", n);
    }

    /** Miniaturises what lies in {@code box}, no older than {@code age} ticks, to the receiving bay. */
    private int collect(AABB box, int age) {
        int n = 0;
        for (ItemEntity i : m.level().getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive() && e.tickCount <= age)) {
            if (Fleet.get(m.getServer()).stow(m.vessel(), i.getItem().copy())) {
                n += i.getItem().getCount();
                i.discard();
            }
        }
        return n;
    }
}
