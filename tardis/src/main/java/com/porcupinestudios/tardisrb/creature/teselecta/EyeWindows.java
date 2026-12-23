package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import qouteall.imm_ptl.core.api.PortalAPI;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.imm_ptl.core.portal.animation.DefaultPortalAnimation;
import qouteall.imm_ptl.core.portal.animation.TimingFunction;
import qouteall.q_misc_util.my_util.DQuaternion;

/**
 * The bridge's windows are the machine's eyes: a portal in each, looking out of its head, turning with it, and scaled
 * so the world outside is as big as it is to somebody a few millimetres tall. Up only while someone is aboard; they
 * can't be walked or clicked through. Not saved: a leftover one is dropped when its chunk loads.
 */
public final class EyeWindows {
    static final String TAG = "tardis_rb:teselecta_eye";
    private static final Map<UUID, List<Portal>> OPEN = new HashMap<>();

    private EyeWindows() {}

    /** What marks a window as an eye of {@code machine}; both sides. */
    static String tag(UUID machine) {
        return TAG + ":" + machine;
    }

    static boolean eye(Portal p) {
        return p.portalTag != null && p.portalTag.startsWith(TAG);
    }

    /** Whether {@code p} looks out of the head of {@code machine}; both sides. */
    public static boolean of(Portal p, Entity machine) {
        return tag(machine.getUUID()).equals(p.portalTag);
    }

    /** Whether a portal is one of ours put up in this run. */
    static boolean ours(Portal p) {
        return OPEN.values().stream().anyMatch(l -> l.contains(p));
    }

    static void tick(ServerLevel inside, Fleet.Vessel v) {
        Optional<Teselecta> machine = v.machine(inside.getServer());
        TeselectaTuning.Eyes t = TeselectaTuning.get().inside().eyes();
        if (machine.isEmpty() || machine.get().offline() || t.windows().isEmpty()) {
            close(inside, v.id());
            return;
        }
        Teselecta m = machine.get();
        List<Portal> portals = OPEN.get(v.id());
        ResourceKey<Level> world = m.level().dimension();
        if (portals != null && (portals.isEmpty() || portals.stream().anyMatch(p -> p.isRemoved())
                || !portals.getFirst().getDestDim().equals(world))) {
            close(inside, v.id());
            portals = null;
        }
        boolean fresh = portals == null;
        if (fresh) {
            portals = new ArrayList<>();
        }
        Vec3 middle = Vec3.ZERO;
        for (List<Double> w : t.windows()) {
            middle = middle.add(point(w).scale(1.0 / t.windows().size()));
        }
        // the bridge faces north (-z); turn that to the way the head looks
        DQuaternion turn = DQuaternion.rotationByRadians(new Vec3(0, 1, 0), -Math.toRadians(m.getYHeadRot()) - Math.PI)
                .hamiltonProduct(DQuaternion.rotationByRadians(new Vec3(1, 0, 0), -Math.toRadians(m.getXRot() + t.tilt())));
        Vec3 look = turn.rotate(new Vec3(0, 0, -1));
        Vec3 eye = m.getEyePosition().add(look.scale(0.1));
        Vec3 corner = Vec3.atLowerCornerOf(v.corner());
        for (int i = 0; i < t.windows().size(); i++) {
            Vec3 window = point(t.windows().get(i));
            Vec3 dest = eye.add(turn.rotate(window.subtract(middle).scale(t.scale())));
            if (fresh) {
                Portal p = Portal.ENTITY_TYPE.create(inside);
                if (p == null) {
                    return;
                }
                p.setOriginPos(corner.add(window));
                p.setOrientationAndSize(new Vec3(1, 0, 0), new Vec3(0, 1, 0), t.width(), t.height());
                PortalAPI.setPortalTransformation(p, world, dest, turn, t.scale());
                p.portalTag = tag(m.getUUID());
                p.setTeleportable(false);
                p.setInteractable(false);
                p.setCrossPortalCollisionEnabled(false);
                DefaultPortalAnimation a = p.getDefaultAnimation();
                a.timingFunction = TimingFunction.linear;
                a.durationTicks = 2;
                portals.add(p);
            } else {
                Portal p = portals.get(i);
                if (p.getDestPos().distanceToSqr(dest) > 1.0E-6
                        || p.getRotationD().rotate(new Vec3(0, 0, -1)).dot(look) < 0.99999) {
                    p.setDestination(dest);
                    p.setRotationTransformation(turn);
                    p.reloadAndSyncToClient();
                }
            }
        }
        if (fresh) {
            OPEN.put(v.id(), portals);
            portals.forEach(PortalAPI::spawnServerEntity);
        }
    }

    private static Vec3 point(List<Double> p) {
        return p.size() < 3 ? Vec3.ZERO : new Vec3(p.get(0), p.get(1), p.get(2));
    }

    static void close(ServerLevel inside, UUID vessel) {
        List<Portal> portals = OPEN.remove(vessel);
        if (portals != null) {
            portals.forEach(p -> p.discard());
        }
    }

    static void forgetRun() {
        OPEN.clear();
    }
}
