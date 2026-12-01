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
    private record Hit(int x, int y, int w, int h, Runnable action, int id) {}

    private record Ripple(int id, float x, float y, long at) {}

    private final long opened = System.currentTimeMillis();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<Integer, float[]> glides = new HashMap<>();
    private final Map<Integer, float[]> springs = new HashMap<>();
    private final List<Ripple> ripples = new ArrayList<>();
    private int pressedId;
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
                    pressedId = h.id();
                    if (Settings.d.animations) {
                        ripples.add(new Ripple(h.id(), (float) event.x(), (float) event.y(), System.currentTimeMillis()));
                    }
                    h.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        pressedId = 0;
        return super.mouseReleased(event);
    }

    /** Fade-in (0..1). */
    private float anim() {
        if (!Settings.d.animations) return 1f;
        return Ui.ease((System.currentTimeMillis() - opened) / 650f);
    }

    /** Entrance progress for the n-th element (staggered). */
    private float enter(int n) {
        if (!Settings.d.animations) return 1f;
        return Ui.ease((System.currentTimeMillis() - opened - 160 - n * 90L) / 420f);
    }

    private static int key(String s, int x, int y) {
        return (s.hashCode() * 31 + x) * 31 + y;
    }

    private float glide(int id, boolean on) {
        float t = on ? 1f : 0f;
        float[] st = glides.get(id);
        if (st == null) {
            st = new float[]{0f};
            glides.put(id, st);
        }
        st[0] = Ui.approach(st[0], t, 14f);
        return st[0];
    }

    private float[] springOf(int id) {
        float[] st = springs.get(id);
        if (st == null) {
            st = new float[]{1f, 0f};
            springs.put(id, st);
        }
        return st;
    }

    private void txt(GuiGraphicsExtractor g, String s, int x, int y, int rgb, float alpha) {
        g.text(this.font, s, x, y, Ui.argb(rgb, alpha), false);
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

    private void ripple(GuiGraphicsExtractor g, int id, int x, int y, int w, int h, float a) {
        long now = System.currentTimeMillis();
        for (int i = 0; i < ripples.size(); i++) {
            Ripple rp = ripples.get(i);
            if (rp.id() != id) continue;
            float t = (now - rp.at()) / 450f;
            if (t >= 1f) continue;
            g.enableScissor(x, y, x + w, y + h);
            Ui.circle(g, rp.x(), rp.y(), Ui.ease(t) * Math.max(w, h) * 0.8f, Ui.argb(0xFFFFFF, 0.20f * (1f - t) * a));
            g.disableScissor();
        }
    }

    /** Rounded pill button. The icon + label are centered together as one group. */
    private void pill(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label,
                      Icons.Icon icon, boolean primary, int order, Runnable r) {
        float p = enter(order);
        if (p <= 0f) {
            hits.add(new Hit(x, y, w, h, r, key(label, x, y)));
            return;
        }
        float a = anim() * p;
        int id = key(label, x, y);
        boolean hovered = Ui.in(mx, my, x, y, w, h);
        float hv = glide(id, hovered);
        float sc = Ui.spring(springOf(id), pressedId == id && hovered ? 0.95f : (hovered ? 1.025f : 1f), 380f, 26f);
        float bw = w * sc, bh = h * sc;
        float bx = x + (w - bw) / 2f;
        float by = y + (h - bh) / 2f + (1f - p) * 10f - hv * 1f;
        int top = primary ? Ui.lerp(0x6C6F83, 0x7F8398, hv) : Ui.lerp(0x3A3C4A, 0x4B4E60, hv);
        int bot = primary ? Ui.lerp(0x4B4E5F, 0x5A5D70, hv) : Ui.lerp(0x272830, 0x32343F, hv);
        Ui.shadow(g, bx, by, bw, bh, bh / 2f, 3f + 2f * hv, (0.5f + 0.3f * hv) * a);
        Ui.gradPanel(g, bx, by, bw, bh, bh / 2f, top, bot, 0.97f * a,
                Ui.argb(0xFFFFFF, (primary ? 0.20f : 0.08f + 0.06f * hv) * a), 0.5f);
        if (primary) {
            Ui.rrect(g, bx + bh / 2f, by + 0.5f, bw - bh, 0.5f, 0.25f, Ui.argb(0xFFFFFF, 0.18f * a));
            if (Settings.d.animations && !Ui.fast) {
                float ph = (Ui.time() * 0.3f) % 1.9f;
                if (ph < 1f) Ui.sheen(g, bx, by, bw, bh, ph, 0.12f * a);
            }
        }
        ripple(g, id, x, y, w, h, a);
        int fg = Ui.lerp(primary ? 0xE9E9F0 : 0xB4B6C2, 0xFFFFFF, hv);
        int textW = this.font.width(label);
        int groupW = Icons.SIZE + 8 + textW;
        int gx = x + (w - groupW) / 2 + (int) (hv * 2f);   // the group nudges right on hover
        int gy = (int) by;
        icon.draw(g, gx, gy + (h - Icons.SIZE) / 2, Ui.argb(fg, a), Ui.argb(bot, a));
        txt(g, label, gx + Icons.SIZE + 8, gy + (h - 8) / 2 + 1, fg, a);
        hits.add(new Hit(x, y, w, h, r, id));
    }

    /** Small rounded square icon button (corners). */
    private void iconBtn(GuiGraphicsExtractor g, int mx, int my, int x, int y, int size, String name, Icons.Icon icon, int order, Runnable r) {
        float p = enter(order);
        float a = anim() * Math.max(0f, p);
        int id = key(name, x, y);
        boolean hovered = Ui.in(mx, my, x, y, size, size);
        float hv = glide(id, hovered);
        float sc = Ui.spring(springOf(id), pressedId == id && hovered ? 0.88f : (hovered ? 1.08f : 1f), 380f, 24f);
        float s2 = size * sc;
        float bx = x + (size - s2) / 2f, by = y + (size - s2) / 2f;
        int top = Ui.lerp(0x3A3C4A, 0x575B72, hv);
        int bot = Ui.lerp(0x272830, 0x3A3D4F, hv);
        Ui.gradPanel(g, bx, by, s2, s2, 8, top, bot, 0.97f * a, Ui.argb(0xFFFFFF, (0.08f + 0.06f * hv) * a), 0.5f);
        icon.draw(g, x + (size - Icons.SIZE) / 2, y + (size - Icons.SIZE) / 2, Ui.argb(Ui.lerp(0xB4B6C2, 0xFFFFFF, hv), a), Ui.argb(bot, a));
        ripple(g, id, x, y, size, size, a);
        hits.add(new Hit(x, y, size, size, r, id));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        Ui.frame();
        hits.clear();
        long nowMs = System.currentTimeMillis();
        ripples.removeIf(rp -> nowMs - rp.at() > 500);
        float a = anim();
        float t = Settings.d.animations ? Ui.time() : 0f;
        float parX = (mx - this.width / 2f) / this.width;
        float parY = (my - this.height / 2f) / this.height;

        Theme.background(g, this.width, this.height, parX * 3f, parY * 3f);

        // top-left card: mark, name, version, status, tagline
        float pc = enter(0);
        float ca = a * Math.max(0f, pc);
        float cOff = (1f - pc) * -10f;
        Ui.shadow(g, 6 + cOff, 6, 112, 84, 12, 6f, 0.5f * ca);
        Ui.gradPanel(g, 6 + cOff, 6, 112, 84, 12, 0x3E3C5C, 0x22232C, 0.93f * ca, Ui.argb(0xFFFFFF, 0.07f * ca), 0.5f);
        float cx0 = cOff;
        Ui.gradPanel(g, 14 + cx0, 14, 20, 20, 6.5f, 0xB3A5FF, 0x6A55DE, ca, 0, 0f);
        g.pose().pushMatrix();
        g.pose().translate(24f + cx0, 18.5f);
        g.pose().scale(1.15f, 1.15f);
        g.text(this.font, "F", -this.font.width("F") / 2, 0, Ui.argb(0xFFFFFF, ca), false);
        g.pose().popMatrix();
        txt(g, "Fracker", (int) (40 + cx0), 15, Ui.TEXT, ca);
        txt(g, "v0.4.0", (int) (40 + cx0), 26, Ui.TEXT2, ca);
        Ui.rrect(g, 14 + cx0, 40, 96, 0.5f, 0.25f, Ui.argb(0xFFFFFF, 0.12f * ca));
        float pulse = Settings.d.animations ? 0.75f + 0.25f * (float) Math.sin(t * 3f) : 1f;
        Ui.circle(g, 17f + cx0, 50f, 3.2f, Ui.argb(Ui.GREEN, ca * pulse));
        txt(g, "Ready", (int) (25 + cx0), 46, Ui.TEXT, ca);
        Ui.rrect(g, 14 + cx0, 59, 96, 0.5f, 0.25f, Ui.argb(0xFFFFFF, 0.12f * ca));
        txt(g, "play better.", (int) (14 + cx0), 64, Ui.TEXT2, ca);
        txt(g, "with fracker.", (int) (14 + cx0), 74, Ui.TEXT2, ca);

        // top-right: music + Unseen SMP Discord | close
        int m = 8;
        int bs = 24;
        iconBtn(g, mx, my, this.width - m - bs, m, bs, "close", Icons::close, 1, () -> this.minecraft.stop());
        Ui.rrect(g, this.width - m - bs - 7.5f, m + 4, 0.5f, bs - 8, 0.25f, Ui.argb(0xFFFFFF, 0.16f * a));
        iconBtn(g, mx, my, this.width - m - bs - 14 - bs, m, bs, "discord", Icons::discord, 1, () -> {
            String url = Settings.d.UNSEEN_SMP_DISCORD_URL;
            if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
                openUrl(url.trim());
            } else {
                FrackerClient.LOGGER.warn("Set UNSEEN_SMP_DISCORD_URL in config/fracker/settings.json (or the Settings tab)");
            }
        });
        iconBtn(g, mx, my, this.width - m - bs - 14 - bs - 6 - bs, m, bs, Settings.d.musicEnabled ? "music-on" : "music-off",
                Settings.d.musicEnabled ? Icons::speaker : Icons::speakerOff, 1, () -> {
                    Settings.d.musicEnabled = !Settings.d.musicEnabled;
                    Settings.save();
                    if (!Settings.d.musicEnabled) MenuMusic.stopNow(this.minecraft);
                });

        // logo + splash (the logo floats gently, the sparkle twinkles)
        float wmScale = Math.max(1.6f, Math.min(5.5f, (this.width - 250) / 62f));
        int btnH = 22;
        int gap = 6;
        int logoH = (int) (wmScale * 10);
        int blockH = logoH + 34 + 4 * (btnH + gap);
        int y0 = Math.max(14, (this.height - blockH) / 2 - 4);
        float lp = enter(0);
        float bob = Settings.d.animations ? (float) Math.sin(t * 1.3f) * 1.4f : 0f;
        float ly = y0 + bob + (1f - lp) * -12f;
        Ui.wordmark(g, this.font, "Fracker", this.width / 2f, ly, wmScale, a * Math.max(0f, lp));
        float tw = Settings.d.animations ? 1f + 0.2f * (float) Math.sin(t * 2.4f) : 1f;
        Ui.sparkle(g, this.width / 2f + Ui.wordmarkWidth(this.font, "Fracker", wmScale) / 2f + 9f, ly + logoH * 0.30f, 6f * tw,
                Ui.argb(0xB9B6D3, a * Math.max(0f, lp) * (0.7f + 0.3f * tw)));
        int sy = y0 + logoH + 6;
        if (!splash.isEmpty()) {
            int sw = this.font.width(splash);
            g.text(this.font, splash, this.width / 2 - sw / 2, sy, Ui.argb(Ui.PURPLE, a * Math.max(0f, enter(1))), false);
        }

        // menu buttons (they slide up one after another)
        int bw = Math.min(176, this.width - 60);
        int bx = (this.width - bw) / 2;
        int by = sy + 20;
        pill(g, mx, my, bx, by, bw, btnH, "Singleplayer", Icons::play, true, 1,
                () -> this.minecraft.gui.setScreen(new SelectWorldScreen(this)));
        pill(g, mx, my, bx, by + (btnH + gap), bw, btnH, "Multiplayer", Icons::people, false, 2,
                () -> this.minecraft.gui.setScreen(new JoinMultiplayerScreen(this)));
        pill(g, mx, my, bx, by + 2 * (btnH + gap), bw, btnH, "Options...", Icons::gear, false, 3,
                () -> this.minecraft.gui.setScreen(new OptionsScreen(this, this.minecraft.options, false)));
        pill(g, mx, my, bx, by + 3 * (btnH + gap), bw, btnH, "Quit Game", Icons::quit, false, 4,
                () -> this.minecraft.stop());

        // bottom-left: Minecraft version badge
        float ba = a * Math.max(0f, enter(5));
        Ui.gradPanel(g, 8, this.height - 30, 100, 22, 9, 0x3A3A52, 0x24252E, 0.93f * ba, Ui.argb(0xFFFFFF, 0.07f * ba), 0.5f);
        Icons.grass(g, 15, this.height - 25, ba);
        txt(g, "Minecraft 26.2", 33, this.height - 23, Ui.TEXT2, ba);

        // bottom-right: Fracker Settings + Price Book
        int by2 = this.height - m - bs;
        iconBtn(g, mx, my, this.width - m - bs, by2, bs, "price", Icons::bars, 5, () -> this.minecraft.gui.setScreen(new FrackerScreen(1, this)));
        Ui.rrect(g, this.width - m - bs - 7.5f, by2 + 4, 0.5f, bs - 8, 0.25f, Ui.argb(0xFFFFFF, 0.16f * a));
        iconBtn(g, mx, my, this.width - m - bs - 14 - bs, by2, bs, "settings", Icons::sun, 5, () -> this.minecraft.gui.setScreen(new FrackerScreen(7, this)));
    }
}
