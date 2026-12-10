package com.porcupinestudios.tardisrb.engine;

/** A block that is one of the engine's ports ({@link EnginePortBlock}, {@link DrivePortBlock}). */
public interface EnginePort {
    EnginePortBlock.Kind kind();
}
