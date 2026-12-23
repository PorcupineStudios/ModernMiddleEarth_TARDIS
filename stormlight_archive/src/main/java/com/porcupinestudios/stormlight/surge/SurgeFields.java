package com.porcupinestudios.stormlight.surge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Every {@link SurgeField} in every level, on the server. They live in memory only: Stormlight left in the world runs
 * out in minutes, so a restart just ends it early. Clients in the level know them all, to draw and to be moved by.
 */
final class SurgeFields {
    private static final Map<ResourceKey<Level>, Map<Integer, SurgeField>> FIELDS = new HashMap<>();
    private static int nextId;

    private SurgeFields() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                tick(level);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> FIELDS.clear());
    }

    static SurgeField add(ServerLevel level, SurgeField.Kind kind, AABB box, BlockPos pos, int ticks, UUID owner,
            double strength, BlockState look) {
        SurgeField f = new SurgeField(nextId++, kind, box, pos.immutable(), level.getGameTime() + ticks, owner, strength, look);
        FIELDS.computeIfAbsent(level.dimension(), k -> new LinkedHashMap<>()).put(f.id(), f);
        SurgeNet.sendToLevel(level, new SurgeNet.Fields(level.dimension(), false, List.of(f), List.of()));
        return f;
    }

    static List<SurgeField> in(ServerLevel level) {
        return List.copyOf(FIELDS.getOrDefault(level.dimension(), Map.of()).values());
    }

    static void end(ServerLevel level, Predicate<SurgeField> which) {
        List<Integer> ended = new ArrayList<>();
        FIELDS.getOrDefault(level.dimension(), new HashMap<>()).values().removeIf(f -> {
            if (which.test(f)) {
                ended.add(f.id());
                return true;
            }
            return false;
        });
        if (!ended.isEmpty()) {
            SurgeNet.sendToLevel(level, new SurgeNet.Fields(level.dimension(), false, List.of(), ended));
        }
    }

    static void sendAll(ServerPlayer player) {
        SurgeNet.send(player, new SurgeNet.Fields(player.level().dimension(), true, in(player.serverLevel()), List.of()));
    }

    private static void tick(ServerLevel level) {
        List<SurgeField> all = in(level);
        if (all.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        end(level, f -> now >= f.until() || f.kind() == SurgeField.Kind.STICK && level.isLoaded(f.pos())
                && level.getBlockState(f.pos()).getBlock() != f.look().getBlock());
        // two coats side by side hold a creature once
        Map<Entity, SurgeField> stuck = new LinkedHashMap<>();
        for (SurgeField f : in(level)) {
            if (f.kind() == SurgeField.Kind.WALL || !level.isLoaded(f.pos())) {
                continue;
            }
            for (Entity e : level.getEntities((Entity) null, f.box(), x -> !x.isSpectator() && x.isAlive())) {
                switch (f.kind()) {
                    case STICK -> stuck.putIfAbsent(e, f);
                    case PULL -> Gravitation.drawIn(e, f);
                    case SLICK -> Abrasion.slip(level, e, f);
                    default -> { }
                }
            }
        }
        stuck.forEach((e, f) -> Adhesion.hold(level, e, f));
    }
}
