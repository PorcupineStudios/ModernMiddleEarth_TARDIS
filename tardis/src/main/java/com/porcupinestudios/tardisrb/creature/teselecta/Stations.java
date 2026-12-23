package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Who works what on a bridge. A player takes one {@link Part} at its panel and their keys work that and nothing else,
 * so flying her well takes several people, or one who runs. The captain's chair works nothing by itself: from it the
 * captain picks one part at a time and whoever of the crew holds that post does as told. Server side only.
 */
final class Stations {
    /** @param chair in the captain's chair, giving orders about {@code part}, instead of at its panel */
    private record Seat(UUID ship, Part part, boolean chair, Vec3 place, BlockPos panel) {}

    private static final int DIALS_EVERY = 3;
    private static final Map<UUID, Seat> SEATED = new HashMap<>();
    /** The legs' levers left locked on by whoever walked off, by ship. */
    private static final Map<UUID, BlockPos> LOCKED = new HashMap<>();

    private Stations() {}

    // ---- who is where

    static boolean seated(ServerPlayer p) {
        return SEATED.containsKey(p.getUUID());
    }

    /** The part the orders of {@code p} go to, or null. */
    @Nullable
    static Part part(ServerPlayer p) {
        Seat s = SEATED.get(p.getUUID());
        return s == null ? null : s.part;
    }

    /** The player at the panel of {@code part}, or null. */
    @Nullable
    static ServerPlayer at(MinecraftServer server, Fleet.Vessel v, Part part) {
        for (Map.Entry<UUID, Seat> e : SEATED.entrySet()) {
            Seat s = e.getValue();
            if (!s.chair && s.part == part && s.ship.equals(v.id())) {
                return server.getPlayerList().getPlayer(e.getKey());
            }
        }
        return null;
    }

    /** Whether orders of {@code p} about {@code part} are carried out: at its panel, or by the crew at their word. */
    static boolean commands(ServerPlayer p, Fleet.Vessel v, Part part) {
        Seat s = SEATED.get(p.getUUID());
        if (s == null || s.part != part || !s.ship.equals(v.id())) {
            return false;
        }
        return !s.chair || at(p.server, v, part) == null && (p.isCreative() || v.gives(part.id()) > 0);
    }

    /** Whether someone else has {@code part}, and says so. */
    static boolean taken(ServerPlayer p, Fleet.Vessel v, Part part) {
        ServerPlayer other = at(p.server, v, part);
        if (other == null || other == p) {
            return false;
        }
        p.displayClientMessage(Component.translatable("teselecta.station_taken", other.getDisplayName(), part.title()),
                true);
        return true;
    }

    // ---- taking and leaving

    /** Puts {@code p} at the panel at {@code pos}. */
    static void take(ServerPlayer p, Fleet.Vessel v, Part part, BlockPos pos, Direction front) {
        if (!taken(p, v, part)) {
            put(p, v, new Seat(v.id(), part, false, Vec3.atBottomCenterOf(pos.relative(front)), pos.immutable()),
                    front.getOpposite().toYRot());
        }
    }

    /** Into the captain's chair, first with the legs. */
    static void sit(ServerPlayer p, Fleet.Vessel v) {
        for (Map.Entry<UUID, Seat> e : SEATED.entrySet()) {
            if (e.getValue().chair && e.getValue().ship.equals(v.id()) && !e.getKey().equals(p.getUUID())) {
                p.displayClientMessage(Component.translatable("teselecta.helm_taken"), true);
                return;
            }
        }
        BlockPos chair = v.corner().offset(TeselectaTuning.get().inside().helm());
        put(p, v, new Seat(v.id(), Part.LEGS, true, Vec3.atBottomCenterOf(chair.north()), chair), 180);
    }

    private static void put(ServerPlayer p, Fleet.Vessel v, Seat seat, float yaw) {
        Teselecta m = v.machine(p.server).orElse(null);
        if (m == null || m.offline()) {
            p.displayClientMessage(Component.translatable("teselecta.helm_dead"), true);
            return;
        }
        Seat had = SEATED.put(p.getUUID(), seat);
        if (had != null) {
            let(p.server, had);
        }
        p.teleportTo(p.serverLevel(), seat.place.x, seat.place.y, seat.place.z, yaw, -14);
        m.controls().engage(p);
        changed(p.server, v);
    }

    static void rise(ServerPlayer p) {
        Seat s = SEATED.remove(p.getUUID());
        if (s == null) {
            return;
        }
        let(p.server, s);
        if (p.connection != null && !p.hasDisconnected()) {
            PacketDistributor.sendToPlayer(p, TeselectaNet.Bridge.OFF);
        }
        Fleet.Vessel v = Fleet.get(p.server).byId(s.ship);
        if (v != null) {
            changed(p.server, v);
        }
    }

    /** What stops with nobody's hand on it. The legs' lever stays in its notch, if it was put there. */
    private static void let(MinecraftServer server, Seat s) {
        Fleet.Vessel v = Fleet.get(server).byId(s.ship);
        Teselecta m = v == null ? null : v.machine(server).orElse(null);
        if (m != null && s.part == Part.LEFT_HAND) {
            m.controls().stopBreaking();
        }
        if (s.chair || !(server.getLevel(Fleet.DIMENSION) instanceof ServerLevel level)) {
            return;
        }
        if (m != null && s.part == Part.LEGS && m.controls().dials().latched()) {
            LOCKED.put(s.ship, s.panel);
        } else {
            PanelBlock.pose(level, s.panel, 0);
        }
    }

    /** Levers nobody holds drop back once the machine has stopped by itself. */
    private static void release(MinecraftServer server) {
        LOCKED.entrySet().removeIf(e -> {
            Fleet.Vessel v = Fleet.get(server).byId(e.getKey());
            Teselecta m = v == null ? null : v.machine(server).orElse(null);
            if (m != null && m.controls().dials().latched()) {
                return false;
            }
            if (server.getLevel(Fleet.DIMENSION) instanceof ServerLevel level && level.isLoaded(e.getValue())
                    && (v == null || at(server, v, Part.LEGS) == null)) {
                PanelBlock.pose(level, e.getValue(), 0);
            }
            return true;
        });
    }

    static void forgetRun() {
        LOCKED.clear();
        SEATED.clear();
    }

    // ---- orders

    /** One tick of the keys of somebody at a station or in the chair. */
    static void orders(ServerPlayer p, TeselectaNet.Drive d) {
        Seat s = SEATED.get(p.getUUID());
        Fleet.Vessel v = s == null ? null : Fleet.get(p.server).byId(s.ship);
        if (v == null) {
            return;
        }
        if (d.leave()) {
            rise(p);
            return;
        }
        if (s.chair && d.part() >= 0 && Part.at(d.part()) != s.part) {
            let(p.server, s);
            s = new Seat(s.ship, Part.at(d.part()), true, s.place, s.panel);
            SEATED.put(p.getUUID(), s);
            changed(p.server, v);
            return;
        }
        Teselecta m = v.machine(p.server).orElse(null);
        if (m == null || m.offline() || !commands(p, v, s.part)) {
            return;
        }
        Controls c = m.controls();
        c.engage(p);
        int x = Integer.signum(d.right());
        int y = Integer.signum(d.ahead());
        int pose = 0;
        switch (s.part) {
            case LEGS -> {
                c.drive(y, x, d.jump(), d.run());
                if (d.leftClick()) {
                    c.latch();
                }
                pose = c.walking() ? c.backing() ? 2 : 1 : 0;
            }
            case NECK -> {
                c.crank(x, y);
                if (d.jump()) {
                    c.level();
                }
                pose = x < 0 ? 1 : x > 0 ? 2 : 0;
            }
            case LEFT_HAND -> {
                if (d.left()) {
                    c.hit(p, d.leftClick());
                } else {
                    c.stopBreaking();
                }
                pose = d.left() ? 1 : 0;
            }
            case RIGHT_HAND -> {
                if (d.rightClick()) {
                    c.use(p);
                }
                pose = d.rightClick() ? 1 : m.swinging ? 1 : 0;
            }
            case SYSTEMS -> pose = m.scanTarget() != null || m.beamTarget() != null ? 1 : 0;
        }
        if (!s.chair) {
            PanelBlock.pose(p.serverLevel(), s.panel, pose);
        }
    }

    // ---- telling them

    static void tick(MinecraftServer server) {
        if (!LOCKED.isEmpty() && server.getTickCount() % 10 == 0) {
            release(server);
        }
        for (UUID id : List.copyOf(SEATED.keySet())) {
            Seat s = SEATED.get(id);
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (s == null) {
                continue;
            }
            if (p == null) {
                SEATED.remove(id);
                let(server, s);
                continue;
            }
            Fleet.Vessel v = Fleet.at(p.level(), p.blockPosition()).filter(x -> x.id().equals(s.ship)).orElse(null);
            Teselecta m = v == null ? null : v.machine(server).orElse(null);
            if (m == null || m.offline() || !p.isAlive() || !(p.isCreative() || v.allows(id))
                    || p.position().distanceTo(s.place) > 1.6) {
                rise(p);
            } else if (server.getTickCount() % DIALS_EVERY == 0) {
                PacketDistributor.sendToPlayer(p, m.controls().dials());
            }
        }
    }

    /** Tells everyone at a station of {@code v} who holds what. */
    static void changed(MinecraftServer server, Fleet.Vessel v) {
        SEATED.forEach((id, s) -> {
            ServerPlayer p = s.ship.equals(v.id()) ? server.getPlayerList().getPlayer(id) : null;
            if (p != null) {
                PacketDistributor.sendToPlayer(p, new TeselectaNet.Bridge(true, s.chair, s.part, holders(p, v)));
            }
        });
    }

    /** For each part who has it: a player's name, the crew post that does, or nothing. */
    private static List<Component> holders(ServerPlayer p, Fleet.Vessel v) {
        List<Component> out = new ArrayList<>();
        for (Part part : Part.values()) {
            ServerPlayer there = at(p.server, v, part);
            if (there != null) {
                out.add(there.getDisplayName());
                continue;
            }
            out.add(TeselectaTuning.get().crew().posts().stream()
                    .filter(x -> x.gives().getOrDefault(part.id(), 0.0) > 0 && v.crew().containsKey(x.id()))
                    .findFirst().map(TeselectaTuning.Post::title).orElse(Component.empty()));
        }
        return out;
    }

    /** Whether a player has taken over what {@code post} works, so that its officer stands back. */
    static boolean relieved(MinecraftServer server, Fleet.Vessel v, TeselectaTuning.Post post) {
        for (Seat s : SEATED.values()) {
            if (!s.chair && s.ship.equals(v.id()) && post.gives().containsKey(s.part.id())) {
                return true;
            }
        }
        return false;
    }
}
