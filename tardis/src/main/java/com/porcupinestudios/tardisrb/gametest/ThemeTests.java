package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Grid;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.interior.Protection;
import com.porcupinestudios.tardisrb.interior.Rooms;
import com.porcupinestudios.tardisrb.interior.Themes;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Room and corridor themes (Kayla 2026-12-17, interior/Themes): rooms are built in their TARDIS's theme by swapping
 * the base theme's blocks 1 for 1, and change over in place when the theme changes, leaving the players' own blocks.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ThemeTests {
    private static final ResourceLocation LIBRARY = TardisRB.id("library");
    private static final ResourceLocation CLOSET = TardisRB.id("shell_closet");

    private ThemeTests() {}

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
    }

    /**
     * Done-when: a TARDIS on the Create version builds a library and a closet shell in the Create theme (the library's
     * dark oak floor as spruce, the closet's wall panels as weathered iron, its light a lit copper bulb), protected as
     * built; regenerated back to the original theme, both turn back in place and a block a player put in the closet
     * stays.
     */
    @GameTest(template = "platform", timeoutTicks = 200)
    public static void roomsAreBuiltInTheirThemeAndRestyleInPlace(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RepairLoopTests.crew(helper, "themes");
        TardisRecord t = TardisManager.get(server).create(server, "Theme test", Optional.of(player.getUUID()));
        BlockPos origin = helper.absolutePos(new BlockPos(0, 200, 0));
        Interiors.build(level, origin, server.getStructureManager().get(TardisContent.tuning().interior().room())
                .orElseThrow());
        Interiors.setVersion(t, "create");
        helper.assertTrue(Themes.wanted(t, Themes.room(LIBRARY)).equals(TardisRB.id("create")),
                "the Create version's rooms aren't in the Create theme: " + Themes.wanted(t, Themes.room(LIBRARY)));
        t.passMilestone(TardisRB.id("restored_core"));
        t.passMilestone(TardisRB.id("void_anchor"));
        for (String repair : new String[] {"rooms_1", "rooms_2", "rooms_3", "power_1", "power_2", "power_3"}) {
            t.applyRepair(TardisRB.id(repair), TardisContent.repair(TardisRB.id(repair)).orElseThrow());
        }
        for (ResourceLocation id : new ResourceLocation[] {LIBRARY, CLOSET}) {
            t.addCharge(1000);
            FlightReady.energy(t);
            RepairLoopTests.give(player, TardisContent.get().cost(TardisContent.room(id).orElseThrow().cost()));
            var added = Rooms.add(level, origin, t, id, Optional.of(player));
            helper.assertTrue(added.done(), id + ": " + added.problem().map(c -> c.getString()).orElse(""));
        }
        helper.assertTrue(t.rooms().stream().allMatch(r -> r.theme().equals(Optional.of(TardisRB.id("create")))),
                "the rooms don't record their theme");
        Rooms.Placement library = Rooms.placement(server, origin, t.rooms().get(0)).orElseThrow();
        Rooms.Placement closet = Rooms.placement(server, origin, t.rooms().get(1)).orElseThrow();

        // a dark oak plank of the library's template, as spruce now
        BlockPos plank = null;
        for (Map.Entry<BlockPos, BlockState> e : Themes.states(server, TardisContent.room(LIBRARY).orElseThrow()
                .template().orElseThrow()).entrySet()) {
            if (e.getValue().is(Blocks.DARK_OAK_PLANKS)) {
                BlockPos l = e.getKey();
                BlockPos w = library.at(l.getX(), l.getY(), l.getZ());
                if (!level.getBlockState(w).is(TardisBlocks.DUCT_GRATING.get())) {
                    plank = w;
                    break;
                }
            }
        }
        helper.assertTrue(plank != null, "the library template has no dark oak planks");
        helper.assertTrue(level.getBlockState(plank).is(Blocks.SPRUCE_PLANKS),
                "the library's plank is " + level.getBlockState(plank));
        helper.assertTrue(Protection.built(level, origin, t, plank, Blocks.SPRUCE_PLANKS),
                "the swapped plank isn't protected");
        BlockPos wall = closet.at(0, 2, 1);           // off the doorway lane
        helper.assertTrue(level.getBlockState(wall).is(block("create:weathered_iron_block")),
                "the closet's wall is " + level.getBlockState(wall));
        helper.assertTrue(Protection.built(level, origin, t, wall, level.getBlockState(wall).getBlock()),
                "the closet's themed wall isn't protected");
        BlockPos light = closet.at(4, closet.size().getY() - 1, 4);
        BlockState bulb = level.getBlockState(light);
        helper.assertTrue(bulb.is(Blocks.WAXED_COPPER_BULB) && bulb.getValue(BlockStateProperties.LIT),
                "the closet's light is " + bulb);
        BlockPos mine = closet.at(4, 1, 4);
        level.setBlockAndUpdate(mine, block("create:weathered_iron_block").defaultBlockState());

        // back to the original: what was built turns back, what the player put stays
        Interiors.setVersion(t, "original");
        Themes.restyle(level, origin, t);
        helper.assertTrue(level.getBlockState(plank).is(Blocks.DARK_OAK_PLANKS),
                "the library's plank didn't turn back: " + level.getBlockState(plank));
        helper.assertTrue(level.getBlockState(wall).is(TardisBlocks.WALL_PANEL.get()),
                "the closet's wall didn't turn back: " + level.getBlockState(wall));
        helper.assertTrue(level.getBlockState(mine).is(block("create:weathered_iron_block")),
                "the player's block was restyled: " + level.getBlockState(mine));
        helper.assertTrue(t.rooms().stream().allMatch(r -> r.theme().equals(Optional.of(TardisRB.id("standard")))),
                "the rooms don't record their new theme");
        helper.assertTrue(TardisContent.get().problems().stream().noneMatch(p -> p.startsWith("theme")),
                "theme data problems: " + TardisContent.get().problems());

        List<BoundingBox> boxes = new ArrayList<>(List.of(Grid.box(library), Grid.box(closet),
                new BoundingBox(origin.getX() - 24, origin.getY() - 8, origin.getZ() - 32, origin.getX() + 24,
                        origin.getY() + 18, origin.getZ() + 16)));
        for (TardisRecord.Cell c : t.corridors()) {
            BlockPos m = Grid.geo(origin).cellMin(c);
            boxes.add(new BoundingBox(m.getX(), m.getY() - 4, m.getZ(), m.getX() + 8, m.getY() + 6, m.getZ() + 8));
        }
        ShellTests.clear(level, boxes);
        helper.succeed();
    }
}
