package com.porcupinestudios.tardisrb.creature.ood.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.creature.ood.Condition;
import com.porcupinestudios.tardisrb.creature.ood.Standing;
import java.util.List;

/**
 * An order ({@code data/<ns>/tardis/ood/order/<id>.json}, named {@code ood.<ns>.order.<id>}).
 *
 * @param sort place in the list
 * @param conditions who can be given it
 * @param standing what the Ood must think of a player before a free one does it for them; captives never ask
 * @param grief how much of {@code grief.order} it costs when given to a captive
 */
public record OodOrder(int sort, List<Condition> conditions, Standing standing, double grief, OodTask task) {
    public static final Codec<OodOrder> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("sort", 100).forGetter(OodOrder::sort),
            Condition.CODEC.listOf().optionalFieldOf("conditions", List.of(Condition.values()))
                    .forGetter(OodOrder::conditions),
            Standing.CODEC.optionalFieldOf("standing", Standing.FRIEND).forGetter(OodOrder::standing),
            Codec.DOUBLE.optionalFieldOf("grief", 1.0).forGetter(OodOrder::grief),
            OodTask.CODEC.forGetter(OodOrder::task))
            .apply(i, OodOrder::new));
}
