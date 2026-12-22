package com.porcupinestudios.tardisrb.creature.vashta;

import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.creature.vashta.gear.NeuralRelayItem;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Talking to a hive through one of its suits, with a neural relay: ask, be let through, bring meat, or pledge to leave
 * its trees alone. The hive decides from how angry it is ({@link HiveMemory}) and how much of it the speaker has
 * burned before: it gives way to those it has reason to fear.
 */
public final class Parley {
    /** What can be said. The order is the network's. */
    public enum Topic { ASK, PASSAGE, OFFER, PLEDGE }

    /** Blocks between speaker and suit before the talk breaks off. */
    public static final double REACH = 8;

    private Parley() {}

    static void open(ServerPlayer p, SwarmSuit suit) {
        VashtaContent.award(p, "parley");
        show(p, suit, line("greeting", "We hunt. These are our forests. You are meat. ...Speak."));
    }

    private static void show(ServerPlayer p, SwarmSuit suit, Component said) {
        HiveMemory m = HiveMemory.get(p.server);
        PacketDistributor.sendToPlayer(p, new VashtaNet.Talk(suit.getId(), suit.getDisplayName(), said,
                (float) m.anger(suit.hive()), m.pledged(suit.hive(), p.getUUID()),
                (int) (m.passage(suit.hive(), p.getUUID()) / 20), VashtaTuning.get().treaty().offering()));
    }

    /** The player says something; the client's word is only which topic and to whom. */
    static void say(ServerPlayer p, int suitId, int topic) {
        if (!(p.serverLevel().getEntity(suitId) instanceof SwarmSuit suit) || !suit.isAlive()
                || suit.distanceToSqr(p) > REACH * REACH || topic < 0 || topic >= Topic.values().length
                || !(p.getMainHandItem().getItem() instanceof NeuralRelayItem
                        || p.getOffhandItem().getItem() instanceof NeuralRelayItem)) {
            return;
        }
        show(p, suit, switch (Topic.values()[topic]) {
            case ASK -> ask(p, suit);
            case PASSAGE -> passage(p, suit);
            case OFFER -> offer(p, suit);
            case PLEDGE -> pledge(p, suit);
        });
    }

    private static Component ask(ServerPlayer p, SwarmSuit suit) {
        int n = p.getRandom().nextInt(3);
        return line("ask." + n, List.of(
                "We are the Vashta Nerada. We hatched from the trees. We did not come here. You did.",
                "You cut our forests and press them into pages. We woke between the pages.",
                "We are in every world with meat. We are the dust in the sunbeam. We were always in the dark.").get(n));
    }

    private static Component passage(ServerPlayer p, SwarmSuit suit) {
        HiveMemory m = HiveMemory.get(p.server);
        VashtaTuning.Treaty t = VashtaTuning.get().treaty();
        if (noHive(suit)) {
            return line("no_hive", "This swarm has no forest. It owes nobody anything.");
        }
        boolean traveller = !TardisManager.get(p.server).ownedBy(p.getUUID()).isEmpty();
        if (m.burned(p.getUUID()) < t.feared() && !(traveller && m.anger(suit.hive()) < 50)) {
            return line("passage.no", "We do not know you. We do not fear you. Why should we wait?");
        }
        share(p, suit, t.passage());
        VashtaContent.award(p, "look_me_up");
        return traveller ? line("passage.traveller", "We have looked you up. You have one day.")
                : line("passage.feared", "You are the one who burns us. You have one day.");
    }

    private static Component offer(ServerPlayer p, SwarmSuit suit) {
        HiveMemory m = HiveMemory.get(p.server);
        VashtaTuning.Treaty t = VashtaTuning.get().treaty();
        Inventory inv = p.getInventory();
        int have = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            have += inv.getItem(i).is(Prey.MEAT) ? inv.getItem(i).getCount() : 0;
        }
        if (have < t.offering()) {
            return Component.translatableWithFallback("tardis_rb.vashta.parley.offer.little",
                    "Meat. More. (%s of %s)", have, t.offering());
        }
        int left = t.offering();
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.is(Prey.MEAT)) {
                int take = Math.min(left, stack.getCount());
                stack.shrink(take);
                left -= take;
            }
        }
        suit.playSound(VashtaContent.STRIP.get(), 1, 0.8F);
        p.serverLevel().sendParticles(ParticleTypes.SMOKE, suit.getX(), suit.getY() + 0.2, suit.getZ(), 30, 0.6, 0.1, 0.6,
                0.01);
        if (noHive(suit)) {
            return line("offer.taken", "Good. We are still hungry.");
        }
        m.addAnger(suit.hive(), -t.offeringCalm());
        if (m.anger(suit.hive()) > 0) {
            return line("offer.calmer", "Good. We remember the axes a little less.");
        }
        share(p, suit, t.offeringPassage());
        return line("offer.passage", "We are full. Walk, while we are full.");
    }

    private static Component pledge(ServerPlayer p, SwarmSuit suit) {
        HiveMemory m = HiveMemory.get(p.server);
        if (noHive(suit)) {
            return line("no_hive", "This swarm has no forest. It owes nobody anything.");
        }
        if (m.pledged(suit.hive(), p.getUUID())) {
            return line("pledge.held", "You leave our trees. We leave your bones. It holds.");
        }
        if (m.anger(suit.hive()) > VashtaTuning.get().treaty().pledgeAnger()) {
            return line("pledge.no", "Words, with sap still on your axe. Feed us first.");
        }
        m.pledge(suit.hive(), p.getUUID());
        VashtaContent.award(p, "their_forest");
        return line("pledge.yes", "Leave our trees standing and no shadow here will touch you. What else hunts here, "
                + "we will eat.");
    }

    /** Safe passage for the speaker and everyone with them; a shadow already on them goes home. */
    private static void share(ServerPlayer p, SwarmSuit suit, int ticks) {
        double range = VashtaTuning.get().treaty().company();
        for (ServerPlayer q : p.serverLevel().getPlayers(q -> q.distanceToSqr(p) <= range * range)) {
            HiveMemory.get(p.server).grant(suit.hive(), q.getUUID(), ticks);
            Shadowed.State s = Shadowed.get(q);
            if (!s.none() && s.hive() == suit.hive()) {
                suit.setMass(suit.mass() + Shadowed.remove(q));
            }
        }
    }

    private static boolean noHive(SwarmSuit suit) {
        return suit.hive() == 0;
    }

    private static Component line(String key, String text) {
        return Component.translatableWithFallback("tardis_rb.vashta.parley." + key, text);
    }
}
