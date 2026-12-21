package com.porcupinestudios.stormlight.weather.crem;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.ringbearer.api.weather.StormWalls;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.weather.shelter.LeeField;
import com.porcupinestudios.stormlight.weather.shelter.StormShelter;
import com.porcupinestudios.stormlight.world.Realms;
import it.unimi.dsi.fastutil.ints.Int2ShortOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Crem in play (docs/plans/crem.md): what highstorms leave behind on Roshar, by the storm shadow map
 * ({@link StormShelter}). Soft crem coats the faces of any block out of the wind ({@link CremCoat}, beside the blocks)
 * and thins between storms; banks of crem-stone grow slowly west of what stands in the wind. {@link CremRules} holds
 * the arithmetic.
 *
 * <p>Each loaded chunk is looked at every {@code check_ticks}: the storms that have passed since it was last up to date
 * are worked out from the schedule and laid at once, so a chunk away for years costs the same as one storm. A chunk
 * waits for its eight neighbours ({@link #advance}), so what it gets doesn't depend on which came first. New land starts as
 * weathered as it will ever be; land from before crem existed starts clean.
 */
public final class Crem {
    /** Never coated. */
    public static final TagKey<Block> IGNORES = TagKey.create(Registries.BLOCK, StormlightArchive.id("crem_ignores"));
    /** Natural ground banks may grow on: paving and floors stay clear. */
    public static final TagKey<Block> BANK_GROUND = TagKey.create(Registries.BLOCK, StormlightArchive.id("crem_bank_ground"));
    /** Can't be used under a thick coat, besides every block with a menu. */
    public static final TagKey<Block> LOCKS = TagKey.create(Registries.BLOCK, StormlightArchive.id("crem_locks"));
    /** Tools that scrape crem off. */
    public static final TagKey<Item> SCRAPERS = TagKey.create(Registries.ITEM, StormlightArchive.id("crem_scrapers"));

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, StormlightArchive.MOD_ID);
    public static final Supplier<AttachmentType<CremCoat>> COAT = ATTACHMENTS.register("crem",
            () -> AttachmentType.builder(CremCoat::new)
                    .serialize(CremCoat.CODEC, c -> c.time != CremCoat.NEVER || !c.blocks.isEmpty()).build());

    /** How deep a column's open sides are searched below its top. */
    private static final int SIDE_LIMIT = 64;

    private static volatile CremSettings settings = CremSettings.of(new JsonObject());

    /** The coat's level on a block as the client knows it; set by the client. */
    public static java.util.function.ToIntFunction<BlockPos> clientLevel = pos -> 0;

    /** Per world: chunks still to look at this round, and chunks to send at the end of the tick. */
    private static final class Work {
        long[] round = new long[0];
        int next;
        final Set<LevelChunk> send = new LinkedHashSet<>();
    }

    private static final Map<ServerLevel, Work> WORK = new WeakHashMap<>();
    /** Counts storms laid by command, so banks take their turns under them too. */
    private static long commanded;

    private Crem() {}

    public static CremSettings settings() {
        return settings;
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        CremNet.register(modBus);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new Loader()));
        NeoForge.EVENT_BUS.addListener(Crem::chunkLoad);
        NeoForge.EVENT_BUS.addListener((ChunkWatchEvent.Sent e) -> {
            CremCoat coat = coat(e.getChunk());
            if (coat != null && !coat.blocks.isEmpty()) {
                PacketDistributor.sendToPlayer(e.getPlayer(), packet(e.getChunk(), coat));
            }
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                WORK.remove(level);
            }
        });
        NeoForge.EVENT_BUS.addListener(Crem::levelTick);
        NeoForge.EVENT_BUS.addListener(Crem::use);
    }

    // ---- keeping chunks up to date ----

    private static Work work(ServerLevel level) {
        return WORK.computeIfAbsent(level, l -> new Work());
    }

    /** The crem on a chunk, or null if it never had any. */
    public static CremCoat coat(LevelChunk chunk) {
        return chunk.getExistingData(COAT).orElse(null);
    }

    private static CremNet.Coat packet(LevelChunk chunk, CremCoat coat) {
        return new CremNet.Coat(chunk.getPos().x, chunk.getPos().z, coat.pack());
    }

    private static void changed(ServerLevel level, LevelChunk chunk) {
        chunk.setUnsaved(true);
        work(level).send.add(chunk);
    }

    private static void chunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)
                || !Realms.isRoshar(level)) {
            return;
        }
        CremCoat coat = chunk.getData(COAT);
        if (coat.time == CremCoat.NEVER) {
            long now = level.getGameTime();
            coat.time = event.isNewChunk() ? now - window(level) : now;
            coat.banked = coat.time;
            chunk.setUnsaved(true);
        }
    }

    /** Ticks within which enough storms pass that nothing older shows. */
    private static long window(ServerLevel level) {
        var weather = Weathers.settings(level);
        double period = weather == null || weather.stormWalls == null ? 4 : weather.stormWalls.periodDays();
        return Math.round(period * 24000 * (settings.settleStorms() + 1));
    }

    private static void levelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (Realms.isRoshar(level)) {
            LeeField field = StormShelter.field(level);
            if (field.pending() == 0) { // the shadow map has settled
                round(level, field);
            }
        }
        Work w = WORK.get(level);
        if (w != null && !w.send.isEmpty()) {
            for (LevelChunk chunk : w.send) {
                CremCoat coat = coat(chunk);
                if (coat != null) {
                    PacketDistributor.sendToPlayersTrackingChunk(level, chunk.getPos(), packet(chunk, coat));
                }
            }
            w.send.clear();
        }
    }

    private static void round(ServerLevel level, LeeField field) {
        Work w = work(level);
        if (w.next >= w.round.length) {
            w.round = field.keys();
            w.next = 0;
        }
        int look = w.round.length / settings.checkTicks() + 1;
        int budget = settings.chunksPerTick();
        while (look-- > 0 && budget > 0 && w.next < w.round.length) {
            long key = w.round[w.next++];
            LevelChunk chunk = level.getChunkSource().getChunkNow(LeeField.keyX(key), LeeField.keyZ(key));
            if (chunk != null && advance(level, chunk, level.getGameTime())) {
                budget--;
            }
        }
    }

    /**
     * Brings a chunk up to game tick {@code now} by the storms' schedule; whether there was anything to do. Its banks
     * come first; its soft crem waits until the banks of the chunks round it are up to date too, so it lies the same
     * whichever chunk was looked at first.
     */
    private static boolean advance(ServerLevel level, LevelChunk chunk, long now) {
        CremCoat coat = coat(chunk);
        var weather = Weathers.settings(level);
        if (coat == null || coat.time == CremCoat.NEVER || weather == null || weather.stormWalls == null) {
            return false;
        }
        if (now < coat.time || now < coat.banked) { // the world was rolled back
            coat.time = Math.min(coat.time, now);
            coat.banked = Math.min(coat.banked, now);
            if (coat.lastStorm > now) {
                coat.lastStorm = now;
                coat.thinned = 0;
            }
        }
        CremSettings s = settings;
        LeeField field = StormShelter.field(level);
        boolean did = false;
        List<Storm> storms = stormsOver(level, chunk, weather.stormWalls, coat.banked, now);
        if (storms.isEmpty()) {
            coat.banked = now;
        } else if (surrounded(level, field, chunk, CremCoat.NEVER)) {
            banks(level, field, chunk, coat, storms);
            coat.banked = now;
            chunk.setUnsaved(true);
            did = true;
        }
        storms = stormsOver(level, chunk, weather.stormWalls, coat.time, now);
        if (!storms.isEmpty()) {
            if (field.pending() == 0 && surrounded(level, field, chunk, storms.get(storms.size() - 1).over())) {
                soft(level, field, chunk, coat, storms, now);
                coat.time = now;
                did = true;
            }
            return did;
        }
        coat.time = now;
        if (coat.lastStorm != CremCoat.NEVER && !coat.blocks.isEmpty()
                && CremRules.thinSteps(s, now - coat.lastStorm) > coat.thinned) {
            thinTo(s, coat, now);
            changed(level, chunk);
            did = true;
        }
        return did;
    }

    /** The storms that ended over a chunk after {@code from} and by {@code now}, as far back as still shows. */
    private static List<Storm> stormsOver(ServerLevel level, LevelChunk chunk, StormWalls.Settings walls, long from,
            long now) {
        long after = Math.round((walls.wallMinutes() / 60 + walls.stormHours()) * 1000); // crem lies once it is over
        from = Math.max(from, now - window(level));
        List<Storm> out = new ArrayList<>();
        for (StormWalls.Arrival a : Weathers.stormWallsBetween(level, chunk.getPos().getMiddleBlockX(),
                chunk.getPos().getMiddleBlockZ(), from - after, now - after)) {
            if (a.strength() >= settings.minStrength()) {
                out.add(new Storm(a.index(), (long) Math.ceil(a.tick()) + after));
            }
        }
        return out;
    }

    /** One storm to lay: its number (whose turn it is among the banks) and the game tick it was over. */
    private record Storm(long index, long over) {}

    /** Lays storms' soft crem on a chunk, thinning between them and up to {@code now}. */
    private static void soft(ServerLevel level, LeeField field, LevelChunk chunk, CremCoat coat, List<Storm> storms,
            long now) {
        CremSettings s = settings;
        Int2ShortOpenHashMap holds = holds(level, field, chunk);
        for (Storm storm : storms) {
            thinTo(s, coat, storm.over());
            Int2ShortOpenHashMap next = new Int2ShortOpenHashMap(holds.size());
            for (var e : holds.int2ShortEntrySet()) {
                int was = CremCoat.level(coat.blocks.get(e.getIntKey()));
                int is = CremRules.storm(s, was, CremCoat.level(e.getShortValue()));
                if (is > 0) {
                    next.put(e.getIntKey(), CremCoat.value(is, CremCoat.faces(e.getShortValue())));
                }
            }
            coat.blocks.clear(); // what the wind reaches now is scoured clean
            coat.blocks.putAll(next);
            coat.lastStorm = storm.over();
            coat.thinned = 0;
        }
        thinTo(s, coat, now);
        changed(level, chunk);
    }

    private static void thinTo(CremSettings s, CremCoat coat, long tick) {
        if (coat.lastStorm == CremCoat.NEVER) {
            return;
        }
        int steps = CremRules.thinSteps(s, tick - coat.lastStorm);
        coat.thin(steps - coat.thinned);
        coat.thinned = Math.max(coat.thinned, steps);
    }

    /** Whether the chunks round one are loaded and read, with their banks up to date with game tick {@code banked}. */
    private static boolean surrounded(ServerLevel level, LeeField field, LevelChunk chunk, long banked) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int cx = chunk.getPos().x + dx;
                int cz = chunk.getPos().z + dz;
                LevelChunk near = field.get(cx, cz) == null ? null : level.getChunkSource().getChunkNow(cx, cz);
                if (near == null) {
                    return false;
                }
                CremCoat coat = banked == CremCoat.NEVER ? null : coat(near);
                if (banked != CremCoat.NEVER && (coat == null || coat.banked < banked)) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---- soft crem ----

    private static final Direction[] SIDES = {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH};

    /** What each open block of a chunk can hold: its level and which faces, from their depth in the storm shadow. */
    private static Int2ShortOpenHashMap holds(ServerLevel level, LeeField field, LevelChunk chunk) {
        CremSettings s = settings;
        Int2ShortOpenHashMap out = new Int2ShortOpenHashMap();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos beside = new BlockPos.MutableBlockPos();
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = chunk.getPos().getBlockX(lx);
                int z = chunk.getPos().getBlockZ(lz);
                int top = (int) field.top(x, z);
                int low = top - 1;
                for (Direction d : SIDES) {
                    low = Math.min(low, (int) field.top(x + d.getStepX(), z + d.getStepZ()));
                }
                low = Math.max(Math.max(low, top - SIDE_LIMIT), chunk.getMinBuildHeight());
                double lee = field.lee(x, z);
                BlockState above = null;
                for (int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, lx, lz) + 1; y >= low; y--) {
                    pos.set(x, y, z);
                    BlockState state = chunk.getBlockState(pos);
                    BlockState over = above;
                    above = state;
                    if (state.isAir() || state.is(IGNORES) || state.getCollisionShape(level, pos).isEmpty()) {
                        continue;
                    }
                    int hold = 0;
                    int faces = 0;
                    if (y >= top - 1 && over != null && over.getFluidState().isEmpty()
                            && !over.isSolidRender(level, pos.above())) {
                        int h = CremRules.hold(s, lee - (y + 1));
                        if (h > 0) {
                            hold = h;
                            faces |= 1 << Direction.UP.get3DDataValue();
                        }
                    }
                    for (Direction d : SIDES) {
                        int nx = x + d.getStepX();
                        int nz = z + d.getStepZ();
                        if (y < field.top(nx, nz)) {
                            continue; // not open to the sky on this side
                        }
                        int h = CremRules.hold(s, field.lee(nx, nz) - (y + 0.5));
                        if (h <= 0) {
                            continue;
                        }
                        BlockState next = level.getBlockState(beside.set(nx, y, nz));
                        if (next.getFluidState().isEmpty() && !next.isSolidRender(level, beside)) {
                            hold = Math.max(hold, h);
                            faces |= 1 << d.get3DDataValue();
                        }
                    }
                    if (hold > 0) {
                        out.put(CremCoat.key(x, y, z), CremCoat.value(hold, faces));
                    }
                }
            }
        }
        return out;
    }

    // ---- banks ----

    /** The land's surface in a column without the crem-stone lying on it. */
    private static int base(ServerLevel level, LeeField field, int x, int z) {
        int y = (int) field.top(x, z) - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        while (y > level.getMinBuildHeight() && level.getBlockState(pos.setY(y)).is(SAContent.CREM_STONE.get())) {
            y--;
        }
        return y + 1;
    }

    /** Grows the chunk's banks by the storms whose turn it is. */
    private static void banks(ServerLevel level, LeeField field, LevelChunk chunk, CremCoat coat, List<Storm> storms) {
        CremSettings s = settings;
        if (s.bankMax() == 0) {
            return;
        }
        int bx = chunk.getPos().getMinBlockX();
        int bz = chunk.getPos().getMinBlockZ();
        // read before anything is placed: this chunk and the one east, a chunk to each side
        int[] base = new int[32 * 48];
        for (int z = 0; z < 48; z++) {
            for (int x = 0; x < 32; x++) {
                base[z * 32 + x] = base(level, field, bx + x, bz + z - 16);
            }
        }
        CremRules.Ground ground = (x, z) -> base[(z - bz + 16) * 32 + x - bx];
        BlockState stone = SAContent.CREM_STONE.get().defaultBlockState();
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = bx + lx;
                int z = bz + lz;
                CremRules.Bank bank = CremRules.bank(s, ground, x, z);
                int end = bank.end();
                int bottom = ground.at(x, z);
                int top = (int) field.top(x, z);
                if (top >= bottom + end || !level.getBlockState(new BlockPos(x, bottom - 1, z)).is(BANK_GROUND)) {
                    continue;
                }
                int grow = 0;
                for (Storm storm : storms) {
                    if (CremRules.bankGrows(s, storm.index(), bank.distance())) {
                        grow++;
                    }
                }
                int to = Math.min(bottom + end, top + grow);
                short soft = coat.blocks.get(CremCoat.key(x, top - 1, z));
                int y = top;
                for (; y < to; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState there = level.getBlockState(pos);
                    if (!there.isAir() && !(there.canBeReplaced() && there.getFluidState().isEmpty())) {
                        break; // a rockbud, a fence, water: the bank stops under it
                    }
                    level.setBlock(pos, stone, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
                if (y > top) {
                    if (CremCoat.level(soft) > 0) { // the soft crem now lies on the bank
                        coat.blocks.put(CremCoat.key(x, y - 1, z),
                                CremCoat.value(CremCoat.level(soft), 1 << Direction.UP.get3DDataValue()));
                    }
                }
            }
        }
    }

    // ---- blocks and players ----

    /** A block in a loaded chunk changed ({@code mixin/LevelChunkShelterMixin}): its coat goes with it. */
    public static void blockChanged(LevelChunk chunk, BlockPos pos, BlockState before, BlockState after) {
        if (before.getBlock() == after.getBlock() || !(chunk.getLevel() instanceof ServerLevel level)) {
            return;
        }
        CremCoat coat = coat(chunk);
        if (coat != null && !coat.blocks.isEmpty() && coat.blocks.containsKey(CremCoat.key(pos))) {
            coat.blocks.remove(CremCoat.key(pos));
            changed(level, chunk);
        }
    }

    /** The soft crem on a block, 0-15 (either side). */
    public static int level(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return clientLevel.applyAsInt(pos);
        }
        CremCoat coat = level.isLoaded(pos) ? coat(level.getChunkAt(pos)) : null;
        return coat == null ? 0 : coat.level(pos);
    }

    /** Takes crem off a block; whether there was any. */
    public static boolean scrape(ServerLevel level, BlockPos pos, int levels) {
        LevelChunk chunk = level.getChunkAt(pos);
        CremCoat coat = coat(chunk);
        int key = CremCoat.key(pos);
        short was = coat == null ? 0 : coat.blocks.get(key);
        if (CremCoat.level(was) == 0) {
            return false;
        }
        int left = CremCoat.level(was) - levels;
        if (left > 0) {
            coat.blocks.put(key, CremCoat.value(left, CremCoat.faces(was)));
        } else {
            coat.blocks.remove(key);
        }
        changed(level, chunk);
        return true;
    }

    /** Whether a block is crusted shut: it opens a menu (or is in {@code #crem_locks}) and its coat is thick. */
    public static boolean locked(Level level, BlockPos pos, BlockState state) {
        int thick = level(level, pos);
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            thick = Math.max(thick, level(level, pos.relative(ChestBlock.getConnectedDirection(state))));
        }
        return thick >= settings.lockLevel() && (state.is(LOCKS)
                || level.getBlockEntity(pos) instanceof MenuProvider || state.getMenuProvider(level, pos) != null);
    }

    private static void use(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        if (player.isSpectator()) {
            return;
        }
        if (stack.is(SCRAPERS) && level(level, pos) > 0) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
            if (level instanceof ServerLevel server && scrape(server, pos, settings.scrape())) {
                server.playSound(null, pos, SoundEvents.BRUSH_GRAVEL, SoundSource.BLOCKS, 1, 0.8f);
                var at = event.getHitVec().getLocation();
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, SAContent.CREM.get().defaultBlockState()),
                        at.x, at.y, at.z, 12, 0.2, 0.2, 0.2, 0.05);
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
            }
            return;
        }
        boolean placing = player.isSecondaryUseActive() && !stack.isEmpty(); // sneaking: the item is used, not the block
        if (!placing && locked(level, pos, level.getBlockState(pos))) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            if (!level.isClientSide && event.getHand() == InteractionHand.MAIN_HAND) {
                player.displayClientMessage(Component.translatable("message.stormlight_archive.crem_locked"), true);
                level.playSound(null, pos, SoundEvents.PACKED_MUD_HIT, SoundSource.BLOCKS, 0.8f, 0.7f);
            }
        }
    }

    // ---- commands and tests ----

    /** Lays {@code n} storms now on the loaded chunks round a place; how many chunks took them. */
    public static int storms(ServerLevel level, BlockPos at, int radiusChunks, int n) {
        StormShelter.ensure(level, at.getX(), at.getZ());
        StormShelter.flush(level);
        long now = level.getGameTime();
        long gap = settings.thinTicks() * settings.thin();
        List<Storm> storms = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            storms.add(new Storm(commanded++, now - gap * (n - 1 - i)));
        }
        LeeField field = StormShelter.field(level);
        Map<LevelChunk, CremCoat> chunks = new HashMap<>();
        for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz);
                if (chunk != null && surrounded(level, field, chunk, CremCoat.NEVER)) {
                    chunks.put(chunk, chunk.getData(COAT));
                }
            }
        }
        chunks.forEach((chunk, coat) -> {
            coat.thin(coat.lastStorm == CremCoat.NEVER ? 0 : settings.thin() - coat.thinned);
            coat.lastStorm = CremCoat.NEVER;
            banks(level, field, chunk, coat, storms);
            coat.banked = Math.max(coat.banked, now);
        });
        field.process(Integer.MAX_VALUE);
        chunks.forEach((chunk, coat) -> {
            soft(level, field, chunk, coat, storms, now);
            coat.time = Math.max(coat.time, now);
        });
        return chunks.size();
    }

    /** What soft crem takes up over a world's loaded chunks (one line, for {@code /stormlight crem}). */
    public static String stats(ServerLevel level) {
        int chunks = 0;
        int coated = 0;
        long blocks = 0;
        int most = 0;
        for (long key : StormShelter.field(level).keys()) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(LeeField.keyX(key), LeeField.keyZ(key));
            CremCoat coat = chunk == null ? null : coat(chunk);
            if (coat == null || coat.time == CremCoat.NEVER) {
                continue;
            }
            chunks++;
            coated += coat.blocks.isEmpty() ? 0 : 1;
            blocks += coat.blocks.size();
            most = Math.max(most, coat.blocks.size());
        }
        return String.format("%d chunks, %d with crem: %.0f blocks (%.0f bytes) a chunk, most %d (%d bytes)", chunks, coated,
                chunks == 0 ? 0 : (double) blocks / chunks, chunks == 0 ? 0 : 4.0 * blocks / chunks, most, 4 * most);
    }

    /** Takes all soft crem off the loaded chunks round a place. */
    public static void clear(ServerLevel level, BlockPos at, int radiusChunks) {
        for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz);
                CremCoat coat = chunk == null ? null : coat(chunk);
                if (coat != null && !coat.blocks.isEmpty()) {
                    coat.blocks.clear();
                    changed(level, chunk);
                }
            }
        }
    }

    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new com.google.gson.Gson(), "stormlight");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            JsonElement e = files.get(StormlightArchive.id("crem"));
            settings = CremSettings.of(e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject());
        }
    }
}
