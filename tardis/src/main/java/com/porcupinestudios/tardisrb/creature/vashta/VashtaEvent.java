package com.porcupinestudios.tardisrb.creature.vashta;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** What the Vashta Nerada do, for other systems (quests, colonies, armour of other mods). Server side, game bus. */
public abstract class VashtaEvent extends Event {
    /** A shadow is about to follow a player. Cancel to keep it off. */
    public static final class Latch extends VashtaEvent implements ICancellableEvent {
        private final ServerPlayer player;

        public Latch(ServerPlayer player) {
            this.player = player;
        }

        public ServerPlayer player() {
            return player;
        }
    }

    /** Something was eaten to the bone. */
    public static final class Devoured extends VashtaEvent {
        private final LivingEntity victim;

        public Devoured(LivingEntity victim) {
            this.victim = victim;
        }

        public LivingEntity victim() {
            return victim;
        }
    }
}
