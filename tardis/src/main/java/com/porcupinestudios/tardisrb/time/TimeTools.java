package com.porcupinestudios.tardisrb.time;

import com.porcupinestudios.ringbearer.api.paradox.ParadoxEvent;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Help against paradox, at a price (docs/plans/past-worlds-and-paradox.md; numbers in {@code past/settings.json},
 * {@code tools}):
 * <ul>
 * <li><b>Safe travel</b>: a switch on the TARDIS (the console action {@code safe_travel}, or
 * {@code /tardis time safe}). While it is on, every paradoxical action of its crew is refused: it doesn't happen and
 * costs nothing, so nothing is gained either (no duplicates, no echoes carried home).
 * <li><b>Paradox damper</b>: carried, it takes {@code damper_share} of each paradoxical action's points and wears
 * {@code damper_wear} durability per point it takes, until it breaks.
 * <li><b>Escape Capacitor</b>: carried by the pilot, it skips the spin-up out of an unstable past
 * ({@link ParadoxEffects#holdBack}), burning {@code capacitor_energy} time energy of tier {@code capacitor_tier}
 * from their cells. The vortex run out is not skipped.
 * </ul>
 */
public final class TimeTools {
    /** TARDIS module data: {@code on} = safe travel. */
    public static final String SAFE = "tardis_rb:safe_travel";
    public static final String SAFE_WHY = "tardis_rb.paradox.safe";

    private TimeTools() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, (ParadoxEvent e) -> {
            if (crewTardis(e.action().player()).filter(TimeTools::safe).isPresent()) {
                e.setWhy(SAFE_WHY);
                e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (ParadoxEvent e) -> {
            if (!e.isCanceled() && e.points() > 0) {
                damp(e);
            }
        });
    }

    /** The TARDIS whose crew a traveller is in this trip, else the one they fly. */
    public static Optional<TardisRecord> crewTardis(ServerPlayer player) {
        MinecraftServer server = player.server;
        TimeTravel.Visit visit = TimeTravel.get(server).visits().get(player.getUUID());
        Optional<UUID> id = visit == null ? Optional.empty() : visit.tardis();
        return id.flatMap(t -> TardisManager.get(server).get(t))
                .or(() -> TardisManager.forPlayer(server, player.getUUID()));
    }

    public static boolean safe(TardisRecord tardis) {
        return tardis.moduleData(SAFE).getBoolean("on");
    }

    public static Component setSafe(TardisRecord tardis, boolean on) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("on", on);
        tardis.setModuleData(SAFE, tag);
        return on
                ? Component.translatableWithFallback("tardis_rb.console.safe_travel_on",
                        "Safe travel on: the TARDIS won't let its crew change what is to come")
                : Component.translatableWithFallback("tardis_rb.console.safe_travel_off",
                        "Safe travel off: the crew may change the past, and pay for it");
    }

    private static void damp(ParadoxEvent e) {
        ServerPlayer p = e.action().player();
        PastTuning.Tools t = PastTuning.get().tools();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(TardisBlocks.PARADOX_DAMPER.get())) {
                continue;
            }
            double taken = e.points() * t.damperShare();
            e.setPoints(e.points() - taken);
            int wear = (int) Math.ceil(taken * t.damperWear());
            if (wear > 0) {
                s.hurtAndBreak(wear, p.serverLevel(), p, item -> p.displayClientMessage(
                        Component.translatableWithFallback("tardis_rb.paradox.damper_broke",
                                "The paradox damper burns out").withStyle(ChatFormatting.RED), true));
            }
            return;
        }
    }

    /**
     * The pilot's Escape Capacitor, if they carry one and the energy it burns: takes the energy and gives true (the
     * spin-up is skipped). A creative pilot needs the capacitor but no energy.
     */
    public static boolean discharge(ServerPlayer pilot) {
        if (!pilot.getInventory().hasAnyMatching(s -> s.is(TardisBlocks.ESCAPE_CAPACITOR.get()))) {
            return false;
        }
        PastTuning.Tools t = PastTuning.get().tools();
        if (!pilot.getAbilities().instabuild
                && !TimeCharge.take(pilot.getInventory(), t.capacitorTier(), t.capacitorEnergy())) {
            pilot.displayClientMessage(Component.translatableWithFallback("tardis_rb.paradox.capacitor_empty",
                    "The Escape Capacitor needs %s time energy of tier %s", t.capacitorEnergy(), t.capacitorTier())
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        pilot.serverLevel().playSound(null, pilot.blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, 1.0F, 1.6F);
        pilot.sendSystemMessage(Component.translatableWithFallback("tardis_rb.paradox.capacitor",
                "The Escape Capacitor discharges: the time rotor leaps to speed").withStyle(ChatFormatting.AQUA));
        return true;
    }
}
