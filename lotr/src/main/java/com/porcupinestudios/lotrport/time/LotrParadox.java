package com.porcupinestudios.lotrport.time;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.event.AlignmentChangeEvent;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.NpcType;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.ringbearer.api.paradox.ParadoxAction;
import com.porcupinestudios.ringbearer.api.paradox.ParadoxRule;
import com.porcupinestudios.ringbearer.api.paradox.ParadoxSettings;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * What Middle-earth adds to the paradox meter (docs/plans/past-worlds-and-paradox.md): killing its people in the past
 * (dearer for someone with a name, a captain, a trader or a hired unit) and moving alignment there. Prices are data
 * ({@code data/lotr_port/lotr_paradox/settings.json}, reloads with {@code /reload}).
 */
public final class LotrParadox {
    public static final String KILLED = "lotr_port.paradox.killed";
    public static final String KILLED_SOMEONE = "lotr_port.paradox.killed_someone";
    public static final String ALIGNMENT = "lotr_port.paradox.alignment";

    private static final ResourceLocation SETTINGS = LotrPort.id("settings");
    private static final CodecJsonLoader<Settings> LOADER = new CodecJsonLoader<>("lotr_paradox", Settings.CODEC);

    private LotrParadox() {}

    /**
     * @param npc any LOTR NPC
     * @param named one with a person's name (a citizen, a recruit)
     * @param captain a captain or a unit's leader
     * @param trader a trader
     * @param hired one in someone's service
     * @param types points by NPC type id, instead of {@code npc} (a named character can cost a lot)
     * @param alignmentPerPoint points per point of alignment moved, either way
     */
    public record Settings(double npc, double named, double captain, double trader, double hired,
            Map<ResourceLocation, Double> types, double alignmentPerPoint) {
        public static final Settings DEFAULT = new Settings(0.25, 3, 2, 1, 5, Map.of(), 0.05);
        public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("npc", DEFAULT.npc).forGetter(Settings::npc),
                Codec.DOUBLE.optionalFieldOf("named", DEFAULT.named).forGetter(Settings::named),
                Codec.DOUBLE.optionalFieldOf("captain", DEFAULT.captain).forGetter(Settings::captain),
                Codec.DOUBLE.optionalFieldOf("trader", DEFAULT.trader).forGetter(Settings::trader),
                Codec.DOUBLE.optionalFieldOf("hired", DEFAULT.hired).forGetter(Settings::hired),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.DOUBLE).optionalFieldOf("types", Map.of())
                        .forGetter(Settings::types),
                Codec.DOUBLE.optionalFieldOf("alignment_per_point", DEFAULT.alignmentPerPoint)
                        .forGetter(Settings::alignmentPerPoint))
                .apply(i, Settings::new));
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterProvidersEvent e) -> e.paradoxRule(LotrParadox::judge));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
        NeoForge.EVENT_BUS.addListener(LotrParadox::onAlignment);
    }

    public static Settings settings() {
        return LOADER.entries().getOrDefault(SETTINGS, Settings.DEFAULT);
    }

    static ParadoxRule.Verdict judge(ParadoxAction a, ParadoxSettings ignored) {
        Settings s = settings();
        if (a.kind().equals(ParadoxAction.ALIGNMENT)) {
            double points = Math.abs(a.amount()) * s.alignmentPerPoint();
            return points > 0 ? new ParadoxRule.Verdict(points, ALIGNMENT) : ParadoxRule.Verdict.FREE;
        }
        if (!a.kind().equals(ParadoxAction.KILL)) {
            return ParadoxRule.Verdict.FREE;
        }
        Optional<Entity> killed = ParadoxAction.killedId(a.subject()).map(id -> a.level().getEntity(id));
        if (killed.isEmpty() || !(killed.get() instanceof LotrNpc npc)) {
            return ParadoxRule.Verdict.FREE;
        }
        Double byType = s.types().get(npc.typeId());
        double points = byType != null ? byType : s.npc();
        boolean someone = false;
        NpcType type = npc.npcType();
        if (npc.personName() != null && !npc.personName().isEmpty()) {
            points += s.named();
            someone = true;
        }
        if (type != null && type.captain()) {
            points += s.captain();
            someone = true;
        }
        if (type != null && type.trader()) {
            points += s.trader();
        }
        if (npc.owner().isPresent()) {
            points += s.hired();
            someone = true;
        }
        return points > 0 ? new ParadoxRule.Verdict(points, someone ? KILLED_SOMEONE : KILLED)
                : ParadoxRule.Verdict.FREE;
    }

    /** Alignment won or lost in the past is offered to the meter (the time layer's own swaps never fire this). */
    private static void onAlignment(AlignmentChangeEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) {
            return;
        }
        float moved = e.getNewValue() - e.getOldValue();
        if (moved == 0) {
            return;
        }
        Providers.pastOf(p).ifPresent(past -> Paradox.get(p.server).judge(p.server,
                ParadoxAction.other(p, past, ParadoxAction.ALIGNMENT, moved, e.getFaction().toString())));
    }
}
