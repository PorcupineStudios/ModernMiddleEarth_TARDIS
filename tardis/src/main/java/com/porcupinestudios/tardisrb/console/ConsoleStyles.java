package com.porcupinestudios.tardisrb.console;

import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.resources.ResourceLocation;

/**
 * Which interior style dresses each part of a TARDIS (docs/plans/console-redesign.md, section 5). A style gives every
 * control kind its model ({@code assets/<ns>/console/style/<style>.json}); the layout never changes with it.
 * <p>
 * Built for a patchwork: the question is always asked per part ({@link #panel}: {@code console/panel/<k>}), so a
 * resolver that answers each repaired part with the style of the dimension it was repaired with needs no change
 * here. Until one is registered, every part takes the tuning's {@code console.style} (the Create style). Moves to the
 * shared API with the interior style system (plan phase 4).
 */
public final class ConsoleStyles {
    /** Answers the style of one part of a TARDIS, or empty to leave it to the next resolver. */
    @FunctionalInterface
    public interface Resolver {
        Optional<ResourceLocation> style(TardisRecord tardis, String part);
    }

    private static final List<Resolver> RESOLVERS = new CopyOnWriteArrayList<>();

    private ConsoleStyles() {}

    /** Adds a resolver; the first one registered that answers wins. */
    public static void register(Resolver resolver) {
        RESOLVERS.add(resolver);
    }

    /** The part name of the console's body (with its rotor). */
    public static final String BODY = "console/body";

    /** The part name of console panel {@code k} (0-5). */
    public static String panel(int k) {
        return "console/panel/" + k;
    }

    /** The style id of one part of this TARDIS. */
    public static String style(TardisRecord tardis, String part) {
        for (Resolver r : RESOLVERS) {
            Optional<ResourceLocation> s = r.style(tardis, part);
            if (s.isPresent()) {
                return s.get().toString();
            }
        }
        // the console room version's style (interior/Interiors.version), else the tuning's
        return com.porcupinestudios.tardisrb.interior.Interiors.version(tardis)
                .flatMap(com.porcupinestudios.tardisrb.progression.InteriorVersion::consoleStyle)
                .orElse(TardisContent.tuning().console().style());
    }
}
