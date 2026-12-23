package com.porcupinestudios.stormlight.client.surge;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.surge.Illumination;
import com.porcupinestudios.stormlight.surge.Surge;
import com.porcupinestudios.stormlight.surge.SurgeField;
import com.porcupinestudios.stormlight.surge.SurgeNet;
import com.porcupinestudios.stormlight.surge.SurgeTier;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What this client knows of the Surges: the player's own loadout, how each player in sight moves, the fields in the
 * level. Movement by them is {@link SurgeMotion}, drawing {@link SurgeRender}, the HUD and the rhythm {@link SurgeHud}.
 */
public final class ClientSurges implements SurgeNet.Client {
    /** One of the player's Surges. */
    record Held(Surge surge, String mode, SurgeTier tier) {}

    static List<Held> loadout = List.of();
    private static final Map<Integer, SurgeNet.Active> ACTIVE = new HashMap<>();
    static final Map<Integer, SurgeField> FIELDS = new LinkedHashMap<>();
    /** Until which client tick each creature lies where it slipped. */
    static final Map<Integer, Long> TUMBLED = new HashMap<>();
    static SurgeNet.Seen seen;
    static long seenUntil;

    private static final SurgeNet.Active STILL = new SurgeNet.Active(0, Vec3.ZERO, 0, false, false);

    private ClientSurges() {}

    public static void init(IEventBus modBus) {
        SurgeNet.client = new ClientSurges();
        modBus.addListener(SurgeKeys::register);
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(StormlightArchive.id("surges"), SurgeHud::render));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(Illumination.DECOY.get(), LightDecoyRenderer::new));
        NeoForge.EVENT_BUS.addListener(SurgeKeys::tick);
        NeoForge.EVENT_BUS.addListener(SurgeKeys::scroll);
        NeoForge.EVENT_BUS.addListener(SurgeMotion::before);
        NeoForge.EVENT_BUS.addListener(SurgeMotion::after);
        NeoForge.EVENT_BUS.addListener(SurgeRender::level);
        NeoForge.EVENT_BUS.addListener(SurgeRender::particles);
        NeoForge.EVENT_BUS.addListener(SurgeRender::tumbleBegin);
        NeoForge.EVENT_BUS.addListener(SurgeRender::tumbleEnd);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> clear());
    }

    private static void clear() {
        loadout = List.of();
        ACTIVE.clear();
        FIELDS.clear();
        TUMBLED.clear();
        seen = null;
        SurgeHud.reset();
        SurgeKeys.reset();
        SurgeMotion.reset();
    }

    /** How a player's Surges move them now. */
    static SurgeNet.Active of(Entity player) {
        return ACTIVE.getOrDefault(player.getId(), STILL);
    }

    static SurgeTier tier(Surge surge) {
        for (Held h : loadout) {
            if (h.surge() == surge) {
                return h.tier();
            }
        }
        return SurgeTier.EMPTY;
    }

    static long now() {
        return Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
    }

    @Override
    public void loadout(SurgeNet.Loadout p) {
        loadout = p.entries().stream().map(e -> new Held(e.surge(), e.mode(), SurgeTier.parse(e.tier()))).toList();
    }

    @Override
    public void active(SurgeNet.Active p) {
        if (p.lashings() == 0 && !p.sliding() && !p.sight()) {
            ACTIVE.remove(p.entity());
        } else {
            ACTIVE.put(p.entity(), p);
        }
    }

    @Override
    public void fields(SurgeNet.Fields p) {
        if (p.reset()) {
            FIELDS.clear();
            ACTIVE.clear();
        }
        p.begun().forEach(f -> FIELDS.put(f.id(), f));
        p.ended().forEach(FIELDS::remove);
    }

    @Override
    public void seen(SurgeNet.Seen p) {
        seen = p;
        seenUntil = now() + p.ticks();
    }

    @Override
    public void tumble(SurgeNet.Tumble p) {
        TUMBLED.put(p.entity(), now() + p.ticks());
    }

    @Override
    public void boosted(SurgeNet.Boosted p) {
        SurgeMotion.boost(p.push());
    }

    @Override
    public void rhythm(SurgeNet.Rhythm p) {
        SurgeHud.play(p);
    }

    @Override
    public void foresight(SurgeNet.Foresight p) {
        SurgeHud.foresee(p);
    }

    /** A dev script's step (client/DevScript): {@code surge stop}, or {@code surge <slot> down|up|mode}. */
    public static void dev(String[] step) {
        int slot = "stop".equals(step[1]) ? SurgeNet.Use.STOP : Integer.parseInt(step[1]);
        PacketDistributor.sendToServer(step.length > 2 && "mode".equals(step[2]) ? new SurgeNet.Cycle(slot, 1)
                : new SurgeNet.Use(slot, step.length < 3 || "down".equals(step[2])));
    }
}
