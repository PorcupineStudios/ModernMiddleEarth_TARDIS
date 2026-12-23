package com.porcupinestudios.tardisrb.compat.curios;

import com.porcupinestudios.tardisrb.creature.silence.item.EyeDriveItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

/** Lets an eye drive be worn in Curios' eye slot, with a helmet on. Only loaded with Curios installed. */
public final class CuriosEyeDrive {
    public static final String MOD_ID = "curios";
    /** The slot: {@code data/tardis_rb/curios/slots/eye.json}, item tag {@code curios:eye}. */
    public static final String SLOT = "eye";

    private CuriosEyeDrive() {}

    public static void init() {
        EyeDriveItem.addPlace(CuriosEyeDrive::worn);
    }

    private static ItemStack worn(Player p) {
        return CuriosApi.getCuriosInventory(p).flatMap(inv -> inv.findFirstCurio(s -> s.getItem()
                instanceof EyeDriveItem)).map(SlotResult::stack).orElse(ItemStack.EMPTY);
    }

    /** Puts one in the eye slot (tests). */
    public static boolean equip(Player p, ItemStack drive) {
        return CuriosApi.getCuriosInventory(p).flatMap(inv -> inv.getStacksHandler(SLOT)).map(h -> {
            h.getStacks().setStackInSlot(0, drive);
            return true;
        }).orElse(false);
    }
}
