package com.porcupinestudios.ringbearer.api.client.disguise;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.disguise.Disguise;
import com.porcupinestudios.ringbearer.api.disguise.DisguiseVoice;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.ringbearer.api.disguise.Puppets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Draws disguised creatures: the puppet of what they show takes their place in the entity renderer, moving as they
 * move, so any mod's creature is drawn by its own renderer. A change is drawn by the disguise's {@link DisguiseStyle}.
 */
public final class DisguiseRendering {
    private static final Map<ResourceLocation, DisguiseStyle> STYLES = new HashMap<>();
    private static final Map<LivingEntity, Change> SEEN = new WeakHashMap<>();
    private static final List<Predicate<LivingEntity>> HIDDEN = new ArrayList<>();
    /** The wearer whose own body is being drawn on purpose, so the mixin lets it through. */
    @Nullable
    private static LivingEntity bare;

    /** What a wearer showed last tick and what it is changing from. */
    private static final class Change {
        Disguise now = Disguise.NONE;
        Disguise from = Disguise.NONE;
        @Nullable
        LivingEntity fromPuppet;
        @Nullable
        DisguiseStyle style;
        int began;
    }

    private DisguiseRendering() {}

    public static void register() {
        Puppets.playerFactory = DisguisedPlayer::make;
        DisguiseVoice.unmasked = DisguiseRendering::unmasked;
        NeoForge.EVENT_BUS.addListener(DisguiseRendering::tick);
    }

    /** Adds a way of drawing a change of disguise. */
    public static void style(ResourceLocation id, DisguiseStyle style) {
        STYLES.put(id, style);
    }

    /**
     * Leaves out, in whatever shape, the living things {@code test} says yes to while drawing this view. For bodies the
     * camera is inside: the game draws what the player rides even when its renderer says not to.
     */
    public static void hide(Predicate<LivingEntity> test) {
        HIDDEN.add(test);
    }

    private static boolean unmasked(LivingEntity wearer) {
        LivingEntity viewer = Minecraft.getInstance().player;
        return viewer != null && viewer != wearer && Disguises.seesThrough(viewer, wearer);
    }

    /** Follows every disguised creature the client knows: size changes, steps of its walk, changes to draw. */
    private static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (var entity : mc.level.entitiesForRendering()) {
            if (entity instanceof LivingEntity wearer
                    && (Disguises.isDisguised(wearer) || SEEN.containsKey(wearer))) {
                follow(wearer);
            }
        }
        for (Iterator<LivingEntity> it = SEEN.keySet().iterator(); it.hasNext();) {
            LivingEntity w = it.next();
            if (w.isRemoved()) {
                it.remove();
            }
        }
    }

    private static void follow(LivingEntity wearer) {
        Disguise now = Disguises.get(wearer);
        Change c = SEEN.get(wearer);
        if (c == null) {
            c = new Change();
            if (wearer.tickCount > 3) {
                c.style = STYLES.get(now.style());
                c.began = wearer.tickCount;
            } // else it was disguised when it came into view: nothing to watch
            c.now = now;
            SEEN.put(wearer, c);
            wearer.refreshDimensions();
        } else if (!c.now.equals(now)) {
            c.from = c.now;
            c.fromPuppet = c.from.isNone() ? null : Puppets.make(wearer.level(), c.from);
            c.style = STYLES.get(now.isNone() ? c.from.style() : now.style());
            c.began = wearer.tickCount;
            c.now = now;
            wearer.refreshDimensions();
        }
        if (c.style != null && wearer.tickCount - c.began > c.style.ticks()) {
            c.style = null;
            c.fromPuppet = null;
            if (now.isNone()) {
                SEEN.remove(wearer);
            }
        }
        for (LivingEntity puppet : new LivingEntity[] {Puppets.of(wearer), c.fromPuppet}) {
            if (puppet != null) {
                // the puppet steps by its own legs, at the wearer's speed
                puppet.walkAnimation.update(Math.min(1, wearer.walkAnimation.speed()), 1);
            }
        }
    }

    /**
     * Called for every living thing about to be drawn.
     *
     * @return true when it was drawn here and its own body must not be
     */
    public static boolean draw(EntityRenderDispatcher dispatcher, LivingEntity wearer, double x, double y, double z,
            float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (wearer == bare) {
            return false;
        }
        for (Predicate<LivingEntity> hidden : HIDDEN) {
            if (hidden.test(wearer)) {
                return true;
            }
        }
        Disguise d = Disguises.get(wearer);
        Change c = SEEN.get(wearer);
        boolean changing = c != null && c.style != null;
        if (d.isNone() && !changing || unmasked(wearer) || wearer.isInvisible() && !(wearer.isCurrentlyGlowing())) {
            return false;
        }
        LivingEntity puppet = Puppets.of(wearer);
        DisguiseStyle.Body after = b -> body(dispatcher, wearer, puppet, x, y, z, yaw, partial, pose, b, light);
        pose.pushPose();
        try {
            if (changing) {
                LivingEntity from = c.fromPuppet;
                DisguiseStyle.Body before = b -> body(dispatcher, wearer, from, x, y, z, yaw, partial, pose, b, light);
                float t = (wearer.tickCount - c.began + partial) / c.style.ticks();
                c.style.draw(wearer, Math.clamp(t, 0, 1), pose, buffers, before, after);
            } else {
                DisguiseStyle style = STYLES.get(d.style());
                if (style != null) {
                    style.settled(wearer, partial, pose, buffers, after);
                } else {
                    after.draw(buffers);
                }
            }
        } finally {
            pose.popPose();
        }
        return true;
    }

    /** Draws the wearer as {@code puppet}, or as itself when that is null. */
    private static void body(EntityRenderDispatcher dispatcher, LivingEntity wearer, @Nullable LivingEntity puppet,
            double x, double y, double z, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
            int light) {
        if (puppet == null) {
            LivingEntity outer = bare;
            bare = wearer;
            try {
                dispatcher.render(wearer, x, y, z, yaw, partial, pose, buffers, light);
            } finally {
                bare = outer;
            }
            return;
        }
        Puppets.place(puppet, wearer);
        puppet.hurtTime = wearer.hurtTime;
        puppet.hurtDuration = wearer.hurtDuration;
        puppet.deathTime = wearer.deathTime;
        puppet.swinging = wearer.swinging;
        puppet.swingTime = wearer.swingTime;
        puppet.swingingArm = wearer.swingingArm;
        puppet.attackAnim = wearer.attackAnim;
        puppet.oAttackAnim = wearer.oAttackAnim;
        puppet.setPose(wearer.getPose() == Pose.DYING ? Pose.DYING : puppet instanceof RemotePlayer ? wearer.getPose()
                : Pose.STANDING);
        puppet.setGlowingTag(wearer.isCurrentlyGlowing());
        // a name tag shows as the real creature's would: when it is looked at
        if (puppet.hasCustomName()) {
            puppet.setCustomNameVisible(dispatcher.crosshairPickEntity == wearer);
        }
        dispatcher.render(puppet, x, y, z, yaw, partial, pose, buffers, light);
    }

    /** Another player's body: their skin from their profile, whether or not they are online. */
    private static final class DisguisedPlayer extends RemotePlayer {
        private final Component shown;

        private DisguisedPlayer(ClientLevel level, GameProfile profile, Component shown) {
            super(level, profile);
            this.shown = shown;
        }

        static LivingEntity make(Level level, Disguise d) {
            if (!(level instanceof ClientLevel client)) {
                return null;
            }
            GameProfile profile = d.profile().map(p -> p.gameProfile())
                    .orElseGet(() -> new GameProfile(UUID.nameUUIDFromBytes(new byte[] {1}), "Player"));
            DisguisedPlayer p = new DisguisedPlayer(client, profile,
                    d.name().orElse(Component.literal(profile.getName())));
            ListTag hands = d.look().getList("HandItems", Tag.TAG_COMPOUND);
            ListTag armour = d.look().getList("ArmorItems", Tag.TAG_COMPOUND);
            EquipmentSlot[] worn = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
            for (int i = 0; i < hands.size() && i < 2; i++) {
                p.setItemSlot(i == 0 ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND,
                        ItemStack.parseOptional(level.registryAccess(), hands.getCompound(i)));
            }
            for (int i = 0; i < armour.size() && i < 4; i++) {
                p.setItemSlot(worn[i], ItemStack.parseOptional(level.registryAccess(), armour.getCompound(i)));
            }
            return p;
        }

        @Override
        public PlayerSkin getSkin() {
            return Minecraft.getInstance().getSkinManager().getInsecureSkin(getGameProfile());
        }

        @Override
        public boolean isModelPartShown(PlayerModelPart part) {
            return true;
        }

        @Override
        public Component getName() {
            return shown;
        }

        @Override
        public Component getDisplayName() {
            return shown;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }
}
