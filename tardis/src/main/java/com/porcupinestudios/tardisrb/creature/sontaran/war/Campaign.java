package com.porcupinestudios.tardisrb.creature.sontaran.war;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.rutan.Rutans;
import com.porcupinestudios.tardisrb.creature.sontaran.Honour;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * A dimension's war with the Sontarans ({@link CampaignPlan}). A stage lands, its spheres call home, and only a report
 * that gets out brings the next stage. Silence every sphere of a stage and the invasion is over. What is saved: the
 * stage, when it lands and where, how many of its spheres still call, and when peace ends.
 */
public final class Campaign extends SavedData {
    private static final String NAME = "tardis_rb_sontaran_campaign";
    private static final int DAY = 24000;
    /** Ticks into the day when a night's scout is decided. */
    private static final int NIGHTFALL = 13500;
    private static final int NONE = -1;
    /** How far from the sphere the Rutans of a stage come down. */
    private static final int RUTANS_NEAR = 12;
    private static final int RUTANS_FAR = 24;

    private int stage = NONE;
    private long landsAt;
    private boolean landed;
    private int calling;
    private long peaceUntilDay;
    private long lastRoll = -1;
    private BlockPos where = BlockPos.ZERO;

    public static Campaign of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(Campaign::new, Campaign::load), NAME);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level && level.getGameTime() % 20 == 0) {
                CampaignPlan plan = SontaranData.campaign();
                if (plan.enabled() && plan.dimensions().contains(level.dimension().location())
                        || of(level).stage != NONE) {
                    of(level).tick(level, plan);
                }
            }
        });
    }

    // ---------------------------------------------------------------- state

    public boolean running() {
        return stage != NONE;
    }

    /** The stage that is on its way or down, from 0; -1 in peace. */
    public int stage() {
        return stage;
    }

    public boolean landed() {
        return landed;
    }

    /** Ticks until the stage lands (0 once it has). */
    public long landsIn(ServerLevel level) {
        return landed ? 0 : Math.max(0, landsAt - level.getGameTime());
    }

    // ---------------------------------------------------------------- the course of it

    private void tick(ServerLevel level, CampaignPlan plan) {
        if (stage != NONE) {
            if (stage >= plan.stages().size()) { // the plan got shorter
                end(level);
            } else if (!landed && level.getGameTime() >= landsAt) {
                land(level, plan.stages().get(stage), plan);
            }
            return;
        }
        long day = level.getDayTime() / DAY;
        if (level.getDayTime() % DAY < NIGHTFALL || day == lastRoll) {
            return;
        }
        lastRoll = day;
        setDirty();
        if (day >= plan.firstDay() && day >= peaceUntilDay && !plan.stages().isEmpty()
                && level.getDifficulty() != Difficulty.PEACEFUL
                && level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                && level.random.nextFloat() < plan.nightlyChance()) {
            randomPlayer(level).ifPresent(p -> begin(level, 0, p.blockPosition()));
        }
    }

    private static Optional<ServerPlayer> randomPlayer(ServerLevel level) {
        List<ServerPlayer> all = level.players().stream().filter(p -> !p.isSpectator() && p.isAlive()).toList();
        return all.isEmpty() ? Optional.empty() : Optional.of(all.get(level.random.nextInt(all.size())));
    }

    /** Sends a stage on its way, aimed at a place. */
    public void begin(ServerLevel level, int stage, BlockPos at) {
        CampaignPlan plan = SontaranData.campaign();
        this.stage = Mth.clamp(stage, 0, Math.max(0, plan.stages().size() - 1));
        where = at;
        landed = false;
        calling = 0;
        landsAt = level.getGameTime() + (stage < plan.stages().size() ? plan.stages().get(stage).delay() : 0);
        setDirty();
        if (stage > 0) {
            tell(level, "coming", ChatFormatting.RED);
        }
    }

    private void land(ServerLevel level, CampaignPlan.Stage now, CampaignPlan plan) {
        ServerPlayer near = level.players().stream().filter(p -> !p.isSpectator() && p.isAlive())
                .min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(Vec3.atCenterOf(where)))).orElse(null);
        if (near == null) {
            return; // nobody to invade: they wait in orbit
        }
        int down = 0;
        for (int i = 0; i < now.spheres().size(); i++) {
            Optional<BlockPos> spot = landingSpot(level, near.blockPosition(), plan.near(), plan.far());
            if (spot.isEmpty()) {
                continue;
            }
            ScoutSphere sphere = ScoutSphere.drop(level, spot.get(), now.spheres().get(i));
            sphere.enlist(now.report(), down == 0 ? now.beamed() : List.of(), down == 0 && now.emitter(),
                    down == 0 ? now.vat() : 0,
                    now.report() == 0 && down == 0);
            if (down == 0 && now.rutans() > 0) {
                Rutans.land(level, spot.get(), RUTANS_NEAR, RUTANS_FAR, now.rutans());
            }
            down++;
        }
        if (down == 0) {
            return; // tries again in a second
        }
        landed = true;
        calling = now.report() == 0 ? 0 : down;
        where = near.blockPosition();
        setDirty();
        tell(level, "landing." + now.name(), ChatFormatting.GOLD);
    }

    /** Dry, open ground a ball fits on, in loaded land. */
    static Optional<BlockPos> landingSpot(ServerLevel level, BlockPos about, int near, int far) {
        for (int tries = 0; tries < 40; tries++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            double d = near + level.random.nextDouble() * Math.max(0, far - near);
            BlockPos column = about.offset((int) (Math.cos(a) * d), 0, (int) (Math.sin(a) * d));
            if (!level.isPositionEntityTicking(column)) {
                continue;
            }
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
            boolean flat = BlockPos.betweenClosedStream(top.offset(-1, 0, -1), top.offset(1, 0, 1)).allMatch(p -> {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ());
                return Math.abs(y - top.getY()) <= 1;
            });
            if (flat && level.getFluidState(top.below()).isEmpty() && level.canSeeSky(top)) {
                return Optional.of(top.immutable());
            }
        }
        return Optional.empty();
    }

    /** A sphere's report got out: the next stage comes. */
    public void reported(ServerLevel level) {
        if (stage == NONE || !landed || calling <= 0) {
            return;
        }
        begin(level, stage + 1, where);
    }

    /** A sphere was silenced. With the stage's last one gone the fleet never learns, and looks elsewhere. */
    public void silenced(ServerLevel level) {
        if (stage == NONE || !landed || calling <= 0) {
            return;
        }
        setDirty();
        if (--calling == 0) {
            tell(level, "silenced", ChatFormatting.GREEN);
            end(level);
        }
    }

    /** The general leading the last stage fell. */
    public void generalFallen(ServerLevel level, Vec3 at) {
        if (stage == NONE) {
            return;
        }
        tell(level, "won", ChatFormatting.GREEN);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(at) < 64 * 64) {
                Honour.add(p, SontaranData.settings().honour().duelWon());
            }
        }
        end(level);
    }

    /** Peace, for a while. */
    public void end(ServerLevel level) {
        stage = NONE;
        landed = false;
        calling = 0;
        peaceUntilDay = level.getDayTime() / DAY + SontaranData.campaign().restDays();
        setDirty();
    }

    /** Puts it as if the stage were down with this many spheres calling. */
    public void landedForTest(int calling) {
        landed = true;
        this.calling = calling;
    }

    private static void tell(ServerLevel level, String what, ChatFormatting colour) {
        Component said = Component.translatable("tardis_rb.sontaran.campaign." + what).withStyle(colour);
        level.players().forEach(p -> p.sendSystemMessage(said));
        TardisRB.LOG.info("Sontaran campaign in {}: {}", level.dimension().location(), what);
    }

    /** A new squad's id. */
    static UUID squadId() {
        return UUID.randomUUID();
    }

    // ---------------------------------------------------------------- saving

    private static Campaign load(CompoundTag tag, HolderLookup.Provider registries) {
        Campaign c = new Campaign();
        c.stage = tag.getInt("stage");
        c.landsAt = tag.getLong("landsAt");
        c.landed = tag.getBoolean("landed");
        c.calling = tag.getInt("calling");
        c.peaceUntilDay = tag.getLong("peaceUntilDay");
        c.lastRoll = tag.getLong("lastRoll");
        c.where = NbtUtils.readBlockPos(tag, "where").orElse(BlockPos.ZERO);
        return c;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", 1);
        tag.putInt("stage", stage);
        tag.putLong("landsAt", landsAt);
        tag.putBoolean("landed", landed);
        tag.putInt("calling", calling);
        tag.putLong("peaceUntilDay", peaceUntilDay);
        tag.putLong("lastRoll", lastRoll);
        tag.put("where", NbtUtils.writeBlockPos(where));
        return tag;
    }
}
