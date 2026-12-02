package com.porcupinestudios.tardisrb.time.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Nether and End portals lit in a past: vanilla picks the other side by comparing the level's key with the Nether's
 * (or the End's), which a past's key never is, and then finds (or builds) the exit portal in the level it picked. Here
 * the pick is made from the dimension the past is the past of, and the past of the other side is used, so the exit
 * portal is found and built in the past, never in the present.
 */
@Mixin({NetherPortalBlock.class, EndPortalBlock.class})
public abstract class PortalBlockMixin {
    @WrapOperation(method = "getPortalDestination", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel tardisrb$pastSide(MinecraftServer server, ResourceKey<Level> key,
            Operation<ServerLevel> original, ServerLevel level, Entity entity, BlockPos pos) {
        if (!PastWorlds.isPast(level.dimension())) {
            return original.call(server, key);
        }
        ResourceKey<Level> here = PastWorlds.present(server, level.dimension());
        boolean nether = (Object) this instanceof NetherPortalBlock;
        ResourceKey<Level> other = nether ? (here == Level.NETHER ? Level.OVERWORLD : Level.NETHER)
                : (here == Level.END ? Level.OVERWORLD : Level.END);
        ServerLevel present = original.call(server, other);
        return present == null ? null : PastWorlds.mapTarget(level, present);
    }
}
