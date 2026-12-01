package com.fracker.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleConsumer;

/**
 * The Fracker Click GUI (Right Shift). Tabs: Waypoints, Price, Market, Calc, Macros, PvP, HUD, Settings.
 */
public class FrackerScreen extends Screen {
    private static final String[] TABS = {"Waypoints", "Price", "Market", "Calc", "Macros", "PvP", "HUD", "Settings"};
    private static final String[] SUBS = {"Manage your waypoints.", "Prices you have scanned.", "Trends from your scans.",
            "Work out your profit.", "Run chat commands on a key.", "Combat helpers and counters.",
            "Choose what shows on screen.", "Tune the client."};
    private static final Icons.Icon[] TAB_ICONS = {Icons::pin, Icons::dollar, Icons::chart, Icons::calc, Icons::cube,
            Icons::swords, Icons::layout, Icons::gear};
    private static final String[] CALC_LABELS = {"Purchase price (each)", "Selling price (each)", "Quantity", "Fees (%)", "Other costs ($)"};

    static final int TAB_WAYPOINTS = 0, TAB_PRICE = 1, TAB_MARKET = 2, TAB_CALC = 3, TAB_MACROS = 4, TAB_PVP = 5,
            TAB_HUD = 6, TAB_SETTINGS = 7;

    private record Hit(int x, int y, int w, int h, Runnable action, int id) {
        Hit(int x, int y, int w, int h, Runnable action) {
            this(x, y, w, h, action, 0);
        }
    }

    private record Ripple(int id, float x, float y, long at) {}

    private record Slider(int x, int y, int w, int h, double min, double max, DoubleConsumer set) {}

    private final Screen parent;
    private final long opened = System.currentTimeMillis();
    private final List<Hit> hits = new ArrayList<>();
    private final List<Slider> sliders = new ArrayList<>();
    private final Map<Integer, float[]> glides = new HashMap<>();
    private final Map<Integer, float[]> springs = new HashMap<>();
    private final List<Ripple> ripples = new ArrayList<>();
    private int pressedId;
    private boolean closing, closeSent, inContent, indInit;
    private long closeAt, tabAt;
    private float openCache = 0f, tabFade = 1f;
    private double scrollTarget;
    private final float[] indSpring = new float[2];
    private float uiMs;
    private int settingsPage;
    private String settingsNote = "";
    private long settingsNoteAt;
    // cached lists so nothing is re-sorted or re-built every frame
    private int listVersion = -1, listSort = -1;
    private String listQuery = "";
    private boolean listFav;
    private List<PriceBook.ItemEntry> listCache = new ArrayList<>();
    private int marketVersion = -1;
    private List<PriceBook.ItemEntry> gainCache = new ArrayList<>(), loseCache = new ArrayList<>(), oppCache = new ArrayList<>();
    private int selVersion = -1;
    private String selId;
    private PriceBook.ItemEntry selCache;
    private Slider activeSlider;
    private boolean bgDrawn;
    private int tab;

    // geometry
    private int px, py, pw, ph, sbW, cardX, cardY, cardW, cardH, hdrH, cx, cy, cw, ch;

    // price tab
    private EditBox search;
    private String query = "";
    private int sort;
    private boolean favOnly;
    private double scroll;
    private String selected;

    // calc tab
    private final EditBox[] calc = new EditBox[5];
    private final String[] calcVals = {"", "", "1", "0", "0"};

    // macros tab
    private int macroSel = -1;

    // waypoints tab
    private int wpSel = 0;

    // settings tab
    private EditBox discordBox;

    public FrackerScreen(int tab, Screen parent) {
        super(Component.literal("Fracker"));
        this.tab = Math.max(0, Math.min(TABS.length - 1, tab));
        this.parent = parent;
    }

    // ------------------------------------------------------------ setup

    @Override
    protected void init() {
        pw = Math.min(this.width - 24, 640);
        ph = Math.min(this.height - 24, 336);
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        sbW = 104;
        cardX = px + 8 + sbW + 8;
        cardY = py + 8;
        cardW = px + pw - 8 - cardX;
        cardH = ph - 16;
        hdrH = 40;
        cx = cardX + 12;
        cw = cardW - 24;
        // tab code lays things out from cy (the old "title line"); the header now sits above it
        cy = cardY + hdrH - 8;
        ch = cardY + cardH - 10 - cy;
        rebuild();
    }

    private void setTab(int t) {
        saveAll();
        tab = t;
        Settings.d.lastTab = t;
        scroll = 0;
        scrollTarget = 0;
        tabAt = System.currentTimeMillis();
        rebuild();
    }

    private void saveAll() {
        MacroManager.save();
        Waypoints.save();
        Hud.save();
        Settings.save();
    }

    private void rebuild() {
        this.clearWidgets();
        search = null;
        discordBox = null;
        Arrays.fill(calc, null);
        switch (tab) {
            case TAB_WAYPOINTS -> buildWaypoints();
            case TAB_PRICE -> buildPrice();
            case TAB_CALC -> buildCalc();
            case TAB_MACROS -> buildMacros();
            case TAB_SETTINGS -> buildSettings();
            default -> { }
        }
    }

    private void buildPrice() {
        search = new EditBox(this.font, cx, cy + 14, 110, 16, Component.literal("Search"));
        search.setHint(Component.literal("Search items..."));
        search.setMaxLength(40);
        search.setValue(query);
        search.setResponder(v -> {
            query = v;
            scroll = 0;
        });
        this.addRenderableWidget(search);
    }

    private void buildCalc() {
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            EditBox b = new EditBox(this.font, cx, cy + 40 + i * 32, 130, 16, Component.literal(CALC_LABELS[i]));
            b.setMaxLength(16);
            b.setValue(calcVals[i]);
            b.setResponder(v -> calcVals[idx] = v);
            calc[i] = b;
            this.addRenderableWidget(b);
        }
    }

    private int maxActionRows() {
        return Math.max(2, (ch - 58 - 36) / 22);
    }

    private void buildMacros() {
        List<MacroManager.MacroDef> ms = MacroManager.macros;
        if (macroSel >= ms.size()) macroSel = ms.size() - 1;
        if (macroSel < 0 && !ms.isEmpty()) macroSel = 0;
        if (macroSel < 0) return;
        MacroManager.MacroDef def = ms.get(macroSel);
        int ex = cx + 132;
        int ew = cw - 132;

        EditBox name = new EditBox(this.font, ex, cy + 30, 80, 16, Component.literal("Name"));
        name.setMaxLength(40);
        name.setValue(def.name == null ? "" : def.name);
        name.setResponder(v -> def.name = v);
        this.addRenderableWidget(name);

        EditBox key = new EditBox(this.font, ex + 84, cy + 30, 46, 16, Component.literal("Key"));
        key.setMaxLength(12);
        key.setValue(def.key == null ? "" : def.key);
        key.setResponder(v -> def.key = v);
        this.addRenderableWidget(key);

        int rows = Math.min(def.actions.size(), maxActionRows());
        for (int i = 0; i < rows; i++) {
            MacroManager.Action a = def.actions.get(i);
            boolean wait = "wait".equals(a.type);
            EditBox box = new EditBox(this.font, ex + 50, cy + 58 + i * 22, ew - 50 - 22, 16, Component.literal("Action"));
            box.setMaxLength(256);
            box.setValue(wait ? String.valueOf(a.ticks) : (a.text == null ? "" : a.text));
            if (wait) box.setResponder(v -> a.ticks = parseInt(v));
            else box.setResponder(v -> a.text = v);
            this.addRenderableWidget(box);
        }
    }

    private void buildSettings() {
        if (settingsPage != 0) return;
        discordBox = new EditBox(this.font, cx, cy + ch - 34, Math.min(cw, 360), 16, Component.literal("Discord"));
        discordBox.setMaxLength(200);
        discordBox.setValue(Settings.d.UNSEEN_SMP_DISCORD_URL == null ? "" : Settings.d.UNSEEN_SMP_DISCORD_URL);
        discordBox.setResponder(v -> Settings.d.UNSEEN_SMP_DISCORD_URL = v);
        this.addRenderableWidget(discordBox);
    }

    private void buildWaypoints() {
        List<Waypoints.WP> l = Waypoints.list;
        if (wpSel >= l.size()) wpSel = l.size() - 1;
        if (wpSel < 0) return;
        Waypoints.WP w = l.get(wpSel);
        int ex = cx + 206;
        EditBox name = new EditBox(this.font, ex, cy + 30, 100, 16, Component.literal("Name"));
        name.setMaxLength(32);
        name.setValue(w.name == null ? "" : w.name);
        name.setResponder(v -> w.name = v);
        this.addRenderableWidget(name);
        EditBox group = new EditBox(this.font, ex + 106, cy + 30, 90, 16, Component.literal("Group"));
        group.setMaxLength(24);
        group.setValue(w.group == null ? "" : w.group);
        group.setResponder(v -> w.group = v);
        this.addRenderableWidget(group);
    }

    private static int parseInt(String s) {
        try {
            return Math.max(0, Math.min(1200, Integer.parseInt(s.trim())));
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static double num(String s) {
        try {
            String t = s.trim().replace(",", "").replace("$", "");
            return t.isEmpty() ? 0 : Double.parseDouble(t);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing || openCache < 0.85f) return true;
        if (event.button() == 0) {
            double mx = event.x();
            double my = event.y();
            for (int i = sliders.size() - 1; i >= 0; i--) {
                Slider s = sliders.get(i);
                if (Ui.in(mx, my, s.x(), s.y(), s.w(), s.h())) {
                    this.setFocused(null);
                    activeSlider = s;
                    dragSlider(mx);
                    return true;
                }
            }
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (Ui.in(mx, my, h.x(), h.y(), h.w(), h.h())) {
                    this.setFocused(null);
                    pressedId = h.id();
                    if (h.id() != 0 && Settings.d.animations) {
                        ripples.add(new Ripple(h.id(), (float) mx, (float) my, System.currentTimeMillis()));
                    }
                    h.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void dragSlider(double mouseX) {
        Slider s = activeSlider;
        if (s == null) return;
        double f = (mouseX - (s.x() + 4)) / Math.max(1, s.w() - 8);
        f = Math.max(0, Math.min(1, f));
        s.set().accept(s.min() + f * (s.max() - s.min()));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (activeSlider != null) {
            dragSlider(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        pressedId = 0;
        if (activeSlider != null) {
            activeSlider = null;
            Settings.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollTarget -= scrollY * 16;
        if (scrollTarget < 0) scrollTarget = 0;
        return true;
    }

    @Override
    public void onClose() {
        if (closing) return;
        saveAll();
        if (!Settings.d.animations) {
            this.minecraft.gui.setScreen(parent);
            return;
        }
        closing = true; // the window shrinks away, then drawUi() hands control back
        closeAt = System.currentTimeMillis();
    }

    // ------------------------------------------------------------ rendering entry points

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (!bgDrawn) drawUi(g, mouseX, mouseY); // fallback if the background hook was not used
        bgDrawn = false;
    }

    // Deliberately without @Override: if this name ever differs the screen still works (see above).
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        drawUi(g, mouseX, mouseY);
        bgDrawn = true;
    }

    // ------------------------------------------------------------ drawing helpers

    /** Open / close animation (0..1). */
    private float openAnim() {
        if (!Settings.d.animations) return closing ? 0f : 1f;
        if (closing) return 1f - Ui.ease((System.currentTimeMillis() - closeAt) / 190f);
        return Ui.ease((System.currentTimeMillis() - opened) / 320f);
    }

    /** Alpha used by every drawing helper: open/close fade, times the tab-switch fade for tab content. */
    private float anim() {
        return inContent ? openCache * tabFade : openCache;
    }

    private static int key(int p, String s, int x, int y) {
        return ((p * 31 + s.hashCode()) * 31 + x) * 31 + y;
    }

    private float[] springOf(int id, float init) {
        float[] st = springs.get(id);
        if (st == null) {
            st = new float[]{init, 0f};
            springs.put(id, st);
        }
        return st;
    }

    /** Smooth 0..1 value that glides toward its target (hover, switches). Speed does not depend on FPS. */
    private float glide(int id, boolean on) {
        float t = on ? 1f : 0f;
        float[] st = glides.get(id);
        if (st == null) {
            st = new float[]{t};
            glides.put(id, st);
            return t;
        }
        st[0] = Ui.approach(st[0], t, 16f);
        return st[0];
    }

    private void txt(GuiGraphicsExtractor g, String s, int x, int y, int rgb) {
        g.text(this.font, s, x, y, Ui.argb(rgb, anim()), false);
    }

    private void txtR(GuiGraphicsExtractor g, String s, int xRight, int y, int rgb) {
        txt(g, s, xRight - this.font.width(s), y, rgb);
    }

    private void txtC(GuiGraphicsExtractor g, String s, int xCenter, int y, int rgb) {
        txt(g, s, xCenter - this.font.width(s) / 2, y, rgb);
    }

    private String trim(String s, int maxW) {
        if (s == null) return "";
        if (this.font.width(s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && this.font.width(t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }

    private static String money(double v) {
        return String.format(Locale.US, "$%,.2f", v);
    }

    private static String pct(Double p) {
        return p == null ? "-" : String.format(Locale.US, "%+.1f%%", p);
    }

    private static String ago(long t) {
        long s = Math.max(0, (System.currentTimeMillis() - t) / 1000);
        if (s < 60) return s + "s ago";
        if (s < 3600) return s / 60 + "m ago";
        if (s < 86400) return s / 3600 + "h ago";
        return s / 86400 + "d ago";
    }

    private void drawRipples(GuiGraphicsExtractor g, int id, int x, int y, int w, int h, float a) {
        if (ripples.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (int i = 0; i < ripples.size(); i++) {
            Ripple rp = ripples.get(i);
            if (rp.id() != id) continue;
            float t = (now - rp.at()) / 420f;
            if (t >= 1f) continue;
            g.enableScissor(x, y, x + w, y + h);
            float rad = Ui.ease(t) * Math.max(w, h) * 0.75f;
            Ui.circle(g, rp.x(), rp.y(), rad, Ui.argb(0xFFFFFF, 0.20f * (1f - t) * a));
            g.disableScissor();
        }
    }

    /** Pill button: gradient, hover glow and lift, press squash, click ripple, and a moving sheen when highlighted. */
    private void button(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label, boolean on, Runnable r) {
        float a = anim();
        int id = key(1, label, x, y);
        boolean hovered = Ui.in(mx, my, x, y, w, h);
        float hv = glide(id, hovered);
        float sc = Ui.spring(springOf(id + 1, 1f), pressedId == id && hovered ? 0.94f : 1f, 380f, 26f);
        float lift = hv * 0.8f;
        float bw = w * sc, bh = h * sc;
        float bx = x + (w - bw) / 2f, by = y + (h - bh) / 2f - lift;
        int top = on ? Ui.lerp(0xA999FF, 0xBFB3FF, hv) : Ui.lerp(0x3C3F4D, 0x4D5164, hv);
        int bot = on ? Ui.lerp(0x6F5BE0, 0x806DF2, hv) : Ui.lerp(0x2A2C35, 0x353846, hv);
        if (hv > 0.03f) Ui.shadow(g, bx, by, bw, bh, bh / 2f, 3f, 0.35f * hv * a);
        Ui.gradPanel(g, bx, by, bw, bh, bh / 2f, top, bot, a, Ui.argb(0xFFFFFF, (on ? 0.22f : 0.07f + 0.06f * hv) * a), 0.5f);
        if (on && Settings.d.animations && !Ui.fast) {
            float ph = (Ui.time() * 0.35f + (x % 13) * 0.09f) % 1.7f;
            if (ph < 1f) Ui.sheen(g, bx, by, bw, bh, ph, 0.17f * a);
        }
        drawRipples(g, id, x, y, w, h, a);
        txtC(g, label, x + w / 2, y + (h - 8) / 2 + 1 - (int) lift, on ? 0xFFFFFF : Ui.lerp(Ui.TEXT, 0xFFFFFF, hv));
        hits.add(new Hit(x, y, w, h, r, id));
    }

    /** Small square icon button (grows a little on hover, squashes when pressed). */
    private void iconButton(GuiGraphicsExtractor g, int mx, int my, int x, int y, int size, String name, Icons.Icon icon, int fg, Runnable r) {
        float a = anim();
        int id = key(2, name, x, y);
        boolean hovered = Ui.in(mx, my, x, y, size, size);
        float hv = glide(id, hovered);
        float sc = Ui.spring(springOf(id + 1, 1f), pressedId == id && hovered ? 0.88f : (hovered ? 1.07f : 1f), 380f, 24f);
        float s2 = size * sc;
        float bx = x + (size - s2) / 2f, by = y + (size - s2) / 2f;
        int top = Ui.lerp(0x3C3F4D, 0x585D74, hv);
        int bot = Ui.lerp(0x2A2C35, 0x3B3E50, hv);
        Ui.gradPanel(g, bx, by, s2, s2, size / 2.6f, top, bot, a, Ui.argb(0xFFFFFF, (0.06f + 0.06f * hv) * a), 0.5f);
        icon.draw(g, x + (size - Icons.SIZE) / 2, y + (size - Icons.SIZE) / 2, Ui.argb(Ui.lerp(fg, 0xFFFFFF, hv), a),
                Ui.argb(Ui.lerp(top, bot, 0.5f), a));
        drawRipples(g, id, x, y, size, size, a);
        hits.add(new Hit(x, y, size, size, r, id));
    }

    /** A row with a label and a switch whose knob springs (a little overshoot) and whose color fades. */
    private void toggle(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label, boolean value, Runnable flip) {
        float a = anim();
        int id = key(3, label, x, y);
        boolean hovered = Ui.in(mx, my, x, y, w, h);
        float hv = glide(id, hovered);
        float t = Ui.spring(springOf(id + 1, value ? 1f : 0f), value ? 1f : 0f, 260f, 17f);
        float on = glide(id + 2, value);
        Ui.gradPanel(g, x, y, w, h, 8, Ui.lerp(0x373A47, 0x454A5D, hv), Ui.lerp(0x2A2C35, 0x33353F, hv), a, Ui.argb(0xFFFFFF, 0.05f * a), 0.5f);
        txt(g, label, x + 10, y + (h - 8) / 2 + 1, Ui.TEXT);
        int tw = 26, th = 14;
        int tx = x + w - 10 - tw;
        int ty = y + (h - th) / 2;
        Ui.gradPanel(g, tx, ty, tw, th, th / 2f, Ui.lerp(0x5C5F6F, 0xA999FF, on), Ui.lerp(0x3F414E, 0x6F5BE0, on), a, 0, 0f);
        float kx = tx + 7f + t * (tw - 14f);
        Ui.circle(g, kx, ty + th / 2f + 0.7f, 5.4f, Ui.argb(0x000000, 0.25f * a));
        Ui.circle(g, kx, ty + th / 2f, 5.1f, Ui.argb(0xF8F8FC, a));
        drawRipples(g, id, x, y, w, h, a);
        hits.add(new Hit(x, y, w, h, flip, id));
    }

    /** A row with a label, a draggable slider (glowing knob) and the current value. */
    private void sliderRow(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label,
                           double v, double min, double max, String valueText, DoubleConsumer set) {
        float a = anim();
        Ui.gradPanel(g, x, y, w, h, 8, 0x373A47, 0x2A2C35, a, Ui.argb(0xFFFFFF, 0.05f * a), 0.5f);
        txt(g, label, x + 10, y + (h - 8) / 2 + 1, Ui.TEXT);
        int tx = x + (int) (w * 0.42);
        int tw = w - (tx - x) - 46;
        int ty = y + h / 2;
        double f = Math.max(0, Math.min(1, (v - min) / (max - min)));
        Ui.rrect(g, tx, ty - 1.5f, tw, 3, 1.5f, Ui.argb(0x4A4D5A, a));
        Ui.rrect(g, tx, ty - 1.5f, (float) (tw * f), 3, 1.5f, Ui.argb(Ui.PURPLE, a));
        boolean active = activeSlider != null && activeSlider.set() == set;
        float hv = glide(key(4, label, 0, 0), active || Ui.in(mx, my, tx - 4, y, tw + 8, h));
        float kx = (float) (tx + tw * f);
        if (hv > 0.03f) Ui.circle(g, kx, ty, 8f * hv, Ui.argb(Ui.PURPLE, 0.25f * hv * a));
        Ui.circle(g, kx, ty, 4.2f + 0.9f * hv, Ui.argb(0xF2F2F5, a));
        txtR(g, valueText, x + w - 8, y + (h - 8) / 2 + 1, Ui.TEXT2);
        sliders.add(new Slider(tx - 4, y, tw + 8, h, min, max, set));
    }

    // ------------------------------------------------------------ main draw

    private void drawUi(GuiGraphicsExtractor g, int mx, int my) {
        long t0 = System.nanoTime();
        Ui.frame();
        long now = System.currentTimeMillis();
        openCache = openAnim();
        tabFade = Settings.d.animations ? Ui.ease((now - tabAt) / 240f) : 1f;
        ripples.removeIf(rp -> now - rp.at() > 450);
        hits.clear();
        sliders.clear();
        if (Settings.d.animations) scroll += (scrollTarget - scroll) * (1f - (float) Math.exp(-14f * Ui.dt));
        else scroll = scrollTarget;
        if (Math.abs(scrollTarget - scroll) < 0.05) scroll = scrollTarget;
        if (closing && openCache <= 0.001f && !closeSent) {
            closeSent = true;
            this.minecraft.execute(() -> this.minecraft.gui.setScreen(parent));
        }
        boolean showWidgets = !closing && openCache >= 0.98f;
        for (GuiEventListener c : this.children()) {
            if (c instanceof AbstractWidget w) w.visible = showWidgets;
        }

        float a = openCache;
        Minecraft mc = Minecraft.getInstance();
        float parX = (mx - this.width / 2f) / this.width;
        float parY = (my - this.height / 2f) / this.height;
        if (mc.level != null) g.fill(0, 0, this.width, this.height, Ui.argb(0x0E0F12, 0.62f * a));
        else Theme.background(g, this.width, this.height, parX * 3f, parY * 3f);

        // window grows in / shrinks away around its center
        float sc = Settings.d.animations ? 0.94f + 0.06f * a : 1f;
        boolean scaled = sc < 0.9995f;
        if (scaled) {
            float cxm = px + pw / 2f, cym = py + ph / 2f;
            g.pose().pushMatrix();
            g.pose().translate(cxm, cym);
            g.pose().scale(sc, sc);
            g.pose().translate(-cxm, -cym);
            Ui.hudScale = sc;
        }
        try {
            drawWindow(g, mx, my, a, parX, parY);
        } finally {
            if (scaled) {
                g.pose().popMatrix();
                Ui.hudScale = 1f;
            }
        }
        uiMs += ((System.nanoTime() - t0) / 1_000_000f - uiMs) * 0.05f;
    }

    private void drawWindow(GuiGraphicsExtractor g, int mx, int my, float a, float parX, float parY) {
        float t = Settings.d.animations ? Ui.time() : 0f;
        // window: light violet-blue at the top-left fading to near black at the bottom-right
        int light = Ui.lerp(0x463F70, 0x37496F, 0.5f + 0.5f * (float) Math.sin(t * 0.4f));
        Ui.shadow(g, px, py, pw, ph, 14, 12f, 0.7f * a);
        Ui.gradPanel(g, px, py, pw, ph, 14, light, 0x14151A, 0.98f * a, Ui.argb(0xFFFFFF, 0.08f * a), 0.5f);
        Ui.aurora(g, px + 6, py + 6, pw - 12, ph - 12, a, 0.62f, parX * 4f, parY * 4f);

        // sidebar: brand
        Ui.gradPanel(g, px + 14, py + 12, 22, 22, 7, 0xB3A5FF, 0x6A55DE, a, 0, 0f);
        txtC(g, "F", px + 25, py + 19, 0xFFFFFF);
        txt(g, "Fracker", px + 42, py + 13, Ui.TEXT);
        txt(g, "Client", px + 42, py + 24, Ui.TEXT2);

        // sliding highlight behind the selected tab (springy)
        float targetY = py + 46 + tab * 24;
        if (!indInit) {
            indSpring[0] = targetY;
            indInit = true;
        }
        float iy = Ui.spring(indSpring, targetY, 300f, 26f);
        Ui.gradPanel(g, px + 8, iy, sbW, 22, 11, 0x9886FF, 0x5C48CC, 0.95f * a, Ui.argb(0xFFFFFF, 0.18f * a), 0.5f);
        if (Settings.d.animations && !Ui.fast) {
            float ph2 = (t * 0.3f) % 1.8f;
            if (ph2 < 1f) Ui.sheen(g, px + 8, iy, sbW, 22, ph2, 0.14f * a);
        }
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            int ty = py + 46 + i * 24;
            int tx = px + 8;
            boolean on = tab == i;
            float hv = glide(key(6, "tab", i, 0), Ui.in(mx, my, tx, ty, sbW, 22));
            float sel = glide(key(7, "tabsel", i, 0), on);
            if (!on && hv > 0.02f) {
                Ui.rrect(g, tx, ty, sbW, 22, 11, Ui.argb(0xFFFFFF, 0.07f * hv * a));
            }
            int fg = Ui.lerp(Ui.TEXT2, 0xFFFFFF, Math.max(sel, hv));
            float nudge = 1.5f * hv * (1f - sel);   // label slides slightly on hover
            TAB_ICONS[i].draw(g, tx + 10 + (int) nudge, ty + 5, Ui.argb(fg, a), Ui.argb(0x5C48CC, a));
            txt(g, TABS[i], tx + 29 + (int) nudge, ty + 7, fg);
            hits.add(new Hit(tx, ty, sbW, 22, () -> setTab(idx), key(9, "tab", i, 0)));
        }
        Ui.rrect(g, px + 16, py + ph - 40, sbW - 16, 0.5f, 0.25f, Ui.argb(0xFFFFFF, 0.12f * a));
        float pulse = Settings.d.animations ? 0.75f + 0.25f * (float) Math.sin(t * 3f) : 1f;
        Ui.circle(g, px + 20f, py + ph - 26f, 3.2f, Ui.argb(Ui.GREEN, a * pulse));
        txt(g, "Ready", px + 28, py + ph - 30, Ui.TEXT);
        txt(g, "v0.4.0", px + 16, py + ph - 19, Ui.TEXT2);

        // content card + header (the header text fades when you change tab)
        Ui.gradPanel(g, cardX, cardY, cardW, cardH, 12, 0x343646, 0x1F2129, 0.93f * a, Ui.argb(0xFFFFFF, 0.06f * a), 0.5f);
        inContent = true;
        TAB_ICONS[tab].draw(g, cx, cardY + 12, Ui.argb(Ui.TEXT, anim()), Ui.argb(0x2A2C35, anim()));
        txt(g, TABS[tab], cx + 20, cardY + 9, Ui.TEXT);
        txt(g, SUBS[tab], cx + 20, cardY + 21, Ui.TEXT2);
        inContent = false;
        iconButton(g, mx, my, cardX + cardW - 12 - 20, cardY + 9, 20, "close", Icons::close, Ui.TEXT2, this::onClose);
        for (int i = 0; i < 12; i++) {
            Ui.rrect(g, cx + cw * i / 12f, cardY + hdrH - 3, cw / 12f + 0.6f, 0.75f, 0.2f,
                    Ui.argb(Ui.lerp(0x9886FF, 0x5C48CC, i / 11f), (1f - i / 12f) * 0.65f * a));
        }

        inContent = true;
        switch (tab) {
            case TAB_WAYPOINTS -> drawWaypoints(g, mx, my);
            case TAB_PRICE -> drawPrice(g, mx, my);
            case TAB_MARKET -> drawMarket(g);
            case TAB_CALC -> drawCalc(g);
            case TAB_MACROS -> drawMacros(g, mx, my);
            case TAB_PVP -> drawPvp(g, mx, my);
            case TAB_HUD -> drawHudTab(g, mx, my);
            default -> drawSettings(g, mx, my);
        }
        inContent = false;
    }

    /** Filtered + sorted list. Only rebuilt when prices, search, sort or favorites change. */
    private List<PriceBook.ItemEntry> filtered() {
        if (listVersion == PriceBook.version && listSort == sort && listFav == favOnly && listQuery.equals(query)) {
            return listCache;
        }
        listVersion = PriceBook.version;
        listSort = sort;
        listFav = favOnly;
        listQuery = query;
        String q = query.toLowerCase(Locale.ROOT).trim();
        List<PriceBook.ItemEntry> l = new ArrayList<>();
        for (PriceBook.ItemEntry e : PriceBook.entries()) {
            if (favOnly && !e.favorite) continue;
            if (!q.isEmpty()) {
                boolean m = (e.name != null && e.name.toLowerCase(Locale.ROOT).contains(q))
                        || (e.id != null && e.id.contains(q));
                if (!m) continue;
            }
            l.add(e);
        }
        Comparator<PriceBook.ItemEntry> cmp;
        if (sort == 1) {
            cmp = (x, y) -> Double.compare(y.price, x.price);
        } else if (sort == 2) {
            cmp = (x, y) -> {
                Double cx2 = PriceBook.changePct(x);
                Double cy2 = PriceBook.changePct(y);
                return Double.compare(cy2 == null ? -9999 : cy2, cx2 == null ? -9999 : cx2);
            };
        } else {
            cmp = (x, y) -> String.valueOf(x.name).compareToIgnoreCase(String.valueOf(y.name));
        }
        l.sort(cmp);
        listCache = l;
        return l;
    }

    private PriceBook.ItemEntry selectedEntry() {
        if (selected == null) return null;
        if (selVersion == PriceBook.version && selected.equals(selId)) return selCache;
        selVersion = PriceBook.version;
        selId = selected;
        selCache = null;
        for (PriceBook.ItemEntry e : PriceBook.entries()) {
            if (e.id != null && e.id.equals(selected)) selCache = e;
        }
        return selCache;
    }

    private static String priceText(PriceBook.ItemEntry e) {
        if (e.priceText == null || e.priceTextFor != e.price) {
            e.priceText = money(e.price);
            e.priceTextFor = e.price;
        }
        return e.priceText;
    }

    private static String pctText(PriceBook.ItemEntry e, Double c) {
        if (e.pctText == null || e.pctVersion != PriceBook.version) {
            e.pctText = pct(c);
            e.pctVersion = PriceBook.version;
        }
        return e.pctText;
    }

    /** Gainers / losers / money makers, rebuilt only when prices change. */
    private void ensureMarket(List<PriceBook.ItemEntry> all) {
        if (marketVersion == PriceBook.version) return;
        marketVersion = PriceBook.version;
        List<PriceBook.ItemEntry> gain = new ArrayList<>();
        List<PriceBook.ItemEntry> lose = new ArrayList<>();
        List<PriceBook.ItemEntry> opp = new ArrayList<>();
        for (PriceBook.ItemEntry e : all) {
            Double c = PriceBook.changePct(e);
            if (c != null && c > 0) gain.add(e);
            else if (c != null && c < 0) lose.add(e);
            if (e.history.size() >= 3) {
                double avg = PriceBook.average(e);
                if (avg > 0 && (avg - e.price) / avg >= 0.05) opp.add(e);
            }
        }
        gain.sort((x, y) -> Double.compare(PriceBook.changePct(y), PriceBook.changePct(x)));
        lose.sort((x, y) -> Double.compare(PriceBook.changePct(x), PriceBook.changePct(y)));
        opp.sort((x, y) -> Double.compare(PriceBook.average(y) - y.price, PriceBook.average(x) - x.price));
        gainCache = gain;
        loseCache = lose;
        oppCache = opp;
    }

    // ------------------------------------------------------------ price tab

    private void drawPrice(GuiGraphicsExtractor g, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            txtR(g, "Inventory worth  " + money(InventoryValue.inventoryTotal(mc)), cardX + cardW - 12 - 20 - 10, cardY + 15, Ui.GREEN);
        }
        int bx = cx + 116;
        int by = cy + 14;
        button(g, mx, my, bx, by, 42, 16, "Name", sort == 0, () -> sort = 0);
        button(g, mx, my, bx + 46, by, 42, 16, "Price", sort == 1, () -> sort = 1);
        button(g, mx, my, bx + 92, by, 50, 16, "Change", sort == 2, () -> sort = 2);
        button(g, mx, my, bx + 146, by, 40, 16, "Favs", favOnly, () -> favOnly = !favOnly);

        PriceBook.ItemEntry sel = selectedEntry();
        List<PriceBook.ItemEntry> rows = filtered();

        int lx = cx;
        int ly = cy + 38;
        int lw = sel != null ? cw - 154 : cw;
        int lh = ch - 40;
        int rowH = 17;

        if (rows.isEmpty()) {
            txt(g, PriceBook.entries().isEmpty() ? "No prices saved yet." : "Nothing matches.", lx + 4, ly + 6, Ui.TEXT2);
            if (PriceBook.entries().isEmpty()) {
                txt(g, "Hover items that show 'Worth: $...' or open a chest.", lx + 4, ly + 18, Ui.TEXT2);
            }
        }
        double maxScroll = Math.max(0, rows.size() * rowH - lh);
        if (scroll > maxScroll) scroll = maxScroll;
        if (scrollTarget > maxScroll) scrollTarget = maxScroll;

        g.enableScissor(lx, ly, lx + lw, ly + lh);
        for (int i = 0; i < rows.size(); i++) {
            PriceBook.ItemEntry e = rows.get(i);
            int ry = ly + i * rowH - (int) scroll;
            if (ry + rowH < ly || ry > ly + lh) continue;
            boolean isSel = e.id != null && e.id.equals(selected);
            boolean visible = ry >= ly && ry + rowH <= ly + lh;
            boolean hov = visible && Ui.in(mx, my, lx, ry, lw, rowH);
            float hvr = glide(key(7, String.valueOf(e.id), 0, 0), hov);
            float selA = glide(key(8, String.valueOf(e.id), 0, 0), isSel);
            if (selA > 0.02f) Ui.rrect(g, lx, ry, lw - 6, rowH - 1, 6, Ui.argb(Ui.PURPLE, 0.55f * selA * anim()));
            else if (hvr > 0.02f) Ui.rrect(g, lx, ry, lw - 6, rowH - 1, 6, Ui.argb(Ui.PANEL, hvr * anim()));
            Icons.star(g, lx + 3, ry + 2, Ui.argb(e.favorite ? Ui.GOLD : 0x5A5D6B, anim()), 0);
            txt(g, trim(e.name, lw - 22 - 130), lx + 20, ry + 5, Ui.TEXT);
            txtR(g, priceText(e), lx + lw - 62, ry + 5, Ui.TEXT);
            Double c = PriceBook.changePct(e);
            txtR(g, pctText(e, c), lx + lw - 10, ry + 5, c == null ? Ui.TEXT2 : (c >= 0 ? Ui.GREEN : Ui.RED));
            if (visible) {
                final PriceBook.ItemEntry fe = e;
                hits.add(new Hit(lx + 16, ry, lw - 22, rowH, () -> selected = fe.id));
                hits.add(new Hit(lx, ry, 16, rowH, () -> PriceBook.toggleFavorite(fe)));
            }
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int barH = Math.max(14, (int) (lh * (lh / (double) (rows.size() * rowH))));
            int barY = ly + (int) ((lh - barH) * (scroll / maxScroll));
            Ui.rrect(g, lx + lw - 4, barY, 3, barH, 1.5f, Ui.argb(Ui.PURPLE, 0.8f * anim()));
        }
        if (sel != null) drawDetail(g, mx, my, sel, cx + cw - 148, ly, 148, lh);
    }

    private void drawDetail(GuiGraphicsExtractor g, int mx, int my, PriceBook.ItemEntry e, int dx, int dy, int dw, int dh) {
        Ui.panel(g, dx, dy, dw, dh, 10, Ui.argb(Ui.BG, anim()), Ui.argb(0xFFFFFF, 0.05f * anim()), 0.5f);
        int x = dx + 10;
        int y = dy + 9;
        txt(g, trim(e.name, dw - 34), x, y, Ui.TEXT);
        iconButton(g, mx, my, dx + dw - 22, dy + 6, 14, "detail-x", Icons::close, Ui.TEXT2, () -> selected = null);
        y += 12;
        txt(g, trim(e.id, dw - 20), x, y, Ui.TEXT2);
        y += 15;
        txt(g, money(e.price), x, y, Ui.PURPLE);
        y += 12;
        Double c = PriceBook.changePct(e);
        txt(g, "Change " + pct(c), x, y, c == null ? Ui.TEXT2 : (c >= 0 ? Ui.GREEN : Ui.RED));
        y += 12;
        txt(g, "Low  " + money(PriceBook.min(e)), x, y, Ui.TEXT2);
        y += 10;
        txt(g, "High " + money(PriceBook.max(e)), x, y, Ui.TEXT2);
        y += 10;
        txt(g, "Avg  " + money(PriceBook.average(e)), x, y, Ui.TEXT2);
        y += 10;
        txt(g, "Scans " + e.history.size() + " / " + ago(e.updated), x, y, Ui.TEXT2);
        y += 14;

        int gh = dy + dh - 28 - y;
        if (gh >= 20 && e.history.size() >= 2) {
            int gw = dw - 20;
            int n = Math.min(e.history.size(), 40);
            int start = e.history.size() - n;
            double lo = Double.MAX_VALUE;
            double hi = 0;
            for (int i = start; i < e.history.size(); i++) {
                double p = e.history.get(i).price;
                lo = Math.min(lo, p);
                hi = Math.max(hi, p);
            }
            float px0 = 0, py0 = 0;
            for (int i = 0; i < n; i++) {
                double p = e.history.get(start + i).price;
                double f = hi > lo ? (p - lo) / (hi - lo) : 0.5;
                float gx = x + (n == 1 ? 0 : i * (gw / (float) (n - 1)));
                float gy = y + gh - 3 - (float) (f * (gh - 8));
                if (i > 0) Ui.line(g, px0, py0, gx, gy, 1.1f, Ui.argb(Ui.PURPLE, anim()));
                px0 = gx;
                py0 = gy;
            }
            Ui.circle(g, px0, py0, 2.2f, Ui.argb(0xFFFFFF, anim()));
        } else if (e.history.size() < 2) {
            txt(g, "Needs 2+ scans for a graph", x, y, Ui.TEXT2);
        }
        final PriceBook.ItemEntry fe = e;
        button(g, mx, my, x, dy + dh - 24, dw - 20, 16, e.favorite ? "Unfavorite" : "Favorite", e.favorite, () -> PriceBook.toggleFavorite(fe));
    }

    // ------------------------------------------------------------ market tab

    private void drawMarket(GuiGraphicsExtractor g) {
        List<PriceBook.ItemEntry> all = PriceBook.entries();
        if (all.isEmpty()) {
            txt(g, "No prices saved yet. Hover items with a 'Worth' line,", cx, cy + 16, Ui.TEXT2);
            txt(g, "or open chests, and trends will show up here.", cx, cy + 28, Ui.TEXT2);
            return;
        }
        ensureMarket(all);
        List<PriceBook.ItemEntry> gain = gainCache;
        List<PriceBook.ItemEntry> lose = loseCache;

        int half = cw / 2;
        Ui.rrect(g, cx, cy + 12, half - 4, 76, 9, Ui.argb(Ui.PANEL, anim()));
        Ui.rrect(g, cx + half, cy + 12, half, 76, 9, Ui.argb(Ui.PANEL, anim()));
        txt(g, "Biggest gainers", cx + 10, cy + 18, Ui.GREEN);
        txt(g, "Biggest losers", cx + half + 10, cy + 18, Ui.RED);
        for (int i = 0; i < 5; i++) {
            int y = cy + 32 + i * 11;
            if (i < gain.size()) {
                PriceBook.ItemEntry e = gain.get(i);
                txt(g, trim(e.name, half - 80), cx + 10, y, Ui.TEXT);
                txtR(g, pct(PriceBook.changePct(e)), cx + half - 14, y, Ui.GREEN);
            }
            if (i < lose.size()) {
                PriceBook.ItemEntry e = lose.get(i);
                txt(g, trim(e.name, half - 80), cx + half + 10, y, Ui.TEXT);
                txtR(g, pct(PriceBook.changePct(e)), cx + cw - 10, y, Ui.RED);
            }
        }
        if (gain.isEmpty() && lose.isEmpty()) txt(g, "Prices have not changed yet.", cx + 10, cy + 32, Ui.TEXT2);

        // opportunities: current price below the average of what you scanned
        int oy = cy + 98;
        txt(g, "Money makers (priced below your scanned average)", cx, oy, Ui.GOLD);
        txt(g, "Item", cx, oy + 14, Ui.TEXT2);
        txtR(g, "Now", cx + cw - 190, oy + 14, Ui.TEXT2);
        txtR(g, "Average", cx + cw - 130, oy + 14, Ui.TEXT2);
        txtR(g, "Profit each", cx + cw - 56, oy + 14, Ui.TEXT2);
        txtR(g, "Conf.", cx + cw, oy + 14, Ui.TEXT2);
        List<PriceBook.ItemEntry> opp = oppCache;
        if (opp.isEmpty()) {
            txt(g, "None yet. Needs 3+ scans of an item.", cx, oy + 28, Ui.TEXT2);
        }
        int maxRows = Math.max(1, Math.min(6, (cy + ch - (oy + 28) - 14) / 11));
        for (int i = 0; i < Math.min(opp.size(), maxRows); i++) {
            PriceBook.ItemEntry e = opp.get(i);
            int y = oy + 28 + i * 11;
            double avg = PriceBook.average(e);
            int n = e.history.size();
            String conf = n < 5 ? "Low" : (n < 15 ? "Medium" : "High");
            txt(g, trim(e.name, cw - 250), cx, y, Ui.TEXT);
            txtR(g, money(e.price), cx + cw - 190, y, Ui.TEXT);
            txtR(g, money(avg), cx + cw - 130, y, Ui.TEXT2);
            txtR(g, money(avg - e.price), cx + cw - 56, y, Ui.GREEN);
            txtR(g, conf, cx + cw, y, n < 5 ? Ui.RED : (n < 15 ? Ui.GOLD : Ui.GREEN));
        }
        txt(g, "Estimates from your own scans only. Not a guaranteed profit.", cx, cy + ch - 10, Ui.TEXT2);
    }

    // ------------------------------------------------------------ calculator tab

    private void drawCalc(GuiGraphicsExtractor g) {
        for (int i = 0; i < 5; i++) txt(g, CALC_LABELS[i], cx, cy + 30 + i * 32, Ui.TEXT2);

        double buy = num(calcVals[0]);
        double sell = num(calcVals[1]);
        double qty = Math.max(0, num(calcVals[2]));
        double fee = num(calcVals[3]);
        double other = num(calcVals[4]);
        double keep = 1 - fee / 100.0;
        double invest = buy * qty + other;
        double revenue = sell * qty * keep;
        double profit = revenue - invest;
        double profitPct = invest > 0 ? profit / invest * 100.0 : 0;
        double breakEven = (qty > 0 && keep > 0) ? invest / (qty * keep) : 0;

        int rx = cx + 168;
        int rw = Math.max(120, cw - 168);
        Ui.panel(g, rx, cy + 22, rw, 132, 10, Ui.argb(Ui.BG, anim()), Ui.argb(0xFFFFFF, 0.05f * anim()), 0.5f);
        int y = cy + 34;
        txt(g, "Total investment", rx + 12, y, Ui.TEXT2);
        txtR(g, money(invest), rx + rw - 12, y, Ui.TEXT);
        y += 20;
        txt(g, "Expected revenue", rx + 12, y, Ui.TEXT2);
        txtR(g, money(revenue), rx + rw - 12, y, Ui.TEXT);
        y += 20;
        txt(g, "Estimated profit", rx + 12, y, Ui.TEXT2);
        txtR(g, money(profit), rx + rw - 12, y, profit >= 0 ? Ui.GREEN : Ui.RED);
        y += 20;
        txt(g, "Profit %", rx + 12, y, Ui.TEXT2);
        txtR(g, String.format(Locale.US, "%.1f%%", profitPct), rx + rw - 12, y, profit >= 0 ? Ui.GREEN : Ui.RED);
        y += 20;
        txt(g, "Break-even price", rx + 12, y, Ui.TEXT2);
        txtR(g, money(breakEven), rx + rw - 12, y, Ui.TEXT);
    }

    // ------------------------------------------------------------ macros tab

    private void drawMacros(GuiGraphicsExtractor g, int mx, int my) {
        List<MacroManager.MacroDef> ms = MacroManager.macros;
        button(g, mx, my, cx, cy + 14, 124, 16, "+ New macro", false, () -> {
            MacroManager.macros.add(new MacroManager.MacroDef());
            macroSel = MacroManager.macros.size() - 1;
            MacroManager.save();
            rebuild();
        });
        for (int i = 0; i < ms.size(); i++) {
            final int idx = i;
            int ry = cy + 36 + i * 19;
            if (ry + 18 > cy + ch) break;
            MacroManager.MacroDef d = ms.get(i);
            boolean on = i == macroSel;
            boolean hov = Ui.in(mx, my, cx, ry, 124, 17);
            if (on || hov) Ui.rrect(g, cx, ry, 124, 17, 8, Ui.argb(on ? Ui.PURPLE : Ui.PANEL, anim()));
            txt(g, trim(d.name, 96), cx + 8, ry + 5, on ? 0xFFFFFF : Ui.TEXT);
            Ui.circle(g, cx + 114f, ry + 8.5f, 3f, Ui.argb(d.enabled ? Ui.GREEN : Ui.RED, anim()));
            hits.add(new Hit(cx, ry, 124, 17, () -> {
                macroSel = idx;
                rebuild();
            }));
        }
        if (ms.isEmpty() || macroSel < 0 || macroSel >= ms.size()) {
            txt(g, "Click '+ New macro' to make one.", cx + 132, cy + 34, Ui.TEXT2);
            return;
        }

        MacroManager.MacroDef def = ms.get(macroSel);
        int ex = cx + 132;
        int ew = cw - 132;
        txt(g, "Name", ex, cy + 20, Ui.TEXT2);
        txt(g, "Key", ex + 84, cy + 20, Ui.TEXT2);
        button(g, mx, my, ex + 134, cy + 30, 46, 16, def.enabled ? "On" : "Off", def.enabled, () -> {
            def.enabled = !def.enabled;
            MacroManager.save();
        });
        txt(g, "Actions (run top to bottom)", ex, cy + 48, Ui.TEXT2);

        int rows = Math.min(def.actions.size(), maxActionRows());
        for (int i = 0; i < rows; i++) {
            final int idx = i;
            MacroManager.Action a = def.actions.get(i);
            boolean wait = "wait".equals(a.type);
            int ry = cy + 58 + i * 22;
            button(g, mx, my, ex, ry, 46, 16, wait ? "WAIT" : "CHAT", false, () -> {
                if (wait) {
                    a.type = "chat";
                } else {
                    a.type = "wait";
                    if (a.ticks <= 0) a.ticks = 20;
                }
                MacroManager.save();
                rebuild();
            });
            iconButton(g, mx, my, ex + ew - 18, ry, 16, "mx" + i, Icons::close, Ui.TEXT2, () -> {
                def.actions.remove(idx);
                MacroManager.save();
                rebuild();
            });
        }
        if (def.actions.size() > rows) txt(g, "+" + (def.actions.size() - rows) + " more actions hidden", ex, cy + 58 + rows * 22, Ui.TEXT2);
        if (def.actions.isEmpty()) txt(g, "No actions yet. Add one below.", ex, cy + 62, Ui.TEXT2);
        if (rows > 0) txt(g, "WAIT is in ticks (20 = 1 second). Chat starting with / is a command.", ex, cy + ch - 34, Ui.TEXT2);
        else txt(g, "Keys: A-Z 0-9 F1-F12 NUM0-9 SPACE RSHIFT LCTRL UP...", ex, cy + ch - 34, Ui.TEXT2);

        int by = cy + ch - 18;
        button(g, mx, my, ex, by, 48, 16, "Delete", false, () -> {
            MacroManager.macros.remove(macroSel);
            macroSel = Math.min(macroSel, MacroManager.macros.size() - 1);
            MacroManager.save();
            rebuild();
        });
        button(g, mx, my, ex + 54, by, 48, 16, "+ Chat", false, () -> {
            if (def.actions.size() < maxActionRows()) {
                MacroManager.Action n = new MacroManager.Action();
                def.actions.add(n);
                MacroManager.save();
                rebuild();
            }
        });
        button(g, mx, my, ex + 108, by, 48, 16, "+ Wait", false, () -> {
            if (def.actions.size() < maxActionRows()) {
                MacroManager.Action n = new MacroManager.Action();
                n.type = "wait";
                n.ticks = 20;
                def.actions.add(n);
                MacroManager.save();
                rebuild();
            }
        });
    }

    // ------------------------------------------------------------ waypoints tab

    private void drawWaypoints(GuiGraphicsExtractor g, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        List<Waypoints.WP> l = Waypoints.list;
        String addLabel = "Add Waypoint +";
        int aw = this.font.width(addLabel) + 22;
        button(g, mx, my, cardX + cardW - 12 - 20 - 8 - aw, cardY + 10, aw, 18, addLabel, false, () -> {
            int i = Waypoints.addHere(Minecraft.getInstance());
            if (i >= 0) wpSel = i;
            rebuild();
        });
        if (mc.player == null) txt(g, "Join a world to add waypoints.", cx, cy + ch - 10, Ui.TEXT2);

        int lw = 198;
        int rowH = 28;
        int step = 30;
        int rows = Math.max(1, (ch - 6) / step);
        scrollTarget = Math.min(scrollTarget, Math.max(0, (l.size() - rows) * step));
        int off = (int) Math.max(0, Math.min(scroll / step, Math.max(0, l.size() - rows)));
        for (int i = 0; i < rows && i + off < l.size(); i++) {
            final int idx = i + off;
            Waypoints.WP w = l.get(idx);
            int ry = cy + 12 + i * step;
            boolean on = idx == wpSel;
            boolean hov = Ui.in(mx, my, cx, ry, lw, rowH);
            float hv = glide(key(5, "wp", idx, 0), hov);
            Ui.panel(g, cx, ry, lw, rowH, 9, Ui.argb(Ui.lerp(Ui.PANEL, 0x3B3E4A, Math.max(hv, on ? 1f : 0f)), anim()),
                    Ui.argb(Ui.PURPLE, on ? 0.9f * anim() : 0f), 0.5f);
            Ui.circle(g, cx + 13f, ry + 14f, 4.6f, Ui.argb(w.color, anim()));
            txt(g, trim(w.name, lw - 74), cx + 26, ry + 5, w.enabled ? Ui.TEXT : Ui.TEXT2);
            txt(g, String.format(Locale.US, "X: %.0f  Y: %.0f  Z: %.0f", w.x, w.y, w.z), cx + 26, ry + 16, Ui.TEXT2);
            String dist = mc.player != null && Waypoints.dimKey(mc).equals(w.dim)
                    ? String.format(Locale.US, "%.0fm", Waypoints.distance(mc, w)) : "";
            txtR(g, dist, cx + lw - 28, ry + 5, Ui.TEXT2);
            hits.add(new Hit(cx, ry, lw, rowH, () -> {
                wpSel = idx;
                rebuild();
            }));
            iconButton(g, mx, my, cx + lw - 24, ry + 6, 16, "wpdel" + idx, Icons::trash, Ui.TEXT2, () -> {
                Waypoints.list.remove(idx);
                wpSel = Math.min(wpSel, Waypoints.list.size() - 1);
                Waypoints.save();
                rebuild();
            });
        }
        if (l.isEmpty()) txt(g, "No waypoints yet. Press B in game to save where you stand.", cx + 206, cy + 34, Ui.TEXT2);
        if (l.isEmpty() || wpSel < 0 || wpSel >= l.size()) return;

        Waypoints.WP w = l.get(wpSel);
        int ex = cx + 206;
        txt(g, "Name", ex, cy + 18, Ui.TEXT2);
        txt(g, "Group", ex + 106, cy + 18, Ui.TEXT2);
        txt(g, String.format(Locale.US, "XYZ  %.0f  %.0f  %.0f", w.x, w.y, w.z), ex, cy + 56, Ui.TEXT);
        txt(g, "Dimension: " + trim(w.dim.replace("ResourceKey[minecraft:dimension / ", "").replace("]", ""), cw - 206 - 70), ex, cy + 68, Ui.TEXT2);
        if (mc.player != null && Waypoints.dimKey(mc).equals(w.dim)) {
            txt(g, String.format(Locale.US, "%.0f blocks away, %s", Waypoints.distance(mc, w), Waypoints.direction(mc, w)), ex, cy + 80, Ui.GREEN);
        }
        Ui.circle(g, ex + 8f, cy + 102f, 8f, Ui.argb(w.color, anim()));
        button(g, mx, my, ex + 22, cy + 94, 52, 16, "Color", false, () -> {
            int idx = 0;
            for (int i = 0; i < Hud.PALETTE.length; i++) if (Hud.PALETTE[i] == w.color) idx = i;
            w.color = Hud.PALETTE[(idx + 1) % Hud.PALETTE.length];
            Waypoints.save();
        });
        toggle(g, mx, my, ex, cy + 118, 196, 20, "Show on minimap and HUD", w.enabled, () -> {
            w.enabled = !w.enabled;
            Waypoints.save();
        });
        txt(g, "Shown on the minimap and in the Waypoints HUD list.", ex, cy + ch - 10, Ui.TEXT2);
    }

    // ------------------------------------------------------------ PvP tab

    private void hudToggle(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String id, String label) {
        Hud.El el = Hud.els.get(id);
        if (el == null) return;
        toggle(g, mx, my, x, y, w, h, label, el.enabled, () -> {
            el.enabled = !el.enabled;
            if (id.equals("combo")) Settings.d.comboCounter = el.enabled;
            Hud.save();
            Settings.save();
        });
    }

    private void drawPvp(GuiGraphicsExtractor g, int mx, int my) {
        int colW = (cw - 8) / 2;
        int rh = 22;
        int step = 26;
        int y0 = cy + 12;
        String[][] left = {{"combo", "Combo counter"}, {"keys", "Keystrokes"}, {"cps", "CPS counter"}, {"ping", "Ping"}};
        String[][] right = {{"armor", "Armor status"}, {"effects", "Potion effects"}, {"fps", "FPS"}};
        for (int i = 0; i < left.length; i++) hudToggle(g, mx, my, cx, y0 + i * step, colW, rh, left[i][0], left[i][1]);
        for (int i = 0; i < right.length; i++) hudToggle(g, mx, my, cx + colW + 8, y0 + i * step, colW, rh, right[i][0], right[i][1]);
        int by = y0 + 4 * step + 6;
        button(g, mx, my, cx, by, 130, 18, "Open HUD editor", true, () -> this.minecraft.gui.setScreen(new HudEditorScreen(this)));
        txt(g, "Combo counts your hits within 2.5 seconds of each other.", cx, by + 28, Ui.TEXT2);
        txt(g, "Move and resize every element in the HUD editor.", cx, by + 40, Ui.TEXT2);
    }

    // ------------------------------------------------------------ HUD tab

    private void drawHudTab(GuiGraphicsExtractor g, int mx, int my) {
        int colW = (cw - 8) / 2;
        int n = Hud.IDS.length;
        int perCol = (n + 1) / 2;
        int rh = Math.max(14, Math.min(20, (ch - 84) / perCol - 4));
        int step = rh + 4;
        int y0 = cy + 12;
        for (int i = 0; i < n; i++) {
            int col = i / perCol;
            int row = i % perCol;
            hudToggle(g, mx, my, cx + col * (colW + 8), y0 + row * step, colW, rh, Hud.IDS[i], Hud.NAMES[i]);
        }
        int by = y0 + perCol * step + 6;
        button(g, mx, my, cx, by, 130, 18, "Open HUD editor", true, () -> this.minecraft.gui.setScreen(new HudEditorScreen(this)));
        button(g, mx, my, cx + 136, by, 90, 18, "Reset HUD", false, Hud::reset);
        int zx = cx + 236;
        txt(g, "Minimap zoom", zx, by + 5, Ui.TEXT2);
        iconButton(g, mx, my, zx + 76, by + 1, 16, "mm-", Icons::minus, Ui.TEXT, () -> {
            Settings.d.minimapBpc = Math.min(8, Settings.d.minimapBpc * 2);
            Settings.save();
        });
        txtC(g, Settings.d.minimapBpc + " blk/px", zx + 118, by + 5, Ui.TEXT);
        iconButton(g, mx, my, zx + 144, by + 1, 16, "mm+", Icons::plus, Ui.TEXT, () -> {
            Settings.d.minimapBpc = Math.max(1, Settings.d.minimapBpc / 2);
            Settings.save();
        });
        txt(g, "Minimap coordinates, detail and shading: Settings > Minimap.", cx, by + 28, Ui.TEXT2);
    }

    // ------------------------------------------------------------ settings tab

    private static final String[] SET_PAGES = {"General", "Chat", "Minimap", "Audio", "Performance"};

    private void note(String text) {
        settingsNote = text;
        settingsNoteAt = System.currentTimeMillis();
    }

    private void drawSettings(GuiGraphicsExtractor g, int mx, int my) {
        int colW = (cw - 8) / 2;
        int px0 = cx;
        for (int i = 0; i < SET_PAGES.length; i++) {
            final int idx = i;
            int w = this.font.width(SET_PAGES[i]) + 18;
            button(g, mx, my, px0, cy + 12, w, 18, SET_PAGES[i], settingsPage == i, () -> {
                settingsPage = idx;
                rebuild();
            });
            px0 += w + 5;
        }
        int y0 = cy + 40;
        switch (settingsPage) {
            case 0 -> pageGeneral(g, mx, my, colW, y0);
            case 1 -> pageChat(g, mx, my, colW, y0);
            case 2 -> pageMinimap(g, mx, my, colW, y0);
            case 3 -> pageAudio(g, mx, my, colW, y0);
            default -> pagePerformance(g, mx, my, colW, y0);
        }
    }

    private void pageGeneral(GuiGraphicsExtractor g, int mx, int my, int colW, int y0) {
        int rh = 22, step = 26;
        toggle(g, mx, my, cx, y0, colW, rh, "Fracker main menu", Settings.d.customTitle, () -> {
            Settings.d.customTitle = !Settings.d.customTitle;
            Settings.save();
        });
        toggle(g, mx, my, cx, y0 + step, colW, rh, "Grey menu theme", Settings.d.themeScreens, () -> {
            Settings.d.themeScreens = !Settings.d.themeScreens;
            Settings.save();
        });
        Hud.El coords = Hud.els.get("coords");
        if (coords != null) {
            toggle(g, mx, my, cx, y0 + 2 * step, colW, rh, "Show coordinates (HUD)", coords.enabled, () -> {
                coords.enabled = !coords.enabled;
                Hud.save();
            });
        }
        int rx = cx + colW + 8;
        sliderRow(g, mx, my, rx, y0, colW, rh, "Zoom level", 1.0 / Settings.d.zoomFactor, 1.25, 10.0,
                String.format(Locale.US, "%.1fx", 1.0 / Settings.d.zoomFactor),
                v -> Settings.d.zoomFactor = Math.round(100.0 / Math.max(1.25, v)) / 100.0);
        sliderRow(g, mx, my, rx, y0 + step, colW, rh, "Zoom speed", Settings.d.zoomSpeed, 0.1, 0.7,
                (int) Math.round(Settings.d.zoomSpeed * 100) + "%",
                v -> Settings.d.zoomSpeed = Math.round(v * 100) / 100.0);
        int hy = y0 + 3 * step + 4;
        txt(g, "Zoom: hold C  |  Inventory value: V  |  Quick waypoint: B  |  This menu: Right Shift", cx, hy, Ui.TEXT2);
        txt(g, "Change keys in Options > Controls > Fracker Client", cx, hy + 11, Ui.TEXT2);
        txt(g, "Unseen SMP Discord invite link (used by the main menu button)", cx, cy + ch - 46, Ui.TEXT2);
    }

    private void pageChat(GuiGraphicsExtractor g, int mx, int my, int colW, int y0) {
        int rh = 22, step = 26;
        Minecraft mc = Minecraft.getInstance();
        toggle(g, mx, my, cx, y0, colW, rh, "Soft chat", Settings.d.chatSoft, () -> {
            Settings.d.chatSoft = !Settings.d.chatSoft;
            Settings.save();
            ChatTweaks.apply(Minecraft.getInstance());
        });
        toggle(g, mx, my, cx, y0 + step, colW, rh, "Chat timestamps", Settings.d.chatTimestamps, () -> {
            Settings.d.chatTimestamps = !Settings.d.chatTimestamps;
            Settings.save();
        });
        toggle(g, mx, my, cx, y0 + 2 * step, colW, rh, "Mute system messages", Settings.d.chatMuteSystem, () -> {
            Settings.d.chatMuteSystem = !Settings.d.chatMuteSystem;
            Settings.save();
        });
        int rx = cx + colW + 8;
        sliderRow(g, mx, my, rx, y0, colW, rh, "Chat background", Settings.d.chatBg, 0.0, 0.8,
                Math.round(Settings.d.chatBg * 100) + "%", v -> {
                    Settings.d.chatBg = Math.round(v * 100) / 100.0;
                    ChatTweaks.apply(mc);
                });
        sliderRow(g, mx, my, rx, y0 + step, colW, rh, "Chat text", Settings.d.chatTextOpacity, 0.3, 1.0,
                Math.round(Settings.d.chatTextOpacity * 100) + "%", v -> {
                    Settings.d.chatTextOpacity = Math.round(v * 100) / 100.0;
                    ChatTweaks.apply(mc);
                });
    }

    private void pageMinimap(GuiGraphicsExtractor g, int mx, int my, int colW, int y0) {
        int rh = 22, step = 26;
        Hud.El mm = Hud.els.get("minimap");
        if (mm != null) {
            toggle(g, mx, my, cx, y0, colW, rh, "Show minimap", mm.enabled, () -> {
                mm.enabled = !mm.enabled;
                Hud.save();
            });
        }
        toggle(g, mx, my, cx, y0 + step, colW, rh, "Coordinates under minimap", Settings.d.minimapCoords, () -> {
            Settings.d.minimapCoords = !Settings.d.minimapCoords;
            Settings.save();
        });
        toggle(g, mx, my, cx, y0 + 2 * step, colW, rh, "Slope + water shading", Settings.d.minimapShading, () -> {
            Settings.d.minimapShading = !Settings.d.minimapShading;
            Settings.save();
        });
        int rx = cx + colW + 8;
        String[] names = {"Low", "Medium", "High"};
        int dt = Math.max(1, Math.min(3, Settings.d.minimapDetail));
        sliderRow(g, mx, my, rx, y0, colW, rh, "Map detail", dt, 1, 3, names[dt - 1],
                v -> Settings.d.minimapDetail = (int) Math.round(v));
        int zi = Integer.numberOfTrailingZeros(Math.max(1, Settings.d.minimapBpc));
        sliderRow(g, mx, my, rx, y0 + step, colW, rh, "Zoom out", zi, 0, 3, Settings.d.minimapBpc + " blk/px",
                v -> Settings.d.minimapBpc = 1 << (int) Math.round(v));
        int hy = y0 + 3 * step + 4;
        txt(g, "High detail is sharper and costs a little more; Low is the lightest.", cx, hy, Ui.TEXT2);
        txt(g, "Move, resize or fade the minimap in the HUD editor.", cx, hy + 11, Ui.TEXT2);
    }

    private void pageAudio(GuiGraphicsExtractor g, int mx, int my, int colW, int y0) {
        int rh = 22, step = 26;
        Minecraft mc = Minecraft.getInstance();
        toggle(g, mx, my, cx, y0, colW, rh, "Menu music", Settings.d.musicEnabled, () -> {
            Settings.d.musicEnabled = !Settings.d.musicEnabled;
            Settings.save();
        });
        int rx = cx + colW + 8;
        sliderRow(g, mx, my, rx, y0, colW, rh, "Music volume", Settings.d.musicVolume, 0.0, 1.0,
                Math.round(Settings.d.musicVolume * 100) + "%",
                v -> Settings.d.musicVolume = Math.round(v * 100) / 100.0);
        button(g, mx, my, cx, y0 + step + 4, 90, 18, "Stop music", false, () -> {
            Settings.d.musicEnabled = false;
            Settings.save();
            MenuMusic.stopNow(mc);
        });
        int hy = y0 + 2 * step + 12;
        txt(g, "Plays on the menus, fades out when you join a world, returns at the title screen.", cx, hy, Ui.TEXT2);
        txt(g, "It also follows Minecraft's own Music volume slider (Options > Music & Sounds).", cx, hy + 11, Ui.TEXT2);
        txt(g, "Song file: assets/fracker/sounds/menu_music.ogg", cx, hy + 22, Ui.TEXT2);
    }

    private void pagePerformance(GuiGraphicsExtractor g, int mx, int my, int colW, int y0) {
        int rh = 22, step = 26;
        Minecraft mc = Minecraft.getInstance();
        toggle(g, mx, my, cx, y0, colW, rh, "Menu animations", Settings.d.animations, () -> {
            Settings.d.animations = !Settings.d.animations;
            Settings.save();
        });
        toggle(g, mx, my, cx, y0 + step, colW, rh, "Smooth rounded shapes", Settings.d.smoothShapes, () -> {
            Settings.d.smoothShapes = !Settings.d.smoothShapes;
            Settings.save();
        });
        toggle(g, mx, my, cx, y0 + 2 * step, colW, rh, "Menu shadows", Settings.d.uiShadows, () -> {
            Settings.d.uiShadows = !Settings.d.uiShadows;
            Settings.save();
        });
        toggle(g, mx, my, cx, y0 + 3 * step, colW, rh, "Crisp HUD (slower)", Settings.d.crispHud, () -> {
            Settings.d.crispHud = !Settings.d.crispHud;
            Settings.save();
        });
        int rx = cx + colW + 8;
        button(g, mx, my, rx, y0, colW, 22, "FPS boost", true, () -> note(Boost.apply(mc)));
        button(g, mx, my, rx, y0 + step, colW, 18, "Restore video options", false, () -> note(Boost.restore(mc)));
        if (System.currentTimeMillis() - settingsNoteAt < 4500 && !settingsNote.isEmpty()) {
            txt(g, settingsNote, rx, y0 + step + 24, Ui.GOLD);
        }
        txt(g, String.format(Locale.US, "This menu costs about %.2f ms per frame.", uiMs), rx, y0 + step + 38, Ui.TEXT2);
        int hy = y0 + 4 * step + 4;
        txt(g, "FPS boost sets particles to minimal, clouds off, shadows/AO off, VSync off, FPS cap off,", cx, hy, Ui.TEXT2);
        txt(g, "render distance 8 and simulation distance 6. Restore puts your old values back.", cx, hy + 11, Ui.TEXT2);
    }
}
