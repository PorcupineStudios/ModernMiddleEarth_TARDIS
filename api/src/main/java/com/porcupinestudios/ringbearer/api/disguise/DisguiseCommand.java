package com.porcupinestudios.ringbearer.api.disguise;

import java.util.Collection;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.synchronization.SuggestionProviders;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /disguise} (operators): {@code as <targets> <entity type>}, {@code copy <targets> <creature>} (its exact
 * look), {@code clear <targets>}.
 */
final class DisguiseCommand {
    private DisguiseCommand() {}

    static void register(IEventBus gameBus) {
        gameBus.addListener((RegisterCommandsEvent e) -> {
            CommandBuildContext ctx = e.getBuildContext();
            e.getDispatcher().register(Commands.literal("disguise").requires(s -> s.hasPermission(2))
                    .then(Commands.literal("as").then(Commands.argument("targets", EntityArgument.entities())
                            .then(Commands.argument("type", ResourceArgument.resource(ctx, Registries.ENTITY_TYPE))
                                    .suggests(SuggestionProviders.SUMMONABLE_ENTITIES)
                                    .executes(c -> {
                                        var type = ResourceArgument.getEntityType(c, "type").value();
                                        return each(c.getSource(), EntityArgument.getEntities(c, "targets"),
                                                w -> Optional.of(Disguises.of(type)));
                                    }))))
                    .then(Commands.literal("copy").then(Commands.argument("targets", EntityArgument.entities())
                            .then(Commands.argument("creature", EntityArgument.entity()).executes(c -> {
                                Entity from = EntityArgument.getEntity(c, "creature");
                                return each(c.getSource(), EntityArgument.getEntities(c, "targets"),
                                        w -> from instanceof LivingEntity l && l != w ? Disguises.of(l)
                                                : Optional.empty());
                            }))))
                    .then(Commands.literal("clear").then(Commands.argument("targets", EntityArgument.entities())
                            .executes(c -> each(c.getSource(), EntityArgument.getEntities(c, "targets"),
                                    w -> Optional.of(Disguise.NONE))))));
        });
    }

    private static int each(CommandSourceStack source, Collection<? extends Entity> targets,
            Function<LivingEntity, Optional<Disguise>> disguise) {
        int n = 0;
        for (Entity e : targets) {
            if (e instanceof LivingEntity w) {
                Optional<Disguise> d = disguise.apply(w);
                if (d.isPresent()) {
                    Disguises.apply(w, d.get());
                    n++;
                }
            }
        }
        int done = n;
        source.sendSuccess(() -> Component.translatable("commands.ringbearer_api.disguise", done), true);
        return n;
    }
}
