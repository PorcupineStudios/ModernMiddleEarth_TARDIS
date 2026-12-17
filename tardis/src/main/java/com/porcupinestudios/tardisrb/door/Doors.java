package com.porcupinestudios.tardisrb.door;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.Exteriors;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.entity.TardisBody;
import com.porcupinestudios.tardisrb.flight.FreeFlight;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import com.porcupinestudios.tardisrb.block.ExteriorBlock;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import qouteall.imm_ptl.core.api.PortalAPI;
import qouteall.imm_ptl.core.portal.Portal;
import qouteall.q_misc_util.my_util.DQuaternion;

/**
 * The see-through TARDIS door (Aaron, 2026-11-03), built on Immersive Portals (a required mod): an open door is a pair
 * of portals, one in the police box's doorway looking into the console room and its reverse in the interior doorway
 * looking out. The door blocks turn into open shells ({@code open=true}) so the portals sit in line with the doorway. You see the other side live and walk through with no loading screen. Closing the door,
 * or the TARDIS flying off, removes them. The open state and portal ids are kept in the record's module data.
 *
 * <p>When the box is loose ({@code flight/FreeFlight}, Aaron 2026-11-09: allow opening the door in entity state) the
 * outside portal stands in front of the body's doors and follows it every tick it moves ({@link #follow}); the body
 * draws its doors open and lets you walk in.
 */
public final class Doors {
    public static final String MODULE = "tardis_rb:door";
    public static final String TAG = "tardis_rb:door";

    private Doors() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Doors::onJoin);
        NeoForge.EVENT_BUS.addListener(Doors::onTick);
    }

    /** Doors that have finished swinging shut lose their portals. */
    private static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        for (TardisRecord tardis : TardisManager.get(server).all()) {
            CompoundTag tag = tardis.moduleData(MODULE);
            if (tag.contains("closing_at") && now >= tag.getLong("closing_at")) {
                close(server, tardis);
            } else if (tag.getBoolean("open") && FreeFlight.isLoose(tardis)) {
                follow(server, tardis);
            }
        }
    }

    /** A door portal loading from disk whose TARDIS no longer has it open (closed while unloaded) is dropped. */
    private static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !event.loadedFromDisk() || !(event.getEntity() instanceof Portal p) || !TAG.equals(p.portalTag)
                || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        UUID id = p.getUUID();
        boolean listed = TardisManager.get(level.getServer()).all().stream().map(t -> t.moduleData(MODULE))
                .anyMatch(tag -> tag.getBoolean("open") && ((tag.hasUUID("outside") && tag.getUUID("outside")
                        .equals(id)) || (tag.hasUUID("inside") && tag.getUUID("inside").equals(id))));
        if (!listed) {
            event.setCanceled(true);
        }
    }

    /**
     * Another mod's doors on a TARDIS (compat/cyberman: their exterior and interior doors carry their own portals).
     * When a host handles a TARDIS, opening, shutting and asking go to it, and none of our portals are made.
     */
    public interface Host {
        boolean handles(MinecraftServer server, TardisRecord tardis);

        boolean isOpen(MinecraftServer server, TardisRecord tardis);

        /** Opens or shuts the doors; false if they can't (in flight, no exterior). */
        boolean setOpen(MinecraftServer server, TardisRecord tardis, boolean open);
    }

    private static final java.util.List<Host> HOSTS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addHost(Host host) {
        HOSTS.add(host);
    }

    /** The level the TARDIS's interior is in (ours, or another mod's interior dimension). */
    private static Optional<ServerLevel> insideLevel(MinecraftServer server, TardisRecord tardis) {
        return Interiors.home(server, tardis).map(Interiors.Home::level);
    }

    /**
     * The host for a standing box. A loose one (free flight, the vortex) has our doorway following it, to wherever its
     * interior is: the host's doors are only on its own exterior.
     */
    private static Optional<Host> host(MinecraftServer server, TardisRecord tardis) {
        if (server == null || FreeFlight.isLoose(tardis)) {
            return Optional.empty();
        }
        return HOSTS.stream().filter(h -> h.handles(server, tardis)).findFirst();
    }

    private static MinecraftServer server() {
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
    }

    public static boolean isOpen(TardisRecord tardis) {
        Optional<Host> h = host(server(), tardis);
        if (h.isPresent()) {
            return h.get().isOpen(server(), tardis);
        }
        return tardis.moduleData(MODULE).getBoolean("open");
    }

    /** The doors are swinging shut; the portals stay until they are closed. */
    public static boolean isClosing(TardisRecord tardis) {
        if (host(server(), tardis).isPresent()) {
            return false;
        }
        return tardis.moduleData(MODULE).contains("closing_at");
    }

    /** What a player who used the doors is told: {@code closing} if they started to shut. */
    public static Component message(boolean closing) {
        return closing
                ? Component.translatableWithFallback("tardis_rb.door.closed", "The doors close")
                : Component.translatableWithFallback("tardis_rb.door.opened", "The doors swing open");
    }

    /** One side of the doorway: where the portal plane's centre is, and the way the door faces (towards the viewer). */
    public record Side(Vec3 center, Direction facing) {}

    /** The outside opening, in front of the police box's doors. */
    public static Side outside(BlockPos base, Direction facing) {
        Tuning.DoorTuning t = TardisContent.tuning().door();
        Vec3 c = Vec3.atBottomCenterOf(base).add(0, t.bottom() + t.height() / 2, 0)
                .add(Vec3.atLowerCornerOf(facing.getNormal()).scale(0.5 + t.offset()));
        return new Side(c, facing);
    }

    /** The outside opening of a loose box: in front of its doors, wherever it is now. */
    public static Side outside(TardisBody body) {
        Tuning.DoorTuning t = TardisContent.tuning().door();
        Direction facing = Direction.fromYRot(body.getYRot());
        Vec3 c = body.position().add(0, t.bottom() + t.height() / 2, 0)
                .add(Vec3.atLowerCornerOf(facing.getNormal()).scale(0.5 + t.offset()));
        return new Side(c, facing);
    }

    /**
     * Keeps an open loose box's doorway on it: the outside portal moves to the body's doors and the inside one's view
     * points there, only when it has moved. A body gone to another dimension (or lost) closes the doors.
     */
    static void follow(MinecraftServer server, TardisRecord tardis) {
        CompoundTag tag = tardis.moduleData(MODULE);
        Optional<TardisBody> body = FreeFlight.body(server, tardis);
        if (body.isEmpty() || !tag.hasUUID("outside")) {
            return;
        }
        ServerLevel level = (ServerLevel) body.get().level();
        if (!(level.getEntity(tag.getUUID("outside")) instanceof Portal out)) {
            close(server, tardis);
            return;
        }
        Portal in = insideLevel(server, tardis).filter(l -> tag.hasUUID("inside"))
                .map(l -> l.getEntity(tag.getUUID("inside"))).filter(e -> e instanceof Portal).map(e -> (Portal) e)
                .orElse(null);
        float spin = spin(body.get(), level.getGameTime());
        Vec3 before = out.getOriginPos();
        place(out, in, body.get(), body.get().position(), spin);
        if (spin == 0 && before.distanceToSqr(out.getOriginPos()) < 1.0E-4) {
            return; // not moved, not turning: nothing to send
        }
        out.reloadAndSyncToClient();
        if (in != null) {
            in.reloadAndSyncToClient();
        }
    }

    /**
     * How far (degrees) a flown box has spun past its facing at {@code time} (game ticks, partial ticks included). It
     * spins only with a pilot aboard. Worked from the level's clock, so the server and every client agree, and the
     * doors and their doorway turn together (2026-11-14: the spin used to stop whenever the doors were open).
     */
    public static float spin(TardisBody body, double time) {
        return body.isVehicle() ? (float) (time * TardisContent.tuning().flight().piloting().spin() % 360) : 0;
    }

    /**
     * Puts an open loose box's doorway where its doors are: {@code out} in front of them at the box's position
     * {@code at}, turned {@code spin} degrees past its facing with it, looking into the console room; and {@code in}'s
     * view back out through them (if given). Doesn't sync.
     */
    public static void place(Portal out, Portal in, TardisBody body, Vec3 at, float spin) {
        Tuning.DoorTuning t = TardisContent.tuning().door();
        double yaw = Math.toRadians(Direction.fromYRot(body.getYRot()).toYRot() + spin);
        Vec3 n = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)); // the way the doors face
        Vec3 c = at.add(0, t.bottom() + t.height() / 2, 0).add(n.scale(0.5 + t.offset()));
        out.setOriginPos(c);
        out.setOrientationAndSize(new Vec3(n.z, 0, -n.x), new Vec3(0, 1, 0), t.width(), t.height());
        Direction to = t.interiorFacing();
        double a = Math.atan2(-n.x, -n.z);
        double b = Math.atan2(to.getStepX(), to.getStepZ());
        DQuaternion turn = DQuaternion.rotationByRadians(new Vec3(0, 1, 0), b - a);
        out.setRotationTransformation(turn);
        out.updateCache();
        if (in != null) {
            in.setDestination(c);
            in.setRotationTransformation(turn.getConjugated());
            in.updateCache();
        }
    }

    /** The inside opening, in front of the interior door, facing into the console room. */
    public static Side inside(TardisRecord tardis) {
        Tuning.DoorTuning t = TardisContent.tuning().door();
        BlockPos door = interiorDoor(tardis);
        Vec3 c = Vec3.atBottomCenterOf(door).add(0, t.bottom() + t.height() / 2, 0)
                .add(Vec3.atLowerCornerOf(t.interiorFacing().getNormal()).scale(0.5 + t.offset()));
        return new Side(c, t.interiorFacing());
    }

    /** The in-plane width axis for a portal whose visible side faces {@code facing} (width x up = facing). */
    public static Vec3 axisW(Direction facing) {
        return new Vec3(facing.getStepZ(), 0, -facing.getStepX());
    }

    /**
     * The turn that carries the view through the doorway: looking into the first opening (against {@code from}, its
     * facing) comes out looking into the room beyond the second (along {@code to}, its facing).
     */
    public static DQuaternion rotation(Direction from, Direction to) {
        double a = Math.atan2(-from.getStepX(), -from.getStepZ());
        double b = Math.atan2(to.getStepX(), to.getStepZ());
        return DQuaternion.rotationByRadians(new Vec3(0, 1, 0), b - a);
    }

    /** Opens the doors: builds the interior if needed and puts up the two portals. Returns false if it can't. */
    public static boolean open(MinecraftServer server, TardisRecord tardis) {
        Optional<Host> h = host(server, tardis);
        if (h.isPresent()) {
            return h.get().isOpen(server, tardis) || h.get().setOpen(server, tardis, true);
        }
        if (isOpen(tardis)) {
            return true;
        }
        FreeFlight.recover(server, tardis); // a lost box or a missing police box: put back first (2026-11-20)
        Optional<GlobalPos> where = tardis.location();
        if (where.isEmpty() || Interiors.ensureHome(server, tardis).isEmpty()) {
            return false;
        }
        Optional<TardisBody> body = FreeFlight.body(server, tardis);
        if (FreeFlight.isLoose(tardis) && body.isEmpty()) {
            return false;
        }
        ServerLevel world = body.map(b -> (ServerLevel) b.level()).orElseGet(() -> server.getLevel(
                where.get().dimension()));
        Optional<ServerLevel> interior = insideLevel(server, tardis);
        if (world == null || interior.isEmpty()) {
            return false;
        }
        Side out = body.map(Doors::outside).orElseGet(() -> outside(where.get().pos(),
                Exteriors.facing(world, where.get().pos())));
        Optional<Portal[]> pair = link(world, out, interior.get(), inside(tardis));
        if (pair.isEmpty()) {
            return false;
        }
        Portal portal = pair.get()[0];
        Portal back = pair.get()[1];
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("open", true);
        tag.putUUID("outside", portal.getUUID());
        tag.putUUID("inside", back.getUUID());
        tardis.setModuleData(MODULE, tag);
        if (body.isPresent()) {
            body.get().setDoors(true, false);
        } else {
            setOpen(world, where.get().pos(), true);
        }
        setOpen(interior.get(), interiorDoor(tardis), true);
        TardisRB.LOG.debug("[door] {} opened at {}", tardis.name(), out.center());
        return true;
    }

    /**
     * Puts up a two-way doorway: a portal at {@code a} showing {@code b}, and its reverse at {@code b} showing
     * {@code a}, both sized from the door tuning. Returns the two portals (a's first).
     */
    public static Optional<Portal[]> link(ServerLevel aLevel, Side a, ServerLevel bLevel, Side b) {
        Tuning.DoorTuning t = TardisContent.tuning().door();
        Portal portal = Portal.ENTITY_TYPE.create(aLevel);
        if (portal == null) {
            return Optional.empty();
        }
        portal.setOriginPos(a.center());
        portal.setOrientationAndSize(axisW(a.facing()), new Vec3(0, 1, 0), t.width(), t.height());
        PortalAPI.setPortalTransformation(portal, bLevel.dimension(), b.center(), rotation(a.facing(), b.facing()),
                1.0);
        portal.portalTag = TAG;
        // a loose box's doorway moves every tick: the default animation would trail each move by several ticks
        portal.disableDefaultAnimation();
        PortalAPI.spawnServerEntity(portal);
        Portal back = PortalAPI.createReversePortal(portal);
        back.portalTag = TAG;
        back.disableDefaultAnimation();
        PortalAPI.spawnServerEntity(back);
        return Optional.of(new Portal[] {portal, back});
    }

    /**
     * Starts shutting the doors (Aaron, 2026-11-04): the doors swing shut, and only once they are closed
     * ({@code door.close_ticks} later) do the portals go, so the view through the doorway lasts as long as the gap.
     * With no swing time the doors close at once.
     */
    public static void shut(MinecraftServer server, TardisRecord tardis) {
        Optional<Host> h = host(server, tardis);
        if (h.isPresent()) {
            h.get().setOpen(server, tardis, false);
            return;
        }
        CompoundTag tag = tardis.moduleData(MODULE);
        if (!tag.getBoolean("open") || tag.contains("closing_at")) {
            return;
        }
        int ticks = TardisContent.tuning().door().closeTicks();
        if (ticks <= 0) {
            close(server, tardis);
            return;
        }
        tag.putLong("closing_at", server.overworld().getGameTime() + ticks);
        tardis.setModuleData(MODULE, tag);
        if (FreeFlight.isLoose(tardis)) {
            FreeFlight.body(server, tardis).ifPresent(b -> b.setDoors(true, true));
        } else {
            exterior(server, tardis).ifPresent(l -> setClosing(l, tardis.location().get().pos(), true));
        }
    }

    /** Stops the doors shutting: they swing open again and the portals stay. */
    static void reopen(MinecraftServer server, TardisRecord tardis) {
        CompoundTag tag = tardis.moduleData(MODULE);
        tag.remove("closing_at");
        tardis.setModuleData(MODULE, tag);
        if (FreeFlight.isLoose(tardis)) {
            FreeFlight.body(server, tardis).ifPresent(b -> b.setDoors(true, false));
        } else {
            exterior(server, tardis).ifPresent(l -> setClosing(l, tardis.location().get().pos(), false));
        }
    }

    private static Optional<ServerLevel> exterior(MinecraftServer server, TardisRecord tardis) {
        return tardis.location().map(g -> server.getLevel(g.dimension()));
    }

    /**
     * Closes the doors now: anyone standing in a doorway is first stepped out in front of it (into the world outside,
     * or into the console room), so nobody is left inside the shut door block; then both portals go.
     */
    public static void close(MinecraftServer server, TardisRecord tardis) {
        Optional<Host> h = host(server, tardis);
        if (h.isPresent()) {
            h.get().setOpen(server, tardis, false);
            if (!tardis.moduleData(MODULE).getBoolean("open")) {
                return;
            }
            // our doorway from a time it flew loose is still up: take it down too
        }
        CompoundTag tag = tardis.moduleData(MODULE);
        if (!tag.getBoolean("open")) {
            return;
        }
        Optional<TardisBody> body = FreeFlight.body(server, tardis);
        if (body.isPresent()) {
            remove((ServerLevel) body.get().level(), tag, "outside");
            body.get().setDoors(false, false);
        } else {
            tardis.location().ifPresent(g -> {
                ServerLevel l = server.getLevel(g.dimension());
                if (l != null) {
                    remove(l, tag, "outside");
                    if (!FreeFlight.isLoose(tardis)) {
                        clearDoorway(l, g.pos(), Exteriors.facing(l, g.pos()));
                        setOpen(l, g.pos(), false);
                    }
                }
            });
        }
        insideLevel(server, tardis).ifPresent(l -> {
            remove(l, tag, "inside");
            clearDoorway(l, interiorDoor(tardis), TardisContent.tuning().door().interiorFacing());
            setOpen(l, interiorDoor(tardis), false);
        });
        tardis.setModuleData(MODULE, new CompoundTag());
    }

    /**
     * Moves every entity overlapping the two door blocks at {@code base} to just in front of the doorway (the way
     * {@code facing} points), keeping its look, so the closed door doesn't trap it or let it slip through the wall.
     */
    static void clearDoorway(ServerLevel level, BlockPos base, Direction facing) {
        AABB doorway = new AABB(base).expandTowards(0, 1, 0).deflate(0.01);
        Vec3 front = Vec3.atBottomCenterOf(base.relative(facing));
        for (Entity e : level.getEntitiesOfClass(Entity.class, doorway, x -> !(x instanceof Portal) && !x.isRemoved()
                && !x.isPassenger())) {
            e.teleportTo(front.x, front.y, front.z);
            e.setDeltaMovement(Vec3.ZERO);
            e.resetFallDistance();
            TardisRB.LOG.debug("[door] stepped {} out of the closing doorway at {}", e.getName().getString(), base);
        }
    }

    /** The interior door's lower block. */
    public static BlockPos interiorDoor(TardisRecord tardis) {
        MinecraftServer server = server();
        BlockPos origin = (server == null ? Optional.<Interiors.Home>empty() : Interiors.home(server, tardis))
                .map(Interiors.Home::origin).orElseGet(() -> Interiors.origin(tardis.plot()));
        return origin.offset(TardisContent.tuning().door().interiorDoor());
    }

    /** Opens or shuts the two door blocks (exterior or interior) whose lower block is at {@code base}. */
    static void setOpen(ServerLevel level, BlockPos base, boolean open) {
        for (BlockPos p : new BlockPos[] {base, base.above()}) {
            BlockState state = level.getBlockState(p);
            if (!state.hasProperty(BlockStateProperties.OPEN)) {
                continue;
            }
            BlockState next = state.setValue(BlockStateProperties.OPEN, open);
            if (next.hasProperty(ExteriorBlock.CLOSING)) {
                next = next.setValue(ExteriorBlock.CLOSING, false);
            }
            if (next != state) {
                level.setBlock(p, next, Block.UPDATE_ALL);
            }
        }
    }

    /** Marks the police box's doors as swinging shut (the renderer plays the swing) or not. */
    static void setClosing(ServerLevel level, BlockPos base, boolean closing) {
        for (BlockPos p : new BlockPos[] {base, base.above()}) {
            BlockState state = level.getBlockState(p);
            if (state.hasProperty(ExteriorBlock.CLOSING) && state.getValue(ExteriorBlock.CLOSING) != closing) {
                level.setBlock(p, state.setValue(ExteriorBlock.CLOSING, closing), Block.UPDATE_ALL);
            }
        }
    }

    private static void remove(ServerLevel level, CompoundTag tag, String key) {
        if (!tag.hasUUID(key)) {
            return;
        }
        UUID id = tag.getUUID(key);
        Entity e = level.getEntity(id);
        if (e != null) {
            e.discard();
        }
    }

    /** Using the doors: open ones start to shut, shutting ones swing open again, shut ones open. */
    public static boolean toggle(MinecraftServer server, TardisRecord tardis) {
        Optional<Host> h = host(server, tardis);
        if (h.isPresent()) {
            return h.get().setOpen(server, tardis, !h.get().isOpen(server, tardis));
        }
        if (isClosing(tardis)) {
            reopen(server, tardis);
            return true;
        }
        if (isOpen(tardis)) {
            shut(server, tardis);
            return true;
        }
        return open(server, tardis);
    }
}
