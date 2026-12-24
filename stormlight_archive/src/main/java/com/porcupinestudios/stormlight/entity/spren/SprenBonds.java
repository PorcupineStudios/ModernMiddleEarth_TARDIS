package com.porcupinestudios.stormlight.entity.spren;

import com.porcupinestudios.stormlight.radiant.Bond;
import com.porcupinestudios.stormlight.radiant.Radiant;
import com.porcupinestudios.stormlight.radiant.RadiantEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * The spren of a player's oaths, in the flesh. {@link Radiant} says what the bond is; {@link #sync} makes the companions
 * match it: the spren courting them (seen by them alone), the one they are bonded to, and a deadeye for each they
 * killed. The same spren goes through all of it, keeping its name and look. Speaking to it welcomes it, or is the talk
 * the oath screen offers.
 */
public final class SprenBonds {
    private SprenBonds() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RadiantEvent e) -> {
            sync(e.player());
            SprenCompanions.tick(e.player());
        });
        NeoForge.EVENT_BUS.addListener(SprenBonds::onTalk);
    }

    private static void onTalk(SprenInteractEvent event) {
        ServerPlayer player = event.serverPlayer();
        RadiantSpren spren = event.spren();
        if (!spren.isOfBond() || !player.getUUID().equals(spren.companionId())) {
            return;
        }
        ResourceLocation kind = spren.kind().location();
        if (kind.equals(Radiant.spren(player))) {
            Bond.speak(player);
            event.setCanceled(true);
        } else if (kind.equals(Radiant.courting(player)) && Bond.accept(player)) {
            event.setCanceled(true);
        }
    }

    /** Has the player's bonded spren say something, if it is with them; false if it isn't. */
    public static boolean say(ServerPlayer player, Component line) {
        ResourceLocation kind = Radiant.spren(player);
        for (RadiantSpren s : SprenCompanions.of(player)) {
            if (s.isOfBond() && !s.isDeadeye() && s.kind().location().equals(kind) && s.level() == player.level()) {
                s.speak(player, line);
                return true;
            }
        }
        return false;
    }

    /**
     * Makes the player's companions match their bond. It compares instead of following events, so bonds made before, by
     * command, or changed without an event (a Blade laid down) come right too.
     */
    public static void sync(ServerPlayer player) {
        if (player instanceof FakePlayer || Radiant.order(player) != null && Radiant.spren(player) == null) {
            return; // the second: their order's data is missing for now, which is no reason to lose the spren
        }
        ResourceLocation living = Radiant.spren(player) != null ? Radiant.spren(player) : Radiant.courting(player);
        SprenKind alive = kind(living);
        boolean courting = Radiant.spren(player) == null;
        List<SprenKind> dead = new ArrayList<>(Radiant.brokenBonds(player).stream().map(SprenBonds::kind)
                .filter(Objects::nonNull).toList());
        boolean here = false;
        List<CompoundTag> others = new ArrayList<>();
        for (Tag t : SprenCompanions.records(player).copy()) {
            if (!(t instanceof CompoundTag record) || !record.getBoolean(RadiantSpren.BOND_KEY)) {
                continue;
            }
            if (record.getBoolean(RadiantSpren.DEADEYE_KEY)) {
                if (!dead.remove(kindOf(record))) {
                    SprenCompanions.release(player, record); // its Blade is laid down
                }
            } else if (!here && alive != null && kindOf(record) == alive) {
                here = true;
                SprenCompanions.change(player, record, false, courting);
            } else {
                others.add(record);
            }
        }
        for (CompoundTag record : others) {
            if (dead.remove(kindOf(record))) {
                SprenCompanions.change(player, record, true, false);
            } else {
                SprenCompanions.release(player, record);
            }
        }
        if (alive != null && !here) {
            SprenCompanions.create(player, alive, false, true, courting);
        }
        for (SprenKind kind : dead) {
            SprenCompanions.create(player, kind, true, true, false);
        }
    }

    @Nullable
    private static SprenKind kind(@Nullable ResourceLocation id) {
        return id == null ? null : SprenKind.byId(id.getPath());
    }

    @Nullable
    private static SprenKind kindOf(CompoundTag record) {
        return kind(ResourceLocation.tryParse(record.getString("id")));
    }
}
