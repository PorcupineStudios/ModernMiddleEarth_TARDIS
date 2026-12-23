package com.porcupinestudios.stormlight.radiant;

import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * A player's bond, as the rest of the mod reads it. Everything taking a {@link Player} works on both sides (clients get
 * the synced {@link RadiantView}); what changes something takes a {@link ServerPlayer}.
 *
 * <p>A Surge asks {@link #surge}: it covers full Radiants and squires borrowing a weaker form, and is empty when
 * lapses have dimmed the Ideal that gave it.
 */
public final class Radiant {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, StormlightArchive.MOD_ID);

    static final Supplier<AttachmentType<RadiantData>> DATA = ATTACHMENTS.register("radiant",
            () -> AttachmentType.builder(() -> new RadiantData()).serialize(RadiantData.CODEC).copyOnDeath().build());
    static final Supplier<AttachmentType<RadiantView>> VIEW = ATTACHMENTS.register("radiant_view",
            () -> AttachmentType.builder(() -> RadiantView.NONE).sync(RadiantView.STREAM_CODEC).build());

    /**
     * A Surge a player may use now.
     *
     * @param order whose way of using it: their own order, or for a squire their Radiant's
     * @param ideal the Ideal it is used at, after lapses; for a squire their Radiant's
     * @param lesser whether it is a squire's weaker form
     */
    public record SurgeAccess(ResourceLocation order, int ideal, boolean lesser) {}

    private Radiant() {}

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        RadiantConditions.register(modBus);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new RadiantDefs.Loader()));
        Bond.register();
        Deeds.register(modBus);
        Stormlight.register();
        Blade.register(modBus);
        Plate.register();
        RadiantNet.register(modBus);
    }

    public static RadiantView view(Player player) {
        return player.hasData(VIEW) ? player.getData(VIEW) : RadiantView.NONE;
    }

    /** The saved bond (server only). */
    public static RadiantData data(ServerPlayer player) {
        return player.getData(DATA);
    }

    /** The order a player belongs to ({@code stormlight_archive:windrunner}...), or null without a bond. */
    @Nullable
    public static ResourceLocation order(Player player) {
        return view(player).order().orElse(null);
    }

    /** The highest Ideal whose gifts work now, 0 to 5: the sworn one, less what lapses have dimmed. */
    public static int ideal(Player player) {
        return view(player).ideal();
    }

    /** The highest Ideal sworn, 0 to 5, lapses or not. */
    public static int swornIdeal(Player player) {
        return view(player).sworn();
    }

    /** Whether an unlock ({@code shardblade}, {@code shardplate}, {@code squires}, a Surge...) works for them now. */
    public static boolean unlocked(Player player, String unlock) {
        return view(player).unlocks().contains(unlock);
    }

    /** Whether and how a player may use a Surge now ({@code adhesion}, {@code gravitation}...). */
    public static Optional<SurgeAccess> surge(Player player, String surge) {
        RadiantView v = view(player);
        if (v.order().isPresent() && v.unlocks().contains(surge)) {
            return Optional.of(new SurgeAccess(v.order().get(), v.ideal(), false));
        }
        if (v.lender().isPresent() && v.lent().contains(surge)) {
            return Optional.of(new SurgeAccess(v.lender().get(), v.lenderIdeal(), true));
        }
        return Optional.empty();
    }

    /** The kind of spren they are bonded to, or null. */
    @Nullable
    public static ResourceLocation spren(Player player) {
        return view(player).spren().orElse(null);
    }

    /** The kind of spren now showing interest in them ({@link Bond#accept}), or null. */
    @Nullable
    public static ResourceLocation courting(Player player) {
        return view(player).courting().orElse(null);
    }

    /** The kinds of spren they have made deadeyes of, oldest first. */
    public static List<ResourceLocation> brokenBonds(Player player) {
        return view(player).broken();
    }

    /** The Stormlight they hold. */
    public static float stormlight(Player player) {
        return view(player).stormlight();
    }

    /** The most Stormlight they can hold: 0 until the First Ideal (or while squire to someone near). */
    public static float capacity(Player player) {
        return view(player).capacity();
    }

    /** Pays Stormlight; false, and nothing spent, when they hold less. Creative players never pay. */
    public static boolean spend(ServerPlayer player, double amount) {
        if (amount <= 0 || player.isCreative()) {
            return true;
        }
        RadiantData d = data(player);
        if (d.stormlight < amount) {
            return false;
        }
        d.stormlight -= (float) amount;
        Bond.refresh(player);
        return true;
    }

    /** Fills them with Stormlight, up to what they can hold; how much went in. */
    public static float add(ServerPlayer player, double amount) {
        RadiantData d = data(player);
        float in = (float) Math.clamp(amount, 0, Math.max(0, capacity(player) - d.stormlight));
        if (in > 0) {
            d.stormlight += in;
            Bond.refresh(player);
        }
        return in;
    }

    /**
     * Tell the oaths a player is destroying a block without breaking it by hand (a Surge), before it goes: harm near
     * people's homes is theirs to put right.
     */
    public static void destroyed(ServerPlayer player, BlockPos pos, BlockState state) {
        Deeds.destroyed(player, pos, state);
    }
}
