package com.porcupinestudios.ringbearer.api.client.quality;

import com.mojang.blaze3d.platform.GlUtil;
import java.lang.management.ManagementFactory;
import java.util.Locale;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLCapabilities;

/**
 * What this computer has, as far as the game can see.
 *
 * @param gpu        the OpenGL renderer string ("NVIDIA GeForce RTX 3060/PCIe/SSE2")
 * @param vendor     the OpenGL vendor string
 * @param vramMb     video memory in MB, -1 when the driver doesn't say (only NVIDIA's and AMD's extensions do)
 * @param vramFreeOnly true when {@code vramMb} is the free memory (AMD's extension), a lower bound
 * @param heapMb     the memory given to Minecraft (-Xmx), in MB
 * @param systemRamMb the computer's memory in MB, -1 when unknown
 * @param threads    CPU threads
 */
public record Hardware(String gpu, String vendor, long vramMb, boolean vramFreeOnly, long heapMb, long systemRamMb,
                       int threads) {
    private static final int GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX = 0x9047;
    private static final int GL_TEXTURE_FREE_MEMORY_ATI = 0x87FC;

    /** Reads the hardware; call on the render thread (it asks OpenGL). */
    public static Hardware probe() {
        String gpu = safe(GlUtil.getRenderer());
        String vendor = safe(GlUtil.getVendor());
        long vram = -1;
        boolean freeOnly = false;
        try {
            GLCapabilities caps = GL.getCapabilities();
            if (caps.GL_NVX_gpu_memory_info) {
                vram = GL11.glGetInteger(GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX) / 1024L;
            } else if (caps.GL_ATI_meminfo) {
                int[] free = new int[4];
                GL11.glGetIntegerv(GL_TEXTURE_FREE_MEMORY_ATI, free);
                vram = free[0] / 1024L;
                freeOnly = true;
            }
            while (GL11.glGetError() != GL11.GL_NO_ERROR) {
                // clear what a driver that lies about an extension left behind
            }
        } catch (RuntimeException | LinkageError e) {
            vram = -1;
        }
        long systemRam = -1;
        if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
            systemRam = os.getTotalMemorySize() >> 20;
        }
        return new Hardware(gpu, vendor, vram <= 0 ? -1 : vram, freeOnly, Runtime.getRuntime().maxMemory() >> 20,
                systemRam, Runtime.getRuntime().availableProcessors());
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    /** "8 GB" from MB, one decimal under 10 GB. */
    public static String gb(long mb) {
        double gb = mb / 1024.0;
        return gb < 10 ? String.format(Locale.ROOT, "%.1f GB", gb).replace(".0 ", " ") : Math.round(gb) + " GB";
    }

    /** The renderer string without the driver's suffixes ("/PCIe/SSE2"). */
    public String gpuName() {
        int slash = gpu.indexOf('/');
        return (slash > 0 ? gpu.substring(0, slash) : gpu).trim();
    }
}
