package com.porcupinestudios.ringrealms.net;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.PlaceControl;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What the world shows over each registered building's plaque (Aaron, 2026-12-06: "intuitive without needing a
 * wiki"): its name, what it is and who is there, and its problem. Players near a colony are sent its labels every
 * {@code buildings.label_ticks}, only when they changed; the client draws the one looked at, and a red mark over
 * every plaque with a problem.
 */
public final class PlaqueLabels {
    /** One plaque's label. {@code problem} is empty when the building is fine; {@code closed} when shut by hand. */
    public record Label(BlockPos pos, String title, String line, String problem, boolean closed) {
        public static final StreamCodec<FriendlyByteBuf, Label> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Label::pos,
                ByteBufCodecs.stringUtf8(64), Label::title,
                ByteBufCodecs.stringUtf8(128), Label::line,
                ByteBufCodecs.stringUtf8(256), Label::problem,
                ByteBufCodecs.BOOL, Label::closed,
                Label::new);
    }

    /** Every label the player should know about now (replaces the last ones). */
    public record Payload(List<Label> labels) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(RingRealms.id("plaque_labels"));
        public static final StreamCodec<FriendlyByteBuf, Payload> CODEC = Label.CODEC
                .apply(ByteBufCodecs.list(2048)).map(Payload::new, Payload::labels);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static final Map<UUID, List<Label>> SENT = new HashMap<>();

    private PlaqueLabels() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> SENT.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) ->
                SENT.remove(e.getEntity().getUUID()));
    }

    private static void tick(MinecraftServer server) {
        int every = Math.max(1, Defs.settings().buildings().labelTicks());
        if (server.overworld().getGameTime() % every != 0) {
            return;
        }
        Colonies all = Colonies.get(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            List<Label> labels = forPlayer(all, p);
            if (!labels.equals(SENT.getOrDefault(p.getUUID(), List.of()))) {
                SENT.put(p.getUUID(), labels);
                PacketDistributor.sendToPlayer(p, new Payload(labels));
            }
        }
    }

    /** The labels of every colony whose Hall is within {@code observe_radius} of the player. */
    public static List<Label> forPlayer(Colonies all, ServerPlayer p) {
        List<Label> out = new ArrayList<>();
        int r = Defs.settings().sim().observeRadius();
        for (Colony c : all.all()) {
            if (c.charter.dimension().equals(p.level().dimension())
                    && c.hall().distSqr(p.blockPosition()) <= (double) r * r) {
                out.addAll(of(c));
            }
        }
        return out;
    }

    /** Every registered building's label in a colony. */
    public static List<Label> of(Colony colony) {
        List<Label> out = new ArrayList<>();
        for (Room room : colony.rooms) {
            RoomTypeDef t = Defs.ROOMS.entries().get(room.type());
            String line;
            if (t != null && t.home()) {
                long living = colony.living().stream().filter(c -> c.home == room.id()).count();
                line = Places.name(room.type(), true) + " · " + living + "/" + room.beds().size() + " beds taken";
            } else {
                line = Places.name(room.type(), true) + workers(colony, room.type(), true);
            }
            out.add(label(colony, room.id(), room.marker(), room.type(), true, line));
        }
        for (Site site : colony.sites) {
            String line = Places.name(site.type, false) + workers(colony, site.type, false);
            out.add(label(colony, site.id, site.marker, site.type, false, line));
        }
        return out;
    }

    private static Label label(Colony colony, int id, BlockPos pos, ResourceLocation type, boolean room,
            String line) {
        PlaceControl pc = colony.control(id);
        return new Label(pos, cut(Places.title(colony, id, type, room), 64), cut(line, 128), cut(pc.problem, 256),
                !pc.open);
    }

    /** " · 2 working", " · nobody works here yet", or nothing for a place no job works at. */
    private static String workers(Colony colony, ResourceLocation type, boolean room) {
        List<ResourceLocation> jobs = new ArrayList<>();
        for (Map.Entry<ResourceLocation, JobDef> e : Defs.JOBS.entries().entrySet()) {
            if (e.getValue().placeType().map(type::equals).orElse(false) && e.getValue().atRoom() == room) {
                jobs.add(e.getKey());
            }
        }
        if (jobs.isEmpty()) {
            return "";
        }
        long n = 0;
        for (Colonist c : colony.living()) {
            if (c.job != null && jobs.contains(c.job)) {
                n++;
            }
        }
        return n == 0 ? " · nobody works here yet" : " · " + n + " working";
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
