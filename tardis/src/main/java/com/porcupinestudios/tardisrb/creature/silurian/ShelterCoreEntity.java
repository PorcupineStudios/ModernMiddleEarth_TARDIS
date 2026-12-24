package com.porcupinestudios.tardisrb.creature.silurian;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/**
 * A shelter's core, and so the shelter: what it heard, who it trusts, whether an elder put it to sleep. How awake it is
 * comes out of those ({@link #phase}); its pods and cells are whatever stands round it, looked up once a minute.
 */
public final class ShelterCoreEntity extends BlockEntity {
    private static final int REACH = 40;
    private static final int HEIGHT = 16;

    private Noise noise = Noise.NONE;
    private boolean awake;
    private long sleepUntil;
    private final Map<UUID, Relation> relations = new HashMap<>();

    private ShelterPhase last;
    private long surveyed = Long.MIN_VALUE;
    private List<BlockPos> pods = List.of();
    private List<BlockPos> cells = List.of();
    private final Map<UUID, Long> taken = new HashMap<>();

    public ShelterCoreEntity(BlockPos pos, BlockState state) {
        super(Silurians.CORE_BE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!level.isClientSide) {
            Shelters.add(this);
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide) {
            Shelters.remove(this);
        }
        super.setRemoved();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (level != null && !level.isClientSide) {
            Shelters.add(this);
        }
    }

    private long now() {
        return level.getGameTime();
    }

    // ---- noise and phases

    public float noise() {
        return noise.at(now(), SilurianData.settings().noise().halfLife());
    }

    /** The shelter hears something. Deaf while it sleeps. */
    public void disturb(float loudness) {
        if (loudness <= 0 || now() < sleepUntil) {
            return;
        }
        SilurianSettings.Noise s = SilurianData.settings().noise();
        noise = noise.plus(loudness, now(), s.halfLife());
        if (noise.value() >= s.wake()) {
            awake = true;
        }
        setChanged();
    }

    public ShelterPhase phase() {
        if (now() < sleepUntil) {
            return ShelterPhase.SLEEPING;
        }
        float n = noise();
        SilurianSettings.Noise s = SilurianData.settings().noise();
        if (n < s.stir()) {
            return ShelterPhase.DORMANT;
        }
        return awake ? ShelterPhase.AWAKE : ShelterPhase.STIRRING;
    }

    /** An elder sends everyone back to their pods, deaf to the surface for some days. */
    public void sleep() {
        sleepUntil = now() + (long) (SilurianData.settings().noise().sleepDays() * 24000);
        noise = Noise.NONE;
        awake = false;
        setChanged();
    }

    /** Ends an elder's sleep early ({@code /silurian}). */
    public void rouse() {
        sleepUntil = 0;
        setChanged();
    }

    // ---- standing

    private Relation relation(Player player) {
        return relations.computeIfAbsent(player.getUUID(), k -> new Relation());
    }

    public int standing(Player player) {
        Relation r = relations.get(player.getUUID());
        return r == null ? 0 : r.value(now(), SilurianData.settings().trust().healPerDay());
    }

    public boolean treaty(Player player) {
        Relation r = relations.get(player.getUUID());
        return r != null && r.treaty();
    }

    public void change(Player player, int by) {
        boolean had = treaty(player);
        relation(player).change(now(), SilurianData.settings().trust().healPerDay(), by);
        setChanged();
        if (had && !treaty(player)) {
            player.displayClientMessage(Component.translatable("tardis_rb.silurian.treaty_broken"), false);
        }
    }

    /** Takes a gift's worth into account; returns what it counted for today. */
    public int gift(Player player, int worth) {
        int counts = relation(player).gift(now(), worth, SilurianData.settings().trust().giftsPerDay());
        change(player, counts);
        return counts;
    }

    public void sign(Player player) {
        relation(player).sign();
        setChanged();
    }

    // ---- the place

    /** The pods round the core, lower halves. */
    public List<BlockPos> pods() {
        survey(false);
        return pods;
    }

    public List<BlockPos> cells() {
        survey(false);
        return cells;
    }

    /** Looks for pods and cells among the block entities near by; {@code fresh}: now, not once a minute. */
    void survey(boolean fresh) {
        if (!fresh && surveyed != Long.MIN_VALUE && now() - surveyed < 1200) {
            return;
        }
        surveyed = now();
        List<BlockPos> foundPods = new ArrayList<>();
        List<BlockPos> foundCells = new ArrayList<>();
        int cx = SectionPos.blockToSectionCoord(worldPosition.getX());
        int cz = SectionPos.blockToSectionCoord(worldPosition.getZ());
        int r = (REACH + 15) / 16;
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                LevelChunk chunk = ((ServerLevel) level).getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof PodEntity pod && inside(be.getBlockPos())) {
                        (pod.cell() ? foundCells : foundPods).add(be.getBlockPos());
                    }
                }
            }
        }
        foundPods.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(worldPosition)));
        pods = List.copyOf(foundPods);
        cells = List.copyOf(foundCells);
    }

    private boolean inside(BlockPos p) {
        return Math.abs(p.getX() - worldPosition.getX()) <= REACH && Math.abs(p.getZ() - worldPosition.getZ()) <= REACH
                && Math.abs(p.getY() - worldPosition.getY()) <= HEIGHT;
    }

    private AABB bounds() {
        return new AABB(worldPosition).inflate(REACH, HEIGHT, REACH);
    }

    // ---- each tick

    static void tick(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, ShelterCoreEntity core) {
        if (level instanceof ServerLevel server) {
            core.serverTick(server);
        }
    }

    private void serverTick(ServerLevel server) {
        long t = now() + worldPosition.hashCode();
        if (Math.floorMod(t, 10L) != 0) {
            return;
        }
        ShelterPhase phase = phase();
        if (phase.ordinal() < ShelterPhase.STIRRING.ordinal() && awake) {
            awake = false;
            setChanged();
        }
        if (phase != last) {
            changed(server, last, phase);
            last = phase;
        }
        if (phase.ordinal() >= ShelterPhase.STIRRING.ordinal()) {
            wakeOne(server, phase);
        }
        if (phase == ShelterPhase.AWAKE) {
            int every = SilurianData.settings().snare().interval() / 10;
            if (Math.floorMod(t / 10, Math.max(1, every)) == 0) {
                snare(server);
            }
        }
        if (Math.floorMod(t, 40L) == 0) {
            prisoners(server);
        }
    }

    private void changed(ServerLevel server, ShelterPhase from, ShelterPhase to) {
        BlockState lit = getBlockState().setValue(ShelterCoreBlock.PHASE, to);
        if (getBlockState() != lit) {
            server.setBlock(worldPosition, lit, 3);
        }
        if (from == null) {
            return;
        }
        String key = switch (to) {
            case STIRRING -> from == ShelterPhase.AWAKE ? null : "tardis_rb.silurian.stirring";
            case AWAKE -> "tardis_rb.silurian.awake";
            case SLEEPING -> "tardis_rb.silurian.sleeping";
            case DORMANT -> from == ShelterPhase.SLEEPING ? null : "tardis_rb.silurian.dormant";
        };
        if (key == null) {
            return;
        }
        int radius = SilurianData.settings().noise().radius();
        for (ServerPlayer p : server.players()) {
            double x = p.getX() - worldPosition.getX();
            double z = p.getZ() - worldPosition.getZ();
            if (x * x + z * z <= radius * radius) {
                p.displayClientMessage(Component.translatable(key), true);
                if (to.ordinal() >= ShelterPhase.STIRRING.ordinal()) {
                    p.playNotifySound(to == ShelterPhase.AWAKE ? SoundEvents.WARDEN_EMERGE : SoundEvents.WARDEN_NEARBY_CLOSER,
                            SoundSource.HOSTILE, 1, 0.6F);
                    server.sendParticles(p, ParticleTypes.CAMPFIRE_COSY_SMOKE, false, p.getX(), p.getY(), p.getZ(), 12, 4, 0.2, 4, 0.01);
                }
            }
        }
    }

    /** Opens one pod whose sleeper is due, the nearest first, while there is room for more of them out. */
    private void wakeOne(ServerLevel server, ShelterPhase phase) {
        BlockPos next = null;
        for (BlockPos p : pods()) {
            if (server.getBlockEntity(p) instanceof PodEntity pod && pod.occupant().isPresent()
                    && phase.up(SilurianData.caste(pod.occupant().get()).wakes())) {
                next = p;
                break;
            }
        }
        if (next == null) {
            return;
        }
        int out = server.getEntitiesOfClass(Silurian.class, bounds().inflate(24),
                s -> worldPosition.equals(s.homePos()) && s.isAlive()).size();
        if (out < SilurianData.settings().noise().maxOut() && server.getBlockEntity(next) instanceof PodEntity pod) {
            pod.wake(server, worldPosition);
        }
    }

    // ---- the ground takes people

    private void snare(ServerLevel server) {
        SilurianSettings.Snare s = SilurianData.settings().snare();
        if (cells().isEmpty()) {
            return;
        }
        List<ServerPlayer> above = server.getPlayers(p -> !p.isSpectator() && p.onGround() && !p.isPassenger()
                && p.getY() - worldPosition.getY() >= s.depth()
                && Math.abs(p.getX() - worldPosition.getX()) <= REACH && Math.abs(p.getZ() - worldPosition.getZ()) <= REACH
                && now() - taken.getOrDefault(p.getUUID(), Long.MIN_VALUE / 2) >= s.respite()
                && !com.porcupinestudios.tardisrb.progression.Overrides.creative(Optional.of(p))
                && !treaty(p) && standing(p) < SilurianData.settings().trust().safe()
                && server.getBlockState(p.getBlockPosBelowThatAffectsMyMovement()).is(EarthSnare.GROUND));
        if (above.isEmpty() || server.random.nextFloat() >= s.chance()) {
            return;
        }
        take(server, above.get(server.random.nextInt(above.size())));
    }

    /** Opens the ground under somebody. */
    EarthSnare take(ServerLevel server, net.minecraft.world.entity.LivingEntity victim) {
        taken.put(victim.getUUID(), now());
        EarthSnare snare = new EarthSnare(server, victim, worldPosition);
        server.addFreshEntity(snare);
        return snare;
    }

    /** A free place in the cells, else beside the core. */
    BlockPos cell(ServerLevel server) {
        List<BlockPos> free = cells().stream().filter(p -> server.getEntitiesOfClass(Player.class, new AABB(p).inflate(1)).isEmpty())
                .toList();
        List<BlockPos> from = free.isEmpty() ? cells() : free;
        return from.isEmpty() ? worldPosition.above() : from.get(server.random.nextInt(from.size()));
    }

    // ---- prisoners brought home

    private void prisoners(ServerLevel server) {
        for (Silurian s : server.getEntitiesOfClass(Silurian.class, new AABB(worldPosition).inflate(12), Silurian::ransom)) {
            s.captor().map(server::getPlayerByUUID).ifPresent(p -> {
                change(p, SilurianData.settings().trust().prisoner());
                p.displayClientMessage(Component.translatable("tardis_rb.silurian.prisoner_home", standing(p)), false);
                s.broughtHome(worldPosition);
            });
        }
    }

    // ---- saving

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("dataVersion", 1);
        tag.putFloat("noise", noise.value());
        tag.putLong("noise_tick", noise.tick());
        tag.putBoolean("awake", awake);
        tag.putLong("sleep_until", sleepUntil);
        CompoundTag all = new CompoundTag();
        relations.forEach((id, r) -> all.put(id.toString(), r.save()));
        tag.put("relations", all);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        noise = new Noise(tag.getFloat("noise"), tag.getLong("noise_tick"));
        awake = tag.getBoolean("awake");
        sleepUntil = tag.getLong("sleep_until");
        relations.clear();
        CompoundTag all = tag.getCompound("relations");
        for (String key : all.getAllKeys()) {
            relations.put(UUID.fromString(key), Relation.load(all.getCompound(key)));
        }
    }
}
