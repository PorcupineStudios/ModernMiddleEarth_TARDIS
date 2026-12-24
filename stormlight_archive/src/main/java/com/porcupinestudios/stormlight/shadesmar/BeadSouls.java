package com.porcupinestudios.stormlight.shadesmar;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.Realms;
import com.porcupinestudios.stormlight.world.ShadesmarMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Which object each bead is the soul of. Reaching into the beads with an empty hand feels for one: it is an object that
 * really stands at the matching place on Roshar ({@link ShadesmarMap#toRoshar}), or, where nothing of note stands or
 * that land isn't loaded yet, one from the data's own lists. Stormlight makes the impression sure; without it most slip
 * away. What an object's soul can be shaped into is data: {@code data/<ns>/bead_souls/*.json}.
 */
public final class BeadSouls {
    /**
     * One kind of soul. {@code size} is the shape's width and length in blocks, level with the beads; {@code rise} is
     * how many blocks it stands above them; {@code cost} is in full diamond marks.
     */
    public record Soul(ResourceLocation id, List<String> blocks, List<ResourceLocation> objects, int width, int length,
            int rise, double cost, int weight) {
        static Soul of(ResourceLocation id, JsonObject o) {
            JsonArray size = GsonHelper.getAsJsonArray(o, "size");
            List<String> blocks = new ArrayList<>();
            GsonHelper.getAsJsonArray(o, "blocks").forEach(e -> blocks.add(e.getAsString()));
            List<ResourceLocation> objects = new ArrayList<>();
            GsonHelper.getAsJsonArray(o, "objects", new JsonArray())
                    .forEach(e -> objects.add(ResourceLocation.parse(e.getAsString())));
            return new Soul(id, List.copyOf(blocks), List.copyOf(objects), Math.clamp(size.get(0).getAsInt(), 1, 31),
                    Math.clamp(size.get(1).getAsInt(), 1, 31), Math.clamp(GsonHelper.getAsInt(o, "rise", 0), 0, 16),
                    Math.max(0, GsonHelper.getAsDouble(o, "cost")), Math.max(1, GsonHelper.getAsInt(o, "weight", 1)));
        }
    }

    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("stormlight_beads", Comparator.comparingLong(ChunkPos::toLong), 200);
    /** How far under the surface of Roshar's land objects are looked for, and how far over the ground. */
    private static final int BELOW = 6;

    private static volatile List<Soul> souls = List.of();
    private static volatile Map<Block, Soul> byBlock;

    private BeadSouls() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(
                new SimpleJsonResourceReloadListener(new Gson(), "bead_souls") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
                List<Soul> read = new ArrayList<>();
                new TreeMap<>(files).forEach((id, json) -> {
                    try {
                        read.add(Soul.of(id, json.getAsJsonObject()));
                    } catch (RuntimeException ex) {
                        StormlightArchive.LOG.error("Bead soul {} can't be read: {}", id, ex.getMessage());
                    }
                });
                souls = List.copyOf(read);
                byBlock = null;
            }
        }));
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> byBlock = null);
    }

    public static List<Soul> all() {
        return souls;
    }

    /** The kind of soul a block has, or null if its bead can't be told from the rest. */
    @Nullable
    public static Soul of(Block block) {
        Map<Block, Soul> map = byBlock;
        if (map == null) {
            map = new IdentityHashMap<>();
            for (Soul soul : souls) {
                for (String entry : soul.blocks()) {
                    if (entry.startsWith("#")) {
                        var tag = TagKey.create(Registries.BLOCK, ResourceLocation.parse(entry.substring(1)));
                        for (var holder : BuiltInRegistries.BLOCK.getTagOrEmpty(tag)) {
                            map.putIfAbsent(holder.value(), soul);
                        }
                    } else {
                        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(entry));
                        if (b != Blocks.AIR) {
                            map.putIfAbsent(b, soul);
                        }
                    }
                }
            }
            byBlock = map;
        }
        return map.get(block);
    }

    /** Asks for the land matching a place in Shadesmar to be loaded, without waiting for it. */
    static void warm(ServerLevel shadesmar, Vec3 at) {
        ServerLevel roshar = Realms.roshar(shadesmar.getServer());
        if (roshar == null || !Realms.isShadesmar(shadesmar)) {
            return;
        }
        Vec3 there = ShadesmarMap.get().toRoshar(at.x, at.y, at.z);
        if (there != null) {
            ChunkPos c = new ChunkPos(BlockPos.containing(there));
            roshar.getChunkSource().addRegionTicket(TICKET, c, 0, c);
        }
    }

    /** An object standing on a chunk's land, each kind of block counted once however many there are; null if none. */
    @Nullable
    public static Block standing(LevelChunk chunk, RandomSource random) {
        Map<Block, Soul> found = new IdentityHashMap<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, dx, dz);
                for (int y = Math.max(chunk.getMinBuildHeight(), top - BELOW); y <= top; y++) {
                    p.set(chunk.getPos().getMinBlockX() + dx, y, chunk.getPos().getMinBlockZ() + dz);
                    Block b = chunk.getBlockState(p).getBlock();
                    Soul soul = of(b);
                    if (soul != null) {
                        found.put(b, soul);
                    }
                }
            }
        }
        int total = found.values().stream().mapToInt(Soul::weight).sum();
        int r = total <= 0 ? 0 : random.nextInt(total);
        for (var e : found.entrySet()) {
            r -= e.getValue().weight();
            if (r < 0) {
                return e.getKey();
            }
        }
        return null;
    }

    /** An object from the data's lists, for where nothing nearer answers. */
    @Nullable
    public static Block listed(RandomSource random) {
        List<Soul> some = souls.stream().filter(s -> !s.objects().isEmpty()).toList();
        int total = some.stream().mapToInt(Soul::weight).sum();
        int r = total <= 0 ? 0 : random.nextInt(total);
        for (Soul s : some) {
            r -= s.weight();
            if (r < 0) {
                return BuiltInRegistries.BLOCK.get(s.objects().get(random.nextInt(s.objects().size())));
            }
        }
        return null;
    }

    /** The object a bead picked up at a place in Shadesmar is the soul of. */
    @Nullable
    private static Block sense(ServerLevel level, BlockPos pos) {
        ServerLevel roshar = Realms.roshar(level.getServer());
        if (roshar != null && Realms.isShadesmar(level)) {
            Vec3 there = ShadesmarMap.get().toRoshar(pos.getX(), pos.getY(), pos.getZ());
            if (there != null) {
                ChunkPos c = new ChunkPos(BlockPos.containing(there));
                LevelChunk chunk = roshar.getChunkSource().getChunkNow(c.x, c.z);
                Block b = chunk == null ? null : standing(chunk, level.random);
                if (b != null) {
                    return b;
                }
                warm(level, Vec3.atCenterOf(pos)); // ready for the next reach
            }
        }
        return listed(level.random);
    }

    /** A player reaches into the beads with an empty hand. */
    public static void grab(ServerLevel level, Player player, BlockPos pos) {
        BeadSettings s = BeadSettings.get();
        var item = ShadesmarBeads.SOUL_BEAD.get();
        if (player.getCooldowns().isOnCooldown(item)) {
            return;
        }
        player.getCooldowns().addCooldown(item, s.grabCooldown());
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7f,
                0.8f + level.random.nextFloat() * 0.4f);
        Block object = StormlightSupply.has(player) || level.random.nextDouble() < s.grabChanceDun()
                ? sense(level, pos) : null;
        if (object == null) {
            player.displayClientMessage(Component.translatable("message.stormlight_archive.bead_slips"), true);
            return;
        }
        ItemStack bead = SoulBeadItem.of(object);
        player.displayClientMessage(Component.translatable("message.stormlight_archive.bead_found", object.getName()), true);
        if (!player.getInventory().add(bead)) {
            player.drop(bead, false);
        }
    }
}
