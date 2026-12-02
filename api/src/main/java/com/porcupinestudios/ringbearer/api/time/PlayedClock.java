package com.porcupinestudios.ringbearer.api.time;

import com.porcupinestudios.ringbearer.api.history.HistoryRewindEvent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The world's played-time clock ({@link PlayedTime}), saved as {@code data/ringbearer_played.dat} (three longs per
 * anchor): checked every second, it writes an anchor when the first player joins or the last leaves. Fading resources
 * ({@link Fading}) age on it, so an empty server doesn't spend them.
 */
public final class PlayedClock extends SavedData {
    public static final String FILE = "ringbearer_played";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 1;
    private static final SavedData.Factory<PlayedClock> FACTORY = new SavedData.Factory<>(PlayedClock::new,
            PlayedClock::load, null);

    private volatile PlayedTime time = PlayedTime.EMPTY;

    public static void register(IEventBus gameBus) {
        gameBus.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) {
                get(e.getServer()).drive(e.getServer());
            }
        });
        gameBus.addListener((HistoryRewindEvent e) -> {
            PlayedClock c = get(e.server());
            c.time = c.time.upTo(e.toTime());
            c.setDirty();
        });
    }

    public static PlayedClock get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    /** The played age at a game tick (any tick, past or present). */
    public static long playedAt(MinecraftServer server, long gameTime) {
        return get(server).time.playedAt(gameTime);
    }

    public PlayedTime time() {
        return time;
    }

    void drive(MinecraftServer server) {
        long g = server.overworld().getGameTime();
        boolean online = !server.getPlayerList().getPlayers().isEmpty();
        PlayedTime.Anchor last = time.last();
        if (last == null || last.online() != online || g < last.gameTime()) {
            time = time.with(new PlayedTime.Anchor(g, time.playedAt(g), online));
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        List<PlayedTime.Anchor> a = time.anchors();
        long[] packed = new long[a.size() * 3];
        for (int i = 0; i < a.size(); i++) {
            packed[i * 3] = a.get(i).gameTime();
            packed[i * 3 + 1] = a.get(i).played();
            packed[i * 3 + 2] = a.get(i).online() ? 1 : 0;
        }
        tag.putLongArray("anchors", packed);
        return tag;
    }

    public static PlayedClock load(CompoundTag tag, HolderLookup.Provider registries) {
        PlayedClock c = new PlayedClock();
        long[] p = tag.getLongArray("anchors");
        List<PlayedTime.Anchor> list = new ArrayList<>();
        for (int i = 0; i + 2 < p.length; i += 3) {
            list.add(new PlayedTime.Anchor(p[i], p[i + 1], p[i + 2] != 0));
        }
        c.time = PlayedTime.of(list);
        return c;
    }
}
