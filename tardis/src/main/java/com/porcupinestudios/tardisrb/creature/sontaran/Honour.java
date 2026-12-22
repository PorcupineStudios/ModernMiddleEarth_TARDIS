package com.porcupinestudios.tardisrb.creature.sontaran;

import com.mojang.serialization.Codec;
import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** A player's standing with the Sontaran Empire: one number, kept through death. */
public final class Honour {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(
            NeoForgeRegistries.ATTACHMENT_TYPES, TardisRB.MOD_ID);
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Integer>> STANDING = ATTACHMENTS.register(
            "sontaran_honour", () -> AttachmentType.builder(() -> 0).serialize(Codec.INT).copyOnDeath().build());

    private Honour() {}

    static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    public static int of(Player player) {
        return player.getData(STANDING);
    }

    /** Whether squads leave this player be, and salute, until struck. */
    public static boolean respected(Player player) {
        return of(player) >= SontaranData.settings().honour().respectedAt();
    }

    public static void set(Player player, int value) {
        var rules = SontaranData.settings().honour();
        player.setData(STANDING, Mth.clamp(value, rules.least(), rules.most()));
    }

    /** Changes it and tells the player, with a word more when it crosses into or out of respect. */
    public static void add(Player player, int change) {
        if (change == 0) {
            return;
        }
        boolean before = respected(player);
        int old = of(player);
        set(player, old + change);
        int now = of(player);
        if (now == old) {
            return;
        }
        player.displayClientMessage(Component.translatable(change > 0 ? "tardis_rb.sontaran.honour.up"
                : "tardis_rb.sontaran.honour.down", now).withStyle(change > 0 ? ChatFormatting.GOLD
                        : ChatFormatting.RED), true);
        if (before != respected(player)) {
            player.sendSystemMessage(Component.translatable(before ? "tardis_rb.sontaran.honour.lost"
                    : "tardis_rb.sontaran.honour.won").withStyle(before ? ChatFormatting.RED : ChatFormatting.GOLD));
        }
    }
}
