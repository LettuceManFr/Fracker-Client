package com.fracker.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** Hold the zoom key (default C) to smoothly zoom in. Release to smoothly zoom out. */
public final class ZoomHandler {
    private static KeyMapping zoomKey;
    private static boolean active;
    private static int savedFov;
    private static double current;

    private ZoomHandler() {}

    public static void init() {
        zoomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.fracker.zoom", InputConstants.Type.KEYSYM, InputConstants.KEY_C, FrackerClient.CATEGORY));
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null) {
            restore(mc);
            return;
        }
        boolean held = zoomKey.isDown();
        if (held && !active) {
            savedFov = mc.options.fov().get();
            current = savedFov;
            active = true;
        }
        if (!active) return;

        double target = held ? Math.max(30, savedFov * Settings.d.zoomFactor) : savedFov;
        current += (target - current) * Settings.d.zoomSpeed;
        mc.options.fov().set((int) Math.round(current));

        if (!held && Math.abs(current - savedFov) < 0.5) {
            restore(mc);
        }
    }

    private static void restore(Minecraft mc) {
        if (active) {
            mc.options.fov().set(savedFov);
            active = false;
        }
    }
}
