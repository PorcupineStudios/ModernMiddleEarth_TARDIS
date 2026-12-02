package com.porcupinestudios.tardisrb.client.time;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.tardisrb.net.TimeNet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The ghosts the Chrono-Glasses show (the 1.7.10 ghost players, now every recorded creature too): entities made on
 * the client only, never added to its world (nothing ticks them, nothing hits them), walked between the server's
 * samples and drawn in a cold, pale tint.
 */
public final class Ghosts {
    /** One ghost: its entity, where it was at the last sample and where it goes by the next. */
    private static final class Ghost {
        final Entity entity;
        Vec3 from;
        Vec3 to;
        float yawFrom;
        float yawTo;
        long at;

        Ghost(Entity entity, Vec3 at, float yaw) {
            this.entity = entity;
            this.from = at;
            this.to = at;
            this.yawFrom = yaw;
            this.yawTo = yaw;
        }
    }

    private static final Map<UUID, Ghost> GHOSTS = new HashMap<>();
    private static int every = 5;
    private static long ticks;

    private Ghosts() {}

    public static int count() {
        return GHOSTS.size();
    }

    static void apply(TimeNet.Ghosts p) {
        ClientLevel level = Minecraft.getInstance().level;
        every = Math.max(1, p.every());
        if (level == null || p.ghosts().isEmpty()) {
            GHOSTS.clear();
            return;
        }
        Set<UUID> seen = new HashSet<>();
        for (TimeNet.Ghosts.Ghost g : p.ghosts()) {
            seen.add(g.uuid());
            Vec3 at = new Vec3(g.x(), g.y(), g.z());
            Ghost ghost = GHOSTS.get(g.uuid());
            if (ghost == null || ghost.entity.level() != level) {
                Entity e = make(level, g);
                if (e == null) {
                    continue;
                }
                GHOSTS.put(g.uuid(), new Ghost(e, at, g.yaw()));
                continue;
            }
            ghost.from = position(ghost);
            ghost.yawFrom = ghost.entity.getYRot();
            boolean jump = ghost.from.distanceToSqr(at) > 64; // a long way: it was elsewhere, don't glide there
            ghost.to = at;
            ghost.yawTo = g.yaw();
            if (jump) {
                ghost.from = at;
                ghost.yawFrom = g.yaw();
            }
            ghost.at = ticks;
        }
        GHOSTS.keySet().retainAll(seen);
    }

    private static Entity make(ClientLevel level, TimeNet.Ghosts.Ghost g) {
        ResourceLocation id = ResourceLocation.tryParse(g.type());
        if (id == null) {
            return null;
        }
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
        Entity e;
        try {
            e = type == EntityType.PLAYER ? new RemotePlayer(level, new GameProfile(g.uuid(), g.name().isEmpty()
                    ? "ghost" : g.name())) : type.create(level);
        } catch (RuntimeException ex) {
            return null; // something that can't be made on the client alone
        }
        if (e == null) {
            return null;
        }
        e.setId(-1_000_000 - GHOSTS.size());
        e.setPos(g.x(), g.y(), g.z());
        e.setYRot(g.yaw());
        e.setNoGravity(true);
        return e;
    }

    private static Vec3 position(Ghost g) {
        float t = Math.min(1, (ticks - g.at) / (float) every);
        return g.from.lerp(g.to, t);
    }

    static void clear() {
        GHOSTS.clear();
    }

    /** A client tick: ghosts walk on (their legs move with how far they went). */
    static void tick() {
        ticks++;
        for (Ghost g : GHOSTS.values()) {
            Vec3 was = g.entity.position();
            Vec3 now = position(g);
            float t = Math.min(1, (ticks - g.at) / (float) every);
            float yaw = Mth.rotLerp(t, g.yawFrom, g.yawTo);
            g.entity.xo = was.x;
            g.entity.yo = was.y;
            g.entity.zo = was.z;
            g.entity.yRotO = g.entity.getYRot();
            g.entity.setPos(now);
            g.entity.setYRot(yaw);
            g.entity.tickCount++;
            if (g.entity instanceof LivingEntity l) {
                l.yBodyRotO = l.yBodyRot;
                l.yHeadRotO = l.yHeadRot;
                l.yBodyRot = yaw;
                l.yHeadRot = yaw;
                float moved = (float) Math.sqrt(now.distanceToSqr(was.x, now.y, was.z));
                l.walkAnimation.update(Math.min(moved * 4, 1), 0.4F);
            }
        }
    }

    /** Draws the ghosts (after the world's entities). */
    static void render(PoseStack pose, Vec3 camera, float partial, MultiBufferSource.BufferSource buffers) {
        if (GHOSTS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource tinted = type -> new Tint(buffers.getBuffer(type));
        for (Ghost g : GHOSTS.values()) {
            Entity e = g.entity;
            double x = Mth.lerp(partial, e.xo, e.getX()) - camera.x;
            double y = Mth.lerp(partial, e.yo, e.getY()) - camera.y;
            double z = Mth.lerp(partial, e.zo, e.getZ()) - camera.z;
            if (x * x + z * z < 1.0 && y > -2.4 && y < 0.6) {
                continue; // the camera is inside it (often your own past self): it would only fill the screen
            }
            float yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
            try {
                mc.getEntityRenderDispatcher().render(e, x, y, z, yaw, partial, pose, tinted,
                        LightTexture.FULL_BRIGHT);
            } catch (RuntimeException ex) {
                GHOSTS.values().remove(g); // a renderer that wants a real world: leave it out
                break;
            }
        }
        buffers.endBatch();
    }

    /** Every vertex in a cold, pale tint. */
    private record Tint(VertexConsumer to) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            int grey = (r * 3 + g * 5 + b * 2) / 10;
            // each channel stays within 0-255 (more wraps round in the vertex format and turns it yellow)
            to.setColor(Math.min(255, (int) (grey * 0.55F + 45)), Math.min(255, (int) (grey * 0.66F + 58)),
                    Math.min(255, (int) (grey * 0.7F + 75)), a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }
}
