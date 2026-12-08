package com.porcupinestudios.ringrealms.world;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.QualityDef;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/** A room's quality as a type would score it, and what makes it up (shown on the plaque screen). */
public final class RoomQuality {
    private RoomQuality() {}

    /** One line of the breakdown. */
    public record Part(Component text, double points) {}

    /** One optional feature and whether the room has it. */
    public record Feature(Component text, boolean has, double points) {}

    public record Score(double total, List<Part> parts, List<Feature> features) {}

    public static Score of(RoomScan.Result room, RoomTypeDef type) {
        QualityDef q = Defs.quality();
        List<Part> parts = new ArrayList<>();
        List<Feature> features = new ArrayList<>();
        if (room == null || !room.closed()) {
            for (RoomTypeDef.Feature f : type.optional()) {
                features.add(new Feature(text(f, 0), false, f.quality()));
            }
            return new Score(0, parts, features);
        }
        double size = Math.min(q.sizeMax(), room.floor() * q.perFloor());
        parts.add(new Part(Component.translatable("ringrealms.quality.size", room.floor()), size));
        double deco = Math.min(q.decorationMax(), room.qualityBlocks() * q.perDecoration());
        parts.add(new Part(Component.translatable("ringrealms.quality.decorations", room.qualityBlocks()), deco));
        double total = size + deco;
        for (RoomTypeDef.Feature f : type.optional()) {
            int have = RoomScan.count(room.contents(), f.asRequirement());
            boolean ok = have >= f.count();
            features.add(new Feature(text(f, have), ok, f.quality()));
            if (ok) {
                parts.add(new Part(Component.literal(f.name()), f.quality()));
                total += f.quality();
            }
        }
        return new Score(Math.max(0, Math.min(100, total)), parts, features);
    }

    private static Component text(RoomTypeDef.Feature f, int have) {
        return f.count() > 1 ? Component.translatable("ringrealms.quality.feature_n", f.name(), f.count(), have)
                : Component.literal(f.name());
    }
}
