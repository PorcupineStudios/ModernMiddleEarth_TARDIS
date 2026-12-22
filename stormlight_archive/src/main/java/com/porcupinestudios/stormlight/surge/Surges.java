package com.porcupinestudios.stormlight.surge;

import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The Surges as the server runs them (docs/plans/radiant-ideals.md, "Surges: one system each, layered per order"). A
 * player's bond says which they hold ({@link SurgeUser}); {@link SurgeData} gives the numbers; a key press comes here
 * ({@link #key}) and goes to the one class that does that Surge. Player docs: {@code stormlight_archive/docs/surges.md}.
 */
public final class Surges {
    /** Blocks no Surge changes (bedrock, portals...). */
    public static final TagKey<Block> IMMUNE = TagKey.create(Registries.BLOCK, StormlightArchive.id("surge_immune"));

    private static final Map<UUID, SurgeState> STATES = new HashMap<>();

    private Surges() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(SurgeNet::register);
        Illumination.register(modBus);
        Soulcasting.register(modBus);
        SurgeFields.register();
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new SurgeData()));
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer sp) {
                tick(sp);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp) {
                stop(sp, state(sp));
                STATES.remove(sp.getUUID());
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp) {
                stop(sp, state(sp));
            }
        });
        // a new body (respawn, another world): its client starts from nothing
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> anew(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> anew(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> anew(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking e) -> {
            if (e.getEntity() instanceof ServerPlayer watcher && e.getTarget() instanceof ServerPlayer seen) {
                SurgeState s = STATES.get(seen.getUUID());
                if (s != null && s.moving()) {
                    SurgeNet.send(watcher, active(seen, s));
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> STATES.clear());
    }

    private static void anew(Entity e) {
        if (e instanceof ServerPlayer sp) {
            SurgeState s = state(sp);
            stop(sp, s);
            s.generation = -1;
            SurgeFields.sendAll(sp);
        }
    }

    static SurgeState state(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), u -> new SurgeState());
    }

    /** One tick of a player's Surges. */
    static void tick(ServerPlayer player) {
        SurgeState s = state(player);
        if (player.tickCount % 10 == 0 || s.generation != SurgeData.generation()) {
            refresh(player, s);
        }
        if (s.slots.isEmpty()) {
            return;
        }
        Gravitation.tick(player, s);
        Abrasion.tick(player, s);
        Illumination.tick(player, s);
        Soulcasting.tick(player, s);
        SurgeState.Slot slot = s.slot(s.holding);
        if (slot != null) {
            hold(player, s, slot, s.mode(slot));
            s.heldTicks++;
        }
        Division.cool(player, s);
    }

    /** Reads the bond again: which Surges, at which tier. */
    static void refresh(ServerPlayer player, SurgeState s) {
        List<SurgeState.Slot> now = new ArrayList<>();
        for (Surge surge : Surge.values()) {
            SurgeUser.access(player, surge).ifPresent(a -> {
                SurgeTier tier = SurgeData.tier(surge, a);
                List<String> modes = tier.modes();
                if (!modes.isEmpty()) {
                    now.add(new SurgeState.Slot(surge, tier, modes));
                }
            });
        }
        if (s.generation == SurgeData.generation() && now.equals(s.slots)) {
            return;
        }
        s.generation = SurgeData.generation();
        s.slots = List.copyOf(now);
        s.holding = -1;
        if (s.lash != null && s.tier(Surge.GRAVITATION) == null) {
            Gravitation.release(player, s);
        }
        if (s.sliding && s.tier(Surge.ABRASION) == null) {
            Abrasion.stop(player, s);
        }
        SurgeTier light = s.tier(Surge.ILLUMINATION);
        if (s.sight && (light == null || !light.modes().contains("sight"))) {
            Illumination.setSight(player, s, false);
        }
        if (s.disguise != null && (light == null || !light.modes().contains("disguise"))) {
            Illumination.undisguise(player, s);
        }
        sendLoadout(player, s);
    }

    private static void sendLoadout(ServerPlayer player, SurgeState s) {
        SurgeNet.send(player, new SurgeNet.Loadout(s.slots.stream()
                .map(l -> new SurgeNet.Entry(l.surge(), s.mode(l), l.tier().toString())).toList()));
    }

    /** A Surge key went down or up. */
    static void key(ServerPlayer player, int index, boolean down) {
        SurgeState s = state(player);
        if (index == SurgeNet.Use.STOP) {
            stop(player, s);
            Illumination.dispel(player, s);
            return;
        }
        SurgeState.Slot slot = s.slot(index);
        if (slot == null || player.isSpectator() || !player.isAlive()) {
            return;
        }
        if (!down) {
            if (s.holding == index) {
                letGo(s);
            }
            return;
        }
        letGo(s);
        press(player, s, slot, s.mode(slot));
        s.holding = index;
    }

    /** Uses a Surge in a mode once, as its key does (commands and tests); whether anything happened. */
    static boolean press(ServerPlayer player, SurgeState s, SurgeState.Slot slot, String mode) {
        SurgeTier t = slot.tier();
        return switch (slot.surge()) {
            case ADHESION -> Adhesion.stick(player, t);
            case GRAVITATION -> mode.equals("pull") ? Gravitation.pull(player, t) : Gravitation.lash(player, s, t);
            case ABRASION -> mode.equals("slick") ? Abrasion.slick(player, t) : Abrasion.toggle(player, s, t);
            case PROGRESSION -> mode.equals("grow") && Progression.grow(player, t);
            case ILLUMINATION -> Illumination.use(player, s, t, mode);
            case TRANSFORMATION -> Soulcasting.begin(player, s, t, mode, s.slots.indexOf(slot));
            case DIVISION -> false; // held
        };
    }

    private static void hold(ServerPlayer player, SurgeState s, SurgeState.Slot slot, String mode) {
        if (slot.surge() == Surge.DIVISION) {
            if (mode.equals("smelt")) {
                Division.smelt(player, s, slot.tier());
            } else {
                Division.unmake(player, s, slot.tier());
            }
        } else if (slot.surge() == Surge.PROGRESSION && mode.equals("heal")) {
            Progression.heal(player, s, slot.tier());
        }
    }

    private static void letGo(SurgeState s) {
        s.holding = -1;
        s.heldTicks = 0;
        s.unmaking = null;
        s.unmakeTicks = 0;
    }

    static void cycle(ServerPlayer player, int index, int by) {
        SurgeState s = state(player);
        SurgeState.Slot slot = s.slot(index);
        if (slot != null) {
            letGo(s);
            s.mode.put(slot.surge(), Math.floorMod(s.mode.getOrDefault(slot.surge(), 0) + Integer.signum(by),
                    slot.modes().size()));
            sendLoadout(player, s);
        }
    }

    /** Lets every running Surge go. */
    static void stop(ServerPlayer player, SurgeState s) {
        letGo(s);
        s.casting = null;
        Illumination.setSight(player, s, false);
        Illumination.undisguise(player, s);
        Gravitation.release(player, s);
        Abrasion.stop(player, s);
    }

    private static SurgeNet.Active active(ServerPlayer player, SurgeState s) {
        return new SurgeNet.Active(player.getId(), s.lash == null ? Vec3.ZERO : s.lash, s.lash == null ? 0 : s.lashings,
                s.sliding, s.sight);
    }

    /** Tells the player, and all who see them, how they move now. */
    static void sendActive(ServerPlayer player, SurgeState s) {
        SurgeNet.Active a = active(player, s);
        SurgeNet.send(player, a);
        for (ServerPlayer p : player.serverLevel().players()) {
            if (p != player && p.distanceToSqr(player) < 128 * 128) {
                SurgeNet.send(p, a);
            }
        }
    }

    // ---- shared by the Surges

    /** Pays, or says there is too little Stormlight. */
    static boolean pay(ServerPlayer player, double cost) {
        if (SurgeUser.spend(player, cost)) {
            return true;
        }
        say(player, "no_stormlight");
        return false;
    }

    static void say(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("surge.stormlight_archive." + key, args)
                .withStyle(ChatFormatting.AQUA), true);
    }

    /** What a player looks at within reach: a creature (or its part) before the block behind it. */
    static HitResult aim(ServerPlayer player, double range, Predicate<Entity> who) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(player.level(), player, eye, stop,
                player.getBoundingBox().expandTowards(stop.subtract(eye)).inflate(1), who, 0.1f);
        return entity != null ? entity : block;
    }

    static final Predicate<Entity> CREATURES = e -> !e.isSpectator() && e.isPickable() && e.isAlive();

    /** Whether someone is on a Radiant's side: themselves, their team, their animals. */
    static boolean ally(ServerPlayer radiant, Entity e) {
        return e == radiant || e.isAlliedTo(radiant) || e instanceof OwnableEntity o && radiant.getUUID().equals(o.getOwnerUUID());
    }

    /**
     * Whether a player's Surge may change this block; asks protection mods as breaking it would. The bond's own
     * listeners hear of what was destroyed by the same event.
     */
    static boolean mayChange(ServerPlayer player, BlockPos pos, BlockState state) {
        ServerLevel level = player.serverLevel();
        return !state.isAir() && !state.is(IMMUNE) && state.getDestroySpeed(level, pos) >= 0 && player.mayBuild()
                && level.mayInteract(player, pos)
                && !CommonHooks.fireBlockBreak(level, player.gameMode.getGameModeForPlayer(), player, pos, state).isCanceled();
    }

    static DamageSource damage(ServerLevel level, String type, Entity by) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(
                ResourceKey.create(Registries.DAMAGE_TYPE, StormlightArchive.id(type))), by);
    }

}
