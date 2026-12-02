package com.porcupinestudios.tardisrb.net;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The personal time gear's traffic (time/gear): the time HUD's status, the Chrono-Glasses' view of the past (its
 * playhead, the past's blocks over the present's, the ghosts of the moment), the timeline screen and the Time Watch.
 * The client side sets the handlers; nothing here names a client class.
 */
public final class TimeNet {
    // ------------------------------------------------------------------ client handlers (set by the client)
    public static Consumer<Status> statusHandler = p -> { };
    public static Consumer<View> viewHandler = p -> { };
    public static Consumer<Overlay> overlayHandler = p -> { };
    public static Consumer<Ghosts> ghostHandler = p -> { };
    public static Consumer<Timeline> timelineHandler = p -> { };
    public static Consumer<Watch> watchHandler = p -> { };
    public static Consumer<Transit> transitHandler = p -> { };
    public static Consumer<Levels> levelsHandler = p -> { };
    /** Server side: what a client's control asks (time/gear sets it). */
    public static BiConsumer<ServerPlayer, Control> controlHandler = (p, c) -> { };

    private TimeNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(TimeNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(Status.TYPE, Status.CODEC, (p, ctx) -> ctx.enqueueWork(() -> statusHandler.accept(p)));
        r.playToClient(View.TYPE, View.CODEC, (p, ctx) -> ctx.enqueueWork(() -> viewHandler.accept(p)));
        r.playToClient(Overlay.TYPE, Overlay.CODEC, (p, ctx) -> ctx.enqueueWork(() -> overlayHandler.accept(p)));
        r.playToClient(Ghosts.TYPE, Ghosts.CODEC, (p, ctx) -> ctx.enqueueWork(() -> ghostHandler.accept(p)));
        r.playToClient(Timeline.TYPE, Timeline.CODEC, (p, ctx) -> ctx.enqueueWork(() -> timelineHandler.accept(p)));
        r.playToClient(Watch.TYPE, Watch.CODEC, (p, ctx) -> ctx.enqueueWork(() -> watchHandler.accept(p)));
        r.playToClient(Transit.TYPE, Transit.CODEC, (p, ctx) -> ctx.enqueueWork(() -> transitHandler.accept(p)));
        r.playToClient(Levels.TYPE, Levels.CODEC, (p, ctx) -> ctx.enqueueWork(() -> levelsHandler.accept(p)));
        r.playToServer(Control.TYPE, Control.CODEC, (p, ctx) -> ctx.enqueueWork(() -> control(p, ctx)));
    }

    private static void control(Control c, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer sp) {
            controlHandler.accept(sp, c);
        }
    }

    private static long[] readLongs(FriendlyByteBuf b) {
        return b.readLongArray();
    }

    // ------------------------------------------------------------------ payloads

    /**
     * Where (when) the player is, for the time HUD: the moment and the present (game ticks) and their clock readings,
     * and the past's paradox meter with where its stages start.
     */
    public record Status(boolean inPast, long moment, long now, long momentDay, long nowDay, float paradox, float max,
            float[] stages, int stage, boolean safe) implements CustomPacketPayload {
        public static final Type<Status> TYPE = new Type<>(TardisRB.id("time_status"));
        public static final StreamCodec<FriendlyByteBuf, Status> CODEC = CustomPacketPayload.codec(Status::write,
                Status::new);
        public static final Status PRESENT = new Status(false, 0, 0, 0, 0, 0, 100, new float[] {20, 40, 60, 80}, 0,
                false);

        private Status(FriendlyByteBuf b) {
            this(b.readBoolean(), b.readLong(), b.readLong(), b.readLong(), b.readLong(), b.readFloat(),
                    b.readFloat(), new float[] {b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat()},
                    b.readVarInt(), b.readBoolean());
        }

        private void write(FriendlyByteBuf b) {
            b.writeBoolean(inPast);
            b.writeLong(moment);
            b.writeLong(now);
            b.writeLong(momentDay);
            b.writeLong(nowDay);
            b.writeFloat(paradox);
            b.writeFloat(max);
            for (int i = 0; i < 4; i++) {
                b.writeFloat(i < stages.length ? stages[i] : 0);
            }
            b.writeVarInt(stage);
            b.writeBoolean(safe);
        }

        @Override
        public Type<Status> type() {
            return TYPE;
        }
    }

    /**
     * The Chrono-Glasses' view: off, or the playhead (game tick and its clock reading), the present, the speed (past
     * ticks per tick; 0 paused) and how much of the view round the wearer is worked out yet (0-1).
     */
    public record View(boolean active, long head, long headDay, long now, int speed, float loaded, int radius)
            implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(TardisRB.id("time_view"));
        public static final StreamCodec<FriendlyByteBuf, View> CODEC = CustomPacketPayload.codec(View::write,
                View::new);
        public static final View OFF = new View(false, 0, 0, 0, 0, 0, 0);

        private View(FriendlyByteBuf b) {
            this(b.readBoolean(), b.readLong(), b.readLong(), b.readLong(), b.readVarInt(), b.readFloat(),
                    b.readVarInt());
        }

        private void write(FriendlyByteBuf b) {
            b.writeBoolean(active);
            b.writeLong(head);
            b.writeLong(headDay);
            b.writeLong(now);
            b.writeVarInt(speed);
            b.writeFloat(loaded);
            b.writeVarInt(radius);
        }

        @Override
        public Type<View> type() {
            return TYPE;
        }
    }

    /**
     * Blocks of the past to draw over the present's (never put into the client's world). Per section: its key
     * ({@code SectionPos.asLong}), whether what the client holds for it is dropped first, and block indices within
     * it ({@code y << 8 | z << 4 | x}) with block state ids ({@code -1}: as the present has it). {@code reset} drops
     * everything first.
     */
    public record Overlay(boolean reset, List<Section> sections) implements CustomPacketPayload {
        public static final Type<Overlay> TYPE = new Type<>(TardisRB.id("time_overlay"));
        public static final StreamCodec<FriendlyByteBuf, Overlay> CODEC = CustomPacketPayload.codec(Overlay::write,
                Overlay::new);

        /** One section's blocks. */
        public record Section(long key, boolean replace, int[] index, int[] state) {}

        private Overlay(FriendlyByteBuf b) {
            this(b.readBoolean(), readSections(b));
        }

        private static List<Section> readSections(FriendlyByteBuf b) {
            int n = b.readVarInt();
            List<Section> out = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                long key = b.readLong();
                boolean replace = b.readBoolean();
                int m = b.readVarInt();
                int[] index = new int[m];
                int[] state = new int[m];
                for (int k = 0; k < m; k++) {
                    index[k] = b.readShort() & 0xFFFF;
                    state[k] = b.readVarInt() - 1;
                }
                out.add(new Section(key, replace, index, state));
            }
            return out;
        }

        private void write(FriendlyByteBuf b) {
            b.writeBoolean(reset);
            b.writeVarInt(sections.size());
            for (Section s : sections) {
                b.writeLong(s.key());
                b.writeBoolean(s.replace());
                b.writeVarInt(s.index().length);
                for (int k = 0; k < s.index().length; k++) {
                    b.writeShort(s.index()[k]);
                    b.writeVarInt(s.state()[k] + 1);
                }
            }
        }

        @Override
        public Type<Overlay> type() {
            return TYPE;
        }
    }

    /** The recorded creatures and players round the wearer at the playhead. */
    public record Ghosts(List<Ghost> ghosts, int every) implements CustomPacketPayload {
        public static final Type<Ghosts> TYPE = new Type<>(TardisRB.id("time_ghosts"));
        public static final StreamCodec<FriendlyByteBuf, Ghosts> CODEC = CustomPacketPayload.codec(Ghosts::write,
                Ghosts::new);
        public static final Ghosts NONE = new Ghosts(List.of(), 1);

        /** One ghost: who, what (entity type id), name (players), where. */
        public record Ghost(UUID uuid, String type, String name, double x, double y, double z, float yaw) {}

        private Ghosts(FriendlyByteBuf b) {
            this(readGhosts(b), b.readVarInt());
        }

        private static List<Ghost> readGhosts(FriendlyByteBuf b) {
            int n = b.readVarInt();
            List<Ghost> out = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                out.add(new Ghost(b.readUUID(), b.readUtf(), b.readUtf(), b.readDouble(), b.readDouble(),
                        b.readDouble(), b.readFloat()));
            }
            return out;
        }

        private void write(FriendlyByteBuf b) {
            b.writeVarInt(ghosts.size());
            for (Ghost g : ghosts) {
                b.writeUUID(g.uuid());
                b.writeUtf(g.type());
                b.writeUtf(g.name());
                b.writeDouble(g.x());
                b.writeDouble(g.y());
                b.writeDouble(g.z());
                b.writeFloat(g.yaw());
            }
            b.writeVarInt(every);
        }

        @Override
        public Type<Ghosts> type() {
            return TYPE;
        }
    }

    /**
     * What the timeline screen shows: the present, the days' starts (game ticks; the first is day {@code firstDay}),
     * each player's time online, the trips through time, the markers and the ages, and where the viewer is.
     * {@code from}: 0 the Chrono-Glasses (it can view a moment), 1 the Time Watch (it can jump to one).
     */
    public record Timeline(long now, int firstDay, long[] dayStarts, List<Row> rows, List<Trip> trips,
            List<Mark> marks, List<Age> ages, long youAt, int from, boolean op) implements CustomPacketPayload {
        public static final Type<Timeline> TYPE = new Type<>(TardisRB.id("time_timeline"));
        public static final StreamCodec<FriendlyByteBuf, Timeline> CODEC = CustomPacketPayload.codec(
                Timeline::write, Timeline::new);
        public static final int FROM_GLASSES = 0;
        public static final int FROM_WATCH = 1;

        /** A player and their time online: start, end pairs. */
        public record Row(UUID player, String name, long[] spans) {}

        /** A trip: who, when they left (present tick), where to (moment), how long they stayed (ticks). */
        public record Trip(UUID player, long left, long moment, long stayed) {}

        /** A marker; {@code mine}: the viewer may take it away. */
        public record Mark(int id, long tick, String name, String owner, boolean mine) {}

        /** An age's span on this dimension's timeline. */
        public record Age(String name, long from, long to) {}

        private Timeline(FriendlyByteBuf b) {
            this(b.readLong(), b.readVarInt(), readLongs(b), readList(b, x -> new Row(x.readUUID(), x.readUtf(),
                    x.readLongArray())), readList(b, x -> new Trip(x.readUUID(), x.readLong(), x.readLong(),
                    x.readLong())), readList(b, x -> new Mark(x.readVarInt(), x.readLong(), x.readUtf(),
                    x.readUtf(), x.readBoolean())), readList(b, x -> new Age(x.readUtf(), x.readLong(),
                    x.readLong())), b.readLong(), b.readVarInt(), b.readBoolean());
        }

        private void write(FriendlyByteBuf b) {
            b.writeLong(now);
            b.writeVarInt(firstDay);
            b.writeLongArray(dayStarts);
            b.writeVarInt(rows.size());
            rows.forEach(r -> {
                b.writeUUID(r.player());
                b.writeUtf(r.name());
                b.writeLongArray(r.spans());
            });
            b.writeVarInt(trips.size());
            trips.forEach(t -> {
                b.writeUUID(t.player());
                b.writeLong(t.left());
                b.writeLong(t.moment());
                b.writeLong(t.stayed());
            });
            b.writeVarInt(marks.size());
            marks.forEach(m -> {
                b.writeVarInt(m.id());
                b.writeLong(m.tick());
                b.writeUtf(m.name());
                b.writeUtf(m.owner());
                b.writeBoolean(m.mine());
            });
            b.writeVarInt(ages.size());
            ages.forEach(a -> {
                b.writeUtf(a.name());
                b.writeLong(a.from());
                b.writeLong(a.to());
            });
            b.writeLong(youAt);
            b.writeVarInt(from);
            b.writeBoolean(op);
        }

        @Override
        public Type<Timeline> type() {
            return TYPE;
        }
    }

    /**
     * The Time Watch's face: the present and the wearer's moment (ticks and clock readings), the paradox meter, the
     * fuel a jump costs ({@code fuel}: tier, base, per day, max; {@code deep}: the same before tick 0; times
     * {@code multiplier}), the time energy carried per tier (index = tier), how far back it reaches, the cooldown
     * left, whether it can take the wearer home from here, and the last answer.
     */
    public record Watch(long now, long nowDay, long moment, long momentDay, boolean inPast, float paradox,
            float max, int stage, long[] fuel, long[] deep, double multiplier, long[] charge, long maxBack,
            boolean deepTime, int cooldown, boolean canEscape, boolean creative, String message)
            implements CustomPacketPayload {
        public static final Type<Watch> TYPE = new Type<>(TardisRB.id("time_watch"));
        public static final StreamCodec<FriendlyByteBuf, Watch> CODEC = CustomPacketPayload.codec(Watch::write,
                Watch::new);

        private Watch(FriendlyByteBuf b) {
            this(b.readLong(), b.readLong(), b.readLong(), b.readLong(), b.readBoolean(), b.readFloat(),
                    b.readFloat(), b.readVarInt(), b.readLongArray(), b.readLongArray(), b.readDouble(),
                    b.readLongArray(), b.readLong(), b.readBoolean(), b.readVarInt(), b.readBoolean(),
                    b.readBoolean(), b.readUtf());
        }

        private void write(FriendlyByteBuf b) {
            b.writeLong(now);
            b.writeLong(nowDay);
            b.writeLong(moment);
            b.writeLong(momentDay);
            b.writeBoolean(inPast);
            b.writeFloat(paradox);
            b.writeFloat(max);
            b.writeVarInt(stage);
            b.writeLongArray(fuel);
            b.writeLongArray(deep);
            b.writeDouble(multiplier);
            b.writeLongArray(charge);
            b.writeLong(maxBack);
            b.writeBoolean(deepTime);
            b.writeVarInt(cooldown);
            b.writeBoolean(canEscape);
            b.writeBoolean(creative);
            b.writeUtf(message);
        }

        /** The time energy a jump to {@code target} costs: {tier, amount} pairs, as the server works it out. */
        public List<long[]> cost(long target) {
            return cost(fuel, deep, multiplier, now, target);
        }

        /**
         * A jump's fuel: a TARDIS trip's ({@code base + perDay * days back}, at most {@code max} when above 0, per part
         * of the trip) times the watch's multiplier, rounded up. Shared by server and screen.
         */
        public static List<long[]> cost(long[] fuel, long[] deep, double multiplier, long now, long target) {
            List<long[]> out = new ArrayList<>();
            long back = now - Math.max(0, target);
            long f = part(fuel, back);
            if (f > 0) {
                out.add(new long[] {fuel[0], (long) Math.ceil(f * multiplier)});
            }
            if (target < 0) {
                long d = part(deep, -target);
                if (d > 0) {
                    out.add(new long[] {deep[0], (long) Math.ceil(d * multiplier)});
                }
            }
            return out;
        }

        private static long part(long[] p, long ticks) {
            long f = p[1] + p[2] * Math.max(0, ticks) / 24_000;
            return p[3] > 0 ? Math.min(p[3], f) : f;
        }

        @Override
        public Type<Watch> type() {
            return TYPE;
        }
    }

    /** A request from the gear's screens and keys. */
    public record Control(int action, long value, String text) implements CustomPacketPayload {
        public static final Type<Control> TYPE = new Type<>(TardisRB.id("time_control"));
        public static final StreamCodec<FriendlyByteBuf, Control> CODEC = CustomPacketPayload.codec(Control::write,
                Control::new);
        /** Open the timeline; value: {@link Timeline#FROM_GLASSES} or {@link Timeline#FROM_WATCH}. */
        public static final int TIMELINE = 0;
        /** Look at a moment through the glasses (value: the moment). */
        public static final int VIEW = 1;
        public static final int SLOWER = 2;
        public static final int FASTER = 3;
        public static final int PAUSE = 4;
        /** Stop looking. */
        public static final int STOP = 5;
        /** Add a marker (value: the moment, text: its name). */
        public static final int MARK_ADD = 6;
        /** Take a marker away (value: its id). */
        public static final int MARK_DELETE = 7;
        /** Open the watch's face. */
        public static final int WATCH = 8;
        /** Jump to a moment with the watch (value: the moment). */
        public static final int JUMP = 9;
        /** Go home with the watch. */
        public static final int HOME = 10;

        private Control(FriendlyByteBuf b) {
            this(b.readVarInt(), b.readLong(), b.readUtf(64));
        }

        private void write(FriendlyByteBuf b) {
            b.writeVarInt(action);
            b.writeLong(value);
            b.writeUtf(text, 64);
        }

        @Override
        public Type<Control> type() {
            return TYPE;
        }
    }

    @FunctionalInterface
    private interface Reader<T> {
        T read(FriendlyByteBuf b);
    }

    private static <T> List<T> readList(FriendlyByteBuf b, Reader<T> r) {
        int n = b.readVarInt();
        List<T> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(r.read(b));
        }
        return out;
    }

    /**
     * A trip through time on foot (the Time Watch), for the client's transition: it started, how far it got
     * ({@code progress}, 0-1 of the timelapse) and how far the place it lands in is made ({@code ready}, 0-1), it is
     * about to step into the other world ({@code LAND}: the flash), it arrived, or it was called off ({@code message}
     * says why). {@code back} is a trip into the past (false: towards the present); {@code timelapse} plays the
     * recorder's changes round the traveller to the moment (false: the vortex). {@code fromDay} and {@code toDay} are
     * the clock readings of the moments it leaves and reaches, {@code head} the timelapse's playhead and
     * {@code headDay} its clock reading, {@code now} the present, {@code speed} how many ticks the playhead covers a
     * tick; {@code minTicks} the shortest it lasts; {@code sunCycles} the most days and nights the sky turns
     * through; {@code fogBlocks} how far fog lets the traveller see during the timelapse (the edge of what it shows;
     * 0: no fog).
     */
    public record Transit(int stage, boolean back, boolean timelapse, long fromDay, long toDay, long head, long headDay,
            long now, float speed, float progress, float ready, int minTicks, int sunCycles, int fogBlocks,
            String message) implements CustomPacketPayload {
        public static final int START = 0;
        public static final int PROGRESS = 1;
        public static final int ARRIVE = 2;
        public static final int ABORT = 3;
        public static final int LAND = 4;
        public static final Type<Transit> TYPE = new Type<>(TardisRB.id("time_transit"));
        public static final StreamCodec<FriendlyByteBuf, Transit> CODEC = CustomPacketPayload.codec(Transit::write,
                Transit::new);

        private Transit(FriendlyByteBuf b) {
            this(b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readLong(), b.readLong(), b.readLong(),
                    b.readLong(), b.readLong(), b.readFloat(), b.readFloat(), b.readFloat(), b.readVarInt(),
                    b.readVarInt(), b.readVarInt(), b.readUtf(256));
        }

        private void write(FriendlyByteBuf b) {
            b.writeVarInt(stage);
            b.writeBoolean(back);
            b.writeBoolean(timelapse);
            b.writeLong(fromDay);
            b.writeLong(toDay);
            b.writeLong(head);
            b.writeLong(headDay);
            b.writeLong(now);
            b.writeFloat(speed);
            b.writeFloat(progress);
            b.writeFloat(ready);
            b.writeVarInt(minTicks);
            b.writeVarInt(sunCycles);
            b.writeVarInt(fogBlocks);
            b.writeUtf(message.length() > 256 ? message.substring(0, 256) : message, 256);
        }

        @Override
        public Type<Transit> type() {
            return TYPE;
        }
    }

    /**
     * Every level the server has now, sent when a past opens or closes. The client's list is otherwise the one it got
     * when it joined, and Immersive Portals drops the chunks of a level that isn't on it: a past opened since would
     * arrive empty.
     */
    public record Levels(List<net.minecraft.resources.ResourceLocation> levels) implements CustomPacketPayload {
        public static final Type<Levels> TYPE = new Type<>(TardisRB.id("time_levels"));
        public static final StreamCodec<FriendlyByteBuf, Levels> CODEC = CustomPacketPayload.codec(Levels::write,
                Levels::new);

        private Levels(FriendlyByteBuf b) {
            this(b.readList(FriendlyByteBuf::readResourceLocation));
        }

        private void write(FriendlyByteBuf b) {
            b.writeCollection(levels, FriendlyByteBuf::writeResourceLocation);
        }

        @Override
        public Type<Levels> type() {
            return TYPE;
        }
    }
}
