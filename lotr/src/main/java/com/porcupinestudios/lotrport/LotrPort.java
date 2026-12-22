package com.porcupinestudios.lotrport;

import com.mojang.logging.LogUtils;
import com.porcupinestudios.lotrport.society.CoreComponents;
import com.porcupinestudios.lotrport.society.sim.ColonyScheduler;
import com.porcupinestudios.lotrport.society.sim.SimSettings;
import com.porcupinestudios.lotrport.colony.ColonySystemsCore;
import com.porcupinestudios.lotrport.command.FactionCommand;
import com.porcupinestudios.lotrport.command.LotrCommand;
import com.porcupinestudios.lotrport.command.NpcCommand;
import com.porcupinestudios.lotrport.content.LotrBlocks;
import com.porcupinestudios.lotrport.content.LotrItems;
import com.porcupinestudios.lotrport.content.LotrTabs;
import com.porcupinestudios.lotrport.crafting.LotrRecipes;
import com.porcupinestudios.lotrport.combat.AttackTiming;
import com.porcupinestudios.lotrport.faction.AlignmentHud;
import com.porcupinestudios.lotrport.faction.FactionConditions;
import com.porcupinestudios.lotrport.faction.FactionKills;
import com.porcupinestudios.lotrport.faction.Factions;
import com.porcupinestudios.lotrport.npc.LotrEntities;
import com.porcupinestudios.lotrport.npc.NpcData;
import com.porcupinestudios.lotrport.npc.NpcSpawner;
import com.porcupinestudios.lotrport.npc.NpcSpawns;
import com.porcupinestudios.lotrport.quest.QuestData;
import com.porcupinestudios.lotrport.quest.Quests;
import com.porcupinestudios.lotrport.travel.FastTravel;
import com.porcupinestudios.lotrport.net.MapNet;
import com.porcupinestudios.lotrport.net.HudNet;
import com.porcupinestudios.lotrport.net.QuestNet;
import com.porcupinestudios.lotrport.command.TravelCommand;
import com.porcupinestudios.lotrport.ai.AiCommand;
import com.porcupinestudios.lotrport.ai.AiData;
import com.porcupinestudios.lotrport.ai.AiRulers;
import com.porcupinestudios.lotrport.colony.ColonyCommand;
import com.porcupinestudios.lotrport.colony.ColonyData;
import com.porcupinestudios.lotrport.colony.ColonyItems;
import com.porcupinestudios.lotrport.colony.Colonies;
import com.porcupinestudios.lotrport.colony.Recruiting;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.lotrport.sound.LotrSounds;
import com.porcupinestudios.lotrport.shared.SharedApiHooks;
import com.porcupinestudios.lotrport.world.LotrWorldgen;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;

@Mod(LotrPort.MOD_ID)
public final class LotrPort {
    public static final String MOD_ID = "lotr_port";
    public static final Logger LOG = LogUtils.getLogger();

    public LotrPort(IEventBus modBus, ModContainer container) {
        // the harness mod (ringbearer_harness, optional) keys its draught and fit files by creature: name NPCs by type
        // (wargs, spiders...) since they share one entity type. Plain NeoForge messages: neither mod needs the other.
        modBus.addListener((net.neoforged.fml.event.lifecycle.InterModEnqueueEvent e) ->
                net.neoforged.fml.InterModComms.sendTo("ringbearer_harness", "draught_key",
                        () -> (java.util.function.Function<net.minecraft.world.entity.Entity,
                                net.minecraft.resources.ResourceLocation>) entity ->
                                entity instanceof com.porcupinestudios.lotrport.npc.LotrNpc npc ? npc.typeId() : null));
        container.registerConfig(ModConfig.Type.COMMON, LotrConfig.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, LotrClientConfig.SPEC);
        // every Middle-earth biome's cave settings, by land and region (data/lotr_port/biome_config.json)
        container.registerConfig(ModConfig.Type.COMMON, com.porcupinestudios.lotrport.world.BiomeCaveConfig.SPEC,
                "lotr_port-biomes.toml");
        LotrRegistries.register(modBus);
        LotrSounds.register(modBus);
        LotrBlocks.register(modBus);
        com.porcupinestudios.lotrport.content.LotrComponents.register(modBus);
        LotrItems.register(modBus);
        LotrTabs.register(modBus);
        LotrRecipes.register(modBus);
        com.porcupinestudios.lotrport.drink.Drinks.register(modBus);
        com.porcupinestudios.lotrport.drink.Vessels.register(modBus);
        com.porcupinestudios.lotrport.machine.BookshelfStorageBlock.register();
        com.porcupinestudios.lotrport.content.GondorBeaconBlock.register(modBus);
        com.porcupinestudios.lotrport.content.figure.Figures.register(modBus);
        com.porcupinestudios.lotrport.npc.behaviour.GrapeGuardBehaviour.register();
        com.porcupinestudios.lotrport.machine.Machines.register(modBus);
        if (net.neoforged.fml.ModList.get().isLoaded("create")) {
            com.porcupinestudios.lotrport.compat.create.FactionCrafters.register(modBus); // a crafter per faction
        }
        com.porcupinestudios.lotrport.content.farm.Farming.register();
        com.porcupinestudios.lotrport.content.pouch.Pouches.register(modBus);
        com.porcupinestudios.lotrport.halflife.HalfLife.register(modBus); // half-life ores, charge cells
        com.porcupinestudios.lotrport.content.thrown.Thrown.register(modBus);
        com.porcupinestudios.lotrport.mount.Mounts.register(modBus);
        com.porcupinestudios.lotrport.ring.RingPowers.register(modBus);
        com.porcupinestudios.lotrport.gametest.MockPlayerChannels.register();
        LotrWorldgen.register(modBus);
        com.porcupinestudios.lotrport.vfx.VfxParticles.register(modBus); // the atmosphere's particles
        com.porcupinestudios.lotrport.effect.LotrEffects.register(modBus);
        com.porcupinestudios.lotrport.effect.RegionEffects.register();
        com.porcupinestudios.lotrport.lair.EggSacBlock.register(modBus);
        com.porcupinestudios.lotrport.lair.LairLife.register();
        com.porcupinestudios.lotrport.npc.TravellingTraders.register();
        LotrEntities.register(modBus);
        com.porcupinestudios.lotrport.npc.SpawnEggs.register(modBus);
        SharedApiHooks.register(modBus);
        FactionConditions.register(modBus);
        com.porcupinestudios.lotrport.border.BorderConditions.register(modBus);
        com.porcupinestudios.lotrport.border.BorderData.register();
        com.porcupinestudios.lotrport.border.Borders.register();
        com.porcupinestudios.lotrport.border.ConquestData.register();
        com.porcupinestudios.lotrport.border.Conquest.register();
        com.porcupinestudios.lotrport.diplomacy.DiplomacyData.register();
        com.porcupinestudios.lotrport.diplomacy.Treaties.register();
        com.porcupinestudios.lotrport.diplomacy.DiplomacyViews.register();
        com.porcupinestudios.lotrport.progress.RedBookViews.register();
        com.porcupinestudios.lotrport.diplomacy.DiplomacyTable.register(modBus);
        com.porcupinestudios.lotrport.border.BorderNet.register(modBus);
        com.porcupinestudios.lotrport.journey.CaravanConditions.register(modBus);
        com.porcupinestudios.lotrport.road.RoadData.register(); // road works: tiers that wear in or are built
        com.porcupinestudios.lotrport.road.RoadPaving.register();
        Factions.register();
        FactionKills.register();
        com.porcupinestudios.lotrport.content.FeastMode.register();
        com.porcupinestudios.lotrport.modifier.Modifiers.register(modBus);
        com.porcupinestudios.lotrport.world.NoMonsters.register();
        com.porcupinestudios.lotrport.content.woodset.WoodSets.register(modBus);
        com.porcupinestudios.lotrport.faction.FactionInfluence.register();
        NpcData.register();
        NpcSpawns.register();
        NpcSpawner.register();
        com.porcupinestudios.lotrport.weather.MiddleEarthWeather.register(); // Middle-earth on the shared weather model (api/docs/weather.md)
        com.porcupinestudios.lotrport.player.LotrRespawn.register();
        com.porcupinestudios.lotrport.world.delve.DelveSpawns.register();
        com.porcupinestudios.lotrport.world.delve.ThroneKings.register();
        com.porcupinestudios.lotrport.npc.boss.BossFights.register(); // boss fights (docs/plans/goblin-king-fight.md)
        com.porcupinestudios.lotrport.npc.chase.Chases.register(); // town chases (docs/plans/goblin-town-chase.md)
        com.porcupinestudios.lotrport.content.goblin.GoblinTraps.register();
        QuestData.register();
        com.porcupinestudios.lotrport.content.SaplingRules.register();
        com.porcupinestudios.lotrport.tree.TreeRecords.register();
        com.porcupinestudios.lotrport.tree.TreeOverflow.register();
        Quests.register();
        com.porcupinestudios.lotrport.quest.GreyWanderer.register(); // the Grey Wanderer's welcome quest
        FastTravel.register();
        com.porcupinestudios.lotrport.travel.CustomWaypoints.register(); // LOTR's player-made waypoints
        MapNet.register(modBus);
        QuestNet.register(modBus);
        com.porcupinestudios.lotrport.npc.Traders.register(modBus);
        HudNet.register(modBus);
        com.porcupinestudios.lotrport.net.FactionNet.register(modBus);
        com.porcupinestudios.lotrport.survival.BodyTemperature.register(modBus); // body temperature (temperature.md)
        // rigs (data/<ns>/rig) are loaded and synced by the API (ringbearer_api rig/Rigs)
        com.porcupinestudios.lotrport.unit.UnitNet.register(modBus);
        com.porcupinestudios.lotrport.land.LandEntities.register(modBus);
        com.porcupinestudios.lotrport.colony.members.Permissions.register();
        com.porcupinestudios.lotrport.colony.members.HallNet.register(modBus);
        com.porcupinestudios.lotrport.colony.work.LedgerNet.register(modBus);
        com.porcupinestudios.lotrport.colony.book.Books.register(modBus);
        com.porcupinestudios.lotrport.social.SocialNet.register(modBus);
        com.porcupinestudios.lotrport.ui.UiNet.register(modBus);
        com.porcupinestudios.lotrport.colonist.Colonists.register();
        com.porcupinestudios.lotrport.colony.ui.ColonyViews.register();
        com.porcupinestudios.lotrport.npc.Hiring.registerView();
        AlignmentHud.register();
        com.porcupinestudios.lotrport.player.LotrRaces.register();
        AttackTiming.register();
        ColonyItems.register(modBus);
        com.porcupinestudios.lotrport.colony.ColonyBlocks.register(modBus);
        com.porcupinestudios.lotrport.content.HeartOfTheMountain.register(modBus);
        com.porcupinestudios.lotrport.content.WildBlocks.register(modBus);
        com.porcupinestudios.lotrport.content.goblin.GoblinBlocks.register(modBus);
        ColonyData.register();
        CoreComponents.init();
        SimSettings.register();
        ColonySystemsCore.register();
        // colonist skills, opinions, colony events and immigration (component types load before worlds)
        java.util.Objects.requireNonNull(com.porcupinestudios.lotrport.colonist.Skills.TYPE);
        java.util.Objects.requireNonNull(com.porcupinestudios.lotrport.colonist.Opinions.TYPE);
        java.util.Objects.requireNonNull(com.porcupinestudios.lotrport.colony.Immigration.BOARD);
        java.util.Objects.requireNonNull(com.porcupinestudios.lotrport.journey.CaravanConditions.UPGRADES);
        com.porcupinestudios.lotrport.colonist.Skills.register();
        com.porcupinestudios.lotrport.colonist.Opinions.register();
        com.porcupinestudios.lotrport.colony.events.ColonyEvents.register();
        com.porcupinestudios.lotrport.colony.Immigration.register();
        com.porcupinestudios.lotrport.colony.market.Market.register();
        com.porcupinestudios.lotrport.colony.building.BuildingSystems.register();
        com.porcupinestudios.lotrport.colony.work.Life.register();
        com.porcupinestudios.lotrport.colony.people.Council.register();
        com.porcupinestudios.lotrport.colony.tech.Techs.register();
        com.porcupinestudios.lotrport.unit.Units.register();
        ColonyScheduler.register();
        Colonies.register();
        AiData.register();
        AiRulers.register();
        com.porcupinestudios.lotrport.war.Wars.register();
        com.porcupinestudios.lotrport.journey.JourneyData.register();
        com.porcupinestudios.lotrport.journey.Journeys.register();
        com.porcupinestudios.lotrport.journey.Caravans.register();
        Recruiting.register();
        com.porcupinestudios.lotrport.world.Pregen.register();
        com.porcupinestudios.lotrport.npc.InvasionSpawner.register();
        com.porcupinestudios.lotrport.progress.Achievements.register();
        com.porcupinestudios.lotrport.progress.Titles.register();
        com.porcupinestudios.lotrport.progress.Cosmetics.register(); // shield unlock rules from data
        com.porcupinestudios.lotrport.progress.ShieldNet.register(modBus); // the shield screen, worn shields
        com.porcupinestudios.lotrport.progress.TitleNet.register(modBus); // the title screen
        com.porcupinestudios.lotrport.social.Fellowships.register(); // LOTR's fellowships on player groups
        com.porcupinestudios.lotrport.social.FellowshipNet.register(modBus); // the fellowship screen
        com.porcupinestudios.lotrport.palantir.Palantiri.register(modBus); // seeing-stones (docs/plans/palantiri.md)
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            LotrCommand.register(event.getDispatcher());
            FactionCommand.register(event.getDispatcher());
            NpcCommand.register(event.getDispatcher());
            TravelCommand.register(event.getDispatcher());
            ColonyCommand.register(event.getDispatcher());
            com.porcupinestudios.lotrport.journey.CaravanCommand.register(event.getDispatcher());
            AiCommand.register(event.getDispatcher());
            com.porcupinestudios.lotrport.war.WarCommand.register(event.getDispatcher());
            com.porcupinestudios.lotrport.progress.Titles.registerCommands(event.getDispatcher());
            com.porcupinestudios.lotrport.progress.Cosmetics.registerCommands(event.getDispatcher());
            com.porcupinestudios.lotrport.social.Fellowships.registerCommands(event.getDispatcher());
            com.porcupinestudios.lotrport.progress.Calendar.registerCommands(event.getDispatcher());
            AlignmentHud.registerCommands(event.getDispatcher());
            com.porcupinestudios.lotrport.npc.TravellingTraders.registerCommands(event.getDispatcher());
            com.porcupinestudios.lotrport.world.Pregen.registerCommands(event.getDispatcher());
            com.porcupinestudios.lotrport.world.delve.DelveCommand.register(event.getDispatcher());
            com.porcupinestudios.lotrport.world.delve.ThroneCommand.register(event.getDispatcher());
            com.porcupinestudios.lotrport.npc.boss.BossCommand.register(event.getDispatcher());
            com.porcupinestudios.lotrport.npc.chase.ChaseCommand.register(event.getDispatcher());
            com.porcupinestudios.lotrport.player.LotrRaces.registerCommands(event.getDispatcher());
            com.porcupinestudios.lotrport.border.Kingdoms.registerCommands(event.getDispatcher());
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
