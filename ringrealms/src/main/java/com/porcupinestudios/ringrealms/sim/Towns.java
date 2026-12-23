package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringbearer.api.provider.TownsProvider;
import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

/** Tells other mods about colonies as towns, and makes up strangers who could have come to live in one. */
public final class Towns implements TownsProvider {
    @Override
    public Optional<Town> town(ServerLevel level, BlockPos pos, double range) {
        return Colonies.get(level.getServer()).near(level.dimension(), pos, (int) Math.ceil(range))
                .filter(c -> !c.living().isEmpty())
                .map(c -> new Town(c.id(), c.hall(), c.living().size()));
    }

    @Override
    public Optional<LivingEntity> stranger(ServerLevel level, Town town, RandomSource random) {
        Colony colony = Colonies.get(level.getServer()).get(town.id()).orElse(null);
        ColonistEntity body = colony == null ? null : RRContent.COLONIST.get().create(level);
        if (body == null) {
            return Optional.empty();
        }
        return Recruit.roll(level, colony, level.getServer().overworld().getGameTime(), random).map(c -> {
            Bodies.look(body, colony, c);
            body.setNewcomer(c.who);
            return body;
        });
    }
}
