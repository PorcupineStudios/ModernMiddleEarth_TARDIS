package com.porcupinestudios.ringbearer.api.disguise;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Puppets: a copy of the creature a disguise shows, never added to the world. It is asked for what only a real one
 * knows: its size, its voice, what would hunt it, and on the client how it is drawn. One is kept per wearer.
 */
public final class Puppets {
    /** Makes a player puppet; set by the client, where another player's body can exist without a connection. */
    @Nullable
    public static BiFunction<Level, Disguise, LivingEntity> playerFactory;

    private record Held(Disguise disguise, Level level, @Nullable LivingEntity puppet) {}

    private static final Map<LivingEntity, Held> SERVER = new WeakHashMap<>();
    private static final Map<LivingEntity, Held> CLIENT = new WeakHashMap<>();

    /** Sizes by look: a disguise's box is asked for on every pose change. */
    private static final Map<Disguise, EntityDimensions> SIZES = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Disguise, EntityDimensions> eldest) {
            return size() > 128;
        }
    };

    private Puppets() {}

    /** The wearer's puppet, or null when it wears no disguise or the creature can't be made (its mod is gone). */
    @Nullable
    public static LivingEntity of(LivingEntity wearer) {
        Disguise d = Disguises.get(wearer);
        if (d.isNone()) {
            return null;
        }
        Map<LivingEntity, Held> held = wearer.level().isClientSide ? CLIENT : SERVER;
        Held h = held.get(wearer);
        if (h == null || h.level != wearer.level() || !h.disguise.equals(d)) {
            h = new Held(d, wearer.level(), make(wearer.level(), d));
            held.put(wearer, h);
        }
        return h.puppet;
    }

    /** A new puppet of what {@code d} shows. */
    @Nullable
    public static LivingEntity make(Level level, Disguise d) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(d.type()).orElse(null);
        if (type == null) {
            return null;
        }
        if (type == EntityType.PLAYER) {
            return playerFactory != null && level.isClientSide ? playerFactory.apply(level, d) : null;
        }
        Entity e = type.create(level);
        if (!(e instanceof LivingEntity living)) {
            return null;
        }
        try {
            living.load(d.look().copy());
        } catch (RuntimeException ex) { // another mod's creature may expect a full save
            RingBearerApi.LOG.debug("[disguise] {} can't be read from a trimmed copy", d.type(), ex);
            e = type.create(level);
            living = e instanceof LivingEntity fresh ? fresh : living;
        }
        living.setCustomName(d.name().orElse(null));
        living.setNoGravity(true);
        living.setSilent(false);
        return living;
    }

    /** The size a disguise gives its wearer. */
    static EntityDimensions size(Level level, Disguise d) {
        synchronized (SIZES) {
            EntityDimensions known = SIZES.get(d);
            if (known != null) {
                return known;
            }
        }
        EntityDimensions size;
        if (isPlayer(d)) {
            size = Player.STANDING_DIMENSIONS;
        } else {
            LivingEntity p = make(level, d);
            size = p == null ? Player.STANDING_DIMENSIONS : p.getDimensions(Pose.STANDING);
        }
        synchronized (SIZES) {
            SIZES.put(d, size);
        }
        return size;
    }

    static boolean isPlayer(Disguise d) {
        return d.type().equals(BuiltInRegistries.ENTITY_TYPE.getKey(EntityType.PLAYER));
    }

    /** Puts a puppet where its wearer is, looking the same way (both sides). */
    public static void place(LivingEntity puppet, LivingEntity wearer) {
        puppet.setPos(wearer.getX(), wearer.getY(), wearer.getZ());
        puppet.xo = wearer.xo;
        puppet.yo = wearer.yo;
        puppet.zo = wearer.zo;
        puppet.xOld = wearer.xOld;
        puppet.yOld = wearer.yOld;
        puppet.zOld = wearer.zOld;
        puppet.setYRot(wearer.getYRot());
        puppet.yRotO = wearer.yRotO;
        puppet.setXRot(wearer.getXRot());
        puppet.xRotO = wearer.xRotO;
        puppet.yBodyRot = wearer.yBodyRot;
        puppet.yBodyRotO = wearer.yBodyRotO;
        puppet.yHeadRot = wearer.yHeadRot;
        puppet.yHeadRotO = wearer.yHeadRotO;
        puppet.setOnGround(wearer.onGround());
        puppet.setDeltaMovement(wearer.getDeltaMovement());
        puppet.tickCount = wearer.tickCount;
    }
}
