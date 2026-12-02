package com.porcupinestudios.lotrport.npc.chase;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.porcupinestudios.lotrport.world.delve.DelveFeature;
import com.porcupinestudios.lotrport.world.delve.DelvePlan;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Where a chase runs: which zone a block is in (null: out of it), and the ways out. A delve's plan in the game
 * ({@link #of}); a box for tests and scripts ({@link #box}).
 */
public interface ChaseArea {
    /** The zone at a block ({@code town}, {@code throne}...; "" in the area but no zone), null outside the area. */
    @Nullable
    String zoneAt(BlockPos pos);

    /** The ways out (each counts within the chase's {@code exit_radius}). */
    List<Vec3> exits();

    /** Names this area: one chase at a time per area, and the log. */
    String key();

    /** How far from a delve's anchor a position may be for its plan to be looked at (making one takes a while). */
    int ANCHOR_RANGE = 3000;

    /** The delve of a chase that holds this block, if any (THE town only within {@link #ANCHOR_RANGE}). */
    static Optional<ChaseArea> of(ServerLevel level, ChaseDef def, BlockPos at) {
        for (ResourceLocation id : def.delves()) {
            Optional<DelveFeature.Config> config = DelveFeature.config(level.getServer(), id);
            if (config.isEmpty() || !nearAnchor(config.get(), at)) {
                continue;
            }
            for (DelvePlan plan : DelveFeature.plansNear(level.getServer(), config.get(), level.getSeed(),
                    at.getX(), at.getZ(), at.getX(), at.getZ())) {
                if (plan.zoneAt(at.getX(), at.getY(), at.getZ()) != null) {
                    return Optional.of(plan(id, plan, def));
                }
            }
        }
        return Optional.empty();
    }

    /** A delve plan's pieces, its doorways named in {@code exits} as the ways out. */
    static ChaseArea plan(ResourceLocation id, DelvePlan plan, ChaseDef def) {
        List<Vec3> exits = new ArrayList<>();
        for (String name : def.exits()) {
            int[] d = plan.doorway(name);
            if (d != null) {
                exits.add(new Vec3(d[0] + 0.5, d[1], d[2] + 0.5));
            }
        }
        int[] town = plan.doorway("town");
        String key = id + (town == null ? "@" + System.identityHashCode(plan)
                : "@" + town[0] + "," + town[1] + "," + town[2]);
        List<Vec3> out = List.copyOf(exits);
        return new ChaseArea() {
            @Override
            public String zoneAt(BlockPos pos) {
                return plan.zoneAt(pos.getX(), pos.getY(), pos.getZ());
            }

            @Override
            public List<Vec3> exits() {
                return out;
            }

            @Override
            public String key() {
                return key;
            }
        };
    }

    /** Everything in {@code box} is zone {@code zone}; scripts and GameTests. */
    static ChaseArea box(String key, AABB box, String zone, List<Vec3> exits) {
        List<Vec3> out = List.copyOf(exits);
        return new ChaseArea() {
            @Override
            public String zoneAt(BlockPos pos) {
                return box.contains(Vec3.atCenterOf(pos)) ? zone : null;
            }

            @Override
            public List<Vec3> exits() {
                return out;
            }

            @Override
            public String key() {
                return key;
            }
        };
    }

    private static boolean nearAnchor(DelveFeature.Config config, BlockPos at) {
        JsonObject spec = config.spec().getAsJsonObject();
        if (!spec.has("anchor")) {
            return true;
        }
        JsonArray a = spec.getAsJsonArray("anchor");
        return Math.hypot(at.getX() - a.get(0).getAsDouble(), at.getZ() - a.get(1).getAsDouble()) < ANCHOR_RANGE;
    }
}
