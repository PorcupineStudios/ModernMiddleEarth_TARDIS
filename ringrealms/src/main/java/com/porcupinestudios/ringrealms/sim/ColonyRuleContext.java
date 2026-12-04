package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.rules.block.RuleContext;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** A colony as rule programs see it. */
public final class ColonyRuleContext implements RuleContext {
    private final ServerLevel level;
    private final Colony colony;
    private final long now;
    private final long dayTime;

    /**
     * @param now the step's game time
     * @param dayTime the time of day then (game time doesn't move with sleeping or {@code /time set}; day time does)
     */
    public ColonyRuleContext(Colony colony, long now, long dayTime) {
        this(null, colony, now, dayTime);
    }

    public ColonyRuleContext(ServerLevel level, Colony colony, long now, long dayTime) {
        this.level = level;
        this.colony = colony;
        this.now = now;
        this.dayTime = dayTime;
    }

    @Override
    public double read(String name) {
        return switch (name) {
            case "population" -> colony.living().size();
            case "mood" -> colony.living().stream().mapToDouble(c -> c.mood).average().orElse(0);
            case "food" -> ColonySim.foodPoints(colony);
            case "food_days" -> ColonySim.foodPoints(colony) / Math.max(1, ColonySim.foodPerDay(colony));
            // hour 0 is dawn, as day time counts it
            case "hour" -> (int) (Math.floorMod(dayTime, ColonySim.DAY) / 1000);
            case "day" -> (now - colony.charter.founded()) / ColonySim.DAY;
            case "level" -> colony.level;
            case "idle" -> colony.living().stream().filter(c -> c.job == null).count();
            case "starving" -> colony.living().stream().filter(c -> c.starvation > 0).count();
            case "sick" -> colony.living().stream().filter(c -> c.state.equals("sick")).count();
            case "beds_free" -> Assign.freeBeds(colony);
            case "season_day" -> ((now - colony.charter.founded()) / ColonySim.DAY) % 96;
            case "research_done" -> colony.research.done.size();
            case "research_queued" -> colony.research.queue.size();
            case "machines" -> colony.machines.size();
            case "machines_running" -> colony.machines.stream().filter(m -> m.running).count();
            case "machine_wear" -> colony.machines.stream().mapToDouble(m -> m.wear).max().orElse(0);
            case "crimes_open" -> colony.justice.open().size();
            case "prisoners" -> colony.living().stream().filter(c -> c.is(Colonist.PRISONER)).count();
            case "slaves" -> colony.living().stream().filter(c -> c.is(Colonist.SLAVE)).count();
            case "guards" -> Society.workers(colony, "guard").size();
            default -> {
                if (name.startsWith("workers:")) {
                    ResourceLocation job = ResourceLocation.tryParse(name.substring(8));
                    yield colony.living().stream().filter(c -> job != null && job.equals(c.job))
                            .filter(Colonist::working).count();
                }
                yield 0;
            }
        };
    }

    @Override
    public double caravan(String name, String reading) {
        return Caravans.read(colony, name, reading, now);
    }

    @Override
    public void sendCaravan(String name, String to, java.util.List<com.porcupinestudios.ringrealms.state.Caravan.Order> sell,
            java.util.List<com.porcupinestudios.ringrealms.state.Caravan.Order> buy) {
        if (level != null) {
            String why = Caravans.send(level, colony, name, to, sell, buy, now);
            if (why != null) {
                colony.vars.put("_caravan_refused", (double) now);
            }
        }
    }

    @Override
    public double stock(ResourceLocation item) {
        return colony.stock.count(item);
    }

    @Override
    public double get(String var) {
        return var.startsWith("_") ? 0 : colony.vars.getOrDefault(var, 0.0);
    }

    @Override
    public void setVar(String var, double value) {
        if (!var.startsWith("_")) {
            colony.vars.put(var, value);
        }
    }

    @Override
    public void setQuota(ResourceLocation job, int count) {
        if (count < 0) {
            colony.quotas.remove(job);
        } else {
            colony.quotas.put(job, count);
        }
    }

    @Override
    public void setTarget(ResourceLocation item, int count) {
        if (count < 0) {
            colony.targets.remove(item);
        } else {
            colony.targets.put(item, count);
        }
    }
}
