package com.fracker.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The Fracker main menu (replaces the vanilla title screen). */
public class FrackerTitleScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final long opened = System.currentTimeMillis();
    private final List<Hit> hits = new ArrayList<>();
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

    private float anim() {
        float t = Math.min(1f, (System.currentTimeMillis() - opened) / 600f);
        return 1f - (1f - t) * (1f - t);
    }

    private void txt(GuiGraphicsExtractor g, String s, int x, int y, int rgb) {
        g.text(this.font, s, x, y, Ui.argb(rgb, anim()), false);
    }

    private void txtC(GuiGraphicsExtractor g, String s, int xc, int y, int rgb) {
        txt(g, s, xc - this.font.width(s) / 2, y, rgb);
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
        boolean hov = Ui.in(mx, my, x, y, w, h);
        float a = anim();
        int base = primary ? (hov ? 0x666977 : 0x575A68) : (hov ? 0x3A3D48 : 0x2D2F38);
        Ui.rrect(g, x - 1, y - 1, w + 2, h + 2, (h + 2) / 2, Ui.argb(0xFFFFFF, (primary ? 0.16f : 0.07f) * a));
        Ui.rrect(g, x, y, w, h, h / 2, Ui.argb(base, 0.96f * a));
        if (primary) g.fill(x + h / 2, y + 1, x + w - h / 2, y + 2, Ui.argb(0xFFFFFF, 0.14f * a));
        int fg = primary ? 0xE9E9F0 : 0xB4B6C2;
        int textW = this.font.width(label);
        int groupW = Icons.SIZE + 8 + textW;
        int gx = x + (w - groupW) / 2;
        icon.draw(g, gx, y + (h - Icons.SIZE) / 2, Ui.argb(fg, a), Ui.argb(base, a));
        txt(g, label, gx + Icons.SIZE + 8, y + (h - 8) / 2, fg);
        hits.add(new Hit(x, y, w, h, r));
    }

    /** Small rounded square icon button (top-right / bottom-right corners). */
    private void iconBtn(GuiGraphicsExtractor g, int mx, int my, int x, int y, int size, Icons.Icon icon, Runnable r) {
        boolean hov = Ui.in(mx, my, x, y, size, size);
        float a = anim();
        int base = hov ? 0x3A3D48 : 0x2D2F38;
        Ui.rrect(g, x - 1, y - 1, size + 2, size + 2, 8, Ui.argb(0xFFFFFF, 0.07f * a));
        Ui.rrect(g, x, y, size, size, 7, Ui.argb(base, 0.95f * a));
        icon.draw(g, x + (size - Icons.SIZE) / 2, y + (size - Icons.SIZE) / 2, Ui.argb(0xC9CAD6, a), Ui.argb(base, a));
        hits.add(new Hit(x, y, size, size, r));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        hits.clear();
        float a = anim();

        // background: dark gradient + big soft swooshes
        Ui.gradient(g, 0, 0, this.width, this.height, 0x25262E, 0x1A1B21, 1f);
        Ui.rrect(g, this.width * 52 / 100, -this.height / 3, this.width * 6 / 10, this.height * 3 / 2, this.width / 3, Ui.argb(0xFFFFFF, 0.035f));
        Ui.rrect(g, this.width * 70 / 100, this.height * 25 / 100, this.width / 2, this.height, this.width / 4, Ui.argb(0xFFFFFF, 0.03f));
        Ui.rrect(g, -this.width / 6, this.height * 55 / 100, this.width / 2, this.height / 2, this.width / 6, Ui.argb(0xFFFFFF, 0.03f));
        Ui.rrect(g, this.width / 6, -this.height / 5, this.width / 3, this.height / 2, this.width / 6, Ui.argb(0xFFFFFF, 0.025f));

        // top-left card: mark, name, version, status, tagline
        Ui.rrect(g, 6, 6, 112, 84, 12, Ui.argb(0x2A2C34, 0.88f * a));
        Ui.rrect(g, 14, 14, 20, 20, 6, Ui.argb(Ui.PURPLE, a));
        txtC(g, "F", 24, 20, 0xFFFFFF);
        txt(g, "Fracker", 40, 15, Ui.TEXT);
        txt(g, "v0.2.0", 40, 26, Ui.TEXT2);
        g.fill(14, 40, 110, 41, Ui.argb(0xFFFFFF, 0.08f * a));
        Ui.rrect(g, 14, 47, 6, 6, 3, Ui.argb(Ui.GREEN, a));
        txt(g, "Ready", 25, 46, Ui.TEXT);
        g.fill(14, 59, 110, 60, Ui.argb(0xFFFFFF, 0.08f * a));
        txt(g, "play better.", 14, 64, Ui.TEXT2);
        txt(g, "with fracker.", 14, 72, Ui.TEXT2);

        // top-right: Unseen SMP Discord + close
        int m = 8;
        int bs = 24;
        iconBtn(g, mx, my, this.width - m - bs, m, bs, Icons::close, () -> this.minecraft.stop());
        g.fill(this.width - m - bs - 7, m + 4, this.width - m - bs - 6, m + bs - 4, Ui.argb(0xFFFFFF, 0.12f * a));
        iconBtn(g, mx, my, this.width - m - bs - 14 - bs, m, bs, Icons::discord, () -> {
            String url = Settings.d.UNSEEN_SMP_DISCORD_URL;
            if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
                openUrl(url.trim());
            } else {
                FrackerClient.LOGGER.warn("Set UNSEEN_SMP_DISCORD_URL in config/fracker/settings.json (or the Settings tab)");
            }
        });

        // logo + splash
        int scale = Math.max(2, Math.min(8, (int) (Math.min(this.width - 260, 330) / 41)));
        int btnH = 22;
        int gap = 6;
        int blockH = 8 * scale + 18 + 14 + 4 * (btnH + gap);
        int y0 = Math.max(18, (this.height - blockH) / 2 - 6);
        Ui.logo(g, this.width / 2, y0, scale, a);
        int sy = y0 + 8 * scale + 12;
        if (!splash.isEmpty()) txtC(g, splash, this.width / 2, sy, Ui.PURPLE);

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
        Ui.rrect(g, 8, this.height - 8 - 22, 100, 22, 9, Ui.argb(0x2A2C34, 0.88f * a));
        Icons.grass(g, 15, this.height - 8 - 17, a);
        txt(g, "Minecraft 26.2", 33, this.height - 8 - 15, Ui.TEXT2);

        // bottom-right: Fracker Settings + Price Book
        int by2 = this.height - m - bs;
        iconBtn(g, mx, my, this.width - m - bs, by2, bs, Icons::bars, () -> this.minecraft.gui.setScreen(new FrackerScreen(0, this)));
        g.fill(this.width - m - bs - 7, by2 + 4, this.width - m - bs - 6, by2 + bs - 4, Ui.argb(0xFFFFFF, 0.12f * a));
        iconBtn(g, mx, my, this.width - m - bs - 14 - bs, by2, bs, Icons::sun, () -> this.minecraft.gui.setScreen(new FrackerScreen(6, this)));
    }
}
