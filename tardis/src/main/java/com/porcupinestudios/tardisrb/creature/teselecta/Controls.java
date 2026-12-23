package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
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
 * The machine worked from its bridge: legs, neck and hands, each by its own panel ({@link PanelBlock}) or, once somebody
 * holds the post, by orders from the captain's chair ({@link Conn}). A step, a turn or a look is one order; nothing
 * keeps going for long by itself, which is what makes a ship without a crew hard work. Server side only.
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
        if (m.offline() || m.isVehicle() || !m.spend(t.orderPower(), by)) {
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
                    hit(by);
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
        this.forward = forward;
        this.side = side;
        this.run = run;
        stride = TeselectaTuning.get().controls().strideTicks();
    }

    private void look(float yaw, float down) {
        neckTo = Mth.clamp(yaw, -MAX_NECK, MAX_NECK);
        pitchTo = Mth.clamp(down, -MAX_PITCH, MAX_PITCH);
    }

    /** The helmsman's orders, held down in the chair; {@code turning} is -1 to 1. */
    void drive(float ahead, float turning, boolean jumping, boolean running) {
        TeselectaTuning.Working t = TeselectaTuning.get().controls();
        if (ahead != 0) {
            walk(ahead < 0 ? -0.6F : 1, 0, running);
            stride = 2;
        }
        turn = turning == 0 ? turn : (float) (turning * t.turnRate());
        jump |= jumping;
    }

    /** The lookout's: turning the head by {@code by} degrees, tilted to {@code down}. */
    void gaze(float by, float down, boolean feetFollow) {
        look(neckTo + by, down);
        if (feetFollow && Math.abs(neckTo) > 40) {
            float over = neckTo - Math.copySign(40, neckTo);
            turn = over;
            neckTo -= over;
            neck -= over;
            body += over;
            turn = 0;
        }
    }

    // ---- every tick

    void tick() {
        if (operator == null) {
            return;
        }
        if (m.offline() || m.isVehicle() || m.level().getGameTime() > until) {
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

    private Vec3 reach() {
        return m.getEyePosition().add(m.getViewVector(1).scale(TeselectaTuning.get().controls().reach()));
    }

    /** What the hands would touch: the nearest creature or block the eyes are on, within reach. */
    private HitResult touch() {
        Vec3 from = m.getEyePosition();
        Vec3 to = reach();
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

    /** Strikes the creature in reach, or starts on the block. */
    void hit(ServerPlayer by) {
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
        } else {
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
