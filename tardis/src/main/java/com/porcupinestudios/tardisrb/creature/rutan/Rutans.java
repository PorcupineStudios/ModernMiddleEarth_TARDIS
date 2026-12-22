package com.porcupinestudios.tardisrb.creature.rutan;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Rutan Host, the Sontarans' enemy for fifty thousand years: registration, and how scouts come. */
public final class Rutans {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE,
            TardisRB.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);

    public static final Supplier<EntityType<Rutan>> RUTAN = ENTITIES.register("rutan",
            () -> EntityType.Builder.of(Rutan::new, MobCategory.MONSTER).sized(0.95f, 1.15f).eyeHeight(0.7f)
                    .clientTrackingRange(8).build("rutan"));
    public static final DeferredItem<DeferredSpawnEggItem> EGG = ITEMS.registerItem("rutan_spawn_egg",
            p -> new DeferredSpawnEggItem(RUTAN, 0x2E8C3A, 0xB6FF7A, p));

    public static final ResourceKey<DamageType> SHOCK = ResourceKey.create(Registries.DAMAGE_TYPE,
            TardisRB.id("rutan_shock"));
    /** Blocks that take a discharge meant for someone near them. */
    static final TagKey<Block> GROUNDS = TagKey.create(Registries.BLOCK, TardisRB.id("rutan_grounds"));
    /** Armour a discharge bites harder through. */
    static final TagKey<Item> METAL_ARMOUR = TagKey.create(Registries.ITEM, TardisRB.id("rutan_metal_armour"));

    private Rutans() {}

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        RutanSettings.register();
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(RUTAN.get(), Rutan.attributes().build()));
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level && level.isThundering()) {
                arrive(level, RutanSettings.get().arrival());
            }
        });
    }

    private static void arrive(ServerLevel level, RutanSettings.Arrival rules) {
        if (level.getGameTime() % rules.every() != 0 || !rules.dimensions().contains(level.dimension().location())
                || level.random.nextFloat() >= rules.chance() || level.getDifficulty() == Difficulty.PEACEFUL
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || level.getEntities(RUTAN.get(), r -> true).size() >= rules.most()) {
            return;
        }
        ServerPlayer near = level.getRandomPlayer();
        if (near != null) {
            land(level, near.blockPosition(), rules.near(), rules.far(), 1);
        }
    }

    /** Brings Rutans down, each with a harmless bolt of lightning, this far from a place. Gives how many found room. */
    public static int land(ServerLevel level, BlockPos about, int near, int far, int count) {
        int down = 0;
        for (int tries = 0; tries < count * 12 && down < count; tries++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            double d = near + level.random.nextDouble() * Math.max(0, far - near);
            BlockPos column = about.offset((int) (Math.cos(a) * d), 0, (int) (Math.sin(a) * d));
            if (!level.isPositionEntityTicking(column)) {
                continue;
            }
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            if (!level.noCollision(RUTAN.get().getSpawnAABB(top.getX() + 0.5, top.getY(), top.getZ() + 0.5))
                    || RUTAN.get().spawn(level, top, MobSpawnType.EVENT) == null) {
                continue;
            }
            var bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt != null) {
                bolt.moveTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5);
                bolt.setVisualOnly(true);
                level.addFreshEntity(bolt);
            }
            down++;
        }
        return down;
    }
}
