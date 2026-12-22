package com.porcupinestudios.tardisrb.creature.silence;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;

/**
 * What a suggestion makes a player do. The kinds are open: another system adds its own with
 * {@link #register(ResourceLocation, MapCodec)} before data loads, and suggestion files name it by {@code type}.
 */
public interface SuggestionAction {
    Map<ResourceLocation, MapCodec<? extends SuggestionAction>> TYPES = new ConcurrentHashMap<>();

    Codec<SuggestionAction> CODEC = ResourceLocation.CODEC.partialDispatch("type",
            action -> DataResult.success(action.type()), id -> {
                MapCodec<? extends SuggestionAction> c = TYPES.get(id);
                return c != null ? DataResult.success(c) : DataResult.error(() -> "No suggestion action " + id);
            });

    static void register(ResourceLocation id, MapCodec<? extends SuggestionAction> codec) {
        TYPES.put(id, codec);
    }

    ResourceLocation type();

    /**
     * Called every tick from the moment it takes hold.
     *
     * @param where where the Silent stood when it said this
     * @param age ticks since it took hold (0 the first time)
     * @return whether it is done
     */
    boolean tick(ServerPlayer player, GlobalPos where, int age);

    /** Whether the player can't raise a hand against a Silent while this holds. */
    default boolean pacifies() {
        return false;
    }

    static void registerBuiltin() {
        register(DropHeld.ID, MapCodec.unit(new DropHeld()));
        register(Walk.ID, Walk.CODEC);
        register(OpenDoors.ID, OpenDoors.CODEC);
        register(Douse.ID, Douse.CODEC);
        register(Ignore.ID, Ignore.CODEC);
        register(Effects.ID, Effects.CODEC);
        register(Function.ID, Function.CODEC);
    }

    /** "Put that down": what is in the hand falls at your feet. */
    record DropHeld() implements SuggestionAction {
        static final ResourceLocation ID = TardisRB.id("drop_held");

        @Override
        public ResourceLocation type() {
            return ID;
        }

        @Override
        public boolean tick(ServerPlayer player, GlobalPos where, int age) {
            // waits (a minute at most) for something to be in the hand
            if (player.getMainHandItem().isEmpty()) {
                return age > 1200;
            }
            var stack = player.getMainHandItem().copy();
            player.getInventory().removeItem(player.getInventory().selected, stack.getCount());
            var dropped = player.drop(stack, false, true);
            if (dropped != null) {
                dropped.setPickUpDelay(40);
            }
            player.inventoryMenu.broadcastChanges();
            return true;
        }
    }

    /**
     * Your feet take you {@code away} from where it stood, or {@code home} towards your bed, for a while. Walked by
     * the player's own client, sneaking, so nobody is walked off a ledge.
     */
    record Walk(boolean home, int ticks) implements SuggestionAction {
        static final ResourceLocation ID = TardisRB.id("walk");
        static final MapCodec<Walk> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.BOOL.optionalFieldOf("home", false).forGetter(Walk::home),
                Codec.intRange(1, 1200).optionalFieldOf("ticks", 100).forGetter(Walk::ticks)).apply(i, Walk::new));

        @Override
        public ResourceLocation type() {
            return ID;
        }

        @Override
        public boolean tick(ServerPlayer player, GlobalPos where, int age) {
            BlockPos bed = player.getRespawnPosition();
            boolean toBed = home && bed != null && player.getRespawnDimension() == player.level().dimension();
            Vec3 way;
            if (toBed) {
                way = Vec3.atCenterOf(bed).subtract(player.position());
                if (way.horizontalDistanceSqr() < 9) {
                    return true;
                }
            } else {
                way = where.dimension() == player.level().dimension()
                        ? player.position().subtract(Vec3.atCenterOf(where.pos())) : player.getLookAngle();
            }
            if (way.horizontalDistanceSqr() < 0.01) {
                way = player.getLookAngle();
            }
            float yaw = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90;
            SilenceNet.compel(player, yaw, ticks);
            return true;
        }
    }

    /** "Leave the door open": for a while every wooden door you pass, you open. */
    record OpenDoors(int ticks) implements SuggestionAction {
        static final ResourceLocation ID = TardisRB.id("open_doors");
        static final MapCodec<OpenDoors> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.intRange(1, 72_000).optionalFieldOf("ticks", 1200).forGetter(OpenDoors::ticks))
                .apply(i, OpenDoors::new));

        @Override
        public ResourceLocation type() {
            return ID;
        }

        @Override
        public boolean tick(ServerPlayer player, GlobalPos where, int age) {
            if (age % 5 == 0 && player.mayBuild()) {
                Pranks.openDoor(player.serverLevel(), player.blockPosition(), 2, player);
            }
            return age >= ticks;
        }
    }

    /** "Put out the light": the candles, lamps and fires near you go out by your own hand. */
    record Douse(int ticks, int radius) implements SuggestionAction {
        static final ResourceLocation ID = TardisRB.id("douse");
        static final MapCodec<Douse> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.intRange(1, 72_000).optionalFieldOf("ticks", 300).forGetter(Douse::ticks),
                Codec.intRange(1, 8).optionalFieldOf("radius", 4).forGetter(Douse::radius)).apply(i, Douse::new));

        @Override
        public ResourceLocation type() {
            return ID;
        }

        @Override
        public boolean tick(ServerPlayer player, GlobalPos where, int age) {
            if (age % 15 == 0 && player.mayBuild() && Pranks.douseOne(player.serverLevel(), player.blockPosition(),
                    radius)) {
                player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            }
            return age >= ticks;
        }
    }

    /** "You will not raise a hand to us": for a while your blows at Silents stop short. */
    record Ignore(int ticks) implements SuggestionAction {
        static final ResourceLocation ID = TardisRB.id("ignore");
        static final MapCodec<Ignore> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.intRange(1, 1_728_000).optionalFieldOf("ticks", 2400).forGetter(Ignore::ticks))
                .apply(i, Ignore::new));

        @Override
        public ResourceLocation type() {
            return ID;
        }

        @Override
        public boolean tick(ServerPlayer player, GlobalPos where, int age) {
            return age >= ticks;
        }

        @Override
        public boolean pacifies() {
            return true;
        }
    }

    /** Potion effects ("You are tired"). */
    record Effects(List<Effect> effects) implements SuggestionAction {
        static final ResourceLocation ID = TardisRB.id("effects");

        record Effect(ResourceLocation effect, int ticks, int amplifier) {
            static final Codec<Effect> CODEC = RecordCodecBuilder.create(i -> i.group(
                    ResourceLocation.CODEC.fieldOf("effect").forGetter(Effect::effect),
                    Codec.intRange(1, 1_728_000).optionalFieldOf("ticks", 200).forGetter(Effect::ticks),
                    Codec.intRange(0, 255).optionalFieldOf("amplifier", 0).forGetter(Effect::amplifier))
                    .apply(i, Effect::new));
        }

        static final MapCodec<Effects> CODEC = Effect.CODEC.listOf().fieldOf("effects").xmap(Effects::new,
                Effects::effects);

        @Override
        public ResourceLocation type() {
            return ID;
        }

        @Override
        public boolean tick(ServerPlayer player, GlobalPos where, int age) {
            for (Effect e : effects) {
                // no particles, no icon: the player shouldn't be told
                BuiltInRegistries.MOB_EFFECT.getHolder(e.effect).ifPresent(h -> player.addEffect(
                        new MobEffectInstance(h, e.ticks, e.amplifier, false, false, false)));
            }
            return true;
        }
    }

    /** Runs a datapack function as the player: anything a pack maker can think of. */
    record Function(ResourceLocation function) implements SuggestionAction {
        static final ResourceLocation ID = TardisRB.id("function");
        static final MapCodec<Function> CODEC = ResourceLocation.CODEC.fieldOf("function").xmap(Function::new,
                Function::function);

        @Override
        public ResourceLocation type() {
            return ID;
        }

        @Override
        public boolean tick(ServerPlayer player, GlobalPos where, int age) {
            var functions = player.server.getFunctions();
            functions.get(function).ifPresent(f -> functions.execute(f,
                    player.createCommandSourceStack().withSuppressedOutput().withPermission(2)));
            return true;
        }
    }
}
