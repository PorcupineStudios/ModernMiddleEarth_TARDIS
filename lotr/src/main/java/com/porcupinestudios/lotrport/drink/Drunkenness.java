package com.porcupinestudios.lotrport.drink;

import com.porcupinestudios.lotrport.effect.LotrEffects;
import com.porcupinestudios.lotrport.progress.Achievements;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * LOTR's drunkenness, rebuilt: alcohol gives the {@code lotr_port:drunk} effect (not vanilla nausea), shorter for a
 * drinker with a built-up tolerance; players slur their chat while it lasts, sway a little, get the getDrunk
 * achievement for a long one and killWhileDrunk for a kill while it lasts. Tolerance builds with every drink and
 * fades with time. Numbers: {@link DrunkData}.
 */
public final class Drunkenness {
    private Drunkenness() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(Drunkenness::onChat);
        NeoForge.EVENT_BUS.addListener(Drunkenness::onTick);
        NeoForge.EVENT_BUS.addListener(Drunkenness::onDeath);
    }

    public static boolean isDrunk(LivingEntity entity) {
        return entity.hasEffect(LotrEffects.DRUNK);
    }

    public static float tolerance(Player player) {
        return player.getData(LotrRegistries.ALCOHOL_TOLERANCE);
    }

    /** Ticks of drunkenness {@code alcohol} units give a drinker with {@code tolerance}. */
    public static int ticksFor(float alcohol, float tolerance) {
        DrunkData.Settings s = DrunkData.settings();
        float factor = Math.max(s.minToleranceFactor(), (float) Math.pow(s.toleranceDecay(), tolerance));
        return Math.round(alcohol * s.drunkSecondsPerAlcohol() * 20 * factor);
    }

    /** {@code entity} drinks {@code alcohol} units: drunk for a while (adding to what is left), tolerance up. */
    public static void drink(LivingEntity entity, float alcohol) {
        if (alcohol <= 0) {
            return;
        }
        DrunkData.Settings s = DrunkData.settings();
        float tolerance = entity instanceof Player p ? tolerance(p) : 0f;
        int ticks = ticksFor(alcohol, tolerance);
        MobEffectInstance old = entity.getEffect(LotrEffects.DRUNK);
        int total = ticks + (old == null ? 0 : old.getDuration());
        if (ticks > 0) {
            entity.addEffect(new MobEffectInstance(LotrEffects.DRUNK, total));
        }
        if (entity instanceof Player p) {
            float raised = tolerance + alcohol * s.tolerancePerAlcohol();
            p.setData(LotrRegistries.ALCOHOL_TOLERANCE, raised);
            if (p instanceof ServerPlayer sp && raised >= s.highTolerance()) {
                Achievements.grant(sp, "gainHighAlcoholTolerance");
            }
            if (p instanceof ServerPlayer sp && total >= s.getDrunkTicks()) {
                Achievements.grant(sp, "getDrunk");
            }
        }
    }

    /** How far gone a drunk player is, 0 (sober) to 1 (as slurred as it gets). */
    public static float intensity(LivingEntity entity) {
        MobEffectInstance e = entity.getEffect(LotrEffects.DRUNK);
        if (e == null) {
            return 0f;
        }
        return Math.min(1f, e.getDuration() / (float) Math.max(1, DrunkData.settings().speech().fullIntensityTicks()));
    }

    /** {@code text} as a drunk speaker says it: stretched vowels, swapped letters, hiccups. */
    public static String slur(String text, float intensity, RandomSource random) {
        DrunkData.Speech sp = DrunkData.settings().speech();
        java.util.StringJoiner out = new java.util.StringJoiner(" ");
        for (String word : text.split(" ", -1)) {
            StringBuilder w = new StringBuilder(word);
            if (w.length() > 3 && random.nextFloat() < sp.maxSwap() * intensity) {
                int i = random.nextInt(w.length() - 1);
                if (Character.isLetter(w.charAt(i)) && Character.isLetter(w.charAt(i + 1))) {
                    char c = w.charAt(i);
                    w.setCharAt(i, w.charAt(i + 1));
                    w.setCharAt(i + 1, c);
                }
            }
            if (random.nextFloat() < sp.maxStretch() * intensity) {
                for (int i = 0; i < w.length(); i++) {
                    if ("aeiouAEIOU".indexOf(w.charAt(i)) >= 0) {
                        w.insert(i, String.valueOf(w.charAt(i)).repeat(1 + random.nextInt(2)));
                        break;
                    }
                }
            }
            if (!sp.hic().isEmpty() && random.nextFloat() < sp.maxHic() * intensity) {
                w.append(' ').append(sp.hic().get(random.nextInt(sp.hic().size())));
            }
            out.add(w);
        }
        return out.toString();
    }

    private static void onChat(ServerChatEvent event) {
        ServerPlayer p = event.getPlayer();
        float intensity = intensity(p);
        if (intensity > 0) {
            event.setMessage(Component.literal(slur(event.getRawText(), intensity, p.getRandom())));
        }
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) {
            return;
        }
        DrunkData.Settings s = DrunkData.settings();
        if (s.toleranceLossTicks() > 0 && p.tickCount % s.toleranceLossTicks() == 0 && tolerance(p) > 0) {
            p.setData(LotrRegistries.ALCOHOL_TOLERANCE, Math.max(0f, tolerance(p) - s.toleranceLoss()));
        }
        if (s.sway() > 0 && s.swayInterval() > 0 && p.tickCount % s.swayInterval() == 0 && isDrunk(p)
                && p.onGround()) {
            float push = s.sway() * (0.3f + intensity(p));
            p.push((p.getRandom().nextFloat() - 0.5f) * 2 * push, 0, (p.getRandom().nextFloat() - 0.5f) * 2 * push);
            p.hurtMarked = true;
        }
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p && isDrunk(p)) {
            Achievements.grant(p, "killWhileDrunk");
        }
    }
}
