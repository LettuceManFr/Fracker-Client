package com.fracker.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Smooth drawing helpers.
 *
 * Everything here is drawn in real screen pixels instead of chunky GUI pixels, and shape edges are
 * anti-aliased, so rounded corners, circles and lines look smooth at any GUI scale.
 * Coordinates are still given in normal GUI units, so the rest of the client does not change.
 */
final class Ui {
    private static final float[][] AURORA_BLOBS = {
            {0.28f, 0.22f, 0.46f, 0x8875F5, 0.085f, 0.11f, 0.13f},
            {0.74f, 0.70f, 0.40f, 0x4D7BFF, 0.060f, 0.09f, 0.10f},
            {0.60f, 0.15f, 0.30f, 0xC06BFF, 0.050f, 0.13f, 0.08f}
    };
    static final int BG = 0x202127, BG2 = 0x292B33, PANEL = 0x30323B, TEXT = 0xF2F2F5, TEXT2 = 0xA5A7B3,
            PURPLE = 0x8875F5, GREEN = 0x4CC38A, RED = 0xD0646E, GOLD = 0xE8C15A;

    /** Extra scale the HUD applies around its elements (so shapes stay sharp when an element is resized). */
    static float hudScale = 1f;

    private Ui() {}

    // ------------------------------------------------------------ colors / math

    static int argb(int rgb, float a) {
        int al = Math.max(0, Math.min(255, (int) (a * 255f)));
        return (al << 24) | (rgb & 0xFFFFFF);
    }

    static int lerp(int c1, int c2, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) (((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
        int g = (int) (((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
        int b = (int) ((c1 & 255) * (1 - t) + (c2 & 255) * t);
        return (r << 16) | (g << 8) | b;
    }

    static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    // ------------------------------------------------------------ pixel grid

    /** Real screen pixels per drawing unit. */
    private static float k(GuiGraphicsExtractor g) {
        float gs = 2f;
        try {
            int gw = g.guiWidth();
            if (gw > 0) gs = (float) Minecraft.getInstance().getWindow().getWidth() / gw;
        } catch (RuntimeException ignored) {
            // fall back to 2x
        }
        return Math.max(1f, gs * hudScale);
    }

    private static void push(GuiGraphicsExtractor g, float k) {
        g.pose().pushMatrix();
        g.pose().scale(1f / k, 1f / k);
    }

    private static void pop(GuiGraphicsExtractor g) {
        g.pose().popMatrix();
    }

    private static int withAlpha(int color, double f) {
        int a = (int) Math.round((color >>> 24) * Math.max(0, Math.min(1, f)));
        return (a << 24) | (color & 0xFFFFFF);
    }

    // ------------------------------------------------------------ shapes

    /** Filled rectangle with smooth rounded corners. color is ARGB. */
    static void rrect(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color) {
        if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
        float k = k(g);
        int X = Math.round(x * k), Y = Math.round(y * k);
        int W = Math.max(1, Math.round(w * k)), H = Math.max(1, Math.round(h * k));
        int R = Math.round(Math.min(r * k, Math.min(W, H) / 2f));
        if (fast) R = Math.min(R, fastCorner);
        push(g, k);
        shape(g, X, Y, W, H, R, color);
        pop(g);
    }

    private static void shape(GuiGraphicsExtractor g, int X, int Y, int W, int H, int R, int color) {
        if (R <= 0) {
            g.fill(X, Y, X + W, Y + H, color);
            return;
        }
        g.fill(X, Y + R, X + W, Y + H - R, color);
        if (fast) {
            // cheap corners: two fills per row, no anti-aliasing
            for (int i = 0; i < R; i++) {
                double dy = R - i - 0.5;
                int inset = R - (int) Math.round(Math.sqrt(Math.max(0, (double) R * R - dy * dy)));
                g.fill(X + inset, Y + i, X + W - inset, Y + i + 1, color);
                g.fill(X + inset, Y + H - 1 - i, X + W - inset, Y + H - i, color);
            }
            return;
        }
        for (int i = 0; i < R; i++) {
            double dy = R - i - 0.5;
            double xo = R - Math.sqrt(Math.max(0, (double) R * R - dy * dy));
            int c0 = (int) xo;
            int edge = withAlpha(color, c0 + 1 - xo);
            int xl = X + c0;
            int xr = X + W - c0;
            int ya = Y + i;
            int yb = Y + H - 1 - i;
            g.fill(xl, ya, xl + 1, ya + 1, edge);
            g.fill(xr - 1, ya, xr, ya + 1, edge);
            g.fill(xl, yb, xl + 1, yb + 1, edge);
            g.fill(xr - 1, yb, xr, yb + 1, edge);
            if (xr - 1 > xl + 1) {
                g.fill(xl + 1, ya, xr - 1, ya + 1, color);
                g.fill(xl + 1, yb, xr - 1, yb + 1, color);
            }
        }
    }

    /** Very large soft shapes (background swooshes): cheap, not anti-aliased, meant for faint colors. */
    static void blob(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color) {
        blob(g, x, y, w, h, r, color, 36);
    }

    static void blob(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int color, int steps) {
        if ((color >>> 24) == 0 || w <= 0 || h <= 0) return;
        float k = k(g);
        int X = Math.round(x * k), Y = Math.round(y * k);
        int W = Math.max(1, Math.round(w * k)), H = Math.max(1, Math.round(h * k));
        int R = Math.round(Math.min(r * k, Math.min(W, H) / 2f));
        push(g, k);
        g.fill(X, Y + R, X + W, Y + H - R, color);
        int n = Math.max(4, Math.min(steps, R / 3));
        for (int j = 0; j < n; j++) {
            double t0 = Math.PI / 2 * j / n, t1 = Math.PI / 2 * (j + 1) / n, tm = (t0 + t1) / 2;
            int y0 = (int) Math.round(R * (1 - Math.cos(t0)));
            int y1 = (int) Math.round(R * (1 - Math.cos(t1)));
            if (y1 <= y0) continue;
            int inset = (int) Math.round(R * (1 - Math.sin(tm)));
            g.fill(X + inset, Y + y0, X + W - inset, Y + y1, color);
            g.fill(X + inset, Y + H - y1, X + W - inset, Y + H - y0, color);
        }
        pop(g);
    }

    /** Rounded rectangle with a thin border (borderWidth in GUI units, 0.5 = one pixel at 2x). */
    static void panel(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, int fill, int border, float bw) {
        if ((border >>> 24) != 0) rrect(g, x, y, w, h, r, border);
        rrect(g, x + bw, y + bw, w - 2 * bw, h - 2 * bw, Math.max(0, r - bw), fill);
    }

    static void circle(GuiGraphicsExtractor g, float cx, float cy, float rad, int color) {
        rrect(g, cx - rad, cy - rad, rad * 2, rad * 2, rad, color);
    }

    /** Soft drop shadow made of a few translucent layers. */
    static void shadow(GuiGraphicsExtractor g, float x, float y, float w, float h, float r, float spread, float alpha) {
        if (fast || !Settings.d.uiShadows) return;
        // drawn with the cheap corner path (shadows are blurry anyway)
        int prevCorner = fastCorner;
        fast = true;
        fastCorner = 10;
        try {
            for (int i = 4; i >= 1; i--) {
                float e = spread * i / 4f;
                rrect(g, x - e, y - e + spread * 0.35f, w + 2 * e, h + 2 * e, r + e, argb(0x000000, alpha * 0.26f / i));
            }
        } finally {
            fast = false;
            fastCorner = prevCorner;
        }
    }

    /** Vertical gradient. */
    static void gradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int top, int bottom, float alpha) {
        int bands = Math.max(1, Math.min(h, 56));
        for (int i = 0; i < bands; i++) {
            int y1 = y + h * i / bands;
            int y2 = y + h * (i + 1) / bands;
            g.fill(x, y1, x + w, y2, argb(lerp(top, bottom, i / (float) bands), alpha));
        }
    }

    /** Smooth line with round-ish ends, thickness in GUI units. */
    static void line(GuiGraphicsExtractor g, float x1, float y1, float x2, float y2, float thick, int color) {
        float k = k(g);
        float ax = x1 * k, ay = y1 * k, bx = x2 * k, by = y2 * k, t = Math.max(1f, thick * k);
        float dx = bx - ax, dy = by - ay;
        push(g, k);
        if (Math.abs(dx) >= Math.abs(dy)) {
            float slope = dx == 0 ? 0 : dy / dx;
            float tv = t * (float) Math.sqrt(1 + slope * slope);
            int c0 = (int) Math.floor(Math.min(ax, bx)), c1 = (int) Math.ceil(Math.max(ax, bx));
            for (int c = c0; c < c1; c++) {
                float yc = ay + slope * (c + 0.5f - ax);
                span(g, c, yc - tv / 2, yc + tv / 2, true, color);
            }
        } else {
            float slope = dy == 0 ? 0 : dx / dy;
            float tv = t * (float) Math.sqrt(1 + slope * slope);
            int r0 = (int) Math.floor(Math.min(ay, by)), r1 = (int) Math.ceil(Math.max(ay, by));
            for (int r = r0; r < r1; r++) {
                float xc = ax + slope * (r + 0.5f - ay);
                span(g, r, xc - tv / 2, xc + tv / 2, false, color);
            }
        }
        pop(g);
    }

    /** One device-pixel column (vertical=true) or row of a line, with soft ends. */
    private static void span(GuiGraphicsExtractor g, int fixed, float from, float to, boolean vertical, int color) {
        int ia = (int) Math.floor(from), ib = (int) Math.floor(to);
        if (ia == ib) {
            put(g, fixed, ia, vertical, withAlpha(color, to - from));
            return;
        }
        put(g, fixed, ia, vertical, withAlpha(color, ia + 1 - from));
        if (ib > ia + 1) {
            if (vertical) g.fill(fixed, ia + 1, fixed + 1, ib, color);
            else g.fill(ia + 1, fixed, ib, fixed + 1, color);
        }
        put(g, fixed, ib, vertical, withAlpha(color, to - ib));
    }

    private static void put(GuiGraphicsExtractor g, int fixed, int moving, boolean vertical, int color) {
        if ((color >>> 24) == 0) return;
        if (vertical) g.fill(fixed, moving, fixed + 1, moving + 1, color);
        else g.fill(moving, fixed, moving + 1, fixed + 1, color);
    }

    /** Triangle pointing right (used for the play icon). */
    static void triangleRight(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
        float k = k(g);
        int X = Math.round(x * k), Y = Math.round(y * k);
        int W = Math.max(2, Math.round(w * k)), H = Math.max(2, Math.round(h * k));
        push(g, k);
        for (int r = 0; r < H; r++) {
            double t = 1.0 - Math.abs((r + 0.5) - H / 2.0) / (H / 2.0);
            double len = W * t;
            int full = (int) len;
            if (full > 0) g.fill(X, Y + r, X + full, Y + r + 1, color);
            put(g, Y + r, X + full, false, withAlpha(color, len - full));
        }
        pop(g);
    }

    /** Triangle pointing down (used for the map pin). */
    static void triangleDown(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
        float k = k(g);
        int X = Math.round(x * k), Y = Math.round(y * k);
        int W = Math.max(2, Math.round(w * k)), H = Math.max(2, Math.round(h * k));
        push(g, k);
        for (int r = 0; r < H; r++) {
            double len = W * (1.0 - (r + 0.5) / H);
            double left = X + (W - len) / 2.0;
            int ix = (int) Math.ceil(left);
            int full = (int) Math.floor(len - (ix - left));
            if (full > 0) g.fill(ix, Y + r, ix + full, Y + r + 1, color);
            put(g, Y + r, ix - 1, false, withAlpha(color, ix - left));
        }
        pop(g);
    }

    /** Four-point sparkle. */
    static void sparkle(GuiGraphicsExtractor g, float cx, float cy, float rad, int color) {
        float k = k(g);
        int CX = Math.round(cx * k), CY = Math.round(cy * k);
        int R = Math.max(3, Math.round(rad * k));
        push(g, k);
        for (int r = -R; r < R; r++) {
            double f = 1.0 - Math.abs(r + 0.5) / R;
            double half = R * f * f;
            int full = (int) half;
            g.fill(CX - full, CY + r, CX + full, CY + r + 1, color);
            int edge = withAlpha(color, half - full);
            put(g, CY + r, CX - full - 1, false, edge);
            put(g, CY + r, CX + full, false, edge);
        }
        pop(g);
    }


    // ------------------------------------------------------------ quality / timing / animation helpers

    /** Cheap shapes (no anti-aliasing, tiny corners). The HUD uses this so it costs almost nothing per frame. */
    static boolean fast;
    private static int fastCorner = 3;

    /** Seconds since the previous menu frame (so animations run at the same speed at any FPS). */
    static float dt = 0.016f;
    private static long lastNs;
    private static final long T0 = System.nanoTime();

    static float time() {
        return (System.nanoTime() - T0) / 1_000_000_000f;
    }

    /** Call once at the start of every menu frame. */
    static void frame() {
        long now = System.nanoTime();
        dt = lastNs == 0 ? 0.016f : Math.min(0.05f, (now - lastNs) / 1_000_000_000f);
        lastNs = now;
        fast = !Settings.d.smoothShapes;
    }

    /** Moves cur toward target smoothly; speed is "per second" (higher = snappier). */
    static float approach(float cur, float target, float speed) {
        if (!Settings.d.animations) return target;
        return cur + (target - cur) * (1f - (float) Math.exp(-speed * dt));
    }

    /** Small spring for bouncy effects. state = {position, velocity}. */
    static float spring(float[] state, float target, float stiffness, float damping) {
        if (!Settings.d.animations) {
            state[0] = target;
            state[1] = 0f;
            return target;
        }
        int steps = Math.max(1, Math.min(6, (int) Math.ceil(dt / 0.008f)));
        float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            float acc = (target - state[0]) * stiffness - state[1] * damping;
            state[1] += acc * h;
            state[0] += state[1] * h;
        }
        return state[0];
    }

    /** Real screen pixels per GUI unit (for code that draws its own pixel-exact things). */
    static float pixelScale(GuiGraphicsExtractor g) {
        return k(g);
    }

    static void beginPixels(GuiGraphicsExtractor g, float k) {
        push(g, k);
    }

    static void endPixels(GuiGraphicsExtractor g) {
        pop(g);
    }

    private static int gc(int light, int dark, float t, float alpha) {
        return argb(lerp(light, dark, t), alpha);
    }

    /**
     * Rounded panel filled with a diagonal gradient (light at the top-left, dark at the bottom-right)
     * and a thin border. Built from a small grid of fills, so it stays cheap.
     */
    static void gradPanel(GuiGraphicsExtractor g, float x, float y, float w, float h, float r,
                          int light, int dark, float alpha, int border, float bw) {
        if (alpha <= 0f) return;
        if ((border >>> 24) != 0) rrect(g, x, y, w, h, r, border);
        x += bw;
        y += bw;
        w -= 2 * bw;
        h -= 2 * bw;
        r = Math.max(0f, r - bw);
        if (w <= 0 || h <= 0) return;
        float k = k(g);
        int X = Math.round(x * k), Y = Math.round(y * k);
        int W = Math.max(1, Math.round(w * k)), H = Math.max(1, Math.round(h * k));
        int R = Math.round(Math.min(r * k, Math.min(W, H) / 2f));
        if (fast) R = Math.min(R, 3);
        int colW = Math.max(1, (int) (22 * k));
        int cols = Math.max(1, Math.min(8, W / colW));
        int bodyH = H - 2 * R;
        int bands = Math.max(1, Math.min(30, bodyH / Math.max(2, (int) (3 * k))));
        if (fast) {
            bands = Math.max(1, Math.min(4, bands));
            cols = 1;
        }
        push(g, k);
        if (bodyH > 0) {
            for (int b = 0; b < bands; b++) {
                int y1 = Y + R + bodyH * b / bands;
                int y2 = Y + R + bodyH * (b + 1) / bands;
                float ty = ((y1 + y2) / 2f - Y) / H;
                for (int c = 0; c < cols; c++) {
                    int x1 = X + W * c / cols;
                    int x2 = X + W * (c + 1) / cols;
                    float tx = ((x1 + x2) / 2f - X) / W;
                    g.fill(x1, y1, x2, y2, gc(light, dark, 0.7f * ty + 0.3f * tx, alpha));
                }
            }
        }
        for (int i = 0; i < R; i++) {
            double dy = R - i - 0.5;
            int inset = R - (int) Math.round(Math.sqrt(Math.max(0, (double) R * R - dy * dy)));
            int xl = X + inset, xr = X + W - inset, xm = (xl + xr) / 2;
            int ya = Y + i, yb = Y + H - 1 - i;
            float ta = (i + 0.5f) / H, tb = (H - 1 - i + 0.5f) / H;
            g.fill(xl, ya, xm, ya + 1, gc(light, dark, 0.7f * ta + 0.3f * (((xl + xm) / 2f - X) / W), alpha));
            g.fill(xm, ya, xr, ya + 1, gc(light, dark, 0.7f * ta + 0.3f * (((xm + xr) / 2f - X) / W), alpha));
            g.fill(xl, yb, xm, yb + 1, gc(light, dark, 0.7f * tb + 0.3f * (((xl + xm) / 2f - X) / W), alpha));
            g.fill(xm, yb, xr, yb + 1, gc(light, dark, 0.7f * tb + 0.3f * (((xm + xr) / 2f - X) / W), alpha));
        }
        pop(g);
    }

    /** Soft light band sweeping across a pill (phase 0..1). Stays clear of the rounded ends. */
    static void sheen(GuiGraphicsExtractor g, float x, float y, float w, float h, float phase, float alpha) {
        float inset = h * 0.5f;
        float ax = x + inset, bx = x + w - inset;
        if (bx - ax < 8) return;
        float bw = (bx - ax) * 0.38f;
        float start = ax - bw + ((bx - ax) + bw) * phase;
        int n = 6;
        for (int i = 0; i < n; i++) {
            float t = (i + 0.5f) / n;
            float prof = 1f - Math.abs(t * 2f - 1f);
            float x1 = Math.max(start + bw * i / n, ax);
            float x2 = Math.min(start + bw * (i + 1) / n, bx);
            if (x2 <= x1) continue;
            g.fill(Math.round(x1), Math.round(y + 1), Math.round(x2), Math.round(y + h - 1), argb(0xFFFFFF, alpha * prof));
        }
    }

    /** Drifting soft color glows used behind the menus (cheap: a few big translucent blobs). */
    static void aurora(GuiGraphicsExtractor g, float x, float y, float w, float h, float alpha, float radScale, float parX, float parY) {
        if (!Settings.d.smoothShapes) return; // max-FPS mode: skip the glow
        float t = Settings.d.animations ? time() : 0f;
        float m = Math.min(w, h);
        for (int i = 0; i < AURORA_BLOBS.length; i++) {
            float[] b = AURORA_BLOBS[i];
            float rad = m * b[2] * radScale;
            float cx = x + w * (b[0] + 0.10f * (float) Math.sin(t * b[5] * 6.28f + i * 2f)) + parX * (i + 1) * 2f;
            float cy = y + h * (b[1] + 0.10f * (float) Math.cos(t * b[6] * 6.28f + i)) + parY * (i + 1) * 2f;
            // keep every glow fully inside the area so it never spills past rounded edges
            cx = Math.max(x + rad, Math.min(x + w - rad, cx));
            cy = Math.max(y + rad, Math.min(y + h - rad, cy));
            int rgb = (int) b[3];
            for (int layer = 0; layer < 2; layer++) {
                float rr = rad * (1f - layer * 0.34f);
                blob(g, cx - rr, cy - rr, rr * 2f, rr * 2f, rr, argb(rgb, b[4] * alpha * (0.55f + layer * 0.55f)), 18);
            }
        }
    }

    // ------------------------------------------------------------ text

    /** Big bold-italic wordmark with a soft glow. Anchored at its horizontal center. */
    static void wordmark(GuiGraphicsExtractor g, Font font, String s, float cx, float y, float scale, float alpha) {
        Component c = Component.literal(s).withStyle(ChatFormatting.BOLD, ChatFormatting.ITALIC);
        int w = font.width(c.getVisualOrderText());
        for (int pass = 0; pass < 2; pass++) {
            float off = pass == 0 ? Math.max(1f, scale * 0.45f) : 0f;   // soft purple shadow first, white text on top
            g.pose().pushMatrix();
            g.pose().translate(cx + off, y + off);
            g.pose().scale(scale, scale);
            g.text(font, c, -w / 2, 0, pass == 0 ? argb(PURPLE, 0.35f * alpha) : argb(0xF4F3FA, alpha), false);
            g.pose().popMatrix();
        }
        // shimmer: a bright band sweeps across the letters every few seconds
        if (Settings.d.animations) {
            float ph = (time() % 5f) / 5f;
            if (ph < 0.55f) {
                float u = ph / 0.55f;
                float bw = Math.max(6f, w * scale * 0.16f);
                float bx = cx - w * scale / 2f - bw + (w * scale + 2 * bw) * u;
                g.enableScissor(Math.round(bx), Math.round(y - 2), Math.round(bx + bw), Math.round(y + 12 * scale));
                g.pose().pushMatrix();
                g.pose().translate(cx, y);
                g.pose().scale(scale, scale);
                g.text(font, c, -w / 2, 0, argb(0xFFFFFF, alpha), false);
                g.pose().popMatrix();
                g.disableScissor();
            }
        }
    }

    static int wordmarkWidth(Font font, String s, float scale) {
        Component c = Component.literal(s).withStyle(ChatFormatting.BOLD, ChatFormatting.ITALIC);
        return (int) (font.width(c.getVisualOrderText()) * scale);
    }
}
