package com.porcupinestudios.tardisrb.creature.zygon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.disguise.Disguise;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.ringbearer.api.people.People;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;

/**
 * A copy of somebody: their look, who they are, when it was taken or last renewed, and whether they were in a pod then
 * (linked). A linked print lasts the full lifetime and dies the moment the original is freed or lost; an unlinked one
 * only lasts a short while. How much is left is worked out from the clock, never counted down.
 */
public record BodyPrint(Disguise form, UUID original, long taken, boolean linked) {
    public static final Codec<BodyPrint> CODEC = RecordCodecBuilder.create(i -> i.group(
            Disguise.CODEC.fieldOf("form").forGetter(BodyPrint::form),
            UUIDUtil.CODEC.fieldOf("original").forGetter(BodyPrint::original),
            Codec.LONG.fieldOf("taken").forGetter(BodyPrint::taken),
            Codec.BOOL.optionalFieldOf("linked", false).forGetter(BodyPrint::linked))
            .apply(i, BodyPrint::new));

    /** A print of {@code target} as it stands there; empty for what nobody can copy. */
    public static Optional<BodyPrint> take(LivingEntity target) {
        MinecraftServer server = target.getServer();
        UUID who = People.idOf(target);
        return Disguises.of(target).map(form -> new BodyPrint(form, who, ZygonWorld.now(server),
                ZygonWorld.get(server).inPod(who)));
    }

    /** The same print, fresh again, if the original is in a pod. */
    public BodyPrint renewed(MinecraftServer server) {
        return new BodyPrint(form, original, ZygonWorld.now(server), ZygonWorld.get(server).inPod(original));
    }

    /** How much of it is left, 1 (new) to 0 (gone). */
    public float freshness(MinecraftServer server) {
        ZygonWorld world = ZygonWorld.get(server);
        if (world.formsPermanent()) {
            return 1;
        }
        if (linked && !world.inPod(original)) {
            return 0;
        }
        ZygonRules.Print rules = ZygonRules.get().print();
        int life = linked ? rules.lifetime() : rules.unlinkedLifetime();
        long age = Math.max(0, ZygonWorld.now(server) - taken);
        return Math.max(0, 1 - (float) age / life);
    }
}
