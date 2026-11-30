package com.fracker.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Map;

/** Small drawing helpers: colors, rounded rectangles, pixel logo. */
final class Ui {
    static final int BG = 0x202127, BG2 = 0x292B33, PANEL = 0x30323B, TEXT = 0xF2F2F5, TEXT2 = 0xA5A7B3,
            PURPLE = 0x8875F5, GREEN = 0x4CC38A, RED = 0xD0646E, GOLD = 0xE8C15A;

    private static final Map<Character, String[]> GLYPHS = Map.of(
            'F', new String[]{"#####", "#....", "#....", "####.", "#....", "#....", "#...."},
            'R', new String[]{"####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"},
            'A', new String[]{".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"},
            'C', new String[]{".####", "#....", "#....", "#....", "#....", "#....", ".####"},
            'K', new String[]{"#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"},
            'E', new String[]{"#####", "#....", "#....", "####.", "#....", "#....", "#####"});

    private Ui() {}

    static int argb(int rgb, float a) {
        int al = Math.max(0, Math.min(255, (int) (a * 255f)));
        return (al << 24) | (rgb & 0xFFFFFF);
    }

    static int lerp(int c1, int c2, float t) {
        int r = (int) (((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
        int g = (int) (((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
        int b = (int) ((c1 & 255) * (1 - t) + (c2 & 255) * t);
        return (r << 16) | (g << 8) | b;
    }

    static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Filled rectangle with rounded corners. color is ARGB. */
    static void rrect(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }

    /** Vertical gradient built from thin bands. */
    static void gradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int top, int bottom, float alpha) {
        int bands = Math.max(1, Math.min(h, 48));
        for (int i = 0; i < bands; i++) {
            int y1 = y + h * i / bands;
            int y2 = y + h * (i + 1) / bands;
            g.fill(x, y1, x + w, y2, argb(lerp(top, bottom, i / (float) bands), alpha));
        }
    }

    /**
     * "FRACKER" in big slanted pixel letters, with a soft purple glow and a sparkle.
     * Width is about 41 * scale (plus the slant).
     */
    static void logo(GuiGraphicsExtractor g, int centerX, int y, int scale, float alpha) {
        String word = "FRACKER";
        int total = 41 * scale;
        int slant = Math.max(1, scale / 4);          // pixels of lean per row
        int startX = centerX - total / 2 - 3 * slant;
        for (int pass = 0; pass < 2; pass++) {
            int off = pass == 0 ? Math.max(1, scale / 2) : 0;
            for (int li = 0; li < word.length(); li++) {
                String[] rows = GLYPHS.get(word.charAt(li));
                int lx = startX + li * 6 * scale;
                for (int r = 0; r < 7; r++) {
                    int lean = (6 - r) * slant;
                    for (int c = 0; c < 5; c++) {
                        if (rows[r].charAt(c) != '#') continue;
                        int color = pass == 0 ? argb(PURPLE, 0.35f * alpha)
                                : argb(lerp(0xFFFFFF, 0xA9A6C4, r / 6f), alpha);
                        int x1 = lx + c * scale + off + lean;
                        int y1 = y + r * scale + off;
                        g.fill(x1, y1, x1 + scale, y1 + scale, color);
                    }
                }
            }
        }
        // sparkle to the right of the word
        int rad = Math.max(4, scale * 2);
        int sx = startX + total + 6 * slant + rad;
        int sy = y + 2 * scale;
        for (int r = -rad; r <= rad; r++) {
            int w = (rad - Math.abs(r)) * (rad - Math.abs(r)) / rad;
            g.fill(sx - w, sy + r, sx + w + 1, sy + r + 1, argb(0xB9B6D3, alpha));
        }
        // thin underline swoosh
        rrect(g, centerX - total / 3, y + 8 * scale + 3, total * 2 / 3, Math.max(2, scale / 3), 1, argb(PURPLE, 0.8f * alpha));
    }
}
