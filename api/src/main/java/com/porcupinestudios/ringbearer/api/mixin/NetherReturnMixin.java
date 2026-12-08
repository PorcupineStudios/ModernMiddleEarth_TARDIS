package com.porcupinestudios.ringbearer.api.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.porcupinestudios.ringbearer.api.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Nether portals lead back to the world you came from: vanilla sends everything leaving the Nether to the Overworld.
 * Going into the Nether, an entity remembers the world it left ({@link Worlds#PORTAL_FROM}); coming out, it goes
 * there (Middle-earth, Roshar...), or to the Overworld when it never left one.
 */
@Mixin(NetherPortalBlock.class)
public abstract class NetherReturnMixin {
    @WrapOperation(method = "getPortalDestination", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel ringbearer$returnHome(MinecraftServer server, ResourceKey<Level> key,
            Operation<ServerLevel> original, ServerLevel level, Entity entity, BlockPos pos) {
        if (level.dimension() == Level.NETHER && key == Level.OVERWORLD) {
            return original.call(server, Worlds.netherReturn(server, entity));
        }
        if (key == Level.NETHER && level.dimension() != Level.NETHER) {
            Worlds.leftForNether(entity, level.dimension());
        }
        return original.call(server, key);
    }
}
