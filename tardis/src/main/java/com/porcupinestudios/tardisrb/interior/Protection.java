package com.porcupinestudios.tardisrb.interior;

import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.Tuning;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * The blocks a TARDIS interior was built with can't be broken (Kayla, 2026-12-09: "the Tardis blocks should be
 * unbreakable, to avoid looting"): our own room blocks are unbreakable anyway, and this covers the rest, such as the
 * Create room's Create blocks. A block is protected while it is the block the console room's or an added room's
 * template put there; what players place themselves stays theirs to break. Players in creative mode can still break
 * them (to build and fix rooms). Explosions leave them standing. On while tuning {@code interior.protect_built}.
 */
public final class Protection {
    /** Each template's blocks by local position (air and structure voids left out), read once. */
    private static final Map<ResourceLocation, Map<BlockPos, Block>> TEMPLATES = new HashMap<>();

    private Protection() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Protection::onBreak);
        NeoForge.EVENT_BUS.addListener(Protection::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(Protection::onExplosion);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> TEMPLATES.clear());
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && guarded(event.getPlayer())
                && built(level, event.getPos(), event.getState().getBlock())) {
            event.setCanceled(true);
        }
    }

    private static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Optional<BlockPos> pos = event.getPosition();
        if (pos.isPresent() && event.getEntity().level() instanceof ServerLevel level && guarded(event.getEntity())
                && built(level, pos.get(), event.getState().getBlock())) {
            event.setCanceled(true);
        }
    }

    private static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension().equals(Interiors.DIMENSION)) {
            event.getAffectedBlocks().removeIf(p -> built(level, p, level.getBlockState(p).getBlock()));
        }
    }

    private static boolean guarded(Player player) {
        return player == null || !player.isCreative();
    }

    /** Whether {@code block} at {@code pos} is one a room of the TARDIS there was built with. */
    public static boolean built(ServerLevel level, BlockPos pos, Block block) {
        Tuning.Interior t = TardisContent.tuning().interior();
        if (!t.protectBuilt() || block == Blocks.AIR) {
            return false;
        }
        Optional<TardisRecord> tardis = Interiors.at(level, pos);
        if (tardis.isEmpty() || tardis.get().plot() < 0) {
            return false;
        }
        return built(level, Interiors.origin(tardis.get().plot()), tardis.get(), pos, block);
    }

    /** {@link #built(ServerLevel, BlockPos, Block)} for the interior of {@code tardis} at {@code origin}. */
    public static boolean built(ServerLevel level, BlockPos origin, TardisRecord tardis, BlockPos pos, Block block) {
        Tuning.Interior t = TardisContent.tuning().interior();
        if (block == blocks(level, t.room()).get(pos.subtract(origin.offset(Interiors.roomOffset(level.getServer()))))) {
            return true;
        }
        for (TardisRecord.PlacedRoom placed : tardis.rooms()) {
            Optional<ResourceLocation> id = TardisContent.room(placed.room()).map(r -> r.template());
            if (id.isEmpty()) {
                continue;
            }
            Map<BlockPos, Block> room = blocks(level, id.get());
            int width = level.getServer().getStructureManager().get(id.get()).map(s -> s.getSize().getX()).orElse(0);
            Rooms.Placement at = Rooms.placement(origin, placed.slot(), width);
            BlockPos local = StructureTemplate.transform(pos.subtract(at.corner()), Mirror.NONE,
                    inverse(at.rotation()), BlockPos.ZERO);
            if (block == room.get(local)) {
                return true;
            }
        }
        return false;
    }

    private static Rotation inverse(Rotation r) {
        return switch (r) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> r;
        };
    }

    static Map<BlockPos, Block> blocks(ServerLevel level, ResourceLocation id) {
        return TEMPLATES.computeIfAbsent(id, k -> {
            Map<BlockPos, Block> out = new HashMap<>();
            level.getServer().getStructureManager().get(k).ifPresent(s -> {
                CompoundTag tag = s.save(new CompoundTag());
                ListTag palette = tag.getList("palette", Tag.TAG_COMPOUND);
                Block[] byIndex = new Block[palette.size()];
                for (int i = 0; i < palette.size(); i++) {
                    byIndex[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(i))
                            .getBlock();
                }
                for (Tag b : tag.getList("blocks", Tag.TAG_COMPOUND)) {
                    CompoundTag c = (CompoundTag) b;
                    ListTag p = c.getList("pos", Tag.TAG_INT);
                    Block block = byIndex[c.getInt("state")];
                    if (block != Blocks.AIR && block != Blocks.STRUCTURE_VOID) {
                        out.put(new BlockPos(p.getInt(0), p.getInt(1), p.getInt(2)), block);
                    }
                }
            });
            return out;
        });
    }
}
