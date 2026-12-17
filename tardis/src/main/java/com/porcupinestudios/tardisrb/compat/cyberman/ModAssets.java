package com.porcupinestudios.tardisrb.compat.cyberman;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;

/**
 * Files under {@code assets/} of any mod, read on either side. The Cyberman Mod's server looks for an exterior's model and
 * door animation with a class resource, which in NeoForge's module layer only finds files in its own jar, so an exterior
 * another mod ships as data (our steampunk one) was "missing geometry" and fell back to their TT Capsule. The mixins
 * {@code DoorGeometryMixin} and {@code TardisExteriorsMixin} ask here for every namespace but theirs.
 */
public final class ModAssets {
    private static final Map<ResourceLocation, Optional<Path>> PATHS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Optional<JsonObject>> JSON = new ConcurrentHashMap<>();

    private ModAssets() {}

    /** Whether The Cyberman Mod would find this file itself (its own namespace). */
    public static boolean theirs(ResourceLocation id) {
        return id == null || id.getNamespace().equals("cybermanmod");
    }

    /** The file {@code assets/<namespace>/<path>}: from the mod named like the namespace, else the first mod that has it. */
    public static Optional<Path> find(ResourceLocation id) {
        return PATHS.computeIfAbsent(id, key -> {
            IModFileInfo own = ModList.get().getModFileById(key.getNamespace());
            Optional<Path> found = own == null ? Optional.empty() : in(own, key);
            if (found.isPresent()) {
                return found;
            }
            return ModList.get().getModFiles().stream().map(f -> in(f, key)).flatMap(Optional::stream).findFirst();
        });
    }

    /** That file as a JSON object, if it is there and reads. */
    public static Optional<JsonObject> json(ResourceLocation id) {
        return JSON.computeIfAbsent(id, key -> find(key).flatMap(path -> {
            try (Reader in = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                return Optional.of(JsonParser.parseReader(in).getAsJsonObject());
            } catch (IOException | RuntimeException e) {
                return Optional.empty();
            }
        }));
    }

    private static Optional<Path> in(IModFileInfo file, ResourceLocation id) {
        try {
            Path path = file.getFile().findResource("assets", id.getNamespace(), id.getPath());
            return Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }
}
