package com.porcupinestudios.lotrport.halflife;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * The ore finder (docs/plans/half-life-ores.md, the first thing Moonlight pays for): used in the air, it spends a
 * little energy from a charge cell in the holder's inventory and names the nearest half-life ore of each tier within
 * its reach, with the way to it and what a block is worth at the holder's moment. In a past it finds the past's ore at
 * the past's worth, so it shows a traveller what going back is for. Reach, cost and cooldown are data
 * ({@code data/<ns>/half_life_finder/settings.json}, {@link Settings}).
 */
public final class OreFinder extends Item {
    /**
     * The finder's numbers.
     *
     * @param radius blocks searched each way (a cube; sections without any ore are skipped whole)
     * @param energyTier the tier of energy it spends (1 = Moonlight); a cell of a higher tier pays too
     * @param cost energy per use (nothing in creative)
     * @param cooldown ticks before it can be used again
     */
    public record Settings(int radius, int energyTier, long cost, int cooldown) {
        public static final Settings DEFAULT = new Settings(24, 1, 200, 40);
        public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 128).optionalFieldOf("radius", DEFAULT.radius()).forGetter(Settings::radius),
                Codec.intRange(1, 64).optionalFieldOf("energy_tier", DEFAULT.energyTier())
                        .forGetter(Settings::energyTier),
                Codec.LONG.optionalFieldOf("cost", DEFAULT.cost()).forGetter(Settings::cost),
                Codec.intRange(0, 72_000).optionalFieldOf("cooldown", DEFAULT.cooldown()).forGetter(Settings::cooldown))
                .apply(i, Settings::new));
    }

    /** An ore it found: its tier, where it is and the square of its distance. */
    public record Found(HalfLifeTier tier, BlockPos pos, double distanceSqr) {}

    public OreFinder(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel server && player instanceof ServerPlayer sp) {
            Settings s = HalfLife.finder();
            Optional<Component> result = use(sp, server, s);
            if (result.isEmpty()) {
                return InteractionResultHolder.fail(stack);
            }
            result.ifPresent(m -> sp.sendSystemMessage(m));
            player.getCooldowns().addCooldown(this, s.cooldown());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Pays for one search and returns what to tell the holder; empty when they couldn't pay (they are told why). */
    public static Optional<Component> use(ServerPlayer player, ServerLevel level, Settings s) {
        if (!player.getAbilities().instabuild && !pay(player, s)) {
            player.displayClientMessage(Component.translatableWithFallback("lotr_port.ore_finder.no_energy",
                    "The finder needs %s energy from a charge cell", s.cost()).withStyle(ChatFormatting.GRAY), true);
            return Optional.empty();
        }
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8F,
                1.4F);
        return Optional.of(describe(level, player, nearestOfEachTier(level, player.blockPosition(), s.radius())));
    }

    /** Spends {@code cost} of the finder's energy tier, or of the lowest higher tier the holder carries. */
    private static boolean pay(ServerPlayer player, Settings s) {
        if (s.cost() <= 0) {
            return true;
        }
        for (HalfLifeTier t : HalfLife.tiers().stream().sorted(Comparator.comparingInt(HalfLifeTier::tier)).toList()) {
            if (t.tier() >= s.energyTier() && TimeCharge.take(player.getInventory(), t.tier(), s.cost())) {
                return true;
            }
        }
        return false;
    }

    /** The nearest ore of each tier within {@code radius} of {@code center} (tier number order). */
    public static List<Found> nearestOfEachTier(ServerLevel level, BlockPos center, int radius) {
        Map<Integer, Found> best = new TreeMap<>();
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - radius);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + radius);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int cx = SectionPos.blockToSectionCoord(center.getX() - radius);
                cx <= SectionPos.blockToSectionCoord(center.getX() + radius); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(center.getZ() - radius);
                    cz <= SectionPos.blockToSectionCoord(center.getZ() + radius); cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                for (int sy = SectionPos.blockToSectionCoord(minY); sy <= SectionPos.blockToSectionCoord(maxY); sy++) {
                    LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sy));
                    if (section.hasOnlyAir() || !section.maybeHas(st -> HalfLife.tierOf(st).isPresent())) {
                        continue;
                    }
                    for (int i = 0; i < 4096; i++) {
                        int x = (cx << 4) + (i & 15);
                        int y = (sy << 4) + (i >> 8);
                        int z = (cz << 4) + ((i >> 4) & 15);
                        if (Math.abs(x - center.getX()) > radius || y < minY || y > maxY
                                || Math.abs(z - center.getZ()) > radius) {
                            continue;
                        }
                        BlockState state = section.getBlockState(i & 15, i >> 8, (i >> 4) & 15);
                        Optional<HalfLifeTier> tier = HalfLife.tierOf(state);
                        if (tier.isEmpty()) {
                            continue;
                        }
                        pos.set(x, y, z);
                        double d = pos.distSqr(center);
                        Found have = best.get(tier.get().tier());
                        if (have == null || d < have.distanceSqr()) {
                            best.put(tier.get().tier(), new Found(tier.get(), pos.immutable(), d));
                        }
                    }
                }
            }
        }
        return new ArrayList<>(best.values());
    }

    private static Component describe(ServerLevel level, ServerPlayer player, List<Found> found) {
        if (found.isEmpty()) {
            return Component.translatableWithFallback("lotr_port.ore_finder.none",
                    "The finder is quiet: no old ore within reach").withStyle(ChatFormatting.GRAY);
        }
        MutableComponent out = Component.translatableWithFallback("lotr_port.ore_finder.heard",
                "The finder hums:").withStyle(ChatFormatting.AQUA);
        long moment = HalfLife.momentOf(player);
        for (Found f : found) {
            BlockPos d = f.pos().subtract(player.blockPosition());
            Component block = level.getBlockState(f.pos()).getBlock().getName();
            out.append("\n").append(Component.translatableWithFallback("lotr_port.ore_finder.line",
                    "  %s: %s blocks %s, %s (worth %s %s here and now)", block,
                    (int) Math.round(Math.sqrt(f.distanceSqr())), way(d), height(d.getY()),
                    HalfLife.worth(level.getServer(), f.tier(), moment), HalfLife.energyName(f.tier().energy()))
                    .withStyle(ChatFormatting.GRAY));
        }
        return out;
    }

    private static Component way(BlockPos d) {
        if (d.getX() == 0 && d.getZ() == 0) {
            return Component.translatableWithFallback("lotr_port.ore_finder.way.here", "straight");
        }
        String[] ways = {"south", "south_west", "west", "north_west", "north", "north_east", "east", "south_east"};
        String[] names = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};
        double angle = Math.toDegrees(Math.atan2(-d.getX(), d.getZ())); // 0 = south, as the game's yaw
        int i = Math.floorMod((int) Math.round(angle / 45.0), 8);
        return Component.translatableWithFallback("lotr_port.ore_finder.way." + ways[i], names[i]);
    }

    private static Component height(int dy) {
        if (dy < -1) {
            return Component.translatableWithFallback("lotr_port.ore_finder.below", "%s below", -dy);
        }
        if (dy > 1) {
            return Component.translatableWithFallback("lotr_port.ore_finder.above", "%s above", dy);
        }
        return Component.translatableWithFallback("lotr_port.ore_finder.level", "level with you");
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatableWithFallback(getDescriptionId(), "Ore Finder");
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatableWithFallback("item.lotr_port.ore_finder.hint",
                "Use to find old ore nearby; spends energy from a charge cell").withStyle(ChatFormatting.GRAY));
    }
}
