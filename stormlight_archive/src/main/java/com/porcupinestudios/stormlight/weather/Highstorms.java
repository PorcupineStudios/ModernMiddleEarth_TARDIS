package com.porcupinestudios.stormlight.weather;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.weather.StormWalls;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.Realms;
import com.porcupinestudios.stormlight.entity.SAEntities;
import com.porcupinestudios.stormlight.entity.StormDebris;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * What a highstorm does on Roshar (docs/plans/stormlight-archive.md, phase 3), on the shared model's storm walls
 * (ringbearer_api {@code weather/StormWalls}, set in {@code data/stormlight_archive/weather/roshar.json}):
 * <ul>
 * <li><b>Spheres charge.</b> A sphere left out under the open sky while the storm is on (dropped on the ground) is
 * infused with Stormlight; it glows until {@code sphere_hold_days} later, then is dun again. The charge is the game
 * tick it runs out at ({@link #STORMLIGHT}), so nothing ticks in inventories.</li>
 * <li><b>Shelter.</b> A player out in it (open sky, and no solid block within {@code lee_blocks} to the east at head
 * height: the lee of a wall shelters) is driven west by the wind ({@code push}) and struck by debris
 * ({@code wall_damage} every {@code wall_damage_ticks} at the wall, {@code storm_damage} every
 * {@code storm_damage_ticks} behind it). Creative and spectator players are left alone.</li>
 * </ul>
 * Numbers: {@code data/stormlight_archive/stormlight/highstorms.json} (a reload listener).
 */
public final class Highstorms {
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, StormlightArchive.MOD_ID);

    /** The game tick a sphere's Stormlight runs out at (absent or past: dun). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> STORMLIGHT =
            COMPONENTS.register("stormlight", () -> DataComponentType.<Long>builder().persistent(Codec.LONG)
                    .networkSynchronized(ByteBufCodecs.VAR_LONG).build());

    /** A diamond mark: the common sphere, a gem set in glass that holds Stormlight after a highstorm. */
    public static final DeferredItem<Item> SPHERE = com.porcupinestudios.stormlight.SAContent.ITEMS.register(
            "diamond_mark", () -> new Item(new Item.Properties()));

    /** One kind of debris on the wind: the item it is drawn as, its damage, how often it comes. */
    public record Debris(ResourceLocation item, float damage, int weight) {}

    /** The tuning ({@code highstorms.json}). */
    public record Settings(double sphereHoldDays, double chargeIntensity, double push, double wallPush, double leeBlocks,
            float wallDamage, int wallDamageTicks, float stormDamage, int stormDamageTicks, double exposedIntensity,
            double shelteredBelow, double hitPush, double hitLift, double gustMin, double gustMax, double gustSeconds,
            double debrisWall, double debrisStorm, double debrisSheltered, double debrisDistance, double debrisSpeed,
            double debrisSpread, double foldLeadTicks, double foldIntensity, double hingeRiseChance, List<Debris> debris) {
        static Settings of(JsonObject o) {
            List<Debris> debris = new ArrayList<>();
            for (JsonElement e : GsonHelper.getAsJsonArray(o, "debris", new com.google.gson.JsonArray())) {
                JsonObject d = e.getAsJsonObject();
                debris.add(new Debris(ResourceLocation.parse(GsonHelper.getAsString(d, "item")),
                        GsonHelper.getAsFloat(d, "damage", 1), Math.max(1, GsonHelper.getAsInt(d, "weight", 1))));
            }
            if (debris.isEmpty()) {
                debris.add(new Debris(ResourceLocation.withDefaultNamespace("stick"), 1, 1));
            }
            return new Settings(GsonHelper.getAsDouble(o, "sphere_hold_days", 10),
                    GsonHelper.getAsDouble(o, "charge_intensity", 0.3),
                    GsonHelper.getAsDouble(o, "push", 0.04),
                    GsonHelper.getAsDouble(o, "wall_push", 0.12),
                    GsonHelper.getAsDouble(o, "lee_blocks", 4),
                    GsonHelper.getAsFloat(o, "wall_damage", 1),
                    Math.max(1, GsonHelper.getAsInt(o, "wall_damage_ticks", 44)),
                    GsonHelper.getAsFloat(o, "storm_damage", 1),
                    Math.max(1, GsonHelper.getAsInt(o, "storm_damage_ticks", 120)),
                    GsonHelper.getAsDouble(o, "exposed_intensity", 0.35),
                    GsonHelper.getAsDouble(o, "sheltered_below", 0.2),
                    GsonHelper.getAsDouble(o, "hit_push", 1.1),
                    GsonHelper.getAsDouble(o, "hit_lift", 0.45),
                    GsonHelper.getAsDouble(o, "gust_min", 0.5),
                    GsonHelper.getAsDouble(o, "gust_max", 1.6),
                    Math.max(0.5, GsonHelper.getAsDouble(o, "gust_seconds", 3)),
                    GsonHelper.getAsDouble(o, "debris_per_second_wall", 0.9),
                    GsonHelper.getAsDouble(o, "debris_per_second_storm", 0.2),
                    GsonHelper.getAsDouble(o, "debris_sheltered_share", 0.35),
                    GsonHelper.getAsDouble(o, "debris_distance", 22),
                    GsonHelper.getAsDouble(o, "debris_speed", 1.4),
                    GsonHelper.getAsDouble(o, "debris_spread", 1.6),
                    GsonHelper.getAsDouble(o, "fold_lead_ticks", 3600),
                    GsonHelper.getAsDouble(o, "fold_intensity", 0.05),
                    GsonHelper.getAsDouble(o, "hinge_rise_chance", 0.25), List.copyOf(debris));
        }
    }

    private static volatile Settings settings = Settings.of(new JsonObject());

    public static Settings settings() {
        return settings;
    }

    private Highstorms() {}

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new Loader()));
        NeoForge.EVENT_BUS.addListener(Highstorms::itemTick);
        NeoForge.EVENT_BUS.addListener(Highstorms::playerTick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) ->
                STRUCK.remove(e.getEntity().getUUID()));
    }

    /** Whether a sphere holds Stormlight at game tick {@code now}. */
    public static boolean infused(ItemStack stack, long now) {
        Long until = stack.get(STORMLIGHT.get());
        return until != null && until > now;
    }

    /** How much Stormlight a sphere has left at {@code now} (0-1 of a full charge). */
    public static float charge(ItemStack stack, long now) {
        Long until = stack.get(STORMLIGHT.get());
        if (until == null || until <= now) {
            return 0;
        }
        return (float) Math.min(1, (until - now) / (settings.sphereHoldDays() * 24000));
    }

    /** Fills a sphere with Stormlight from game tick {@code now}. */
    public static void infuse(ItemStack stack, long now) {
        stack.set(STORMLIGHT.get(), now + Math.round(settings.sphereHoldDays() * 24000));
    }

    /** The highstorm over a place in Roshar now (with the land's shelter), or null. */
    public static StormWalls.Passage at(Level level, double x, double z) {
        if (!(level instanceof ServerLevel) || !Realms.isRoshar(level)) {
            return null;
        }
        StormWalls.Passage p = Weathers.stormWall(level, x, z);
        return p == null || p.intensity() <= 0 ? null : p;
    }

    /** Spheres left out under the open sky while the storm is on are infused (checked once a second). */
    private static void itemTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity item) || item.tickCount % 20 != 0
                || !(item.level() instanceof ServerLevel level) || !item.getItem().is(SPHERE.get())) {
            return;
        }
        charge(level, item);
    }

    /** Infuses a sphere lying here if the storm is on over it and it lies under the open sky; whether it did. */
    public static boolean charge(ServerLevel level, ItemEntity item) {
        return charge(level, item, at(level, item.getX(), item.getZ()));
    }

    /** {@link #charge(ServerLevel, ItemEntity)} with the storm over it given (tests). */
    public static boolean charge(ServerLevel level, ItemEntity item, StormWalls.Passage p) {
        if (p == null || p.intensity() < settings.chargeIntensity() || !openSky(level, item.blockPosition())) {
            return false;
        }
        ItemStack stack = item.getItem().copy();
        infuse(stack, level.getGameTime());
        item.setItem(stack);
        return true;
    }

    /** The last wall that struck each player (its passage index), so the wall's hit comes once a storm. */
    private static final Map<java.util.UUID, Long> STRUCK = new java.util.HashMap<>();

    /**
     * A player caught out in the storm (docs/plans/highstorm-gameplay.md) is struck once by the wall, then driven west
     * in gusts and battered, as much as they are exposed ({@link #exposure}); crouching braces. Elytra can't fly in it.
     * Debris flies in from the east all the while, aimed at the exposed and past the sheltered.
     */
    private static void playerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        StormWalls.Passage p = at(level, player.getX(), player.getZ());
        Settings s = settings;
        if (p == null || p.intensity() < s.exposedIntensity()) {
            return;
        }
        var walls = Weathers.settings(level).stormWalls;
        boolean wall = walls != null && p.atWall(walls);
        double exposure = exposure(level, player);
        debris(level, player, p, wall, exposure);
        if (player.isCreative() || exposure < s.shelteredBelow()) {
            return;
        }
        double k = p.intensity() * exposure;
        if (wall && STRUCK.getOrDefault(player.getUUID(), Long.MIN_VALUE) != p.index() && exposure > 0.3) {
            STRUCK.put(player.getUUID(), p.index()); // the wall's hit: thrown west, off your feet
            player.push(-s.hitPush() * k, s.hitLift() * k, 0);
        }
        if (player.isFallFlying()) {
            player.stopFallFlying(); // the wind tears the glide apart
        }
        double push = k * (wall ? s.wallPush() : s.push()) * gust(level.getGameTime(), player.getX(), player.getZ());
        if (player.isShiftKeyDown()) {
            push *= 0.4; // braced against it
        }
        player.push(-push, 0, 0); // the wind blows from the east
        player.hurtMarked = true;
        int every = wall ? s.wallDamageTicks() : s.stormDamageTicks();
        float damage = wall ? s.wallDamage() : s.stormDamage();
        if (damage > 0 && player.tickCount % every == 0) {
            player.hurt(new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(BATTERED)), (float) (damage * Math.min(1, p.intensity() * 1.2) * exposure));
        }
    }

    public static final ResourceKey<DamageType> BATTERED =
            ResourceKey.create(Registries.DAMAGE_TYPE, StormlightArchive.id("highstorm"));

    /** The wind's strength now at a place, {@code gust_min} to {@code gust_max}: it comes in gusts, not a flat drift. */
    public static double gust(long t, double x, double z) {
        Settings s = settings;
        double w = 2 * Math.PI / (s.gustSeconds() * 20);
        double a = Math.sin(t * w + x * 0.013 + z * 0.021);
        double b = Math.sin(t * w * 0.37 + z * 0.017 + 1.3);
        double share = Math.clamp(0.5 + 0.35 * a + 0.25 * b, 0, 1);
        return s.gustMin() + (s.gustMax() - s.gustMin()) * share;
    }

    /** Debris on the wind round a player: aimed at them when exposed, flying past overhead when sheltered. */
    private static void debris(ServerLevel level, ServerPlayer player, StormWalls.Passage p, boolean wall,
            double exposure) {
        Settings s = settings;
        double rate = (wall ? s.debrisWall() : s.debrisStorm()) * p.intensity();
        boolean exposed = exposure >= s.shelteredBelow() && !player.isCreative();
        if (!exposed) {
            rate *= s.debrisSheltered();
        }
        var rnd = level.random;
        if (rate <= 0 || rnd.nextDouble() > rate / 20) {
            return;
        }
        double d = s.debrisDistance();
        Vec3 target = exposed ? player.position().add(0, 0.4 + rnd.nextDouble() * 1.2, 0)
                : player.position().add(rnd.nextGaussian() * 3, 4 + rnd.nextDouble() * 4, rnd.nextGaussian() * 3);
        target = target.add(0, rnd.nextGaussian() * s.debrisSpread() * 0.5, rnd.nextGaussian() * s.debrisSpread());
        Vec3 from = target.add(d, rnd.nextGaussian() * 1.5 + 1, rnd.nextGaussian() * 2);
        if (!level.getBlockState(BlockPos.containing(from)).getCollisionShape(level, BlockPos.containing(from)).isEmpty()) {
            return; // born in rock: the wind brings nothing from there
        }
        Debris kind = pick(s.debris(), rnd);
        StormDebris debris = SAEntities.STORM_DEBRIS.get().create(level);
        if (debris == null) {
            return;
        }
        debris.setItem(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(kind.item())));
        debris.setDamage(kind.damage());
        debris.moveTo(from.x, from.y, from.z, rnd.nextFloat() * 360, 0);
        Vec3 v = target.subtract(from).normalize().scale(s.debrisSpeed() * (0.8 + 0.4 * rnd.nextDouble())
                * (wall ? 1 : 0.7));
        debris.setDeltaMovement(v);
        level.addFreshEntity(debris);
    }

    private static Debris pick(List<Debris> all, net.minecraft.util.RandomSource rnd) {
        int total = 0;
        for (Debris d : all) {
            total += d.weight();
        }
        int r = rnd.nextInt(total);
        for (Debris d : all) {
            r -= d.weight();
            if (r < 0) {
                return d;
            }
        }
        return all.get(0);
    }

    /** Whether an entity is out in the storm enough to feel it ({@link #exposure} at least {@code sheltered_below}). */
    public static boolean exposed(Level level, Entity e) {
        return exposure(level, e) >= settings.shelteredBelow();
    }

    /**
     * How much of the storm reaches an entity, 0 (in full lee) to 1 (open ground): short rays east at its feet, body
     * and head ({@code lee_blocks} long) and one slanting up east (the rain comes in at an angle, so a roof with an
     * open east side shelters little). The wind needs the open sky within reach east: deep under rock nothing comes.
     */
    public static double exposure(Level level, Entity e) {
        return exposureAt(level, e.getX(), e.getY(), e.getZ(), e.getBbHeight(), e.getEyeY() - e.getY());
    }

    /**
     * {@link #exposure} for a body standing at a place without being there ({@code height} tall, eyes {@code eye}
     * up): how a creature picks its shelter before a storm.
     */
    public static double exposureAt(Level level, double x, double y, double z, double height, double eye) {
        int lee = (int) Math.round(settings.leeBlocks());
        double eyeY = y + eye;
        BlockPos head = BlockPos.containing(x, eyeY, z);
        boolean sky = openSky(level, head);
        for (int i = 1; i <= lee && !sky; i++) {
            sky = openSky(level, head.relative(Direction.EAST, i)) || openSky(level, head.relative(Direction.EAST, i).above(i));
        }
        if (!sky) {
            return 0;
        }
        double feet = y + 0.2;
        double body = y + height * 0.55;
        double exposure = 0;
        exposure += 0.25 * ray(level, x, feet, z, lee, 0);
        exposure += 0.3 * ray(level, x, body, z, lee, 0);
        exposure += 0.3 * ray(level, x, eyeY, z, lee, 0);
        exposure += 0.15 * ray(level, x, eyeY, z, lee + 2, 0.6);
        return exposure;
    }

    /** 1 if nothing solid stands on the line east (rising {@code rise} a block), else 0. */
    private static int ray(Level level, double x, double y, double z, int blocks, double rise) {
        for (int i = 1; i <= blocks; i++) {
            BlockPos pos = BlockPos.containing(x + i, y + rise * i, z);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                return 0;
            }
        }
        return 1;
    }

    /** Whether nothing that stops rain stands over a block (the heightmap: at once, unlike the sky light). */
    public static boolean openSky(Level level, BlockPos pos) {
        return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ())
                <= pos.getY();
    }

    /** The wind's push on a player as a vector (for tests): blocks a tick, westward. */
    public static Vec3 pushOf(StormWalls.Passage p, boolean atWall) {
        Settings s = settings;
        return new Vec3(-p.intensity() * (atWall ? s.wallPush() : s.push()), 0, 0); // before gusts and exposure
    }

    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new com.google.gson.Gson(), "stormlight");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            JsonElement e = files.get(StormlightArchive.id("highstorms"));
            settings = Settings.of(e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject());
        }
    }
}
