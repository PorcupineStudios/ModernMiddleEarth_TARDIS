package com.porcupinestudios.ringbearer.api.people;

/**
 * Why somebody is kept away from their own life.
 *
 * @param reason lang key of a short phrase their people are shown ("aboard a ship")
 * @param secret their people don't know they are gone (someone else goes about with their face), until
 *     {@link People#noticed}
 */
public record Hold(String reason, boolean secret) {}
