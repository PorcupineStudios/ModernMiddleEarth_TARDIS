package com.porcupinestudios.stormlight.surge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Transformation: a block, or an item lying about, persuaded to be one of the ten Essences. What it costs goes by how
 * far up in value it climbs, exponentially; whether it agrees goes by the caster's persuasion (their Ideal, and how
 * often they have made that material) against its will. Short of its will, or below the Ideal that skips it, the caster
 * plays a rhythm to win it over. Living things refuse. Data: {@code surge/transformation.json},
 * {@code surge/soulcasting/}.
 */
public final class Soulcasting {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, StormlightArchive.MOD_ID);

    /** How often a player has made each material. */
    public record Familiarity(int dataVersion, Map<String, Integer> made) {
        static final int VERSION = 1;
        static final Codec<Familiarity> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("dataVersion", VERSION).forGetter(Familiarity::dataVersion),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("made", Map.of()).forGetter(Familiarity::made))
                .apply(i, Familiarity::new));

        Familiarity plus(String material) {
            Map<String, Integer> m = new HashMap<>(made);
            m.merge(material, 1, Integer::sum);
            return new Familiarity(VERSION, Map.copyOf(m));
        }
    }

    public static final Supplier<AttachmentType<Familiarity>> FAMILIARITY = ATTACHMENTS.register("soulcasting_familiarity",
            () -> AttachmentType.builder(() -> new Familiarity(Familiarity.VERSION, Map.of()))
                    .serialize(Familiarity.CODEC).copyOnDeath().build());

    /** What is to be changed: a block as it stands, or an item lying in the world. */
    record Target(@Nullable BlockPos pos, @Nullable BlockState state, @Nullable ItemEntity item) {
        Vec3 at() {
            return item != null ? item.position() : Vec3.atCenterOf(pos);
        }

        boolean still(ServerPlayer p, double range) {
            return at().distanceTo(p.getEyePosition()) <= range + 2
                    && (item != null ? item.isAlive() : p.level().getBlockState(pos) == state);
        }
    }

    /** A cast waiting on its rhythm. */
    record Session(int id, Target target, String essence, double cost, double gap, List<Integer> beats, float window,
            long ends) {}

    private static int nextSession;

    private Soulcasting() {}

    static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    static JsonObject essence(String name) {
        return SurgeData.object(SurgeData.file("soulcasting/essences"), name);
    }

    static boolean begin(ServerPlayer player, SurgeState s, SurgeTier t, String essence, int slot) {
        if (s.casting != null) {
            return false; // the key is playing its rhythm
        }
        Target target = target(player, t);
        if (target == null) {
            return false;
        }
        if (target.item() == null && (target.state().is(Surges.IMMUNE) || target.state().hasBlockEntity())) {
            Surges.say(player, "soulcast_refused");
            return false;
        }
        String made = result(essence, target);
        if (made == null) {
            Surges.say(player, "soulcast_nothing");
            return false;
        }
        double cost = cost(target, made, t);
        if (cost > SurgeUser.held(player)) {
            Surges.say(player, "soulcast_too_costly", (int) Math.ceil(cost));
            return false;
        }
        double gap = will(target) - persuasion(player, made, t);
        if (gap <= 0 && ideal(player) >= t.count("instant_ideal", 3)) {
            return Surges.pay(player, cost) && change(player, target, essence, made);
        }
        double tens = Math.max(0, gap) / 10;
        int beats = (int) Math.min(t.num("max_beats", 14), t.num("beats", 4) + tens * t.num("beats_per_ten", 1));
        int apart = (int) Math.max(t.num("min_beat_ticks", 7), t.num("beat_ticks", 14) - tens);
        float window = (float) Math.max(t.num("min_window_ticks", 1.2),
                t.num("window_ticks", 4) - tens * t.num("window_shrink_per_ten", 0.4));
        List<Integer> when = new ArrayList<>();
        int at = 20;
        for (int i = 0; i < beats; i++) {
            when.add(at);
            // now and then a long beat, so it is a rhythm and not a clock
            at += player.getRandom().nextInt(4) == 0 ? apart * 3 / 2 : apart;
        }
        s.casting = new Session(nextSession++, target, essence, cost, gap, List.copyOf(when), window,
                player.level().getGameTime() + at + 60);
        SurgeNet.send(player, new SurgeNet.Rhythm(s.casting.id(), slot, when, window));
        return true;
    }

    private static int ideal(ServerPlayer player) {
        return SurgeUser.access(player, Surge.TRANSFORMATION).map(SurgeUser.Access::ideal).orElse(0);
    }

    /** The rhythm was played: near enough, and the target agrees. */
    static void played(ServerPlayer player, SurgeState s, int id, List<Integer> taps) {
        Session c = s.casting;
        SurgeTier t = s.tier(Surge.TRANSFORMATION);
        if (c == null || t == null || c.id() != id) {
            return;
        }
        s.casting = null;
        if (!c.target().still(player, t.num("range", 6))) {
            Surges.say(player, "soulcast_lost");
            return;
        }
        if (score(c.beats(), taps, c.window()) >= t.num("hits_needed", 0.75)) {
            String made = result(c.essence(), c.target());
            if (made != null && Surges.pay(player, c.cost())) {
                change(player, c.target(), c.essence(), made);
            }
            return;
        }
        fail(player, c, t);
    }

    /** The share of beats tapped in time, less one for each stray tap. Taps are in tenths of a tick. */
    static double score(List<Integer> beats, List<Integer> taps, float window) {
        List<Integer> left = new ArrayList<>(taps);
        int hits = 0;
        for (int beat : beats) {
            Integer near = left.stream().min(Comparator.comparingInt(x -> Math.abs(x - beat * 10))).orElse(null);
            if (near != null && Math.abs(near - beat * 10) <= window * 10) {
                hits++;
                left.remove(near);
            }
        }
        return (hits - left.size()) / (double) beats.size();
    }

    static void tick(ServerPlayer player, SurgeState s) {
        SurgeTier t = s.tier(Surge.TRANSFORMATION);
        if (s.casting != null && (t == null || player.level().getGameTime() > s.casting.ends())) {
            s.casting = null;
        }
    }

    private static void fail(ServerPlayer player, Session c, SurgeTier t) {
        SurgeUser.spend(player, Math.min(SurgeUser.held(player), c.cost() * t.num("fail_cost_share", 0.5)));
        ServerLevel level = player.serverLevel();
        double chance = t.num("backfire_chance", 0.15) + Math.max(0, c.gap()) / 10 * t.num("backfire_per_ten", 0.08);
        if (level.random.nextDouble() < chance) {
            player.hurt(Surges.damage(level, "soulcast_backfire", null), (float) t.num("backfire_damage", 4));
            player.knockback(0.8, c.target().at().x - player.getX(), c.target().at().z - player.getZ());
            player.hurtMarked = true;
            level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY(1), player.getZ(), 20, 0.3, 0.3, 0.3, 0.05);
            Surges.say(player, "soulcast_backfire");
        } else {
            Surges.say(player, "soulcast_failed");
        }
        level.playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.8f, 0.6f);
    }

    /** What the player looks at: an item lying there before the block behind it; living things refuse. */
    @Nullable
    private static Target target(ServerPlayer player, SurgeTier t) {
        double range = t.num("range", 6);
        HitResult hit = Surges.aim(player, range, Surges.CREATURES);
        if (hit instanceof EntityHitResult) {
            Surges.say(player, "soulcast_living");
            return null;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 end = hit.getType() == HitResult.Type.MISS ? eye.add(player.getLookAngle().scale(range))
                : hit.getLocation().add(player.getLookAngle().scale(0.2));
        ItemEntity item = player.level().getEntitiesOfClass(ItemEntity.class, new AABB(eye, end).inflate(0.5),
                e -> e.isAlive() && e.getBoundingBox().inflate(0.2).clip(eye, end).isPresent()).stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(eye))).orElse(null);
        if (item != null) {
            return new Target(null, null, item);
        }
        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = ((BlockHitResult) hit).getBlockPos();
            return new Target(pos, player.level().getBlockState(pos), null);
        }
        return null;
    }

    /** The id of what this Essence makes of a target, or null if it makes nothing of it (or it is that already). */
    @Nullable
    static String result(String essence, Target target) {
        JsonObject e = essence(essence);
        String to = target.item() == null && e.has("block") ? GsonHelper.getAsString(e, "block")
                : GsonHelper.getAsString(e, "item", null);
        if (to == null) {
            return null;
        }
        ResourceLocation from = target.item() != null ? BuiltInRegistries.ITEM.getKey(target.item().getItem().getItem())
                : BuiltInRegistries.BLOCK.getKey(target.state().getBlock());
        return from.equals(ResourceLocation.parse(to)) ? null : to;
    }

    static double persuasion(ServerPlayer player, String made, SurgeTier t) {
        int n = player.getData(FAMILIARITY.get()).made().getOrDefault(made, 0);
        // quick at first, then ever slower toward its most
        return t.num("persuasion", 10) + t.num("familiarity_max", 40) * (1 - Math.exp(-n / t.num("familiarity_casts", 60)));
    }

    static double will(Target target) {
        return look("soulcasting/wills", "wills", block(target), item(target), 15);
    }

    private static double value(@Nullable Block block, @Nullable Item item) {
        return look("soulcasting/values", "values", block, item, 1);
    }

    /** Stormlight for a cast: the same for anything worth no more than it was, {@code growth} times more per step up. */
    static double cost(Target target, String made, SurgeTier t) {
        ResourceLocation id = ResourceLocation.parse(made);
        Block block = target.item() == null ? BuiltInRegistries.BLOCK.getOptional(id).orElse(null) : null;
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        double up = Math.max(0, value(block, item) - value(block(target), item(target)));
        double each = t.num("cost", 4) * Math.pow(t.num("growth", 3), up);
        return target.item() == null ? each
                : each * t.num("item_share", 0.25) * Math.min(t.count("max_items", 16), target.item().getItem().getCount());
    }

    @Nullable
    private static Block block(Target target) {
        return target.item() == null ? target.state().getBlock()
                : target.item().getItem().getItem() instanceof BlockItem b ? b.getBlock() : null;
    }

    private static Item item(Target target) {
        return target.item() == null ? target.state().getBlock().asItem() : target.item().getItem().getItem();
    }

    private static double look(String file, String table, @Nullable Block block, @Nullable Item item, double fallback) {
        JsonObject o = SurgeData.file(file);
        JsonElement e = SurgeData.match(SurgeData.object(o, table),
                id -> block != null && BuiltInRegistries.BLOCK.getKey(block).equals(id)
                        || item != null && BuiltInRegistries.ITEM.getKey(item).equals(id),
                tag -> block != null && block.defaultBlockState().is(TagKey.create(Registries.BLOCK, tag))
                        || item != null && new ItemStack(item).is(TagKey.create(Registries.ITEM, tag)));
        return e != null ? e.getAsDouble() : GsonHelper.getAsDouble(o, "default", fallback);
    }

    /** The change itself, paid for and agreed to. */
    private static boolean change(ServerPlayer player, Target target, String essence, String made) {
        ServerLevel level = player.serverLevel();
        JsonObject e = essence(essence);
        ResourceLocation id = ResourceLocation.parse(made);
        Vec3 at = target.at();
        if (target.item() != null) {
            ItemStack from = target.item().getItem();
            SurgeTier t = SurgeUser.access(player, Surge.TRANSFORMATION).map(a -> SurgeData.tier(Surge.TRANSFORMATION, a))
                    .orElse(SurgeTier.EMPTY);
            int n = Math.min(t.count("max_items", 16), from.getCount());
            ItemStack left = from.copyWithCount(from.getCount() - n);
            target.item().setItem(new ItemStack(BuiltInRegistries.ITEM.get(id), n));
            if (!left.isEmpty()) {
                level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, left));
            }
        } else {
            if (!Surges.mayChange(player, target.pos(), target.state())) {
                return false;
            }
            if (e.has("block")) {
                level.setBlockAndUpdate(target.pos(), BuiltInRegistries.BLOCK.get(id).defaultBlockState());
            } else {
                level.setBlockAndUpdate(target.pos(), Blocks.AIR.defaultBlockState());
                Block.popResource(level, target.pos(), new ItemStack(BuiltInRegistries.ITEM.get(id)));
            }
        }
        if (GsonHelper.getAsBoolean(e, "smoke", false)) {
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y, at.z, 40, 0.6, 0.6, 0.6, 0.01);
        }
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 16, 0.35, 0.35, 0.35, 0.03);
        level.playSound(null, BlockPos.containing(at), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1, 0.8f);
        player.setData(FAMILIARITY.get(), player.getData(FAMILIARITY.get()).plus(made));
        return true;
    }
}
