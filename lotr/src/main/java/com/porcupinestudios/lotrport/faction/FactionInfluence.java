package com.porcupinestudios.lotrport.faction;

import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Where a faction's word reaches (LOTR's control zones, plus its people): a player is in a faction's influence
 * inside one of its control zones on the Middle-earth map, or within {@code npc_radius} blocks of one of its NPCs in
 * any dimension (a Ranger visiting the TARDIS brings the Dúnedain's eyes with him). Kills only change alignment with
 * the factions whose influence the player is in, fully, or fading over {@code zone_fade_range} map pixels round a
 * zone ({@link #multiplier}, used by {@link FactionKills}); the alignment bar shows which applies.
 * Numbers: {@code data/lotr_port/alignment/settings.json} ({@link AlignmentSettings}).
 */
public final class FactionInfluence {
    /** How a faction's influence reaches the player, weakest first. */
    public enum Reach {
        /** Outside its zones and far from its people: kills don't count. */
        NONE,
        /** Near one of its NPCs, outside its zones. */
        NPC,
        /** Inside one of its control zones. */
        ZONE
    }

    private FactionInfluence() {}

    public static void register() {
        AlignmentSettings.register();
    }

    public static AlignmentSettings settings() {
        return AlignmentSettings.get();
    }

    /**
     * LOTR's getControlZoneAlignmentMultiplier: how much of a kill's worth reaches a faction. Full inside its reach
     * (a control zone, or near its people), fading to nothing over {@code zone_fade_range} map pixels round its zones,
     * and nothing elsewhere.
     */
    public static float multiplier(ServerPlayer player, ResourceLocation faction) {
        if (reach(player, faction) != Reach.NONE) {
            return 1f;
        }
        return settings().zoneKillsCount() ? zoneFade(player, faction) : 0f;
    }

    public static Reach reach(ServerPlayer player, ResourceLocation faction) {
        AlignmentSettings s = settings();
        if (s.zoneKillsCount() && inZone(player, faction)) {
            return Reach.ZONE;
        }
        if (s.npcKillsCount() && nearestNpc(player, faction).isPresent()) {
            return Reach.NPC;
        }
        return Reach.NONE;
    }

    /** Inside one of the faction's control zones, in Middle-earth. Factions without zones (realms) have none. */
    public static boolean inZone(ServerPlayer player, ResourceLocation faction) {
        ServerLevel me = LotrDimensions.middleEarth(player.server);
        if (me == null || player.level() != me) {
            return false;
        }
        FactionDef def = Factions.definitions().get(faction);
        if (def == null || def.controlZones().isEmpty()) {
            return false;
        }
        MiddleEarthMap map = MiddleEarthMap.get();
        double px = map.pixelX(player.getX());
        double pz = map.pixelZ(player.getZ());
        for (FactionDef.MapArea z : def.controlZones()) {
            double dx = px - z.x();
            double dz = pz - z.z();
            if (dx * dx + dz * dz <= (double) z.radius() * z.radius()) {
                return true;
            }
        }
        return false;
    }

    /**
     * LOTR's control-zone fade (LOTRFaction.getControlZoneAlignmentMultiplier) for a player outside the faction's zones:
     * 1 at a zone's edge down to 0 at {@code zone_fade_range} map pixels from it (LOTR's 50, its
     * getControlZoneReducedRange; none for isolationist factions), in Middle-earth only.
     */
    public static float zoneFade(ServerPlayer player, ResourceLocation faction) {
        ServerLevel me = LotrDimensions.middleEarth(player.server);
        if (me == null || player.level() != me) {
            return 0f;
        }
        FactionDef def = Factions.definitions().get(faction);
        if (def == null || def.controlZones().isEmpty() || def.isolationist()) {
            return 0f;
        }
        int range = settings().zoneFadeRange();
        if (range <= 0) {
            return 0f;
        }
        MiddleEarthMap map = MiddleEarthMap.get();
        double px = map.pixelX(player.getX());
        double pz = map.pixelZ(player.getZ());
        double nearest = Double.MAX_VALUE;
        for (FactionDef.MapArea z : def.controlZones()) {
            double d = Math.sqrt((px - z.x()) * (px - z.x()) + (pz - z.z()) * (pz - z.z())) - z.radius();
            nearest = Math.min(nearest, Math.max(0, d));
        }
        return nearest > range ? 0f : (float) Math.max(0, Math.min(1, 1 - nearest / range));
    }

    /** The nearest living NPC of the faction within npc_radius, in the player's own level. */
    public static Optional<LotrNpc> nearestNpc(ServerPlayer player, ResourceLocation faction) {
        int r = settings().npcRadius();
        return player.level().getEntitiesOfClass(LotrNpc.class, player.getBoundingBox().inflate(r),
                n -> n.isAlive() && FactionKills.factionOf(n).filter(faction::equals).isPresent()
                        && n.distanceTo(player) <= r)
                .stream().min(Comparator.comparingDouble(n -> n.distanceTo(player)));
    }

    /** The faction of the nearest faction NPC within npc_radius, if any. */
    public static Optional<ResourceLocation> nearestFaction(ServerPlayer player) {
        int r = settings().npcRadius();
        return player.level().getEntitiesOfClass(LotrNpc.class, player.getBoundingBox().inflate(r),
                n -> n.isAlive() && FactionKills.factionOf(n).isPresent() && n.distanceTo(player) <= r)
                .stream().min(Comparator.comparingDouble(n -> n.distanceTo(player)))
                .flatMap(FactionKills::factionOf);
    }
}
