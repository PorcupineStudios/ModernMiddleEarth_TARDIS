package com.porcupinestudios.ringbearer.api.paradox;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * A paradoxical action is about to be priced into the meter (game bus). Change the points (a damper halves them), or
 * cancel to refuse the action (safe travel: the action doesn't happen and costs nothing).
 */
public final class ParadoxEvent extends Event implements ICancellableEvent {
    private final ParadoxAction action;
    private final double meter;
    private double points;
    private String why;

    public ParadoxEvent(ParadoxAction action, double meter, double points, String why) {
        this.action = action;
        this.meter = meter;
        this.points = points;
        this.why = why;
    }

    public ParadoxAction action() {
        return action;
    }

    /** The meter before this action. */
    public double meter() {
        return meter;
    }

    public double points() {
        return points;
    }

    public void setPoints(double points) {
        this.points = Math.max(0, points);
    }

    public String why() {
        return why;
    }

    public void setWhy(String why) {
        this.why = why;
    }
}
