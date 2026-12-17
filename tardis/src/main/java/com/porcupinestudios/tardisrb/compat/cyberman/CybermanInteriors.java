package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.interior.Regenerator;
import net.minecraft.core.registries.BuiltInRegistries;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisInteriorDefinition;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisInteriorTemplateLoader;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisInteriorTemplateLoaders;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import java.io.IOException;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Our interiors inside The Cyberman Mod's TARDIS (Kayla 2026-12-11: "my interior ... their flight and exterior and door").
 * Registers the interior template type {@code tardis_rb:structure}: a {@code cybermanmod:tardis_interior} data entry
 * with that type names one of our structure files (the Create console room, later the dead-TARDIS wreck), and their
 * TARDIS builds it in its own interior dimension at the machine's origin. Our own interior door is taken out, because
 * their door (data {@code door}) stands in its place and carries their portal.
 */
final class CybermanInteriors {

    static final ResourceLocation TYPE = TardisRB.id("structure");

    private CybermanInteriors() {}

    static void register() {
        TardisInteriorTemplateLoaders.register(new Loader());
        // their door and monitor stand in our rooms; our room's own door was taken out for theirs
        Regenerator.addKeep((have, fresh) -> fresh.is(TardisBlocks.INTERIOR_DOOR.get())
                || BuiltInRegistries.BLOCK.getKey(have.getBlock()).getNamespace().equals(CybermanCompat.MOD_ID));
    }

    private static final class Loader implements TardisInteriorTemplateLoader {
        @Override
        public ResourceLocation type() {
            return TYPE;
        }

        @Override
        public void place(ServerLevel level, TardisSavedData.Machine machine, TardisInteriorDefinition def)
                throws IOException {
            ResourceLocation id = def.template().resolvedLocation();
            StructureTemplate template = level.getStructureManager().get(id)
                    .orElseThrow(() -> new IOException("No structure " + id + " for TARDIS interior"));
            StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(def.template().rotation());
            BlockPos origin = machine.origin;
            if (!template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS)) {
                throw new IOException("Structure " + id + " could not be placed at " + origin);
            }
            for (StructureTemplate.StructureBlockInfo door : template.filterBlocks(origin, settings,
                    TardisBlocks.INTERIOR_DOOR.get())) {
                level.setBlock(door.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }
}
