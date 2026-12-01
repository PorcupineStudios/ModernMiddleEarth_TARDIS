package com.porcupinestudios.lotrport.world.structure;

import com.porcupinestudios.lotrport.LotrPort;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The structure types {@code lotr_port:lotr} and {@code lotr_port:landmark_site} and their piece types. */
public final class LotrStructures {
    private static final DeferredRegister<StructureType<?>> TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, LotrPort.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, LotrPort.MOD_ID);

    public static final DeferredHolder<StructureType<?>, StructureType<LotrStructure>> LOTR =
            TYPES.register("lotr", () -> () -> LotrStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE =
            PIECES.register("lotr", () -> (StructurePieceType.StructureTemplateType) LotrStructurePiece::new);
    /** A designed place's building site (the Last Homely House, docs/plans/rivendell.md). */
    public static final DeferredHolder<StructureType<?>, StructureType<LandmarkSite>> LANDMARK_SITE =
            TYPES.register("landmark_site", () -> () -> LandmarkSite.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> LANDMARK_PIECE =
            PIECES.register("landmark", () -> (StructurePieceType.ContextlessType) LandmarkPiece::new);

    private LotrStructures() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        PIECES.register(modBus);
    }
}
