package com.porcupinestudios.tardisrb.net;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.interior.Regenerator;
import com.porcupinestudios.tardisrb.progression.Energy;
import com.porcupinestudios.tardisrb.progression.InteriorVersion;
import com.porcupinestudios.tardisrb.progression.RegenTuning;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Unlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The Regenerator screen's traffic (docs/regenerator.md): the screen asks to open ({@link Open}, from the Repairs
 * screen) and to run a mode ({@link Run}: scan, regenerate, force); the server answers with the state
 * ({@link State}), and the blocks in the way, which the client outlines red. Crew standing in their TARDIS only.
 */
public final class RegenNet {
    public static BiConsumer<State, IPayloadContext> clientHandler = (state, ctx) -> { };

    private RegenNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(RegenNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(State.TYPE, State.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientHandler.accept(p, ctx)));
        r.playToServer(Open.TYPE, Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                open(sp);
            }
        }));
        r.playToServer(Run.TYPE, Run.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                run(sp, Regenerator.Mode.values()[Math.floorMod(p.mode(), Regenerator.Mode.values().length)],
                        p.version());
            }
        }));
    }

    private static Optional<TardisRecord> mine(ServerPlayer player) {
        return Interiors.at(player.serverLevel(), player.blockPosition()).filter(t -> com.porcupinestudios.tardisrb.core.Crew.allowed(
                player.server, t, player, com.porcupinestudios.tardisrb.core.Crew.ROOMS));
    }

    /** Why a player can't use the Regenerator here, if they can't. */
    public static Optional<Component> blocked(ServerPlayer player) {
        Optional<TardisRecord> t = mine(player);
        if (t.isEmpty()) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.regenerator.not_inside",
                    "Stand inside your TARDIS to use the Regenerator"));
        }
        Unlocks.Result feature = Unlocks.check(player.server, t.get(), Regenerator.FEATURE, Optional.of(player));
        return feature.allowed() ? Optional.empty() : Optional.of(feature.reason());
    }

    /** Opens the Regenerator screen (or says why it can't). */
    public static Optional<Component> open(ServerPlayer player) {
        Optional<Component> blocked = blocked(player);
        if (blocked.isPresent()) {
            player.displayClientMessage(blocked.get(), true);
            return blocked;
        }
        TardisRecord t = mine(player).orElseThrow();
        PacketDistributor.sendToPlayer(player, state(t, true, false, "", -1, 0, List.of()));
        return Optional.empty();
    }

    /** Starts a job for the player's TARDIS; the state comes back when it ends. */
    public static Optional<Component> run(ServerPlayer player, Regenerator.Mode mode, String version) {
        Optional<Component> blocked = blocked(player);
        if (blocked.isPresent()) {
            player.displayClientMessage(blocked.get(), true);
            return blocked;
        }
        TardisRecord t = mine(player).orElseThrow();
        Optional<InteriorVersion> to = Interiors.version(version);
        if (to.isEmpty()) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.regenerator.no_version",
                    "No interior version %s", version));
        }
        Optional<Interiors.Home> home = Interiors.home(player.server, t);
        if (home.isEmpty()) {
            Component none = Component.translatableWithFallback("tardis_rb.room.no_interior",
                    "The interior can't be reached");
            player.displayClientMessage(none, true);
            return Optional.of(none);
        }
        java.util.function.Supplier<Optional<Component>> go = () -> Regenerator.start(home.get().level(),
                home.get().origin(), t, mode, to.get(),
                report -> {
                    if (!player.hasDisconnected()) {
                        PacketDistributor.sendToPlayer(player, state(t, report));
                    }
                });
        // a creative player's run is free, like a command's (Overrides)
        Optional<Component> problem = com.porcupinestudios.tardisrb.progression.Overrides.creative(Optional.of(player))
                ? com.porcupinestudios.tardisrb.progression.Overrides.asCommand(go) : go.get();
        PacketDistributor.sendToPlayer(player, state(t, false, problem.isEmpty(), problem.map(Component::getString)
                .orElse(Component.translatableWithFallback("tardis_rb.regenerator.working", "Working...").getString()),
                -1, 0, List.of()));
        return problem;
    }

    /** The state for the screen, with the versions and the one this TARDIS is now. */
    static State state(TardisRecord t, boolean open, boolean busy, String message, int changes, long cost,
            List<Long> blockers) {
        RegenTuning r = TardisContent.tuning().interior().regenerator();
        List<String> versions = new ArrayList<>();
        for (InteriorVersion v : Interiors.versions()) {
            versions.add(v.id());
            versions.add(v.name());
        }
        return new State(open, busy, message, changes, cost, Energy.nameOf(r.energy()), t.energy(r.energy()),
                blockers, r.highlightSeconds(), versions, Interiors.version(t).map(InteriorVersion::id).orElse(""));
    }

    static State state(TardisRecord t, Regenerator.Report report) {
        String msg = report.problem().map(Component::getString).orElseGet(() -> switch (report.mode()) {
            case SCAN -> report.blockers().isEmpty()
                    ? Component.translatableWithFallback("tardis_rb.regenerator.clear",
                            "Nothing in the way: %s blocks would change", report.changes()).getString()
                    : Component.translatableWithFallback("tardis_rb.regenerator.found",
                            "%s of your blocks are in the way (outlined red)", report.blockers().size()).getString();
            case REGENERATE, FORCE -> Component.translatableWithFallback("tardis_rb.regenerator.done",
                    "Regenerated as %s: %s blocks changed", Interiors.version(report.version())
                            .map(InteriorVersion::name).orElse(report.version()), report.changes()).getString();
        });
        List<Long> blockers = new ArrayList<>();
        if (!report.applied()) {                              // once forced, nothing is in the way any more
            report.blockers().forEach(p -> blockers.add(p.asLong()));
        }
        return state(t, false, false, msg, report.changes(), report.cost(), blockers);
    }

    /** Asks the server to open the screen. */
    public record Open() implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(TardisRB.id("regen_open"));
        public static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.unit(new Open());

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Runs a mode ({@link Regenerator.Mode} ordinal) into a console room version (its id). */
    public record Run(int mode, String version) implements CustomPacketPayload {
        public static final Type<Run> TYPE = new Type<>(TardisRB.id("regen_run"));
        public static final StreamCodec<FriendlyByteBuf, Run> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.mode);
            b.writeUtf(v.version);
        }, b -> new Run(b.readVarInt(), b.readUtf(64)));

        @Override
        public Type<Run> type() {
            return TYPE;
        }
    }

    /**
     * The screen's state: {@code open} opens it, {@code busy} a job is running, the message, the blocks a job changes
     * ({@code -1} none yet) and its cost, the energy's name and how much the TARDIS has, the blocks in the way
     * (packed positions), how long to outline them, the versions (id, name pairs) and the one the TARDIS is now.
     */
    public record State(boolean open, boolean busy, String message, int changes, long cost, String energy, long has,
            List<Long> blockers, int highlightSeconds, List<String> versions, String current)
            implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(TardisRB.id("regen_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of((b, v) -> {
            b.writeBoolean(v.open);
            b.writeBoolean(v.busy);
            b.writeUtf(v.message);
            b.writeVarInt(v.changes);
            b.writeVarLong(v.cost);
            b.writeUtf(v.energy);
            b.writeVarLong(v.has);
            int n = Math.min(v.blockers.size(), 4096);
            b.writeVarInt(n);
            for (int i = 0; i < n; i++) {
                b.writeLong(v.blockers.get(i));
            }
            b.writeVarInt(v.highlightSeconds);
            b.writeVarInt(v.versions.size());
            v.versions.forEach(b::writeUtf);
            b.writeUtf(v.current);
        }, b -> {
            boolean open = b.readBoolean();
            boolean busy = b.readBoolean();
            String message = b.readUtf();
            int changes = b.readVarInt();
            long cost = b.readVarLong();
            String energy = b.readUtf();
            long has = b.readVarLong();
            int n = Math.min(b.readVarInt(), 4096);
            List<Long> blockers = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                blockers.add(b.readLong());
            }
            int seconds = b.readVarInt();
            int m = Math.min(b.readVarInt(), 256);
            List<String> versions = new ArrayList<>();
            for (int i = 0; i < m; i++) {
                versions.add(b.readUtf());
            }
            return new State(open, busy, message, changes, cost, energy, has, blockers, seconds, versions,
                    b.readUtf());
        });

        public List<BlockPos> positions() {
            return blockers.stream().map(BlockPos::of).toList();
        }

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }
}
