package com.porcupinestudios.ringbearer.api.client.quality;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * The quality preset screen: shown once on the first launch ({@link QualityClient}) and from Options. "Recommended"
 * applies the preset {@link Recommender} picks for this computer; the row below picks one by hand; "Keep my settings"
 * changes nothing.
 */
public class QualityScreen extends Screen {
    private static Hardware hardware;

    private final Screen next;
    private final boolean firstLaunch;
    private Recommender.Result recommended;
    private MultiLineLabel intro = MultiLineLabel.EMPTY;
    private MultiLineLabel limits = MultiLineLabel.EMPTY;
    private MultiLineLabel detected = MultiLineLabel.EMPTY;
    private int introY;
    private int detectedY;
    private int limitsY;
    private int footerY;

    public QualityScreen(Screen next, boolean firstLaunch) {
        super(Component.translatable("gui.ringbearer_api.quality.title"));
        this.next = next;
        this.firstLaunch = firstLaunch;
    }

    public static Hardware hardware() {
        if (hardware == null) {
            hardware = Hardware.probe();
        }
        return hardware;
    }

    @Override
    protected void init() {
        Hardware hw = hardware();
        recommended = Recommender.recommend(hw, QualityPresets.detection());
        detected = MultiLineLabel.create(font, detectedLine(hw), Math.min(width - 40, 360));
        List<QualityPresets.Preset> presets = QualityPresets.presets();
        int w = Math.min(width - 40, 360);

        intro = MultiLineLabel.create(font, Component.translatable("gui.ringbearer_api.quality.intro"), w);
        limits = MultiLineLabel.create(font, limitText(hw), w);

        int y = 18 + 14;
        introY = y;
        y += intro.getLineCount() * 10 + 8;
        detectedY = y;
        y += detected.getLineCount() * 10 + 6;

        QualityPresets.Preset rec = QualityPresets.get(recommended.tier());
        Button recButton = Button.builder(Component.translatable("gui.ringbearer_api.quality.recommended",
                        presetName(recommended.tier())).withStyle(s -> s.withBold(true)), b -> choose(rec))
                .bounds(width / 2 - 110, y, 220, 24).build();
        recButton.setTooltip(Tooltip.create(presetDesc(recommended.tier())));
        recButton.active = rec != null;
        addRenderableWidget(recButton);
        y += 30;
        limitsY = y;
        y += limits.getLineCount() * 10 + (limits.getLineCount() > 0 ? 8 : 0);

        int n = presets.size();
        if (n > 0) {
            int gap = 4;
            int bw = Math.min(80, (width - 20 - gap * (n - 1)) / n);
            int x = width / 2 - (bw * n + gap * (n - 1)) / 2;
            for (QualityPresets.Preset p : presets) {
                MutableComponent label = presetName(p.id());
                if (p.id().equals(recommended.tier())) {
                    label = Component.literal("\u2605 ").append(label);
                }
                Button b = Button.builder(label, btn -> choose(p)).bounds(x, y, bw, 20).build();
                b.setTooltip(Tooltip.create(presetDesc(p.id())));
                addRenderableWidget(b);
                x += bw + gap;
            }
            y += 28;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.ringbearer_api.quality.keep"), b -> keep())
                .bounds(width / 2 - 100, y, 200, 20).build());
        footerY = y + 28;
    }

    private Component detectedLine(Hardware hw) {
        List<String> parts = new ArrayList<>();
        parts.add(hw.gpuName().isEmpty() ? "?" : hw.gpuName());
        if (recommended.vramTrusted()) {
            parts.add(Component.translatable("gui.ringbearer_api.quality.vram",
                    (hw.vramFreeOnly() ? "\u2265 " : "") + Hardware.gb(hw.vramMb())).getString());
        }
        parts.add(Component.translatable("gui.ringbearer_api.quality.heap", Hardware.gb(hw.heapMb())).getString());
        parts.add(Component.translatable("gui.ringbearer_api.quality.threads", hw.threads()).getString());
        // no-break spaces inside each part, so lines wrap only between parts
        parts.replaceAll(p -> p.replace(' ', '\u00a0'));
        return Component.translatable("gui.ringbearer_api.quality.detected", String.join(" \u00b7 ", parts));
    }

    private Component limitText(Hardware hw) {
        if (recommended.limits().isEmpty()) {
            return Component.empty();
        }
        List<String> names = new ArrayList<>();
        boolean heap = false;
        for (Recommender.Limit l : recommended.limits()) {
            names.add(Component.translatable("gui.ringbearer_api.quality.limit." + l.signal(), l.detail()).getString());
            heap |= l.signal().equals("heap");
        }
        MutableComponent text = Component.translatable("gui.ringbearer_api.quality.limited_by", String.join(", ", names));
        if (heap && (hw.systemRamMb() < 0 || hw.systemRamMb() >= hw.heapMb() + 4096)) {
            text.append(" ").append(Component.translatable("gui.ringbearer_api.quality.more_memory"));
        }
        return text.withStyle(s -> s.withColor(0xFFC878));
    }

    static MutableComponent presetName(String id) {
        return Component.translatableWithFallback("gui.ringbearer_api.quality.preset." + id, id);
    }

    private static Component presetDesc(String id) {
        return Component.translatableWithFallback("gui.ringbearer_api.quality.preset." + id + ".desc", "");
    }

    private void choose(QualityPresets.Preset preset) {
        if (preset == null) {
            return;
        }
        PresetApplier.Report report = PresetApplier.apply(preset);
        QualityConfig.CHOSEN_PRESET.set(preset.id());
        QualityConfig.SPEC.save();
        MutableComponent text = Component.translatable("gui.ringbearer_api.quality.done.text", report.applied,
                String.join(", ", report.mods));
        if (report.restart) {
            text.append("\n\n").append(Component.translatable("gui.ringbearer_api.quality.done.restart"));
        }
        if (!report.failures.isEmpty()) {
            text.append("\n\n").append(Component.translatable("gui.ringbearer_api.quality.done.failures",
                    report.failures.size()));
        }
        text.append("\n\n").append(Component.translatable("gui.ringbearer_api.quality.footer"));
        minecraft.setScreen(new AlertScreen(() -> minecraft.setScreen(next),
                Component.translatable("gui.ringbearer_api.quality.done.title", presetName(preset.id())), text,
                CommonComponents.GUI_DONE, true));
    }

    private void keep() {
        if (firstLaunch || QualityConfig.CHOSEN_PRESET.get().isEmpty()) {
            QualityConfig.CHOSEN_PRESET.set("keep");
            QualityConfig.SPEC.save();
        }
        minecraft.setScreen(next);
    }

    @Override
    public void onClose() {
        keep();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 18, 0xFFFFFF);
        intro.renderCentered(g, width / 2, introY, 10, 0xD0D0D0);
        detected.renderCentered(g, width / 2, detectedY, 10, 0xA0A0A0);
        limits.renderCentered(g, width / 2, limitsY, 10, 0xFFC878);
        g.drawCenteredString(font, Component.translatable("gui.ringbearer_api.quality.footer"), width / 2,
                Math.min(footerY, height - 14), 0x808080);
    }
}
