package com.porcupinestudios.tardisrb.creature.ood.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.ood.Ood;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;

/**
 * Something an Ood can be asked to do, with its numbers (one {@code "type"} in an order file, {@link OodOrder}). A mod
 * adds a type by registering its codec on {@link #REGISTRY_KEY}; a colony job for Ood is one more type.
 */
public interface OodTask {
    ResourceKey<Registry<MapCodec<? extends OodTask>>> REGISTRY_KEY =
            ResourceKey.createRegistryKey(TardisRB.id("ood_task"));
    Registry<MapCodec<? extends OodTask>> REGISTRY = new RegistryBuilder<>(REGISTRY_KEY).create();
    /** The task's own fields beside {@code "type"}. */
    MapCodec<OodTask> CODEC = Codec.lazyInitialized(REGISTRY::byNameCodec).dispatchMap(OodTask::codec, c -> c);

    MapCodec<? extends OodTask> codec();

    /** Starts the work for one Ood. Nothing about it is saved: it starts again from the order after a reload. */
    Work start(Ood ood);

    /** One Ood at work. Ticked every tick while the Ood is calm; {@code stop} when it is told something else. */
    interface Work {
        void tick();

        default void stop() {}
    }

    static void register(IEventBus modBus) {
        modBus.addListener((NewRegistryEvent e) -> e.register(REGISTRY));
        DeferredRegister<MapCodec<? extends OodTask>> types = DeferredRegister.create(REGISTRY_KEY, TardisRB.MOD_ID);
        types.register("follow", () -> Follow.CODEC);
        types.register("wait", () -> Wait.CODEC);
        types.register("gather", () -> Gather.CODEC);
        types.register("farm", () -> Farm.CODEC);
        types.register("serve", () -> Serve.CODEC);
        types.register("sing", () -> Sing.CODEC);
        types.register(modBus);
    }
}
