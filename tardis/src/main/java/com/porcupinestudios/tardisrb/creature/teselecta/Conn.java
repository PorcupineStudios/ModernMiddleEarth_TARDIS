package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The captain's chair before there is a full crew: the captain stays on the bridge and calls the orders, and whoever
 * holds a post carries them out. What nobody holds must still be worked at its panel. With all of
 * {@link #BODY} manned the chair makes captain and machine one instead ({@link Fleet#takeHelm}).
 */
final class Conn {
    /** What it takes to move as one body. */
    static final List<String> BODY = List.of(TeselectaTuning.Post.LEGS, TeselectaTuning.Post.NECK,
            TeselectaTuning.Post.HANDS);
    /** Player to the ship whose chair they are in. */
    private static final Map<UUID, UUID> SEATED = new HashMap<>();

    private Conn() {}

    /** Bit i: {@link #BODY}'s i-th is manned. */
    static int manned(Fleet.Vessel v) {
        int mask = 0;
        for (int i = 0; i < BODY.size(); i++) {
            mask |= v.gives(BODY.get(i)) > 0 ? 1 << i : 0;
        }
        return mask;
    }

    static boolean whole(Fleet.Vessel v) {
        return manned(v) == (1 << BODY.size()) - 1;
    }

    /** What is missing, in words. */
    static Component missing(Fleet.Vessel v) {
        var out = Component.empty();
        for (int i = 0; i < BODY.size(); i++) {
            if ((manned(v) & 1 << i) == 0) {
                if (!out.getSiblings().isEmpty()) {
                    out.append(", ");
                }
                out.append(Component.translatable("teselecta.part." + BODY.get(i)));
            }
        }
        return out;
    }

    static boolean seated(ServerPlayer p) {
        return SEATED.containsKey(p.getUUID());
    }

    static void sit(ServerPlayer p, Fleet.Vessel v, Teselecta m) {
        Vec3 at = place(v);
        p.teleportTo(p.serverLevel(), at.x, at.y, at.z, 180, 0);
        SEATED.put(p.getUUID(), v.id());
        m.controls().engage(p);
        PacketDistributor.sendToPlayer(p, new TeselectaNet.Chair(true, manned(v)));
        p.displayClientMessage(Component.translatable("teselecta.conn", missing(v)), true);
    }

    /** In front of the chair. */
    private static Vec3 place(Fleet.Vessel v) {
        return Vec3.atBottomCenterOf(v.corner().offset(TeselectaTuning.get().inside().helm()).north(2));
    }

    static void rise(ServerPlayer p) {
        if (SEATED.remove(p.getUUID()) != null && p.connection != null && !p.hasDisconnected()) {
            PacketDistributor.sendToPlayer(p, new TeselectaNet.Chair(false, 0));
        }
    }

    /** One tick of the captain's orders. */
    static void orders(ServerPlayer p, TeselectaNet.Drive d) {
        UUID ship = SEATED.get(p.getUUID());
        if (ship == null) {
            return;
        }
        Fleet.Vessel v = Fleet.at(p.level(), p.blockPosition()).filter(x -> x.id().equals(ship)).orElse(null);
        Teselecta m = v == null ? null : v.machine(p.server).orElse(null);
        if (d.leave() || m == null || m.offline() || m.isVehicle() || !(p.isCreative() || v.allows(p.getUUID()))
                || p.position().distanceTo(place(v)) > 1.5) {
            rise(p);
            return;
        }
        Controls c = m.controls();
        c.engage(p);
        boolean legs = v.gives(TeselectaTuning.Post.LEGS) > 0;
        if (legs) {
            c.drive(Mth.sign(d.ahead()), Mth.clamp(d.turn(), -1, 1), d.jump(), d.run());
        }
        if (v.gives(TeselectaTuning.Post.NECK) > 0 && d.looking() && Float.isFinite(d.yaw())
                && Float.isFinite(d.pitch())) {
            // the bridge faces north: a glance off that turns the head, further is faster
            float off = Mth.wrapDegrees(d.yaw() - 180);
            float by = Math.abs(off) < 10 ? 0 : (off - Math.copySign(10, off)) * 0.12F;
            c.gaze(Mth.clamp(by, -6, 6), Mth.clamp(d.pitch(), -80, 80), legs);
        }
        if (v.gives(TeselectaTuning.Post.HANDS) > 0) {
            if (d.use()) {
                c.use(p);
            }
            if (d.hit()) {
                c.hit(p);
            } else if (d.letGo()) {
                c.stopBreaking();
            }
        }
    }

    static void forgetRun() {
        SEATED.clear();
    }

    static void forget(UUID player) {
        SEATED.remove(player);
    }

    /** Tells whoever is in the chair that the crew changed. */
    static void crewChanged(net.minecraft.server.MinecraftServer server, Fleet.Vessel v) {
        SEATED.forEach((player, ship) -> {
            ServerPlayer p = ship.equals(v.id()) ? server.getPlayerList().getPlayer(player) : null;
            if (p != null) {
                PacketDistributor.sendToPlayer(p, new TeselectaNet.Chair(true, manned(v)));
            }
        });
    }
}
