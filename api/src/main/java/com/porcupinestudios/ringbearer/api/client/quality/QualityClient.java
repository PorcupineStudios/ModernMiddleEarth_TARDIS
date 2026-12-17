package com.porcupinestudios.ringbearer.api.client.quality;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Quality presets: the presets as client resources ({@link QualityPresets}), the screen shown when the title screen opens
 * while no preset has been chosen (the first launch), and a button in Options to choose again.
 */
public final class QualityClient {
    private QualityClient() {}

    public static void register(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, QualityConfig.SPEC, "ringbearer_api-quality-client.toml");
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(new QualityPresets()));
        NeoForge.EVENT_BUS.addListener(QualityClient::onOpening);
        NeoForge.EVENT_BUS.addListener(QualityClient::onOptionsInit);
    }

    private static void onOpening(ScreenEvent.Opening e) {
        // every time the title screen opens until a choice is made: another mod's screen (Distant Horizons' update
        // prompt) may take the first opening's place and go back to a new title screen
        if (e.getNewScreen() instanceof TitleScreen title && QualityConfig.ASK_ON_FIRST_LAUNCH.get()
                && QualityConfig.CHOSEN_PRESET.get().isEmpty() && !QualityPresets.presets().isEmpty()) {
            e.setNewScreen(new QualityScreen(title, true));
        }
    }

    private static void onOptionsInit(ScreenEvent.Init.Post e) {
        if (e.getScreen() instanceof OptionsScreen options && QualityConfig.OPTIONS_BUTTON.get()) {
            e.addListener(Button.builder(Component.translatable("gui.ringbearer_api.quality.button"),
                    b -> Minecraft.getInstance().setScreen(new QualityScreen(options, false)))
                    .bounds(4, 4, 110, 20).build());
        }
    }
}
