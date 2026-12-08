package com.porcupinestudios.ringrealms.net;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringrealms.def.CurrencyDef;
import com.porcupinestudios.ringrealms.def.MarketRules;
import com.porcupinestudios.ringrealms.sim.Market;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * A colony's market as one player sees it: prices per good in the colony's coin (units), the treasury, the player's
 * purse, and what the colony's policies let them do.
 *
 * @param closed why nobody can trade now ("" when open)
 * @param take the owner's taking rule ({@code pay}, {@code tithe}, {@code free}); always {@code pay} for others
 * @param rows every good in the stores or the player's inventory
 */
public record MarketView(UUID colony, BlockPos plaque, String colonyName, boolean owner, String message, boolean ok,
        String closed, String currency, long treasury, long purse, double credit, double coinWorth, String take,
        boolean donate, boolean barter, List<Row> rows) {
    public static final Codec<MarketView> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("colony").forGetter(MarketView::colony),
            BlockPos.CODEC.fieldOf("plaque").forGetter(MarketView::plaque),
            Codec.STRING.fieldOf("colony_name").forGetter(MarketView::colonyName),
            Codec.BOOL.fieldOf("owner").forGetter(MarketView::owner),
            Codec.STRING.fieldOf("message").forGetter(MarketView::message),
            Codec.BOOL.fieldOf("ok").forGetter(MarketView::ok),
            Codec.STRING.fieldOf("closed").forGetter(MarketView::closed),
            Codec.STRING.fieldOf("currency").forGetter(MarketView::currency),
            Codec.LONG.fieldOf("treasury").forGetter(MarketView::treasury),
            Codec.LONG.fieldOf("purse").forGetter(MarketView::purse),
            Codec.DOUBLE.fieldOf("credit").forGetter(MarketView::credit),
            Codec.DOUBLE.fieldOf("coin_worth").forGetter(MarketView::coinWorth),
            Codec.STRING.fieldOf("take").forGetter(MarketView::take),
            Codec.BOOL.fieldOf("donate").forGetter(MarketView::donate),
            Codec.BOOL.fieldOf("barter").forGetter(MarketView::barter),
            Row.CODEC.listOf().fieldOf("rows").forGetter(MarketView::rows))
            .apply(i, MarketView::new));

    /**
     * One good.
     *
     * @param stock in the stores; {@code have} in the player's inventory
     * @param buy what one costs (units of coin, or value under barter); {@code sell} what the colony pays for one
     * @param mayTake how many the owner may take for nothing now
     */
    public record Row(ResourceLocation item, int stock, int have, double buy, double sell, int mayTake) {
        static final Codec<Row> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Row::item),
                Codec.INT.fieldOf("stock").forGetter(Row::stock),
                Codec.INT.fieldOf("have").forGetter(Row::have),
                Codec.DOUBLE.fieldOf("buy").forGetter(Row::buy),
                Codec.DOUBLE.fieldOf("sell").forGetter(Row::sell),
                Codec.INT.fieldOf("may_take").forGetter(Row::mayTake))
                .apply(i, Row::new));

        public ItemStack stack() {
            return BuiltInRegistries.ITEM.getOptional(item).map(ItemStack::new).orElse(ItemStack.EMPTY);
        }
    }

    public static MarketView of(Colony colony, BlockPos plaque, Player p, Market.Result last, long now) {
        boolean owner = Market.isOwner(colony, p);
        MarketRules r = Market.rules(colony);
        CurrencyDef cur = Market.currency().orElse(null);
        double unit = cur == null || r.barter() ? 1 : Market.unitValue(colony, cur);
        TreeSet<ResourceLocation> items = new TreeSet<>();
        for (Map.Entry<ResourceLocation, Integer> e : colony.stock.view().entrySet()) {
            if (e.getValue() > 0) {
                items.add(e.getKey());
            }
        }
        for (ItemStack s : p.getInventory().items) {
            if (!s.isEmpty() && s.isComponentsPatchEmpty()) {
                items.add(BuiltInRegistries.ITEM.getKey(s.getItem()));
            }
        }
        List<Row> rows = new ArrayList<>();
        for (ResourceLocation item : items) {
            if (Market.isCoin(item)) {
                continue;
            }
            rows.add(new Row(item, colony.stock.count(item), Market.count(p, item),
                    Market.buyValue(colony, item) / unit, Market.sellValue(colony, item) / unit,
                    owner ? Market.mayTake(colony, item, now) : 0));
        }
        String closed = Market.closed(colony);
        return new MarketView(colony.id(), plaque, colony.name, owner, last == null ? "" : last.message(),
                last == null || last.ok(), closed == null ? "" : closed, r.barter() ? "barter" : cur == null ? ""
                        : cur.name(), cur == null ? 0 : Market.treasury(colony, cur),
                cur == null ? 0 : Market.purse(p, cur), colony.vars.getOrDefault(Market.CREDIT, 0.0),
                Market.coinWorth(colony), owner ? r.take() : MarketRules.PAY, r.donate(), r.barter(), rows);
    }
}
