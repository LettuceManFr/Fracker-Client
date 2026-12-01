package com.fracker.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Smooth vector-style icons built from the anti-aliased shapes in Ui.
 * Every icon fits a 12x12 box at (x, y). "c" is the icon color (ARGB), "bg" is the color it sits on
 * (used for cut-outs).
 */
final class Icons {
    static final int SIZE = 12;

    @FunctionalInterface
    interface Icon {
        void draw(GuiGraphicsExtractor g, int x, int y, int c, int bg);
    }

    private Icons() {}

    static void play(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.triangleRight(g, x + 2.2f, y + 0.8f, 9f, 10.4f, c);
    }

    static void people(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.circle(g, x + 4f, y + 3f, 2.4f, c);
        Ui.rrect(g, x + 0.3f, y + 6.3f, 7.4f, 5.4f, 2.7f, c);
        Ui.circle(g, x + 9f, y + 3.6f, 1.9f, c);
        Ui.rrect(g, x + 7.4f, y + 7f, 4.6f, 4.6f, 2.2f, c);
    }

    static void gear(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            Ui.circle(g, x + 6f + (float) Math.cos(a) * 4.9f, y + 6f + (float) Math.sin(a) * 4.9f, 1.25f, c);
        }
        Ui.circle(g, x + 6f, y + 6f, 4.3f, c);
        Ui.circle(g, x + 6f, y + 6f, 1.9f, bg);
    }

    static void quit(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x + 0.3f, y + 0.5f, 7f, 11f, 1.6f, c);
        Ui.rrect(g, x + 2.6f, y + 2.6f, 2.4f, 6.8f, 1.1f, bg);
        Ui.line(g, x + 6.5f, y + 6f, x + 11.4f, y + 6f, 1.3f, c);
        Ui.line(g, x + 9.3f, y + 3.8f, x + 11.5f, y + 6f, 1.3f, c);
        Ui.line(g, x + 9.3f, y + 8.2f, x + 11.5f, y + 6f, 1.3f, c);
    }

    static void discord(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x + 0.2f, y + 1.4f, 11.6f, 8.6f, 4f, c);
        Ui.circle(g, x + 2.6f, y + 1.9f, 1.5f, c);
        Ui.circle(g, x + 9.4f, y + 1.9f, 1.5f, c);
        Ui.circle(g, x + 4.2f, y + 6f, 1.3f, bg);
        Ui.circle(g, x + 7.8f, y + 6f, 1.3f, bg);
        Ui.rrect(g, x + 2.2f, y + 9.2f, 2.6f, 1.8f, 0.9f, c);
        Ui.rrect(g, x + 7.2f, y + 9.2f, 2.6f, 1.8f, 0.9f, c);
    }

    static void close(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.line(g, x + 1.5f, y + 1.5f, x + 10.5f, y + 10.5f, 1.4f, c);
        Ui.line(g, x + 10.5f, y + 1.5f, x + 1.5f, y + 10.5f, 1.4f, c);
    }

    static void speaker(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x + 0.6f, y + 4.2f, 2.8f, 3.6f, 0.8f, c);
        Ui.rrect(g, x + 3f, y + 2.2f, 2.8f, 7.6f, 1f, c);
        Ui.line(g, x + 7.6f, y + 3.6f, x + 9f, y + 6f, 1.1f, c);
        Ui.line(g, x + 9f, y + 6f, x + 7.6f, y + 8.4f, 1.1f, c);
        Ui.line(g, x + 9.2f, y + 1.8f, x + 11.2f, y + 6f, 1.1f, c);
        Ui.line(g, x + 11.2f, y + 6f, x + 9.2f, y + 10.2f, 1.1f, c);
    }

    static void speakerOff(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x + 0.6f, y + 4.2f, 2.8f, 3.6f, 0.8f, c);
        Ui.rrect(g, x + 3f, y + 2.2f, 2.8f, 7.6f, 1f, c);
        Ui.line(g, x + 7.4f, y + 3.4f, x + 11.4f, y + 8.6f, 1.2f, c);
        Ui.line(g, x + 11.4f, y + 3.4f, x + 7.4f, y + 8.6f, 1.2f, c);
    }

    static void minus(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.line(g, x + 1.5f, y + 6f, x + 10.5f, y + 6f, 1.4f, c);
    }

    static void plus(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.line(g, x + 1.5f, y + 6f, x + 10.5f, y + 6f, 1.4f, c);
        Ui.line(g, x + 6f, y + 1.5f, x + 6f, y + 10.5f, 1.4f, c);
    }

    static void sun(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.circle(g, x + 6f, y + 6f, 2.7f, c);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
            Ui.line(g, x + 6f + cs * 4.4f, y + 6f + sn * 4.4f, x + 6f + cs * 5.8f, y + 6f + sn * 5.8f, 1.1f, c);
        }
    }

    static void bars(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x + 0.5f, y + 5.5f, 3f, 6f, 1.2f, c);
        Ui.rrect(g, x + 4.5f, y + 0.5f, 3f, 11f, 1.2f, c);
        Ui.rrect(g, x + 8.5f, y + 3.2f, 3f, 8.3f, 1.2f, c);
    }

    static void pin(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.circle(g, x + 6f, y + 4.6f, 4.2f, c);
        Ui.triangleDown(g, x + 2.6f, y + 6.4f, 6.8f, 5.4f, c);
        Ui.circle(g, x + 6f, y + 4.6f, 1.6f, bg);
    }

    static void dollar(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.line(g, x + 6f, y + 0.2f, x + 6f, y + 11.8f, 1.1f, c);
        Ui.rrect(g, x + 2.4f, y + 1.8f, 7.2f, 4.2f, 2.1f, c);
        Ui.rrect(g, x + 2.4f, y + 6f, 7.2f, 4.2f, 2.1f, c);
        Ui.rrect(g, x + 4f, y + 3.1f, 4f, 1.6f, 0.8f, bg);
        Ui.rrect(g, x + 4f, y + 7.3f, 4f, 1.6f, 0.8f, bg);
    }

    static void chart(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.line(g, x + 1f, y + 10.5f, x + 11f, y + 10.5f, 1.2f, c);
        Ui.line(g, x + 1.5f, y + 8f, x + 4.5f, y + 4.5f, 1.3f, c);
        Ui.line(g, x + 4.5f, y + 4.5f, x + 7.2f, y + 7f, 1.3f, c);
        Ui.line(g, x + 7.2f, y + 7f, x + 10.8f, y + 1.8f, 1.3f, c);
    }

    static void calc(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x + 1.5f, y + 0.5f, 9f, 11f, 2f, c);
        Ui.rrect(g, x + 3f, y + 2f, 6f, 2.6f, 0.8f, bg);
        for (int r = 0; r < 2; r++) {
            for (int q = 0; q < 3; q++) {
                Ui.circle(g, x + 3.8f + q * 2.2f, y + 6.6f + r * 2.4f, 0.75f, bg);
            }
        }
    }

    static void cube(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.line(g, x + 6f, y + 0.8f, x + 11f, y + 3.4f, 1.2f, c);
        Ui.line(g, x + 11f, y + 3.4f, x + 11f, y + 8.6f, 1.2f, c);
        Ui.line(g, x + 11f, y + 8.6f, x + 6f, y + 11.2f, 1.2f, c);
        Ui.line(g, x + 6f, y + 11.2f, x + 1f, y + 8.6f, 1.2f, c);
        Ui.line(g, x + 1f, y + 8.6f, x + 1f, y + 3.4f, 1.2f, c);
        Ui.line(g, x + 1f, y + 3.4f, x + 6f, y + 0.8f, 1.2f, c);
        Ui.line(g, x + 1f, y + 3.4f, x + 6f, y + 6f, 1.1f, c);
        Ui.line(g, x + 11f, y + 3.4f, x + 6f, y + 6f, 1.1f, c);
        Ui.line(g, x + 6f, y + 6f, x + 6f, y + 11.2f, 1.1f, c);
    }

    static void swords(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.line(g, x + 1.5f, y + 1.5f, x + 10f, y + 10f, 1.4f, c);
        Ui.line(g, x + 10.5f, y + 1.5f, x + 2f, y + 10f, 1.4f, c);
        Ui.line(g, x + 7.2f, y + 8.2f, x + 9.2f, y + 6.4f, 1.1f, c);
        Ui.line(g, x + 4.8f, y + 8.2f, x + 2.8f, y + 6.4f, 1.1f, c);
    }

    static void layout(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x + 0.5f, y + 0.8f, 11f, 3.4f, 1.2f, c);
        Ui.rrect(g, x + 0.5f, y + 5.4f, 4.6f, 5.8f, 1.2f, c);
        Ui.rrect(g, x + 6.5f, y + 5.4f, 5f, 5.8f, 1.2f, c);
    }

    static void pencil(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.line(g, x + 2f, y + 10f, x + 9.5f, y + 2.5f, 2.2f, c);
        Ui.line(g, x + 1.4f, y + 10.6f, x + 2.4f, y + 8.6f, 1.2f, c);
    }

    static void trash(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.rrect(g, x + 2.2f, y + 3.6f, 7.6f, 7.8f, 1.6f, c);
        Ui.rrect(g, x + 1f, y + 2f, 10f, 1.4f, 0.7f, c);
        Ui.rrect(g, x + 4.4f, y + 0.6f, 3.2f, 1.6f, 0.7f, c);
        Ui.line(g, x + 4.6f, y + 5.2f, x + 4.6f, y + 9.6f, 0.9f, bg);
        Ui.line(g, x + 7.4f, y + 5.2f, x + 7.4f, y + 9.6f, 0.9f, bg);
    }

    static void navigate(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.line(g, x + 1.5f, y + 5.4f, x + 10.6f, y + 1.4f, 1.5f, c);
        Ui.line(g, x + 10.6f, y + 1.4f, x + 6.6f, y + 10.5f, 1.5f, c);
        Ui.line(g, x + 1.5f, y + 5.4f, x + 5.6f, y + 6.4f, 1.3f, c);
        Ui.line(g, x + 5.6f, y + 6.4f, x + 6.6f, y + 10.5f, 1.3f, c);
    }

    static void star(GuiGraphicsExtractor g, int x, int y, int c, int bg) {
        Ui.sparkle(g, x + 6f, y + 6f, 5.6f, c);
    }

    /** Little grass block for the version badge. */
    static void grass(GuiGraphicsExtractor g, int x, int y, float alpha) {
        Ui.rrect(g, x, y, 12, 12, 2, Ui.argb(0x7A4E2A, alpha));
        Ui.rrect(g, x, y, 12, 4.4f, 2, Ui.argb(0x5DB04B, alpha));
        g.fill(x, y + 2, x + 12, y + 4, Ui.argb(0x5DB04B, alpha));
    }
}
