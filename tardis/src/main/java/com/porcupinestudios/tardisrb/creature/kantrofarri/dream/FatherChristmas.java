package com.porcupinestudios.tardisrb.creature.kantrofarri.dream;

import com.porcupinestudios.tardisrb.creature.kantrofarri.Kantrofarri;
import com.porcupinestudios.tardisrb.creature.kantrofarri.Sleeper;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The dreamer's own mind, fighting back in the shape it could think of. He turns up in a dream when it is going badly
 * or when they have begun to doubt it, keeps sleepers in their beds while he is about, and when asked says what to
 * look at next. Seeing him at all is a tell.
 */
public class FatherChristmas extends PathfinderMob {
    private static final int STAYS = 1800;
    private static final int ORDERS_EVERY = 100;

    private UUID dreamer;
    private int asked;

    public FatherChristmas(EntityType<? extends FatherChristmas> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.25);
    }

    static void arrive(ServerLevel level, Vec3 at, ServerPlayer dreamer) {
        FatherChristmas f = Kantrofarri.FATHER_CHRISTMAS.get().create(level);
        if (f != null) {
            f.dreamer = dreamer.getUUID();
            f.moveTo(at.x, at.y, at.z, 0, 0);
            f.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, dreamer.getEyePosition());
            level.addFreshEntity(f);
            f.sparkle();
            f.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5F, 1.2F);
            f.say(dreamer, "arrives");
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 16, 1));
        goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerPlayer p = dreamer == null ? null : getServer().getPlayerList().getPlayer(dreamer);
        if (tickCount > STAYS || dreamer != null && (p == null || p.level() != level())) {
            sparkle();
            discard();
            return;
        }
        if (p != null && tickCount % 20 == 0 && distanceToSqr(p) > 6 * 6) {
            getNavigation().moveTo(p, 1);
        }
        if (tickCount % ORDERS_EVERY == 0) {
            List<Sleeper> up = Dreams.sleepersNear(this, 16).stream().filter(Sleeper::up).toList();
            if (!up.isEmpty()) {
                up.forEach(s -> s.backToBed(300));
                if (p != null) {
                    say(p, "bed");
                }
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer p) {
            Dreams dreams = Dreams.get(p.server);
            if (asked++ == 0) {
                ItemStack gift = new ItemStack(Kantrofarri.TANGERINE.get());
                if (!p.addItem(gift)) {
                    p.drop(gift, false);
                }
            }
            // what they haven't noticed yet, or how to wake
            say(p, dreams.dreamer(p.getUUID()).filter(d -> !d.lucid()).flatMap(d -> dreams.dreamOf(p.getUUID())
                    .flatMap(x -> Tells.of(x).map(t -> t.type().getSerializedName())
                            .filter(n -> !d.noticed.contains(n) && !n.equals("father_christmas")).findFirst()))
                    .map(n -> "hint." + n).orElse("wake"));
            dreams.notice(p, Tells.Type.FATHER_CHRISTMAS);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void say(ServerPlayer p, String line) {
        p.displayClientMessage(Component.translatable("tardis_rb.dream.says", getName(),
                Component.translatable("tardis_rb.father_christmas." + line, Component.keybind("key.sneak"),
                        Component.keybind("key.use"))), false);
    }

    private void sparkle() {
        ((ServerLevel) level()).sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(0.5), getZ(), 60, 0.4, 0.8, 0.4,
                0.05);
    }

    /** He is not somebody who can be hurt. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurt(source, amount);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
