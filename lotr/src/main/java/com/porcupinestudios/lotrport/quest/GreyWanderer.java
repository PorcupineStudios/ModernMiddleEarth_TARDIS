package com.porcupinestudios.lotrport.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.NpcData;
import com.porcupinestudios.lotrport.progress.Achievements;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * LOTR's Grey Wanderer and his welcome quest (LOTRGreyWandererTracker, LOTRMiniQuestWelcome). He comes to each
 * player soon after their first spawn, and while the player hasn't finished his quest he comes back
 * {@link Settings#returnTicks} (10 minutes) after he was last seen. Talking to him walks the player through LOTR's
 * lines: he gives the Red Book, asks them to open it, explains the map, peoples and alignment, gives three small
 * pouches and says farewell, which finishes the quest ("Looking for an Adventure"). Legacy's steps that waited for the
 * map and alignment keys are talks here. Tuning: {@code data/lotr_port/grey_wanderer/settings.json}.
 */
public final class GreyWanderer {
    /** Talked to him once: he asked whether they want an adventure. */
    public static final int OFFERED = 1;
    /** He gave the Red Book and waits for the player to open it. */
    public static final int READ_BOOK = 2;
    /** The talks after the book, up to the pouches. */
    public static final int BOOK_READ = 3;
    public static final int GIVE_POUCHES = 9;
    public static final int FAREWELL = 10;
    public static final int DONE = 11;

    /**
     * The quest's tuning.
     *
     * @param npc the NPC type that comes
     * @param dimensions the worlds he comes to (empty: any)
     * @param firstDelayTicks after a player's first spawn, how long before he arrives
     * @param returnTicks while the quest isn't done, how long after he was last seen he comes again
     * @param minDistance nearest he appears to the player, in blocks
     * @param maxDistance farthest he appears to the player, in blocks
     * @param speech his speech bank (moods {@code welcome}, {@code arrive}, {@code quest})
     * @param bookGifts what he gives with the book, one stack each
     * @param pouchGifts what he gives near the end, one stack each
     */
    public record Settings(ResourceLocation npc, List<ResourceLocation> dimensions, int firstDelayTicks,
            int returnTicks, int minDistance, int maxDistance, ResourceLocation speech,
            List<ResourceLocation> bookGifts, List<ResourceLocation> pouchGifts) {
        public static final Settings DEFAULT = new Settings(LotrPort.id("gandalf"),
                List.of(LotrPort.id("middle_earth")), 100, 12000, 4, 16, LotrPort.id("char/gandalf"),
                List.of(LotrPort.id("red_book")),
                List.of(LotrPort.id("small_pouch"), LotrPort.id("small_pouch"), LotrPort.id("small_pouch")));

        public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("npc", DEFAULT.npc).forGetter(Settings::npc),
                ResourceLocation.CODEC.listOf().optionalFieldOf("dimensions", DEFAULT.dimensions)
                        .forGetter(Settings::dimensions),
                Codec.INT.optionalFieldOf("first_delay_ticks", DEFAULT.firstDelayTicks)
                        .forGetter(Settings::firstDelayTicks),
                Codec.INT.optionalFieldOf("return_ticks", DEFAULT.returnTicks).forGetter(Settings::returnTicks),
                Codec.INT.optionalFieldOf("min_distance", DEFAULT.minDistance).forGetter(Settings::minDistance),
                Codec.INT.optionalFieldOf("max_distance", DEFAULT.maxDistance).forGetter(Settings::maxDistance),
                ResourceLocation.CODEC.optionalFieldOf("speech", DEFAULT.speech).forGetter(Settings::speech),
                ResourceLocation.CODEC.listOf().optionalFieldOf("book_gifts", DEFAULT.bookGifts)
                        .forGetter(Settings::bookGifts),
                ResourceLocation.CODEC.listOf().optionalFieldOf("pouch_gifts", DEFAULT.pouchGifts)
                        .forGetter(Settings::pouchGifts))
                .apply(i, Settings::new));
    }

    private static final CodecJsonLoader<Settings> SETTINGS = new CodecJsonLoader<>("grey_wanderer", Settings.CODEC);

    private GreyWanderer() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(SETTINGS));
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.tickCount % 20 == 0) {
                tick(p);
            }
        });
    }

    public static Settings settings() {
        return SETTINGS.entries().getOrDefault(LotrPort.id("settings"), Settings.DEFAULT);
    }

    public static WelcomeQuest state(ServerPlayer player) {
        return player.getData(LotrRegistries.WELCOME_QUEST);
    }

    public static void setState(ServerPlayer player, WelcomeQuest state) {
        player.setData(LotrRegistries.WELCOME_QUEST, state);
    }

    private static long now(ServerPlayer player) {
        return player.server.overworld().getGameTime();
    }

    /** Once a second per player: keeps track of their wanderer, and sends him when he's due. */
    static void tick(ServerPlayer player) {
        tick(player, settings(), GreyWanderer::arrive);
    }

    /** {@link #tick(ServerPlayer)} with the given tuning and way of bringing him (GameTests). */
    public static void tick(ServerPlayer player, Settings s,
            java.util.function.Function<ServerPlayer, Optional<LotrNpc>> arrive) {
        WelcomeQuest q = state(player);
        if (q.done() || player.isSpectator()) {
            return;
        }
        long now = now(player);
        if (q.nextVisit() < 0) {
            q = q.withVisit(now + s.firstDelayTicks(), Optional.empty()); // their first spawn
            setState(player, q);
        }
        if (q.wanderer().isPresent()) {
            Entity e = player.serverLevel().getEntity(q.wanderer().get());
            if (e != null && e.isAlive()) {
                // still here: he comes again only once he has been gone a while
                setState(player, q.withVisit(Math.max(q.nextVisit(), now + s.returnTicks()), q.wanderer()));
                return;
            }
            q = q.withVisit(q.nextVisit(), Optional.empty());
            setState(player, q);
        }
        if (now >= q.nextVisit() && (s.dimensions().isEmpty()
                || s.dimensions().contains(player.level().dimension().location()))) {
            arrive.apply(player).ifPresent(npc -> setState(player,
                    state(player).withVisit(now + s.returnTicks(), Optional.of(npc.getUUID()))));
        }
    }

    /** Sends the wanderer to the player now (as LOTR's tracker: 4 to 16 blocks away, on open ground). */
    public static Optional<LotrNpc> arrive(ServerPlayer player) {
        Settings s = settings();
        ServerLevel level = player.serverLevel();
        var rand = player.getRandom();
        for (int attempt = 0; attempt < 32; attempt++) {
            float angle = rand.nextFloat() * Mth.TWO_PI;
            int r = Mth.randomBetweenInclusive(rand, s.minDistance(), Math.max(s.minDistance(), s.maxDistance()));
            int x = Mth.floor(player.getX() + r * Mth.cos(angle));
            int z = Mth.floor(player.getZ() + r * Mth.sin(angle));
            if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
                continue;
            }
            BlockPos feet = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (!level.getBlockState(feet.below()).isSolidRender(level, feet.below())
                    || !level.getFluidState(feet).isEmpty()
                    || !level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                continue;
            }
            Optional<LotrNpc> npc = LotrNpc.spawn(level, s.npc(), x + 0.5, feet.getY(), z + 0.5);
            if (npc.isEmpty()) {
                return npc; // no such NPC type in the data
            }
            LotrNpc w = npc.get();
            w.setPersistenceRequired();
            w.getLookControl().setLookAt(player);
            line(s, "arrive", player).ifPresent(l -> player.sendSystemMessage(
                    Component.literal("<").append(w.getDisplayName()).append("> " + l)));
            w.playSound(SoundEvents.CHICKEN_EGG, 2f, 0.5f + rand.nextFloat() * 0.5f);
            level.sendParticles(ParticleTypes.POOF, w.getX(), w.getY() + w.getBbHeight() / 2, w.getZ(), 20,
                    w.getBbWidth(), w.getBbHeight() / 2, w.getBbWidth(), 0.02);
            return npc;
        }
        return Optional.empty();
    }

    /**
     * A player talks to the wanderer: the next step of the welcome quest. Returns false when the quest is done (he
     * just chats).
     */
    public static boolean talk(LotrNpc npc, ServerPlayer player) {
        WelcomeQuest q = state(player);
        if (q.done()) {
            return false;
        }
        Settings s = settings();
        int stage = q.stage();
        String said;
        int next = stage;
        switch (stage) {
            case 0 -> {
                said = join(quest(s, 2, player), "");
                next = OFFERED;
            }
            case OFFERED -> {
                give(player, s.bookGifts());
                said = join(quest(s, 3, player), quest(s, 4, player));
                next = READ_BOOK;
            }
            case READ_BOOK -> said = quest(s, 4, player);
            case GIVE_POUCHES -> {
                give(player, s.pouchGifts());
                said = quest(s, 11, player);
                next = FAREWELL;
            }
            case FAREWELL -> {
                said = quest(s, 12, player);
                next = DONE;
            }
            default -> {
                // BOOK_READ..8: LOTR's lines on the book, the map, the peoples, alignment and the faction guide
                said = quest(s, stage + 2, player);
                next = stage + 1;
            }
        }
        if (!said.isEmpty()) {
            npc.say(Component.literal(said), player);
        }
        setState(player, state(player).withStage(next));
        if (next == DONE) {
            Achievements.grant(player, "doGreyQuest");
        }
        player.displayClientMessage(objective(next), true);
        return true;
    }

    /** The Red Book was opened: the step that waits for it is done. */
    public static void openedBook(ServerPlayer player) {
        WelcomeQuest q = state(player);
        if (q.stage() == READ_BOOK) {
            setState(player, q.withStage(BOOK_READ));
            player.displayClientMessage(objective(BOOK_READ), true);
        }
    }

    /** What the player should do next, for the action bar and the Red Book. */
    public static Component objective(int stage) {
        if (stage >= DONE) {
            return Component.translatableWithFallback("quest.lotr_port.welcome.done",
                    "You have finished the Grey Wanderer's quest");
        }
        if (stage == READ_BOOK) {
            return Component.translatableWithFallback("quest.lotr_port.welcome.book",
                    "Open the Red Book (use it from your hand)");
        }
        return Component.translatableWithFallback("quest.lotr_port.welcome.speak", "Speak to the Grey Wanderer");
    }

    /** The quest's progress shown in the Red Book while it is open: stage, out of how many. */
    public static int stages() {
        return DONE;
    }

    private static void give(ServerPlayer player, List<ResourceLocation> items) {
        for (ResourceLocation id : items) {
            var item = BuiltInRegistries.ITEM.get(id);
            if (item == Items.AIR) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
    }

    /** LOTR's quest speech, numbered from 1 as LOTRSpeech.getSpeechAtLine did (line 1 is the bank's !RANDOM). */
    private static String quest(Settings s, int line, ServerPlayer player) {
        List<String> lines = NpcData.speech(s.speech(), "quest");
        return line >= 1 && line <= lines.size()
                ? lines.get(line - 1).replace("#", player.getGameProfile().getName()) : "";
    }

    private static Optional<String> line(Settings s, String mood, ServerPlayer player) {
        List<String> lines = NpcData.speech(s.speech(), mood);
        if (lines.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(lines.get(player.getRandom().nextInt(lines.size()))
                .replace("#", player.getGameProfile().getName()));
    }

    private static String join(String a, String b) {
        return a.isEmpty() ? b : b.isEmpty() ? a : a + " " + b;
    }

    /** For tests and commands: forget the player's quest, so he comes again as for a new player. */
    public static void reset(ServerPlayer player) {
        setState(player, WelcomeQuest.EMPTY);
    }

}
