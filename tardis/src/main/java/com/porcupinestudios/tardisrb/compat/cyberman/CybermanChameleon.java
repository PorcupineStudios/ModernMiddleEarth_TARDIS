package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.console.Chameleon;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.Overrides;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisCustomization;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorContent;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorDefinition;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorUnlocks;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Our console's chameleon circuit ({@link Chameleon}) for one of The Cyberman Mod's TARDISes: the disguises are their
 * exteriors (their data registry, so a datapack's exteriors join in), each unlocked per player for their XP cost the
 * first time it is worn, exactly as their chameleon module and monitor do (their {@code TardisCustomization.choose}).
 * Operators and commands skip the cost (Kayla 2026-12-10: ops and commands override all requirements).
 */
final class CybermanChameleon implements Chameleon.Circuit {

    @Override
    public boolean fitted(MinecraftServer server, TardisRecord tardis) {
        return CybermanLink.machine(server, tardis).isPresent();
    }

    @Override
    public List<Chameleon.Disguise> disguises(MinecraftServer server, TardisRecord tardis,
            Optional<ServerPlayer> player) {
        Optional<TardisSavedData.Machine> m = CybermanLink.machine(server, tardis);
        Registry<TardisExteriorDefinition> exteriors = server.registryAccess()
                .registryOrThrow(TardisExteriorContent.EXTERIORS);
        TardisExteriorUnlocks unlocks = TardisExteriorUnlocks.get(server);
        Set<ResourceLocation> owned = player.map(p -> unlocks.unlocked(p.getUUID()))
                .or(() -> m.map(x -> unlocks.unlocked(x.owner))).orElse(Set.of());
        boolean free = player.map(ServerPlayer::isCreative).orElse(false) || Overrides.free(player);
        String cost = TardisCustomization.UNLOCK_LEVELS.get() + " levels";
        return exteriors.keySet().stream().sorted().map(id -> new Chameleon.Disguise(id,
                Component.literal(exteriors.getOptional(id).map(TardisExteriorDefinition::displayName)
                        .orElse(id.getPath())),
                free || owned.contains(id) || m.map(x -> id.equals(x.model)).orElse(false), cost)).toList();
    }

    @Override
    public Optional<ResourceLocation> worn(MinecraftServer server, TardisRecord tardis) {
        return CybermanLink.machine(server, tardis).map(m -> m.model);
    }

    @Override
    public Component wear(MinecraftServer server, TardisRecord tardis, ResourceLocation disguise,
            Optional<ServerPlayer> player) {
        Optional<TardisSavedData.Machine> found = CybermanLink.machine(server, tardis);
        if (found.isEmpty()) {
            return Component.translatableWithFallback("tardis_rb.chameleon.none", "No chameleon circuit is fitted");
        }
        TardisSavedData.Machine m = found.get();
        if (Overrides.free(player)) {
            if (m.travelling()) {
                return Component.translatable("message.cybermanmod.key.busy");
            }
            try {
                TardisService.setExterior(server, m, disguise);
            } catch (IllegalStateException | IllegalArgumentException e) {
                return Component.translatable("message.cybermanmod.exterior.invalid");
            }
            player.ifPresent(p -> TardisExteriorUnlocks.get(server).unlock(p.getUUID(), disguise));
            return Component.translatable("message.cybermanmod.exterior.selected");
        }
        if (player.isEmpty()) {
            return Component.translatableWithFallback("tardis_rb.cyberman.crew_only",
                    "Only a crew member at the console can do that");
        }
        return Component.translatable(TardisCustomization.choose(player.get(), m, disguise));
    }
}
