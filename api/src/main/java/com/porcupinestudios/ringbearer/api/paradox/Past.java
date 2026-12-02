package com.porcupinestudios.ringbearer.api.paradox;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Where in the past a player is: one crew's stay in one moment ({@code id}, which the paradox meter belongs to), the
 * present dimension the place they stand in is the past of ({@code source}), and the moment now ({@code moment}, the
 * game tick it is there; it moves on as the present does).
 */
public record Past(String id, ResourceKey<Level> source, long moment) {}
