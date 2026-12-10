package com.porcupinestudios.stormlight.compat.dh;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.client.HighstormSky;
import com.porcupinestudios.stormlight.client.highstorm.HighstormLook;
import com.porcupinestudios.stormlight.world.Realms;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/** The calls into Distant Horizons' API; loaded only when DH is ({@link DhHighstorm}). */
final class DhWall {
    private static final double SEGMENT = 64;
    private static IDhApiRenderableBoxGroup group;
    private static IDhApiLevelWrapper groupLevel;
    private static double builtZ = Double.NaN;
    private static boolean failed;

    private DhWall() {}

    static void tick() {
        if (failed) {
            return;
        }
        try {
            update();
        } catch (RuntimeException | LinkageError e) {
            failed = true; // an API this DH doesn't have: draw without it
            StormlightArchive.LOG.warn("[dh] couldn't draw the highstorm among DH's terrain: {}", e.toString());
        }
    }

    private static void update() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || DhApi.Delayed.worldProxy == null
                || DhApi.Delayed.customRenderObjectFactory == null || !DhApi.Delayed.worldProxy.worldLoaded()) {
            drop();
            return;
        }
        double front = HighstormSky.front(0);
        double view = mc.options.getEffectiveRenderDistance() * 16;
        HighstormLook look = HighstormLook.get();
        boolean show = Realms.isRoshar(mc.level) && !Double.isNaN(front) && front - mc.player.getX() > view * 0.8
                && front - mc.player.getX() < look.sight();
        if (!show) {
            if (group != null) {
                group.setActive(false);
            }
            return;
        }
        IDhApiLevelWrapper level = DhApi.Delayed.worldProxy.getSinglePlayerLevel();
        if (level == null) {
            return;
        }
        if (group != null && (groupLevel != level || Math.abs(mc.player.getZ() - builtZ) > look.dhFoot().length() / 4)) {
            drop();
        }
        double sea = mc.level.getSeaLevel();
        if (group == null) {
            builtZ = Math.floor(mc.player.getZ() / SEGMENT) * SEGMENT;
            HighstormLook.DhFoot foot = look.dhFoot();
            float[] c = foot.colour();
            Color colour = new Color(c[0], c[1], c[2]);
            double height = look.foot().height();
            List<DhApiRenderableBox> boxes = new ArrayList<>();
            int n = (int) (foot.length() / SEGMENT / 2);
            for (int i = -n; i < n; i++) {
                // a ragged top, as the foot's crest
                double h = height * (0.8 + 0.2 * Math.sin(i * 1.7) * Math.cos(i * 0.61));
                boxes.add(new DhApiRenderableBox(new DhApiVec3d(0, mc.level.getMinBuildHeight(), i * SEGMENT),
                        new DhApiVec3d(foot.depth(), sea + h, (i + 1) * SEGMENT), colour, EDhApiBlockMaterial.UNKNOWN));
            }
            group = DhApi.Delayed.customRenderObjectFactory.createRelativePositionedGroup(
                    StormlightArchive.id("highstorm_foot").toString(), new DhApiVec3d(front, 0, builtZ), boxes);
            group.setSkyLight(15);
            group.setSsaoEnabled(false);
            level.getRenderRegister().add(group);
            groupLevel = level;
        }
        group.setOriginBlockPos(new DhApiVec3d(front, 0, builtZ));
        group.setActive(true);
    }

    private static void drop() {
        if (group != null && groupLevel != null) {
            try {
                groupLevel.getRenderRegister().remove(group.getId());
            } catch (RuntimeException e) {
                // the level is gone already
            }
        }
        group = null;
        groupLevel = null;
    }
}
