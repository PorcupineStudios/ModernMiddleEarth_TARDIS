package com.porcupinestudios.tardisrb.creature.ood;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * The Ood sing together. Those near gather in a ring; once enough stand in it they sing for a while, and then: the
 * grief there is lifted, whatever had hold of an Ood lets go, captives in reach are freed, and the players standing in
 * it see minds ({@code song_sight}). The Ood Brain makes up for missing singers. A damper silences it. Held in memory
 * only: a restart ends one that was going on.
 */
public final class Communion {
    private static final List<Communion> HELD = new ArrayList<>();

    private final ServerLevel level;
    private final BlockPos center;
    private final UUID asker;
    private final boolean brain;
    private final List<Ood> singers;
    private int waited;
    private int sung;

    private Communion(ServerLevel level, BlockPos center, UUID asker, boolean brain, List<Ood> singers) {
        this.level = level;
        this.center = center;
        this.asker = asker;
        this.brain = brain;
        this.singers = singers;
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (!HELD.isEmpty() && e.getLevel() instanceof ServerLevel level) {
                for (Communion c : List.copyOf(HELD)) {
                    if (c.level == level && c.tick()) {
                        HELD.remove(c);
                    }
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> HELD.clear());
    }

    static boolean brainNear(ServerLevel level, BlockPos pos) {
        return level.getPoiManager().findClosest(h -> h.is(OodContent.BRAIN_POI.getKey()), pos,
                OodData.tuning().choir().brain(), PoiManager.Occupancy.ANY).isPresent();
    }

    /** A friend asks this Ood to sing with them. Returns why not, or empty when they begin to gather. */
    public static Optional<Component> ask(Ood ood, ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (ood.condition() == Condition.CAPTIVE) {
            return Optional.of(Component.translatable("ood.tardis_rb.communion.captive"));
        }
        if (!com.porcupinestudios.tardisrb.progression.Overrides.creative(Optional.of(player))
                && !OodSong.standing(level, player).atLeast(Standing.FRIEND)) {
            return Optional.of(Component.translatable("ood.tardis_rb.wont.friend"));
        }
        return begin(level, ood.blockPosition(), player.getUUID());
    }

    /** Begins one at a place. Also what touching the Ood Brain does, for anyone they don't fear. */
    public static Optional<Component> begin(ServerLevel level, BlockPos center, UUID asker) {
        OodTuning.Choir t = OodData.tuning().choir();
        if (OodSong.damped(level, center)) {
            return Optional.of(Component.translatable("ood.tardis_rb.communion.damped"));
        }
        for (Communion c : HELD) {
            if (c.level == level && c.center.closerThan(center, t.gather())) {
                return Optional.of(Component.translatable("ood.tardis_rb.communion.held"));
            }
        }
        boolean brain = brainNear(level, center);
        List<Ood> near = new ArrayList<>(level.getEntitiesOfClass(Ood.class, new AABB(center).inflate(t.gather()),
                o -> o.isAlive() && !o.possessed() && (brain || o.condition() != Condition.CAPTIVE)));
        near.sort(Comparator.comparingDouble(o -> o.distanceToSqr(center.getCenter())));
        List<Ood> singers = new ArrayList<>(near.subList(0, Math.min(near.size(), t.most())));
        if (!brain && singers.size() < t.singers()) {
            return Optional.of(Component.translatable("ood.tardis_rb.communion.few", t.singers(), singers.size()));
        }
        // round the brain itself they stand further out, clear of it
        double ring = brain && level.getBlockState(center).is(OodContent.BRAIN) ? t.ring() + 3 : t.ring();
        for (int i = 0; i < singers.size(); i++) {
            double a = Math.PI * 2 * i / singers.size();
            Vec3 at = Vec3.atBottomCenterOf(center).add(Math.cos(a) * ring, 0, Math.sin(a) * ring);
            singers.get(i).joinRing(at);
        }
        HELD.add(new Communion(level, center, asker, brain, singers));
        return Optional.empty();
    }

    /** One tick; true when it is over. */
    private boolean tick() {
        OodTuning.Choir t = OodData.tuning().choir();
        singers.removeIf(o -> {
            boolean lost = !o.isAlive() || o.possessed() || o.level() != level;
            if (lost) {
                o.joinRing(null);
            }
            return lost;
        });
        int need = brain ? 0 : t.singers();
        waited++;
        boolean silenced = waited % 20 == 0 && OodSong.damped(level, center);
        if (singers.size() < need || silenced || sung == 0 && waited > t.patience() && placed() < need) {
            end();
            tell("ood.tardis_rb.communion.broken");
            return true;
        }
        for (Ood o : singers) {
            boolean here = o.inPlace();
            o.sing(here);
            if (here) {
                o.getLookControl().setLookAt(center.getX() + 0.5, o.getEyeY() - 0.2, center.getZ() + 0.5);
                o.setYBodyRot(o.getYHeadRot());
            }
        }
        // wait for as many as will come, then sing
        if (sung == 0 && placed() < singers.size() && waited < t.patience() / 2) {
            return false;
        }
        if (placed() < need) {
            return false;
        }
        sung++;
        if (sung % 4 == 0) {
            double a = sung * 0.15;
            for (int k = 0; k < 3; k++) {
                double b = a + k * Math.PI * 2 / 3;
                level.sendParticles(ParticleTypes.END_ROD, center.getX() + 0.5 + Math.cos(b) * t.ring() * 0.7,
                        center.getY() + 0.3 + sung % 60 / 20.0, center.getZ() + 0.5 + Math.sin(b) * t.ring() * 0.7, 1, 0,
                        0, 0, 0);
            }
        }
        if (sung < t.duration()) {
            return false;
        }
        end();
        fulfil(t);
        return true;
    }

    private int placed() {
        int n = 0;
        for (Ood o : singers) {
            n += o.inPlace() ? 1 : 0;
        }
        return n;
    }

    private void end() {
        singers.forEach(o -> o.joinRing(null));
    }

    private void tell(String key) {
        if (level.getPlayerByUUID(asker) instanceof ServerPlayer p) {
            p.displayClientMessage(Component.translatable(key), true);
        }
    }

    private void fulfil(OodTuning.Choir t) {
        OodSong.soothe(level, center, OodData.tuning().grief().communion());
        int freed = 0;
        for (Ood o : level.getEntitiesOfClass(Ood.class, new AABB(center).inflate(t.frees()))) {
            if (OodSong.damped(level, o.blockPosition())) {
                continue; // under another damper it can't hear them
            }
            if (o.possessed()) {
                o.release();
            }
            if (o.condition() == Condition.CAPTIVE) {
                o.setCondition(Condition.FREE);
                o.forgetOrder();
                freed++;
                level.sendParticles(ParticleTypes.END_ROD, o.getX(), o.getEyeY(), o.getZ(), 12, 0.3, 0.5, 0.3, 0.05);
            }
        }
        level.playSound(null, center, OodContent.FREEDOM.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 2, 1);
        OodTuning.Regard regard = OodData.tuning().regard();
        for (ServerPlayer p : level.getPlayers(p -> p.distanceToSqr(center.getCenter())
                < (t.ring() + 6) * (t.ring() + 6))) {
            p.addEffect(new MobEffectInstance(OodContent.SONG_SIGHT, t.sight()));
            OodContent.award(p, "communion");
        }
        if (level.getPlayerByUUID(asker) instanceof ServerPlayer p) {
            OodSong.tell(level, center, p, regard.communion() + freed * regard.freed());
            if (freed > 0) {
                OodContent.award(p, "freed");
                p.displayClientMessage(Component.translatable("ood.tardis_rb.communion.freed", freed), true);
            } else {
                p.displayClientMessage(Component.translatable("ood.tardis_rb.communion.done"), true);
            }
            if (brain && freed > 0) {
                OodContent.award(p, "brain");
            }
        }
    }
}
