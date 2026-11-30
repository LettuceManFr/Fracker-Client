package com.fracker.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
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

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private record Slider(int x, int y, int w, int h, double min, double max, DoubleConsumer set) {}

    private final Screen parent;
    private final long opened = System.currentTimeMillis();
    private final List<Hit> hits = new ArrayList<>();
    private final List<Slider> sliders = new ArrayList<>();
    private final Map<String, Float> glides = new HashMap<>();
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
        if (activeSlider != null) {
            activeSlider = null;
            Settings.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= scrollY * 16;
        if (scroll < 0) scroll = 0;
        return true;
    }

    @Override
    public void onClose() {
        saveAll();
        this.minecraft.gui.setScreen(parent);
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

    /** Open animation (0..1). */
    private float anim() {
        return Ui.ease((System.currentTimeMillis() - opened) / 260f);
    }

    /** Smooth 0..1 value that glides toward its target (hover, switches). */
    private float glide(String key, boolean on) {
        float cur = glides.getOrDefault(key, on ? 1f : 0f);
        cur += ((on ? 1f : 0f) - cur) * 0.25f;
        glides.put(key, cur);
        return cur;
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

    /** Smooth pill button. */
    private void button(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label, boolean on, Runnable r) {
        float a = anim();
        float hv = glide("b:" + label + ":" + x + ":" + y, Ui.in(mx, my, x, y, w, h));
        int base = on ? Ui.lerp(Ui.PURPLE, 0x9B8BFF, hv) : Ui.lerp(Ui.PANEL, 0x3E4150, hv);
        Ui.rrect(g, x - 0.5f, y - 0.5f, w + 1, h + 1, (h + 1) / 2f, Ui.argb(0xFFFFFF, (on ? 0.14f : 0.06f) * a));
        Ui.rrect(g, x, y, w, h, h / 2f, Ui.argb(base, a));
        txtC(g, label, x + w / 2, y + (h - 8) / 2 + 1, on ? 0xFFFFFF : Ui.TEXT);
        hits.add(new Hit(x, y, w, h, r));
    }

    /** Small square icon button. */
    private void iconButton(GuiGraphicsExtractor g, int mx, int my, int x, int y, int size, String key, Icons.Icon icon, int fg, Runnable r) {
        float a = anim();
        float hv = glide("i:" + key + ":" + x + ":" + y, Ui.in(mx, my, x, y, size, size));
        int base = Ui.lerp(Ui.PANEL, 0x3E4150, hv);
        Ui.rrect(g, x, y, size, size, size / 2.6f, Ui.argb(base, a));
        icon.draw(g, x + (size - Icons.SIZE) / 2, y + (size - Icons.SIZE) / 2, Ui.argb(Ui.lerp(fg, 0xFFFFFF, hv), a), Ui.argb(base, a));
        hits.add(new Hit(x, y, size, size, r));
    }

    /** A row with a label and a smooth animated switch. */
    private void toggle(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label, boolean value, Runnable flip) {
        float a = anim();
        float hv = glide("r:" + label + ":" + x + ":" + y, Ui.in(mx, my, x, y, w, h));
        float t = glide("t:" + label + ":" + x + ":" + y, value);
        Ui.rrect(g, x, y, w, h, 8, Ui.argb(Ui.lerp(Ui.PANEL, 0x373A45, hv), a));
        txt(g, label, x + 10, y + (h - 8) / 2 + 1, Ui.TEXT);
        int tw = 24, th = 13;
        int tx = x + w - 10 - tw;
        int ty = y + (h - th) / 2;
        Ui.rrect(g, tx, ty, tw, th, th / 2f, Ui.argb(Ui.lerp(0x4A4D5A, Ui.PURPLE, t), a));
        Ui.circle(g, tx + 6.5f + t * (tw - 13), ty + th / 2f, 4.9f, Ui.argb(0xF2F2F5, a));
        hits.add(new Hit(x, y, w, h, flip));
    }

    /** A row with a label, a draggable slider and the current value. */
    private void sliderRow(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label,
                           double v, double min, double max, String valueText, DoubleConsumer set) {
        float a = anim();
        Ui.rrect(g, x, y, w, h, 8, Ui.argb(Ui.PANEL, a));
        txt(g, label, x + 10, y + (h - 8) / 2 + 1, Ui.TEXT);
        int tx = x + (int) (w * 0.42);
        int tw = w - (tx - x) - 46;
        int ty = y + h / 2;
        double f = Math.max(0, Math.min(1, (v - min) / (max - min)));
        Ui.rrect(g, tx, ty - 1.5f, tw, 3, 1.5f, Ui.argb(0x4A4D5A, a));
        Ui.rrect(g, tx, ty - 1.5f, (float) (tw * f), 3, 1.5f, Ui.argb(Ui.PURPLE, a));
        boolean active = activeSlider != null && activeSlider.set() == set;
        float hv = glide("s:" + label, active || Ui.in(mx, my, tx - 4, y, tw + 8, h));
        Ui.circle(g, (float) (tx + tw * f), ty, 4.2f + 0.8f * hv, Ui.argb(0xF2F2F5, a));
        txtR(g, valueText, x + w - 8, y + (h - 8) / 2 + 1, Ui.TEXT2);
        sliders.add(new Slider(tx - 4, y, tw + 8, h, min, max, set));
    }

    // ------------------------------------------------------------ main draw

    private void drawUi(GuiGraphicsExtractor g, int mx, int my) {
        hits.clear();
        sliders.clear();
        float a = anim();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) g.fill(0, 0, this.width, this.height, Ui.argb(0x0E0F12, 0.62f * a));
        else Theme.background(g, this.width, this.height);

        // window
        Ui.shadow(g, px, py, pw, ph, 14, 12f, 0.7f * a);
        Ui.panel(g, px, py, pw, ph, 14, Ui.argb(Ui.BG, 0.97f * a), Ui.argb(0xFFFFFF, 0.06f * a), 0.5f);

        // sidebar: brand, tabs, status
        Ui.rrect(g, px + 14, py + 12, 22, 22, 7, Ui.argb(Ui.PURPLE, a));
        Ui.rrect(g, px + 14, py + 12, 22, 11, 7, Ui.argb(0xFFFFFF, 0.10f * a));
        txtC(g, "F", px + 25, py + 19, 0xFFFFFF);
        txt(g, "Fracker", px + 42, py + 13, Ui.TEXT);
        txt(g, "Client", px + 42, py + 24, Ui.TEXT2);
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            int ty = py + 46 + i * 24;
            int tx = px + 8;
            int tw = sbW;
            boolean on = tab == i;
            float hv = glide("tab:" + i, Ui.in(mx, my, tx, ty, tw, 22));
            float sel = glide("sel:" + i, on);
            if (sel > 0.02f || hv > 0.02f) {
                int fill = Ui.lerp(0x2A2C34, 0x3B3E4A, Math.max(sel, 0f));
                float fa = Math.max(sel, hv * 0.55f);
                Ui.panel(g, tx, ty, tw, 22, 11, Ui.argb(fill, fa * a), Ui.argb(0xFFFFFF, 0.07f * sel * a), 0.5f);
            }
            int fg = Ui.lerp(Ui.TEXT2, 0xFFFFFF, Math.max(sel, hv));
            TAB_ICONS[i].draw(g, tx + 10, ty + 5, Ui.argb(fg, a), Ui.argb(0x3B3E4A, a));
            txt(g, TABS[i], tx + 29, ty + 7, fg);
            hits.add(new Hit(tx, ty, tw, 22, () -> setTab(idx)));
        }
        Ui.rrect(g, px + 16, py + ph - 40, sbW - 16, 0.5f, 0.25f, Ui.argb(0xFFFFFF, 0.10f * a));
        Ui.circle(g, px + 20f, py + ph - 26f, 3.2f, Ui.argb(Ui.GREEN, a));
        txt(g, "Ready", px + 28, py + ph - 30, Ui.TEXT);
        txt(g, "v0.3.0", px + 16, py + ph - 19, Ui.TEXT2);

        // content card + header
        Ui.panel(g, cardX, cardY, cardW, cardH, 12, Ui.argb(Ui.BG2, a), Ui.argb(0xFFFFFF, 0.05f * a), 0.5f);
        TAB_ICONS[tab].draw(g, cx, cardY + 12, Ui.argb(Ui.TEXT, a), Ui.argb(Ui.BG2, a));
        txt(g, TABS[tab], cx + 20, cardY + 9, Ui.TEXT);
        txt(g, SUBS[tab], cx + 20, cardY + 21, Ui.TEXT2);
        iconButton(g, mx, my, cardX + cardW - 12 - 20, cardY + 9, 20, "close", Icons::close, Ui.TEXT2, this::onClose);
        Ui.rrect(g, cx, cardY + hdrH - 3, cw, 0.5f, 0.25f, Ui.argb(0xFFFFFF, 0.08f * a));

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
    }

    private List<PriceBook.ItemEntry> filtered() {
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
        return l;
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

        PriceBook.ItemEntry sel = null;
        List<PriceBook.ItemEntry> rows = filtered();
        for (PriceBook.ItemEntry e : PriceBook.entries()) if (e.id != null && e.id.equals(selected)) sel = e;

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

        g.enableScissor(lx, ly, lx + lw, ly + lh);
        for (int i = 0; i < rows.size(); i++) {
            PriceBook.ItemEntry e = rows.get(i);
            int ry = ly + i * rowH - (int) scroll;
            if (ry + rowH < ly || ry > ly + lh) continue;
            boolean isSel = e.id != null && e.id.equals(selected);
            boolean visible = ry >= ly && ry + rowH <= ly + lh;
            boolean hov = visible && Ui.in(mx, my, lx, ry, lw, rowH);
            if (isSel || hov) Ui.rrect(g, lx, ry, lw - 6, rowH - 1, 6, Ui.argb(isSel ? Ui.PURPLE : Ui.PANEL, isSel ? 0.55f * anim() : anim()));
            Icons.star(g, lx + 3, ry + 2, Ui.argb(e.favorite ? Ui.GOLD : 0x5A5D6B, anim()), 0);
            txt(g, trim(e.name, lw - 22 - 130), lx + 20, ry + 5, Ui.TEXT);
            txtR(g, money(e.price), lx + lw - 62, ry + 5, Ui.TEXT);
            Double c = PriceBook.changePct(e);
            txtR(g, pct(c), lx + lw - 10, ry + 5, c == null ? Ui.TEXT2 : (c >= 0 ? Ui.GREEN : Ui.RED));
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
        List<PriceBook.ItemEntry> movers = new ArrayList<>();
        for (PriceBook.ItemEntry e : all) {
            Double c = PriceBook.changePct(e);
            if (c != null && c != 0) movers.add(e);
        }
        List<PriceBook.ItemEntry> gain = new ArrayList<>(movers);
        gain.removeIf(e -> PriceBook.changePct(e) < 0);
        gain.sort((x, y) -> Double.compare(PriceBook.changePct(y), PriceBook.changePct(x)));
        List<PriceBook.ItemEntry> lose = new ArrayList<>(movers);
        lose.removeIf(e -> PriceBook.changePct(e) > 0);
        lose.sort((x, y) -> Double.compare(PriceBook.changePct(x), PriceBook.changePct(y)));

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
        List<PriceBook.ItemEntry> opp = new ArrayList<>();
        for (PriceBook.ItemEntry e : all) {
            if (e.history.size() < 3) continue;
            double avg = PriceBook.average(e);
            if (avg > 0 && (avg - e.price) / avg >= 0.05) opp.add(e);
        }
        opp.sort((x, y) -> Double.compare(PriceBook.average(y) - y.price, PriceBook.average(x) - x.price));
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
        int off = (int) Math.max(0, Math.min(scroll / step, Math.max(0, l.size() - rows)));
        for (int i = 0; i < rows && i + off < l.size(); i++) {
            final int idx = i + off;
            Waypoints.WP w = l.get(idx);
            int ry = cy + 12 + i * step;
            boolean on = idx == wpSel;
            boolean hov = Ui.in(mx, my, cx, ry, lw, rowH);
            float hv = glide("wp:" + idx, hov);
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
    }

    // ------------------------------------------------------------ settings tab

    private void drawSettings(GuiGraphicsExtractor g, int mx, int my) {
        int colW = (cw - 8) / 2;
        int rh = 22;
        int step = 26;
        int y0 = cy + 12;
        Minecraft mc = Minecraft.getInstance();

        Hud.El coords = Hud.els.get("coords");
        if (coords != null) {
            toggle(g, mx, my, cx, y0, colW, rh, "Show coordinates", coords.enabled, () -> {
                coords.enabled = !coords.enabled;
                Hud.save();
            });
        }
        toggle(g, mx, my, cx, y0 + step, colW, rh, "Fracker main menu", Settings.d.customTitle, () -> {
            Settings.d.customTitle = !Settings.d.customTitle;
            Settings.save();
        });
        toggle(g, mx, my, cx, y0 + 2 * step, colW, rh, "Grey menu theme", Settings.d.themeScreens, () -> {
            Settings.d.themeScreens = !Settings.d.themeScreens;
            Settings.save();
        });
        toggle(g, mx, my, cx, y0 + 3 * step, colW, rh, "Soft chat", Settings.d.chatSoft, () -> {
            Settings.d.chatSoft = !Settings.d.chatSoft;
            Settings.save();
            ChatTweaks.apply(Minecraft.getInstance());
        });
        toggle(g, mx, my, cx, y0 + 4 * step, colW, rh, "Chat timestamps", Settings.d.chatTimestamps, () -> {
            Settings.d.chatTimestamps = !Settings.d.chatTimestamps;
            Settings.save();
        });
        toggle(g, mx, my, cx, y0 + 5 * step, colW, rh, "Mute system messages", Settings.d.chatMuteSystem, () -> {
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
        sliderRow(g, mx, my, rx, y0 + 2 * step, colW, rh, "Zoom level", 1.0 / Settings.d.zoomFactor, 1.25, 10.0,
                String.format(Locale.US, "%.1fx", 1.0 / Settings.d.zoomFactor),
                v -> Settings.d.zoomFactor = Math.round(100.0 / Math.max(1.25, v)) / 100.0);
        sliderRow(g, mx, my, rx, y0 + 3 * step, colW, rh, "Zoom speed", Settings.d.zoomSpeed, 0.1, 0.7,
                (int) Math.round(Settings.d.zoomSpeed * 100) + "%",
                v -> Settings.d.zoomSpeed = Math.round(v * 100) / 100.0);

        int hy = y0 + 6 * step + 4;
        txt(g, "Zoom: hold C   |   Inventory value: V   |   Quick waypoint: B   |   This menu: Right Shift", cx, hy, Ui.TEXT2);
        txt(g, "Change keys in Options > Controls > Fracker Client", cx, hy + 11, Ui.TEXT2);
        txt(g, "Unseen SMP Discord invite link (used by the main menu button)", cx, cy + ch - 46, Ui.TEXT2);
    }
}
