package com.porcupinestudios.tardisrb.door;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.ExteriorBlock;
import com.porcupinestudios.tardisrb.block.ExteriorWindowBlock;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.flight.FreeFlight;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Tuning;
import com.porcupinestudios.tardisrb.vortex.Vortex;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import qouteall.imm_ptl.core.api.PortalAPI;
import qouteall.imm_ptl.core.portal.Portal;

/**
 * Windows onto the outside (Kayla, 2026-12-09: "windows that link to the exterior's windows"). While a TARDIS stands
 * landed, each {@code exterior_window} block in its console room gets a one-way Immersive Portals view, set into the
 * block's recess, of the world outside the police box: a window on the room's wall that faces the same way as the
 * box's front (as seen through the interior door) looks out of the box's front, and so on round. All of them look out
 * from the box's own windows ({@code door.windows.height} above its floor, {@code out} from its middle), so the box's
 * walls are not in the view (and {@code ExteriorRenderer.viewedFromInside} hides the box while drawing it).
 *
 * <p>The views can't be walked through or clicked through. They go while the box is in flight (no location, the
 * vortex, or loose), and come back on landing. What is up is kept in the record's module data {@code
 * tardis_rb:windows}: where the box stood ({@code at}) and the portal ids; a view loaded from disk that is no longer
 * listed is dropped.
 */
public final class Windows {
    public static final String MODULE = "tardis_rb:windows";
    public static final String TAG = "tardis_rb:window";

    private Windows() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Windows::onTick);
        NeoForge.EVENT_BUS.addListener(Windows::onJoin);
    }

    private static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        Tuning.DoorTuning.Windows t = TardisContent.tuning().door().windows();
        if (server.overworld().getGameTime() % t.checkTicks() != 0) {
            return;
        }
        for (TardisRecord tardis : TardisManager.get(server).all()) {
            sync(server, tardis);
        }
    }

    private static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !event.loadedFromDisk() || !(event.getEntity() instanceof Portal p)
                || !TAG.equals(p.portalTag) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        UUID id = p.getUUID();
        boolean listed = TardisManager.get(level.getServer()).all().stream()
                .flatMap(t -> ids(t.moduleData(MODULE)).stream()).anyMatch(id::equals);
        if (!listed) {
            event.setCanceled(true);
        }
    }

    /** Where the box stands now, as a key: empty while there should be no views. */
    static String key(MinecraftServer server, TardisRecord tardis) {
        Optional<GlobalPos> at = tardis.location();
        if (!TardisContent.tuning().door().windows().enabled() || at.isEmpty() || Vortex.inVortex(tardis)
                || FreeFlight.isLoose(tardis) || Interiors.level(server).isEmpty()) {
            return "";
        }
        ServerLevel world = server.getLevel(at.get().dimension());
        if (world == null || !world.isLoaded(at.get().pos())) {
            return "";
        }
        BlockState box = world.getBlockState(at.get().pos());
        if (!(box.getBlock() instanceof ExteriorBlock)) {
            return "";
        }
        return at.get().dimension().location() + "@" + at.get().pos().asLong() + "/"
                + box.getValue(ExteriorBlock.FACING).getSerializedName() + "/" + tardis.plot();
    }

    /** Puts the views up, moves them or takes them down to match where the box is. */
    public static void sync(MinecraftServer server, TardisRecord tardis) {
        CompoundTag tag = tardis.moduleData(MODULE);
        String key = key(server, tardis);
        if (key.equals(tag.getString("at"))) {
            return;
        }
        clear(server, tardis);
        if (key.isEmpty()) {
            return;
        }
        GlobalPos at = tardis.location().orElseThrow();
        ServerLevel world = server.getLevel(at.dimension());
        ServerLevel interior = Interiors.level(server).orElseThrow();
        Direction front = world.getBlockState(at.pos()).getValue(ExteriorBlock.FACING);
        List<BlockPos> windows = find(interior, tardis);
        Vec3 middle = roomMiddle(interior, tardis);
        ListTag ids = new ListTag();
        for (BlockPos p : windows) {
            Direction d = interior.getBlockState(p).getValue(ExteriorWindowBlock.FACING);
            Portal portal = view(interior, p, d, world, at.pos(), front, side(p, d, middle));
            if (portal != null) {
                ids.add(NbtUtils.createUUID(portal.getUUID()));
            }
        }
        CompoundTag next = new CompoundTag();
        next.putString("at", key);
        next.put("portals", ids);
        tardis.setModuleData(MODULE, next);
        TardisRB.LOG.debug("[windows] {}: {} views out at {}", tardis.name(), ids.size(), at);
    }

    /** Takes the views down. */
    public static void clear(MinecraftServer server, TardisRecord tardis) {
        List<UUID> ids = ids(tardis.moduleData(MODULE));
        if (!ids.isEmpty()) {
            Interiors.level(server).ifPresent(l -> {
                for (UUID id : ids) {
                    Entity e = l.getEntity(id);
                    if (e != null) {
                        e.discard();
                    }
                }
            });
        }
        tardis.setModuleData(MODULE, new CompoundTag());
    }

    static List<UUID> ids(CompoundTag tag) {
        List<UUID> out = new ArrayList<>();
        for (Tag t : tag.getList("portals", Tag.TAG_INT_ARRAY)) {
            out.add(NbtUtils.loadUUID(t));
        }
        return out;
    }

    /** The middle of the console room (its structure's box). */
    static Vec3 roomMiddle(ServerLevel interior, TardisRecord tardis) {
        Tuning.Interior t = TardisContent.tuning().interior();
        BlockPos corner = Interiors.origin(tardis.plot()).offset(Interiors.roomOffset(interior.getServer(),
                Interiors.room(tardis)));
        Vec3i size = interior.getStructureManager().get(Interiors.room(tardis)).map(s -> s.getSize()).orElse(Vec3i.ZERO);
        return Vec3.atLowerCornerOf(corner).add(size.getX() / 2.0, size.getY() / 2.0, size.getZ() / 2.0);
    }

    /**
     * Which of the box's two windows on a face a room window stands for: the one on the same side of its wall's
     * middle, as you look at it (-1 left, 1 right, 0 on the middle line).
     */
    public static int side(BlockPos p, Direction d, Vec3 middle) {
        double along = Vec3.atCenterOf(p).subtract(middle).dot(Doors.axisW(d));
        return Math.abs(along) < 0.75 ? 0 : (int) Math.signum(along);
    }

    /** The exterior windows in the console room (its structure's box), up to {@code max}. */
    static List<BlockPos> find(ServerLevel interior, TardisRecord tardis) {
        Tuning.Interior t = TardisContent.tuning().interior();
        BlockPos corner = Interiors.origin(tardis.plot()).offset(Interiors.roomOffset(interior.getServer(),
                Interiors.room(tardis)));
        Vec3i size = interior.getStructureManager().get(Interiors.room(tardis)).map(s -> s.getSize()).orElse(Vec3i.ZERO);
        int max = TardisContent.tuning().door().windows().max();
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(corner, corner.offset(size).offset(-1, -1, -1))) {
            if (out.size() >= max) {
                break;
            }
            BlockState state = interior.getBlockState(p);
            if (state.getBlock() instanceof ExteriorWindowBlock w && state.getValue(ExteriorWindowBlock.PART)
                    == w.middle() && state.getValue(ExteriorWindowBlock.FACING).getAxis().isHorizontal()) {
                out.add(p.immutable());
            }
        }
        return out;
    }

    /**
     * The way a window facing {@code d} (into the room) looks out of the box whose front faces {@code front}: the
     * interior door looks out of the front, so the room is turned by the same steps that take the view into the door
     * (against its facing) to the box's front.
     */
    public static Direction outward(Direction d, Direction interiorFacing, Direction front) {
        Direction look = d.getOpposite();
        Direction from = interiorFacing.getOpposite();
        while (from != front) {
            from = from.getClockWise();
            look = look.getClockWise();
        }
        return look;
    }

    /**
     * Puts up one window's view: the window block at {@code p} (facing {@code d}) looks out of the box at {@code box},
     * from the box window on {@code side} of that face (as seen from inside: -1 left, 1 right, 0 the middle).
     */
    public static Portal view(ServerLevel interior, BlockPos p, Direction d, ServerLevel world, BlockPos box,
            Direction front, int side) {
        Tuning.DoorTuning.Windows t = TardisContent.tuning().door().windows();
        Portal portal = Portal.ENTITY_TYPE.create(interior);
        if (portal == null) {
            return null;
        }
        int w = 1;
        int h = 1;
        if (interior.getBlockState(p).getBlock() instanceof ExteriorWindowBlock b) {
            w = b.width();
            h = b.height();
        }
        Direction look = outward(d, TardisContent.tuning().door().interiorFacing(), front);
        // the middle piece is the bottom one of the middle pair when the picture is an even number of blocks high
        Vec3 origin = Vec3.atCenterOf(p).add(Vec3.atLowerCornerOf(d.getNormal()).scale(0.5 - t.depth()))
                .add(0, h % 2 == 0 ? 0.5 : 0, 0);
        Vec3 dest = Vec3.atBottomCenterOf(box).add(0, t.height(), 0)
                .add(Vec3.atLowerCornerOf(look.getNormal()).scale(t.out()))
                .add(Doors.axisW(look.getOpposite()).scale(side * t.spread()));
        portal.setOriginPos(origin);
        // the glass: the picture but for its frame
        portal.setOrientationAndSize(Doors.axisW(d), new Vec3(0, 1, 0), Math.max(0.1, w - 2 * t.frame()),
                Math.max(0.1, h - 2 * t.frame()));
        PortalAPI.setPortalTransformation(portal, world.dimension(), dest, Doors.rotation(d, look), 1.0);
        portal.portalTag = TAG;
        portal.setTeleportable(false);
        portal.setInteractable(false);
        portal.setCrossPortalCollisionEnabled(false);
        PortalAPI.spawnServerEntity(portal);
        return portal;
    }
}
