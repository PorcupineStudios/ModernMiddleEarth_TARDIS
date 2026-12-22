package com.porcupinestudios.stormlight.radiant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/**
 * A player's bond as saved (attachment {@code stormlight_archive:radiant}, kept through death). Server only; clients get
 * {@link RadiantView}. Changed through {@link Bond}, {@link Deeds} and {@link Standing}.
 */
public final class RadiantData {
    /** Raise it when the saved shape changes, and migrate in {@link #migrate}. */
    public static final int VERSION = 1;
    /** How many subjects, charges and broken blocks are remembered: old ones drop off. */
    private static final int MEMORY = 64;
    private static final int HARM_MEMORY = 256;

    /** A failure the player lived through, which a Lightweaver can own up to. */
    public record Failure(String kind, String who, long time, boolean spoken) {
        static final Codec<Failure> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("kind").forGetter(Failure::kind),
                Codec.STRING.optionalFieldOf("who", "").forGetter(Failure::who),
                Codec.LONG.optionalFieldOf("time", 0L).forGetter(Failure::time),
                Codec.BOOL.optionalFieldOf("spoken", false).forGetter(Failure::spoken)).apply(i, Failure::new));

        Failure said() {
            return new Failure(kind, who, time, true);
        }
    }

    /** A block the player destroyed near people, not yet put back. */
    public record Harm(ResourceLocation level, BlockPos pos, ResourceLocation block) {
        static final Codec<Harm> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("level").forGetter(Harm::level),
                BlockPos.CODEC.fieldOf("pos").forGetter(Harm::pos),
                ResourceLocation.CODEC.fieldOf("block").forGetter(Harm::block)).apply(i, Harm::new));

        static Harm of(net.minecraft.world.level.Level level, BlockPos pos, Block block) {
            return new Harm(level.dimension().location(), pos.immutable(),
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block));
        }
    }

    // the bond
    Optional<ResourceLocation> order = Optional.empty();
    Optional<ResourceLocation> courting = Optional.empty();
    int sworn;
    /** How strained the bond is: each {@code lapse_step} of it dims one Ideal. */
    double strain;
    /** Strain made good by deeds, waiting for the player to speak with their spren. */
    double amends;
    float stormlight;
    boolean plate;
    float plateIntegrity = 1;
    /** Counts summonings of the Blade: an older Blade item is a ghost and fades. */
    int bladeCall;
    final List<ResourceLocation> broken = new ArrayList<>();
    final List<UUID> squires = new ArrayList<>();

    // what they have done
    final Map<String, Integer> total = new HashMap<>();
    /** Whom or what each deed since the last Ideal was done for: a deed counts once for each. */
    final Map<String, Set<UUID>> since = new HashMap<>();
    final Map<ResourceLocation, Double> interest = new HashMap<>();
    final Map<ResourceLocation, Integer> standing = new HashMap<>();
    /** How far along each spren people's way back they are. */
    final Map<ResourceLocation, Integer> wayBack = new HashMap<>();
    /** Deeds done since the last step of a way back, by {@code people|deed}. */
    final Map<String, Integer> wayDeeds = new HashMap<>();
    final List<Failure> failures = new ArrayList<>();
    final List<Harm> harm = new ArrayList<>();
    /** People this player saved: killing one is a betrayal. */
    final List<UUID> charges = new ArrayList<>();
    long nextTrial;
    /** When they last heard a victim out (game time), or 0. */
    long testimony;

    private record Core(int version, Optional<ResourceLocation> order, Optional<ResourceLocation> courting, int sworn,
            double strain, double amends, float stormlight, float plateIntegrity, int bladeCall,
            List<ResourceLocation> broken, List<UUID> squires) {
        static final MapCodec<Core> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("dataVersion", VERSION).forGetter(Core::version),
                ResourceLocation.CODEC.optionalFieldOf("order").forGetter(Core::order),
                ResourceLocation.CODEC.optionalFieldOf("courting").forGetter(Core::courting),
                Codec.INT.optionalFieldOf("sworn", 0).forGetter(Core::sworn),
                Codec.DOUBLE.optionalFieldOf("strain", 0d).forGetter(Core::strain),
                Codec.DOUBLE.optionalFieldOf("amends", 0d).forGetter(Core::amends),
                Codec.FLOAT.optionalFieldOf("stormlight", 0f).forGetter(Core::stormlight),
                Codec.FLOAT.optionalFieldOf("plate_integrity", 1f).forGetter(Core::plateIntegrity),
                Codec.INT.optionalFieldOf("blade_call", 0).forGetter(Core::bladeCall),
                ResourceLocation.CODEC.listOf().optionalFieldOf("broken", List.of()).forGetter(Core::broken),
                UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("squires", List.of()).forGetter(Core::squires))
                .apply(i, Core::new));
    }

    private record Deedbook(Map<String, Integer> total, Map<String, List<UUID>> since,
            Map<ResourceLocation, Double> interest, Map<ResourceLocation, Integer> standing,
            Map<ResourceLocation, Integer> wayBack, Map<String, Integer> wayDeeds, List<Failure> failures,
            List<Harm> harm, List<UUID> charges, long nextTrial, long testimony) {
        static final MapCodec<Deedbook> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("deeds", Map.of()).forGetter(Deedbook::total),
                Codec.unboundedMap(Codec.STRING, UUIDUtil.STRING_CODEC.listOf()).optionalFieldOf("deeds_since_ideal", Map.of())
                        .forGetter(Deedbook::since),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.DOUBLE).optionalFieldOf("interest", Map.of())
                        .forGetter(Deedbook::interest),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("standing", Map.of())
                        .forGetter(Deedbook::standing),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("way_back", Map.of())
                        .forGetter(Deedbook::wayBack),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("way_back_deeds", Map.of())
                        .forGetter(Deedbook::wayDeeds),
                Failure.CODEC.listOf().optionalFieldOf("failures", List.of()).forGetter(Deedbook::failures),
                Harm.CODEC.listOf().optionalFieldOf("harm", List.of()).forGetter(Deedbook::harm),
                UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("charges", List.of()).forGetter(Deedbook::charges),
                Codec.LONG.optionalFieldOf("next_trial", 0L).forGetter(Deedbook::nextTrial),
                Codec.LONG.optionalFieldOf("testimony", 0L).forGetter(Deedbook::testimony)).apply(i, Deedbook::new));
    }

    public static final Codec<RadiantData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Core.CODEC.forGetter(RadiantData::core), Deedbook.CODEC.forGetter(RadiantData::deedbook))
            .apply(i, RadiantData::migrate));

    private Core core() {
        return new Core(VERSION, order, courting, sworn, strain, amends, stormlight, plateIntegrity, bladeCall,
                List.copyOf(broken), List.copyOf(squires));
    }

    private Deedbook deedbook() {
        Map<String, List<UUID>> s = new HashMap<>();
        since.forEach((k, v) -> s.put(k, List.copyOf(v)));
        return new Deedbook(Map.copyOf(total), s, Map.copyOf(interest), Map.copyOf(standing), Map.copyOf(wayBack),
                Map.copyOf(wayDeeds), List.copyOf(failures), List.copyOf(harm), List.copyOf(charges), nextTrial, testimony);
    }

    private static RadiantData migrate(Core c, Deedbook r) {
        RadiantData d = new RadiantData();
        d.order = c.order;
        d.courting = c.courting;
        d.sworn = Math.clamp(c.sworn, 0, 5);
        d.strain = c.strain;
        d.amends = c.amends;
        d.stormlight = c.stormlight;
        d.plateIntegrity = c.plateIntegrity;
        d.bladeCall = c.bladeCall;
        d.broken.addAll(c.broken);
        d.squires.addAll(c.squires);
        d.total.putAll(r.total);
        r.since.forEach((k, v) -> d.since.put(k, new LinkedHashSet<>(v)));
        d.interest.putAll(r.interest);
        d.standing.putAll(r.standing);
        d.wayBack.putAll(r.wayBack);
        d.wayDeeds.putAll(r.wayDeeds);
        d.failures.addAll(r.failures);
        d.harm.addAll(r.harm);
        d.charges.addAll(r.charges);
        d.nextTrial = r.nextTrial;
        d.testimony = r.testimony;
        return d;
    }

    /** Notes a deed done for {@code subject}; false when it was already counted for them since the last Ideal. */
    boolean note(String deed, UUID subject) {
        Set<UUID> s = since.computeIfAbsent(deed, k -> new LinkedHashSet<>());
        if (!s.add(subject)) {
            return false;
        }
        if (s.size() > MEMORY) {
            s.remove(s.iterator().next());
        }
        total.merge(deed, 1, Integer::sum);
        return true;
    }

    /** How often a deed was done, since the last Ideal or ever. */
    public int count(String deed, boolean ever) {
        return ever ? total.getOrDefault(deed, 0) : since.getOrDefault(deed, Set.of()).size();
    }

    public int spokenTruths() {
        return (int) failures.stream().filter(Failure::spoken).count();
    }

    void fail(String kind, String who, long time) {
        failures.add(new Failure(kind, who, time, false));
        if (failures.size() > MEMORY) {
            // the oldest already spoken goes first, so the unspoken stay to be owned up to
            int i = 0;
            while (i < failures.size() && !failures.get(i).spoken()) {
                i++;
            }
            failures.remove(i < failures.size() ? i : 0);
        }
    }

    void addHarm(Harm h) {
        harm.add(h);
        if (harm.size() > HARM_MEMORY) {
            harm.remove(0);
        }
    }

    void addCharge(UUID who) {
        charges.remove(who);
        charges.add(who);
        if (charges.size() > MEMORY) {
            charges.remove(0);
        }
    }
}
