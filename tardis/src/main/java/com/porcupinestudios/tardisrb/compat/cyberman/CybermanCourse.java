package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.block.ConsoleBlockEntity;
import com.porcupinestudios.tardisrb.console.ConsoleControls;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.vortex.Vortex;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisDimensions;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * One destination for both consoles (Kayla 2026-12-15: "making our xyz controls work even though theirs uses a
 * textbox"). The Cyberman Mod keeps a TARDIS's destination on its machine ({@code selectedDimension}, {@code
 * selectedPos}, {@code selectedHeading}), set by its monitor's text box and its own buttons; our console aims with its
 * coordinate levers, dimension dial and facing compass. The rule is "the last one set wins":
 * <ul>
 * <li>whenever one of our controls changes where our console aims, that aim is written onto their machine, so their
 * monitor, their throttle and our take-off lever all fly to it;
 * <li>what we wrote last is remembered in the record ({@code moduleData("cybermanmod").course}); when their
 * destination no longer matches it, someone set it on their side since, and it wins until our controls move again
 * ({@link #theirsIsNewer}).
 * </ul>
 * Only the destination's dimension, block and heading are shared; time travel stays ours (fixed at take-off).
 */
final class CybermanCourse {

    private static final String COURSE = "course";

    /** A destination as their machine holds it. */
    record Course(ResourceKey<Level> dimension, BlockPos pos, float heading) {

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("dimension", dimension.location().toString());
            tag.putLong("pos", pos.asLong());
            tag.putFloat("heading", heading);
            return tag;
        }

        static Optional<Course> load(CompoundTag tag) {
            ResourceLocation dim = ResourceLocation.tryParse(tag.getString("dimension"));
            if (dim == null || !tag.contains("pos")) {
                return Optional.empty();
            }
            return Optional.of(new Course(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(tag.getLong("pos")),
                    tag.getFloat("heading")));
        }

        /** Their machine's destination, if one is set. */
        static Optional<Course> of(TardisSavedData.Machine m) {
            return m.selectedDimension == null || m.selectedPos == null ? Optional.empty()
                    : Optional.of(new Course(m.selectedDimension, m.selectedPos.immutable(), m.selectedHeading));
        }

        void applyTo(MinecraftServer server, TardisSavedData.Machine m) {
            m.selectedDimension = dimension;
            m.selectedPos = pos;
            m.selectedHeading = heading;
            TardisSavedData.get(server).setDirty();
        }
    }

    private CybermanCourse() {}

    static void register() {
        ConsoleControls.addCourseListener(CybermanCourse::follow);
        ConsoleControls.addReadoutPart(CybermanCourse::readout);
    }

    /**
     * Our monitor for a TARDIS of theirs: the Outside side's state is their machine's (our record only knows where it
     * last landed), and the Where/When sides say when a destination typed on their monitor will be flown instead of
     * our controls' target.
     */
    static void readout(MinecraftServer server, TardisRecord tardis, ConsoleBlockEntity console, int side,
            List<String> lines) {
        Optional<TardisSavedData.Machine> found = CybermanLink.machine(server, tardis);
        if (found.isEmpty()) {
            return;
        }
        TardisSavedData.Machine m = found.get();
        if (side == 0 && !Vortex.inVortex(tardis)) {
            String state = "State\t" + (m.phase == null ? "-" : m.phase.name().toLowerCase(Locale.ROOT).replace('_', ' '))
                    + ", hull " + m.procedure.hull + "%";
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).startsWith("State\t")) {
                    lines.set(i, state);
                }
            }
        }
        if ((side == 1 || side == 2 || side == 4) && theirsIsNewer(tardis, m)) {
            Course c = Course.of(m).orElseThrow();
            lines.add("Monitor set\t" + c.pos().getX() + " " + c.pos().getY() + " " + c.pos().getZ());
            lines.add("\t" + c.dimension().location() + " (flown next)");
        }
    }

    /** After one of our controls was used: their destination follows our aim if our aim moved. */
    static void follow(MinecraftServer server, TardisRecord tardis, ConsoleBlockEntity console,
            Optional<ServerPlayer> player) {
        Optional<TardisSavedData.Machine> found = CybermanLink.machine(server, tardis);
        if (found.isEmpty()) {
            return;
        }
        TardisSavedData.Machine m = found.get();
        if (m.travelling() || m.procedure.active) {
            return; // their destination is fixed for the flight under way
        }
        Optional<Course> ours = ours(server, tardis, console, m, player, false);
        if (ours.isEmpty() || ours.equals(pushed(tardis))) {
            return; // our controls aim where they did: a course typed on their side since stays
        }
        ours.get().applyTo(server, m);
        remember(tardis, ours.get());
    }

    /**
     * Where our console aims, as their machine would hold it: the present world (time travel picks the past world at
     * take-off), the target block, and the facing compass's heading (else the heading their destination has).
     */
    static Optional<Course> ours(MinecraftServer server, TardisRecord tardis, ConsoleBlockEntity console,
            TardisSavedData.Machine m, Optional<ServerPlayer> player, boolean loadTerrain) {
        return ConsoleControls.aim(server, tardis, console, player, loadTerrain)
                .filter(aim -> !TardisDimensions.isInterior(aim.dimension()))
                .map(aim -> new Course(PastWorlds.present(server, aim.dimension()), aim.pos().immutable(),
                        aim.facing().map(d -> d.toYRot()).orElse(m.selectedHeading)));
    }

    /** True when their destination was set on their side (their monitor, buttons) after our controls last moved. */
    static boolean theirsIsNewer(TardisRecord tardis, TardisSavedData.Machine m) {
        Optional<Course> theirs = Course.of(m);
        return theirs.isPresent() && !samePlace(theirs, pushed(tardis));
    }

    /** Remembers what we wrote onto their machine (the take-off lever writes a fuller aim than {@link #follow}). */
    static void remember(TardisRecord tardis, Course course) {
        CompoundTag tag = tardis.moduleData(CybermanLink.MODULE);
        tag.put(COURSE, course.save());
        tardis.setModuleData(CybermanLink.MODULE, tag);
    }

    static Optional<Course> pushed(TardisRecord tardis) {
        CompoundTag tag = tardis.moduleData(CybermanLink.MODULE);
        return tag.contains(COURSE) ? Course.load(tag.getCompound(COURSE)) : Optional.empty();
    }

    private static boolean samePlace(Optional<Course> a, Optional<Course> b) {
        return a.isPresent() && b.isPresent() && a.get().dimension().equals(b.get().dimension())
                && a.get().pos().equals(b.get().pos()) && Objects.equals(a.get().heading(), b.get().heading());
    }
}
