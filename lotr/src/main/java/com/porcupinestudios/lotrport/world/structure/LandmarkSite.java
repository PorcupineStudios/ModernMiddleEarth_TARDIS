package com.porcupinestudios.lotrport.world.structure;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.world.map.Landmarks;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * A designed place's building site ({@link Landmarks.Site}), built once where the landmark puts it: the Last Homely
 * House on Rivendell's terrace ({@code lotr_port:last_homely_house}, docs/plans/rivendell.md). Its layout is data
 * (map.json, the landmark's {@code sites}): parts placed in the terrace's frame, {@code along} blocks along the
 * valley from the site's point and {@code back} blocks in from the shelf's front edge:
 * <ul>
 * <li>{@code template}: one of LOTR's structure templates, standing on the ground with its foundations
 * ({@link LotrStructurePiece}), turned to face the valley (and {@code turn} quarter turns more);</li>
 * <li>{@code bridge}, {@code pavilion}, {@code walk}: built by {@link LandmarkPiece}.</li>
 * </ul>
 * Like LOTR's structures it is offered every chunk (a spread of 1) and builds only in the chunk holding its site.
 */
public final class LandmarkSite extends Structure {
    public static final MapCodec<LandmarkSite> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            settingsCodec(i),
            Codec.STRING.fieldOf("landmark").forGetter(s -> s.landmark),
            Codec.STRING.fieldOf("site").forGetter(s -> s.site))
            .apply(i, LandmarkSite::new));

    private static final int MAX_FOUNDATION = 40;
    private final String landmark;
    private final String site;

    public LandmarkSite(StructureSettings settings, String landmark, String site) {
        super(settings);
        this.landmark = landmark;
        this.site = site;
    }

    /** The landmark and site this structure builds, or null if the map has none. */
    public static Landmarks.Site site(String landmark, String site) {
        Landmarks.Landmark l = MiddleEarthMap.get().landmarks().named(landmark);
        if (l == null) {
            return null;
        }
        for (Landmarks.Site s : l.sites()) {
            if (s.name().equals(site)) {
                return s;
            }
        }
        return null;
    }

    /** World x, z of a point in a site's frame: {@code along} the valley from its point, {@code back} from the front. */
    public static double[] frame(Landmarks.Landmark l, Landmarks.Site s, double along, double back) {
        double at = s.s() + along;
        double front = l.terraceFrontU(at, s.side());
        if (Double.isNaN(front)) {
            front = l.talusWidth();
        }
        return l.at(at, s.side(), front + back);
    }

    /** The block column of the site's point (the shelf's front edge at its point). */
    public static BlockPos anchor(Landmarks.Landmark l, Landmarks.Site s) {
        double[] a = frame(l, s, 0, 0);
        return new BlockPos((int) Math.floor(a[0]), 0, (int) Math.floor(a[1]));
    }

    @Override
    public Optional<GenerationStub> findValidGenerationPoint(GenerationContext ctx) {
        return findGenerationPoint(ctx);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        if (!(ctx.biomeSource() instanceof com.porcupinestudios.lotrport.world.map.MapBiomeSource)) {
            return Optional.empty();
        }
        Landmarks.Landmark l = MiddleEarthMap.get().landmarks().named(landmark);
        Landmarks.Site s = site(landmark, site);
        if (l == null || s == null) {
            return Optional.empty();
        }
        BlockPos anchor = anchor(l, s);
        ChunkPos c = ctx.chunkPos();
        if (anchor.getX() >> 4 != c.x || anchor.getZ() >> 4 != c.z) {
            return Optional.empty();
        }
        List<StructurePiece> pieces = pieces(ctx, l, s);
        int y = surface(ctx, anchor.getX(), anchor.getZ());
        return Optional.of(new GenerationStub(new BlockPos(anchor.getX(), y, anchor.getZ()),
                builder -> pieces.forEach(builder::addPiece)));
    }

    private static int surface(GenerationContext ctx, int x, int z) {
        return ctx.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, ctx.heightAccessor(),
                ctx.randomState()) - 1;
    }

    private static Direction cardinal(double dx, double dz) {
        return Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? Direction.EAST : Direction.WEST)
                : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
    }

    /** The rotation that turns a template's +z (its front, as LOTR built them) to face {@code d}. */
    static Rotation facing(Direction d) {
        return switch (d) {
            case SOUTH -> Rotation.NONE;
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            default -> Rotation.COUNTERCLOCKWISE_90;
        };
    }

    private static List<StructurePiece> pieces(GenerationContext ctx, Landmarks.Landmark l, Landmarks.Site s) {
        List<StructurePiece> out = new ArrayList<>();
        for (JsonElement e : s.parts()) {
            JsonObject part = e.getAsJsonObject();
            String type = part.get("type").getAsString();
            switch (type) {
                case "template" -> {
                    double along = part.get("along").getAsDouble();
                    double[] at = frame(l, s, along, part.get("back").getAsDouble());
                    double[] pt = l.point(s.s() + along);
                    Direction valley = cardinal(-s.side() * pt[2], -s.side() * pt[3]);
                    Rotation rot = facing(valley);
                    for (int k = 0; k < (part.has("turn") ? part.get("turn").getAsInt() & 3 : 0); k++) {
                        rot = rot.getRotated(Rotation.CLOCKWISE_90);
                    }
                    int x = (int) Math.floor(at[0]);
                    int z = (int) Math.floor(at[1]);
                    int ground = part.has("ground") ? part.get("ground").getAsInt() : 0;
                    int y = surface(ctx, x, z);
                    out.add(new LotrStructurePiece(ctx.structureTemplateManager(),
                            ResourceLocation.parse(part.get("id").getAsString()), new BlockPos(x, y - ground, z), rot,
                            ground, MAX_FOUNDATION));
                }
                case "bridge" -> {
                    double along = part.get("along").getAsDouble();
                    double back = part.get("back").getAsDouble();
                    double[] at = frame(l, s, along, back);
                    double[] pt = l.point(s.s() + along);
                    Direction axis = cardinal(pt[4], pt[5]);
                    int x = (int) Math.floor(at[0]);
                    int z = (int) Math.floor(at[1]);
                    out.add(LandmarkPiece.bridge(new BlockPos(x, surface(ctx, x, z), z), axis,
                            part.get("span").getAsInt(), part.get("width").getAsInt()));
                }
                case "pavilion" -> {
                    double[] at = frame(l, s, part.get("along").getAsDouble(), part.get("back").getAsDouble());
                    int x = (int) Math.floor(at[0]);
                    int z = (int) Math.floor(at[1]);
                    out.add(LandmarkPiece.pavilion(new BlockPos(x, surface(ctx, x, z), z),
                            part.get("radius").getAsInt()));
                }
                case "walk" -> {
                    JsonArray pts = part.getAsJsonArray("points");
                    List<int[]> world = new ArrayList<>();
                    for (JsonElement p : pts) {
                        JsonArray a = p.getAsJsonArray();
                        double[] at = frame(l, s, a.get(0).getAsDouble(), a.get(1).getAsDouble());
                        world.add(new int[] { (int) Math.floor(at[0]), (int) Math.floor(at[1]) });
                    }
                    int y = surface(ctx, world.get(0)[0], world.get(0)[1]);
                    out.add(LandmarkPiece.walk(world, part.get("width").getAsInt(), y));
                }
                default -> throw new IllegalArgumentException("unknown site part " + type);
            }
        }
        return out;
    }

    @Override
    public StructureType<?> type() {
        return LotrStructures.LANDMARK_SITE.get();
    }
}
