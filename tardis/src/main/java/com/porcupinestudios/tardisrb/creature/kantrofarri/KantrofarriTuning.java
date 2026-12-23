package com.porcupinestudios.tardisrb.creature.kantrofarri;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** The dream crabs' numbers: {@code data/tardis_rb/tardis/kantrofarri/settings/main.json}, reloaded by {@code /reload}. */
public record KantrofarriTuning(Mind mind, Crab crab, Feeding feeding, Dreaming dream, Night night,
        List<String> worlds) {
    /**
     * The crabs that come to a bed.
     *
     * @param chance that one is on your face when you wake
     * @param hidden what is left of that chance under a blank band
     */
    public record Night(double chance, double hidden) {
        static final Night DEFAULT = new Night(0.15, 0.25);
        static final Codec<Night> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1).optionalFieldOf("chance", DEFAULT.chance).forGetter(Night::chance),
                Codec.doubleRange(0, 1).optionalFieldOf("hidden", DEFAULT.hidden).forGetter(Night::hidden))
                .apply(i, Night::new));
    }

    /** Whether dream crabs live in a world: {@code worlds} holds dimension ids, or {@code namespace:*} for a mod's all. */
    public boolean livesIn(ResourceKey<Level> world) {
        ResourceLocation id = world.location();
        return worlds.contains(id.toString()) || worlds.contains(id.getNamespace() + ":*");
    }

    /**
     * How thoughts give players away.
     *
     * @param range blocks at which seeing a crab puts it in your mind, and at which a crab can feel that
     * @param stare thought gained a second looking straight at one up close
     * @param carried thought gained a second carrying one in a jar
     * @param named thought gained by saying one of {@code words} in chat, or hearing it said
     * @param earshot blocks at which chat is heard
     * @param fade thought lost a second
     * @param busyFade thought lost a second while busy
     * @param busyTicks how long an action keeps a mind busy
     * @param notice thought at which a crab knows you are there
     * @param lose thought under which it loses you again
     * @param hidden what is left of every gain under a blank band
     */
    public record Mind(double range, double stare, double carried, double named, double earshot, double fade,
            double busyFade, int busyTicks, double notice, double lose, double hidden, List<String> words) {
        static final Mind DEFAULT = new Mind(24, 0.55, 0.03, 0.35, 16, 0.06, 0.2, 50, 0.5, 0.12, 0.25,
                List.of("crab", "kantrofarri"));
        static final Codec<Mind> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(Mind::range),
                Codec.DOUBLE.optionalFieldOf("stare", DEFAULT.stare).forGetter(Mind::stare),
                Codec.DOUBLE.optionalFieldOf("carried", DEFAULT.carried).forGetter(Mind::carried),
                Codec.DOUBLE.optionalFieldOf("named", DEFAULT.named).forGetter(Mind::named),
                Codec.DOUBLE.optionalFieldOf("earshot", DEFAULT.earshot).forGetter(Mind::earshot),
                Codec.DOUBLE.optionalFieldOf("fade", DEFAULT.fade).forGetter(Mind::fade),
                Codec.DOUBLE.optionalFieldOf("busy_fade", DEFAULT.busyFade).forGetter(Mind::busyFade),
                Codec.INT.optionalFieldOf("busy_ticks", DEFAULT.busyTicks).forGetter(Mind::busyTicks),
                Codec.DOUBLE.optionalFieldOf("notice", DEFAULT.notice).forGetter(Mind::notice),
                Codec.DOUBLE.optionalFieldOf("lose", DEFAULT.lose).forGetter(Mind::lose),
                Codec.DOUBLE.optionalFieldOf("hidden", DEFAULT.hidden).forGetter(Mind::hidden),
                Codec.STRING.listOf().optionalFieldOf("words", DEFAULT.words).forGetter(Mind::words))
                .apply(i, Mind::new));
    }

    /**
     * The crab in the open.
     *
     * @param wakeTicks uncurling
     * @param leap blocks from which it leaps
     * @param leapCooldown ticks between leaps
     * @param gripTicks how long a grab can still be fought off
     * @param helmetTicks added to that by a helmet, which it also scrapes for {@code helmetWear} durability
     * @param struggles sneak presses that throw it off
     * @param restTicks with nobody thinking of it, ticks until it curls up again
     * @param mobReach blocks at which it takes a creature that can host it
     */
    public record Crab(int wakeTicks, double leap, int leapCooldown, int gripTicks, int helmetTicks, int helmetWear,
            int struggles, int restTicks, double mobReach) {
        static final Crab DEFAULT = new Crab(25, 4.5, 45, 40, 25, 30, 9, 240, 7);
        static final Codec<Crab> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("wake_ticks", DEFAULT.wakeTicks).forGetter(Crab::wakeTicks),
                Codec.DOUBLE.optionalFieldOf("leap", DEFAULT.leap).forGetter(Crab::leap),
                Codec.INT.optionalFieldOf("leap_cooldown", DEFAULT.leapCooldown).forGetter(Crab::leapCooldown),
                Codec.INT.optionalFieldOf("grip_ticks", DEFAULT.gripTicks).forGetter(Crab::gripTicks),
                Codec.INT.optionalFieldOf("helmet_ticks", DEFAULT.helmetTicks).forGetter(Crab::helmetTicks),
                Codec.INT.optionalFieldOf("helmet_wear", DEFAULT.helmetWear).forGetter(Crab::helmetWear),
                Codec.INT.optionalFieldOf("struggles", DEFAULT.struggles).forGetter(Crab::struggles),
                Codec.INT.optionalFieldOf("rest_ticks", DEFAULT.restTicks).forGetter(Crab::restTicks),
                Codec.DOUBLE.optionalFieldOf("mob_reach", DEFAULT.mobReach).forGetter(Crab::mobReach))
                .apply(i, Crab::new));
    }

    /**
     * What it does to a host.
     *
     * @param ticks how long a player's brain lasts, dreaming
     * @param mobTicks how long a creature's does
     * @param buds crabs left behind by a finished meal
     * @param crowd no more buds with this many crabs within 32 blocks
     * @param crabHealth the crab's health on a face
     * @param shared the share of each blow at it that reaches the host
     * @param tangerine chance of a tangerine in the pocket after the last waking
     */
    public record Feeding(int ticks, int mobTicks, int buds, int crowd, float crabHealth, float shared,
            double tangerine) {
        static final Feeding DEFAULT = new Feeding(72_000, 12_000, 2, 8, 12, 0.6F, 0.25);
        static final Codec<Feeding> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(20, Integer.MAX_VALUE).optionalFieldOf("ticks", DEFAULT.ticks).forGetter(Feeding::ticks),
                Codec.intRange(20, Integer.MAX_VALUE).optionalFieldOf("mob_ticks", DEFAULT.mobTicks)
                        .forGetter(Feeding::mobTicks),
                Codec.INT.optionalFieldOf("buds", DEFAULT.buds).forGetter(Feeding::buds),
                Codec.INT.optionalFieldOf("crowd", DEFAULT.crowd).forGetter(Feeding::crowd),
                Codec.FLOAT.optionalFieldOf("crab_health", DEFAULT.crabHealth).forGetter(Feeding::crabHealth),
                Codec.FLOAT.optionalFieldOf("shared", DEFAULT.shared).forGetter(Feeding::shared),
                Codec.DOUBLE.optionalFieldOf("tangerine", DEFAULT.tangerine).forGetter(Feeding::tangerine))
                .apply(i, Feeding::new));
    }

    /**
     * The dream.
     *
     * @param radius blocks round the sleeper that are copied
     * @param down blocks under them
     * @param up blocks over them, at most
     * @param blocksPerTick blocks looked at a tick while a dream is made or cleared
     * @param layers dreams to wake from, at least and at most
     * @param wakeTicks still with eyes shut to wake
     * @param sleeperEvery ticks between sleepers coming for a dreamer ({@code sleeperWaking} while waking)
     * @param sleepers at most this many round a dreamer
     * @param touch strength lost to a sleeper's touch, as {@code ticks} wears it away
     * @param death the same, lost to dying in a dream
     * @param doubt lucidity lost by doubting something that is right
     * @param shaken lucidity from being shaken by a friend
     * @param shared blocks between two victims that dream together
     */
    public record Dreaming(int radius, int down, int up, int blocksPerTick, int minLayers, int maxLayers, int wakeTicks,
            int sleeperEvery, int sleeperWaking, int sleepers, double touch, double death, double doubt, double shaken,
            double shared) {
        static final Dreaming DEFAULT = new Dreaming(64, 24, 48, 16_000, 2, 3, 100, 900, 50, 4, 0.04, 0.15, 0.08, 0.25,
                24);
        static final Codec<Dreaming> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(8, 96).optionalFieldOf("radius", DEFAULT.radius).forGetter(Dreaming::radius),
                Codec.intRange(4, 128).optionalFieldOf("down", DEFAULT.down).forGetter(Dreaming::down),
                Codec.intRange(4, 256).optionalFieldOf("up", DEFAULT.up).forGetter(Dreaming::up),
                Codec.intRange(256, 1_000_000).optionalFieldOf("blocks_per_tick", DEFAULT.blocksPerTick)
                        .forGetter(Dreaming::blocksPerTick),
                Codec.intRange(1, 10).optionalFieldOf("min_layers", DEFAULT.minLayers).forGetter(Dreaming::minLayers),
                Codec.intRange(1, 10).optionalFieldOf("max_layers", DEFAULT.maxLayers).forGetter(Dreaming::maxLayers),
                Codec.INT.optionalFieldOf("wake_ticks", DEFAULT.wakeTicks).forGetter(Dreaming::wakeTicks),
                Codec.INT.optionalFieldOf("sleeper_every", DEFAULT.sleeperEvery).forGetter(Dreaming::sleeperEvery),
                Codec.INT.optionalFieldOf("sleeper_waking", DEFAULT.sleeperWaking).forGetter(Dreaming::sleeperWaking),
                Codec.INT.optionalFieldOf("sleepers", DEFAULT.sleepers).forGetter(Dreaming::sleepers),
                Codec.DOUBLE.optionalFieldOf("touch", DEFAULT.touch).forGetter(Dreaming::touch),
                Codec.DOUBLE.optionalFieldOf("death", DEFAULT.death).forGetter(Dreaming::death),
                Codec.DOUBLE.optionalFieldOf("doubt", DEFAULT.doubt).forGetter(Dreaming::doubt),
                Codec.DOUBLE.optionalFieldOf("shaken", DEFAULT.shaken).forGetter(Dreaming::shaken),
                Codec.DOUBLE.optionalFieldOf("shared", DEFAULT.shared).forGetter(Dreaming::shared))
                .apply(i, Dreaming::new));
    }

    public static final KantrofarriTuning DEFAULT = new KantrofarriTuning(Mind.DEFAULT, Crab.DEFAULT, Feeding.DEFAULT,
            Dreaming.DEFAULT, Night.DEFAULT, List.of("tardis_rb:interior"));
    public static final Codec<KantrofarriTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Mind.CODEC.optionalFieldOf("mind", Mind.DEFAULT).forGetter(KantrofarriTuning::mind),
            Crab.CODEC.optionalFieldOf("crab", Crab.DEFAULT).forGetter(KantrofarriTuning::crab),
            Feeding.CODEC.optionalFieldOf("feeding", Feeding.DEFAULT).forGetter(KantrofarriTuning::feeding),
            Dreaming.CODEC.optionalFieldOf("dream", Dreaming.DEFAULT).forGetter(KantrofarriTuning::dream),
            Night.CODEC.optionalFieldOf("night", Night.DEFAULT).forGetter(KantrofarriTuning::night),
            Codec.STRING.listOf().optionalFieldOf("worlds", List.of("tardis_rb:interior"))
                    .forGetter(KantrofarriTuning::worlds))
            .apply(i, KantrofarriTuning::new));

    private static final CodecJsonLoader<KantrofarriTuning> LOADER =
            new CodecJsonLoader<>("tardis/kantrofarri/settings", CODEC);

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static KantrofarriTuning get() {
        return LOADER.entries().getOrDefault(TardisRB.id("main"), DEFAULT);
    }
}
