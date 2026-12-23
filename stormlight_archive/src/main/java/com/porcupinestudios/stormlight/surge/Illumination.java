package com.porcupinestudios.stormlight.surge;

import com.porcupinestudios.ringbearer.api.race.Disguise;
import com.porcupinestudios.ringbearer.api.race.Disguises;
import com.porcupinestudios.ringbearer.api.race.Race;
import com.porcupinestudios.ringbearer.api.race.RaceDiscovery;
import com.porcupinestudios.ringbearer.api.race.Races;
import com.porcupinestudios.ringbearer.api.rig.RigHost;
import com.porcupinestudios.ringbearer.api.rig.RigSkeleton;
import com.porcupinestudios.ringbearer.api.scry.Scrying;
import com.porcupinestudios.ringbearer.api.weather.StormWalls;
import com.porcupinestudios.ringbearer.api.weather.WeatherMap;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.weather.WeatherSim;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.Realms;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Illumination, light shaped by will. Truthwatchers see by it ({@code sight}, {@code foresight}); Lightweavers show
 * things that are not there ({@code decoy}, {@code wall}). Which modes a Radiant has is their order's tier. Disguise
 * as another race ({@link Disguises}) and scrying ({@link ScryingArt}) are the API's shared systems, paid for here.
 */
public final class Illumination {
    private static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, StormlightArchive.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<LightDecoy>> DECOY = TYPES.register("light_decoy",
            () -> EntityType.Builder.of(LightDecoy::new, MobCategory.MISC).sized(0.6f, 1.8f).eyeHeight(1.62f).noSave()
                    .noSummon().clientTrackingRange(10).build("light_decoy"));
    /** How often the sight looks, and how long what it saw stays shown. */
    private static final int LOOK = 10;

    /** What puts a Lightweaver's disguise on. */
    private static final ResourceLocation WEAVING = StormlightArchive.id("lightweaving");

    private Illumination() {}

    static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(DECOY.get(), LightDecoy.createAttributes().build()));
        Scrying.register(ScryingArt.INSTANCE);
        Disguises.seer((viewer, disguised) -> Surges.state(viewer).sight);
        // nothing picks a target it can't see for a wall of light
        NeoForge.EVENT_BUS.addListener((LivingChangeTargetEvent e) -> {
            LivingEntity target = e.getNewAboutToBeSetTarget();
            if (target != null && e.getEntity().level() instanceof ServerLevel level && hidden(level, e.getEntity(), target)) {
                e.setCanceled(true);
            }
        });
    }

    static boolean use(ServerPlayer player, SurgeState s, SurgeTier t, String mode) {
        return switch (mode) {
            case "sight" -> {
                setSight(player, s, !s.sight && Surges.pay(player, t.num("cost", 2)));
                yield true;
            }
            case "scry" -> {
                Scrying.use(player, ScryingArt.INSTANCE);
                yield true;
            }
            case "disguise" -> disguise(player, s, t);
            case "foresight" -> foresee(player, t);
            case "decoy" -> decoy(player, s, t);
            case "wall" -> wall(player, t);
            default -> false;
        };
    }

    static void setSight(ServerPlayer player, SurgeState s, boolean on) {
        if (s.sight != on) {
            s.sight = on;
            Surges.sendActive(player, s);
            Disguises.refreshFor(player); // disguises fall away before true sight
        }
    }

    /** Puts on the look of the next race the Lightweaver has met, and after the last, their own again. */
    static boolean disguise(ServerPlayer player, SurgeState s, SurgeTier t) {
        List<ResourceLocation> races = (t.num("disguise_known_only", 1) > 0 ? RaceDiscovery.known(player)
                : Races.sorted().stream().map(java.util.Map.Entry::getKey).toList()).stream()
                .filter(r -> !Races.of(player).filter(r::equals).isPresent()).toList();
        int next = s.disguise == null ? 0 : races.indexOf(s.disguise) + 1;
        if (next >= races.size()) {
            Surges.say(player, s.disguise == null ? "no_faces" : "own_face");
            undisguise(player, s);
            return false;
        }
        if (!Surges.pay(player, t.num("disguise_cost", 8))) {
            return false;
        }
        ResourceLocation race = races.get(next);
        if (!Disguises.put(player, Disguise.as(WEAVING, race))) {
            return false;
        }
        s.disguise = race;
        Surges.say(player, "disguised", Race.name(race, Races.all().get(race)));
        player.level().playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8f,
                1.2f);
        return true;
    }

    static void undisguise(ServerPlayer player, SurgeState s) {
        if (s.disguise != null) {
            s.disguise = null;
            Disguises.remove(player, WEAVING);
        }
    }

    static void tick(ServerPlayer player, SurgeState s) {
        SurgeTier t = s.tier(Surge.ILLUMINATION);
        if (s.disguise != null && t != null && player.tickCount % 20 == 0
                && !Surges.pay(player, t.num("disguise_cost_per_second", 0.3))) {
            undisguise(player, s);
        }
        if (!s.sight || t == null) {
            return;
        }
        if (player.tickCount % 20 == 0 && !Surges.pay(player, t.num("cost_per_second", 0.4))) {
            setSight(player, s, false);
            return;
        }
        if (player.tickCount % LOOK == 0) {
            SurgeNet.Seen seen = look(player, t);
            SurgeNet.send(player, seen);
            if (t.num("share", 0) > 0) {
                double r = t.num("share_range", 24);
                for (ServerPlayer p : player.serverLevel().players()) {
                    // whoever is not on another team
                    if (p != player && p.distanceToSqr(player) < r * r
                            && (p.getTeam() == null || player.getTeam() == null || p.isAlliedTo(player))) {
                        SurgeNet.send(p, seen);
                    }
                }
            }
        }
    }

    /** Lets a Lightweaver's doubles and false walls in this world go. */
    static void dispel(ServerPlayer player, SurgeState s) {
        s.decoys.forEach(d -> {
            if (!d.isRemoved() && d.level() instanceof ServerLevel level) {
                d.fade(level);
            }
        });
        s.decoys.clear();
        SurgeFields.end(player.serverLevel(), f -> f.kind() == SurgeField.Kind.WALL && player.getUUID().equals(f.owner()));
    }

    /** What a Truthwatcher's sight finds round them. */
    static SurgeNet.Seen look(ServerPlayer player, SurgeTier t) {
        ServerLevel level = player.serverLevel();
        double r = t.num("sight_range", 16);
        List<SurgeNet.Seen.Mark> marks = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(r),
                e -> e != player && !e.isSpectator() && e.distanceToSqr(player) <= r * r)) {
            if (e instanceof LightDecoy) {
                marks.add(new SurgeNet.Seen.Mark(SurgeNet.Seen.Kind.ILLUSION, e.getId(), -1));
            } else if (e.isInvisible()) {
                marks.add(new SurgeNet.Seen.Mark(SurgeNet.Seen.Kind.INVISIBLE, e.getId(), -1));
            }
            // the parts where a blow counts for more, the same hitboxes Division burns through
            if (e instanceof RigHost host) {
                RigSkeleton rig = host.findRig();
                for (int i = 0; rig != null && i < rig.parts.length; i++) {
                    if (rig.parts[i].damage() >= t.num("weak_from", 1.2)) {
                        marks.add(new SurgeNet.Seen.Mark(SurgeNet.Seen.Kind.WEAK_POINT, e.getId(), i));
                    }
                }
            }
        }
        List<BlockPos> loot = new ArrayList<>();
        ChunkPos.rangeClosed(player.chunkPosition(), (int) Math.ceil(r / 16)).forEach(c -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(c.x, c.z);
            if (chunk != null) {
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof RandomizableContainer box && box.getLootTable() != null
                            && be.getBlockPos().distSqr(player.blockPosition()) <= r * r && loot.size() < 64) {
                        loot.add(be.getBlockPos());
                    }
                }
            }
        });
        return new SurgeNet.Seen(marks, loot, LOOK + 5);
    }

    /** The coming highstorm, read from Roshar's own weather: how far off, and how strong. */
    private static boolean foresee(ServerPlayer player, SurgeTier t) {
        ServerLevel level = player.serverLevel();
        SurgeNet.Foresight seen = Realms.isRoshar(level) ? storm(level, player.getX(), player.getZ()) : null;
        if (seen == null || seen.ticks() > t.num("foresight_days", 12) * 24000) {
            Surges.say(player, "no_storm_seen");
            return false;
        }
        if (!Surges.pay(player, t.num("foresight_cost", 10))) {
            return false;
        }
        SurgeNet.send(player, seen);
        return true;
    }

    /** The next highstorm at a place: ticks until its wall (0: it is here) and its strength there, or null. */
    @javax.annotation.Nullable
    static SurgeNet.Foresight storm(ServerLevel level, double x, double z) {
        // one that is on, or already within sight (sent by a command too)
        StormWalls.Passage near = Weathers.stormWall(level, x, z);
        if (near != null) {
            return new SurgeNet.Foresight(near.intensity() > 0 ? 0 : Math.max(0, -near.since()), (float) near.strength());
        }
        WeatherSim sim = Weathers.sim(level);
        return sim == null ? null : coming(sim.t.settings(), sim.t.map, sim.seed(), x, z, level.getGameTime());
    }

    /** The next one on the schedule after game tick {@code now}. */
    @javax.annotation.Nullable
    static SurgeNet.Foresight coming(WeatherSettings s, WeatherMap map, long seed, double x, double z, double now) {
        double[] next = StormWalls.next(s, map, seed, x, z, now);
        if (next == null) {
            return null;
        }
        return new SurgeNet.Foresight(next[1] - now, (float) StormWalls.at(s, map, seed, x, z, next[1] + 1).stream()
                .filter(p -> p.index() == (long) next[0]).mapToDouble(StormWalls.Passage::strength).findFirst().orElse(1));
    }

    static boolean decoy(ServerPlayer player, SurgeState s, SurgeTier t) {
        ServerLevel level = player.serverLevel();
        LightDecoy d = DECOY.get().create(level);
        if (d == null || !Surges.pay(player, t.num("decoy_cost", 12))) {
            return false;
        }
        s.decoys.removeIf(Entity::isRemoved);
        while (s.decoys.size() >= Math.max(1, t.count("decoys", 1))) {
            s.decoys.remove(0).fade(level);
        }
        d.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        d.setYHeadRot(player.getYHeadRot());
        d.shape(player, t.seconds("decoy_seconds", 15), t.num("decoy_draw", 16), (float) t.num("decoy_health", 1));
        level.addFreshEntity(d);
        s.decoys.add(d);
        level.playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8f, 1);
        return true;
    }

    /** A wall of light that looks like the block it is cast on, across the player's view. Anyone can walk through it. */
    static boolean wall(ServerPlayer player, SurgeTier t) {
        ServerLevel level = player.serverLevel();
        if (!(Surges.aim(player, t.num("wall_range", 10), e -> false) instanceof BlockHitResult hit)
                || hit.getType() == HitResult.Type.MISS) {
            return false;
        }
        BlockState look = level.getBlockState(hit.getBlockPos());
        if (look.getRenderShape() != RenderShape.MODEL || !Surges.pay(player, t.num("wall_cost", 10))) {
            return false;
        }
        BlockPos foot = hit.getBlockPos().relative(hit.getDirection());
        Direction side = player.getDirection().getClockWise();
        int w = t.count("wall_width", 3);
        AABB box = AABB.encapsulatingFullBlocks(foot.relative(side, -(w / 2)),
                foot.relative(side, w - 1 - w / 2).above(t.count("wall_height", 3) - 1));
        List<SurgeField> mine = SurgeFields.in(level).stream().filter(f -> f.kind() == SurgeField.Kind.WALL
                && f.owner().equals(player.getUUID())).toList();
        int over = mine.size() - t.count("walls", 1) + 1;
        if (over > 0) {
            List<SurgeField> oldest = mine.subList(0, Math.min(over, mine.size()));
            SurgeFields.end(level, oldest::contains);
        }
        SurgeFields.add(level, SurgeField.Kind.WALL, box, foot, t.seconds("wall_seconds", 60), player.getUUID(), 0, look);
        // hunters lose whoever it now hides
        for (Mob m : level.getEntitiesOfClass(Mob.class, box.inflate(32))) {
            if (m.getTarget() != null && hidden(level, m, m.getTarget())) {
                m.setTarget(null);
            }
        }
        level.playSound(null, foot, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 0.8f, 0.8f);
        return true;
    }

    /** Whether a wall of light stands between two creatures. */
    static boolean hidden(ServerLevel level, LivingEntity from, LivingEntity to) {
        Vec3 a = from.getEyePosition();
        Vec3 b = to.getEyePosition();
        for (SurgeField f : SurgeFields.in(level)) {
            if (f.kind() == SurgeField.Kind.WALL && !f.box().contains(a) && f.box().clip(a, b).isPresent()) {
                return true;
            }
        }
        return false;
    }
}
