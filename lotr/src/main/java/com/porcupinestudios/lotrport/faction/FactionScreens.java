package com.porcupinestudios.lotrport.faction;

import com.porcupinestudios.lotrport.net.FactionNet;
import com.porcupinestudios.lotrport.player.PlayerLotrData;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The server side of LOTR's Factions screen (LOTRGuiFactions): builds what it shows of each faction the alignment bar
 * can show ({@link AlignmentHud#shown(MinecraftServer)}), and carries out the player's choices from it.
 */
public final class FactionScreens {
    private FactionScreens() {}

    /** Sends the screen's view; {@code first} is the faction to show first ("" = the watched one). */
    public static void send(ServerPlayer player, String first, boolean open) {
        FactionNet.View view = view(player, first, open);
        if (player.connection != null && player.connection.hasChannel(view)) {
            PacketDistributor.sendToPlayer(player, view);
        }
    }

    public static FactionNet.View view(ServerPlayer player, String first, boolean open) {
        MinecraftServer server = player.server;
        PlayerLotrData data = player.getData(LotrRegistries.PLAYER_DATA);
        List<Faction> shown = AlignmentHud.shown(server);
        List<FactionNet.Entry> entries = new ArrayList<>();
        for (Faction f : shown) {
            entries.add(entry(player, data, f, shown));
        }
        String watched = AlignmentHud.watched(player).map(f -> f.id().toString()).orElse("");
        String start = shown.stream().anyMatch(f -> f.id().toString().equals(first)) ? first : watched;
        PlayerLotrData.Pledging p = data.pledging();
        long left = p.cooldownLeft(Pledges.now(server));
        Component broken = left > 0 ? p.broken().flatMap(id -> Factions.get(server, id)).map(Faction::name)
                .orElse(Component.translatableWithFallback("ui.lotr_port.factions.pledge_unknown", "a faction"))
                : Component.empty();
        return new FactionNet.View(open, start, watched, entries, data.pledge().map(Object::toString).orElse(""),
                left, p.cooldownLength(), broken);
    }

    private static FactionNet.Entry entry(ServerPlayer player, PlayerLotrData data, Faction f, List<Faction> shown) {
        MinecraftServer server = player.server;
        FactionDef def = Factions.definitions().get(f.id());
        Optional<FactionDef.MapArea> map = def == null ? Optional.empty() : def.map();
        List<List<String>> relations = new ArrayList<>();
        for (String rel : FactionNet.Entry.RELATIONS) {
            Relation want = Relation.byName(rel);
            List<String> ids = new ArrayList<>();
            for (Faction other : shown) {
                if (!other.id().equals(f.id()) && Factions.relation(server, f.id(), other.id()) == want) {
                    ids.add(other.id().toString());
                }
            }
            relations.add(ids);
        }
        List<String> preventing = Pledges.preventing(player, f.id()).stream().map(x -> x.id().toString()).toList();
        FactionInfluence.Reach reach = FactionInfluence.reach(player, f.id());
        float fade = reach == FactionInfluence.Reach.NONE ? FactionInfluence.rangeStrength(player, f.id()) : 0f;
        return new FactionNet.Entry(f.id().toString(), f.name(), f.color(), AlignmentHud.region(f),
                f.fixedAlignment().orElse(data.alignment(f.id())), AlignmentHud.ranks(f),
                f.pledgeAlignment().orElse(Float.NaN),
                map.map(m -> (int) m.x()).orElse(0), map.map(m -> (int) m.z()).orElse(0),
                map.map(FactionDef.MapArea::radius).orElse(0), def != null && def.approvesWarCrimes(), relations,
                data.stats(f.id()), preventing, Pledges.enemyLimited(player, f.id()), reach.ordinal(), fade,
                f.influenceRange() * com.porcupinestudios.lotrport.world.map.MiddleEarthMap.get().blocksPerPixel());
    }

    /** The screen's faction becomes the watched one (LOTR's setViewingFaction from the screen). */
    public static void watch(ServerPlayer player, String faction) {
        ResourceLocation id = ResourceLocation.tryParse(faction);
        if (id != null && Factions.get(player.server, id).filter(AlignmentHud::shown).isPresent()) {
            player.setData(LotrRegistries.VIEW_FACTION, id.toString());
            AlignmentHud.update(player);
        }
    }

    /** Pledges to {@code faction}, or breaks the pledge for "", then refreshes the screen. */
    public static void pledge(ServerPlayer player, String faction) {
        if (faction.isEmpty()) {
            Pledges.unpledge(player);
        } else {
            ResourceLocation id = ResourceLocation.tryParse(faction);
            Pledges.Result result = id == null ? Pledges.Result.UNKNOWN_FACTION : Pledges.pledge(player, id);
            if (result == Pledges.Result.PLEDGED) {
                Factions.get(player.server, id).ifPresent(f -> player.sendSystemMessage(
                        Component.translatableWithFallback("chat.lotr_port.pledge", "You have pledged yourself to %s",
                                f.name())));
            } else {
                player.displayClientMessage(Component.translatableWithFallback(
                        "chat.lotr_port.pledge_failed." + result.name().toLowerCase(java.util.Locale.ROOT),
                        "You can't pledge to that faction now"), true);
            }
        }
        send(player, faction, false);
    }
}
