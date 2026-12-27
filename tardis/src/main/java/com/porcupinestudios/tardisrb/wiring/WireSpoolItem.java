package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * The wiring tool. Click a port, then the port it should go to; the wire lays itself. Blocks clicked in between are
 * gone past on the way. Sneak-click a port to take its wires off, or a wire to take off that one. Used in the air it changes colour, or lets go of a
 * wire that was started.
 */
public final class WireSpoolItem extends Item {
    /** The order colours come up in: easily told apart first. */
    public static final int[] COLORS = {DyeColor.RED.getId(), DyeColor.YELLOW.getId(), DyeColor.LIME.getId(),
        DyeColor.LIGHT_BLUE.getId(), DyeColor.ORANGE.getId(), DyeColor.MAGENTA.getId(), DyeColor.WHITE.getId(),
        DyeColor.CYAN.getId(), DyeColor.PINK.getId(), DyeColor.BLUE.getId(), DyeColor.GREEN.getId(),
        DyeColor.PURPLE.getId(), DyeColor.LIGHT_GRAY.getId(), DyeColor.BROWN.getId()};
    private static final int VIA = 16;

    /** What the spool is doing: the colour it lays next and, if a wire was started, where and past what. */
    public record Spool(int color, Optional<End> start, Optional<ResourceKey<Level>> world, List<BlockPos> via) {
        public static final Spool FRESH = new Spool(0, Optional.empty(), Optional.empty(), List.of());
        public static final Codec<Spool> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("color", 0).forGetter(Spool::color),
                End.CODEC.optionalFieldOf("start").forGetter(Spool::start),
                ResourceKey.codec(Registries.DIMENSION).optionalFieldOf("world").forGetter(Spool::world),
                BlockPos.CODEC.listOf().optionalFieldOf("via", List.of()).forGetter(Spool::via))
                .apply(i, Spool::new));

        public int dye() {
            return COLORS[Math.floorMod(color, COLORS.length)];
        }

        Spool next(int by) {
            return new Spool(Math.floorMod(color + by, COLORS.length), start, world, via);
        }

        Spool idle() {
            return new Spool(color, Optional.empty(), Optional.empty(), List.of());
        }

        /** Where the wire was started, if that was in this world. */
        public Optional<End> startIn(Level level) {
            return world.isPresent() && world.get().equals(level.dimension()) ? start : Optional.empty();
        }
    }

    public WireSpoolItem(Properties p) {
        super(p);
    }

    /** Whether this lays wires or buses, and so shows ports and follows wires. */
    public static boolean tool(ItemStack stack) {
        return stack.getItem() instanceof WireSpoolItem || stack.getItem() instanceof BusItem;
    }

    /** Whether whoever looks here has such a tool in hand. */
    static boolean held(net.minecraft.world.phys.shapes.CollisionContext c) {
        return c instanceof net.minecraft.world.phys.shapes.EntityCollisionContext e
                && e.getEntity() instanceof Player p && (tool(p.getMainHandItem()) || tool(p.getOffhandItem()));
    }

    public static Spool spool(ItemStack stack) {
        return stack.getOrDefault(Wiring.SPOOL_DATA.get(), Spool.FRESH);
    }

    private static void set(ItemStack stack, Spool s) {
        stack.set(Wiring.SPOOL_DATA.get(), s);
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Level level = c.getLevel();
        Player player = c.getPlayer();
        if (player == null || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        Spool s = spool(c.getItemInHand());
        SignalPorts ports = machine(level, c.getClickedPos());
        if (ports == null && s.startIn(level).isEmpty()) {
            if (player.isSecondaryUseActive() && level instanceof ServerLevel server) {
                WireNet.get(server).aimed(server, player.getEyePosition(), c.getClickLocation()).ifPresent(w -> {
                    say(player, Component.translatable("tardis_rb.wire.cut_one", Ports.name(level, w.from()),
                            Ports.name(level, w.to())));
                    WireNet.get(server).cut(server, w.id());
                    sound(level, player, 0.6F);
                });
            }
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            click(server, player, c, s, ports);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The machine a block belongs to (a big one answers from any of its blocks). */
    public static SignalPorts machine(Level level, BlockPos pos) {
        return Ports.of(level, home(level, pos));
    }

    public static BlockPos home(Level level, BlockPos pos) {
        SignalPorts p = Ports.of(level, pos);
        return p == null ? pos : p.home(pos);
    }

    private static void click(ServerLevel level, Player player, UseOnContext c, Spool s, SignalPorts ports) {
        ItemStack stack = c.getItemInHand();
        BlockPos home = home(level, c.getClickedPos());
        Optional<End> start = s.startIn(level);
        if (ports == null) {
            if (s.via().size() < VIA) {
                List<BlockPos> via = new ArrayList<>(s.via());
                via.add(c.getClickedPos().relative(c.getClickedFace()));
                set(stack, new Spool(s.color(), s.start(), s.world(), via));
                say(player, Component.translatable("tardis_rb.wire.via", via.size()));
                sound(level, player, 1.4F);
            }
            return;
        }
        WireNet net = WireNet.get(level);
        if (player.isSecondaryUseActive() && start.isEmpty()) {
            SignalPorts.Port port = Ports.aim(ports, home, c.getClickLocation(), null);
            int n = port == null ? 0 : net.cut(level, new End(home, port.id()));
            if (port != null) {
                say(player, Component.translatable(n == 0 ? "tardis_rb.wire.none" : "tardis_rb.wire.cut",
                        port.name(), n));
                sound(level, player, 0.6F);
            }
            return;
        }
        SignalPorts first = start.map(e -> Ports.of(level, e.pos())).orElse(null);
        SignalPorts.Port begin = first == null ? null : first.port(start.get().port());
        SignalPorts.Port port = Ports.aim(ports, home, c.getClickLocation(), begin == null ? null : !begin.output());
        if (port == null) {
            say(player, Component.translatable(begin.output() ? "tardis_rb.wire.need_in" : "tardis_rb.wire.need_out")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        End here = new End(home, port.id());
        if (begin == null) {
            if (!port.output() && net.into(here).isPresent()) {
                say(player, Component.translatable("tardis_rb.wire.taken", port.name()).withStyle(ChatFormatting.RED));
                return;
            }
            set(stack, new Spool(s.color(), Optional.of(here), Optional.of(level.dimension()), List.of()));
            say(player, Component.translatable(port.output() ? "tardis_rb.wire.from" : "tardis_rb.wire.to",
                    port.name()));
            sound(level, player, 1.2F);
            return;
        }
        boolean forward = begin.output();
        List<BlockPos> via = forward ? s.via() : s.via().reversed();
        Optional<Component> problem = net.lay(level, forward ? start.get() : here, forward ? here : start.get(),
                s.dye(), via);
        if (problem.isPresent()) {
            say(player, problem.get().copy().withStyle(ChatFormatting.RED));
            sound(level, player, 0.5F);
            return;
        }
        set(stack, s.idle().next(1));
        say(player, Component.translatable("tardis_rb.wire.done", forward ? begin.name() : port.name(),
                forward ? port.name() : begin.name()));
        level.playSound(null, player.blockPosition(), SoundEvents.TRIPWIRE_ATTACH, SoundSource.BLOCKS, 0.8F, 1.1F);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            Spool s = spool(stack);
            if (s.start().isPresent()) {
                set(stack, s.idle());
                say(player, Component.translatable("tardis_rb.wire.let_go"));
            } else {
                Spool n = s.next(player.isSecondaryUseActive() ? -1 : 1);
                set(stack, n);
                say(player, color(n));
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static MutableComponent color(Spool s) {
        DyeColor d = DyeColor.byId(s.dye());
        return Component.translatable("color.minecraft." + d.getName()).withColor(d.getTextColor());
    }

    static void say(Player player, Component text) {
        player.displayClientMessage(text, true);
    }

    static void sound(Level level, Player player, float pitch) {
        level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4F, pitch);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext c, List<Component> lines, TooltipFlag flag) {
        lines.add(color(spool(stack)));
        for (int i = 1; i <= 3; i++) {
            lines.add(Component.translatable("item.tardis_rb.wire_spool.tip" + i).withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return spool(stack).start().isPresent();
    }

    /** The value a strand shows in words, for the tool's read-out. */
    public static String show(Signal kind, double v) {
        return kind == Signal.LEVEL && !Signal.none(v) ? kind.show(v) + " of 15" : kind.show(v);
    }
}
