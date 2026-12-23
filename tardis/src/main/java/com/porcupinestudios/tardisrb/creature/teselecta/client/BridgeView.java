package com.porcupinestudios.tardisrb.creature.teselecta.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.creature.teselecta.PanelBlock;
import com.porcupinestudios.tardisrb.creature.teselecta.Part;
import com.porcupinestudios.tardisrb.creature.teselecta.StationBlock;
import com.porcupinestudios.tardisrb.creature.teselecta.TeselectaNet;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Working the machine from its bridge: what the key or lever looked at does; at a station, the keys that work it and its
 * dials; in the captain's chair, who has what, and which of them the next order goes to.
 */
final class BridgeView {
    private static final int GLOW = 0xFF45E8D2;
    private static final int AMBER = 0xFFFFB347;
    private static final int GREY = 0xFF7C8B8C;
    private static final int GAP = 6;

    @Nullable
    private static TeselectaNet.Bridge bridge;
    @Nullable
    private static TeselectaNet.Dials dials;
    private static int since;
    private static boolean left;
    private static boolean leftClick;
    private static boolean rightClick;
    private static boolean leave;
    /** The part the captain just picked, or -1. */
    private static int pick = -1;

    private BridgeView() {}

    static void register(IEventBus game) {
        TeselectaNet.onBridge = b -> {
            if (!b.on()) {
                bridge = null;
                dials = null;
                return;
            }
            if (bridge == null || bridge.chair() != b.chair()) {
                since = 0;
                leave = false;
            }
            bridge = b;
        };
        TeselectaNet.onDials = d -> dials = bridge == null ? null : d;
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            bridge = null;
            dials = null;
        });
        game.addListener(BridgeView::moves);
        game.addListener(BridgeView::clicks);
        game.addListener(BridgeView::scrolls);
        game.addListener(BridgeView::numbers);
    }

    /** How the machine stands, while the player is at a station or in the chair. */
    @Nullable
    static TeselectaNet.Dials dials() {
        return dials;
    }

    static boolean at(Part part) {
        return bridge != null && bridge.part() == part;
    }

    /** Whether the player's keys reach {@code part}: at its panel, or in the chair with somebody there to tell. */
    static boolean commands(Part part) {
        LocalPlayer p = Minecraft.getInstance().player;
        return at(part) && (!bridge.chair() || p != null && p.isCreative() || !holder(part).getString().isEmpty());
    }

    private static Component holder(Part part) {
        List<Component> all = bridge.holders();
        return part.ordinal() < all.size() ? all.get(part.ordinal()) : Component.empty();
    }

    /** What of a panel is under the crosshair: a key's name, or empty for its levers; null when it is on no panel. */
    @Nullable
    private static Optional<Component> looked() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult h) || h.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        var state = mc.level.getBlockState(h.getBlockPos());
        return state.getBlock() instanceof PanelBlock b ? b.label(state, h.getBlockPos(), h) : null;
    }

    // ---- keys

    /** Whoever has the levers stays at them; sneaking lets go. */
    private static void moves(MovementInputUpdateEvent e) {
        if (bridge == null) {
            return;
        }
        var in = e.getInput();
        leave |= in.shiftKeyDown && since > 10;
        in.leftImpulse = in.forwardImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    private static void clicks(InputEvent.InteractionKeyMappingTriggered e) {
        if (bridge == null) {
            return;
        }
        if (e.isUseItem()) {
            if (bridge.part() != Part.RIGHT_HAND || pressing()) {
                return;
            }
            rightClick = true;
        } else if (e.isAttack()) {
            leftClick |= !left;
            left = true;
        } else {
            return;
        }
        e.setSwingHand(false);
        e.setCanceled(true);
    }

    /** Whether a click is for what is under the crosshair on the bridge: a key, or another station. */
    private static boolean pressing() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult h) || h.getType() != HitResult.Type.BLOCK
                || !(mc.level.getBlockState(h.getBlockPos()).getBlock() instanceof StationBlock station)) {
            return false;
        }
        Optional<Component> key = looked();
        return key == null || key.isPresent() || bridge.chair() || ((PanelBlock) station).panel() != bridge.part();
    }

    /** From the chair the wheel and the number keys pick who the next order goes to. */
    private static void scrolls(InputEvent.MouseScrollingEvent e) {
        if (bridge != null && bridge.chair() && Minecraft.getInstance().screen == null && e.getScrollDeltaY() != 0) {
            int from = pick >= 0 ? pick : bridge.part().ordinal();
            pick = Math.floorMod(from - (int) Math.signum(e.getScrollDeltaY()), Part.values().length);
            e.setCanceled(true);
        }
    }

    private static void numbers(ClientTickEvent.Pre e) {
        if (bridge == null || !bridge.chair() || Minecraft.getInstance().screen != null) {
            return;
        }
        var keys = Minecraft.getInstance().options.keyHotbarSlots;
        for (int i = 0; i < Part.values().length; i++) {
            while (keys[i].consumeClick()) {
                pick = i;
            }
        }
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (bridge == null || mc.player == null) {
            return;
        }
        since++;
        Options o = mc.options;
        boolean free = mc.screen == null;
        left &= free && o.keyAttack.isDown();
        int ahead = free ? (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0) : 0;
        int right = free ? (o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0) : 0;
        PacketDistributor.sendToServer(TeselectaNet.Drive.of(ahead, right, pick, free && o.keyJump.isDown(),
                o.keySprint.isDown(), left || leftClick, leftClick, rightClick, leave));
        leftClick = false;
        rightClick = false;
        leave = false;
        pick = -1;
    }

    // ---- what it shows

    /** What her eyes are on, drawn round in the world outside: seen through the windows. */
    static void outline(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 camera, float partial) {
        Minecraft mc = Minecraft.getInstance();
        TeselectaNet.Dials d = dials;
        if (d == null || at(Part.LEGS) || d.distance() <= 0 || mc.level == null
                || !mc.level.dimension().location().equals(d.world())) {
            return;
        }
        Entity e = d.entity() == 0 ? null : mc.level.getEntity(d.entity());
        if (d.entity() != 0 && e == null) {
            return;
        }
        AABB box = e == null ? new AABB(d.at())
                : e.getBoundingBox().move(e.getPosition(partial).subtract(e.position()));
        boolean near = d.inReach();
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()),
                box.inflate(0.004).move(camera.reverse()), near ? 1 : 0.27F, near ? 0.7F : 0.91F, near ? 0.28F : 0.82F, 1);
        buffers.endBatch(RenderType.lines());
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null || mc.player == null) {
            return;
        }
        int middle = g.guiWidth() / 2;
        int under = g.guiHeight() / 2 + 12;
        Optional<Component> looked = looked();
        if (looked != null && mc.hitResult instanceof BlockHitResult h
                && mc.level.getBlockState(h.getBlockPos()).getBlock() instanceof PanelBlock b) {
            if (looked.isPresent()) {
                plate(g, middle, under, Component.translatable("teselecta.button", b.panel().title(), looked.get()), GLOW);
            } else if (bridge == null || bridge.chair() || !at(b.panel())) {
                plate(g, middle, under, Component.translatable("teselecta.take", b.panel().title()), AMBER);
            }
        } else if (dials != null && dials.distance() > 0 && !at(Part.LEGS)) {
            plate(g, middle, under, Component.translatable("teselecta.sight", dials.what(),
                    String.format(java.util.Locale.ROOT, "%.1f", dials.distance())), dials.inReach() ? AMBER : GLOW);
        }
        if (bridge == null) {
            return;
        }
        int y = g.guiHeight() - 88; // over the messages
        if (bridge.chair()) {
            crew(g, middle, y);
            y -= 16;
        }
        boolean obeyed = commands(bridge.part());
        plate(g, middle, y, obeyed ? hint() : Component.translatable("teselecta.nobody_there", bridge.part().title()),
                obeyed ? GLOW : GREY);
        if (dials != null) {
            gauges(g, middle, y - 24);
        }
        if (since < 120) {
            plate(g, middle, y - 46, Component.translatable("teselecta.chair.leave",
                    mc.options.keyShift.getTranslatedKeyMessage()), GREY);
        }
    }

    /** What the keys do here. */
    private static Component hint() {
        Options o = Minecraft.getInstance().options;
        Component name = bridge.part().title();
        String key = "teselecta.hint." + bridge.part().id();
        return switch (bridge.part()) {
            case LEGS -> Component.translatable(key, name, o.keyUp.getTranslatedKeyMessage(),
                    o.keyDown.getTranslatedKeyMessage(), o.keyLeft.getTranslatedKeyMessage(),
                    o.keyRight.getTranslatedKeyMessage(), o.keyJump.getTranslatedKeyMessage(),
                    o.keyAttack.getTranslatedKeyMessage());
            case NECK -> Component.translatable(key, name, o.keyUp.getTranslatedKeyMessage(),
                    o.keyDown.getTranslatedKeyMessage(), o.keyLeft.getTranslatedKeyMessage(),
                    o.keyRight.getTranslatedKeyMessage(), o.keyJump.getTranslatedKeyMessage());
            case LEFT_HAND -> Component.translatable(key, name, o.keyAttack.getTranslatedKeyMessage());
            case RIGHT_HAND -> Component.translatable(key, name, o.keyUse.getTranslatedKeyMessage());
            case SYSTEMS -> Component.translatable(key, name);
        };
    }

    /** The captain's board: every station, who has it, and which one is listening. */
    private static void crew(GuiGraphics g, int middle, int y) {
        var font = Minecraft.getInstance().font;
        Part[] parts = Part.values();
        Component[] texts = new Component[parts.length];
        int wide = -GAP;
        for (Part p : parts) {
            Component who = holder(p);
            texts[p.ordinal()] = Component.translatable("teselecta.board", p.ordinal() + 1, p.title(),
                    who.getString().isEmpty() ? Component.translatable("teselecta.board.nobody") : who);
            wide += font.width(texts[p.ordinal()]) + 8 + GAP;
        }
        float fit = Math.min(1, (g.guiWidth() - 16F) / wide);
        g.pose().pushPose();
        g.pose().translate(middle, y, 0);
        g.pose().scale(fit, fit, 1);
        int x = -wide / 2;
        for (Part p : parts) {
            int w = font.width(texts[p.ordinal()]) + 8;
            plate(g, x + w / 2, 0, texts[p.ordinal()], at(p) ? AMBER : holder(p).getString().isEmpty() ? GREY : GLOW);
            if (at(p)) {
                g.fill(x, 10, x + w, 11, AMBER);
            }
            x += w + GAP;
        }
        g.pose().popPose();
    }

    /** The dials that matter at this station: where the feet point and the head turns, and the lever's notch. */
    private static void gauges(GuiGraphics g, int middle, int y) {
        TeselectaNet.Dials d = dials;
        var font = Minecraft.getInstance().font;
        int half = 60;
        switch (bridge.part()) {
            case LEGS, NECK -> {
                boolean legs = at(Part.LEGS);
                g.fill(middle - half - 4, y - 3, middle + half + 4, y + 17, 0xA00B1618);
                // a tape of the compass, over the feet for the legs and over the eyes for the neck
                float centre = legs ? d.heading() : d.heading() + d.neck();
                for (int a = -180; a < 180; a += 15) {
                    float off = Mth.wrapDegrees(a - centre);
                    if (Math.abs(off) > 58) {
                        continue;
                    }
                    int x = middle + Math.round(off);
                    boolean main = a % 90 == 0;
                    g.fill(x, y + (main ? 9 : 12), x + 1, y + 15, main ? GLOW : GREY);
                    if (main) {
                        String s = Component.translatable("teselecta.compass." + Math.floorMod(a, 360) / 90).getString();
                        g.drawString(font, s, x - font.width(s) / 2, y - 1, GLOW, false);
                    }
                }
                int other = Math.round(Mth.clamp(legs ? d.neck() : -d.neck(), -57, 57));
                g.fill(middle + other - 1, y + 9, middle + other + 2, y + 15, AMBER);
                g.fill(middle, y + 7, middle + 1, y + 16, 0xFFFFFFFF);
                if (!legs) { // the tilt, up the side
                    int x = middle + half + 8;
                    g.fill(x, y - 3, x + 7, y + 17, 0xA00B1618);
                    int at = y + 7 + Math.round(d.pitch() / 90 * 9);
                    g.fill(x + 1, y + 7, x + 6, y + 8, GREY);
                    g.fill(x + 1, at, x + 6, at + 1, GLOW);
                } else if (d.latched() || d.walking()) {
                    plate(g, middle + half + 40, y + 4, Component.translatable(d.latched() ? "teselecta.gauge.latched"
                            : d.running() ? "teselecta.gauge.running" : "teselecta.gauge.walking"),
                            d.latched() ? AMBER : GLOW);
                }
            }
            case LEFT_HAND -> {
                if (d.breaking()) {
                    g.fill(middle - half - 2, y + 4, middle + half + 2, y + 14, 0xA00B1618);
                    g.fill(middle - half, y + 6, middle - half + Math.round(2 * half * Mth.clamp(d.broken(), 0, 1)),
                            y + 12, AMBER);
                }
            }
            default -> { }
        }
    }

    private static void plate(GuiGraphics g, int middle, int y, Component text, int colour) {
        var font = Minecraft.getInstance().font;
        int w = font.width(text);
        g.fill(middle - w / 2 - 4, y - 3, middle + w / 2 + 4, y + 10, 0xA00B1618);
        g.drawString(font, text, middle - w / 2, y, colour, false);
    }
}
