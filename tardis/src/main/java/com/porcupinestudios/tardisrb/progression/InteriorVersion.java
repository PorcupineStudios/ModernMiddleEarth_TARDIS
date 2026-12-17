package com.porcupinestudios.tardisrb.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * One version of the console room a TARDIS can be regenerated into (Kayla 2026-12-10: "the whole point is to be able
 * to select between each version (original, broken, create)"; interior/Regenerator): its {@code id}, the name the
 * Regenerator shows, the console room's structure, the console style it dresses the console in (empty: the tuning's
 * {@code console.style}) and whether the console draws its own arches ({@code console_shell}, off where the room has
 * its own ceiling) and the room and corridor {@code theme} added rooms are built in. Listed in tuning
 * {@code interior.versions}, so a pack adds its own.
 */
public record InteriorVersion(String id, String name, ResourceLocation room, Optional<String> consoleStyle,
        boolean consoleShell, Optional<ResourceLocation> theme) {
    public static final Codec<InteriorVersion> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(InteriorVersion::id),
            Codec.STRING.fieldOf("name").forGetter(InteriorVersion::name),
            ResourceLocation.CODEC.fieldOf("room").forGetter(InteriorVersion::room),
            Codec.STRING.optionalFieldOf("console_style").forGetter(InteriorVersion::consoleStyle),
            Codec.BOOL.optionalFieldOf("console_shell", true).forGetter(InteriorVersion::consoleShell),
            // the room and corridor theme rooms are built in (tardis/theme, interior/Themes); unset: the base theme
            ResourceLocation.CODEC.optionalFieldOf("theme").forGetter(InteriorVersion::theme))
            .apply(i, InteriorVersion::new));

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("tardis_rb", path);
    }

    public static final List<InteriorVersion> DEFAULTS = List.of(
            new InteriorVersion("original", "Original", id("interior/console_room_capaldi"), Optional.empty(), true,
                    Optional.of(id("standard"))),
            new InteriorVersion("broken", "Broken", id("interior/console_room_wreck"), Optional.of("tardis_rb:wreck"),
                    false, Optional.of(id("wreck"))),
            new InteriorVersion("create", "Create", id("interior/console_room_create"),
                    Optional.of("tardis_rb:create"), false, Optional.of(id("create"))));
}
