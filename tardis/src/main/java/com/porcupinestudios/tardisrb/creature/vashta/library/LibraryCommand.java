package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Cell;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Room;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/** {@code /great_library}: build one here, say what is where, work its lights and machines, wake
 * the core, forget what was done. */
final class LibraryCommand {
    private static final SimpleCommandExceptionType OUTSIDE = new SimpleCommandExceptionType(
            Component.translatableWithFallback("tardis_rb.great_library.command.outside", "Not in a Great Library"));

    private LibraryCommand() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("great_library").requires(s -> s.hasPermission(2))
                .then(Commands.literal("build").executes(c -> built(c.getSource(),
                                c.getSource().getLevel().random.nextLong()))
                        .then(Commands.argument("seed", LongArgumentType.longArg()).executes(c -> built(c.getSource(),
                                LongArgumentType.getLong(c, "seed")))))
                .then(Commands.literal("info").executes(c -> {
                    Library lib = here(c.getSource());
                    LibraryPlan plan = lib.plan();
                    LibraryMemory.Entry e = LibraryMemory.get(c.getSource().getServer()).of(lib);
                    c.getSource().sendSuccess(() -> Component.literal("phase " + e.phase().getSerializedName()
                            + ", saves " + e.saves() + ", returned " + e.returned + ", core " + lib.core().toShortString()),
                            false);
                    for (int f = 0; f < plan.floors(); f++) {
                        StringBuilder s = new StringBuilder("floor " + (f + 1) + ":");
                        for (Room r : new Room[] {Room.LIGHTS, Room.STAIRS, Room.RETURNS, Room.NEST, Room.CAMP}) {
                            plan.find(f, r).ifPresent(cell -> s.append(' ').append(r.name().toLowerCase(
                                    java.util.Locale.ROOT)).append(' ').append(cell.number()).append(" (")
                                    .append(lib.at(cell, 8, 1, 3).toShortString()).append(')'));
                        }
                        s.append(" volume ").append(plan.volumes().get(f).number()).append(" (")
                                .append(lib.shelf(plan.volumes().get(f)).toShortString()).append(')');
                        c.getSource().sendSuccess(() -> Component.literal(s.toString()), false);
                    }
                    return 1;
                }))
                .then(Commands.literal("wake").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Library lib = here(c.getSource());
                    lib.plan().volumes().forEach(v -> Libraries.bringBack(p, lib, v.index()));
                    return 1;
                }))
                .then(Commands.literal("lights").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Library lib = here(c.getSource());
                    LibraryMemory.get(p.server).change(lib).lights.remove(lib.cell(p.blockPosition()).orElseThrow().floor());
                    Libraries.switchOn(p, lib, lib.cell(p.blockPosition()).orElseThrow().floor());
                    return 1;
                }))
                .then(Commands.literal("talk").executes(c -> {
                    // to the machine nearest the player
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    BlockPos at = p.blockPosition();
                    return BlockPos.findClosestMatch(at, 6, 3, b -> p.serverLevel().getBlockState(b)
                            .is(LibraryContent.NODE.get()) || p.serverLevel().getBlockState(b)
                            .is(LibraryContent.CORE.get())).map(b -> {
                                LibraryTalk.open(p, b);
                                return 1;
                            }).orElse(0);
                }))
                .then(Commands.literal("reset").executes(c -> {
                    Library lib = here(c.getSource());
                    LibraryMemory.get(c.getSource().getServer()).forget(lib);
                    lib.door().forEach(b -> c.getSource().getLevel().setBlockAndUpdate(b,
                            LibraryContent.DOOR.get().defaultBlockState()));
                    return 1;
                })));
    }

    private static int built(CommandSourceStack source, long seed) {
        Library lib = build(source.getLevel(), BlockPos.containing(source.getPosition()), seed);
        source.sendSuccess(() -> Component.translatableWithFallback("tardis_rb.great_library.command.built",
                "Built a Great Library, its hall at %s", lib.at(lib.plan().middle(0), 8,
                        lib.surface() - lib.origin().getY() + 1, 8).toShortString()), true);
        return 1;
    }

    private static Library here(CommandSourceStack source) throws CommandSyntaxException {
        return Libraries.at(source.getLevel(), BlockPos.containing(source.getPosition())).orElseThrow(OUTSIDE::create);
    }

    /**
     * Builds a library with its hall's floor under {@code hall}, whatever the ground: every block placed at once, and
     * the chunks told of it as if it had always been there.
     */
    static Library build(ServerLevel level, BlockPos hall, long seed) {
        LibraryStructure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).stream()
                .filter(LibraryStructure.class::isInstance).map(LibraryStructure.class::cast).findFirst().orElseThrow();
        ChunkPos middle = new ChunkPos(hall);
        StructurePiecesBuilder b = new StructurePiecesBuilder();
        structure.pieces(b, seed, middle, hall.getY() - 1 - LibraryStructure.FLIGHT * 2, hall.getY() - 1);
        StructureStart start = new StructureStart(structure, middle, 0, b.build());
        BoundingBox box = start.getBoundingBox();
        ChunkPos.rangeClosed(new ChunkPos(new BlockPos(box.minX(), 0, box.minZ())),
                new ChunkPos(new BlockPos(box.maxX(), 0, box.maxZ()))).forEach(at -> {
                    level.getChunk(at.x, at.z);
                    start.placeInChunk(level, level.structureManager(), level.getChunkSource().getGenerator(),
                            RandomSource.create(seed), new BoundingBox(at.getMinBlockX(), level.getMinBuildHeight(),
                                    at.getMinBlockZ(), at.getMaxBlockX(), level.getMaxBuildHeight(), at.getMaxBlockZ()),
                            at);
                    level.getChunk(at.x, at.z).addReferenceForStructure(structure, middle.toLong());
                });
        level.getChunk(middle.x, middle.z).setStartForStructure(structure, start);
        // a generated chunk joins its fences up later by itself; one that is already there doesn't
        BlockPos.betweenClosedStream(box).forEach(at -> {
            var state = level.getBlockState(at);
            if (state.getBlock() instanceof net.minecraft.world.level.block.CrossCollisionBlock) {
                level.setBlock(at, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(state, level, at), 2);
            }
        });
        return ((LibraryPiece) start.getPieces().getFirst()).library();
    }
}
