package com.porcupinestudios.tardisrb.creature.teselecta;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;

/**
 * Something the Justice Department keeps a record of ({@code tardis/teselecta/crime/*.json}): killing a creature that
 * matches. {@code points} raises the killer's standing; a negative number is a service to justice and lowers it.
 *
 * @param victim the kind of creature, a tag or one type ({@code "#tag"} or {@code "id"}); empty: any
 * @param tamed only someone's pet (not the killer's own)
 * @param baby only a child
 * @param name lang key of the charge, as read out
 */
public record Crime(Optional<ExtraCodecs.TagOrElementLocation> victim, boolean tamed,
        boolean baby, double points, String name) {
    public static final Codec<Crime> CODEC = RecordCodecBuilder.create(i -> i.group(
            ExtraCodecs.TAG_OR_ELEMENT_ID.optionalFieldOf("victim")
                    .forGetter(Crime::victim),
            Codec.BOOL.optionalFieldOf("tamed", false).forGetter(Crime::tamed),
            Codec.BOOL.optionalFieldOf("baby", false).forGetter(Crime::baby),
            Codec.DOUBLE.fieldOf("points").forGetter(Crime::points),
            Codec.STRING.fieldOf("name").forGetter(Crime::name))
            .apply(i, Crime::new));

    /** Those the Teselecta hunts wherever it finds them. */
    public static final TagKey<EntityType<?>> WAR_CRIMINALS = TagKey.create(Registries.ENTITY_TYPE,
            com.porcupinestudios.tardisrb.TardisRB.id("war_criminals"));

    public boolean matches(LivingEntity dead, Player killer) {
        if (victim.isPresent()) {
            ResourceLocation id = victim.get().id();
            boolean is = victim.get().tag() ? dead.getType().is(TagKey.create(Registries.ENTITY_TYPE, id))
                    : BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).equals(id);
            if (!is) {
                return false;
            }
        }
        if (tamed && !(dead instanceof TamableAnimal pet && pet.isTame() && !pet.isOwnedBy(killer))) {
            return false;
        }
        return !baby || dead.isBaby();
    }
}
