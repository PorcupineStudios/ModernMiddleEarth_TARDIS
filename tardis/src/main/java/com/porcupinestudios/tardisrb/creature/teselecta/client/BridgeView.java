package com.porcupinestudios.tardisrb.creature.teselecta.client;

import com.porcupinestudios.tardisrb.creature.teselecta.PanelBlock;
import com.porcupinestudios.tardisrb.creature.teselecta.StationBlock;
import com.porcupinestudios.tardisrb.creature.teselecta.TeselectaNet;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Working the machine from its bridge: what the button looked at does, and the captain's chair, where the walking keys,
 * the mouse and the clicks become orders to whoever holds the posts. A button can still be pressed from the chair.
 */
final class BridgeView {
    private static final int GLOW = 0xFF45E8D2;
    private static final int GREY = 0xFF7C8B8C;
    private static final int GAP = 14;
    private static final String[] PARTS = {"legs", "neck", "hands"};

    private static boolean seated;
    private static int manned;
    private static int since;
    private static boolean use;
    private static boolean hitting;
    private static boolean leave;

    private BridgeView() {}

    static void register(IEventBus game) {
        TeselectaNet.onChair = c -> {
            if (c.on() && !seated) {
                since = 0;
            }
            seated = c.on();
            manned = c.manned();
        };
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> seated = false);
        game.addListener(BridgeView::moves);
        game.addListener(BridgeView::clicks);
    }

    static boolean seated() {
        return seated;
    }

    private static boolean has(int part) {
        return (manned & 1 << part) != 0;
    }

    /** Whether a station is in reach under the crosshair: then the mouse is for pressing it, not for the ship. */
    private static boolean atStation() {
        Minecraft mc = Minecraft.getInstance();
        return mc.hitResult instanceof BlockHitResult h && mc.level != null
                && h.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                && mc.level.getBlockState(h.getBlockPos()).getBlock() instanceof StationBlock;
    }

    /** The captain stays in the chair; sneaking gets them up. */
    private static void moves(MovementInputUpdateEvent e) {
        if (!seated) {
            return;
        }
        var in = e.getInput();
        leave |= in.shiftKeyDown && since > 10;
        in.leftImpulse = in.forwardImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    private static void clicks(InputEvent.InteractionKeyMappingTriggered e) {
        if (!seated || !has(2) || atStation()) {
            return;
        }
        if (e.isUseItem()) {
            use = true;
        } else if (!e.isAttack()) {
            return;
        }
        e.setSwingHand(false);
        e.setCanceled(true);
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!seated || p == null) {
            return;
        }
        since++;
        Options o = mc.options;
        boolean free = mc.screen == null;
        boolean panel = atStation();
        int ahead = free ? (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0) : 0;
        int turn = free ? (o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0) : 0;
        boolean hit = free && !panel && has(2) && o.keyAttack.isDown();
        PacketDistributor.sendToServer(new TeselectaNet.Drive(ahead, turn, p.getYRot(), p.getXRot(),
                TeselectaNet.Drive.flags(free && o.keyJump.isDown(), o.keySprint.isDown(), use, hit, hitting && !hit,
                        free && !panel && since > 5, leave)));
        use = false;
        leave = false;
        hitting = hit;
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null || mc.player == null) {
            return;
        }
        int middle = g.guiWidth() / 2;
        if (mc.hitResult instanceof BlockHitResult h) {
            var state = mc.level.getBlockState(h.getBlockPos());
            if (state.getBlock() instanceof PanelBlock b) {
                Component name = Component.translatable("teselecta.panel." + b.panel());
                b.label(state, h.getBlockPos(), h).ifPresentOrElse(
                        l -> plate(g, middle, g.guiHeight() / 2 + 12, Component.translatable("teselecta.button", name, l),
                                GLOW),
                        () -> plate(g, middle, g.guiHeight() / 2 + 12, name, GREY));
            }
        }
        if (seated) {
            int y = g.guiHeight() - 88; // over the messages
            Component[] texts = new Component[PARTS.length];
            int wide = -GAP;
            for (int i = 0; i < PARTS.length; i++) {
                texts[i] = Component.translatable(has(i) ? "teselecta.chair.manned." + PARTS[i]
                        : "teselecta.chair.unmanned", Component.translatable("teselecta.panel." + PARTS[i]));
                wide += mc.font.width(texts[i]) + GAP;
            }
            int x = middle - wide / 2;
            for (int i = 0; i < PARTS.length; i++) {
                int w = mc.font.width(texts[i]);
                plate(g, x + w / 2, y, texts[i], has(i) ? GLOW : GREY);
                x += w + GAP;
            }
            if (since < 120) {
                plate(g, middle, y - 16, Component.translatable("teselecta.chair.leave",
                        mc.options.keyShift.getTranslatedKeyMessage()), GREY);
            }
        }
    }

    private static void plate(GuiGraphics g, int middle, int y, Component text, int colour) {
        var font = Minecraft.getInstance().font;
        int w = font.width(text);
        g.fill(middle - w / 2 - 4, y - 3, middle + w / 2 + 4, y + 10, 0xA00B1618);
        g.drawString(font, text, middle - w / 2, y, colour, false);
    }
}
