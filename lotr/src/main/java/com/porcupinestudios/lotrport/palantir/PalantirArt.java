package com.porcupinestudios.lotrport.palantir;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.faction.Pledges;
import com.porcupinestudios.lotrport.travel.FastTravel;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.ringbearer.api.scry.ScryArt;
import com.porcupinestudios.ringbearer.api.scry.ScryNet;
import com.porcupinestudios.ringbearer.api.scry.ScrySettings;
import com.porcupinestudios.ringbearer.api.scry.Scrying;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The palantíri as an art of scrying (the API's {@link Scrying} runs the gaze, the vision and the battles of wills):
 * a player gazes with the stone they carry, at waypoints, players and the other stones; whoever carries a stone is
 * linked; and the Eye may seize any gaze but those of its own servants.
 */
public final class PalantirArt implements ScryArt {
    public static final ResourceLocation ID = LotrPort.id("palantir");
    public static final PalantirArt INSTANCE = new PalantirArt();

    private PalantirArt() {}

    @Override
    public ResourceLocation id() {
        return ID;
    }

    /** What a bound stone is to the gaze. */
    static Focus focusOf(ItemStack stack) {
        ResourceLocation stone = Palantiri.stoneOf(stack).orElseThrow();
        StoneDef def = Palantiri.def(stone);
        return new Focus(stone, stack.getHoverName(), def.color(), def.will());
    }

    @Override
    public Optional<Focus> focus(ServerPlayer player) {
        return Palantiri.carried(player).map(PalantirArt::focusOf);
    }

    @Override
    public ScrySettings settings(ServerPlayer gazer) {
        return Palantiri.settings().scry();
    }

    @Override
    public List<ScryNet.Entry> places(ServerPlayer gazer) {
        if (LotrDimensions.middleEarth(gazer.server) == null) {
            return List.of();
        }
        var regions = FastTravel.data(gazer).regions();
        return FastTravel.waypoints().entrySet().stream()
                .filter(e -> !e.getValue().hidden() || regions.contains(e.getValue().region()))
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new ScryNet.Entry(new Scrying.Target(Scrying.Kind.PLACE, e.getKey().toString()),
                        FastTravel.name(e.getKey())))
                .toList();
    }

    @Override
    public Optional<Place> place(ServerPlayer gazer, String place) {
        ResourceLocation id = ResourceLocation.tryParse(place);
        ServerLevel me = LotrDimensions.middleEarth(gazer.server);
        return id == null || me == null ? Optional.empty() : FastTravel.waypoint(id)
                .map(w -> new Place(me, w.x() + 0.5, w.z() + 0.5, FastTravel.name(id)));
    }

    @Override
    public boolean listsFoci() {
        return true;
    }

    @Override
    public Optional<ServerPlayer> holder(MinecraftServer server, ResourceLocation stone) {
        return Palantiri.holderOf(server, stone);
    }

    @Override
    public Optional<Rival> rival(ServerPlayer gazer, Focus stone) {
        PalantirSettings.Eye eye = Palantiri.settings().eye();
        if (Pledges.pledge(gazer).filter(eye.spared()::contains).isPresent()) {
            return Optional.empty();
        }
        double chance = eye.chance() * Palantiri.def(stone.id()).eyeChance();
        return gazer.getRandom().nextDouble() < chance ? Optional.of(eye()) : Optional.empty();
    }

    /** The Eye, as the settings have it now. */
    public static Rival eye() {
        PalantirSettings.Eye eye = Palantiri.settings().eye();
        return new Rival(Component.translatableWithFallback("palantir.lotr_port.the_eye", "The Eye"), eye.will(),
                eye.accuracy(), eye.clarityTicks());
    }

    @Override
    public ResourceLocation historyBattle() {
        return LotrPort.id("palantir_battle");
    }

    @Override
    public Component say(Line line, Object... args) {
        return switch (line) {
            case COOLDOWN -> words("cooldown", "Your mind is still reeling. The stone is dark to you for %s seconds",
                    args);
            case PICK -> words("pick", "Choose what the stone should show", args);
            case BATTLE_HINT -> words("battle.hint", "Press on the pulse of the stone", args);
            case BATTLE_LOST -> words("battle.lost", "Your will breaks, and the stone casts you out", args);
            case RIVAL -> words("eye", "An Eye turns upon you out of the stone! Press on its pulse to hold your mind",
                    args);
            case RIVAL_WON -> words("eye.won",
                    "The Eye withdraws. For a while the stone shows you all things clearly", args);
            case RIVAL_LOST -> words("eye.lost", "The Eye overmasters you, and the stone casts you out", args);
            case NOTHING -> words("nothing", "The stone shows only mist", args);
            case WATCHED -> words("watched", "Your palantír stirs: %s looks upon you. Take up your stone to resist",
                    args);
            case LOST -> words("lost", "The stone is gone from your hands", args);
            case BATTLE, BATTLE_WON, SENSED -> line.plain(args);
        };
    }

    private static Component words(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("palantir.lotr_port." + key, fallback, args);
    }
}
