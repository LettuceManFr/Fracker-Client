package com.fracker.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** The Fracker main menu (replaces the vanilla title screen). */
public class FrackerTitleScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final long opened = System.currentTimeMillis();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Float> hover = new HashMap<>();
    private final String splash;

    public FrackerTitleScreen() {
        super(Component.literal("Fracker"));
        List<String> s = Settings.d.splashes;
        this.splash = s == null || s.isEmpty() ? "" : s.get(new Random().nextInt(s.size()));
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (Ui.in(event.x(), event.y(), h.x(), h.y(), h.w(), h.h())) {
                    h.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Fade-in (0..1). */
    private float anim() {
        return Ui.ease((System.currentTimeMillis() - opened) / 650f);
    }

    /** Smooth hover amount (0..1) that glides toward the target. */
    private float glide(String key, boolean on) {
        float cur = hover.getOrDefault(key, 0f);
        cur += ((on ? 1f : 0f) - cur) * 0.22f;
        hover.put(key, cur);
        return cur;
    }

    private void txt(GuiGraphicsExtractor g, String s, int x, int y, int rgb) {
        g.text(this.font, s, x, y, Ui.argb(rgb, anim()), false);
    }

    /** Opens a link in the default browser (plain Java, so it does not depend on Minecraft internals). */
    private static void openUrl(String url) {
        if (url.chars().anyMatch(Character::isWhitespace)) return;
        try {
            String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
            ProcessBuilder pb;
            if (os.contains("win")) pb = new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url);
            else if (os.contains("mac")) pb = new ProcessBuilder("open", url);
            else pb = new ProcessBuilder("xdg-open", url);
            pb.start();
        } catch (Exception e) {
            FrackerClient.LOGGER.warn("Could not open link: {}", url);
        }
    }

    /** Rounded pill button. The icon + label are centered together as one group. */
    private void pill(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label,
                      Icons.Icon icon, boolean primary, Runnable r) {
        float a = anim();
        float hv = glide(label, Ui.in(mx, my, x, y, w, h));
        int base = primary ? Ui.lerp(0x575A68, 0x666977, hv) : Ui.lerp(0x2D2F38, 0x3A3D48, hv);
        Ui.shadow(g, x, y, w, h, h / 2f, 3f, 0.5f * a);
        Ui.rrect(g, x - 0.5f, y - 0.5f, w + 1, h + 1, (h + 1) / 2f, Ui.argb(0xFFFFFF, (primary ? 0.17f : 0.07f + 0.05f * hv) * a));
        Ui.rrect(g, x, y, w, h, h / 2f, Ui.argb(base, 0.97f * a));
        if (primary) Ui.rrect(g, x + h / 2f, y + 0.5f, w - h, 0.5f, 0.25f, Ui.argb(0xFFFFFF, 0.16f * a));
        int fg = Ui.lerp(primary ? 0xE9E9F0 : 0xB4B6C2, 0xFFFFFF, hv);
        int textW = this.font.width(label);
        int groupW = Icons.SIZE + 8 + textW;
        int gx = x + (w - groupW) / 2;
        icon.draw(g, gx, y + (h - Icons.SIZE) / 2, Ui.argb(fg, a), Ui.argb(base, a));
        txt(g, label, gx + Icons.SIZE + 8, y + (h - 8) / 2 + 1, fg);
        hits.add(new Hit(x, y, w, h, r));
    }

    /** Small rounded square icon button (corners). */
    private void iconBtn(GuiGraphicsExtractor g, int mx, int my, int x, int y, int size, String key, Icons.Icon icon, Runnable r) {
        float a = anim();
        float hv = glide(key, Ui.in(mx, my, x, y, size, size));
        int base = Ui.lerp(0x2D2F38, 0x3A3D48, hv);
        Ui.rrect(g, x - 0.5f, y - 0.5f, size + 1, size + 1, 8, Ui.argb(0xFFFFFF, (0.07f + 0.05f * hv) * a));
        Ui.rrect(g, x, y, size, size, 7.5f, Ui.argb(base, 0.96f * a));
        icon.draw(g, x + (size - Icons.SIZE) / 2, y + (size - Icons.SIZE) / 2, Ui.argb(Ui.lerp(0xB4B6C2, 0xFFFFFF, hv), a), Ui.argb(base, a));
        hits.add(new Hit(x, y, size, size, r));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        hits.clear();
        float a = anim();

        Theme.background(g, this.width, this.height);

        // top-left card: mark, name, version, status, tagline
        Ui.shadow(g, 6, 6, 112, 84, 12, 6f, 0.5f * a);
        Ui.panel(g, 6, 6, 112, 84, 12, Ui.argb(0x2A2C34, 0.92f * a), Ui.argb(0xFFFFFF, 0.05f * a), 0.5f);
        Ui.rrect(g, 14, 14, 20, 20, 6.5f, Ui.argb(Ui.PURPLE, a));
        Ui.rrect(g, 14, 14, 20, 10, 6.5f, Ui.argb(0xFFFFFF, 0.10f * a));
        g.pose().pushMatrix();
        g.pose().translate(24f, 18.5f);
        g.pose().scale(1.15f, 1.15f);
        String f = "F";
        g.text(this.font, f, -this.font.width(f) / 2, 0, Ui.argb(0xFFFFFF, a), false);
        g.pose().popMatrix();
        txt(g, "Fracker", 40, 15, Ui.TEXT);
        txt(g, "v0.3.0", 40, 26, Ui.TEXT2);
        Ui.rrect(g, 14, 40, 96, 0.5f, 0.25f, Ui.argb(0xFFFFFF, 0.10f * a));
        Ui.circle(g, 17f, 50f, 3.2f, Ui.argb(Ui.GREEN, a));
        txt(g, "Ready", 25, 46, Ui.TEXT);
        Ui.rrect(g, 14, 59, 96, 0.5f, 0.25f, Ui.argb(0xFFFFFF, 0.10f * a));
        txt(g, "play better.", 14, 64, Ui.TEXT2);
        txt(g, "with fracker.", 14, 74, Ui.TEXT2);

        // top-right: Unseen SMP Discord + close
        int m = 8;
        int bs = 24;
        iconBtn(g, mx, my, this.width - m - bs, m, bs, "close", Icons::close, () -> this.minecraft.stop());
        Ui.rrect(g, this.width - m - bs - 7.5f, m + 4, 0.5f, bs - 8, 0.25f, Ui.argb(0xFFFFFF, 0.14f * a));
        iconBtn(g, mx, my, this.width - m - bs - 14 - bs, m, bs, "discord", Icons::discord, () -> {
            String url = Settings.d.UNSEEN_SMP_DISCORD_URL;
            if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
                openUrl(url.trim());
            } else {
                FrackerClient.LOGGER.warn("Set UNSEEN_SMP_DISCORD_URL in config/fracker/settings.json (or the Settings tab)");
            }
        });

        // logo + splash
        float wmScale = Math.max(1.6f, Math.min(5.5f, (this.width - 250) / 62f));
        int btnH = 22;
        int gap = 6;
        int logoH = (int) (wmScale * 10);
        int blockH = logoH + 34 + 4 * (btnH + gap);
        int y0 = Math.max(14, (this.height - blockH) / 2 - 4);
        Ui.wordmark(g, this.font, "Fracker", this.width / 2f, y0, wmScale, a);
        Ui.sparkle(g, this.width / 2f + Ui.wordmarkWidth(this.font, "Fracker", wmScale) / 2f + 9f, y0 + logoH * 0.30f, 6f, Ui.argb(0xB9B6D3, a));
        int sy = y0 + logoH + 6;
        if (!splash.isEmpty()) {
            int sw = this.font.width(splash);
            g.text(this.font, splash, this.width / 2 - sw / 2, sy, Ui.argb(Ui.PURPLE, a), false);
        }

        // menu buttons
        int bw = Math.min(176, this.width - 60);
        int bx = (this.width - bw) / 2;
        int by = sy + 20;
        pill(g, mx, my, bx, by, bw, btnH, "Singleplayer", Icons::play, true,
                () -> this.minecraft.gui.setScreen(new SelectWorldScreen(this)));
        pill(g, mx, my, bx, by + (btnH + gap), bw, btnH, "Multiplayer", Icons::people, false,
                () -> this.minecraft.gui.setScreen(new JoinMultiplayerScreen(this)));
        pill(g, mx, my, bx, by + 2 * (btnH + gap), bw, btnH, "Options...", Icons::gear, false,
                () -> this.minecraft.gui.setScreen(new OptionsScreen(this, this.minecraft.options, false)));
        pill(g, mx, my, bx, by + 3 * (btnH + gap), bw, btnH, "Quit Game", Icons::quit, false,
                () -> this.minecraft.stop());

        // bottom-left: Minecraft version badge
        Ui.panel(g, 8, this.height - 30, 100, 22, 9, Ui.argb(0x2A2C34, 0.92f * a), Ui.argb(0xFFFFFF, 0.05f * a), 0.5f);
        Icons.grass(g, 15, this.height - 25, a);
        txt(g, "Minecraft 26.2", 33, this.height - 23, Ui.TEXT2);

        // bottom-right: Fracker Settings + Price Book
        int by2 = this.height - m - bs;
        iconBtn(g, mx, my, this.width - m - bs, by2, bs, "price", Icons::bars, () -> this.minecraft.gui.setScreen(new FrackerScreen(1, this)));
        Ui.rrect(g, this.width - m - bs - 7.5f, by2 + 4, 0.5f, bs - 8, 0.25f, Ui.argb(0xFFFFFF, 0.14f * a));
        iconBtn(g, mx, my, this.width - m - bs - 14 - bs, by2, bs, "settings", Icons::sun, () -> this.minecraft.gui.setScreen(new FrackerScreen(7, this)));
    }
}
