package com.porcupinestudios.tardisrb.creature.silurian;

import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The body temperature of a cold-blooded creature: the one number stored; how fast it is, how hard it hits and whether
 * it is torpid are worked out from it. It follows the surroundings ({@link #ambient}).
 */
public final class BodyHeat {
    private static final ResourceLocation SPEED = TardisRB.id("silurian_heat_speed");
    private static final ResourceLocation DAMAGE = TardisRB.id("silurian_heat_damage");

    /** Anything that runs on warmth: Silurians and their raptors. */
    public interface ColdBlooded {
        BodyHeat heat();

        /** Folded up by the cold; known on the client too. */
        boolean torpid();
    }

    private float degrees = 24;
    private boolean torpid;

    /** One second passes for a creature. */
    public void second(LivingEntity body) {
        SilurianSettings.Heat h = SilurianData.settings().heat();
        set(step(degrees, around(body, h), h.rate()));
        float vigour = vigour();
        float factor = Mth.lerp(vigour, h.slowest(), h.fastest()) - 1;
        scale(body.getAttribute(Attributes.MOVEMENT_SPEED), SPEED, factor);
        scale(body.getAttribute(Attributes.ATTACK_DAMAGE), DAMAGE, factor);
    }

    private static void scale(AttributeInstance attribute, ResourceLocation id, float factor) {
        if (attribute != null) {
            attribute.addOrUpdateTransientModifier(new AttributeModifier(id, factor,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** What the surroundings pull a creature's heat to. */
    private static float around(LivingEntity body, SilurianSettings.Heat h) {
        float t = ambient(body.level(), body.blockPosition());
        if (body.isInWaterOrRain()) {
            t += body.isInWater() ? h.water() : h.water() / 3;
        }
        if (body.isInPowderSnow || body.wasInPowderSnow) {
            t += h.snow();
        }
        return body.isOnFire() || body.isInLava() ? Math.max(t, h.full() + 10) : t;
    }

    /**
     * How warm a place is in degrees C: the air outside ({@link Providers#temperature}), steady under the ground,
     * warmer by lights and in the sun.
     */
    public static float ambient(Level level, BlockPos pos) {
        SilurianSettings.Heat h = SilurianData.settings().heat();
        int depth = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - pos.getY();
        float air = (float) Providers.temperature(level, pos);
        float t = Mth.lerp(Mth.clamp((depth - 4) / 12F, 0, 1), air, h.ground());
        if (level.isDay() && !level.isRaining() && level.canSeeSky(pos)) {
            t += h.sun();
        }
        return t + level.getBrightness(LightLayer.BLOCK, pos) * h.perLight();
    }

    static float step(float now, float around, float rate) {
        return now + (around - now) * Mth.clamp(rate, 0, 1);
    }

    public float degrees() {
        return degrees;
    }

    public void add(float change) {
        set(degrees + change);
    }

    public void set(float value) {
        SilurianSettings.Heat h = SilurianData.settings().heat();
        degrees = Mth.clamp(value, -40, 60);
        torpid = torpid ? degrees < h.rouse() : degrees < h.torpid();
    }

    /** 0 at the edge of torpor, 1 when as warm as it needs to be. */
    public float vigour() {
        SilurianSettings.Heat h = SilurianData.settings().heat();
        return Mth.clamp((degrees - h.torpid()) / Math.max(0.1F, h.full() - h.torpid()), 0, 1);
    }

    public boolean torpid() {
        return torpid;
    }

    void save(CompoundTag tag) {
        tag.putFloat("BodyHeat", degrees);
        tag.putBoolean("Torpid", torpid);
    }

    void load(CompoundTag tag) {
        if (tag.contains("BodyHeat")) {
            degrees = tag.getFloat("BodyHeat");
            torpid = tag.getBoolean("Torpid");
        }
    }
}
