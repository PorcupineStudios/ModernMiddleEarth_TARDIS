package com.porcupinestudios.tardisrb.creature.vashta;

import com.porcupinestudios.tardisrb.creature.vashta.gear.NeuralRelayItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Someone who died to the Vashta Nerada in their armour, up again: bones in a suit, worn by the swarm. The suit keeps
 * the light off it, so torches don't stop it. It is slow and never stops, it says the wearer's last words until they
 * have worn away ({@link Echo}), and then the swarm speaks for itself. Broken, it drops the armour and the swarm comes
 * out. With a neural relay you can talk to it ({@link Parley}).
 */
public class SwarmSuit extends Monster {
    private long hive;
    private float mass = 6;
    private int age;
    private String wearer = "";
    private final List<String> words = new ArrayList<>();

    public SwarmSuit(EntityType<? extends SwarmSuit> type, Level level) {
        super(type, level);
        xpReward = 15;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.17)
                .add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.FOLLOW_RANGE, 40)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, true));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true, this::huntable));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 40, true, false,
                e -> !(e instanceof Player) && huntable(e)));
    }

    private boolean huntable(LivingEntity e) {
        return Prey.edible(e) && !(e instanceof ServerPlayer p && HiveMemory.get(p.server).spares(hive, p));
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return level().getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL && super.canAttack(target) && (level().isClientSide || huntable(target));
    }

    /**
     * Raises a suit where {@code victim} died.
     *
     * @param gear what it wears, and for each slot whether it drops when beaten
     */
    static SwarmSuit raise(ServerLevel level, LivingEntity victim, Map<EquipmentSlot, Worn> gear, float mass,
            long hive) {
        SwarmSuit suit = VashtaContent.SUIT.get().create(level);
        suit.moveTo(victim.getX(), victim.getY(), victim.getZ(), victim.getYRot(), 0);
        suit.yBodyRot = suit.yHeadRot = victim.getYRot();
        gear.forEach((slot, worn) -> {
            suit.setItemSlot(slot, worn.stack());
            suit.setDropChance(slot, worn.chance());
        });
        suit.mass = mass;
        suit.hive = hive;
        suit.wearer = victim.getName().getString();
        suit.setCustomName(Component.translatableWithFallback("entity.tardis_rb.vashta_suit.of", "%s?", suit.wearer));
        if (victim instanceof Player p && VashtaTuning.get().suit().echoChat()) {
            suit.words.addAll(Echo.lastWords(p.getUUID()));
        }
        double health = VashtaTuning.get().suit().health();
        suit.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        suit.setHealth((float) health);
        level.addFreshEntity(suit);
        return suit;
    }

    /**
     * One of an expedition that died here long ago, in its expedition suit. Not in the world yet.
     *
     * @param words what it still says
     */
    public static SwarmSuit expedition(Level level, BlockPos at, Component name, List<String> words, long hive) {
        SwarmSuit suit = VashtaContent.SUIT.get().create(level);
        suit.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
        for (var item : List.of(VashtaContent.HELMET, VashtaContent.CHEST, VashtaContent.LEGS, VashtaContent.BOOTS)) {
            ItemStack worn = item.toStack();
            worn.setDamageValue(worn.getMaxDamage() * 2 / 3);
            suit.setItemSlot(item.get().getEquipmentSlot(), worn);
            suit.setDropChance(item.get().getEquipmentSlot(), 0.25F);
        }
        suit.mass = VashtaTuning.get().swarm().mass();
        suit.hive = hive;
        suit.wearer = name.getString();
        suit.setCustomName(Component.translatableWithFallback("entity.tardis_rb.vashta_suit.of", "%s?", name));
        suit.words.addAll(words);
        double health = VashtaTuning.get().suit().health();
        suit.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        suit.setHealth((float) health);
        return suit;
    }

    /** Something a suit wears. {@code chance} over 1 drops it unharmed. */
    record Worn(ItemStack stack, float chance) {}

    public long hive() {
        return hive;
    }

    public String wearer() {
        return wearer;
    }

    public float mass() {
        return mass;
    }

    public void setMass(float mass) {
        this.mass = mass;
    }

    /** How far the last words have faded, 0 to 1. */
    public double faded() {
        return Mth.clamp(age / (double) VashtaTuning.get().suit().fadeTicks(), 0, 1);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive()) {
            return;
        }
        age++;
        VashtaTuning t = VashtaTuning.get();
        if (tickCount % t.swarm().biteTicks() == 0
                && level().getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL) {
            shadowFeeds(t);
        }
        if (random.nextInt(t.suit().speakTicks()) == 0) {
            speak();
        }
    }

    /** The shadow at its feet: feeds on what is close, unless the light there is strong enough to burn it. */
    private void shadowFeeds(VashtaTuning t) {
        double r = t.suit().reach();
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r, 0.5, r),
                e -> e != this && huntable(e))) {
            if (Shade.light(level(), e.blockPosition()) >= t.latch().starveLight()) {
                continue;
            }
            if (e instanceof ServerPlayer p) {
                if (Shadowed.get(p).none() && mass > 2) {
                    if (Shadowed.latch(p, Math.min(t.latch().mass(), mass / 2), hive)) {
                        mass /= 2;
                    }
                }
            } else {
                e.hurt(Prey.damage(this), t.swarm().bite() + t.swarm().bitePerMass() * mass);
            }
        }
    }

    /** Says what is left of the last words, or speaks for the swarm, to everyone near on its floor. */
    void speak() {
        double faded = faded();
        Component line;
        if (faded < 1 && !words.isEmpty()) {
            line = Component.literal(Echo.fade(words.get(random.nextInt(words.size())), faded, random));
        } else if (faded < 1) {
            line = Component.literal(Echo.fade(Component.translatableWithFallback("tardis_rb.vashta.lights",
                    "Hey, who turned out the lights?").getString(), faded, random));
        } else {
            line = Component.translatable("tardis_rb.vashta.voice." + (1 + random.nextInt(4)));
        }
        Component said = Component.literal("<").append(getDisplayName()).append("> ").append(line)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        playSound(VashtaContent.WHISPER.get(), 1, 0.7F);
        for (ServerPlayer p : ((ServerLevel) level()).getPlayers(q -> q.distanceToSqr(this) < 24 * 24
                && Math.abs(q.getY() - getY()) < 6)) {
            p.sendSystemMessage(said);
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.getItemInHand(hand).getItem() instanceof NeuralRelayItem) {
            if (player instanceof ServerPlayer sp) {
                Parley.open(sp, this);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public void die(DamageSource source) {
        boolean was = dead;
        super.die(source);
        if (!was && dead && level() instanceof ServerLevel server) {
            VashtaSwarm.release(server, position(), Math.max(1, mass), hive);
            if (source.getEntity() instanceof ServerPlayer p) {
                VashtaContent.award(p, "who_turned_out_the_lights");
            }
        }
    }

    /** It wears somebody's armour: going peaceful must not take that with it. */
    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    protected boolean isSunBurnTick() {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SKELETON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SKELETON_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.25F, 0.6F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("hive", hive);
        tag.putFloat("mass", mass);
        tag.putInt("age", age);
        tag.putString("wearer", wearer);
        ListTag list = new ListTag();
        words.forEach(w -> list.add(StringTag.valueOf(w)));
        tag.put("words", list);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        hive = tag.getLong("hive");
        mass = tag.contains("mass") ? tag.getFloat("mass") : mass;
        age = tag.getInt("age");
        wearer = tag.getString("wearer");
        words.clear();
        tag.getList("words", Tag.TAG_STRING).forEach(t -> words.add(t.getAsString()));
    }
}
