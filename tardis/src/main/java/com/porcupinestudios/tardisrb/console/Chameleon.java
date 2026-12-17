package com.porcupinestudios.tardisrb.console;

import com.porcupinestudios.tardisrb.block.ConsoleBlockEntity;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * The chameleon circuit on our console (Kayla 2026-12-11: "add in some additional controls and reorganize our console
 * to fit the chameleon circuit"): the chameleon dial ({@code chameleon}) picks a disguise from those a {@link Circuit}
 * offers, the chameleon lever ({@code chameleon_set}) puts it on the box, and the chameleon button
 * ({@code chameleon_home}) turns the dial back to the disguise the box wears now. Which disguises there are, what one
 * costs and how it goes on is the circuit's: The Cyberman Mod's exteriors come from {@code compat/cyberman}; another
 * mod or a later system of ours registers its own. Nothing is stored but the dial's place (console state
 * {@value #DIAL}); the list is worked out each time.
 */
public final class Chameleon {
    /** Console state: the dial's place in the circuit's list. */
    public static final String DIAL = "chameleon";

    /** One disguise: its id, its name, whether this player has it already, and what it costs to unlock. */
    public record Disguise(ResourceLocation id, Component name, boolean unlocked, String cost) {}

    /** Something that can change how a TARDIS looks from outside. */
    public interface Circuit {
        /** Whether this circuit is fitted in {@code tardis}. */
        boolean fitted(MinecraftServer server, TardisRecord tardis);

        /** The disguises the dial goes through, in a fixed order. */
        List<Disguise> disguises(MinecraftServer server, TardisRecord tardis, Optional<ServerPlayer> player);

        /** The disguise the box wears now. */
        Optional<ResourceLocation> worn(MinecraftServer server, TardisRecord tardis);

        /** Puts {@code disguise} on; says what happened. */
        Component wear(MinecraftServer server, TardisRecord tardis, ResourceLocation disguise,
                Optional<ServerPlayer> player);
    }

    private static final List<Circuit> CIRCUITS = new CopyOnWriteArrayList<>();

    private Chameleon() {}

    public static void addCircuit(Circuit circuit) {
        CIRCUITS.add(circuit);
    }

    public static Optional<Circuit> circuit(MinecraftServer server, TardisRecord tardis) {
        return CIRCUITS.stream().filter(c -> c.fitted(server, tardis)).findFirst();
    }

    /** The disguise the dial points at, if a circuit is fitted and offers any. */
    public static Optional<Disguise> dialled(MinecraftServer server, TardisRecord tardis, ConsoleBlockEntity console,
            Optional<ServerPlayer> player) {
        Optional<Circuit> c = circuit(server, tardis);
        if (c.isEmpty()) {
            return Optional.empty();
        }
        List<Disguise> all = c.get().disguises(server, tardis, player);
        if (all.isEmpty()) {
            return Optional.empty();
        }
        if (!console.hasState(DIAL)) {
            return worn(server, tardis, all, c.get());
        }
        return Optional.of(all.get(Math.floorMod(console.state(DIAL), all.size())));
    }

    private static Optional<Disguise> worn(MinecraftServer server, TardisRecord tardis, List<Disguise> all,
            Circuit c) {
        Optional<ResourceLocation> now = c.worn(server, tardis);
        return all.stream().filter(d -> now.map(d.id()::equals).orElse(false)).findFirst()
                .or(() -> Optional.of(all.get(0)));
    }

    /** What a chameleon control does ({@code chameleon}, {@code chameleon_set}, {@code chameleon_home}). */
    static Component use(MinecraftServer server, TardisRecord tardis, ConsoleBlockEntity console, String action,
            int dir, Optional<ServerPlayer> player) {
        Optional<Circuit> c = circuit(server, tardis);
        if (c.isEmpty()) {
            return Component.translatableWithFallback("tardis_rb.chameleon.none", "No chameleon circuit is fitted");
        }
        List<Disguise> all = c.get().disguises(server, tardis, player);
        if (all.isEmpty()) {
            return Component.translatableWithFallback("tardis_rb.chameleon.empty", "The chameleon circuit knows no disguises");
        }
        int at = console.hasState(DIAL) ? Math.floorMod(console.state(DIAL), all.size())
                : all.indexOf(worn(server, tardis, all, c.get()).get());
        switch (action) {
            case "chameleon" -> {
                at = Math.floorMod(at + dir, all.size());
                console.setState(DIAL, at);
                return describe(server, tardis, all.get(at), c.get());
            }
            case "chameleon_home" -> {
                at = all.indexOf(worn(server, tardis, all, c.get()).get());
                console.setState(DIAL, at);
                return Component.translatableWithFallback("tardis_rb.chameleon.home", "Dial back on %s",
                        all.get(at).name());
            }
            default -> {
                Disguise d = all.get(at);
                if (c.get().worn(server, tardis).map(d.id()::equals).orElse(false)) {
                    return Component.translatableWithFallback("tardis_rb.chameleon.already", "Already disguised as %s",
                            d.name());
                }
                return c.get().wear(server, tardis, d.id(), player);
            }
        }
    }

    private static Component describe(MinecraftServer server, TardisRecord tardis, Disguise d, Circuit c) {
        if (c.worn(server, tardis).map(d.id()::equals).orElse(false)) {
            return Component.translatableWithFallback("tardis_rb.chameleon.worn", "Disguise: %s (worn now)", d.name());
        }
        return d.unlocked() || d.cost().isEmpty()
                ? Component.translatableWithFallback("tardis_rb.chameleon.pick", "Disguise: %s", d.name())
                : Component.translatableWithFallback("tardis_rb.chameleon.locked", "Disguise: %s (unlock: %s)",
                        d.name(), d.cost());
    }

    /** The monitor's line for the outside station: what the box wears and what the dial points at. */
    public static String readout(MinecraftServer server, TardisRecord tardis, ConsoleBlockEntity console) {
        Optional<Circuit> c = circuit(server, tardis);
        if (c.isEmpty()) {
            return "none fitted";
        }
        List<Disguise> all = c.get().disguises(server, tardis, Optional.empty());
        Optional<ResourceLocation> now = c.get().worn(server, tardis);
        String worn = all.stream().filter(d -> now.map(d.id()::equals).orElse(false)).findFirst()
                .map(d -> d.name().getString()).orElse(now.map(ResourceLocation::getPath).orElse("?"));
        Optional<Disguise> dial = dialled(server, tardis, console, Optional.empty());
        return dial.filter(d -> !now.map(d.id()::equals).orElse(false))
                .map(d -> worn + " > " + d.name().getString()).orElse(worn);
    }
}
