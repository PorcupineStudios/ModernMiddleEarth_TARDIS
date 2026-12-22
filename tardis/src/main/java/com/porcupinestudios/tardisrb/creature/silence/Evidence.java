package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.creature.silence.block.TallyWallBlock;
import com.porcupinestudios.tardisrb.creature.silence.item.NanoRecorderItem;
import com.porcupinestudios.tardisrb.creature.silence.item.TallyMarkerItem;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * What an encounter leaves behind: a tally mark if a marker was at hand, and an entry on every nano recorder carried.
 */
final class Evidence {
    private Evidence() {}

    static void begin(ServerPlayer p) {
        // the pen comes out while you still see it: later you won't know why
        ItemStack pen = find(p, TallyMarkerItem.class);
        if (!pen.isEmpty()) {
            TallyMarkerItem.mark(p, pen);
            TallyWallBlock.count(p.serverLevel(), p.blockPosition());
        }
    }

    static void end(ServerPlayer p, Perception.Witness w) {
        int seconds = (int) Math.max(1, (w.last - w.since) / 20);
        Recordings.Entry e = new Recordings.Entry(p.server.overworld().getDayTime(), w.most,
                (int) Math.round(w.nearest), seconds, Math.round(w.wounds), Optional.ofNullable(w.suggestion), w.order);
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof NanoRecorderItem) {
                Recordings r = s.getOrDefault(Silence.RECORDINGS.get(), Recordings.EMPTY);
                s.set(Silence.RECORDINGS.get(), r.with(e, SilenceTuning.get().gear().recordings()));
            }
        }
    }

    /** The first stack of an item kind in a player's inventory. */
    static ItemStack find(ServerPlayer p, Class<?> kind) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (kind.isInstance(s.getItem())) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }
}
