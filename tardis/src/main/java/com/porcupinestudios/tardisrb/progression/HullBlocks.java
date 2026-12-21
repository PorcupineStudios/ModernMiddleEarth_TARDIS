package com.porcupinestudios.tardisrb.progression;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A {@link Hull} with its blocks looked up and dressed in a theme ({@code interior/Themes.Applied#hull}): what shells,
 * corridors and ducts are actually built from.
 */
public record HullBlocks(BlockState wall, BlockState floor, BlockState ceiling, BlockState light, int lightSpacing,
        BlockState ductWall, BlockState grating) {
    /** The hull's blocks as they stand in the base theme (no swap). */
    public static HullBlocks of(Hull hull) {
        return new HullBlocks(Hull.state(hull.wall()), Hull.state(hull.floor()), Hull.state(hull.ceiling()),
                Hull.state(hull.light()), hull.lightSpacing(), Hull.state(hull.ductWall()),
                Hull.state(hull.grating()));
    }

    /** The blocks the hull itself is made of (protected where they make a hull; the grating never is). */
    public Set<Block> blocks() {
        return new HashSet<>(List.of(wall.getBlock(), floor.getBlock(), ceiling.getBlock(), light.getBlock(),
                ductWall.getBlock()));
    }

    /** Every part in a fixed order (wall, floor, ceiling, light, duct wall, grating), for restyling by part. */
    public List<BlockState> parts() {
        return List.of(wall, floor, ceiling, light, ductWall, grating);
    }
}
