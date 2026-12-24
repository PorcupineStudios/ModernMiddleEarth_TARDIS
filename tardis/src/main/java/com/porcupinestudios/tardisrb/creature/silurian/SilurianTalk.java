package com.porcupinestudios.tardisrb.creature.silurian;

import com.porcupinestudios.tardisrb.progression.Overrides;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.PacketDistributor;

/** Talking to Silurians: the elder's screen and what each choice does, and asking a warrior to swear. */
public final class SilurianTalk {
    /** What a player can ask of an elder, in the order of the screen's buttons. */
    public enum Choice { GIFT, TRADE, SLEEP, TREATY }

    private SilurianTalk() {}

    static int needs(Choice choice) {
        SilurianSettings.Trust t = SilurianData.settings().trust();
        return switch (choice) {
            case GIFT -> -100;
            case TRADE -> t.trade();
            case SLEEP -> t.sleep();
            case TREATY -> t.treaty();
        };
    }

    private static boolean allowed(ServerPlayer player, ShelterCoreEntity core, Choice choice) {
        if (choice == Choice.GIFT) {
            return worth(player.getMainHandItem()) > 0;
        }
        if (choice == Choice.TREATY && core.treaty(player)) {
            return false;
        }
        return Overrides.creative(Optional.of(player)) || core.standing(player) >= needs(choice);
    }

    static int worth(ItemStack stack) {
        return stack.isEmpty() ? 0
                : SilurianData.settings().trust().gifts().getOrDefault(BuiltInRegistries.ITEM.getKey(stack.getItem()), 0);
    }

    static void open(ServerPlayer player, Silurian elder) {
        Optional<ShelterCoreEntity> core = elder.core();
        if (core.isEmpty()) {
            player.displayClientMessage(Component.translatable("tardis_rb.silurian.homeless"), true);
            return;
        }
        ShelterCoreEntity c = core.get();
        String line = "greet." + (c.treaty(player) ? "treaty" : c.standing(player) < 0 ? "angry"
                : c.standing(player) >= SilurianData.settings().trust().safe() ? "warm" : "cold");
        send(player, elder, c, line);
    }

    private static void send(ServerPlayer player, Silurian elder, ShelterCoreEntity core, String line) {
        int bits = 0;
        List<Integer> needs = new ArrayList<>();
        for (Choice choice : Choice.values()) {
            if (allowed(player, core, choice)) {
                bits |= 1 << choice.ordinal();
            }
            // offset, since a VarInt of a negative number is long
            needs.add(needs(choice) + 100);
        }
        PacketDistributor.sendToPlayer(player, new SilurianNet.Talk(elder.getId(), core.phase().ordinal(),
                core.standing(player) + 100, core.treaty(player), bits, needs, line));
    }

    static void choose(ServerPlayer player, SilurianNet.Choose c) {
        if (c.choice() < 0 || c.choice() >= Choice.values().length
                || !(player.serverLevel().getEntity(c.elder()) instanceof Silurian elder) || !elder.caste().speaks()
                || !elder.isAlive() || elder.torpid() || elder.distanceTo(player) > 8 || elder.core().isEmpty()) {
            return;
        }
        ShelterCoreEntity core = elder.core().get();
        Choice choice = Choice.values()[c.choice()];
        if (!allowed(player, core, choice)) {
            send(player, elder, core, "refuse");
            return;
        }
        send(player, elder, core, act(player, elder, core, choice));
        if (choice == Choice.TRADE) {
            barter(player, elder, core);
        }
    }

    /** Does what was asked; returns the elder's answer (a key under {@code tardis_rb.silurian.say.}). */
    static String act(ServerPlayer player, Silurian elder, ShelterCoreEntity core, Choice choice) {
        switch (choice) {
            case GIFT -> {
                int counted = core.gift(player, worth(player.getMainHandItem()));
                if (counted == 0) {
                    return "enough";
                }
                player.getMainHandItem().consume(1, player);
                elder.playSound(SoundEvents.TURTLE_AMBIENT_LAND, 1, 1.2F);
                return "thanks";
            }
            case SLEEP -> {
                core.sleep();
                return "sleep";
            }
            case TREATY -> {
                core.sign(player);
                ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(Silurians.SEAL.get()));
                player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, net.minecraft.sounds.SoundSource.NEUTRAL, 0.7F, 0.8F);
                return "treaty";
            }
            default -> {
                return "trade";
            }
        }
    }

    private static void barter(ServerPlayer player, Silurian elder, ShelterCoreEntity core) {
        MerchantOffers offers = new MerchantOffers();
        boolean free = Overrides.creative(Optional.of(player));
        for (Caste.Trade t : SilurianData.trades()) {
            if (free || core.standing(player) >= t.standing()) {
                offers.add(new MerchantOffer(t.cost(), t.result().copy(), t.uses(), 0, 0));
            }
        }
        new Barter(player, elder, offers).openTradingScreen(player, elder.getDisplayName(), 0);
    }

    /** One player's visit; how often each trade can be made lasts for the visit. */
    private static final class Barter implements Merchant {
        private Player player;
        private final Silurian elder;
        private final MerchantOffers offers;

        Barter(Player player, Silurian elder, MerchantOffers offers) {
            this.player = player;
            this.elder = elder;
            this.offers = offers;
        }

        @Override
        public void setTradingPlayer(Player p) {
            player = p;
        }

        @Override
        public Player getTradingPlayer() {
            return player;
        }

        @Override
        public MerchantOffers getOffers() {
            return offers;
        }

        @Override
        public void overrideOffers(MerchantOffers o) {
        }

        @Override
        public void notifyTrade(MerchantOffer offer) {
            offer.increaseUses();
        }

        @Override
        public void notifyTradeUpdated(ItemStack stack) {
        }

        @Override
        public int getVillagerXp() {
            return 0;
        }

        @Override
        public void overrideXp(int xp) {
        }

        @Override
        public boolean showProgressBar() {
            return false;
        }

        @Override
        public SoundEvent getNotifyTradeSound() {
            return SoundEvents.TURTLE_AMBIENT_LAND;
        }

        @Override
        public boolean isClientSide() {
            return elder.level().isClientSide;
        }
    }

    /** A warrior swears to guard a player its shelter has a treaty with and thinks the world of. */
    static void askToSwear(ServerPlayer player, Silurian warrior) {
        if (warrior.sworn().isPresent()) {
            player.displayClientMessage(Component.translatable("tardis_rb.silurian.swear."
                    + (warrior.sworn().get().equals(player.getUUID()) ? "yours" : "taken")), true);
            return;
        }
        SilurianSettings.Trust trust = SilurianData.settings().trust();
        boolean free = Overrides.creative(Optional.of(player));
        ShelterCoreEntity core = warrior.core().orElse(null);
        if (!free && (core == null || !core.treaty(player) || core.standing(player) < trust.swear())) {
            player.displayClientMessage(Component.translatable("tardis_rb.silurian.swear.no", trust.swear()), true);
            return;
        }
        long have = warrior.level().getEntitiesOfClass(Silurian.class, player.getBoundingBox().inflate(64),
                s -> s.sworn().filter(player.getUUID()::equals).isPresent()).size();
        if (!free && have >= trust.guards()) {
            player.displayClientMessage(Component.translatable("tardis_rb.silurian.swear.enough"), true);
            return;
        }
        warrior.swear(player);
        warrior.playSound(SoundEvents.ARMOR_EQUIP_IRON.value(), 1, 0.8F);
        player.displayClientMessage(Component.translatable("tardis_rb.silurian.swear.yes"), true);
    }
}
