package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.ringbearer.api.disguise.Disguise;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * The Justice Department: writes down what players do ({@link Crime} data), and sends machines out for the wanted, for
 * war criminals near a player, and for the commended.
 */
public final class Justice {
    static final CodecJsonLoader<Crime> CRIMES = new CodecJsonLoader<>("tardis/teselecta/crime", Crime.CODEC);

    private Justice() {}

    public static double standing(ServerPlayer player) {
        return JusticeRecords.get(player.server).standing(player.getUUID(), player.server.overworld().getGameTime());
    }

    static void onDeath(LivingDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead.level().isClientSide) {
            return;
        }
        MinecraftServer server = dead.getServer();
        long now = server.overworld().getGameTime();
        if (dead instanceof ServerPlayer p && (e.getSource().is(TeselectaContent.HELL)
                || p.level().dimension().equals(Fleet.DIMENSION)) && standing(p) > 0) {
            JusticeRecords.get(server).set(p.getUUID(), now, 0);
            p.displayClientMessage(Component.translatable("teselecta.served"), false);
        }
        if (e.getSource().getDirectEntity() instanceof Teselecta m && m.mission() != null
                && m.mission().target().equals(dead.getUUID())) {
            m.mission().done();
        }
        if (e.getSource().getEntity() instanceof ServerPlayer killer && killer != dead && !killer.isCreative()) {
            record(killer, dead);
        }
    }

    /** Writes a death down against (or for) its killer. The heaviest matching charge is the one kept. */
    static void record(ServerPlayer killer, LivingEntity dead) {
        String charge = null;
        double points = 0;
        for (Crime c : CRIMES.entries().values()) {
            if (c.matches(dead, killer) && Math.abs(c.points()) > Math.abs(points)) {
                points = c.points();
                charge = c.name();
            }
        }
        if (charge == null) {
            return;
        }
        double before = standing(killer);
        JusticeRecords.get(killer.server).add(killer.getUUID(), killer.server.overworld().getGameTime(), points,
                charge);
        TeselectaTuning.Law law = TeselectaTuning.get().law();
        double after = standing(killer);
        if (before < law.wantedAt() && after >= law.wantedAt()) {
            killer.displayClientMessage(Component.translatable("teselecta.wanted").withStyle(ChatFormatting.RED),
                    false);
        } else if (before > -law.commendedAt() && after <= -law.commendedAt()) {
            killer.displayClientMessage(Component.translatable("teselecta.noticed").withStyle(ChatFormatting.AQUA),
                    false);
        }
    }

    /** The charges against a player, as read out to them. */
    static List<Component> charges(ServerPlayer player) {
        List<Component> out = new ArrayList<>();
        JusticeRecords.get(player.server).of(player.getUUID()).deeds().forEach((deed, n) -> out.add(
                Component.literal("  ").append(Component.translatable(deed)).append(" x" + n)
                        .withStyle(ChatFormatting.GRAY)));
        return out;
    }

    // ---- sending machines

    static void tick(MinecraftServer server) {
        TeselectaTuning.Law law = TeselectaTuning.get().law();
        if (!law.enabled() || law.checkTicks() <= 0 || server.getTickCount() % law.checkTicks() != 0) {
            return;
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isCreative() || p.isSpectator() || !p.isAlive()
                    || p.level().dimension().equals(Fleet.DIMENSION)) {
                continue;
            }
            double standing = standing(p);
            RandomSource r = p.getRandom();
            if (standing >= law.wantedAt() && r.nextDouble() < law.arrestChance()) {
                dispatch(p, Mission.Kind.ARREST);
            } else if (standing <= -law.commendedAt() && r.nextDouble() < law.inviteChance()
                    && !JusticeRecords.get(server).of(p.getUUID()).commissioned()) {
                dispatch(p, Mission.Kind.INVITE);
            } else if (r.nextDouble() < law.patrolChance()) {
                dispatch(p, Mission.Kind.PATROL);
            }
        }
    }

    /**
     * Sends a crewed machine to {@code player}, in a local shape, out of sight. Null when one is already about, there
     * is nothing for it to do, or nowhere to put it.
     */
    @Nullable
    public static Teselecta dispatch(ServerPlayer player, Mission.Kind kind) {
        ServerLevel level = player.serverLevel();
        boolean busy = !level.getEntitiesOfClass(Teselecta.class, player.getBoundingBox().inflate(96),
                m -> m.crew() == Teselecta.Crew.JUSTICE).isEmpty();
        if (busy) {
            return null;
        }
        UUID target = player.getUUID();
        if (kind == Mission.Kind.PATROL) {
            Mob criminal = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48),
                    m -> m.isAlive() && m.getType().is(Crime.WAR_CRIMINALS)).stream().findFirst().orElse(null);
            if (criminal == null) {
                return null;
            }
            target = criminal.getUUID();
        }
        Vec3 at = spot(level, player, TeselectaTuning.get().law().spawnDistance());
        Teselecta m = at == null ? null : TeselectaContent.TESELECTA.get().create(level);
        if (m == null) {
            return null;
        }
        m.moveTo(at.x, at.y, at.z, player.getRandom().nextFloat() * 360, 0);
        m.tune();
        m.setHealth(m.getMaxHealth());
        m.setPower(TeselectaTuning.get().power().max());
        m.setCrew(Teselecta.Crew.JUSTICE);
        m.setMission(new Mission(kind, target));
        Disguises.apply(m, localShape(m, player));
        level.addFreshEntity(m);
        Fleet.get(player.server).muster(m.vessel());
        TardisRB.LOG.debug("[teselecta] {} sent for {} at {}", kind, player.getScoreboardName(), at);
        return m;
    }

    /** Something ordinary to look like round {@code near}: a creature standing about there, else one from the data. */
    static Disguise localShape(Teselecta m, LivingEntity near) {
        List<LivingEntity> locals = near.level().getEntitiesOfClass(LivingEntity.class,
                near.getBoundingBox().inflate(48), e -> e != m && e.isAlive() && e instanceof Mob
                        && !(e instanceof Enemy) && !(e instanceof Teselecta) && e.onGround()
                        && Disguises.canCopy(e));
        for (int i = 0; i < 4 && !locals.isEmpty(); i++) {
            Disguise d = Disguises.of(locals.get(m.getRandom().nextInt(locals.size()))).orElse(Disguise.NONE);
            if (!d.isNone() && m.fits(d)) {
                return d.withName(java.util.Optional.empty()).withStyle(Teselecta.TILES);
            }
        }
        // among people: one more of them
        if (near.level() instanceof ServerLevel world) {
            Disguise d = Providers.town(world, near.blockPosition(), 96)
                    .flatMap(t -> Providers.stranger(world, t, m.getRandom())).flatMap(Disguises::of)
                    .filter(m::fits).orElse(Disguise.NONE);
            if (!d.isNone()) {
                return d.withName(java.util.Optional.empty()).withStyle(Teselecta.TILES);
            }
        }
        List<EntityType<?>> known = new ArrayList<>();
        for (ResourceLocation id : TeselectaTuning.get().law().shapes()) {
            BuiltInRegistries.ENTITY_TYPE.getOptional(id).ifPresent(known::add);
        }
        EntityType<?> type = known.isEmpty() ? EntityType.SHEEP
                : known.get(m.getRandom().nextInt(known.size()));
        return Disguises.of(type).withStyle(Teselecta.TILES);
    }

    /** Somewhere to stand at most {@code far} away, out of {@code player}'s sight if it can be. */
    @Nullable
    static Vec3 spot(ServerLevel level, LivingEntity player, double far) {
        RandomSource r = player.getRandom();
        boolean open = level.canSeeSky(player.blockPosition());
        Vec3 seen = null;
        for (int i = 0; i < 24; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double d = far * (0.6 + 0.4 * r.nextDouble());
            BlockPos p = BlockPos.containing(player.getX() + Math.cos(a) * d, player.getY(),
                    player.getZ() + Math.sin(a) * d);
            if (!level.isLoaded(p)) {
                continue;
            }
            if (open) {
                p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
            } else {
                for (int k = 0; k < 12 && level.getBlockState(p.below()).getCollisionShape(level, p.below())
                        .isEmpty(); k++) {
                    p = p.below();
                }
            }
            Vec3 at = Vec3.atBottomCenterOf(p);
            if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)
                    || !level.getFluidState(p).isEmpty() || !level.noCollision(TeselectaContent.TESELECTA.get()
                            .getDimensions().makeBoundingBox(at))) {
                continue;
            }
            boolean hidden = level.clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(),
                    at.add(0, 1.5, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType()
                    != net.minecraft.world.phys.HitResult.Type.MISS;
            if (hidden) {
                return at;
            }
            seen = at;
        }
        return seen;
    }

    // ---- the records database

    /** What a scan says about something: name, state, record; and the truth, if it wears a disguise. */
    static List<Component> readout(LivingEntity e, boolean copied) {
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("teselecta.record.title", Disguises.shownName(e))
                .withStyle(ChatFormatting.GOLD));
        if (Disguises.isDisguised(e)) {
            out.add(Component.translatable("teselecta.record.disguised", e.getType().getDescription())
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        out.add(Component.translatable("teselecta.record.health", Math.round(e.getHealth()),
                Math.round(e.getMaxHealth()), e.getArmorValue()));
        if (e instanceof ServerPlayer p) {
            double standing = standing(p);
            double wanted = TeselectaTuning.get().law().wantedAt();
            out.add(Component.translatable(standing >= wanted ? "teselecta.record.wanted"
                    : standing > 0 ? "teselecta.record.offender" : standing < 0 ? "teselecta.record.commended"
                    : "teselecta.record.clean", Math.round(Math.abs(standing))));
            out.addAll(charges(p));
        } else {
            out.add(Component.translatable(e.getType().is(Crime.WAR_CRIMINALS) ? "teselecta.record.war_criminal"
                    : e instanceof Enemy ? "teselecta.record.hostile" : "teselecta.record.harmless"));
        }
        if (e instanceof Mob mob && mob.getTarget() instanceof Player hunted) {
            out.add(Component.translatable("teselecta.record.hunting", hunted.getName()));
        }
        out.add(Component.translatable(copied ? "teselecta.record.copied" : "teselecta.record.not_copied")
                .withStyle(copied ? ChatFormatting.GREEN : ChatFormatting.RED));
        return out;
    }
}
