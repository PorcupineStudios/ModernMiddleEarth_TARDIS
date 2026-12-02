package com.porcupinestudios.tardisrb.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.gravity.gc.api.GravityChangerAPI;
import com.porcupinestudios.tardisrb.gravity.gc.util.RotationUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import org.joml.Vector3f;

/**
 * The "head in a block" overlay under turned gravity (issue #169, 2026-12-02: walking into a wall with gravity not
 * down filled the screen with the block, though only the feet touched it). Vanilla, as NeoForge patches it, picks the
 * overlay's block from points round {@code getX(), getEyeY(), getZ()}: the eye as if gravity were down, which beside a
 * sideways player is a spot next to their body. The gravity port's mixin fixed {@code getViewBlockingState}, but
 * NeoForge draws the overlay from its own {@code getOverlayBlock}, so the fix never reached the screen. Here the
 * overlay is dropped whenever the turned eye ({@link #viewBlocking}) is not in a block.
 */
@EventBusSubscriber(modid = TardisRB.MOD_ID, value = Dist.CLIENT)
public final class GravityOverlay {
    private GravityOverlay() {}

    @SubscribeEvent
    static void onOverlay(RenderBlockScreenEffectEvent event) {
        if (event.getOverlayType() != RenderBlockScreenEffectEvent.OverlayType.BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        Direction gravity = GravityChangerAPI.getGravityDirection(player);
        if (gravity != Direction.DOWN && viewBlocking(player, gravity) == null) {
            event.setCanceled(true);
        }
    }

    /**
     * The block the eye is in under gravity {@code gravity}, or null: vanilla's eight points round the eye (0.8 of the
     * body's width across, 0.1 along the body), turned with the player's frame.
     */
    public static BlockState viewBlocking(Player player, Direction gravity) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        Vec3 eye = player.getEyePosition();
        Vector3f spread = RotationUtil.vecPlayerToWorld(player.getBbWidth() * 0.8F, 0.1F, player.getBbWidth() * 0.8F,
                gravity);
        for (int i = 0; i < 8; ++i) {
            at.set(eye.x + ((i % 2) - 0.5) * spread.x(), eye.y + (((i >> 1) % 2) - 0.5) * spread.y(),
                    eye.z + (((i >> 2) % 2) - 0.5) * spread.z());
            BlockState state = player.level().getBlockState(at);
            if (state.getRenderShape() != RenderShape.INVISIBLE && state.isViewBlocking(player.level(), at)) {
                return state;
            }
        }
        return null;
    }
}
