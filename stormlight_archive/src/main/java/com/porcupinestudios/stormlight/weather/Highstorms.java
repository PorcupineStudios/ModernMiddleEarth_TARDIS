package com.porcupinestudios.stormlight.weather;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.weather.StormWalls;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.Realms;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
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

    /** The tuning ({@code highstorms.json}). */
    public record Settings(double sphereHoldDays, double chargeIntensity, double push, double wallPush, double leeBlocks,
            float wallDamage, int wallDamageTicks, float stormDamage, int stormDamageTicks, double exposedIntensity) {
        static Settings of(JsonObject o) {
            return new Settings(GsonHelper.getAsDouble(o, "sphere_hold_days", 10),
                    GsonHelper.getAsDouble(o, "charge_intensity", 0.3),
                    GsonHelper.getAsDouble(o, "push", 0.04),
                    GsonHelper.getAsDouble(o, "wall_push", 0.12),
                    GsonHelper.getAsDouble(o, "lee_blocks", 4),
                    GsonHelper.getAsFloat(o, "wall_damage", 2),
                    Math.max(1, GsonHelper.getAsInt(o, "wall_damage_ticks", 30)),
                    GsonHelper.getAsFloat(o, "storm_damage", 1),
                    Math.max(1, GsonHelper.getAsInt(o, "storm_damage_ticks", 80)),
                    GsonHelper.getAsDouble(o, "exposed_intensity", 0.35));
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

    /** A player caught out in the storm is driven west and struck by debris, unless in shelter. */
    private static void playerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        StormWalls.Passage p = at(level, player.getX(), player.getZ());
        Settings s = settings;
        if (p == null || p.intensity() < s.exposedIntensity() || !exposed(level, player)) {
            return;
        }
        var walls = Weathers.settings(level).stormWalls;
        boolean wall = walls != null && p.atWall(walls);
        double k = p.intensity() * (wall ? s.wallPush() : s.push());
        if (player.isShiftKeyDown()) {
            k *= 0.4; // braced against it
        }
        player.push(-k, 0, 0); // the wind blows from the east
        player.hurtMarked = true;
        int every = wall ? s.wallDamageTicks() : s.stormDamageTicks();
        float damage = wall ? s.wallDamage() : s.stormDamage();
        if (damage > 0 && player.tickCount % every == 0) {
            player.hurt(level.damageSources().generic(), (float) (damage * Math.min(1, p.intensity() * 1.2)));
        }
    }

    /**
     * Whether an entity is out in the storm: under the open sky, and no solid block within {@code lee_blocks} east of
     * it at head height (the lee of a wall or a boulder shelters, as the windward side does not).
     */
    public static boolean exposed(Level level, Entity e) {
        BlockPos head = BlockPos.containing(e.getX(), e.getEyeY(), e.getZ());
        if (!openSky(level, head)) {
            return false;
        }
        int lee = (int) Math.round(settings.leeBlocks());
        for (int i = 1; i <= lee; i++) {
            BlockPos east = head.relative(Direction.EAST, i);
            if (level.getBlockState(east).isFaceSturdy(level, east, Direction.WEST)) {
                return false;
            }
        }
        return true;
    }

    /** Whether nothing that stops rain stands over a block (the heightmap: at once, unlike the sky light). */
    public static boolean openSky(Level level, BlockPos pos) {
        return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ())
                <= pos.getY();
    }

    /** The wind's push on a player as a vector (for tests): blocks a tick, westward. */
    public static Vec3 pushOf(StormWalls.Passage p, boolean atWall) {
        Settings s = settings;
        return new Vec3(-p.intensity() * (atWall ? s.wallPush() : s.push()), 0, 0);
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
