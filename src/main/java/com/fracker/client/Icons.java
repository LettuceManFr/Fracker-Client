package com.fracker.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Tiny vector-ish icons drawn with rectangles (no texture files needed).
 * Every icon fits in a 12x12 box at (x, y). "c" is the icon color (ARGB), "bg" is the
 * color of whatever it sits on (used for the little cut-outs).
 */
final class Icons {
    static final int SIZE = 12;

    @FunctionalInterface
    interface Icon {
        void draw(GuiGraphicsExtractor g, int x, int y, int c, int bg);
    }

    private Icons() {}

    static void play(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        for (int r = 0; r < 11; r++) {
            int half = Math.min(r, 10 - r);
            g.fill(x + 2, y + r, x + 2 + 1 + half * 2, y + r + 1, c);
        }
    }

    static void people(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x + 2, y, 4, 4, 2, c);
        Ui.rrect(g, x, y + 5, 8, 6, 3, c);
        Ui.rrect(g, x + 7, y + 1, 3, 3, 1, c);
        Ui.rrect(g, x + 7, y + 6, 5, 5, 2, c);
    }

    static void gear(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        g.fill(x + 5, y, x + 7, y + 2, c);
        g.fill(x + 5, y + 10, x + 7, y + 12, c);
        g.fill(x, y + 5, x + 2, y + 7, c);
        g.fill(x + 10, y + 5, x + 12, y + 7, c);
        g.fill(x + 1, y + 1, x + 3, y + 3, c);
        g.fill(x + 9, y + 1, x + 11, y + 3, c);
        g.fill(x + 1, y + 9, x + 3, y + 11, c);
        g.fill(x + 9, y + 9, x + 11, y + 11, c);
        Ui.rrect(g, x + 2, y + 2, 8, 8, 4, c);
        Ui.rrect(g, x + 4, y + 4, 4, 4, 2, bg);
    }

    static void quit(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x, y, 7, 12, 1, c);
        g.fill(x + 3, y + 2, x + 5, y + 10, bg);
        g.fill(x + 6, y + 5, x + 12, y + 7, c);
        g.fill(x + 10, y + 3, x + 11, y + 9, c);
    }

    static void discord(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        g.fill(x + 1, y, x + 4, y + 2, c);
        g.fill(x + 8, y, x + 11, y + 2, c);
        Ui.rrect(g, x, y + 1, 12, 9, 4, c);
        g.fill(x + 3, y + 4, x + 5, y + 7, bg);
        g.fill(x + 7, y + 4, x + 9, y + 7, bg);
        g.fill(x + 3, y + 10, x + 5, y + 11, c);
        g.fill(x + 7, y + 10, x + 9, y + 11, c);
    }

    static void close(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        for (int i = 0; i < 11; i++) {
            g.fill(x + i, y + i, x + i + 2, y + i + 1, c);
            g.fill(x + 10 - i, y + i, x + 12 - i, y + i + 1, c);
        }
    }

    static void sun(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x + 3, y + 3, 6, 6, 3, c);
        g.fill(x + 5, y, x + 7, y + 2, c);
        g.fill(x + 5, y + 10, x + 7, y + 12, c);
        g.fill(x, y + 5, x + 2, y + 7, c);
        g.fill(x + 10, y + 5, x + 12, y + 7, c);
        g.fill(x + 1, y + 1, x + 2, y + 2, c);
        g.fill(x + 10, y + 1, x + 11, y + 2, c);
        g.fill(x + 1, y + 10, x + 2, y + 11, c);
        g.fill(x + 10, y + 10, x + 11, y + 11, c);
    }

    static void bars(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x, y + 5, 3, 7, 1, c);
        Ui.rrect(g, x + 4, y, 3, 12, 1, c);
        Ui.rrect(g, x + 8, y + 3, 3, 9, 1, c);
    }

    /** Little grass block for the version badge. */
    static void grass(GuiGraphicsExtractor g, int x, int y, float alpha) {
        g.fill(x, y, x + 12, y + 12, Ui.argb(0x7A4E2A, alpha));
        g.fill(x, y, x + 12, y + 4, Ui.argb(0x5DB04B, alpha));
        g.fill(x + 2, y + 4, x + 4, y + 6, Ui.argb(0x5DB04B, alpha));
        g.fill(x + 8, y + 4, x + 10, y + 5, Ui.argb(0x5DB04B, alpha));
        g.fill(x + 3, y + 8, x + 5, y + 9, Ui.argb(0x5E3C20, alpha));
        g.fill(x + 8, y + 7, x + 10, y + 8, Ui.argb(0x5E3C20, alpha));
    }
}
