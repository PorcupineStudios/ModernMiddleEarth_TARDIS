package com.porcupinestudios.stormlight.entity.fauna;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;

/**
 * A shalebuck herd has taken fright (posted on {@code NeoForge.EVENT_BUS}, server side, once each time): which herd, at
 * what, and where. For whoever watches over one.
 */
public class ShalebuckAlarmEvent extends Event {
    private final ServerLevel level;
    private final UUID herd;
    @Nullable
    private final LivingEntity threat;
    private final Vec3 at;

    public ShalebuckAlarmEvent(ServerLevel level, UUID herd, @Nullable LivingEntity threat, Vec3 at) {
        this.level = level;
        this.herd = herd;
        this.threat = threat;
        this.at = at;
    }

    public ServerLevel level() {
        return level;
    }

    public UUID herd() {
        return herd;
    }

    @Nullable
    public LivingEntity threat() {
        return threat;
    }

    public Vec3 at() {
        return at;
    }
}
