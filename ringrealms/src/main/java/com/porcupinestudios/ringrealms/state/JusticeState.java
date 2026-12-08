package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;

/** A colony's crime cases (open ones and recent judged ones). */
public final class JusticeState {
    public static final Codec<JusticeState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Case.CODEC.listOf().optionalFieldOf("cases", List.of()).forGetter(j -> j.cases),
            Codec.INT.optionalFieldOf("next_case", 1).forGetter(j -> j.nextCase))
            .apply(i, JusticeState::new));

    /** Judged cases kept for the Justice tab; older ones leave (the history log keeps them). */
    public static final int KEEP_JUDGED = 40;

    public final List<Case> cases;
    public int nextCase;

    public JusticeState(List<Case> cases, int nextCase) {
        this.cases = new ArrayList<>(cases);
        this.nextCase = nextCase;
    }

    public JusticeState() {
        this(List.of(), 1);
    }

    public List<Case> open() {
        return cases.stream().filter(Case::open).toList();
    }
}
