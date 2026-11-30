package com.fracker.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Gives vanilla menu screens (multiplayer, options, world list, pause menu...) the Fracker grey look
 * instead of the Minecraft dirt/panorama backdrop.
 */
final class Theme {
    private Theme() {}

    static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!Settings.d.themeScreens || !shouldTheme(screen)) return;
            ScreenEvents.afterBackground(screen).register((s, g, mx, my, dt) -> {
                if (!Settings.d.themeScreens) return;
                paint(client, g, s.width, s.height);
            });
        });
    }

    /** Only vanilla menu-style screens. Inventories, chat, signs, books and our own screens keep their own look. */
    private static boolean shouldTheme(Object screen) {
        if (screen instanceof FrackerTitleScreen || screen instanceof FrackerScreen || screen instanceof HudEditorScreen) {
            return false;
        }
        String n = screen.getClass().getName();
        if (!n.startsWith("net.minecraft.client.gui.screens.")) return false;
        String[] skip = {".inventory.", "ChatScreen", "SignEdit", "Book", "Lectern", "DeathScreen", "Advancement",
                "Debug", "Report", "Telemetry", "Reconfiguration"};
        for (String s : skip) if (n.contains(s)) return false;
        return true;
    }

    static void paint(Minecraft mc, GuiGraphicsExtractor g, int w, int h) {
        if (mc.level != null) {
            // over the game: smooth dark glass on top of the blurred world
            g.fill(0, 0, w, h, Ui.argb(0x15161B, 0.80f));
            return;
        }
        background(g, w, h);
    }

    /** The shared Fracker backdrop: dark gradient with big faint swooshes. */
    static void background(GuiGraphicsExtractor g, int w, int h) {
        Ui.gradient(g, 0, 0, w, h, 0x25262E, 0x1A1B21, 1f);
        Ui.blob(g, w * 0.52f, -h / 3f, w * 0.60f, h * 1.5f, w / 3f, Ui.argb(0xFFFFFF, 0.035f));
        Ui.blob(g, w * 0.70f, h * 0.25f, w * 0.50f, h, w / 4f, Ui.argb(0xFFFFFF, 0.03f));
        Ui.blob(g, -w / 6f, h * 0.55f, w * 0.50f, h * 0.50f, w / 6f, Ui.argb(0xFFFFFF, 0.03f));
    }
}
