package com.porcupinestudios.tardisrb.creature.silence.item;

import com.porcupinestudios.tardisrb.creature.silence.Perception;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import com.porcupinestudios.tardisrb.creature.silence.SilenceTuning;
import com.porcupinestudios.tardisrb.creature.silence.SilentEntity;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * An eye drive: a patch that does your remembering for you. While it works nothing about the Silence is forgotten and
 * no suggestion takes. The price: a Silent that sees you see it knows you will remember, and comes for you; and their
 * lightning goes through the drive into you.
 */
public class EyeDriveItem extends ArmorItem {
    private static final List<Function<Player, ItemStack>> PLACES = new CopyOnWriteArrayList<>(List.of(
            p -> p.getItemBySlot(EquipmentSlot.HEAD)));
    private final boolean masters;

    /** @param masters the Confessor's own kind: it never wears, no lightning finds it, and no Silent minds it */
    public EyeDriveItem(Holder<ArmorMaterial> material, boolean masters, Properties properties) {
        super(material, Type.HELMET, properties);
        this.masters = masters;
    }

    /** Other places a drive can be worn than on the head (Curios adds its eye slot). */
    public static void addPlace(Function<Player, ItemStack> place) {
        PLACES.add(place);
    }

    /** Whether a player remembers without the Silents knowing. */
    public static boolean unnoticed(ServerPlayer p) {
        return worn(p).getItem() instanceof EyeDriveItem d && d.masters;
    }

    /**
     * The working drive a player wears, the Confessor's before any other, or an empty stack. One point of durability
     * short of breaking it is dead.
     */
    public static ItemStack worn(Player p) {
        ItemStack best = ItemStack.EMPTY;
        for (Function<Player, ItemStack> place : PLACES) {
            ItemStack s = place.apply(p);
            if (s.getItem() instanceof EyeDriveItem d && (d.masters
                    || best.isEmpty() && s.getDamageValue() < s.getMaxDamage() - 1)) {
                best = s;
            }
        }
        return best;
    }

    public static boolean working(Player p) {
        return !worn(p).isEmpty();
    }

    /** Remembering wears it, only while there is something to remember. */
    public static void wear(ServerPlayer p) {
        if (p.tickCount % (20 * SilenceTuning.get().gear().driveSeconds()) == 0 && Perception.witnessing(p)) {
            drain(p, 1);
        }
    }

    /** A Silent's lightning finds the drive. */
    public static void overload(ServerPlayer p, SilentEntity by) {
        SilenceTuning.Gear g = SilenceTuning.get().gear();
        if (!working(p) || unnoticed(p)) {
            return;
        }
        drain(p, g.overloadWear());
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().source(Silence.DAMAGE, by), g.overloadDamage());
    }

    private static void drain(ServerPlayer p, int by) {
        ItemStack s = worn(p);
        if (s.isEmpty() || p.isCreative() || unnoticed(p)) {
            return;
        }
        // it dies, it doesn't break: copper mends it
        s.setDamageValue(Math.min(s.getMaxDamage() - 1, s.getDamageValue() + by));
        if (!working(p)) {
            p.displayClientMessage(Component.translatable("item.tardis_rb.eye_drive.dead"), true);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".tip").withStyle(ChatFormatting.GRAY));
        if (!masters && stack.getDamageValue() >= stack.getMaxDamage() - 1) {
            lines.add(Component.translatable("item.tardis_rb.eye_drive.dead").withStyle(ChatFormatting.RED));
        }
    }
}
