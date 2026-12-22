package com.porcupinestudios.lotrport.player;

import com.porcupinestudios.lotrport.LotrConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.race.Climate;
import com.porcupinestudios.ringbearer.api.race.Races;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Races feel the temperature in Middle-earth (2026-12-01). Once a second each player with a race gets a felt
 * temperature ({@link #felt}): the weather's air temperature where they stand (the biome's when the weather isn't
 * simulated), moved towards 15 C under a roof, warmer by a fire ({@link #WARMS}), colder when wet. Past their race's
 * comfortable range ({@link Climate}; its insulation, plus warm clothing, widens the cold side) they:
 * <ul>
 * <li>get hungry faster ({@code exhaustion} a second per degree; the race's hunger multiplies it);</li>
 * <li>in the cold, past {@code frost_from}: frost creeps in (vanilla's frozen look and slowness, kept under the
 *     freezing-damage mark), unless their clothing stops freezing (leather);</li>
 * <li>in the heat, past {@code weakness_from}: Weakness.</li>
 * </ul>
 * A line over the hotbar says when they start feeling cold or hot and when it passes. Config {@code race.temperature}
 * turns it off (for packs with another temperature mod); the other {@code race.*} numbers tune shelter, fire and wet.
 *
 * <p>While body temperature ({@code survival.temperature}, {@code survival/BodyTemperature}) is on, this stands down:
 * that system already counts each race's insulation ({@code temperature/insulation.json} {@code races}), the room or
 * cave round the player and the danger zones, and keeps the cold mild outside them. Both at once froze hobbits in the
 * Shire the moment they spawned (issue #164, 2026-12-02): this one's frost came on within seconds wherever the air
 * was under 2 C, with no regard for shelter underground or the safe lands.
 */
public final class RaceClimate {
    /** Blocks that warm players near them; a block with a "lit" property only while lit. */
    public static final TagKey<Block> WARMS = TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            LotrPort.id("warms_players"));
    /** Felt temperature a roof moves towards. */
    private static final float SHELTERED = 15f;
    /** Frozen ticks at which vanilla starts freezing damage; frost stays below it. */
    private static final int FREEZE_DAMAGE_AT = 140;

    /** How a player feels; the hotbar line is said when it changes. */
    public enum Feel {
        COMFORTABLE, COLD, FREEZING, WARM, SWELTERING
    }

    private static final Map<UUID, Integer> FROST = new ConcurrentHashMap<>();
    private static final Map<UUID, Feel> FEEL = new ConcurrentHashMap<>();

    private RaceClimate() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                tick(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            FROST.remove(e.getEntity().getUUID());
            FEEL.remove(e.getEntity().getUUID());
        });
    }

    private static void tick(ServerPlayer player) {
        if (player.tickCount % 20 == 0) {
            check(player);
        }
        int frost = FROST.getOrDefault(player.getUUID(), 0);
        int now = player.getTicksFrozen();
        if (frost > 0 && now < frost) {
            // vanilla thaws 2 a tick out of powder snow: 3 rises by one a tick up to the target
            player.setTicksFrozen(Math.min(frost, now + 3));
        }
    }

    /** Works out how the player feels and applies it (once a second). */
    public static void check(ServerPlayer player) {
        var climate = Races.climate(player);
        if (!LotrConfig.RACE_TEMPERATURE.get() || LotrConfig.TEMPERATURE.get() || climate.isEmpty()
                || player.isCreative() || player.isSpectator()
                || !(player.level() instanceof ServerLevel level) || !LotrDimensions.isMiddleEarth(level)) {
            FROST.remove(player.getUUID());
            FEEL.remove(player.getUUID());
            return;
        }
        Climate c = climate.get();
        float felt = felt(player);
        float cold = Math.max(0, c.coldEdge(clothing(player)) - felt);
        float hot = Math.max(0, felt - c.hotEdge());
        if (cold + hot > 0) {
            player.causeFoodExhaustion((cold + hot) * c.exhaustion());
        }
        boolean frost = cold > c.frostFrom() && player.canFreeze();
        if (frost) {
            FROST.put(player.getUUID(), (int) Math.min(FREEZE_DAMAGE_AT - 1, (cold - c.frostFrom()) * 14 + 20));
        } else {
            FROST.remove(player.getUUID());
        }
        boolean weak = hot > c.weaknessFrom();
        if (weak) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, true, false, true));
        }
        Feel feel = frost ? Feel.FREEZING : cold > 0 ? Feel.COLD : weak ? Feel.SWELTERING : hot > 0 ? Feel.WARM
                : Feel.COMFORTABLE;
        Feel was = FEEL.put(player.getUUID(), feel);
        if (was != null && was != feel) {
            player.displayClientMessage(say(feel), true);
        }
    }

    private static Component say(Feel feel) {
        String key = "lotr_port.climate." + feel.name().toLowerCase(java.util.Locale.ROOT);
        return switch (feel) {
            case COMFORTABLE -> Component.translatableWithFallback(key, "You feel comfortable again");
            case COLD -> Component.translatableWithFallback(key, "You feel cold");
            case FREEZING -> Component.translatableWithFallback(key, "You are freezing");
            case WARM -> Component.translatableWithFallback(key, "You feel too warm");
            case SWELTERING -> Component.translatableWithFallback(key, "You are sweltering");
        };
    }

    /** How the player feels now (comfortable without a race or out of Middle-earth), for other systems and screens. */
    public static Feel feel(ServerPlayer player) {
        return FEEL.getOrDefault(player.getUUID(), Feel.COMFORTABLE);
    }

    /**
     * The temperature the player feels, degrees C: the air's (the simulated weather, else the biome's), towards
     * 15 C under a roof by {@code race.shelter}, plus the warmest fire in reach, less
     * {@code race.wetChill} when wet.
     */
    public static float felt(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        float t = Weathers.simulated(level)
                ? Weathers.at(level, player.getX(), player.getEyeY(), player.getZ()).temperature()
                : level.getBiome(pos).value().getBaseTemperature() * 20f - 2f;
        if (!level.canSeeSky(BlockPos.containing(player.getEyePosition()))) {
            t += (SHELTERED - t) * LotrConfig.RACE_SHELTER.get().floatValue();
        }
        t += warmth(level, pos);
        if (player.isInWaterOrRain()) {
            t -= LotrConfig.RACE_WET_CHILL.get().floatValue();
        }
        return t;
    }

    /** The warmest heat source in reach: full warmth beside it, none at the radius. */
    private static float warmth(ServerLevel level, BlockPos at) {
        int r = LotrConfig.RACE_FIRE_RADIUS.get();
        float full = LotrConfig.RACE_FIRE_WARMTH.get().floatValue();
        float best = 0;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -1, -r), at.offset(r, 2, r))) {
            BlockState state = level.getBlockState(p);
            if (!state.is(WARMS) || state.hasProperty(BlockStateProperties.LIT)
                    && !state.getValue(BlockStateProperties.LIT)) {
                continue;
            }
            float d = (float) Math.sqrt(p.distSqr(at));
            best = Math.max(best, full * Math.max(0, 1 - d / (r + 1)));
        }
        return best;
    }

    /** Insulation from warm clothing: race.leatherInsulation per worn piece in minecraft:freeze_immune_wearables. */
    private static float clothing(ServerPlayer player) {
        int pieces = 0;
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET}) {
            if (player.getItemBySlot(slot).is(ItemTags.FREEZE_IMMUNE_WEARABLES)) {
                pieces++;
            }
        }
        return pieces * LotrConfig.RACE_LEATHER_INSULATION.get().floatValue();
    }
}
