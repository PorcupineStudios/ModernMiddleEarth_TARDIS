package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.porcupinestudios.tardisrb.creature.vashta.HiveDirector;
import com.porcupinestudios.tardisrb.creature.vashta.HiveMemory;
import com.porcupinestudios.tardisrb.creature.vashta.Hives;
import com.porcupinestudios.tardisrb.creature.vashta.Shadowed;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaContent;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaSwarm;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryMemory.Entry;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryMemory.Phase;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Cell;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/** The Great Libraries as they are played: which one you are in, its lamps, its hive, the purge and the saved. */
public final class Libraries {
    private static final int TICKS = 10;
    /** Rooms round a player whose lamps are kept right. */
    private static final int NEAR = 2;

    private Libraries() {}

    static long now(ServerLevel level) {
        return level.getServer().overworld().getGameTime();
    }

    /** The library whose rooms {@code pos} is in. */
    public static Optional<Library> at(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return Optional.empty();
        }
        List<StructureStart> starts = level.structureManager().startsForStructure(new ChunkPos(pos),
                LibraryStructure.class::isInstance);
        return starts.stream().flatMap(s -> s.getPieces().stream().limit(1)).filter(LibraryPiece.class::isInstance)
                .map(p -> ((LibraryPiece) p).library()).filter(l -> l.rooms().isInside(pos)).findFirst();
    }

    /** The hive of a library: stronger the deeper, gone once it is lit. */
    static Optional<Hives.Hive> hive(ServerLevel level, BlockPos pos) {
        return at(level, pos).map(lib -> {
            LibraryTuning.Hive t = LibraryTuning.get().hive();
            Cell c = lib.cell(pos).orElseThrow();
            Entry e = LibraryMemory.get(level.getServer()).of(lib);
            // the core's own light keeps them out of the vault
            boolean none = e.phase == Phase.LIT || c.equals(lib.plan().vault());
            return new Hives.Hive(lib.id(), lib.core(), none ? 0
                    : Math.min(1, Math.max(0.01, t.top() + t.deeper() * c.floor())), true);
        });
    }

    static void tick(ServerPlayer p) {
        if ((p.tickCount + p.getId()) % TICKS != 0 || p.isSpectator()) {
            return;
        }
        at(p.serverLevel(), p.blockPosition()).ifPresent(lib -> visited(p, lib));
    }

    static void visited(ServerPlayer p, Library lib) {
        ServerLevel level = p.serverLevel();
        LibraryMemory memory = LibraryMemory.get(p.server);
        Entry e = memory.of(lib);
        long now = now(level);
        VashtaContent.award(p, "great_library/silence");
        if (e.phase == Phase.PURGING) {
            purge(p, lib, memory.change(lib), now);
        }
        lib.cell(p.blockPosition()).ifPresent(c -> lamps(level, lib, e, c, now));
    }

    // ------------------------------------------------------------------ lamps

    /** Puts the lamps round {@code c} right, on its floor and those beside it. */
    static void lamps(ServerLevel level, Library lib, Entry e, Cell c, long now) {
        LibraryPlan plan = lib.plan();
        for (int f = c.floor() - 1; f <= c.floor() + 1; f++) {
            for (int x = c.x() - NEAR; x <= c.x() + NEAR; x++) {
                for (int z = c.z() - NEAR; z <= c.z() + NEAR; z++) {
                    Cell at = new Cell(f, x, z);
                    if (!plan.inside(at) || !level.hasChunkAt(lib.corner(at))) {
                        continue;
                    }
                    boolean lit = LibraryLights.lit(lib, e, at, now);
                    for (BlockPos lamp : lib.lamps(at)) {
                        BlockState s = level.getBlockState(lamp);
                        if (s.is(LibraryContent.LAMP.get()) && s.getValue(BlockStateProperties.LIT) != lit) {
                            level.setBlock(lamp, s.setValue(BlockStateProperties.LIT, lit), Block.UPDATE_CLIENTS);
                        }
                    }
                }
            }
        }
    }

    /** The lighting desk of a floor is thrown. */
    static void switchOn(ServerPlayer p, Library lib, int floor) {
        ServerLevel level = p.serverLevel();
        LibraryMemory memory = LibraryMemory.get(p.server);
        Entry e = memory.of(lib);
        long left = LibraryLights.left(e, floor, now(level));
        if (e.phase == Phase.THEIRS) {
            tell(p, "lights.theirs", "The lever moves. Nothing answers it any more.");
        } else if (e.phase == Phase.LIT || left > 0) {
            tell(p, "lights.on", "The lights on this floor are already on.");
        } else {
            memory.change(lib).lights.put(floor, now(level));
            HiveMemory.get(p.server).addAnger(lib.id(), LibraryTuning.get().lights().anger());
            sound(level, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, 0.8F);
            tell(p, "lights.up", "Light walks away down the aisles. It won't stay long.");
            VashtaContent.award(p, "great_library/lights");
        }
    }

    // ------------------------------------------------------------------ the vault

    /** Brings a volume back to the desk. Returns whether it was one this library still misses. */
    static boolean bringBack(ServerPlayer p, Library lib, int volume) {
        LibraryMemory memory = LibraryMemory.get(p.server);
        int all = lib.plan().volumes().size();
        if (volume < 0 || volume >= all || memory.of(lib).returned.contains(volume)) {
            return false;
        }
        Entry e = memory.change(lib);
        e.returned.add(volume);
        ServerLevel level = p.serverLevel();
        sound(level, p.blockPosition(), SoundEvents.BOOK_PUT, 1);
        tell(p, "returned", "Returned. %s of %s volumes.", e.returned.size(), all);
        if (e.returned.size() == all && e.phase == Phase.SEALED) {
            e.enter(Phase.AWAKE, now(level));
            e.saves = LibraryTuning.get().core().saves();
            openDoor(level, lib);
            sound(level, lib.core(), SoundEvents.IRON_DOOR_OPEN, 0.5F);
            sound(level, lib.core(), SoundEvents.BEACON_POWER_SELECT, 0.7F);
            readers(level, lib).forEach(q -> tell(q, "awake", "Far below the dome, something wakes and counts you."));
            VashtaContent.award(p, "great_library/returns");
        }
        return true;
    }

    private static void openDoor(ServerLevel level, Library lib) {
        lib.door().stream().filter(b -> level.getBlockState(b).is(LibraryContent.DOOR.get()))
                .forEach(b -> level.removeBlock(b, false));
    }

    static List<ServerPlayer> readers(ServerLevel level, Library lib) {
        return level.getPlayers(q -> q.isAlive() && !q.isSpectator() && lib.rooms().isInside(q.blockPosition()));
    }

    // ------------------------------------------------------------------ the two endings

    static void light(ServerPlayer p, Library lib) {
        LibraryMemory memory = LibraryMemory.get(p.server);
        if (memory.of(lib).phase != Phase.AWAKE) {
            return;
        }
        memory.change(lib).enter(Phase.PURGING, now(p.serverLevel()));
        HiveMemory.get(p.server).addAnger(lib.id(), 100);
        sound(p.serverLevel(), lib.core(), SoundEvents.BEACON_ACTIVATE, 0.5F);
        readers(p.serverLevel(), lib).forEach(q -> tell(q, "purge.begins",
                "Every shadow in the Library turns towards you. Stay alive, and stay inside."));
    }

    /** Swarms come for the readers while the light climbs; it ends lit, or with nobody left inside. */
    private static void purge(ServerPlayer p, Library lib, Entry e, long now) {
        LibraryTuning.Purge t = LibraryTuning.get().purge();
        ServerLevel level = p.serverLevel();
        if (now - e.seen > t.grace()) {
            e.enter(Phase.AWAKE, now);
            tell(p, "purge.failed", "Nobody was left to read. The lights went out again.");
            return;
        }
        long before = e.seen;
        e.seen = now;
        long age = now - e.since;
        if (age >= t.ticks()) {
            e.enter(Phase.LIT, now);
            level.getEntitiesOfClass(VashtaSwarm.class, AABB.of(lib.rooms()))
                    .forEach(s -> s.lose(Float.MAX_VALUE, null));
            for (ServerPlayer q : readers(level, lib)) {
                tell(q, "purge.done", "Every lamp in the Library is lit. Count the shadows: one each.");
                VashtaContent.award(q, "great_library/lit");
                LibraryContent.give(q, "lit");
            }
            sound(level, lib.core(), SoundEvents.BEACON_POWER_SELECT, 1);
            return;
        }
        if (before == now || level.getDifficulty() == Difficulty.PEACEFUL) {
            return; // another reader's tick has dealt with this moment
        }
        long wave = age / t.every();
        if (wave != (before - e.since) / t.every()) {
            for (ServerPlayer q : readers(level, lib)) {
                HiveDirector.darkSpot(level, q.position(), 3, 14).ifPresent(at ->
                        VashtaSwarm.release(level, Vec3.atBottomCenterOf(at), t.mass(), lib.id()));
                tell(q, "purge.left", "The light is climbing: %s%%", age * 100 / t.ticks());
            }
        }
    }

    static void leave(ServerPlayer p, Library lib) {
        LibraryMemory memory = LibraryMemory.get(p.server);
        Phase phase = memory.of(lib).phase;
        if (phase != Phase.AWAKE && phase != Phase.THEIRS) {
            return;
        }
        if (phase == Phase.AWAKE) {
            memory.change(lib).enter(Phase.THEIRS, now(p.serverLevel()));
        }
        HiveMemory hives = HiveMemory.get(p.server);
        hives.addAnger(lib.id(), -100);
        for (ServerPlayer q : phase == Phase.AWAKE ? readers(p.serverLevel(), lib) : List.of(p)) {
            hives.pledge(lib.id(), q.getUUID());
            Shadowed.remove(q);
            tell(q, "theirs", "The Library is a forest again. Its shadows let you pass, and will not let much else.");
            VashtaContent.award(q, "great_library/theirs");
            if (phase == Phase.AWAKE) {
                LibraryContent.give(q, "theirs");
            }
        }
        sound(p.serverLevel(), lib.core(), VashtaContent.WHISPER.get(), 0.6F);
    }

    // ------------------------------------------------------------------ saved

    /** A reader dies in a library whose core is awake: it keeps them, and puts them back before it. */
    static void died(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        ServerLevel level = p.serverLevel();
        Library lib = at(level, p.blockPosition()).orElse(null);
        if (lib == null) {
            return;
        }
        LibraryMemory memory = LibraryMemory.get(p.server);
        if (memory.of(lib).phase == Phase.SEALED || memory.of(lib).saves <= 0) {
            return;
        }
        event.setCanceled(true);
        memory.change(lib).saves--;
        p.setHealth(p.getMaxHealth() / 2);
        p.clearFire();
        p.fallDistance = 0;
        Shadowed.remove(p);
        BlockPos to = lib.beforeCore();
        p.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        p.invulnerableTime = 60;
        sound(level, to, SoundEvents.TOTEM_USE, 1.4F);
        tell(p, "saved", "You have been saved. The core has room for %s more.", memory.of(lib).saves);
        VashtaContent.award(p, "great_library/saved");
    }

    // ------------------------------------------------------------------ small things

    static void sound(ServerLevel level, BlockPos at, SoundEvent sound, float pitch) {
        level.playSound(null, at, sound, SoundSource.BLOCKS, 1.5F, pitch);
    }

    static void tell(ServerPlayer p, String key, String text, Object... args) {
        p.displayClientMessage(line(key, text, args).copy().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
    }

    static Component line(String key, String text, Object... args) {
        return Component.translatableWithFallback("tardis_rb.great_library." + key, text, args);
    }

    /** Living things on a floor that count as shadows: swarms that match. */
    static int count(ServerLevel level, Library lib, int floor, Predicate<VashtaSwarm> which) {
        return (int) level.getEntitiesOfClass(VashtaSwarm.class, AABB.of(lib.rooms()),
                s -> which.test(s) && lib.cell(s.blockPosition()).filter(c -> c.floor() == floor).isPresent()).stream()
                .count();
    }
}
