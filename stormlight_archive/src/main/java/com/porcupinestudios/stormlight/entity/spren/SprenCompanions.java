package com.porcupinestudios.stormlight.entity.spren;

import com.porcupinestudios.stormlight.world.Realms;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The spren that follow a player. A companion lives in its player's saved data, not in a chunk, so it is there after a
 * crossing between realms, a death, a teleport or a new login, and there is never a second copy of it. A deadeye's
 * body stays in Shadesmar (in Roshar it is the Blade), so it is only there while its player is.
 */
public final class SprenCompanions {
    private static final String KEY = "stormlight_archive:spren";
    private static final int EVERY = 10;
    /** Not kept: one killed (/kill, the void) comes back whole, not to die again each time. */
    private static final String[] WOUNDS = {"Health", "DeathTime", "HurtTime", "HurtByTimestamp", "Fire", "Air", "FallDistance"};
    private static final Map<UUID, RadiantSpren> LIVE = new HashMap<>(); // server thread

    private SprenCompanions() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.tickCount % EVERY == 0) {
                SprenBonds.sync(p);
                tick(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> LIVE.clear());
        SprenBonds.register();
    }

    /** The player's records; {@code Player.PERSISTED_NBT_TAG} data is kept through death. */
    static ListTag records(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getList(KEY, Tag.TAG_COMPOUND);
    }

    private static void put(Player player, UUID id, @javax.annotation.Nullable CompoundTag record) {
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        ListTag list = kept.getList(KEY, Tag.TAG_COMPOUND);
        list.removeIf(t -> t instanceof CompoundTag c && c.hasUUID("UUID") && c.getUUID("UUID").equals(id));
        if (record != null) {
            list.add(record);
        }
        kept.put(KEY, list);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
    }

    static boolean holds(ServerPlayer player, UUID spren) {
        for (Tag t : records(player)) {
            if (t instanceof CompoundTag c && c.hasUUID("UUID") && c.getUUID("UUID").equals(spren)) {
                return true;
            }
        }
        return false;
    }

    /** Writes the spren as it is now into its player's data (bound just now, or changed). */
    static void keep(ServerPlayer player, RadiantSpren spren) {
        CompoundTag record = new CompoundTag();
        spren.saveWithoutId(record);
        record.putString("id", EntityType.getKey(spren.getType()).toString());
        record.remove("Pos");
        record.remove("Motion");
        for (String wound : WOUNDS) {
            record.remove(wound);
        }
        put(player, spren.getUUID(), record);
        LIVE.put(spren.getUUID(), spren);
    }

    static void forget(ServerPlayer player, RadiantSpren spren) {
        put(player, spren.getUUID(), null);
        LIVE.remove(spren.getUUID());
    }

    /** Changes what a companion is, wherever it is now. */
    static void change(ServerPlayer player, CompoundTag record, boolean dead, boolean only) {
        if (record.getBoolean(RadiantSpren.DEADEYE_KEY) == dead && record.getBoolean(RadiantSpren.PRIVATE_KEY) == only) {
            return;
        }
        UUID id = record.getUUID("UUID");
        RadiantSpren live = LIVE.get(id);
        if (live != null && !live.isRemoved()) {
            live.setDeadeye(dead);
            live.setPrivateToCompanion(only);
        } else {
            CompoundTag changed = record.copy();
            changed.putBoolean(RadiantSpren.DEADEYE_KEY, dead);
            changed.putBoolean(RadiantSpren.PRIVATE_KEY, only);
            put(player, id, changed);
        }
    }

    /** Ends its following: a living spren is gone, a deadeye stays where it stands. */
    static void release(ServerPlayer player, CompoundTag record) {
        UUID id = record.getUUID("UUID");
        RadiantSpren live = LIVE.remove(id);
        put(player, id, null);
        if (live != null && !live.isRemoved()) {
            live.setCompanion(null);
            if (!live.isDeadeye()) {
                live.discard();
            }
        }
    }

    /** Brings each of a player's spren to the level the player is in, if it should be there and isn't. */
    public static void tick(ServerPlayer player) {
        if (!player.isAlive()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        for (Tag t : records(player).copy()) {
            if (!(t instanceof CompoundTag record) || !record.hasUUID("UUID")) {
                continue;
            }
            UUID id = record.getUUID("UUID");
            RadiantSpren live = LIVE.get(id);
            if (live != null && !live.isRemoved()) {
                if (live.level() == level) {
                    continue;
                }
                live.discard();
            }
            LIVE.remove(id);
            boolean dead = record.getBoolean(RadiantSpren.DEADEYE_KEY);
            boolean inPerson = Realms.isShadesmar(level) || record.getString("Form").equals(RadiantSpren.Form.SHADESMAR.name());
            if (dead && !inPerson) {
                continue;
            }
            EntityType.create(record.copy(), level).ifPresent(e -> {
                if (e instanceof RadiantSpren spren) {
                    spren.arrive(player);
                    if (level.addFreshEntity(spren)) {
                        LIVE.put(id, spren);
                    }
                }
            });
        }
    }

    /**
     * Gives a player a companion of a kind beside them, living or dead, unless they have one: for a bond made without
     * an entity at hand. A deadeye given in Roshar waits in Shadesmar.
     */
    public static RadiantSpren give(ServerPlayer player, SprenKind kind, boolean deadeye) {
        for (RadiantSpren s : of(player)) {
            if (s.kind() == kind && s.isDeadeye() == deadeye) {
                return s;
            }
        }
        return create(player, kind, deadeye, false, false);
    }

    static RadiantSpren create(ServerPlayer player, SprenKind kind, boolean deadeye, boolean ofBond, boolean only) {
        RadiantSpren spren = new RadiantSpren(RadiantSprens.type(kind), player.serverLevel());
        spren.setDeadeye(deadeye);
        spren.setOfBond(ofBond);
        spren.setPrivateToCompanion(only);
        spren.arrive(player);
        spren.setCompanion(player);
        if (!deadeye || Realms.isShadesmar(player.level())) {
            player.serverLevel().addFreshEntity(spren);
        } else {
            LIVE.remove(spren.getUUID());
        }
        return spren;
    }

    /** The player's spren that are in the world now, living and dead. */
    public static java.util.List<RadiantSpren> of(ServerPlayer player) {
        return LIVE.values().stream().filter(s -> !s.isRemoved() && player.getUUID().equals(s.companionId())).toList();
    }
}
