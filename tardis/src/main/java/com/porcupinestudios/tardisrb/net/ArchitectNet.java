package com.porcupinestudios.tardisrb.net;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.core.TardisRecord.Cell;
import com.porcupinestudios.tardisrb.core.TardisRecord.GridSpot;
import com.porcupinestudios.tardisrb.interior.Architect;
import com.porcupinestudios.tardisrb.interior.Grid;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.interior.Rooms;
import com.porcupinestudios.tardisrb.progression.ArchitectTuning;
import com.porcupinestudios.tardisrb.progression.Cost;
import com.porcupinestudios.tardisrb.progression.Room;
import com.porcupinestudios.tardisrb.progression.Energy;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Unlocks;
import com.porcupinestudios.tardisrb.repair.Repairs;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import net.minecraft.core.Vec3i;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The TARDIS Architect screen's traffic (docs/plans/tardis-architect.md): the server sends the grid as it stands
 * ({@link View}); the screen sends back a whole new arrangement ({@link Apply}) or a room to buy ({@link Buy}), and asks
 * to open ({@link Open}, from the Repairs screen). Works only for crew standing in their TARDIS.
 */
public final class ArchitectNet {
    public static BiConsumer<View, IPayloadContext> clientHandler = (view, ctx) -> { };

    private ArchitectNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(ArchitectNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(View.TYPE, View.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientHandler.accept(p, ctx)));
        r.playToServer(Open.TYPE, Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                open(sp);
            }
        }));
        r.playToServer(Apply.TYPE, Apply.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                mine(sp).ifPresent(t -> reply(sp, t, apply(sp, t, p)));
            }
        }));
        r.playToServer(Buy.TYPE, Buy.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                mine(sp).ifPresent(t -> {
                    Repairs.Outcome out = Rooms.add(sp.server, t, p.room(), Optional.of(sp));
                    reply(sp, t, out);
                });
            }
        }));
    }

    private static Optional<TardisRecord> mine(ServerPlayer player) {
        return Interiors.at(player.serverLevel(), player.blockPosition()).filter(t -> com.porcupinestudios.tardisrb.core.Crew.allowed(
                player.server, t, player, com.porcupinestudios.tardisrb.core.Crew.ROOMS));
    }

    /** Opens the Architect for a crew member standing in their TARDIS (or says why it can't). */
    public static Optional<Component> open(ServerPlayer player) {
        Optional<TardisRecord> t = mine(player);
        if (t.isEmpty()) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.architect.not_inside",
                    "Stand inside your TARDIS to use the Architect"));
        }
        Optional<Component> blocked = blocked(player, t.get());
        if (blocked.isPresent()) {
            player.displayClientMessage(blocked.get(), true);
            return blocked;
        }
        PacketDistributor.sendToPlayer(player, view(player, t.get(), ""));
        return Optional.empty();
    }

    private static Optional<Component> blocked(ServerPlayer player, TardisRecord t) {
        if (!Architect.enabled()) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.architect.off",
                    "The Architect is turned off"));
        }
        Unlocks.Result feature = Unlocks.check(player.server, t, Architect.FEATURE, Optional.of(player));
        return feature.allowed() ? Optional.empty() : Optional.of(feature.reason());
    }

    private static void reply(ServerPlayer sp, TardisRecord t, Repairs.Outcome out) {
        String msg = out.done() ? Component.translatableWithFallback("tardis_rb.architect.done", "Done").getString()
                : out.problem().get().getString();
        PacketDistributor.sendToPlayer(sp, view(sp, t, msg));
    }

    private static Repairs.Outcome apply(ServerPlayer sp, TardisRecord t, Apply p) {
        Optional<Component> blocked = blocked(sp, t);
        if (blocked.isPresent()) {
            return new Repairs.Outcome(blocked);
        }
        List<Optional<GridSpot>> spots = new ArrayList<>();
        for (RoomSpot r : p.rooms()) {
            spots.add(r.placed() ? Optional.of(new GridSpot(r.x(), r.z(), r.turns())) : Optional.empty());
        }
        Set<Cell> tiles = new HashSet<>();
        for (int i = 0; i + 1 < p.tiles().size(); i += 2) {
            tiles.add(new Cell(p.tiles().get(i), p.tiles().get(i + 1)));
        }
        Optional<Interiors.Home> home = Interiors.home(sp.server, t);
        if (home.isEmpty()) {
            return new Repairs.Outcome(Optional.of(Component.translatableWithFallback("tardis_rb.room.no_interior",
                    "The interior can't be reached")));
        }
        return Architect.apply(home.get().level(), home.get().origin(), t, new Architect.Proposal(spots, tiles),
                Optional.of(sp));
    }

    /** The grid as it stands for a TARDIS, and the rooms that can be bought. */
    /** {@link #view(ServerLevel, TardisRecord, String, Optional)} as this player sees it (creative: all free). */
    public static View view(ServerPlayer player, TardisRecord t, String message) {
        return view(player.serverLevel(), t, message, Optional.of(player));
    }

    /**
     * The grid as {@code viewer} sees it: rooms they may buy, and whether they pay at all (creative players and commands
     * don't, Kayla 2026-12-10, so the screen neither greys out rooms past the cap nor holds back a change for charge).
     */
    public static View view(ServerLevel level, TardisRecord t, String message, Optional<ServerPlayer> viewer) {
        Optional<Interiors.Home> home = Interiors.home(level.getServer(), t);
        Architect.Scene s = Architect.scene(home.map(Interiors.Home::level).orElse(level),
                home.map(Interiors.Home::origin).orElse(Interiors.origin(t.plot())), t);
        Grid.Geo g = s.geo();
        List<Integer> reserved = new ArrayList<>();
        s.reserved().forEach(c -> {
            reserved.add(c.x());
            reserved.add(c.z());
        });
        List<Integer> ports = new ArrayList<>();
        s.ports().forEach(p -> {
            ports.add(p.cell().x());
            ports.add(p.cell().z());
            ports.add(p.facing().get2DDataValue());
        });
        List<RoomView> rooms = new ArrayList<>();
        Map<Integer, Set<Cell>> legacy = s.legacyCells();
        for (int i = 0; i < s.rooms().size(); i++) {
            TardisRecord.PlacedRoom r = s.rooms().get(i);
            Optional<Vec3i> size = s.sizes().get(i);
            int[] f = size.map(z -> Grid.footprint(g, z, 0)).orElse(new int[] {1, 1});
            boolean shell = TardisContent.room(r.room()).flatMap(Room::shell).isPresent();
            int[] old = {0, 0, -1, -1};
            if (legacy.containsKey(i)) {
                old = bounds(legacy.get(i));
            }
            GridSpot spot = r.grid().orElse(new GridSpot(0, 0, 0));
            rooms.add(new RoomView(roomName(r.room()), f[0], f[1], r.grid().isPresent(), spot.x(), spot.z(),
                    spot.turns(), shell, old[0], old[1], old[2], old[3], doorMask(level.getServer(), r.room())));
        }
        List<Integer> tiles = new ArrayList<>();
        s.tiles().forEach(c -> {
            tiles.add(c.x());
            tiles.add(c.z());
        });
        List<BuyView> buy = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Room> e : new TreeMap<>(TardisContent.get().rooms()).entrySet()) {
            Optional<Vec3i> size = Rooms.size(level.getServer(), e.getValue());
            if (size.isEmpty()) {
                continue;
            }
            int[] f = Grid.footprint(g, size.get(), 0);
            Cost cost = TardisContent.get().cost(e.getValue().cost());
            String why = Rooms.blocked(level.getServer(), t, e.getKey(), viewer).map(Component::getString)
                    .orElse("");
            buy.add(new BuyView(e.getKey(), roomName(e.getKey()), costText(cost), why, f[0], f[1]));
        }
        ArchitectTuning a = TardisContent.tuning().architect();
        return new View(t.name(), g.reach(), a.moveCharge(), a.corridorCharge(), t.energy(a.energy()),
                Energy.nameOf(a.energy()), reserved, ports, rooms,
                tiles, buy, message, com.porcupinestudios.tardisrb.progression.Overrides.free(viewer));
    }

    private static int[] bounds(Set<Cell> cells) {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Cell c : cells) {
            b[0] = Math.min(b[0], c.x());
            b[1] = Math.min(b[1], c.z());
            b[2] = Math.max(b[2], c.x());
            b[3] = Math.max(b[3], c.z());
        }
        return b;
    }

    private static String roomName(ResourceLocation id) {
        return Component.translatableWithFallback("tardis_rb.room_name." + id.getNamespace() + "." + id.getPath(),
                id.getPath()).getString();
    }

    private static String costText(Cost cost) {
        return Repairs.describe(cost);
    }

    // ------------------------------------------------------------------ payloads

    /**
     * A room on the screen: its name, its footprint in cells (unturned), where it is on the grid ({@code placed}, x, z,
     * turns), whether it is an empty shell, and for a room from before the grid the cells under it (old x0, z0, x1,
     * z1; x1 below x0 when there are none).
     */
    /**
     * A room on the grid; {@code doors}: the walls corridors may come through, as its template stands (bits 0 north,
     * 1 east, 2 south, 3 west; turned with {@code turns} like the room).
     */
    public record RoomView(String name, int w, int d, boolean placed, int x, int z, int turns, boolean shell, int oldX0,
            int oldZ0, int oldX1, int oldZ1, int doors) {
        void write(FriendlyByteBuf b) {
            b.writeUtf(name);
            b.writeVarInt(w);
            b.writeVarInt(d);
            b.writeBoolean(placed);
            b.writeInt(x);
            b.writeInt(z);
            b.writeVarInt(turns);
            b.writeBoolean(shell);
            b.writeInt(oldX0);
            b.writeInt(oldZ0);
            b.writeInt(oldX1);
            b.writeInt(oldZ1);
            b.writeVarInt(doors);
        }

        static RoomView read(FriendlyByteBuf b) {
            return new RoomView(b.readUtf(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readInt(), b.readInt(),
                    b.readVarInt(), b.readBoolean(), b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readVarInt());
        }
    }

    /** A room's door walls as {@link RoomView#doors} bits. */
    static int doorMask(net.minecraft.server.MinecraftServer server, ResourceLocation id) {
        int mask = 0;
        Optional<Room> room = TardisContent.room(id);
        if (room.isPresent()) {
            for (net.minecraft.core.Direction d : Rooms.doors(server, room.get())) {
                mask |= 1 << ((d.get2DDataValue() + 2) % 4);         // 2D data: 0 south, 1 west, 2 north, 3 east
            }
        } else {
            mask = 15;
        }
        return mask;
    }

    /** A room that can be bought: its id, name, cost, why it can't be bought now (empty if it can), footprint. */
    public record BuyView(ResourceLocation id, String name, String cost, String blocked, int w, int d) {
        void write(FriendlyByteBuf b) {
            b.writeResourceLocation(id);
            b.writeUtf(name);
            b.writeUtf(cost);
            b.writeUtf(blocked);
            b.writeVarInt(w);
            b.writeVarInt(d);
        }

        static BuyView read(FriendlyByteBuf b) {
            return new BuyView(b.readResourceLocation(), b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt(),
                    b.readVarInt());
        }
    }

    /**
     * The grid for the screen: cells within {@code reach} of the console, the charge rules, the TARDIS's charge, the
     * console room's cells and the ports (x, z, facing as 2D data value) as flat int lists, the rooms, the corridor
     * tiles (x, z pairs), the rooms to buy and a message.
     */
    public record View(String name, int reach, int moveCharge, int corridorCharge, long charge, String energy, List<Integer> reserved,
            List<Integer> ports, List<RoomView> rooms, List<Integer> tiles, List<BuyView> buy, String message,
            boolean free) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(TardisRB.id("architect_view"));
        public static final StreamCodec<FriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> {
            b.writeUtf(v.name);
            b.writeVarInt(v.reach);
            b.writeVarInt(v.moveCharge);
            b.writeVarInt(v.corridorCharge);
            b.writeVarLong(v.charge);
            b.writeUtf(v.energy);
            writeInts(b, v.reserved);
            writeInts(b, v.ports);
            b.writeVarInt(v.rooms.size());
            v.rooms.forEach(r -> r.write(b));
            writeInts(b, v.tiles);
            b.writeVarInt(v.buy.size());
            v.buy.forEach(r -> r.write(b));
            b.writeUtf(v.message);
            b.writeBoolean(v.free);
        }, b -> {
            String name = b.readUtf();
            int reach = b.readVarInt();
            int move = b.readVarInt();
            int corridor = b.readVarInt();
            long charge = b.readVarLong();
            String energy = b.readUtf();
            List<Integer> reserved = readInts(b);
            List<Integer> ports = readInts(b);
            int n = b.readVarInt();
            List<RoomView> rooms = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                rooms.add(RoomView.read(b));
            }
            List<Integer> tiles = readInts(b);
            int m = b.readVarInt();
            List<BuyView> buy = new ArrayList<>();
            for (int i = 0; i < m; i++) {
                buy.add(BuyView.read(b));
            }
            String message = b.readUtf();
            return new View(name, reach, move, corridor, charge, energy, reserved, ports, rooms, tiles, buy, message,
                    b.readBoolean());
        });

        @Override
        public Type<View> type() {
            return TYPE;
        }
    }

    /** Where a room goes ({@code placed} false: a room from before the grid stays where it is). */
    public record RoomSpot(boolean placed, int x, int z, int turns) {}

    /** A whole new arrangement: every room in order, and the corridor tiles as x, z pairs. */
    public record Apply(List<RoomSpot> rooms, List<Integer> tiles) implements CustomPacketPayload {
        public static final Type<Apply> TYPE = new Type<>(TardisRB.id("architect_apply"));
        public static final StreamCodec<FriendlyByteBuf, Apply> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.rooms.size());
            for (RoomSpot r : v.rooms) {
                b.writeBoolean(r.placed());
                b.writeInt(r.x());
                b.writeInt(r.z());
                b.writeVarInt(r.turns());
            }
            writeInts(b, v.tiles);
        }, b -> {
            int n = Math.min(b.readVarInt(), 4096);
            List<RoomSpot> rooms = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                rooms.add(new RoomSpot(b.readBoolean(), b.readInt(), b.readInt(), b.readVarInt()));
            }
            return new Apply(rooms, readInts(b));
        });

        @Override
        public Type<Apply> type() {
            return TYPE;
        }
    }

    public record Buy(ResourceLocation room) implements CustomPacketPayload {
        public static final Type<Buy> TYPE = new Type<>(TardisRB.id("architect_buy"));
        public static final StreamCodec<FriendlyByteBuf, Buy> CODEC = StreamCodec.of(
                (b, v) -> b.writeResourceLocation(v.room), b -> new Buy(b.readResourceLocation()));

        @Override
        public Type<Buy> type() {
            return TYPE;
        }
    }

    public record Open() implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(TardisRB.id("architect_open"));
        public static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.unit(new Open());

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    private static void writeInts(FriendlyByteBuf b, List<Integer> ints) {
        b.writeVarInt(ints.size());
        ints.forEach(b::writeInt);
    }

    private static List<Integer> readInts(FriendlyByteBuf b) {
        int n = Math.min(b.readVarInt(), 1 << 16);
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(b.readInt());
        }
        return out;
    }
}
