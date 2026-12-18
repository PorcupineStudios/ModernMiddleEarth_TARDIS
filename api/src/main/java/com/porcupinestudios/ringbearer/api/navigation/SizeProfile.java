package com.porcupinestudios.ringbearer.api.navigation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * How a big creature moves ({@code docs/plans/large-creature-navigation.md}): {@code
 * data/<ns>/ringbearer/navigation/<entity>.json}, named after the entity type ({@code stormlight_archive:chull} is
 * {@code data/stormlight_archive/ringbearer/navigation/chull.json}); reloads with /reload. It applies only while the
 * creature stands taller than {@code min_height} blocks, so a small chull walks like any mob.
 *
 * @param minHeight blocks tall from which this applies
 * @param step blocks it walks up at its type's size (it grows with the creature's scale)
 * @param crush a block tag it walks through and breaks (under the {@code mobGriefing} game rule), e.g. leaves, plants
 * @param turn the most it turns a tick, degrees (big creatures swing round slowly)
 * @param syncPath whether watching clients get its path and steer its body along it between position updates
 */
public record SizeProfile(float minHeight, float step, Optional<String> crush, float turn, boolean syncPath) {
    public static final Codec<SizeProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("min_height", 2f).forGetter(SizeProfile::minHeight),
            Codec.FLOAT.optionalFieldOf("step", 1f).forGetter(SizeProfile::step),
            Codec.STRING.optionalFieldOf("crush").forGetter(SizeProfile::crush),
            Codec.FLOAT.optionalFieldOf("turn", 8f).forGetter(SizeProfile::turn),
            Codec.BOOL.optionalFieldOf("sync_path", true).forGetter(SizeProfile::syncPath))
            .apply(i, SizeProfile::new));

    private static final CodecJsonLoader<SizeProfile> LOADER = new CodecJsonLoader<>("ringbearer/navigation", CODEC);

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    /**
     * A mob whose profile isn't named after its entity type: one entity type that is many creatures (LOTR's rigged NPCs
     * are all {@code lotr_port:rigged_npc}; the mûmak's profile is {@code lotr_port:mumak}, its NPC type).
     */
    public interface Named {
        @Nullable
        ResourceLocation navigationProfile();
    }

    /** The profile for a mob (its {@link Named} id, else its type's; server), or null; whether it applies: {@link #applies}. */
    @Nullable
    public static SizeProfile of(Mob mob) {
        if (mob instanceof Named n) {
            ResourceLocation own = n.navigationProfile();
            SizeProfile p = own == null ? null : LOADER.entries().get(own);
            if (p != null) {
                return p;
            }
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        return LOADER.entries().get(id);
    }

    /** Whether the mob is big enough now (its real height, so a rig's or a scale state's size counts). */
    public boolean applies(Mob mob) {
        return mob.getBbHeight() > minHeight;
    }

    @Nullable
    public TagKey<Block> crushTag() {
        return crush.map(s -> TagKey.create(Registries.BLOCK, ResourceLocation.parse(s.startsWith("#") ? s.substring(1) : s)))
                .orElse(null);
    }
}
