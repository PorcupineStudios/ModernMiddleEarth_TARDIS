package com.porcupinestudios.stormlight.radiant;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.weather.Highstorms;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Stormlight in a Radiant: breathed in from infused spheres carried (slower the more the bond is strained), leaking
 * away; while any is held it heals, quickens, and keeps hunger off. Numbers: {@code radiant/settings.json},
 * {@code stormlight}.
 */
public final class Stormlight {
    private static final ResourceLocation SPEED = StormlightArchive.id("stormlight");
    private static final Set<UUID> BREATHING = new HashSet<>();

    private Stormlight() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(Stormlight::tick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> BREATHING.remove(e.getEntity().getUUID()));
    }

    /** Starts breathing Stormlight in from the spheres carried, or stops. */
    static void toggleBreathing(ServerPlayer player) {
        if (Radiant.capacity(player) <= 0 || BREATHING.remove(player.getUUID())) {
            return;
        }
        BREATHING.add(player.getUUID());
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 0.6f);
    }

    /** Lets all held Stormlight go. Letting go of plenty while losing a fight is a deed. */
    static void release(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        BREATHING.remove(player.getUUID());
        if (d.stormlight <= 0) {
            return;
        }
        boolean plenty = d.stormlight >= Radiant.capacity(player) / 2;
        d.stormlight = 0;
        player.serverLevel().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY(0.5), player.getZ(), 30, 0.3,
                0.6, 0.3, 0.05);
        Bond.refresh(player);
        if (plenty && Deeds.losing(player)) {
            Deeds.done(player, "let_go", UUID.randomUUID());
        }
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) {
            return;
        }
        var s = RadiantDefs.settings().light();
        if (BREATHING.contains(player.getUUID()) && player.tickCount % 4 == 0) {
            float in = inhale(player, s.intake() / 5 / (1 + Radiant.data(player).strain));
            if (in <= 0) {
                BREATHING.remove(player.getUUID());
            }
        }
        if (player.tickCount % 20 == 0) {
            second(player);
        }
    }

    /** Draws up to {@code amount} from the infused spheres a player carries; how much came. */
    static float inhale(ServerPlayer player, double amount) {
        double want = Math.min(amount, Radiant.capacity(player) - Radiant.stormlight(player));
        if (want <= 0.01) {
            return 0;
        }
        return Radiant.add(player, draw(player, want));
    }

    /** Takes Stormlight out of carried spheres, one sphere at a time, the rest of its stack untouched. */
    private static double draw(ServerPlayer player, double want) {
        long now = player.level().getGameTime();
        float full = RadiantDefs.settings().light().sphere();
        long fullTicks = Math.round(Highstorms.settings().sphereHoldDays() * 24000);
        Inventory inv = player.getInventory();
        double got = 0;
        for (int i = 0; i < inv.getContainerSize() && got < want - 0.01; i++) {
            ItemStack stack = inv.getItem(i);
            while (stack.is(Highstorms.SPHERE.get()) && !stack.isEmpty() && got < want - 0.01) {
                double holds = Highstorms.charge(stack, now) * full;
                if (holds <= 0) {
                    break;
                }
                ItemStack one = stack.getCount() == 1 ? stack : stack.split(1);
                double take = Math.min(holds, want - got);
                got += take;
                if (holds - take < 0.05) {
                    one.remove(Highstorms.STORMLIGHT.get());
                } else {
                    one.set(Highstorms.STORMLIGHT.get(), now + Math.round((holds - take) / full * fullTicks));
                }
                if (one == stack) {
                    break;
                }
                inv.placeItemBackInInventory(one);
            }
        }
        return got;
    }

    /** One second of holding Stormlight, for every player: leak, healing, quickness, no hunger. */
    static void second(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        var s = RadiantDefs.settings().light();
        boolean holds = d.stormlight > 0;
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED);
            if (holds) {
                speed.addTransientModifier(new AttributeModifier(SPEED, s.speed(),
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        if (holds) {
            if (!player.isCreative()) {
                d.stormlight = Math.max(0, d.stormlight - s.leak());
            }
            if (player.getHealth() < player.getMaxHealth() && Radiant.spend(player, s.healCost())) {
                player.heal(s.heal());
            }
            player.getFoodData().setExhaustion(0);
            player.serverLevel().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY(0.25), player.getZ(), 1, 0.3,
                    0.15, 0.3, 0.01); // low, out of the player's own eyes
        }
        Plate.second(player);
        Blade.second(player);
        Squires.second(player);
        Trials.second(player);
        Bond.refresh(player);
    }
}
