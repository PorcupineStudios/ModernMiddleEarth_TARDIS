package com.porcupinestudios.tardisrb.creature.zygon;

import com.porcupinestudios.ringbearer.api.disguise.DisguiseChangedEvent;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** The Zygon rules that reach players: the print a player wears, the items used on creatures, and the commands. */
final class ZygonEvents {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TardisRB.MOD_ID);
    /** The print whose form a player wears now. Gone on death, as the form is. */
    private static final Supplier<AttachmentType<Optional<BodyPrint>>> WORN = ATTACHMENTS.register("worn_body_print",
            () -> AttachmentType.builder(() -> Optional.<BodyPrint>empty())
                    .serialize(BodyPrint.CODEC.optionalFieldOf("print").codec(), Optional::isPresent).build());

    private ZygonEvents() {}

    static void register(IEventBus modBus, IEventBus gameBus) {
        ATTACHMENTS.register(modBus);
        Disguises.addSeer(ZygonScannerItem::sees);
        gameBus.addListener(ZygonEvents::onInteract);
        gameBus.addListener(ZygonEvents::onPlayerTick);
        gameBus.addListener(ZygonEvents::onDamage);
        gameBus.addListener(ZygonEvents::onDisguise);
        gameBus.addListener((RegisterCommandsEvent e) -> ZygonCommand.register(e.getDispatcher()));
    }

    static boolean wearsPrint(ServerPlayer player) {
        return player.getData(WORN).isPresent();
    }

    static void putOn(ServerPlayer player, BodyPrint print) {
        Disguises.apply(player, print.form());
        player.setData(WORN, Optional.of(print));
        player.level().playSound(null, player.blockPosition(), Zygons.MORPH.get(), SoundSource.PLAYERS, 1, 1);
    }

    static void takeOff(ServerPlayer player) {
        if (wearsPrint(player)) {
            player.setData(WORN, Optional.empty());
            Disguises.clear(player);
            player.level().playSound(null, player.blockPosition(), Zygons.MORPH.get(), SoundSource.PLAYERS, 1, 0.8f);
        }
    }

    /** Something else changed the player's look: the print isn't what they wear any more. */
    private static void onDisguise(DisguiseChangedEvent e) {
        if (e.getEntity() instanceof ServerPlayer player
                && player.getData(WORN).filter(p -> !p.form().sameLook(e.after())).isPresent()) {
            player.setData(WORN, Optional.empty());
        }
    }

    private static void onPlayerTick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) {
            check(player);
        }
    }

    /** Takes the form off once its print is gone. */
    static void check(ServerPlayer player) {
        player.getData(WORN).ifPresent(print -> {
            ZygonWorld world = ZygonWorld.get(player.server);
            if (print.freshness(player.server) <= 0 || world.unmaskedSince(print.taken())) {
                takeOff(player);
                player.displayClientMessage(Component.translatable("zygon.receptor.lost"), true);
            }
        });
    }

    /** A real blow breaks a player's form, as it does a Zygon's. */
    private static void onDamage(LivingDamageEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer player && e.getNewDamage() >= 1
                && e.getSource().getEntity() instanceof LivingEntity) {
            takeOff(player);
        }
    }

    private static void onInteract(PlayerInteractEvent.EntityInteract e) {
        ItemStack stack = e.getItemStack();
        if (!(e.getTarget() instanceof LivingEntity target)
                || !stack.is(Zygons.RECEPTOR) && !stack.is(Zygons.ACTIVATOR)) {
            return;
        }
        boolean server = !e.getLevel().isClientSide;
        if (server && stack.is(Zygons.RECEPTOR)) {
            PrintReceptorItem.takeFrom(stack, e.getEntity(), target);
        } else if (server) {
            TrilanicActivatorItem.useOnCreature(stack, e.getEntity(), e.getHand() == InteractionHand.MAIN_HAND
                    ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND, target);
        }
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(!server));
    }
}
