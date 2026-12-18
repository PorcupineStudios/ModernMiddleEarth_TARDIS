package com.porcupinestudios.ringbearer.api.gametest;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.ArrayList;
import java.util.Collection;
import java.util.regex.Pattern;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/**
 * Runs part of a mod's GameTests, chosen by batch name, so CI can split one mod's tests over machines side by side
 * (ci.sh, .github/workflows/build.yml). Two system properties, each a regular expression matched against the whole
 * batch name (a test with no batch is in {@code defaultBatch}):
 * <ul>
 * <li>{@code ringbearer.gametest.only}: run only the batches it matches;
 * <li>{@code ringbearer.gametest.skip}: leave out the batches it matches.
 * </ul>
 * With neither set, every test runs, as before. Never set in a real game.
 */
public final class TestParts {
    public static final String ONLY = "ringbearer.gametest.only";
    public static final String SKIP = "ringbearer.gametest.skip";

    private static final Pattern ONLY_PATTERN = pattern(ONLY);
    private static final Pattern SKIP_PATTERN = pattern(SKIP);
    private static boolean logged;

    private TestParts() {}

    private static Pattern pattern(String property) {
        String p = System.getProperty(property, "").trim();
        return p.isEmpty() ? null : Pattern.compile(p);
    }

    public static boolean active() {
        return ONLY_PATTERN != null || SKIP_PATTERN != null;
    }

    public static boolean keeps(String batch) {
        String b = batch == null || batch.isEmpty() ? "defaultBatch" : batch;
        return (ONLY_PATTERN == null || ONLY_PATTERN.matcher(b).matches())
                && (SKIP_PATTERN == null || !SKIP_PATTERN.matcher(b).matches());
    }

    /**
     * Takes the other parts' tests out of the registry's own list (so every way the test server reads it sees only
     * this part) and gives what is left.
     */
    public static Collection<TestFunction> filter(Collection<TestFunction> all) {
        int before = all.size();
        Collection<TestFunction> kept;
        try {
            all.removeIf(f -> !keeps(f.batchName()));
            kept = all;
        } catch (UnsupportedOperationException e) { // a read-only list: give a filtered copy instead
            kept = new ArrayList<>();
            for (TestFunction f : all) {
                if (keeps(f.batchName())) {
                    kept.add(f);
                }
            }
        }
        if (!logged || kept.size() != before) {
            logged = true;
            RingBearerApi.LOG.info("[gametest parts] {} of {} tests in this part (only {}, skip {})", kept.size(), before,
                    ONLY_PATTERN, SKIP_PATTERN);
        }
        return kept;
    }

    /** Filters the registry before the test server lays out its batches (it does on its first tick). */
    public static void register(IEventBus gameBus) {
        if (!active()) {
            return;
        }
        gameBus.addListener((ServerAboutToStartEvent e) -> filter(GameTestRegistry.getAllTestFunctions()));
    }
}
