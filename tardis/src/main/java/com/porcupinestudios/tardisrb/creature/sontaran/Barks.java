package com.porcupinestudios.tardisrb.creature.sontaran;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * What Sontarans say, as chat from the speaker to players in earshot. How many lines an occasion has is in the settings
 * ({@code barks}); the lines are lang keys {@code tardis_rb.sontaran.bark.<occasion>.<n>}, so a pack adds lines with
 * two files.
 */
public final class Barks {
    private static final double EARSHOT = 24;

    private Barks() {}

    /** Says a random line for the occasion; nothing when it has none. */
    public static void say(LivingEntity speaker, String occasion, Object... args) {
        int lines = SontaranData.settings().barks().getOrDefault(occasion, 0);
        if (lines <= 0 || !(speaker.level() instanceof ServerLevel level)) {
            return;
        }
        Component said = Component.translatable("chat.type.text", speaker.getDisplayName(),
                Component.translatable("tardis_rb.sontaran.bark." + occasion + "." + speaker.getRandom().nextInt(lines),
                        args));
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(speaker) < EARSHOT * EARSHOT) {
                p.sendSystemMessage(said);
            }
        }
    }
}
