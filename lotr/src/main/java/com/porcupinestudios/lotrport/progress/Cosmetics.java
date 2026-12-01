package com.porcupinestudios.lotrport.progress;

import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.content.ContentData;
import com.porcupinestudios.lotrport.content.LotrComponents;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * LOTR's shields (LOTRShields) and capes (LOTRCapes) as a player's chosen cosmetic, kept in attachments. In LOTR
 * only NPCs wore capes; here a player can wear one (drawn as their vanilla cape, client/ShieldDesigns), unlocked by
 * {@code data/<ns>/cape_unlock/<cape>.json} (same rule as shields; a cape with no file is for operators). A worn
 * shield is drawn on the player's back (client/ShieldLayer, as LOTRRenderShield did); at the shield screen
 * ({@link ShieldMenu}) a player picks one and can also stamp it on a real shield, which then draws with that design.
 *
 * <p>Who may use a shield: {@code shields.json} (from LOTR) gives alignment shields their faction and 1000
 * alignment. {@code data/<ns>/shield_unlock/<shield>.json} (reloaded with /reload) overrides or adds rules: any of
 * {@code faction} + {@code alignment}, {@code achievements} (how many of LOTR's achievements),
 * {@code achievement} (one, by LOTR name) must all hold. Shields with no rule (LOTR's exclusive ones, handed out to
 * named players) are for operators only.
 */
public final class Cosmetics {
    static final Map<String, JsonObject> SHIELDS = load("shields.json");
    static final Map<String, JsonObject> CAPES = load("capes.json");

    /** A shield's unlock rule from data; every part given must hold. */
    public record ShieldUnlock(Optional<ResourceLocation> faction, Optional<Float> alignment,
            Optional<Integer> achievements, Optional<String> achievement, boolean operator, boolean hidden) {
        public static final Codec<ShieldUnlock> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("faction").forGetter(ShieldUnlock::faction),
                Codec.FLOAT.optionalFieldOf("alignment").forGetter(ShieldUnlock::alignment),
                Codec.INT.optionalFieldOf("achievements").forGetter(ShieldUnlock::achievements),
                Codec.STRING.optionalFieldOf("achievement").forGetter(ShieldUnlock::achievement),
                Codec.BOOL.optionalFieldOf("operator", false).forGetter(ShieldUnlock::operator),
                Codec.BOOL.optionalFieldOf("hidden", false).forGetter(ShieldUnlock::hidden))
                .apply(i, ShieldUnlock::new));
    }

    private static final CodecJsonLoader<ShieldUnlock> UNLOCKS =
            new CodecJsonLoader<>("shield_unlock", ShieldUnlock.CODEC);
    /** Capes use the same rule; {@code hidden} keeps a cape off the list (LOTR's galadhrimSmith has no texture). */
    private static final CodecJsonLoader<ShieldUnlock> CAPE_UNLOCKS =
            new CodecJsonLoader<>("cape_unlock", ShieldUnlock.CODEC);

    private Cosmetics() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(UNLOCKS);
            e.addListener(CAPE_UNLOCKS);
        });
    }

    private static Map<String, JsonObject> load(String file) {
        Map<String, JsonObject> m = new LinkedHashMap<>();
        for (JsonObject o : ContentData.read(file)) {
            m.put(o.get("id").getAsString(), o);
        }
        return m;
    }

    /** Every shield in LOTR's order (alignment, then achievable, then exclusive). */
    public static Map<String, JsonObject> shields() {
        return SHIELDS;
    }

    public static Optional<JsonObject> shield(String id) {
        return Optional.ofNullable(SHIELDS.get(id));
    }

    /** The texture of a shield ({@code lotr_port:textures/entity/shield/<id>.png}, read from LOTR's jar). */
    public static Optional<ResourceLocation> shieldTexture(String id) {
        return shield(id).map(s -> ResourceLocation.parse(s.get("texture").getAsString()));
    }

    /** The data rule for a shield, if a {@code shield_unlock} file names it. */
    public static Optional<ShieldUnlock> unlockRule(String id) {
        return Optional.ofNullable(UNLOCKS.entries().get(LotrPort.id(id)));
    }

    public static boolean shieldUnlocked(ServerPlayer p, JsonObject s) {
        String id = s.get("id").getAsString();
        Optional<ShieldUnlock> rule = unlockRule(id);
        if (rule.isPresent()) {
            return meets(p, rule.get());
        }
        if (s.has("faction")) {
            return Alignment.get(p, ResourceLocation.parse(s.get("faction").getAsString()))
                    >= ContentData.num(s, "alignment", 1000);
        }
        return p.hasPermissions(2);
    }

    private static boolean meets(ServerPlayer p, ShieldUnlock u) {
        if (u.operator() && !p.hasPermissions(2)) {
            return false;
        }
        boolean any = u.operator();
        if (u.faction().isPresent()) {
            any = true;
            if (Alignment.get(p, u.faction().get()) < u.alignment().orElse(1000f)) {
                return false;
            }
        }
        if (u.achievements().isPresent()) {
            any = true;
            if (Achievements.count(p) < u.achievements().get()) {
                return false;
            }
        }
        if (u.achievement().isPresent()) {
            any = true;
            if (!Achievements.has(p, u.achievement().get())) {
                return false;
            }
        }
        return any || p.hasPermissions(2);
    }

    /** Hidden shields (LOTR's) are only listed to players who may wear them. */
    public static boolean shieldListed(ServerPlayer p, JsonObject s) {
        return !ContentData.bool(s, "hidden", false) || shieldUnlocked(p, s);
    }

    /** The shields the player sees on the shield screen, with whether each is theirs to use. */
    public static List<ShieldMenu.Entry> entries(ServerPlayer p) {
        List<ShieldMenu.Entry> out = new ArrayList<>();
        for (JsonObject s : SHIELDS.values()) {
            if (shieldListed(p, s)) {
                out.add(new ShieldMenu.Entry(s.get("id").getAsString(), shieldUnlocked(p, s)));
            }
        }
        return out;
    }

    /** The shield the player wears on their back ("" for none). */
    public static String worn(ServerPlayer p) {
        return p.getData(LotrRegistries.SHIELD);
    }

    /** Wears a shield ("" takes it off); false if it isn't theirs. Everyone who can see the player is told. */
    public static boolean wear(ServerPlayer p, String id) {
        if (!id.isEmpty()) {
            JsonObject s = SHIELDS.get(id);
            if (s == null || !shieldUnlocked(p, s)) {
                return false;
            }
        }
        p.setData(LotrRegistries.SHIELD, id);
        ShieldNet.broadcast(p);
        return true;
    }

    /** Whether a stack can carry a LOTR shield design (vanilla's shield, which the design is drawn over). */
    public static boolean designable(ItemStack stack) {
        return stack.is(Items.SHIELD);
    }

    /** Stamps a design on a shield ("" clears it); false if the design isn't the player's or it's no shield. */
    public static boolean stamp(ServerPlayer p, ItemStack stack, String id) {
        if (stack.isEmpty() || !designable(stack)) {
            return false;
        }
        if (id.isEmpty()) {
            stack.remove(LotrComponents.SHIELD_DESIGN.get());
            return true;
        }
        JsonObject s = SHIELDS.get(id);
        if (s == null || !shieldUnlocked(p, s)) {
            return false;
        }
        stack.set(LotrComponents.SHIELD_DESIGN.get(), id);
        return true;
    }

    /** Every cape in LOTR's order. */
    public static Map<String, JsonObject> capes() {
        return CAPES;
    }

    /** The data rule for a cape, if a {@code cape_unlock} file names it. */
    public static Optional<ShieldUnlock> capeRule(String id) {
        return Optional.ofNullable(CAPE_UNLOCKS.entries().get(LotrPort.id(id)));
    }

    /** A cape is the player's if its rule holds; capes with no rule are for operators. */
    public static boolean capeUnlocked(ServerPlayer p, String id) {
        if (!CAPES.containsKey(id)) {
            return false;
        }
        Optional<ShieldUnlock> rule = capeRule(id);
        return rule.isPresent() ? !rule.get().hidden() && meets(p, rule.get()) : p.hasPermissions(2);
    }

    /** The capes the player sees on the cape screen (not hidden ones; operator capes only to operators). */
    public static List<ShieldMenu.Entry> capeEntries(ServerPlayer p) {
        List<ShieldMenu.Entry> out = new ArrayList<>();
        for (String id : CAPES.keySet()) {
            Optional<ShieldUnlock> rule = capeRule(id);
            if (rule.map(ShieldUnlock::hidden).orElse(false)) {
                continue;
            }
            boolean unlocked = capeUnlocked(p, id);
            if (unlocked || rule.map(r -> !r.operator()).orElse(false)) {
                out.add(new ShieldMenu.Entry(id, unlocked));
            }
        }
        return out;
    }

    /** The cape the player wears ("" for none). */
    public static String cape(ServerPlayer p) {
        return p.getData(LotrRegistries.CAPE);
    }

    /** Wears a cape ("" takes it off); false if it isn't theirs. Everyone who can see the player is told. */
    public static boolean wearCape(ServerPlayer p, String id) {
        if (!id.isEmpty() && !capeUnlocked(p, id)) {
            return false;
        }
        p.setData(LotrRegistries.CAPE, id);
        ShieldNet.broadcast(p);
        return true;
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> d) {
        d.register(command("lotr_shield", SHIELDS, true));
        d.register(command("lotr_cape", CAPES, false));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> command(String name,
            Map<String, JsonObject> all, boolean shield) {
        return Commands.literal(name)
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (shield) { // no argument: the shield screen, as LOTR's menu opened it
                        ShieldNet.open(p);
                    } else {
                        ShieldNet.sendCapes(p, true);
                    }
                    return 1;
                })
                .then(Commands.literal("clear").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    if (shield) {
                        wear(p, "");
                    } else {
                        wearCape(p, "");
                    }
                    return 1;
                }))
                .then(Commands.argument("id", StringArgumentType.word())
                        .suggests((ctx, b) -> {
                            all.keySet().forEach(b::suggest);
                            return b.buildFuture();
                        })
                        .executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            JsonObject o = all.get(StringArgumentType.getString(ctx, "id"));
                            boolean ok = o != null && (shield ? wear(p, o.get("id").getAsString())
                                    : wearCape(p, o.get("id").getAsString()));
                            if (!ok) {
                                ctx.getSource().sendFailure(Component.literal("Not unlocked"));
                                return 0;
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal("Now wearing " + o.get("id")
                                    .getAsString()), false);
                            return 1;
                        }));
    }
}
