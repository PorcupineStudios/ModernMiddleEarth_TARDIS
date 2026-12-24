package com.porcupinestudios.stormlight.shadesmar;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.block.FirmBeadsBlock;
import com.porcupinestudios.stormlight.block.FirmBeadsBlockEntity;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Shaping beads (canon: Shallan raised a rooftop and a door from them and crossed the sea on the two by turns). A soul
 * bead and Stormlight draw the beads round it into the object's shape ({@link BeadSouls.Soul}), firm enough to stand on
 * until the Stormlight runs out of it ({@link FirmBeadsBlock}). Someone in the beads is lifted out on top of it.
 */
public final class BeadShaping {
    public enum Result {
        SHAPED, NO_BEADS, NO_ROOM, NO_STORMLIGHT
    }

    /** The most blocks one sphere's touch renews at once. */
    private static final int MOST_RENEWED = 512;

    private BeadShaping() {
    }

    /** The top bead of the column a bead is in. */
    public static BlockPos surface(ServerLevel level, BlockPos bead) {
        BlockPos.MutableBlockPos p = bead.mutable();
        while (p.getY() + 1 < level.getMaxBuildHeight() && BeadSea.isBeads(level, p.above())) {
            p.move(Direction.UP);
        }
        return p.immutable();
    }

    /**
     * Shapes a soul on the sea over {@code bead}: round the player when they are in the beads themselves (they rise with
     * it), otherwise from there away from them.
     */
    public static Result shape(ServerLevel level, Player player, BeadSouls.Soul soul, ResourceLocation object,
            BlockPos bead, Direction facing) {
        boolean self = BeadSea.in(player);
        if (self) {
            bead = BeadSea.isBeads(level, player.blockPosition()) ? player.blockPosition()
                    : BlockPos.containing(player.getEyePosition());
        }
        if (!BeadSea.isBeads(level, bead)) {
            return Result.NO_BEADS;
        }
        BlockPos top = surface(level, bead);
        Direction right = facing.getClockWise();
        int back = self ? soul.length() / 2 : 0;
        Map<BlockPos, FirmBeadsBlockEntity.Part> flush = new LinkedHashMap<>();
        for (int l = 0; l < soul.length(); l++) {
            for (int w = 0; w < soul.width(); w++) {
                BlockPos p = top.relative(facing, l - back).relative(right, w - soul.width() / 2);
                BlockState there = level.getBlockState(p);
                if (there.is(SAContent.BEADS.get()) || there.is(SAContent.FIRM_BEADS.get())) {
                    flush.put(p, new FirmBeadsBlockEntity.Part(object, facing, w, l, 0, soul.width(), soul.length(),
                            soul.rise() + 1));
                }
            }
        }
        double stand = top.getY() + 1 + soul.rise();
        double x = top.getX() + 0.5;
        double z = top.getZ() + 0.5;
        if (self && !level.noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(x, stand, z))) {
            return Result.NO_ROOM;
        }
        double depth = self ? Math.max(0, top.getY() + 1 - player.getEyeY()) : 0;
        int firmness = StormlightSupply.firmness(player); // before paying, which may empty the source
        if (!StormlightSupply.pay(player, soul.cost() * (1 + depth * BeadSettings.get().depthCost()))) {
            return Result.NO_STORMLIGHT;
        }
        BlockState firm = SAContent.FIRM_BEADS.get().defaultBlockState()
                .setValue(FirmBeadsBlock.FIRMNESS, Math.clamp(firmness, 0, FirmBeadsBlock.MOST));
        AABB box = new AABB(top);
        for (var e : flush.entrySet()) {
            BlockPos p = e.getKey();
            FirmBeadsBlockEntity.Part part = e.getValue();
            boolean sea = level.getBlockState(p).getOptionalValue(FirmBeadsBlock.SEA).orElse(true);
            place(level, p, firm.setValue(FirmBeadsBlock.SEA, sea), part);
            box = box.minmax(new AABB(p));
            for (int up = 1; up <= soul.rise(); up++) {
                if (level.getBlockState(p.above(up)).isAir()) {
                    place(level, p.above(up), firm.setValue(FirmBeadsBlock.SEA, false), new FirmBeadsBlockEntity.Part(object,
                            facing, part.across(), part.along(), up, part.width(), part.length(), part.height()));
                    box = box.minmax(new AABB(p.above(up)));
                }
            }
        }
        List<Entity> caught = level.getEntities(player, box,
                e -> !e.isPassenger() && !level.noCollision(e, e.getBoundingBox().deflate(1e-3)));
        for (Entity e : caught) {
            e.teleportTo(e.getX(), stand, e.getZ());
        }
        if (self) {
            player.teleportTo(x, stand, z);
            player.resetFallDistance();
        }
        level.playSound(null, top, SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.BLOCKS, 1.2f, 0.6f);
        return Result.SHAPED;
    }

    private static void place(ServerLevel level, BlockPos pos, BlockState firm, FirmBeadsBlockEntity.Part part) {
        level.setBlockAndUpdate(pos, firm);
        if (level.getBlockEntity(pos) instanceof FirmBeadsBlockEntity e) {
            e.set(part);
        }
    }

    /** Feeds a shape more Stormlight: every firm block joined to {@code pos} is as good as new. */
    public static boolean renew(ServerLevel level, Player player, BlockPos pos) {
        Set<BlockPos> joined = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        joined.add(pos);
        open.add(pos);
        while (!open.isEmpty() && joined.size() < MOST_RENEWED) {
            BlockPos p = open.poll();
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (level.isLoaded(n) && level.getBlockState(n).is(SAContent.FIRM_BEADS.get()) && joined.add(n)) {
                    open.add(n);
                }
            }
        }
        int firmness = Math.clamp(StormlightSupply.firmness(player), 0, FirmBeadsBlock.MOST);
        joined.removeIf(p -> level.getBlockState(p).getValue(FirmBeadsBlock.FIRMNESS) >= firmness);
        if (joined.isEmpty()
                || !StormlightSupply.pay(player, joined.size() * BeadSettings.get().renewCostPerBlock())) {
            return false;
        }
        for (BlockPos p : joined) {
            level.setBlockAndUpdate(p, level.getBlockState(p).setValue(FirmBeadsBlock.FIRMNESS, firmness));
        }
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1, 1);
        return true;
    }
}
