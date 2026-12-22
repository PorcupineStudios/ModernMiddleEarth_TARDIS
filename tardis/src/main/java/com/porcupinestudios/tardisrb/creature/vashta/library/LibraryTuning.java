package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * The Great Library's numbers and its last expedition, from {@code data/<ns>/tardis/great_library/settings.json}.
 * Reloads with {@code /reload}; crews are read when a library is built.
 */
public record LibraryTuning(Lights lights, Core core, Purge purge, Request request, Hive hive, int ticketRange,
        List<Crew> crew) {
    /**
     * @param hold ticks a floor stays lit, at the room farthest from its nest (half that beside the nest)
     * @param spread ticks between a room lighting and the next one on
     * @param flicker ticks of flickering before a room goes dark
     * @param anger how much switching on angers the hive
     */
    public record Lights(int hold, int spread, int flicker, double anger) {
        static final Lights DEFAULT = new Lights(3600, 8, 160, 8);
        static final Codec<Lights> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(20, 10_000_000).optionalFieldOf("hold", DEFAULT.hold).forGetter(Lights::hold),
                Codec.intRange(0, 1200).optionalFieldOf("spread", DEFAULT.spread).forGetter(Lights::spread),
                Codec.intRange(0, 12_000).optionalFieldOf("flicker", DEFAULT.flicker).forGetter(Lights::flicker),
                Codec.doubleRange(0, 100).optionalFieldOf("anger", DEFAULT.anger).forGetter(Lights::anger))
                .apply(i, Lights::new));
    }

    /**
     * @param saves people the core can save when it wakes
     * @param mostSaves the most it can hold ready
     * @param books books it takes to make room for one more
     */
    public record Core(int saves, int mostSaves, int books) {
        static final Core DEFAULT = new Core(2, 5, 16);
        static final Codec<Core> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 1000).optionalFieldOf("saves", DEFAULT.saves).forGetter(Core::saves),
                Codec.intRange(0, 1000).optionalFieldOf("most_saves", DEFAULT.mostSaves).forGetter(Core::mostSaves),
                Codec.intRange(1, 2304).optionalFieldOf("books", DEFAULT.books).forGetter(Core::books))
                .apply(i, Core::new));
    }

    /**
     * Lighting the whole library for good.
     *
     * @param ticks how long it takes
     * @param every ticks between swarms coming for each reader
     * @param mass each one's mass
     * @param grace ticks the library may stand empty of readers before it fails
     */
    public record Purge(int ticks, int every, float mass, int grace) {
        static final Purge DEFAULT = new Purge(3600, 120, 10, 400);
        static final Codec<Purge> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(20, 10_000_000).optionalFieldOf("ticks", DEFAULT.ticks).forGetter(Purge::ticks),
                Codec.intRange(1, 72_000).optionalFieldOf("every", DEFAULT.every).forGetter(Purge::every),
                Codec.floatRange(1, 1000).optionalFieldOf("mass", DEFAULT.mass).forGetter(Purge::mass),
                Codec.intRange(0, 72_000).optionalFieldOf("grace", DEFAULT.grace).forGetter(Purge::grace))
                .apply(i, Purge::new));
    }

    /**
     * Books asked of the core: enchantments from {@code #tardis_rb:great_library}.
     *
     * @param titles how many it offers a day
     * @param levels experience levels each costs
     * @param perLevel and this many more per level of the enchantment
     */
    public record Request(int titles, int levels, int perLevel) {
        static final Request DEFAULT = new Request(3, 6, 4);
        static final Codec<Request> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 6).optionalFieldOf("titles", DEFAULT.titles).forGetter(Request::titles),
                Codec.intRange(0, 1000).optionalFieldOf("levels", DEFAULT.levels).forGetter(Request::levels),
                Codec.intRange(0, 1000).optionalFieldOf("per_level", DEFAULT.perLevel).forGetter(Request::perLevel))
                .apply(i, Request::new));
    }

    /**
     * @param top the hive's strength on the top floor, 0 to 1
     * @param deeper how much stronger each floor down
     */
    public record Hive(double top, double deeper) {
        static final Hive DEFAULT = new Hive(0.35, 0.25);
        static final Codec<Hive> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1).optionalFieldOf("top", DEFAULT.top).forGetter(Hive::top),
                Codec.doubleRange(0, 1).optionalFieldOf("deeper", DEFAULT.deeper).forGetter(Hive::deeper))
                .apply(i, Hive::new));
    }

    /** Someone who came to find out what happened here: what their suit still says, and the log they left. */
    public record Crew(Component name, List<Component> words, String title, List<Component> pages) {
        static final Codec<Crew> CODEC = RecordCodecBuilder.create(i -> i.group(
                ComponentSerialization.CODEC.fieldOf("name").forGetter(Crew::name),
                ComponentSerialization.CODEC.listOf().optionalFieldOf("words", List.of()).forGetter(Crew::words),
                Codec.string(0, 32).fieldOf("title").forGetter(Crew::title),
                ComponentSerialization.CODEC.listOf().optionalFieldOf("pages", List.of()).forGetter(Crew::pages))
                .apply(i, Crew::new));

        ItemStack log() {
            ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
            book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(title),
                    name.getString(), 0, pages.stream().map(Filterable::passThrough).toList(), true));
            return book;
        }
    }

    public static final LibraryTuning DEFAULT = new LibraryTuning(Lights.DEFAULT, Core.DEFAULT, Purge.DEFAULT,
            Request.DEFAULT, Hive.DEFAULT, 100, List.of());

    public static final Codec<LibraryTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Lights.CODEC.optionalFieldOf("lights", Lights.DEFAULT).forGetter(LibraryTuning::lights),
            Core.CODEC.optionalFieldOf("core", Core.DEFAULT).forGetter(LibraryTuning::core),
            Purge.CODEC.optionalFieldOf("purge", Purge.DEFAULT).forGetter(LibraryTuning::purge),
            Request.CODEC.optionalFieldOf("request", Request.DEFAULT).forGetter(LibraryTuning::request),
            Hive.CODEC.optionalFieldOf("hive", Hive.DEFAULT).forGetter(LibraryTuning::hive),
            Codec.intRange(1, 1000).optionalFieldOf("ticket_range", DEFAULT.ticketRange)
                    .forGetter(LibraryTuning::ticketRange),
            Crew.CODEC.listOf().optionalFieldOf("crew", List.of()).forGetter(LibraryTuning::crew))
            .apply(i, LibraryTuning::new));

    private static final CodecJsonLoader<LibraryTuning> LOADER = new CodecJsonLoader<>("tardis/great_library", CODEC);

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static LibraryTuning get() {
        LibraryTuning t = LOADER.entries().get(TardisRB.id("settings"));
        return t != null ? t : LOADER.entries().values().stream().reduce((a, b) -> b).orElse(DEFAULT);
    }
}
