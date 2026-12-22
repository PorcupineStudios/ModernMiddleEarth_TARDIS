package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** What a Great Library is built of. A pack changes any of it in the structure's file ({@code palette}). */
public record LibraryPalette(Block wall, Block worn, Block pillar, Block floor, Block border, Block ceiling, Block shelf,
        Block stairs, Block rail, Block seat, Block table, Block carpet, Block glass, Block rib) {
    public static final LibraryPalette DEFAULT = new LibraryPalette(Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS,
            Blocks.STRIPPED_DARK_OAK_LOG, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_DEEPSLATE, Blocks.DARK_OAK_PLANKS,
            Blocks.BOOKSHELF, Blocks.STONE_BRICK_STAIRS, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_STAIRS,
            Blocks.DARK_OAK_SLAB, Blocks.GREEN_CARPET, Blocks.GLASS, Blocks.OXIDIZED_CUT_COPPER);

    public static final Codec<LibraryPalette> CODEC = RecordCodecBuilder.create(i -> i.group(
            block("wall", DEFAULT.wall).forGetter(LibraryPalette::wall),
            block("worn_wall", DEFAULT.worn).forGetter(LibraryPalette::worn),
            block("pillar", DEFAULT.pillar).forGetter(LibraryPalette::pillar),
            block("floor", DEFAULT.floor).forGetter(LibraryPalette::floor),
            block("border", DEFAULT.border).forGetter(LibraryPalette::border),
            block("ceiling", DEFAULT.ceiling).forGetter(LibraryPalette::ceiling),
            block("shelf", DEFAULT.shelf).forGetter(LibraryPalette::shelf),
            block("stairs", DEFAULT.stairs).forGetter(LibraryPalette::stairs),
            block("rail", DEFAULT.rail).forGetter(LibraryPalette::rail),
            block("seat", DEFAULT.seat).forGetter(LibraryPalette::seat),
            block("table", DEFAULT.table).forGetter(LibraryPalette::table),
            block("carpet", DEFAULT.carpet).forGetter(LibraryPalette::carpet),
            block("glass", DEFAULT.glass).forGetter(LibraryPalette::glass),
            block("rib", DEFAULT.rib).forGetter(LibraryPalette::rib)).apply(i, LibraryPalette::new));

    private static com.mojang.serialization.MapCodec<Block> block(String key, Block or) {
        return BuiltInRegistries.BLOCK.byNameCodec().optionalFieldOf(key, or);
    }
}
