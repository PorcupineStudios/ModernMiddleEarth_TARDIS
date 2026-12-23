package com.porcupinestudios.tardisrb.creature.zygon;

import com.porcupinestudios.ringbearer.api.disguise.Disguise;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.ringbearer.api.people.Hold;
import com.porcupinestudios.ringbearer.api.people.People;
import com.porcupinestudios.ringbearer.api.people.Person;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Who is in a pod: their whole saved self, so they come out as they went in, or for a colonist, whose self their colony
 * keeps, only who they are ({@link People}); and their look for the client to draw.
 * The server-wide list of who is in which pod ({@link ZygonWorld}) is kept in step here.
 */
public class SpecimenPodBlockEntity extends BlockEntity {
    /** Saved data larger than this isn't written into a chunk; the creature stays out. */
    private static final int MAX_BYTES = 256 * 1024;

    @Nullable
    private CompoundTag occupant;
    /** Set instead of {@link #occupant} for somebody whose life is kept elsewhere. */
    @Nullable
    private UUID person;
    /** A ship's sleeper who hasn't been made up yet ({@link #awaitStranger}). */
    private boolean awaiting;
    private Disguise look = Disguise.NONE;
    /** Client: the drawn occupant, made from {@link #look} when first needed. */
    @Nullable
    public Object drawn;

    public SpecimenPodBlockEntity(BlockPos pos, BlockState state) {
        super(Zygons.POD_BE.get(), pos, state);
    }

    public boolean isEmpty() {
        return occupant == null && person == null && !awaiting && look.isNone();
    }

    public Disguise look() {
        return look;
    }

    public Optional<UUID> occupantId() {
        if (person != null) {
            return Optional.of(person);
        }
        return occupant != null && occupant.hasUUID(Entity.UUID_TAG) ? Optional.of(occupant.getUUID(Entity.UUID_TAG))
                : Optional.empty();
    }

    Component occupantName() {
        return look.name().orElseGet(() -> EntityType.byString(look.type().toString())
                .map(EntityType::getDescription).orElse(Component.empty()));
    }

    /** A print of whoever is in here, linked and fresh. */
    public Optional<BodyPrint> print(ServerLevel level) {
        return occupantId().map(id -> new BodyPrint(look, id, ZygonWorld.now(level.getServer()), true));
    }

    /**
     * Puts {@code who} in. False if it is taken, or they can't be saved.
     *
     * @param replaced somebody is about to go about as them, so their people don't know they are gone
     */
    public boolean seal(LivingEntity who, boolean replaced) {
        if (!isEmpty() || who instanceof Player || !who.isAlive() || !(level instanceof ServerLevel server)) {
            return false;
        }
        who.stopRiding();
        who.ejectPassengers();
        who.removeEffect(Zygons.VENOM);
        Optional<Person> known = People.of(who);
        if (known.isPresent() ? !keep(server, who, known.get().id(), replaced) : !store(who)) {
            return false;
        }
        who.discard();
        onLoad();
        changed();
        server.playSound(null, worldPosition, Zygons.POD_SEAL.get(), SoundSource.BLOCKS, 1, 1);
        return true;
    }

    /** Keeps somebody who has a life elsewhere: that life waits for them. */
    private boolean keep(ServerLevel level, LivingEntity who, UUID id, boolean replaced) {
        Optional<Disguise> shown = Disguises.of(who);
        if (shown.isEmpty() || !People.hold(level.getServer(), id, new Hold("zygon.held", replaced))) {
            return false;
        }
        person = id;
        look = shown.get();
        setChanged();
        return true;
    }

    /**
     * Whoever has been asleep here since before the world was young: made up on the server thread once the pod is in the
     * world, since world generation can't ask who lives around here.
     */
    void awaitStranger() {
        awaiting = true;
        setChanged();
        onLoad();
    }

    private void fillStranger() {
        if (!awaiting || isRemoved() || !(level instanceof ServerLevel server)) {
            return;
        }
        LivingEntity who = People.stranger(server, worldPosition, server.random).orElseGet(() ->
                People.exist() ? null : EntityType.VILLAGER.create(server));
        awaiting = false;
        if (who != null) {
            who.moveTo(worldPosition, 0, 0);
            store(who);
        }
        onLoad();
        changed();
    }

    /** Keeps {@code who}'s saved self and look; world generation calls this with somebody who was never in the world. */
    boolean store(LivingEntity who) {
        CompoundTag saved = new CompoundTag();
        Optional<Disguise> shown = Disguises.of(who);
        if (shown.isEmpty() || !who.saveAsPassenger(saved) || saved.sizeInBytes() > MAX_BYTES) {
            return false;
        }
        occupant = saved;
        look = shown.get();
        setChanged();
        return true;
    }

    /**
     * Lets them out in front of the pod. Colonists go home, a stranger asks to live with {@code rescuer}'s people, and
     * villagers think well of them.
     */
    public void release(ServerLevel level, @Nullable Player rescuer) {
        awaiting = false;
        if (occupant == null && person == null) {
            return;
        }
        occupantId().ifPresent(id -> ZygonWorld.get(level.getServer()).freed(id, here(level)));
        CompoundTag saved = occupant;
        UUID known = person;
        occupant = null;
        person = null;
        look = Disguise.NONE;
        if (known != null) {
            People.giveBack(level, known, exit(level).getBottomCenter(), facing().toYRot(), rescuer != null);
        } else {
            comeOut(level, saved, rescuer);
        }
        level.playSound(null, worldPosition, Zygons.POD_OPEN.get(), SoundSource.BLOCKS, 1, 1);
        changed();
    }

    private void comeOut(ServerLevel level, CompoundTag saved, @Nullable Player rescuer) {
        Entity out = EntityType.loadEntityRecursive(saved, level, e -> {
            BlockPos at = exit(level);
            e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, facing().toYRot(), 0);
            e.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            return e;
        });
        if (out == null || !level.tryAddFreshEntityWithPassengers(out)) {
            TardisRB.LOG.error("A Zygon pod at {} could not let its occupant out: {}", worldPosition, saved);
        } else if (out instanceof Villager villager && rescuer != null) {
            villager.getGossips().add(rescuer.getUUID(), GossipType.MAJOR_POSITIVE, 20);
            villager.getGossips().add(rescuer.getUUID(), GossipType.MINOR_POSITIVE, 25);
            level.broadcastEntityEvent(villager, (byte) 14);
        } else if (out instanceof LivingEntity living && rescuer != null && People.settle(level, living, rescuer)) {
            rescuer.displayClientMessage(Component.translatable("zygon.pod.settles", living.getDisplayName()), true);
        }
    }

    private Direction facing() {
        return getBlockState().hasProperty(SpecimenPodBlock.FACING)
                ? getBlockState().getValue(SpecimenPodBlock.FACING) : Direction.NORTH;
    }

    /** In front of the pod, else beside it, else on the spot. */
    private BlockPos exit(ServerLevel level) {
        Direction front = facing();
        for (Direction d : new Direction[] {front, front.getClockWise(), front.getCounterClockWise(),
                front.getOpposite()}) {
            BlockPos p = worldPosition.relative(d);
            if (level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                    && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) {
                return p;
            }
        }
        return worldPosition;
    }

    private GlobalPos here(ServerLevel level) {
        return GlobalPos.of(level.dimension(), worldPosition);
    }

    /** Tells the server-wide list; pods made by world generation, or moved with their chunk, get on it this way. */
    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            occupantId().ifPresent(id -> ZygonWorld.get(server.getServer()).sealed(id, here(server)));
            if (awaiting) { // not while the chunk is still loading
                server.getServer().tell(new TickTask(server.getServer().getTickCount(), this::fillStranger));
            }
        }
    }

    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // ---- saving, and what the client gets (the look only)

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (occupant != null) {
            tag.put("Occupant", occupant);
        }
        if (person != null) {
            tag.putUUID("Person", person);
        }
        if (awaiting) {
            tag.putBoolean("AwaitsStranger", true);
        }
        saveLook(tag, registries);
    }

    private void saveLook(CompoundTag tag, HolderLookup.Provider registries) {
        if (!look.isNone()) {
            Disguise.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), look)
                    .resultOrPartial(TardisRB.LOG::error).ifPresent(t -> tag.put("Look", t));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        occupant = tag.contains("Occupant", Tag.TAG_COMPOUND) ? tag.getCompound("Occupant") : null;
        person = tag.hasUUID("Person") ? tag.getUUID("Person") : null;
        awaiting = tag.getBoolean("AwaitsStranger");
        look = tag.contains("Look") ? Disguise.CODEC
                .parse(registries.createSerializationContext(NbtOps.INSTANCE), tag.get("Look"))
                .resultOrPartial(TardisRB.LOG::error).orElse(Disguise.NONE) : Disguise.NONE;
        drawn = null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveLook(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
