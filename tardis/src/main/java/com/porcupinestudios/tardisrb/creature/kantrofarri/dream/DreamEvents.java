package com.porcupinestudios.tardisrb.creature.kantrofarri.dream;

import com.porcupinestudios.tardisrb.creature.kantrofarri.Kantrofarri;
import com.porcupinestudios.tardisrb.creature.kantrofarri.Sleeper;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** What dreamers do, told to {@link Dreams}: above all, how each kind of {@link Tells tell} is noticed. */
public final class DreamEvents {
    /** The server tick a command last ran in: a command's teleport may leave a dream, nothing else's may. */
    private static int commandAt = -1;

    private DreamEvents() {}

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ServerTickEvent.Post e) -> Dreams.get(e.getServer()).tick(e.getServer()));
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                Dreams.get(p.server).loggedIn(p);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                Dreams.get(p.server).loggedOut(p);
            }
        });
        bus.addListener((CommandEvent e) -> commandAt = e.getParseResults().getContext().getSource().getServer()
                .getTickCount());
        // a dream is not a way to anywhere: portals and other mods' travel don't work in it
        bus.addListener((EntityTravelToDimensionEvent e) -> {
            if (e.getEntity().level() instanceof ServerLevel l) {
                Dreams dreams = Dreams.get(l.getServer());
                boolean from = l.dimension().equals(Dreams.DIMENSION);
                if (!dreams.moving() && (from && commandAt != l.getServer().getTickCount() || e.getDimension().equals(Dreams.DIMENSION)
                        && !(e.getEntity() instanceof ServerPlayer))) {
                    e.setCanceled(true);
                }
            }
        });
        bus.addListener((EntityJoinLevelEvent e) -> {
            if (e.getLevel() instanceof ServerLevel l && l.dimension().equals(Dreams.DIMENSION)
                    && !(e.getEntity() instanceof Player)
                    && !Dreams.get(l.getServer()).belongs(e.getEntity(), e.loadedFromDisk())) {
                e.setCanceled(true);
            }
        });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && e.getFrom().equals(Dreams.DIMENSION)) {
                Dreams dreams = Dreams.get(p.server);
                if (!dreams.moving()) {
                    dreams.leftBy(p);
                }
            }
        });
        bus.addListener(EventPriority.HIGHEST, (LivingIncomingDamageEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                Dreams dreams = Dreams.get(p.server);
                if (dreams.between(p)) {
                    e.setCanceled(true);
                } else {
                    dreams.struck(p);
                }
            }
        });
        bus.addListener(EventPriority.HIGHEST, (LivingDeathEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.level().dimension().equals(Dreams.DIMENSION)
                    && Dreams.get(p.server).dreamer(p.getUUID()).isPresent()) {
                e.setCanceled(true);
                Dreams.get(p.server).diedInDream(p);
            }
        });
        bus.addListener(EventPriority.LOWEST, (BlockEvent.EntityPlaceEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && dreaming(p)) {
                Dreams.get(p.server).worked(p);
            }
        });
        bus.addListener(EventPriority.LOWEST, (BlockEvent.BreakEvent e) -> {
            if (e.getPlayer() instanceof ServerPlayer p && dreaming(p)) {
                Dreams.get(p.server).worked(p);
            }
        });
        bus.addListener(EventPriority.HIGHEST, DreamEvents::block);
        bus.addListener(EventPriority.HIGHEST, DreamEvents::entity);
    }

    private static boolean dreaming(Player player) {
        return player instanceof ServerPlayer p && p.level().dimension().equals(Dreams.DIMENSION)
                && Dreams.get(p.server).dreamer(p.getUUID()).isPresent();
    }

    private static void block(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND || !dreaming(e.getEntity())) {
            return;
        }
        ServerPlayer p = (ServerPlayer) e.getEntity();
        BlockState s = e.getLevel().getBlockState(e.getPos());
        if (s.getBlock() instanceof SignBlock) {
            Dreams.get(p.server).notice(p, Tells.Type.LONG_STORY);
        } else if (e.getLevel().getBlockEntity(e.getPos()) instanceof Container && !p.isShiftKeyDown()) {
            Dreams.get(p.server).notice(p, Tells.Type.TANGERINES);
        }
    }

    /** Whoever you ask, it's a long story. */
    private static void entity(PlayerInteractEvent.EntityInteract e) {
        if (e.getHand() == InteractionHand.MAIN_HAND && dreaming(e.getEntity())
                && e.getTarget() instanceof LivingEntity && !(e.getTarget() instanceof Sleeper)
                && e.getTarget() instanceof net.minecraft.world.entity.npc.Npc) {
            ServerPlayer p = (ServerPlayer) e.getEntity();
            p.displayClientMessage(Component.translatable("tardis_rb.dream.says", e.getTarget().getName(),
                    Component.translatable("tardis_rb.dream.long_story")), false);
            Dreams.get(p.server).notice(p, Tells.Type.LONG_STORY);
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /**
     * A player looks hard at something: a block, or the sky. Awake, everything is as it should be. In a dream, a block
     * is compared with the real one: one that was changed gives the dream away, and one that is right shakes their
     * doubts, so doubting everything gets nowhere.
     */
    public static void doubt(ServerPlayer p, Optional<BlockPos> at) {
        Dreams dreams = Dreams.get(p.server);
        if (!dreams.wary(p) && !p.getInventory().contains(s -> s.is(Kantrofarri.MANUAL.get()))) {
            return; // just someone with an empty hand
        }
        if (dreams.between(p) || at.isPresent() && !p.canInteractWithBlock(at.get(), 2)) {
            return;
        }
        Optional<Dream> dream = dreams.dreamOf(p.getUUID());
        Optional<Tells.Type> wrong = dream.flatMap(d -> at.isPresent() ? wrongBlock(p, d, at.get()) : p.getXRot() < -15
                && p.level().canSeeSky(p.blockPosition().above()) ? Optional.of(Tells.Type.STOPPED_SUN)
                        : Optional.empty());
        if (wrong.isEmpty() || !dreams.notice(p, wrong.get())) {
            p.displayClientMessage(Component.translatable("tardis_rb.dream.looks_right"), true);
            if (wrong.isEmpty()) {
                dreams.wrongDoubt(p);
            }
        }
    }

    /** What is wrong with a dreamt block, set against the real place. */
    private static Optional<Tells.Type> wrongBlock(ServerPlayer p, Dream d, BlockPos at) {
        ServerLevel real = p.server.getLevel(d.source());
        BlockState here = p.level().getBlockState(at);
        if (real == null || here.isAir()) {
            return Optional.empty();
        }
        Block was = real.getBlockState(d.out(at)).getBlock();
        if (Tells.of(d).anyMatch(t -> t.type() == Tells.Type.SWAP && t.swaps().get(was) == here.getBlock())) {
            return Optional.of(Tells.Type.SWAP);
        }
        // the wrong way round: what stands at this very spot, awake, is something else
        BlockPos same = at.subtract(d.shift());
        return d.mirrored() && !real.getBlockState(same).is(was) ? Optional.of(Tells.Type.MIRROR) : Optional.empty();
    }

    /** For {@code ManualItem}: a page's word, and whether the player has now seen it change. */
    public static int page(ServerPlayer p, int awake) {
        Dreams dreams = Dreams.get(p.server);
        Optional<Dreamer> d = dreams.dreamer(p.getUUID());
        if (d.isEmpty()) {
            return awake;
        }
        int word = p.getRandom().nextInt(1 << 20);
        if (d.get().page++ >= 1) {
            dreams.notice(p, Tells.Type.MANUAL);
        }
        return word;
    }
}
