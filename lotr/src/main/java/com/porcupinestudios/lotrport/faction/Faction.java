package com.porcupinestudios.lotrport.faction;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * A faction as the game sees it: a great power from data or a realm (player or AI). Alignment, relations, kills and
 * pledging treat both the same way.
 *
 * @param ranks titles from lowest to highest alignment
 * @param influenceRange map pixels past the edge of its land where its word still reaches ({@link FactionInfluence})
 */
public record Faction(ResourceLocation id, Component name, int color, boolean playable, Optional<Float> fixedAlignment,
        List<FactionDef.Rank> ranks, Optional<String> pledgeRank, float killValue, boolean realm, int influenceRange) {

    static Faction of(ResourceLocation id, FactionDef def) {
        List<FactionDef.Rank> ranks = def.ranks().stream()
                .sorted(Comparator.comparingDouble(FactionDef.Rank::alignment)).toList();
        return new Faction(id, Component.translatable("faction." + id.getNamespace() + "." + id.getPath()),
                def.color(), def.playable(), def.fixedAlignment(), ranks, def.pledgeRank(), def.killValue(), false,
                def.influenceRange().orElse(AlignmentSettings.get().influence().defaultRange()));
    }

    /** The highest rank this alignment reaches, if any. */
    public Optional<FactionDef.Rank> rank(float alignment) {
        FactionDef.Rank best = null;
        for (FactionDef.Rank r : ranks) {
            if (alignment >= r.alignment()) {
                best = r;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Alignment needed to pledge; realms and factions without a pledge rank can't be pledged to. */
    public Optional<Float> pledgeAlignment() {
        return pledgeRank.flatMap(id -> ranks.stream().filter(r -> r.id().equals(id)).findFirst())
                .map(FactionDef.Rank::alignment);
    }

    /**
     * The rank's name: its lang key, else the rank id in words (player kingdoms' ranks, such as "subject", have no
     * lang entry: their ids are realm/N).
     */
    public Component rankName(FactionDef.Rank rank) {
        return Component.translatableWithFallback(rankKey(rank), rankFallback(rank));
    }

    /**
     * The rank's lang key. LOTR's lang has four forms of it: the short name (this key), the full name ({@code .f},
     * "Gondor Captain"), and for gendered ranks the feminine ones ({@code _fm}, {@code _fm.f}).
     */
    public String rankKey(FactionDef.Rank rank) {
        return "faction." + id.getNamespace() + "." + id.getPath() + ".rank." + rank.id();
    }

    /** The rank id in words, for ranks with no lang entry. */
    public static String rankFallback(FactionDef.Rank rank) {
        String words = rank.id().replace('_', ' ');
        return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }
}
