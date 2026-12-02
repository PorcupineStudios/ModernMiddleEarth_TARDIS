package com.porcupinestudios.ringbearer.api.paradox;

import com.porcupinestudios.ringbearer.api.record.EntityLog;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;

/**
 * The built-in rule for creatures, read from the entity recorder: killing, in a past, a copy of a creature that is
 * recorded living on after the moment changes what is to come. A creature nobody recorded again is free. Mods add
 * their own on top (LOTR prices its people by rank).
 */
public final class EntityRules {
    public static final String LIVES_ON = "ringbearer_api.paradox.lives_on";
    public static final String SOMEONE_LIVES_ON = "ringbearer_api.paradox.someone_lives_on";
    public static final String PAST_SELF = "ringbearer_api.paradox.past_self";

    private EntityRules() {}

    public static List<ParadoxRule> rules() {
        return List.of(EntityRules::judge);
    }

    static ParadoxRule.Verdict judge(ParadoxAction a, ParadoxSettings s) {
        if (!a.kind().equals(ParadoxAction.KILL)) {
            return ParadoxRule.Verdict.FREE;
        }
        Optional<Entity> killed = ParadoxAction.killedId(a.subject()).map(id -> a.level().getEntity(id));
        if (killed.isEmpty()) {
            return ParadoxRule.Verdict.FREE;
        }
        Entity e = killed.get();
        Optional<UUID> original = original(e);
        if (original.isEmpty() || !EntityLog.get(a.level().getServer()).livesOn(a.past().source(), original.get(),
                e.getX(), e.getZ(), a.past().moment())) {
            return ParadoxRule.Verdict.FREE;
        }
        if (e.getPersistentData().getBoolean(PAST_SELF_KEY)) {
            return new ParadoxRule.Verdict(s.kills().pastSelf(), PAST_SELF);
        }
        boolean someone = e.hasCustomName() || (e instanceof OwnableEntity o && o.getOwnerUUID() != null);
        return someone ? new ParadoxRule.Verdict(s.kills().someone(), SOMEONE_LIVES_ON)
                : new ParadoxRule.Verdict(s.kills().creature(), LIVES_ON);
    }

    /** Persistent data flag on the stand-in a past world shows for a player's past self. */
    public static final String PAST_SELF_KEY = "ringbearer_api:past_self";

    /** The recorded creature an entity in a past world is a copy of, if it is one. */
    public static Optional<UUID> original(Entity e) {
        var data = e.getPersistentData();
        return data.hasUUID(EntityLog.ORIGINAL) ? Optional.of(data.getUUID(EntityLog.ORIGINAL)) : Optional.empty();
    }
}
