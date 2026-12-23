package com.porcupinestudios.stormlight.radiant;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * Squires of a Radiant whose order gives them ({@code squires}): players, who near their Radiant hold some Stormlight and
 * use the order's {@code squire_surges} weakly; and people of {@code #stormlight_archive:helpless}, who follow and heal
 * from their Radiant's Stormlight. A player is asked first.
 */
public final class Squires {
    /** Who was asked, by whom. */
    private static final Map<UUID, UUID> ASKED = new HashMap<>();

    private Squires() {}

    /** The Radiant a player is squire to and near enough to draw on, or null. */
    @Nullable
    static ServerPlayer radiantOf(ServerPlayer player) {
        double range = RadiantDefs.settings().squire().range();
        for (ServerPlayer r : player.serverLevel().players()) {
            if (r != player && r.isAlive() && r.distanceTo(player) <= range
                    && Radiant.data(r).squires.contains(player.getUUID()) && Radiant.unlocked(r, "squires")) {
                return r;
            }
        }
        return null;
    }

    /** Takes someone as squire, or lets them go; a player is asked and must agree ({@link #agree}). */
    static boolean offer(ServerPlayer radiant, LivingEntity to) {
        RadiantData d = Radiant.data(radiant);
        if (d.squires.remove(to.getUUID())) {
            tell(radiant, "squire.left", to);
            return true;
        }
        if (to == radiant || !Radiant.unlocked(radiant, "squires")
                || d.squires.size() >= RadiantDefs.settings().squire().max()) {
            return false;
        }
        if (to instanceof ServerPlayer p) {
            ASKED.put(p.getUUID(), radiant.getUUID());
            p.sendSystemMessage(Component.translatable("radiant.stormlight_archive.squire.asked", radiant.getDisplayName())
                    .withStyle(s -> s.withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                            "/stormlight radiant follow"))));
            return true;
        }
        if (!Deeds.helpless(to)) {
            return false;
        }
        d.squires.add(to.getUUID());
        if (to instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
        tell(radiant, "squire.joined", to);
        return true;
    }

    /** A player who was asked agrees to be squire. */
    static boolean agree(ServerPlayer player) {
        UUID by = ASKED.remove(player.getUUID());
        ServerPlayer radiant = by == null ? null : player.server.getPlayerList().getPlayer(by);
        if (radiant == null || !Radiant.unlocked(radiant, "squires")
                || Radiant.data(radiant).squires.size() >= RadiantDefs.settings().squire().max()) {
            return false;
        }
        Radiant.data(radiant).squires.add(player.getUUID());
        Bond.refresh(player);
        tell(radiant, "squire.joined", player);
        return true;
    }

    private static void tell(ServerPlayer radiant, String key, LivingEntity who) {
        radiant.sendSystemMessage(Component.translatable("radiant.stormlight_archive." + key, who.getDisplayName()));
    }

    /** Squires who aren't players keep up with their Radiant, and heal while the Radiant holds Stormlight. */
    static void second(ServerPlayer radiant) {
        RadiantData d = Radiant.data(radiant);
        if (d.squires.isEmpty() || !Radiant.unlocked(radiant, "squires")) {
            return;
        }
        for (UUID id : d.squires) {
            if (radiant.serverLevel().getEntity(id) instanceof Mob mob && mob.isAlive()) {
                double far = mob.distanceTo(radiant);
                if (far > 6 && far < 48) {
                    mob.getNavigation().moveTo(radiant, 0.8);
                }
                if (mob.getHealth() < mob.getMaxHealth() && Radiant.spend(radiant, 0.5)) {
                    mob.heal(1);
                }
            }
        }
    }
}
