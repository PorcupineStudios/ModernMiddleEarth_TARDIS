package com.porcupinestudios.lotrport.progress;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Shields over the network: which shield each player wears (so clients can draw it on their back), opening the shield
 * screen, wearing a shield and stamping a design on the shield in the screen's slot.
 */
public final class ShieldNet {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU,
            LotrPort.MOD_ID);
    public static final Supplier<MenuType<ShieldMenu>> MENU = MENUS.register("shields",
            () -> IMenuTypeExtension.create(ShieldMenu::new));

    /** Remembers what a player wears; set by the client. Does nothing on a dedicated server. */
    public static Consumer<Worn> wornHandler = w -> { };
    /** Client side: shows or refreshes the cape screen (set by the client entry). */
    public static Consumer<CapeList> capeHandler = c -> { };

    private ShieldNet() {}

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
        modBus.addListener(ShieldNet::payloads);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking e) -> {
            if (e.getEntity() instanceof ServerPlayer viewer && e.getTarget() instanceof ServerPlayer target) {
                send(viewer, worn(target));
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                send(p, worn(p));
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                broadcast(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                send(p, worn(p));
            }
        });
    }

    private static Worn worn(ServerPlayer p) {
        return new Worn(p.getId(), Cosmetics.worn(p), Cosmetics.cape(p));
    }

    /** Tells the player and everyone who can see them which shield they wear. */
    static void broadcast(ServerPlayer p) {
        Worn w = worn(p);
        if (p.connection != null && p.connection.hasChannel(w)) { // test players have no channel
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, w);
        }
    }

    private static void send(ServerPlayer to, Worn w) {
        if (to.connection != null && to.connection.hasChannel(w)) { // test players have no channel
            PacketDistributor.sendToPlayer(to, w);
        }
    }

    /** Sends the cape screen's list (and opens the screen if {@code open}). */
    public static void sendCapes(ServerPlayer p, boolean open) {
        CapeList list = new CapeList(Cosmetics.capeEntries(p), Cosmetics.cape(p), open);
        if (p.connection != null && p.connection.hasChannel(list)) { // test players have no channel
            PacketDistributor.sendToPlayer(p, list);
        }
    }

    /** Opens the shield screen with the shields this player can see. */
    public static void open(ServerPlayer p) {
        var entries = Cosmetics.entries(p);
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new ShieldMenu(id, inv, entries),
                Component.translatableWithFallback("lotr.gui.shields.title", "Shields")),
                buf -> ShieldMenu.Entry.LIST.encode(buf, entries));
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToClient(Worn.TYPE, Worn.CODEC, (p, ctx) -> ctx.enqueueWork(
                () -> wornHandler.accept(p)));
        r.playToClient(CapeList.TYPE, CapeList.CODEC, (p, ctx) -> ctx.enqueueWork(() -> capeHandler.accept(p)));
        r.playToServer(OpenCapes.TYPE, OpenCapes.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                sendCapes(sp, true);
            }
        }));
        r.playToServer(WearCape.TYPE, WearCape.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                if (!Cosmetics.wearCape(sp, p.cape())) {
                    sp.displayClientMessage(Component.translatableWithFallback("screen.lotr_port.capes.locked",
                            "You haven't unlocked that cape"), true);
                }
                sendCapes(sp, false);
            }
        }));
        r.playToServer(Open.TYPE, Open.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                open(sp);
            }
        }));
        r.playToServer(Wear.TYPE, Wear.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp && !Cosmetics.wear(sp, p.shield())) {
                sp.displayClientMessage(Component.translatableWithFallback("screen.lotr_port.shields.locked",
                        "You haven't unlocked that shield"), true);
            }
        }));
        r.playToServer(Stamp.TYPE, Stamp.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof ShieldMenu menu
                    && !menu.stamp(sp, p.shield())) {
                sp.displayClientMessage(Component.translatableWithFallback("screen.lotr_port.shields.cannot_stamp",
                        "Put a shield in the slot and pick a shield you have unlocked"), true);
            }
        }));
    }

    /** The shield and cape a player wears ("" for none), sent to them and to everyone tracking them. */
    public record Worn(int entity, String shield, String cape) implements CustomPacketPayload {
        public static final Type<Worn> TYPE = new Type<>(LotrPort.id("shield_worn"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Worn> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Worn::entity, ByteBufCodecs.STRING_UTF8, Worn::shield,
                ByteBufCodecs.STRING_UTF8, Worn::cape, Worn::new);

        @Override
        public Type<Worn> type() {
            return TYPE;
        }
    }

    /** Asks for the shield screen. */
    public record Open() implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(LotrPort.id("shields_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.unit(new Open());

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Wears a shield on the back ("" takes it off). */
    public record Wear(String shield) implements CustomPacketPayload {
        public static final Type<Wear> TYPE = new Type<>(LotrPort.id("shield_wear"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Wear> CODEC =
                ByteBufCodecs.STRING_UTF8.map(Wear::new, Wear::shield).cast();

        @Override
        public Type<Wear> type() {
            return TYPE;
        }
    }

    /** Stamps a design on the shield in the open shield screen's slot ("" clears it). */
    public record Stamp(String shield) implements CustomPacketPayload {
        public static final Type<Stamp> TYPE = new Type<>(LotrPort.id("shield_stamp"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Stamp> CODEC =
                ByteBufCodecs.STRING_UTF8.map(Stamp::new, Stamp::shield).cast();

        @Override
        public Type<Stamp> type() {
            return TYPE;
        }
    }

    /** The capes the player sees, with the one they wear; {@code open} opens the screen, else only refreshes it. */
    public record CapeList(List<ShieldMenu.Entry> capes, String worn, boolean open) implements CustomPacketPayload {
        public static final Type<CapeList> TYPE = new Type<>(LotrPort.id("capes"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CapeList> CODEC = StreamCodec.composite(
                ShieldMenu.Entry.LIST, CapeList::capes, ByteBufCodecs.STRING_UTF8, CapeList::worn,
                ByteBufCodecs.BOOL, CapeList::open, CapeList::new);

        @Override
        public Type<CapeList> type() {
            return TYPE;
        }
    }

    /** Asks for the cape screen. */
    public record OpenCapes() implements CustomPacketPayload {
        public static final Type<OpenCapes> TYPE = new Type<>(LotrPort.id("capes_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenCapes> CODEC = StreamCodec.unit(new OpenCapes());

        @Override
        public Type<OpenCapes> type() {
            return TYPE;
        }
    }

    /** Wears a cape ("" takes it off). */
    public record WearCape(String cape) implements CustomPacketPayload {
        public static final Type<WearCape> TYPE = new Type<>(LotrPort.id("cape_wear"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WearCape> CODEC =
                ByteBufCodecs.STRING_UTF8.map(WearCape::new, WearCape::cape).cast();

        @Override
        public Type<WearCape> type() {
            return TYPE;
        }
    }
}
