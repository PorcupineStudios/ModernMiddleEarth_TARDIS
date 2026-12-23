package com.porcupinestudios.tardisrb.creature.sontaran;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * A Sontaran rank: one file in {@code data/<ns>/tardis/sontaran/rank/}. A new rank needs no code.
 *
 * @param look its texture, {@code textures/entity/sontaran/<look>.png}
 * @param turnRate how fast its body can turn, degrees a tick: what lets a quick player get behind it
 * @param authority who leads: the highest in a squad does, and from {@code duel.authority} up it accepts duels
 * @param weight how often it is picked when a squad is filled at random (0 = only when named)
 * @param helmet whether it puts its helmet on for a fight, or only once it is hurt
 * @param honour what beating one face to face is worth
 */
public record Rank(String look, Body body, Item weapon, Item offhand, Duty duty, int authority, int weight, int grenades,
        Helmet helmet, int honour, int xp) {

    /** What a soldier does besides fighting. */
    public enum Duty implements StringRepresentable {
        SOLDIER, GRENADIER, MEDIC, COMMANDER;

        public static final Codec<Duty> CODEC = StringRepresentable.fromEnum(Duty::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** When the helmet goes on. */
    public enum Helmet implements StringRepresentable {
        /** Some seconds into any fight. */
        BATTLE,
        /** Only for a while after it is hurt: officers want to be seen. */
        HURT;

        public static final Codec<Helmet> CODEC = StringRepresentable.fromEnum(Helmet::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** The body's numbers. */
    public record Body(double health, double armour, double speed, double attack, double followRange, float turnRate,
            double scale) {
        public static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("health").forGetter(Body::health),
                Codec.DOUBLE.fieldOf("armour").forGetter(Body::armour),
                Codec.DOUBLE.fieldOf("speed").forGetter(Body::speed),
                Codec.DOUBLE.fieldOf("attack").forGetter(Body::attack),
                Codec.DOUBLE.fieldOf("follow_range").forGetter(Body::followRange),
                ExtraCodecs.POSITIVE_FLOAT.fieldOf("turn_rate").forGetter(Body::turnRate),
                Codec.DOUBLE.optionalFieldOf("scale", 1.0).forGetter(Body::scale)
        ).apply(i, Body::new));
    }

    public static final Codec<Rank> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("look").forGetter(Rank::look),
            Body.CODEC.fieldOf("body").forGetter(Rank::body),
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("weapon").forGetter(Rank::weapon),
            BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("offhand", Items.AIR).forGetter(Rank::offhand),
            Duty.CODEC.fieldOf("duty").forGetter(Rank::duty),
            Codec.INT.fieldOf("authority").forGetter(Rank::authority),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("weight").forGetter(Rank::weight),
            ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("grenades", 0).forGetter(Rank::grenades),
            Helmet.CODEC.optionalFieldOf("helmet", Helmet.BATTLE).forGetter(Rank::helmet),
            Codec.INT.fieldOf("honour").forGetter(Rank::honour),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("xp").forGetter(Rank::xp)
    ).apply(i, Rank::new));
}
