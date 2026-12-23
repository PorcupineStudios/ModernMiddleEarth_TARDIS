package com.porcupinestudios.tardisrb.creature.sontaran.vat;

import com.porcupinestudios.tardisrb.creature.sontaran.Barks;
import com.porcupinestudios.tardisrb.creature.sontaran.Mustering;
import com.porcupinestudios.tardisrb.creature.sontaran.Rank;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontarans;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.BatonItem;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a vat grows and for whom. Growth is worked out from when it began, so it goes on while nobody is near. With no
 * owner it is the Empire's: it feeds itself and sends out soldiers until its batch is spent or someone breaks it, or
 * takes it over with a swagger stick once no Sontaran guards it.
 */
public final class CloneVatBlockEntity extends BlockEntity {
    private static final double GUARDED = 16;

    @Nullable
    private UUID owner;
    /** The template chosen (a file's id). */
    @Nullable
    private ResourceLocation template;
    private int paste;
    private int cells;
    private int batch;
    /** The rank in the tank now; null = the vat is idle. */
    @Nullable
    private ResourceLocation growing;
    /** When it began, game time. */
    private long began;
    private int takes;
    private String look = "trooper";

    public CloneVatBlockEntity(BlockPos pos, BlockState state) {
        super(Sontarans.VAT_BE.get(), pos, state);
    }

    public void setOwner(@Nullable UUID owner) {
        this.owner = owner;
        changed();
    }

    /** Makes it the Empire's, good for this many soldiers. */
    public void enlist(int batch) {
        this.owner = null;
        this.batch = batch;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // ---------------------------------------------------------------- growing

    /** How far the clone is, 0 to 1; negative when there is none. */
    public float growth(float partial) {
        return growing == null || level == null || takes <= 0 ? -1
                : Mth.clamp((level.getGameTime() - began + partial) / takes, 0, 1);
    }

    public String look() {
        return look;
    }

    static void tick(Level level, BlockPos pos, BlockState state, CloneVatBlockEntity vat) {
        if (!(level instanceof ServerLevel server) || level.getGameTime() % 10 != 0) {
            return;
        }
        if (vat.growing == null) {
            if (vat.owner == null && vat.batch > 0) {
                SontaranData.randomRank(server.random).ifPresent(rank -> {
                    vat.batch--;
                    vat.begin(rank, SontaranData.settings().vat().empireTicks());
                });
            } else {
                vat.beginIfFed();
            }
        } else if (vat.growth(0) >= 1) {
            vat.hatch(server);
        }
    }

    private void begin(ResourceLocation rank, int ticks) {
        growing = rank;
        look = SontaranData.rank(rank).map(Rank::look).orElse("trooper");
        began = level.getGameTime();
        takes = ticks;
        level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1f, 0.6f);
        changed();
    }

    private void beginIfFed() {
        CloneTemplate t = template == null ? null : SontaranData.clones().get(template);
        if (t != null && owner != null && paste >= t.paste() && cells >= t.cells()) {
            paste -= t.paste();
            cells -= t.cells();
            begin(t.rank(), t.ticks());
        }
    }

    private void hatch(ServerLevel server) {
        if (SontaranData.rank(growing).isEmpty()) { // its rank's file is gone
            growing = null;
            changed();
            return;
        }
        if (owner != null && loyal(server, owner) >= SontaranData.settings().vat().mostLoyal()) {
            return; // it waits in the tank until there is a place for it
        }
        var facing = getBlockState().getValue(CloneVatBlock.FACING);
        Vec3 out = Vec3.atBottomCenterOf(worldPosition.relative(facing));
        if (!server.noCollision(Sontarans.SONTARAN.get().getSpawnAABB(out.x, out.y, out.z).deflate(0.01))) {
            return; // something stands in the way
        }
        // the Empire's hatch into one squad per vat, worked out from where it stands
        UUID squad = new UUID(0x536F6E746172L, worldPosition.asLong());
        Sontaran made = Mustering.soldier(server, out, growing, squad);
        if (made == null) {
            return;
        }
        growing = null;
        made.setYRot(facing.toYRot());
        made.yHeadRot = made.yBodyRot = facing.toYRot();
        made.setPersistenceRequired();
        if (owner != null) {
            made.setOwner(owner);
        }
        made.gesture(Sontaran.Gesture.SALUTE, 60);
        Barks.say(made, owner != null ? "hatched_loyal" : "hatched");
        server.sendParticles(ParticleTypes.CLOUD, out.x, out.y + 0.6, out.z, 20, 0.3, 0.5, 0.3, 0.03);
        server.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8f, 0.7f);
        changed();
    }

    /** Soldiers of a player's that are loaded, in every world. */
    private static int loyal(ServerLevel server, UUID owner) {
        int n = 0;
        for (ServerLevel level : server.getServer().getAllLevels()) {
            n += level.getEntities(Sontarans.SONTARAN.get(), s -> owner.equals(s.ownerId())).size();
        }
        return n;
    }

    // ---------------------------------------------------------------- what players do

    /** An item used on it; false when it means nothing to a vat. */
    boolean use(Player player, ItemStack stack) {
        if (stack.getItem() instanceof BatonItem && owner == null) {
            takeOver(player);
            return true;
        }
        if (owner == null) {
            player.displayClientMessage(Component.translatable("tardis_rb.sontaran.vat.empire"), true);
            return true;
        }
        var rules = SontaranData.settings().vat();
        if (stack.is(Sontarans.PASTE.get())) {
            paste += fill(player, stack, rules.mostPaste() - paste);
        } else if (stack.is(Sontarans.CELL.get())) {
            cells += fill(player, stack, rules.mostCells() - cells);
        } else {
            var found = SontaranData.clones().entrySet().stream().filter(e -> e.getValue().pattern().test(stack))
                    .min(java.util.Map.Entry.comparingByKey());
            if (found.isEmpty()) {
                return false;
            }
            template = found.get().getKey();
            level.playSound(null, worldPosition, SoundEvents.COMPARATOR_CLICK, SoundSource.BLOCKS, 0.8f, 1.2f);
        }
        beginIfIdle();
        changed();
        player.displayClientMessage(status(), true);
        return true;
    }

    private void beginIfIdle() {
        if (growing == null) {
            beginIfFed();
        }
    }

    private int fill(Player player, ItemStack stack, int room) {
        int n = Math.min(room, player.isSecondaryUseActive() ? 1 : stack.getCount());
        if (n > 0) {
            stack.consume(n, player);
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1f, 0.8f);
        }
        return Math.max(0, n);
    }

    private void takeOver(Player player) {
        boolean guarded = !player.isCreative() && !level.getEntitiesOfClass(Sontaran.class,
                new AABB(worldPosition).inflate(GUARDED), s -> s.ownerId() == null && s.isAlive() && !s.isStunned())
                .isEmpty();
        if (guarded) {
            player.displayClientMessage(Component.translatable("tardis_rb.sontaran.vat.guarded"), true);
            return;
        }
        batch = 0;
        setOwner(player.getUUID()); // whatever is growing now wakes up yours
        level.playSound(null, worldPosition, Sontarans.RELOAD.get(), SoundSource.BLOCKS, 1f, 0.8f);
        player.displayClientMessage(Component.translatable("tardis_rb.sontaran.vat.taken"), true);
    }

    /** One line on how it is. */
    public Component status() {
        if (growing != null) {
            Component rank = rankName(growing);
            float g = growth(0);
            return g >= 1 ? Component.translatable("tardis_rb.sontaran.vat.waiting", rank)
                    : Component.translatable("tardis_rb.sontaran.vat.growing", rank, (int) (g * 100),
                            Mth.ceil((1 - g) * takes / 20f));
        }
        if (owner == null) {
            return Component.translatable("tardis_rb.sontaran.vat.empire");
        }
        CloneTemplate t = template == null ? null : SontaranData.clones().get(template);
        return t == null ? Component.translatable("tardis_rb.sontaran.vat.choose")
                : Component.translatable("tardis_rb.sontaran.vat.needs", rankName(t.rank()), paste, t.paste(), cells,
                        t.cells());
    }

    private static Component rankName(ResourceLocation rank) {
        return Component.translatable(rank.getNamespace() + ".sontaran.rank_name." + rank.getPath());
    }

    /** Broken: what was fed to it comes back out, the clone in it doesn't. */
    void spill() {
        if (level instanceof ServerLevel server) {
            for (ItemStack s : List.of(new ItemStack(Sontarans.PASTE.get(), paste), new ItemStack(Sontarans.CELL.get(),
                    cells))) {
                if (!s.isEmpty()) {
                    Block.popResource(server, worldPosition, s);
                }
            }
            server.sendParticles(ParticleTypes.ITEM_SLIME, worldPosition.getX() + 0.5, worldPosition.getY() + 1,
                    worldPosition.getZ() + 0.5, 60, 0.4, 0.7, 0.4, 0.1);
        }
    }

    // ---------------------------------------------------------------- saving and syncing

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) {
            tag.putUUID("owner", owner);
        }
        if (template != null) {
            tag.putString("template", template.toString());
        }
        if (growing != null) {
            tag.putString("growing", growing.toString());
        }
        tag.putInt("paste", paste);
        tag.putInt("cells", cells);
        tag.putInt("batch", batch);
        tag.putLong("began", began);
        tag.putInt("takes", takes);
        tag.putString("look", look);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        template = tag.contains("template") ? ResourceLocation.tryParse(tag.getString("template")) : null;
        growing = tag.contains("growing") ? ResourceLocation.tryParse(tag.getString("growing")) : null;
        paste = tag.getInt("paste");
        cells = tag.getInt("cells");
        batch = tag.getInt("batch");
        began = tag.getLong("began");
        takes = tag.getInt("takes");
        look = tag.contains("look") ? tag.getString("look") : "trooper";
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
