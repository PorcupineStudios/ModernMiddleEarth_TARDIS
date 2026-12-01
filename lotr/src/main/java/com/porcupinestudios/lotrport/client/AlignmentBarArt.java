package com.porcupinestudios.lotrport.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.net.HudNet;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * LOTR's alignment bar (LOTRTickHandlerClient.renderAlignmentBar), drawn from LOTR's {@code gui/alignment.png} in the
 * player's LOTR jar: the bar tinted the faction's colour under its gold frame, the ring marker between the rank below
 * and the rank above (the pledge ring's row when pledged, flashing after a change), the influence icons either side,
 * and the gold bordered text. Shared by the HUD ({@link LotrHud}) and the Factions screen, as in LOTR. Client only.
 */
public final class AlignmentBarArt {
    /** LOTR's alignment sheet (256 x 256), read from the LOTR jar. */
    public static final ResourceLocation TEXTURE = LotrPort.id("textures/gui/alignment.png");

    public static final int BAR_WIDTH = 232;
    public static final int BAR_HEIGHT = 14;
    /** Travel of the ring marker across the bar. */
    private static final int MARKER_RANGE = 220;
    /** LOTR's alignment text colour, and its conquest text colour. */
    public static final int TEXT_COLOUR = 0xFFEE0C;
    private static final String LIMITS_KEY = "faction.lotr_port.alignment.limits";

    private static final Component ENEMY =
            Component.translatableWithFallback("faction.lotr_port.rank.enemy", "Enemy");
    private static final Component NEUTRAL =
            Component.translatableWithFallback("faction.lotr_port.rank.neutral", "Stranger");

    private AlignmentBarArt() {}

    /** What the bar shows of a faction. */
    public record Bar(Component name, int color, boolean pledged, List<HudNet.Rank> ranks, int reach, float zoneFade) {
        public static Bar of(HudNet.AlignmentBar b) {
            return new Bar(b.name(), b.color(), b.pledged(), b.ranks(), b.reach(), b.zoneFade());
        }
    }

    /**
     * Draws the bar centred on {@code x} with its top at {@code y}.
     *
     * @param name the faction's name under the bar
     * @param value under the name: the rank and alignment, or while {@code numberTick} runs the alignment alone,
     *     pulsing then fading (LOTR's numerical display after a change)
     * @param limits the ranks at each end, at half size
     * @param limitValues the ends' alignments after their names
     * @param flashTick LOTR's marker flash (30 down to 0 after a change)
     * @param numberTick LOTR's number display (200 down to 0 after a change)
     */
    public static void draw(GuiGraphics g, Font font, Bar bar, float align, float x, float y, boolean name,
            boolean value, boolean limits, boolean limitValues, int flashTick, int numberTick) {
        Bounds b = bounds(bar.ranks(), align);
        float progress = Mth.clamp((align - b.lower()) / (b.upper() - b.lower()), 0f, 1f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int rgb = bar.color();
        g.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, 1f);
        blitAt(g, x - BAR_WIDTH / 2f, y, 0, BAR_HEIGHT, BAR_WIDTH, BAR_HEIGHT);
        g.setColor(1f, 1f, 1f, 1f);
        blitAt(g, x - BAR_WIDTH / 2f, y, 0, 0, BAR_WIDTH, BAR_HEIGHT);
        // the ring marker: frames of a flash along the row, the pledge ring row when pledged
        float markerX = x - 8 + (progress - 0.5f) * MARKER_RANGE;
        blitAt(g, markerX, y + BAR_HEIGHT / 2f - 8, 16 * (flashTick / 3), bar.pledged() ? 212 : 36, 16, 16);
        reach(g, bar, x, y);

        int textX = Math.round(x);
        int textY = Math.round(y + BAR_HEIGHT + 4);
        if (limits) {
            Component low = b.lowerName();
            Component high = b.upperName();
            if (limitValues) {
                low = Component.translatableWithFallback(LIMITS_KEY, "%s (%s)", low, Alignment.format(b.lower()));
                high = Component.translatableWithFallback(LIMITS_KEY, "%s (%s)", high, Alignment.format(b.upper()));
            }
            int end = BAR_WIDTH / 2 - 6;
            g.pose().pushPose();
            g.pose().scale(0.5f, 0.5f, 1f);
            text(g, font, low, (textX - end) * 2 - font.width(low) / 2, textY * 2, 1f);
            text(g, font, high, (textX + end) * 2 - font.width(high) / 2, textY * 2, 1f);
            g.pose().popPose();
        }
        if (name) {
            text(g, font, bar.name(), textX - font.width(bar.name()) / 2, textY, 1f);
        }
        if (value) {
            Component shown;
            float alpha;
            if (numberTick > 0) {
                shown = Component.literal(Alignment.format(align));
                alpha = triangleWave(numberTick, 0.7f, 1f, 30f);
                if (numberTick < 15) {
                    alpha *= numberTick / 15f;
                }
            } else {
                // Aaron 2026-11-17: the standing always shows, after the rank (LOTR showed the number only after a
                // change)
                shown = Component.translatableWithFallback(LIMITS_KEY, "%s (%s)", rankName(bar.ranks(), align),
                        Alignment.format(align));
                alpha = 1f;
            }
            text(g, font, shown, textX - font.width(shown) / 2, textY + font.lineHeight + 3, alpha);
        }
        RenderSystem.disableBlend();
    }

    /**
     * LOTR's influence icons either side of the bar: arrows inside one of the faction's control zones, circles near
     * one of its people outside them (kills count in both), and outside both the arrows fading in over the map pixels
     * round a zone (kills count in part). Each is a 14x14 layer tinted the faction's colour (row 74 arrows, 102
     * circles) under its gold frame (row 60, row 88); left icon at u 0, right at u 14, level with the bar.
     */
    private static void reach(GuiGraphics g, Bar bar, float x, float y) {
        float alpha = bar.reach() == 0 ? bar.zoneFade() : 1f;
        if (alpha <= 0f) {
            return;
        }
        boolean arrows = bar.reach() != 1;
        int frameV = arrows ? 60 : 88;
        int tintV = arrows ? 74 : 102;
        int size = 14;
        float left = x - BAR_WIDTH / 2f - size;
        float right = x + BAR_WIDTH / 2f;
        int rgb = bar.color();
        g.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, alpha);
        blitAt(g, left, y, 0, tintV, size, size);
        blitAt(g, right, y, size, tintV, size, size);
        g.setColor(1f, 1f, 1f, alpha);
        blitAt(g, left, y, 0, frameV, size, size);
        blitAt(g, right, y, size, frameV, size, size);
        g.setColor(1f, 1f, 1f, 1f);
    }

    /**
     * LOTR's alignment drain icon (row 128) with "-n" over it: {@code factions} factions just lost standing for
     * the player's friendship with their mortal enemies.
     */
    public static void drain(GuiGraphics g, Font font, int x, int y, int factions, float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1f, 1f, 1f, alpha);
        g.blit(TEXTURE, x, y, 0, 128, 16, 16, 256, 256);
        g.setColor(1f, 1f, 1f, 1f);
        String s = "-" + factions;
        borderedText(g, font, Component.literal(s), x + 8 - font.width(s) / 2, y + 8 - font.lineHeight / 2, 0xFFFFFF,
                alpha);
        RenderSystem.disableBlend();
    }

    /** The span the bar shows (LOTR's renderAlignmentBar): between this rank and the next, or tenfold bands. */
    public record Bounds(float lower, float upper, Component lowerName, Component upperName) {}

    public static Bounds bounds(List<HudNet.Rank> ranks, float align) {
        boolean fem = feminine();
        int at = -1;
        for (int i = 0; i < ranks.size(); i++) {
            if (align >= ranks.get(i).alignment()) {
                at = i;
            }
        }
        if (at >= 0) {
            HudNet.Rank rank = ranks.get(at);
            if (at + 1 < ranks.size()) {
                HudNet.Rank next = ranks.get(at + 1);
                return new Bounds(rank.alignment(), next.alignment(), rank.shortName(fem), next.shortName(fem));
            }
            // past the top rank: tenfold bands
            float lower = rank.alignment();
            float upper = lower > 0 ? lower * 10 : 10;
            while (align >= upper) {
                lower = upper;
                upper *= 10;
            }
            return new Bounds(lower, upper, rank.shortName(fem), rank.shortName(fem));
        }
        float first = ranks.isEmpty() || ranks.get(0).alignment() <= 0 ? 10f : ranks.get(0).alignment();
        if (Math.abs(align) < first) {
            return new Bounds(-first, first, ENEMY, ranks.isEmpty() ? NEUTRAL : ranks.get(0).shortName(fem));
        }
        if (align < 0) {
            float upper = -first;
            float lower = upper * 10;
            while (align <= lower) {
                upper *= 10;
                lower *= 10;
            }
            return new Bounds(lower, upper, ENEMY, ENEMY);
        }
        float lower = first;
        float upper = first * 10;
        while (align >= upper) {
            lower = upper;
            upper *= 10;
        }
        return new Bounds(lower, upper, NEUTRAL, NEUTRAL);
    }

    /** The rank an alignment reaches (Enemy below 0, Stranger from 0 to the first rank). */
    public static HudNet.Rank rankAt(List<HudNet.Rank> ranks, float align) {
        HudNet.Rank best = null;
        for (HudNet.Rank r : ranks) {
            if (align >= r.alignment()) {
                best = r;
            }
        }
        return best;
    }

    public static Component rankName(List<HudNet.Rank> ranks, float align) {
        HudNet.Rank r = rankAt(ranks, align);
        return r != null ? r.shortName(feminine()) : align < 0 ? ENEMY : NEUTRAL;
    }

    /** The full rank name ("Gondor Captain"), for the Factions screen. */
    public static Component fullRankName(List<HudNet.Rank> ranks, float align) {
        HudNet.Rank r = rankAt(ranks, align);
        return r != null ? r.fullName(feminine()) : align < 0 ? ENEMY : NEUTRAL;
    }

    public static Component enemyRank() {
        return ENEMY;
    }

    public static Component neutralRank() {
        return NEUTRAL;
    }

    static boolean feminine() {
        return LotrClientConfig.FEMININE_RANKS.get();
    }

    /** LOTRFunctions.triangleWave: between min and max and back over each period. */
    static float triangleWave(float t, float min, float max, float period) {
        return min + (max - min) * Math.abs(t % period / period - 0.5f) * 2f;
    }

    /** LOTR's alignment text: gold, bordered in black. */
    public static void text(GuiGraphics g, Font font, Component text, int x, int y, float alpha) {
        borderedText(g, font, text, x, y, TEXT_COLOUR, alpha);
    }

    /** LOTR's drawBorderedText: a black outline one pixel round, then the text. */
    public static void borderedText(GuiGraphics g, Font font, Component text, int x, int y, int colour, float alpha) {
        int a = Mth.clamp((int) (alpha * 255f), 4, 255) << 24;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) {
                    g.drawString(font, text.getString(), x + dx, y + dy, a, false);
                }
            }
        }
        g.drawString(font, text, x, y, a | colour & 0xFFFFFF, false);
    }

    private static void blitAt(GuiGraphics g, float x, float y, int u, int v, int w, int h) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(TEXTURE, 0, 0, u, v, w, h, 256, 256);
        g.pose().popPose();
    }
}
