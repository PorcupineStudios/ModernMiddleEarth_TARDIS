package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.menu.ColonistMenu;
import com.porcupinestudios.ringrealms.sim.Bodies;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.NeedState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The colonist's screen: shift-right-click opens it with their data, the Inventory tab's slots are their saved
 * inventory, armour is worn, food in the pack is eaten first, only the owner moves items, and a body killed drops
 * what it carried.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ColonistScreenTests {
    private static final ResourceLocation MAN = RingRealms.id("man");

    private ColonistScreenTests() {}

    private record Setup(Colony colony, Colonist colonist, ColonistEntity body) {}

    private static Setup setup(GameTestHelper h, ServerPlayer owner) {
        ground(h, 20);
        Colony c = colony(h, owner.getUUID());
        ServerLevel level = h.getLevel();
        settle(c, MAN, 1, level.getGameTime(), RandomSource.create(71));
        Colonist p = c.living().get(0);
        Bodies.sync(level, c);
        ColonistEntity body = (ColonistEntity) Bodies.body(level, c, p.id());
        check(body != null, "no body");
        owner.moveTo(body.getX() + 1, body.getY(), body.getZ());
        return new Setup(c, p, body);
    }

    /** The menu shift-right-click opens (a mock player can't be sent NeoForge's open-screen packet). */
    /**
     * A stand-in player. NeoForge's fake player, not the game test's mock one: a mock player logs in, and other mods'
     * login packets (Create's) can't be sent over its connection.
     */
    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "tester"));
        p.setPos(h.absoluteVec(new net.minecraft.world.phys.Vec3(2, 1, 2)));
        return p;
    }

    /** Fake players are never in the world; nothing to take out. */
    private static void leave(GameTestHelper h, ServerPlayer... players) {
        for (ServerPlayer p : players) {
            p.containerMenu = p.inventoryMenu;
        }
    }

    private static ColonistMenu open(ServerPlayer player, ColonistEntity body) {
        ColonistMenu m = ColonistMenu.server(1, player, body);
        player.containerMenu = m;
        return m;
    }

    /** A plain right-click opens the screen with the colonist's data (no shift needed); shift-right-click too. */
    @GameTest(template = "field")
    public static void plainClickOpensScreen(GameTestHelper h) {
        ServerPlayer player = player(h);
        Setup s = setup(h, player);
        try {
            player.setShiftKeyDown(false);
            check(s.body().clickTarget(player) == com.porcupinestudios.ringrealms.body.ColonistEntity.Click.CARD,
                    "a plain click on a colonist who isn't a merchant should open their card");
            // the click is taken to open the screen (a fake player has no screen to show it on)
            var result = s.body().interact(player, InteractionHand.MAIN_HAND);
            check(result.consumesAction(), "right-click was not taken: " + result);
            player.setShiftKeyDown(true);
            check(s.body().interact(player, InteractionHand.MAIN_HAND).consumesAction(), "shift-right-click not taken");
            player.setShiftKeyDown(false);
            player.containerMenu = player.inventoryMenu;
            ColonistMenu m = open(player, s.body());
            check(m.view.head().name().equals(s.colonist().name()), "name " + m.view.head().name());
            check(m.canEdit, "the owner may not edit");
            check(!m.view.lists().needs().isEmpty() || s.colonist().needs.isEmpty(), "no needs shown");
            check(m.view.lists().stats().size() == 5, "stats " + m.view.lists().stats());
            check(m.slots.size() == Colonist.INVENTORY_SIZE + 36, "slots " + m.slots.size());
            player.closeContainer();
        } finally {
            end(h, s.colony());
            leave(h, player);
        }
        h.succeed();
    }

    /** Armour put in the screen is worn by the body; shift-click sends it to its slot; it is saved with them. */
    @GameTest(template = "field")
    public static void gearIsWornAndSaved(GameTestHelper h) {
        ServerPlayer player = player(h);
        Setup s = setup(h, player);
        ServerLevel level = h.getLevel();
        try {
            ColonistMenu m = open(player, s.body());
            m.slots.get(Colonist.HEAD).set(new ItemStack(Items.IRON_HELMET));
            check(s.body().getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "helmet not worn");
            check(!m.slots.get(Colonist.HEAD).mayPlace(new ItemStack(Items.IRON_BOOTS)), "boots fit the head");
            // shift-click a chestplate from the player's first inventory row
            player.getInventory().setItem(9, new ItemStack(Items.IRON_CHESTPLATE));
            m.quickMoveStack(player, Colonist.INVENTORY_SIZE);
            check(s.colonist().inventory.get(Colonist.CHEST).is(Items.IRON_CHESTPLATE),
                    "chestplate went to " + s.colonist().inventory);
            check(s.body().getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "chestplate not worn");
            ItemStack sword = new ItemStack(Items.IRON_SWORD);
            sword.set(DataComponents.CUSTOM_NAME, Component.literal("Sting"));
            m.slots.get(Colonist.MAIN_HAND).set(sword);
            player.closeContainer();
            // saved and read back, with the named sword (components need the registries)
            var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            var tag = Colonist.CODEC.encodeStart(ops, s.colonist()).getOrThrow();
            Colonist back = Colonist.CODEC.parse(ops, tag).getOrThrow();
            check(back.inventory.size() == Colonist.INVENTORY_SIZE, "size " + back.inventory.size());
            check(back.inventory.get(Colonist.HEAD).is(Items.IRON_HELMET), "helmet not saved");
            check(ItemStack.matches(back.inventory.get(Colonist.MAIN_HAND), sword), "sword not saved: "
                    + back.inventory.get(Colonist.MAIN_HAND));
        } finally {
            end(h, s.colony());
            leave(h, player);
        }
        h.succeed();
    }

    /** Someone else's colonist: the screen opens to look, but nothing can be moved. */
    @GameTest(template = "field")
    public static void onlyOwnerMovesItems(GameTestHelper h) {
        ServerPlayer owner = player(h);
        ServerPlayer player = owner;
        ServerPlayer[] others = new ServerPlayer[1];
        Setup s = setup(h, owner);
        try {
            s.colonist().inventory.set(Colonist.PACK, new ItemStack(Items.BREAD, 3));
            ServerPlayer other = player(h);
            other.moveTo(owner.position());
            others[0] = other;
            ColonistMenu m = open(other, s.body());
            check(!m.canEdit, "a stranger may edit");
            check(!m.slots.get(Colonist.PACK).mayPickup(other), "a stranger may take");
            check(m.quickMoveStack(other, Colonist.PACK).isEmpty(), "a stranger shift-clicked it out");
            check(s.colonist().inventory.get(Colonist.PACK).getCount() == 3, "bread taken");
            other.closeContainer();
        } finally {
            end(h, s.colony());
            leave(h, player);
            if (others[0] != null) {
                leave(h, others[0]);
            }
        }
        h.succeed();
    }

    /** A hungry colonist eats the food in their pack before the stores'. */
    @GameTest(template = "field")
    public static void packFoodEatenFirst(GameTestHelper h) {
        ServerPlayer player = player(h);
        Setup s = setup(h, player);
        ServerLevel level = h.getLevel();
        Colony c = s.colony();
        try {
            ResourceLocation bread = ResourceLocation.withDefaultNamespace("bread");
            c.stock.add(bread, 10);
            s.colonist().inventory.set(Colonist.PACK + 2, new ItemStack(Items.BREAD, 5));
            long now = level.getGameTime();
            s.colonist().needs.put("food", new NeedState(5, now, -50));
            ColonySim.step(level, c, now + Defs.settings().sim().periodTicks());
            int pack = s.colonist().inventory.get(Colonist.PACK + 2).getCount();
            check(pack < 5, "nothing eaten from the pack");
            check(c.stock.count(bread) == 10 || pack == 0, "the stores were eaten first: " + c.stock.count(bread)
                    + " in stores, " + pack + " in the pack");
        } finally {
            end(h, c);
            leave(h, player);
        }
        h.succeed();
    }

    /** A body killed drops what the colonist wore and carried. */
    @GameTest(template = "field")
    public static void deathDropsInventory(GameTestHelper h) {
        ServerPlayer player = player(h);
        Setup s = setup(h, player);
        ServerLevel level = h.getLevel();
        try {
            s.colonist().inventory.set(Colonist.FEET, new ItemStack(Items.IRON_BOOTS));
            s.colonist().inventory.set(Colonist.PACK, new ItemStack(Items.APPLE, 4));
            var at = s.body().position();
            s.body().kill();
            var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(3));
            check(items.stream().anyMatch(e -> e.getItem().is(Items.IRON_BOOTS)), "boots not dropped");
            check(items.stream().anyMatch(e -> e.getItem().is(Items.APPLE) && e.getItem().getCount() == 4),
                    "apples not dropped");
            check(s.colonist().inventory.stream().allMatch(ItemStack::isEmpty), "still carried");
            check(!s.colonist().alive, "still alive");
            items.forEach(ItemEntity::discard);
        } finally {
            end(h, s.colony());
            leave(h, player);
        }
        h.succeed();
    }
}
