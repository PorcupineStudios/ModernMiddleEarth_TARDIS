package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryMemory.Entry;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryMemory.Phase;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryNet.Option;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Cell;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Room;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/** What the courtesy nodes and the core say. The client only ever names an option; everything is checked here. */
public final class LibraryTalk {
    private static final double REACH = 8;
    private static final TagKey<Enchantment> TITLES = TagKey.create(Registries.ENCHANTMENT,
            TardisRB.id("great_library"));

    private LibraryTalk() {}

    static void open(ServerPlayer p, BlockPos at) {
        choose(p, at, "");
    }

    static void choose(ServerPlayer p, BlockPos at, String option) {
        ServerLevel level = p.serverLevel();
        if (p.isSpectator() || !p.isAlive() || p.distanceToSqr(at.getCenter()) > REACH * REACH) {
            return;
        }
        BlockState state = level.getBlockState(at);
        Library lib = Libraries.at(level, at).orElse(null);
        if (state.is(LibraryContent.NODE.get())) {
            page(p, at, "node", lib == null ? line("node.lost", "This node is not in its library. It is sorry.")
                    : node(p, lib, lib.cell(at).orElseThrow(), option), lib == null ? List.of() : List.of(
                    option("volumes", "Which books are missing?"), option("lights", "Where are the lights?"),
                    option("down", "How do I go on?"), option("shadows", "Who else is here?"),
                    option("story", "What happened here?")));
        } else if (state.is(LibraryContent.CORE.get()) && lib != null && at.equals(lib.core())) {
            core(p, lib, at, option);
        }
    }

    private static void page(ServerPlayer p, BlockPos at, String title, Component said, List<Option> options) {
        PacketDistributor.sendToPlayer(p, new LibraryNet.Page(at, line(title + ".title", title.equals("node")
                ? "Courtesy Node" : "Library Core"), said, options));
    }

    private static Option option(String id, String text, Object... args) {
        return new Option(id, line("say." + id, text, args), true);
    }

    private static Component line(String key, String text, Object... args) {
        return Libraries.line(key, text, args);
    }

    // ------------------------------------------------------------------ nodes

    static Component node(ServerPlayer p, Library lib, Cell here, String option) {
        LibraryPlan plan = lib.plan();
        Entry e = LibraryMemory.get(p.server).of(lib);
        ServerLevel level = p.serverLevel();
        return switch (option) {
            case "volumes" -> plan.volumes().stream().filter(v -> !e.returned.contains(v.index()))
                    .min(Comparator.comparingInt(v -> Math.abs(v.cell().floor() - here.floor())))
                    .map(v -> v.cell().floor() == here.floor()
                            ? line("node.volume", "Index volume %s is overdue. It was last seen on marked shelf %s. %s",
                                    v.index() + 1, v.number(), way(plan, here, v.cell()))
                            : line("node.volume.floor", "Index volume %s is overdue. It was last seen on marked shelf %s, "
                                    + "on floor %s.", v.index() + 1, v.number(), v.cell().floor() + 1))
                    .orElseGet(() -> line("node.volume.none", "The index is complete. Thank you for returning it. "
                            + "The core will see you now."));
            case "lights" -> {
                long left = LibraryLights.left(e, here.floor(), Libraries.now(level));
                yield left > 0 ? line("node.lights.on", "The lamps on this floor will fail in %s seconds. They fail "
                        + "first beside the nest.", left / 20)
                        : line("node.lights", "The lighting desk for this floor is in room %s. %s",
                                plan.find(here.floor(), Room.LIGHTS).orElseThrow().number(),
                                way(plan, here, plan.find(here.floor(), Room.LIGHTS).orElseThrow()));
            }
            case "down" -> {
                boolean last = here.floor() == plan.floors() - 1;
                Cell to = plan.find(here.floor(), last ? Room.RETURNS : Room.STAIRS).orElseThrow();
                yield line(last ? "node.returns" : "node.down", last ? "This is the lowest floor. The returns desk is in "
                        + "room %s, before the vault. %s" : "The stairs down are in room %s. %s", to.number(),
                        way(plan, here, to));
            }
            case "shadows" -> line("node.shadows", "There are %s readers in this library. There are %s shadows on this "
                    + "floor that belong to nobody. Please count yours.", Libraries.readers(level, lib).size(),
                    Libraries.count(level, lib, here.floor(), s -> true));
            case "story" -> line("node.story." + Math.floorMod(plan.seed(here), 3), List.of(
                    "Every book was printed on paper from one forest. The forest came with them. We closed the doors so "
                            + "that it could not leave.",
                    "The last message sent to all readers was: run. The one after it was: for heaven's sake, count the "
                            + "shadows. This library apologises for the tone.",
                    "The core saved the readers there was time to save. It is full of them. It would like the lights back "
                            + "on, or it would like to be let alone. It has not decided.")
                    .get((int) Math.floorMod(plan.seed(here), 3)));
            default -> line("node.greeting", "Welcome to the Library. You are in room %s. Please keep to the light. How "
                    + "may this node help?", here.number());
        };
    }

    private static Component way(LibraryPlan plan, Cell from, Cell to) {
        return plan.way(from, to).map(w -> line("way", "Leave by the %s door. Rooms to go: %s.",
                line("way." + w.first().name().toLowerCase(java.util.Locale.ROOT),
                        w.first().name().toLowerCase(java.util.Locale.ROOT)), w.rooms()))
                .orElseGet(() -> line("way.here", "You are standing in it."));
    }

    // ------------------------------------------------------------------ the core

    private static void core(ServerPlayer p, Library lib, BlockPos at, String option) {
        LibraryMemory memory = LibraryMemory.get(p.server);
        LibraryTuning.Core t = LibraryTuning.get().core();
        Phase phase = memory.of(lib).phase;
        if (phase == Phase.SEALED) {
            // somebody got in without the index: the core sleeps on
            page(p, at, "core", line("core.asleep", "It does not wake. %s of %s volumes of its index are back.",
                    memory.of(lib).returned.size(), lib.plan().volumes().size()), List.of());
            return;
        }
        Component said = switch (option) {
            case "books" -> donate(p, lib, t);
            case "light" -> line("core.light", "All of it, for good? It takes me %s seconds. They will all come for you. "
                    + "Someone living must stay inside, or I stop.", LibraryTuning.get().purge().ticks() / 20);
            case "leave" -> line("core.leave", "They were trees before they were books. If you leave them this place, they "
                    + "will never touch those of you who stand here now. No lamp will burn here again.");
            case "light!" -> {
                Libraries.light(p, lib);
                yield line("core.light.done", "Then stay by me, or run. But stay inside.");
            }
            case "leave!" -> {
                Libraries.leave(p, lib);
                yield line("core.leave.done", "It is quiet. I had forgotten that it could be.");
            }
            default -> option.startsWith("title/") ? lend(p, lib, option.substring(6)) : greeting(memory.of(lib).phase);
        };
        phase = memory.of(lib).phase;
        List<Option> options = new ArrayList<>();
        if (option.equals("light") && phase == Phase.AWAKE || option.equals("leave") && phase == Phase.AWAKE) {
            options.add(option(option + "!", option.equals("light") ? "Light it. All of it." : "It is theirs."));
            options.add(option("back", "Not yet."));
        } else {
            for (Title title : titles(p.serverLevel(), lib)) {
                options.add(new Option("title/" + title.id(), line("say.title", "%s (%s levels, 1 book)",
                        Enchantment.getFullname(title.enchantment(), title.level()).copy().withStyle(
                                net.minecraft.ChatFormatting.WHITE), title.cost()),
                        p.isCreative() || p.experienceLevel >= title.cost() && has(p, 1)));
            }
            int saves = memory.of(lib).saves;
            options.add(new Option("books", line("say.books", "Give %s books: room to save one more (%s of %s)", t.books(),
                    saves, t.mostSaves()), saves < t.mostSaves() && (p.isCreative() || has(p, t.books()))));
            if (phase == Phase.AWAKE) {
                options.add(option("light", "Turn every light back on"));
                options.add(option("leave", "Leave the Library to them"));
            } else if (phase == Phase.THEIRS && !com.porcupinestudios.tardisrb.creature.vashta.HiveMemory.get(p.server)
                    .pledged(lib.id(), p.getUUID())) {
                options.add(option("leave!", "Let me be one they know"));
            }
        }
        page(p, at, "core", said, options);
    }

    private static Component greeting(Phase phase) {
        return switch (phase) {
            case PURGING -> line("core.purging", "Do not talk to me. Do not stand still.");
            case LIT -> line("core.lit", "It is bright. There are readers again. What would you like to read?");
            case THEIRS -> line("core.theirs", "Speak softly. They are growing.");
            default -> line("core.awake", "You brought back my index. I have every book ever written, and everyone I could "
                    + "save. If you fall here now I will catch you, while I have room.");
        };
    }

    /**
     * A title on loan today.
     *
     * @param cost experience levels
     */
    record Title(Holder<Enchantment> enchantment, int level, int cost) {
        String id() {
            return enchantment.unwrapKey().orElseThrow().location().toString();
        }
    }

    /** Today's titles: worked out from the library and the day, the same for everyone. */
    static List<Title> titles(ServerLevel level, Library lib) {
        LibraryTuning.Request t = LibraryTuning.get().request();
        List<Holder<Enchantment>> all = new ArrayList<>();
        level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getTagOrEmpty(TITLES).forEach(all::add);
        all.sort(Comparator.comparing(h -> h.unwrapKey().orElseThrow().location()));
        Collections.shuffle(all, new Random(lib.id() * 31 + Libraries.now(level) / 24_000));
        return all.stream().limit(t.titles()).map(h -> new Title(h, h.value().getMaxLevel(),
                t.levels() + t.perLevel() * h.value().getMaxLevel())).toList();
    }

    private static Component lend(ServerPlayer p, Library lib, String id) {
        Title title = titles(p.serverLevel(), lib).stream().filter(t -> t.id().equals(id)).findFirst().orElse(null);
        if (title == null) {
            return line("core.returned", "That one has gone back to its shelf. Ask me for another.");
        }
        if (!p.isCreative()) {
            if (p.experienceLevel < title.cost() || !has(p, 1)) {
                return line("core.price", "I need blank pages, and something you have learned.");
            }
            take(p, 1);
            p.giveExperienceLevels(-title.cost());
        }
        ItemStack book = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(title.enchantment(),
                title.level()));
        if (!p.getInventory().add(book)) {
            p.drop(book, false);
        }
        Libraries.sound(p.serverLevel(), lib.core(), SoundEvents.BOOK_PAGE_TURN, 1);
        return line("core.lent", "Here. It is a first edition; they all are.");
    }

    private static Component donate(ServerPlayer p, Library lib, LibraryTuning.Core t) {
        LibraryMemory memory = LibraryMemory.get(p.server);
        if (memory.of(lib).saves >= t.mostSaves()) {
            return line("core.full", "I can hold no more ready.");
        }
        if (!p.isCreative()) {
            if (!has(p, t.books())) {
                return line("core.price", "I need blank pages, and something you have learned.");
            }
            take(p, t.books());
        }
        memory.change(lib).saves++;
        return line("core.room", "Room for %s of you. Try not to need it.", memory.of(lib).saves);
    }

    private static boolean has(ServerPlayer p, int books) {
        return p.getInventory().countItem(Items.BOOK) >= books;
    }

    private static void take(ServerPlayer p, int books) {
        p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.BOOK), books, p.inventoryMenu.getCraftSlots());
    }
}
