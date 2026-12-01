package com.porcupinestudios.lotrport.net;

import com.porcupinestudios.lotrport.LotrPort;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * What the HUD needs from the server: the alignment bar for the faction the player watches, the floating pop-ups over
 * kills and quest givers, and the alignment drain's notice. Sent by {@code faction.AlignmentHud}; the client handlers
 * are set by client setup, so common code never names the HUD.
 */
public final class HudNet {
    /** Shows the alignment bar; set by the client. Does nothing on a dedicated server. */
    public static Consumer<AlignmentBar> barHandler = bar -> { };
    /** Shows an alignment pop-up; set by the client. */
    public static Consumer<AlignmentBonus> bonusHandler = bonus -> { };
    /** Shows the alignment drain's icon by the bar; set by the client. */
    public static Consumer<AlignmentDrain> drainHandler = drain -> { };

    /**
     * LOTR's floating alignment pop-up (LOTREntityAlignmentBonus) over a kill or a quest giver: one faction's change
     * by the ring, and below it what earned it. The server picks the faction as LOTR's renderer did: the watched one
     * if it changed, else the one most at stake.
     *
     * @param title what earned it (the kind of NPC killed, "Mini-quest")
     * @param faction the faction shown
     * @param amount its change
     * @param watched whether it is the faction on the alignment bar (others draw at half size, "(Gondor...)")
     * @param life ticks it stays up: LOTR's 80, plus up to 220 for big changes
     */
    public record AlignmentBonus(double x, double y, double z, Component title, Component faction, float amount,
            boolean watched, int life) implements CustomPacketPayload {
        public static final Type<AlignmentBonus> TYPE = new Type<>(LotrPort.id("alignment_bonus"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AlignmentBonus> CODEC = StreamCodec.of(
                (buf, b) -> {
                    buf.writeDouble(b.x);
                    buf.writeDouble(b.y);
                    buf.writeDouble(b.z);
                    ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, b.title);
                    ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, b.faction);
                    buf.writeFloat(b.amount);
                    buf.writeBoolean(b.watched);
                    buf.writeVarInt(b.life);
                },
                buf -> new AlignmentBonus(buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf),
                        ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), buf.readFloat(), buf.readBoolean(),
                        buf.readVarInt()));

        @Override
        public Type<AlignmentBonus> type() {
            return TYPE;
        }
    }

    /** LOTR's alignment drain: {@code factions} factions just lost standing for the player's mortal enemies. */
    public record AlignmentDrain(int factions) implements CustomPacketPayload {
        public static final Type<AlignmentDrain> TYPE = new Type<>(LotrPort.id("alignment_drain"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AlignmentDrain> CODEC =
                ByteBufCodecs.VAR_INT.map(AlignmentDrain::new, AlignmentDrain::factions).cast();

        @Override
        public Type<AlignmentDrain> type() {
            return TYPE;
        }
    }

    private HudNet() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(HudNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("2");
        r.playToClient(AlignmentBar.TYPE, AlignmentBar.CODEC, (p, ctx) -> ctx.enqueueWork(() -> barHandler.accept(p)));
        r.playToClient(AlignmentBonus.TYPE, AlignmentBonus.CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> bonusHandler.accept(p)));
        r.playToClient(AlignmentDrain.TYPE, AlignmentDrain.CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> drainHandler.accept(p)));
        r.playToServer(CycleView.TYPE, CycleView.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) {
                com.porcupinestudios.lotrport.faction.AlignmentHud.cycle(sp, p.step());
            }
        }));
    }

    /**
     * The alignment bar's arrow keys (as LOTR's): left/right show the previous (-1) or next (1) faction in the region,
     * up/down the previous ({@code -REGION}) or next ({@code REGION}) region.
     */
    public record CycleView(int step) implements CustomPacketPayload {
        public static final int REGION = 2;
        public static final Type<CycleView> TYPE = new Type<>(LotrPort.id("cycle_view"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CycleView> CODEC =
                ByteBufCodecs.VAR_INT.map(CycleView::new, CycleView::step).cast();

        @Override
        public Type<CycleView> type() {
            return TYPE;
        }
    }

    /**
     * A rank: the alignment it starts at, its lang key and a fallback name. LOTR's lang has the short name (the key),
     * the full name ({@code .f}: "Gondor Captain") and, for gendered ranks, feminine forms ({@code _fm}, {@code
     * _fm.f}); the client picks by its feminine-ranks setting.
     */
    public record Rank(float alignment, String key, String fallback, boolean gendered) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Rank> CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT, Rank::alignment,
                ByteBufCodecs.STRING_UTF8, Rank::key,
                ByteBufCodecs.STRING_UTF8, Rank::fallback,
                ByteBufCodecs.BOOL, Rank::gendered,
                Rank::new);

        /** The short name ("Captain"); feminine if asked and the rank has one. */
        public Component shortName(boolean feminine) {
            return Component.translatableWithFallback(form(feminine), fallback);
        }

        /** The full name ("Gondor Captain"), else the short one. */
        public Component fullName(boolean feminine) {
            return Component.translatableWithFallback(form(feminine) + ".f",
                    net.minecraft.locale.Language.getInstance().getOrDefault(form(feminine), fallback));
        }

        private String form(boolean feminine) {
            return feminine && gendered ? key + "_fm" : key;
        }
    }

    /**
     * The watched faction and the player's standing with it.
     *
     * @param faction the faction id, "" when there's nothing to show
     * @param ranks the faction's ranks, lowest first (empty for realms and rankless factions)
     */
    public record AlignmentBar(String faction, Component name, int color, float alignment, int flags,
            List<Rank> ranks) implements CustomPacketPayload {
        public static final AlignmentBar NONE = new AlignmentBar("", Component.empty(), 0, 0f, 0, List.of());
        public static final int PLEDGED = 1;
        /** The faction's reach (FactionInfluence.Reach ordinal) sits in bits 1-2. */
        public static final int REACH_SHIFT = 1;
        /** Near a faction NPC: the bar shows even outside Middle-earth. */
        public static final int NEAR_NPC = 8;

        /** Out in the faction's influence range, how strongly its arrows show (0-255) sits in bits 4-11. */
        public static final int FADE_SHIFT = 4;

        public static int flags(boolean pledged, int reach, boolean nearNpc, float fade) {
            int f = Math.round(Math.max(0f, Math.min(1f, fade)) * 255);
            return (pledged ? PLEDGED : 0) | (reach & 3) << REACH_SHIFT | (nearNpc ? NEAR_NPC : 0) | f << FADE_SHIFT;
        }

        /** Off its land and away from its people, how much a kill still counts out in its range (0..1): the arrows' alpha. */
        public float zoneFade() {
            return (flags >> FADE_SHIFT & 255) / 255f;
        }

        public boolean pledged() {
            return (flags & PLEDGED) != 0;
        }

        /** 0 none (kills count only by the range's strength, {@link #zoneFade}), 1 near its people, 2 on its land. */
        public int reach() {
            return flags >> REACH_SHIFT & 3;
        }

        public boolean nearNpc() {
            return (flags & NEAR_NPC) != 0;
        }
        public static final Type<AlignmentBar> TYPE = new Type<>(LotrPort.id("alignment_bar"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AlignmentBar> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, AlignmentBar::faction,
                ComponentSerialization.TRUSTED_STREAM_CODEC, AlignmentBar::name,
                ByteBufCodecs.INT, AlignmentBar::color,
                ByteBufCodecs.FLOAT, AlignmentBar::alignment,
                ByteBufCodecs.VAR_INT, AlignmentBar::flags,
                Rank.CODEC.apply(ByteBufCodecs.list()), AlignmentBar::ranks,
                AlignmentBar::new);

        public boolean present() {
            return !faction.isEmpty();
        }

        @Override
        public Type<AlignmentBar> type() {
            return TYPE;
        }
    }
}
