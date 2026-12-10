package com.porcupinestudios.ringbearer.api.variant;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /variant} (operators): {@code apply <targets> <variant>} marks mobs ("Cyber-Cow"), {@code clear <targets>}
 * takes the mark off, {@code list} shows the loaded variants.
 */
public final class VariantCommand {
    private VariantCommand() {}

    static void register(IEventBus gameBus) {
        gameBus.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("variant")
                .requires(s -> s.hasPermission(2))
                .then(Commands.literal("list").executes(c -> {
                    c.getSource().sendSuccess(() -> Component.literal("Mob variants: " + MobVariants.all().keySet()),
                            false);
                    return MobVariants.all().size();
                }))
                .then(Commands.literal("apply").then(Commands.argument("targets", EntityArgument.entities())
                        .then(Commands.argument("variant", ResourceLocationArgument.id())
                                .suggests((c, b) -> SharedSuggestionProvider.suggestResource(
                                        MobVariants.all().keySet(), b))
                                .executes(c -> apply(c.getSource(), EntityArgument.getEntities(c, "targets"),
                                        ResourceLocationArgument.getId(c, "variant"))))))
                .then(Commands.literal("clear").then(Commands.argument("targets", EntityArgument.entities())
                        .executes(c -> {
                            int n = 0;
                            for (Entity entity : EntityArgument.getEntities(c, "targets")) {
                                if (entity instanceof LivingEntity living && !MobVariants.get(living).isNone()) {
                                    MobVariants.clear(living);
                                    n++;
                                }
                            }
                            int cleared = n;
                            c.getSource().sendSuccess(() -> Component.literal("Cleared " + cleared + " mobs"), true);
                            return n;
                        })))));
    }

    private static int apply(CommandSourceStack source, java.util.Collection<? extends Entity> targets,
                             ResourceLocation id) {
        if (MobVariants.definition(id).isEmpty()) {
            source.sendFailure(Component.literal("No mob variant " + id));
            return 0;
        }
        int n = 0;
        for (Entity entity : targets) {
            if (entity instanceof LivingEntity living
                    && MobVariants.apply(living, id, living.getRandom().nextInt())) {
                n++;
            }
        }
        int marked = n;
        source.sendSuccess(() -> Component.literal("Made " + marked + " of " + targets.size() + " into " + id), true);
        return n;
    }
}
