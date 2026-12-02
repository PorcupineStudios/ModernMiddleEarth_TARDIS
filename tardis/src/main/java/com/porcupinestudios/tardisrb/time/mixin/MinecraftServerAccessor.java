package com.porcupinestudios.tardisrb.time.mixin;

import java.util.concurrent.Executor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What making a level at runtime needs from the server (past worlds). */
@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
    @Accessor("executor")
    Executor tardisrb$executor();

    @Accessor("storageSource")
    LevelStorageSource.LevelStorageAccess tardisrb$storageSource();
}
