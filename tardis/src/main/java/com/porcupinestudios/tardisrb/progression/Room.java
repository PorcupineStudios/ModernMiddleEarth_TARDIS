package com.porcupinestudios.tardisrb.progression;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.condition.Condition;
import com.porcupinestudios.ringbearer.api.condition.Conditions;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/**
 * A room the crew can add ({@code tardis/room}): either a preset room, the structure {@code template} to build, or an
 * empty {@code shell} of a size (Kayla 2026-12-09: rooms built by hand are empty shells "in varieties with some being
 * quite large to allow real bases and megastructures"); its {@code cost}, and extra {@code requirements} on top of the
 * {@code tardis_rb:add_room} feature and the room cap. Rooms are built one after another along the console room's
 * hallways, each where the last ended, pushed out along a corridor of their own when they would overlap another
 * ({@code interior/Rooms}).
 */
public record Room(Optional<ResourceLocation> template, Optional<Shell> shell, Either<ResourceLocation, Cost> cost,
        Optional<Condition> requirements, Optional<List<Direction>> doors) {
    public static final Codec<Room> CODEC = RecordCodecBuilder.<Room>create(i -> i.group(
            ResourceLocation.CODEC.optionalFieldOf("template").forGetter(Room::template),
            Shell.CODEC.optionalFieldOf("shell").forGetter(Room::shell),
            Cost.REF_CODEC.optionalFieldOf("cost", Cost.NONE).forGetter(Room::cost),
            Conditions.CODEC.optionalFieldOf("requirements").forGetter(Room::requirements),
            // the walls corridors may come through, as the template stands (north = its z 0 wall); unset: every wall of
            // a shell, and the walls of a template whose inside is clear behind the doorway (interior/Rooms.doors)
            Direction.CODEC.listOf().optionalFieldOf("doors").forGetter(Room::doors))
            .apply(i, Room::new))
            .validate(r -> r.template.isPresent() == r.shell.isPresent()
                    ? DataResult.error(() -> "a room needs either a template or a shell")
                    : DataResult.success(r));

    /**
     * An empty shell: its outer size ({@code size}: width across the hallway, height, depth along it; the hull is one
     * block thick), and what it is built from ({@code hull}, else the tuning's {@code interior.hull}). Everything inside
     * is the players' own; only the hull is protected.
     */
    public record Shell(int width, int height, int depth, Optional<Hull> hull) {
        public static final Codec<Shell> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(7, 255).fieldOf("width").forGetter(Shell::width),
                Codec.intRange(5, 255).fieldOf("height").forGetter(Shell::height),
                Codec.intRange(5, 255).fieldOf("depth").forGetter(Shell::depth),
                Hull.CODEC.optionalFieldOf("hull").forGetter(Shell::hull))
                .apply(i, Shell::new));
    }
}
