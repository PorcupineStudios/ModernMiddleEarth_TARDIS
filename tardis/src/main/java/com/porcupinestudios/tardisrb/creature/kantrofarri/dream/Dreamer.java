package com.porcupinestudios.tardisrb.creature.kantrofarri.dream;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/** Somebody asleep: which dream they are in, how much of them is left, and who they really are. */
public final class Dreamer {
    final UUID player;
    /** The player as they were, whole ({@code saveWithoutId}): put back on waking, so nothing gets in or out. */
    CompoundTag real;
    GlobalPos bodyAt;
    UUID body;
    /** Went in by themselves after a friend: nothing feeds on them, and they can leave when they like. */
    boolean visitor;
    int dream;
    /** Dreams left to wake from, this one included. */
    int layers;
    /** When they fell asleep (the Overworld's game time), and blocks they have placed or broken since. */
    long since;
    int work;
    /** What the crab hasn't eaten yet, 1 to 0. The less, the harder the dream is to believe in. */
    double memory = 1;
    /** How sure they are that this isn't real; at 1 they can wake. */
    double lucidity;
    /** Tells already noticed in this dream. */
    final Set<String> noticed = new HashSet<>();
    /** Set when their body died while they were away. */
    boolean bodyDead;

    // the rest isn't kept
    /** The dream they are on their way into (eyes shut until it is ready), or -1. */
    int entering = -1;
    int waking;
    int nextSleeper = -1;
    boolean visited;
    int page;
    /** Caught in their sleep: nothing tells them a crab was ever there. */
    boolean quiet;
    boolean hinted;

    Dreamer(UUID player) {
        this.player = player;
    }

    boolean lucid() {
        return visitor || lucidity >= 1;
    }

    /** Into another dream: nothing in this one has been noticed. */
    void fresh(int id) {
        dream = id;
        lucidity = 0;
        waking = 0;
        noticed.clear();
        visited = false;
        page = 0;
        nextSleeper = -1;
        entering = -1;
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("player", player);
        t.put("real", real);
        GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, bodyAt).result().ifPresent(p -> t.put("bodyAt", p));
        if (body != null) {
            t.putUUID("body", body);
        }
        t.putBoolean("visitor", visitor);
        t.putBoolean("bodyDead", bodyDead);
        t.putInt("dream", dream);
        t.putInt("layers", layers);
        t.putDouble("memory", memory);
        t.putLong("since", since);
        t.putInt("work", work);
        t.putDouble("lucidity", lucidity);
        ListTag n = new ListTag();
        noticed.forEach(s -> n.add(StringTag.valueOf(s)));
        t.put("noticed", n);
        return t;
    }

    static Dreamer load(CompoundTag t) {
        Dreamer d = new Dreamer(t.getUUID("player"));
        d.real = t.getCompound("real");
        d.bodyAt = GlobalPos.CODEC.parse(NbtOps.INSTANCE, t.get("bodyAt")).getOrThrow();
        d.body = t.hasUUID("body") ? t.getUUID("body") : null;
        d.visitor = t.getBoolean("visitor");
        d.bodyDead = t.getBoolean("bodyDead");
        d.dream = t.getInt("dream");
        d.layers = t.getInt("layers");
        d.memory = t.getDouble("memory");
        d.since = t.getLong("since");
        d.work = t.getInt("work");
        d.lucidity = t.getDouble("lucidity");
        for (Tag s : t.getList("noticed", Tag.TAG_STRING)) {
            d.noticed.add(s.getAsString());
        }
        return d;
    }
}
