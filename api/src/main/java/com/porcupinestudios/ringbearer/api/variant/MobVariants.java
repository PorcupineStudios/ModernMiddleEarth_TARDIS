package com.porcupinestudios.ringbearer.api.variant;

import com.mojang.datafixers.util.Pair;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Mob variants: a version of every mob (Cyber first). Marks entities, keeps their stats and goals in line with the
 * variant's data, converts what they kill, and applies weaknesses and immunities. See {@code docs/plans/cybermen.md}.
 */
public final class MobVariants {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, RingBearerApi.MOD_ID);

    /** The mark on an entity, saved with it and sent to every client that sees it. */
    public static final Supplier<AttachmentType<VariantMark>> MARK = ATTACHMENTS.register("variant",
            () -> AttachmentType.builder(() -> VariantMark.NONE)
                    .serialize(VariantMark.CODEC, mark -> !mark.isNone())
                    .sync(VariantMark.STREAM_CODEC)
                    .build());

    /** Entity types that are never marked (players, bosses). */
    public static final TagKey<EntityType<?>> IMMUNE =
            TagKey.create(Registries.ENTITY_TYPE, RingBearerApi.id("variant_immune"));

    private static final CodecJsonLoader<MobVariant> VARIANTS =
            new CodecJsonLoader<>("ringbearer/mob_variants", MobVariant.CODEC);

    private MobVariants() {}

    public static void register(IEventBus modBus, IEventBus gameBus) {
        ATTACHMENTS.register(modBus);
        gameBus.addListener((AddReloadListenerEvent e) -> e.addListener(VARIANTS));
        gameBus.addListener(MobVariants::onJoin);
        gameBus.addListener(MobVariants::onDeath);
        gameBus.addListener(MobVariants::onDamage);
        gameBus.addListener(MobVariants::onTarget);
        gameBus.addListener(MobVariants::onSpawn);
        VariantCommand.register(gameBus);
    }

    /** The loaded variants, by id (server only). */
    public static Map<ResourceLocation, MobVariant> all() {
        return VARIANTS.entries();
    }

    public static Optional<MobVariant> definition(ResourceLocation id) {
        return Optional.ofNullable(VARIANTS.entries().get(id));
    }

    /** The entity's mark, {@link VariantMark#NONE} if it has none. Works on both sides. */
    public static VariantMark get(Entity entity) {
        VariantMark mark = entity.getExistingDataOrNull(MARK);
        return mark == null ? VariantMark.NONE : mark;
    }

    public static boolean sameVariant(Entity a, Entity b) {
        VariantMark ma = get(a);
        return !ma.isNone() && ma.variant().equals(get(b).variant());
    }

    /** Whether {@code entity} may be marked with {@code id}: the variant exists, and the entity is allowed. */
    public static boolean canApply(LivingEntity entity, ResourceLocation id) {
        if (entity instanceof Player || entity.getType().is(IMMUNE)) {
            return false;
        }
        return definition(id).map(v -> v.appliesTo().map(entity.getType()::is).orElse(true)).orElse(false);
    }

    /** Marks the entity (server side). Returns false if it may not be marked. */
    public static boolean apply(LivingEntity entity, ResourceLocation id, int seed) {
        if (entity.level().isClientSide || !canApply(entity, id)) {
            return false;
        }
        VariantMark before = get(entity);
        if (before.is(id)) {
            return true;
        }
        if (!before.isNone()) {
            definition(before.variant()).ifPresent(v -> removeStats(entity, before.variant(), v));
        }
        MobVariant variant = definition(id).orElseThrow();
        VariantMark mark = new VariantMark(id, seed, variant.behaviour().frozen());
        entity.setData(MARK, mark);
        entity.syncData(MARK);
        if (entity instanceof Mob mob) {
            freeze(mob, before.frozen(), mark.frozen());
        }
        applyStats(entity, id, variant);
        entity.setHealth(entity.getMaxHealth());
        if (variant.behaviour().shedsArmour() || variant.behaviour().shedsHeld()) {
            shed(entity, variant.behaviour().shedsArmour(), variant.behaviour().shedsHeld());
        }
        if (entity instanceof Mob mob) {
            VariantGoals.install(mob, variant);
            mob.setTarget(null);
        }
        NeoForge.EVENT_BUS.post(new MobVariantChangedEvent(entity, before, mark));
        return true;
    }

    /**
     * Drops what the mob wears (humanoid armour, horse and wolf armour) and/or holds at its feet, stops it picking
     * gear back up, and tells watching players at once: a mob marked in the tick it spawned has its old gear on
     * their screens, and the mob's own change check would see no change and never send the empty slots.
     */
    private static void shed(LivingEntity entity, boolean armour, boolean held) {
        if (entity instanceof Mob mob) {
            mob.setCanPickUpLoot(false);
        }
        List<Pair<EquipmentSlot, ItemStack>> cleared = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            boolean hand = slot.getType() == EquipmentSlot.Type.HAND;
            if (hand ? !held : !(armour && slot.isArmor())) {
                continue;
            }
            ItemStack worn = entity.getItemBySlot(slot);
            if (!worn.isEmpty()) {
                entity.setItemSlot(slot, ItemStack.EMPTY);
                entity.spawnAtLocation(worn);
                cleared.add(Pair.of(slot, ItemStack.EMPTY));
            }
        }
        if (!cleared.isEmpty() && entity.level() instanceof ServerLevel server) {
            server.getChunkSource().broadcast(entity, new ClientboundSetEquipmentPacket(entity.getId(), cleared));
        }
    }

    /**
     * A frozen variant stops the mob's AI (and so its walking, turning and goals) and its motion; thawed, it gets them
     * back. (A mob that had NoAI before it froze gets it back too: the mark can't tell.)
     */
    private static void freeze(Mob mob, boolean was, boolean now) {
        if (was == now) {
            return;
        }
        mob.setNoAi(now);
        if (now) {
            mob.getNavigation().stop();
            mob.setTarget(null);
            mob.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        }
    }

    /** Takes the mark off (server side). Goals removed by "fearless" come back when the mob is next loaded. */
    public static void clear(LivingEntity entity) {
        VariantMark before = get(entity);
        if (before.isNone() || entity.level().isClientSide) {
            return;
        }
        definition(before.variant()).ifPresent(v -> removeStats(entity, before.variant(), v));
        entity.setData(MARK, VariantMark.NONE);
        entity.syncData(MARK);
        if (entity instanceof Mob mob) {
            VariantGoals.uninstall(mob);
            freeze(mob, before.frozen(), false);
        }
        entity.setHealth(Math.min(entity.getHealth(), entity.getMaxHealth()));
        NeoForge.EVENT_BUS.post(new MobVariantChangedEvent(entity, before, VariantMark.NONE));
    }

    /**
     * The name a marked entity shows: the variant's lang key ({@code variant.<ns>.<path>}) with the mob's own name,
     * so "Cyber-%s" makes "Cyber-Cow". Called from the entity name mixin on both sides.
     */
    public static Component name(Entity entity, Component original) {
        VariantMark mark = get(entity);
        if (mark.isNone()) {
            return original;
        }
        return Component.translatable("variant." + mark.variant().getNamespace() + "." + mark.variant().getPath(),
                original);
    }

    private static ResourceLocation modifierId(ResourceLocation variant, int index) {
        return RingBearerApi.id("variant/" + variant.getNamespace() + "/" + variant.getPath() + "/" + index);
    }

    private static void applyStats(LivingEntity entity, ResourceLocation id, MobVariant variant) {
        for (int i = 0; i < variant.stats().size(); i++) {
            MobVariant.StatChange s = variant.stats().get(i);
            AttributeInstance inst = entity.getAttribute(s.attribute());
            if (inst != null) {
                inst.addOrUpdateTransientModifier(new AttributeModifier(modifierId(id, i), s.amount(), s.operation()));
            }
        }
    }

    private static void removeStats(LivingEntity entity, ResourceLocation id, MobVariant variant) {
        for (int i = 0; i < variant.stats().size(); i++) {
            AttributeInstance inst = entity.getAttribute(variant.stats().get(i).attribute());
            if (inst != null) {
                inst.removeModifier(modifierId(id, i));
            }
        }
    }

    private static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || !(e.getEntity() instanceof LivingEntity living)) {
            return;
        }
        VariantMark mark = get(living);
        if (mark.isNone()) {
            return;
        }
        definition(mark.variant()).ifPresent(v -> {
            float health = living.getHealth();
            applyStats(living, mark.variant(), v);
            living.setHealth(health); // stats aren't saved, so max health comes back now; keep what it had
            if (living instanceof Mob mob) {
                VariantGoals.install(mob, v);
            }
        });
    }

    /** Conversion: a mob killed by a converting variant gets back up as one of them. */
    private static void onDeath(LivingDeathEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim.level().isClientSide || !(e.getSource().getEntity() instanceof LivingEntity killer)) {
            return;
        }
        VariantMark mark = get(killer);
        if (mark.isNone() || !get(victim).isNone()) {
            return;
        }
        boolean converts = definition(mark.variant()).map(v -> v.behaviour().convertsOnKill()).orElse(false);
        if (!converts || !canApply(victim, mark.variant())) {
            return;
        }
        e.setCanceled(true);
        victim.removeAllEffects();
        victim.clearFire();
        victim.setHealth(victim.getMaxHealth());
        apply(victim, mark.variant(), victim.getRandom().nextInt());
        if (victim.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, victim.getX(), victim.getY(0.5), victim.getZ(), 30,
                    victim.getBbWidth() / 2, victim.getBbHeight() / 3, victim.getBbWidth() / 2, 0.2);
            level.playSound(null, victim.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.HOSTILE, 0.8f, 0.6f);
        }
    }

    private static void onDamage(LivingIncomingDamageEvent e) {
        VariantMark mark = get(e.getEntity());
        if (mark.isNone()) {
            return;
        }
        definition(mark.variant()).ifPresent(v -> {
            if (v.immuneTo().isPresent() && e.getSource().is(v.immuneTo().get())) {
                e.setCanceled(true);
                return;
            }
            if (v.weakness().isPresent() && e.getSource().getEntity() instanceof LivingEntity attacker
                    && attacker.getMainHandItem().is(v.weakness().get().items())) {
                e.setAmount(e.getAmount() * v.weakness().get().multiplier());
            }
        });
    }

    /** Variants never turn on their own kind, whatever goal picked the target. */
    private static void onTarget(LivingChangeTargetEvent e) {
        LivingEntity target = e.getNewAboutToBeSetTarget();
        if (target != null && sameVariant(e.getEntity(), target)) {
            e.setCanceled(true);
        }
    }

    private static void onSpawn(FinalizeSpawnEvent e) {
        MobSpawnType type = e.getSpawnType();
        if (type != MobSpawnType.NATURAL && type != MobSpawnType.CHUNK_GENERATION) {
            return;
        }
        Mob mob = e.getEntity();
        for (var entry : VARIANTS.entries().entrySet()) {
            float chance = entry.getValue().naturalChance();
            if (chance > 0 && mob.getRandom().nextFloat() < chance && canApply(mob, entry.getKey())) {
                apply(mob, entry.getKey(), mob.getRandom().nextInt());
                return;
            }
        }
    }
}
