package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.net.RRNet;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.world.PlaqueBlock;
import com.porcupinestudios.ringrealms.world.PlaqueItem;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Planned plaques (plan {@code ring-realms-ux.md}, slice 3): a plaque hung with a planned type it doesn't meet yet is
 * kept in {@link Colony#planned} and registers itself the moment it does: when a block changes near it (measured
 * {@code buildings.remeasure_ticks} later, like a registered building), and at the slow recheck. While a player holds a
 * planned plaque, its requirements where they stand are sent to them every second ({@code RRNet.PlanHudPayload}),
 * with red sparks at any gap.
 */
public final class Planning {
    private record Key(UUID colony, BlockPos plaque) {}

    private static final Map<Key, Long> DUE = new HashMap<>();
    /** How far from a planned plaque a changed block may be and still count: a room's widest span, and a little. */
    private static final int REACH = com.porcupinestudios.ringrealms.world.RoomScan.MAX_SPAN + 2;

    private Planning() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((BlockEvent.NeighborNotifyEvent e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                changed(level, e.getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> DUE.clear());
    }

    /**
     * A plaque was hung with a planned type: registered at once if it fits, else kept as planned. Returns the message
     * for the player.
     */
    public static Component hang(ServerLevel level, Colony colony, BlockPos plaque, String key) {
        Places.Outcome o = Places.choose(level, colony, plaque, key);
        if (o.ok()) {
            Assign.homes(colony);
            Assign.jobs(colony);
            return o.message();
        }
        Optional<BuildingTypes.Choice> c = choice(level, colony, plaque, key);
        if (c.isPresent() && !c.get().available()) {
            return c.get().lock(); // locked since it was planned: not kept
        }
        colony.planned.put(plaque.immutable(), key);
        String name = c.map(BuildingTypes.Choice::name).orElse(key);
        return Component.translatable("ringrealms.plan.hung", name,
                c.map(BuildingTypes::firstFix).orElse(Component.empty()));
    }

    /** Plans an unregistered plaque that hangs already (its screen's "Plan" button). */
    public static String plan(ServerLevel level, Colony colony, BlockPos plaque, String key) {
        if (Places.placeId(colony, plaque).isPresent()) {
            return "This building is registered already.";
        }
        Optional<BuildingTypes.Choice> c = choice(level, colony, plaque, key);
        if (c.isEmpty()) {
            return "No such building type.";
        }
        if (!c.get().available()) {
            return c.get().lock().getString();
        }
        if (c.get().fits()) {
            Places.Outcome o = Places.choose(level, colony, plaque, key);
            if (o.ok()) {
                Assign.homes(colony);
                Assign.jobs(colony);
                return null;
            }
            return o.message().getString();
        }
        colony.planned.put(plaque.immutable(), key);
        return null;
    }

    /** The type measured at a plaque (or wherever a player stands). */
    public static Optional<BuildingTypes.Choice> choice(ServerLevel level, Colony colony, BlockPos at, String key) {
        boolean room = key.startsWith("room:");
        var site = room ? null : Defs.SITES.entries().get(net.minecraft.resources.ResourceLocation.tryParse(
                key.substring(Math.min(5, key.length()))));
        return BuildingTypes.choice(colony, key, room ? Places.scanRoom(level, at) : null,
                room ? null : Places.scanSite(level, at, site));
    }

    /**
     * Tries a planned plaque: registered if it fits now (true). A plaque that is gone, or registered some other way,
     * stops being planned.
     */
    public static boolean attempt(ServerLevel level, Colony colony, BlockPos plaque) {
        String key = colony.planned.get(plaque);
        if (key == null) {
            return false;
        }
        if (!level.isLoaded(plaque)) {
            return false;
        }
        if (!(level.getBlockState(plaque).getBlock() instanceof PlaqueBlock)
                || Places.placeId(colony, plaque).isPresent()) {
            colony.planned.remove(plaque);
            return false;
        }
        Places.Outcome o = Places.choose(level, colony, plaque, key);
        if (!o.ok()) {
            return false;
        }
        colony.planned.remove(plaque);
        Assign.homes(colony);
        Assign.jobs(colony);
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(colony.charter.owner());
        if (owner != null) {
            owner.displayClientMessage(Component.translatable("ringrealms.plan.ready", o.message(),
                    plaque.getX(), plaque.getY(), plaque.getZ()), false);
        }
        return true;
    }

    /** Every planned plaque of a colony that is loaded (the slow recheck). */
    public static void attemptAll(ServerLevel level, Colony colony) {
        for (BlockPos p : new java.util.ArrayList<>(colony.planned.keySet())) {
            attempt(level, colony, p);
        }
    }

    private static void changed(ServerLevel level, BlockPos pos) {
        Colonies all = Colonies.get(level.getServer());
        long now = level.getServer().overworld().getGameTime();
        int wait = Math.max(1, Defs.settings().buildings().remeasureTicks());
        for (Colony c : all.all()) {
            if (c.planned.isEmpty() || !c.charter.dimension().equals(level.dimension())) {
                continue;
            }
            for (BlockPos p : c.planned.keySet()) {
                if (p.distManhattan(pos) <= REACH * 2 && Math.abs(p.getX() - pos.getX()) <= REACH
                        && Math.abs(p.getZ() - pos.getZ()) <= REACH) {
                    DUE.putIfAbsent(new Key(c.id(), p), now + wait);
                }
            }
        }
    }

    private static void tick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        if (!DUE.isEmpty()) {
            Colonies all = Colonies.get(server);
            boolean any = false;
            for (Iterator<Map.Entry<Key, Long>> it = DUE.entrySet().iterator(); it.hasNext();) {
                Map.Entry<Key, Long> e = it.next();
                if (e.getValue() > now) {
                    continue;
                }
                it.remove();
                Colony c = all.get(e.getKey().colony()).orElse(null);
                ServerLevel level = c == null ? null : server.getLevel(c.charter.dimension());
                if (level != null && c.planned.containsKey(e.getKey().plaque())) {
                    attempt(level, c, e.getKey().plaque());
                    any = true;
                }
            }
            if (any) {
                all.setDirty();
            }
        }
        if (now % 20 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                hud(p, now);
            }
        }
    }

    /** The planned plaque a player holds (main hand first), or null. */
    public static PlaqueItem.Planned held(ServerPlayer p) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack s = p.getItemInHand(hand);
            if (s.getItem() instanceof PlaqueItem) {
                PlaqueItem.Planned pl = s.get(RRContent.PLANNED.get());
                if (pl != null) {
                    return pl;
                }
            }
        }
        return null;
    }

    /** Sends a player holding a planned plaque what its type needs where they stand. */
    static void hud(ServerPlayer p, long now) {
        PlaqueItem.Planned pl = held(p);
        if (pl == null) {
            return;
        }
        Optional<Colony> colony = ColonyAccess.which(p.getServer(), p.level().dimension(), p.blockPosition(),
                p.getUUID()).filter(c -> RRNet.mayManage(p, c) && c.charter.dimension().equals(p.level().dimension())
                        && c.hall().distSqr(p.blockPosition()) <= sq(Defs.settings().sim().colonyRadius()));
        if (colony.isEmpty()) {
            RRNet.planHud(p, pl.name(), java.util.List.of(), Component.translatable("ringrealms.plan.outside"));
            return;
        }
        Optional<BuildingTypes.Choice> c = choice(p.serverLevel(), colony.get(), p.blockPosition(), pl.key());
        if (c.isEmpty()) {
            return;
        }
        RRNet.planHud(p, c.get().name(), c.get().reqs(), c.get().lock());
        c.get().reqs().forEach(r -> r.at().ifPresent(at -> RRNet.sparks(p, at)));
    }

    private static double sq(int r) {
        return (double) r * r;
    }
}
