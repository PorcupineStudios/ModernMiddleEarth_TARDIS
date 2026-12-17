package com.porcupinestudios.ringbearer.harness.sail;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * A sail block's rig: {@code data/<ns>/sail_rig/<name>.json} (harness/docs/sails.md). Its polar, faked from sailing
 * practice rather than worked out: how much the sail drives the ship ahead and pushes it sideways by the angle the
 * apparent wind comes from (0 head to wind, 180 dead astern), as [angle, coefficient] pairs, eased between.
 *
 * @param drive drive coefficient by angle (negative in the no-go zone: in irons the sail luffs and holds you back)
 * @param side side-force coefficient by angle (the keel turns most of it into way; the rest is leeway and heel)
 * @param noGo the angle under which the sail can't draw (luffing; a tack goes through it)
 * @param area sail area a block, m2 (at one block a metre)
 * @param force newtons-equivalent per (m/s)^2 per m2: the whole scale, tuned by feel
 * @param maxTrim the most the sail swings off the centreline (degrees): a boom to ~85, square yards less
 * @param jibeKick the yaw kick of a jibe (the boom slamming across), as a share of the sail's force
 * @param heel how high (0 the centre of mass, 1 the sail) the force acts: low is stiff, high heels and can capsize
 */
public record SailRig(List<ResourceLocation> blocks, List<List<Double>> drive, List<List<Double>> side, double noGo,
                      double area, double force, double maxTrim, double jibeKick, double heel) {
    public static final Codec<SailRig> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.listOf().fieldOf("blocks").forGetter(SailRig::blocks),
            Codec.DOUBLE.listOf().listOf().fieldOf("drive").forGetter(SailRig::drive),
            Codec.DOUBLE.listOf().listOf().fieldOf("side").forGetter(SailRig::side),
            Codec.DOUBLE.optionalFieldOf("no_go", 40.0).forGetter(SailRig::noGo),
            Codec.DOUBLE.optionalFieldOf("area", 1.0).forGetter(SailRig::area),
            Codec.DOUBLE.optionalFieldOf("force", 0.6).forGetter(SailRig::force),
            Codec.DOUBLE.optionalFieldOf("max_trim", 85.0).forGetter(SailRig::maxTrim),
            Codec.DOUBLE.optionalFieldOf("jibe_kick", 2.0).forGetter(SailRig::jibeKick),
            Codec.DOUBLE.optionalFieldOf("heel", 0.15).forGetter(SailRig::heel))
            .apply(i, SailRig::new));
}
