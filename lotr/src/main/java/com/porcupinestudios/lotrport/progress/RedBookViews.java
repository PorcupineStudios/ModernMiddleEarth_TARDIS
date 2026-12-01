package com.porcupinestudios.lotrport.progress;

import com.google.gson.JsonObject;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.colony.Colonies;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.faction.Faction;
import com.porcupinestudios.lotrport.faction.Factions;
import com.porcupinestudios.lotrport.faction.Pledges;
import com.porcupinestudios.lotrport.net.QuestNet;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.lotrport.ui.Action;
import com.porcupinestudios.lotrport.ui.Cell;
import com.porcupinestudios.lotrport.ui.Column;
import com.porcupinestudios.lotrport.ui.Page;
import com.porcupinestudios.lotrport.ui.TableBuilder;
import com.porcupinestudios.lotrport.ui.Tone;
import com.porcupinestudios.lotrport.ui.View;
import com.porcupinestudios.lotrport.ui.ViewProvider;
import com.porcupinestudios.lotrport.ui.Views;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * The Red Book's other tabs, as LOTR's menu had them ({@code lotr_port:red_book_tabs}): Factions (your alignment with
 * each, your rank, the one you are pledged to; a row or the Faction pages button opens LOTR's Factions screen), Titles (pick one you have earned), Achievements (what you have done
 * and what is left) and Groups (LOTR's fellowships are the colonies you rule here). The Quests tab is the book
 * itself: every page has a Quests button that opens it, and the book has a button for each of these.
 */
public final class RedBookViews implements ViewProvider {
    public static final ResourceLocation ID = LotrPort.id("red_book_tabs");
    public static final List<String> TABS = List.of("factions", "titles", "achievements", "groups");

    public static void register() {
        Views.register(ID, new RedBookViews());
    }

    public static View.Target target(String tab) {
        return new View.Target(ID, "", tab);
    }

    private static Component t(String key, String english) {
        return Component.translatableWithFallback("ui.lotr_port.red_book." + key, english);
    }

    @Override
    public Optional<View> build(ServerPlayer player, String context, String tab) {
        List<View.Tab> tabs = List.of(new View.Tab("factions", t("tab.factions", "Factions")),
                new View.Tab("titles", t("tab.titles", "Titles")),
                new View.Tab("achievements", t("tab.achievements", "Achievements")),
                new View.Tab("groups", t("tab.groups", "Groups")));
        String which = TABS.contains(tab) ? tab : "factions";
        Page page = switch (which) {
            case "titles" -> titles(player);
            case "achievements" -> achievements(player);
            case "groups" -> groups(player);
            default -> factions(player);
        };
        return Optional.of(new View(ID, context, t("title", "Red Book of Westmarch"), tabs, which, page,
                Optional.empty()));
    }

    private static Action quests() {
        return Action.of("quests", t("quests", "Quests"));
    }

    private static Page factions(ServerPlayer player) {
        Optional<ResourceLocation> pledge = Pledges.pledge(player);
        List<Faction> all = Factions.all(player.server).stream().filter(f -> f.fixedAlignment().isEmpty()).toList();
        return TableBuilder.of(all, f -> f.id().toString())
                .column(Column.text("name", t("col.faction", "Faction"), 4), f -> Cell.text(f.name().getString()))
                .column(Column.number("alignment", t("col.alignment", "Alignment"), 2), f -> {
                    float a = Alignment.get(player, f.id());
                    return new Cell(String.format("%+.0f", a), a > 0 ? Tone.GOOD : a < 0 ? Tone.BAD : Tone.MUTED, a);
                })
                .column(Column.text("rank", t("col.rank", "Rank"), 3), f -> f.rank(Alignment.get(player, f.id()))
                        .map(r -> Cell.text(f.rankName(r).getString())).orElse(Cell.text("-", Tone.MUTED)))
                .column(Column.text("pledge", t("col.pledge", "Pledged"), 1), f ->
                        pledge.filter(f.id()::equals).isPresent() ? Cell.text("yes", Tone.GOOD)
                                : Cell.text("-", Tone.MUTED))
                .sortBy("alignment", true)
                .rowAction(Action.of("faction_page", t("faction_page", "Open its page")))
                .button(Action.of("factions_book", t("factions_book", "Faction pages")))
                .button(quests())
                .empty(t("none.factions", "There are no factions"))
                .build();
    }

    private static Page titles(ServerPlayer player) {
        String chosen = player.getData(LotrRegistries.TITLE);
        List<JsonObject> all = Titles.ALL.values().stream().filter(x -> !x.has("hidden")
                || !x.get("hidden").getAsBoolean() || Titles.unlocked(player, x)).toList();
        return TableBuilder.of(all, x -> x.get("id").getAsString())
                .column(Column.text("name", t("col.title", "Title"), 4), x ->
                        Cell.text(Component.translatable(x.get("lang").getAsString()).getString()))
                .column(Column.text("how", t("col.how", "Earned by"), 3), x -> Cell.text(
                        switch (x.get("type").getAsString()) {
                            case "starter" -> "everyone";
                            case "alignment" -> "alignment";
                            case "achievement" -> "achievement";
                            default -> "special";
                        }, Tone.MUTED))
                .column(Column.text("state", t("col.state", "State"), 2), x -> {
                    String id = x.get("id").getAsString();
                    if (id.equals(chosen)) {
                        return new Cell("worn", Tone.GOOD, 2);
                    }
                    return Titles.unlocked(player, x) ? new Cell("earned", Tone.NORMAL, 1)
                            : new Cell("locked", Tone.MUTED, 0);
                })
                .sortBy("state", true)
                .rowAction(Action.of("wear", t("wear", "Wear title")))
                .button(Action.of("clear", t("clear", "Wear none")))
                .button(quests())
                .empty(t("none.titles", "There are no titles"))
                .build();
    }

    private static Page achievements(ServerPlayer player) {
        List<Map.Entry<String, AdvancementHolder>> all = Achievements.all(player.server).entrySet().stream().toList();
        return TableBuilder.of(all, Map.Entry::getKey)
                .column(Column.text("name", t("col.achievement", "Achievement"), 5), e ->
                        Cell.text(e.getValue().value().display().map(d -> d.getTitle().getString())
                                .orElse(e.getKey())))
                .column(Column.text("done", t("col.done", "Done"), 1), e ->
                        player.getAdvancements().getOrStartProgress(e.getValue()).isDone()
                                ? new Cell("yes", Tone.GOOD, 1) : new Cell("-", Tone.MUTED, 0))
                .sortBy("done", true)
                .button(quests())
                .empty(t("none.achievements", "There are no achievements"))
                .build();
    }

    private static Page groups(ServerPlayer player) {
        var mine = Colonies.get(player.server).ownedBy(player.getUUID());
        return TableBuilder.of(mine, c -> c.id().toString())
                .column(Column.text("name", t("col.group", "Group"), 4), c -> Cell.text(c.name()))
                .column(Column.text("faction", t("col.faction", "Faction"), 3), c ->
                        Cell.text(Factions.get(player.server, c.faction()).map(f -> f.name().getString())
                                .orElse(c.faction().toString()), Tone.MUTED))
                .button(quests())
                .empty(t("none.groups", "You rule no colony. LOTR's fellowships are colonies here"))
                .build();
    }

    @Override
    public Result act(ServerPlayer player, String context, String tab, String action, String row, int value) {
        switch (action) {
            case "quests" -> QuestNet.sendBook(player, true);
            // LOTR's Factions screen, on its own pages (the table is the overview)
            case "faction_page" -> com.porcupinestudios.lotrport.faction.FactionScreens.send(player, row, true);
            case "factions_book" -> com.porcupinestudios.lotrport.faction.FactionScreens.send(player, "", true);
            case "wear" -> {
                JsonObject title = Titles.ALL.get(row);
                if (title == null || !Titles.unlocked(player, title)) {
                    return Result.say(t("not_earned", "You haven't earned that title"));
                }
                player.setData(LotrRegistries.TITLE, row);
                player.refreshDisplayName();
            }
            case "clear" -> {
                player.setData(LotrRegistries.TITLE, "");
                player.refreshDisplayName();
            }
            default -> { }
        }
        return Result.NONE;
    }
}
