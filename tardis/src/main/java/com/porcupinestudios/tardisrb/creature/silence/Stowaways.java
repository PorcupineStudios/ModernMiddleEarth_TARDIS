package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.ConsoleBlockEntity;
import com.porcupinestudios.tardisrb.block.Exteriors;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.console.ConsoleControls;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.door.Doors;
import com.porcupinestudios.tardisrb.event.JumpEvent;
import com.porcupinestudios.tardisrb.flight.Landing;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Silents aboard a TARDIS. They walk in by doors left open, and stay: all that is kept is how many a TARDIS carries.
 * Now and then one steps out near a player, and goes back into hiding when it is forgotten. While they are aboard they
 * lean on the controls, so landings go astray. The crew has only the monitor's count of life signs to go by, one or
 * two more than there are people. Killing them, or a broadcast aboard that leaves them nowhere to hide, clears them.
 */
public final class Stowaways {
    public static final String MODULE = "tardis_rb:silence";
    private static final ResourceKey<net.minecraft.world.level.levelgen.structure.Structure> NEST =
            ResourceKey.create(Registries.STRUCTURE, TardisRB.id("silence_nest"));
    /** The ship's station on the console, whose readout has the life signs. */
    private static final int SHIP = 5;

    /** TARDISes whose landing was meddled with this moment, until it is over. */
    private static final Set<UUID> LED_ASTRAY = new HashSet<>();

    /** Where a TARDIS's stowaways hide for now: worked out when it is needed, never saved. */
    private record Lair(long until, BlockPos grating) {}

    private static final Map<UUID, Lair> LAIRS = new HashMap<>();
    /** How far from the console a hiding place can be, and how far above and below it. */
    private static final int LAIR_REACH = 24;
    private static final int LAIR_DEPTH = 7;

    private Stowaways() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(Stowaways::land);
        NeoForge.EVENT_BUS.addListener(Stowaways::arrived);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Stowaways::lifted);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> LAIRS.clear());
        ConsoleControls.addReadoutPart((server, tardis, console, side, lines) -> {
            if (side == SHIP) {
                lines.add("Life signs\t" + lifeSigns(server, tardis));
            }
        });
    }

    // ------------------------------------------------------------------ how many

    /** How many Silents a TARDIS carries, hiding or not. */
    public static int count(TardisRecord tardis) {
        return tardis.moduleData(MODULE).getInt("stowaways");
    }

    public static void set(TardisRecord tardis, int count) {
        int n = Math.max(0, count);
        if (n != count(tardis)) {
            CompoundTag tag = tardis.moduleData(MODULE);
            tag.putInt("stowaways", n);
            tardis.setModuleData(MODULE, tag);
        }
    }

    /** What the monitor counts: everyone aboard, whether the crew knows of them or not. */
    public static int lifeSigns(MinecraftServer server, TardisRecord tardis) {
        return (int) Interiors.aboard(server, tardis).stream().filter(p -> !p.isSpectator()).count() + count(tardis);
    }

    static boolean room(TardisRecord tardis) {
        return count(tardis) < SilenceTuning.get().aboard().max();
    }

    // ------------------------------------------------------------------ coming and going

    /** The nearest TARDIS standing with its doors open within {@code range}, with room for one more. */
    static Optional<TardisRecord> open(ServerLevel level, Vec3 near, double range) {
        TardisRecord best = null;
        double nearest = range * range;
        for (TardisRecord t : TardisManager.get(level.getServer()).all()) {
            Optional<GlobalPos> at = t.location();
            if (at.isPresent() && at.get().dimension().equals(level.dimension()) && room(t)) {
                double d = at.get().pos().distToCenterSqr(near);
                if (d < nearest && Doors.isOpen(t)) {
                    nearest = d;
                    best = t;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** One slips in by the open doors: it is aboard from now on. */
    static void board(SilentEntity s, TardisRecord tardis) {
        set(tardis, count(tardis) + 1);
        TardisRB.LOG.debug("[silence] one went aboard {}, now {}", tardis.name(), count(tardis));
        s.discard();
    }

    /** Keeps count of a Silent that walked in or out by itself. */
    static void track(SilentEntity s, ServerLevel level) {
        Optional<TardisRecord> in = Interiors.at(level, s.blockPosition());
        UUID now = in.map(TardisRecord::id).orElse(null);
        UUID was = s.tardis();
        if (java.util.Objects.equals(now, was) || s.nest() != null) {
            return;
        }
        if (was != null) {
            lost(s, level.getServer());
        }
        in.ifPresent(t -> set(t, count(t) + 1));
        s.setTardis(now);
    }

    /** One of them died, or left. */
    static void lost(SilentEntity s, MinecraftServer server) {
        if (s.tardis() != null) {
            TardisManager.get(server).get(s.tardis()).ifPresent(t -> set(t, count(t) - 1));
            s.setTardis(null);
        }
    }

    /** The haunting of a player who is aboard: one comes in by open doors, or one already here shows itself. */
    static void haunt(ServerPlayer p, TardisRecord tardis) {
        if (count(tardis) == 0 && Doors.isOpen(tardis) || count(tardis) > 0 && Doors.isOpen(tardis) && room(tardis)
                && p.getRandom().nextInt(3) == 0) {
            set(tardis, count(tardis) + 1);
        } else if (count(tardis) > 0) {
            show(p, tardis);
        }
    }

    /** Whether one is out of hiding already, so that all of them are accounted for. */
    private static boolean allOut(ServerLevel level, TardisRecord tardis) {
        return SilentEntity.in(level).stream().filter(s -> s.isAlive() && tardis.id().equals(s.tardis())).count()
                >= count(tardis);
    }

    /** A stowaway leaves its hiding place near a player. False if none could. */
    static boolean show(ServerPlayer p, TardisRecord tardis) {
        ServerLevel level = p.serverLevel();
        if (allOut(level, tardis)) {
            return false;
        }
        SilenceTuning.Haunt h = SilenceTuning.get().haunt();
        SilentEntity s = Silence.SILENT.get().create(level);
        if (s == null) {
            return false;
        }
        for (int i = 0; i < 6; i++) {
            BlockPos at = Haunting.spot(p, SilenceTuning.get().aboard().minDistance(), h.maxDistance(), 15);
            if (at == null) {
                return false;
            }
            if (Interiors.at(level, at).filter(t -> t.id().equals(tardis.id())).isEmpty()) {
                continue;
            }
            Haunting.stand(s, at, p);
            // somewhere it can walk from: not on the roof, not in a sealed duct
            s.setOnGround(true);
            var path = s.getNavigation().createPath(p, 1);
            if (path != null && path.canReach()) {
                s.setTardis(tardis.id());
                Haunting.add(s, level);
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ where they hide

    /**
     * The service duct's grating a TARDIS's stowaways are under, or empty with none aboard, all of them out of hiding,
     * or no duct to hide in. They move from time to time, and once found.
     */
    static Optional<BlockPos> lair(ServerLevel level, TardisRecord tardis, BlockPos near) {
        if (allOut(level, tardis)) {
            return Optional.empty();
        }
        long now = level.getServer().overworld().getGameTime();
        Lair had = LAIRS.get(tardis.id());
        if (had == null || now >= had.until || had.grating != null && level.isLoaded(had.grating)
                && !hides(level, had.grating)) {
            BlockPos middle = TimeTravel.console(level.getServer(), tardis).filter(c -> c.getLevel() == level)
                    .map(ConsoleBlockEntity::getBlockPos).orElse(near);
            List<BlockPos> can = new ArrayList<>();
            for (BlockPos p : BlockPos.betweenClosed(middle.offset(-LAIR_REACH, -LAIR_DEPTH, -LAIR_REACH),
                    middle.offset(LAIR_REACH, LAIR_DEPTH, LAIR_REACH))) {
                if (level.isLoaded(p) && hides(level, p)) {
                    can.add(p.immutable());
                }
            }
            had = new Lair(now + SilenceTuning.get().aboard().lairTicks(),
                    can.isEmpty() ? null : can.get(level.random.nextInt(can.size())));
            LAIRS.put(tardis.id(), had);
        }
        return Optional.ofNullable(had.grating);
    }

    /** A grating with room to stand under it. */
    private static boolean hides(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).is(TardisBlocks.DUCT_GRATING.get()) && level.getBlockState(p.below()).isAir()
                && level.getBlockState(p.below(2)).isAir();
    }

    /** Near their hiding place a player hears breathing that isn't theirs, and dust stirs over the grating. */
    static boolean listen(ServerPlayer p, TardisRecord tardis) {
        double hear = SilenceTuning.get().aboard().lairHear();
        BlockPos at = lair(p.serverLevel(), tardis, p.blockPosition()).orElse(null);
        if (at == null || at.distToCenterSqr(p.position()) > hear * hear) {
            return false;
        }
        Vec3 c = Vec3.atCenterOf(at);
        p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(Silence.BREATH.get()),
                SoundSource.AMBIENT, c.x, c.y - 1, c.z, 0.5F, 0.8F, p.getRandom().nextLong()));
        p.serverLevel().sendParticles(p, ParticleTypes.WHITE_ASH, false, c.x, c.y + 0.7, c.z, 6, 0.3, 0.1, 0.3, 0);
        return true;
    }

    private static void lifted(BlockEvent.BreakEvent e) {
        if (!e.isCanceled() && e.getLevel() instanceof ServerLevel level && e.getPlayer() instanceof ServerPlayer p
                && e.getState().is(TardisBlocks.DUCT_GRATING.get())) {
            BlockPos at = e.getPos().immutable();
            Interiors.at(level, at).filter(t -> count(t) > 0).ifPresent(t -> {
                // where they are has to be known while the grating is still there
                double find = SilenceTuning.get().aboard().lairFind();
                if (lair(level, t, at).filter(l -> l.distSqr(at) <= find * find).isPresent()) {
                    MinecraftServer server = level.getServer();
                    server.tell(new TickTask(server.getTickCount() + 1, () -> found(level, t, at, p)));
                }
            });
        }
    }

    /** One of them stands under the grating somebody lifted, looking up. The others move on. */
    static boolean found(ServerLevel level, TardisRecord tardis, BlockPos grating, ServerPlayer by) {
        LAIRS.remove(tardis.id());
        SilentEntity s = Silence.SILENT.get().create(level);
        Vec3 spot = Vec3.atBottomCenterOf(grating.below(2));
        if (s == null || allOut(level, tardis)
                || !level.noCollision(Silence.SILENT.get().getSpawnAABB(spot.x, spot.y, spot.z))) {
            return false;
        }
        Haunting.stand(s, grating.below(2), by);
        s.setTardis(tardis.id());
        Haunting.add(s, level);
        return true;
    }

    /** Shows {@code n} to a player aboard, putting them there first if need be. Gives how many found a place. */
    static int come(ServerPlayer p, TardisRecord tardis, int n) {
        int out = 0;
        for (int i = 0; i < n; i++) {
            if (allOut(p.serverLevel(), tardis)) {
                set(tardis, count(tardis) + 1);
            }
            out += show(p, tardis) ? 1 : 0;
        }
        return out;
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 100 != 0) {
            return;
        }
        double chance = SilenceTuning.get().aboard().meddleChance();
        for (TardisRecord t : TardisManager.get(server).all()) {
            int n = count(t);
            if (n > 0 && server.overworld().random.nextDouble() < chance * n
                    && !Interiors.aboard(server, t).isEmpty()) {
                TimeTravel.console(server, t).ifPresent(c -> meddle(server, t, c));
            }
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isSpectator()) {
                Interiors.at(p.serverLevel(), p.blockPosition()).filter(t -> count(t) > 0).ifPresent(t -> listen(p, t));
            }
        }
        // "you should kill us all on sight", said in every corridor: nowhere left to hide
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (Broadcasts.reaches(p.level(), p.position())) {
                Interiors.at(p.serverLevel(), p.blockPosition()).filter(t -> count(t) > 0).ifPresent(t -> show(p, t));
            }
        }
    }

    // ------------------------------------------------------------------ the controls

    /**
     * One of the controls is turned while nobody looks at the console: the crew finds it standing otherwise than they
     * left it. Gives the action of the control, or empty if somebody was looking or there is nothing to turn.
     */
    static Optional<String> meddle(MinecraftServer server, TardisRecord tardis, ConsoleBlockEntity console) {
        if (!(console.getLevel() instanceof ServerLevel level)
                || Perception.spotSeen(level, Vec3.atBottomCenterOf(console.getBlockPos()), 48)
                || Broadcasts.reaches(level, Vec3.atCenterOf(console.getBlockPos()))) {
            return Optional.empty();
        }
        SilenceTuning.Aboard a = SilenceTuning.get().aboard();
        record Turn(ConsoleBlockEntity.Shown control, String part) {}
        List<Turn> can = new ArrayList<>();
        for (ConsoleBlockEntity.Shown c : console.shown()) {
            c.actions().keySet().stream().sorted().filter(part -> a.meddles(c.action(part)))
                    .forEach(part -> can.add(new Turn(c, part)));
        }
        if (can.isEmpty()) {
            return Optional.empty();
        }
        Turn t = can.get(level.random.nextInt(can.size()));
        ConsoleControls.use(server, tardis, console, t.control, t.part, Optional.empty());
        return Optional.of(t.control.action(t.part));
    }

    private static void land(JumpEvent.Land e) {
        SilenceTuning.Aboard a = SilenceTuning.get().aboard();
        int n = count(e.tardis());
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        ServerLevel level = server == null ? null : server.getLevel(e.spot().dimension());
        if (n == 0 || level == null || SilenceTuning.get().haunt().notIn().contains(level.dimension().location())
                || level.random.nextDouble() >= a.tamperChance() * n) {
            return;
        }
        astray(level, e.spot().pos(), level.random).ifPresent(at -> {
            e.setSpot(GlobalPos.of(level.dimension(), at));
            LED_ASTRAY.add(e.tardis().id());
        });
    }

    /** Where a meddled landing ends: off towards the nearest nest if there is one, or just off. */
    static Optional<BlockPos> astray(ServerLevel level, BlockPos aim, RandomSource r) {
        SilenceTuning.Aboard a = SilenceTuning.get().aboard();
        double angle = r.nextDouble() * Mth.TWO_PI;
        double far = a.tamperBlocks() * (0.5 + r.nextDouble() / 2);
        if (r.nextDouble() < a.nestChance()) {
            var nest = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(NEST);
            var found = nest.isEmpty() ? null : level.getChunkSource().getGenerator().findNearestMapStructure(level,
                    HolderSet.direct(nest.get()), aim, 1, false);
            if (found != null) {
                BlockPos to = found.getFirst();
                angle = Mth.atan2(to.getZ() - aim.getZ(), to.getX() - aim.getX());
                far = Math.min(a.tamperBlocks(), Math.sqrt(aim.distSqr(to.atY(aim.getY()))));
            }
        }
        Tuning.Hop t = TardisContent.tuning().hop();
        return Landing.find(level, aim.offset((int) (Math.cos(angle) * far), 0, (int) (Math.sin(angle) * far)),
                t.landingRadius(), t.landingHeight()).filter(p -> !Exteriors.tardisAt(level, p).isPresent());
    }

    private static void arrived(JumpEvent.Arrived e) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (LED_ASTRAY.remove(e.tardis().id()) && server != null) {
            for (ServerPlayer p : Interiors.aboard(server, e.tardis())) {
                Suggestions.think(p, "silence.tardis_rb.astray");
            }
        }
    }
}
