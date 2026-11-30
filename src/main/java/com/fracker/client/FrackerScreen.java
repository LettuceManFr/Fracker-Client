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
import java.util.List;
import java.util.Locale;

/**
 * The Fracker Click GUI (Right Shift). Tabs: Price Book, Market, Calculator, Macros, Settings.
 */
public class FrackerScreen extends Screen {
    private static final String[] TABS = {"Price", "Market", "Calc", "Macros", "Waypoints", "HUD", "Settings"};
    private static final String[] CALC_LABELS = {"Purchase price (each)", "Selling price (each)", "Quantity", "Fees (%)", "Other costs ($)"};

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final Screen parent;
    private final long opened = System.currentTimeMillis();
    private final List<Hit> hits = new ArrayList<>();
    private boolean bgDrawn;
    private int tab;
    private int px, py, pw, ph, cardX, cardW, cx, cy, cw, ch;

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
        this.tab = tab;
        this.parent = parent;
    }

    // ------------------------------------------------------------ setup

    @Override
    protected void init() {
        pw = Math.min(this.width - 24, 620);
        ph = Math.min(this.height - 24, 330);
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        cardX = px + 114;
        cardW = pw - 122;
        cx = cardX + 10;
        cw = cardW - 20;
        cy = py + 16;
        ch = ph - 32;
        rebuild();
    }

    private void setTab(int t) {
        MacroManager.save();
        Waypoints.save();
        Hud.save();
        Settings.save();
        tab = t;
        scroll = 0;
        rebuild();
    }

    private void rebuild() {
        this.clearWidgets();
        search = null;
        discordBox = null;
        Arrays.fill(calc, null);
        switch (tab) {
            case 0 -> buildPrice();
            case 2 -> buildCalc();
            case 3 -> buildMacros();
            case 4 -> buildWaypoints();
            case 6 -> buildSettings();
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
        discordBox = new EditBox(this.font, cx, cy + 118, Math.min(cw, 330), 16, Component.literal("Discord"));
        discordBox.setMaxLength(200);
        discordBox.setValue(Settings.d.UNSEEN_SMP_DISCORD_URL == null ? "" : Settings.d.UNSEEN_SMP_DISCORD_URL);
        discordBox.setResponder(v -> Settings.d.UNSEEN_SMP_DISCORD_URL = v);
        this.addRenderableWidget(discordBox);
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

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= scrollY * 16;
        if (scroll < 0) scroll = 0;
        return true;
    }

    @Override
    public void onClose() {
        MacroManager.save();
        Waypoints.save();
        Hud.save();
        Settings.save();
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

    private float anim() {
        float t = Math.min(1f, (System.currentTimeMillis() - opened) / 240f);
        return 1f - (1f - t) * (1f - t) * (1f - t);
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

    private void button(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int h, String label, boolean on, Runnable r) {
        boolean hov = Ui.in(mx, my, x, y, w, h);
        int base = on ? Ui.PURPLE : (hov ? 0x3B3E49 : Ui.PANEL);
        Ui.rrect(g, x, y, w, h, Math.min(6, h / 2), Ui.argb(base, anim()));
        txtC(g, label, x + w / 2, y + (h - 8) / 2, on ? 0xFFFFFF : Ui.TEXT);
        hits.add(new Hit(x, y, w, h, r));
    }

    // ------------------------------------------------------------ main draw

    private void drawUi(GuiGraphicsExtractor g, int mx, int my) {
        hits.clear();
        float a = anim();
        g.fill(0, 0, this.width, this.height, Ui.argb(0x0E0F12, 0.62f * a));
        Ui.rrect(g, px + 2, py + 4, pw, ph, 12, Ui.argb(0x000000, 0.30f * a));
        Ui.rrect(g, px, py, pw, ph, 12, Ui.argb(Ui.BG, 0.97f * a));

        // sidebar
        Ui.rrect(g, px + 8, py + 8, 98, ph - 16, 9, Ui.argb(Ui.BG2, a));
        txt(g, "FRACKER", px + 20, py + 18, Ui.PURPLE);
        txt(g, "v0.3.0", px + 20, py + 30, Ui.TEXT2);
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            int ty = py + 44 + i * 22;
            boolean on = tab == i;
            boolean hov = Ui.in(mx, my, px + 14, ty, 86, 20);
            if (on || hov) Ui.rrect(g, px + 14, ty, 86, 20, 7, Ui.argb(on ? Ui.PURPLE : Ui.PANEL, a));
            txt(g, TABS[i], px + 24, ty + 6, on ? 0xFFFFFF : Ui.TEXT);
            hits.add(new Hit(px + 14, ty, 86, 20, () -> setTab(idx)));
        }
        button(g, mx, my, px + 14, py + ph - 34, 86, 20, "Close", false, this::onClose);

        // content card
        Ui.rrect(g, cardX, py + 8, cardW, ph - 16, 9, Ui.argb(Ui.BG2, a));
        switch (tab) {
            case 0 -> drawPrice(g, mx, my);
            case 1 -> drawMarket(g);
            case 2 -> drawCalc(g);
            case 3 -> drawMacros(g, mx, my);
            case 4 -> drawWaypoints(g, mx, my);
            case 5 -> drawHudTab(g, mx, my);
            default -> drawSettings(g, mx, my);
        }
    }

    // ------------------------------------------------------------ price tab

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

    private void drawPrice(GuiGraphicsExtractor g, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        txt(g, "Price Book", cx, cy, Ui.TEXT);
        if (mc.player != null) {
            txtR(g, "Inventory worth: " + money(InventoryValue.inventoryTotal(mc)), cx + cw, cy, Ui.GREEN);
        }
        int bx = cx + 116;
        int by = cy + 14;
        button(g, mx, my, bx, by, 40, 16, "Name", sort == 0, () -> sort = 0);
        button(g, mx, my, bx + 44, by, 40, 16, "Price", sort == 1, () -> sort = 1);
        button(g, mx, my, bx + 88, by, 48, 16, "Change", sort == 2, () -> sort = 2);
        button(g, mx, my, bx + 140, by, 36, 16, "Favs", favOnly, () -> favOnly = !favOnly);

        PriceBook.ItemEntry sel = null;
        List<PriceBook.ItemEntry> rows = filtered();
        for (PriceBook.ItemEntry e : PriceBook.entries()) if (e.id != null && e.id.equals(selected)) sel = e;

        int lx = cx;
        int ly = cy + 38;
        int lw = sel != null ? cw - 150 : cw;
        int lh = ch - 40;
        int rowH = 16;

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
            if (isSel || hov) Ui.rrect(g, lx, ry, lw - 6, rowH - 1, 4, Ui.argb(isSel ? Ui.PURPLE : Ui.PANEL, isSel ? 0.55f * anim() : anim()));
            txt(g, e.favorite ? "*" : "-", lx + 6, ry + 4, e.favorite ? Ui.GOLD : Ui.TEXT2);
            txt(g, trim(e.name, lw - 18 - 130), lx + 18, ry + 4, Ui.TEXT);
            txtR(g, money(e.price), lx + lw - 62, ry + 4, Ui.TEXT);
            Double c = PriceBook.changePct(e);
            txtR(g, pct(c), lx + lw - 10, ry + 4, c == null ? Ui.TEXT2 : (c >= 0 ? Ui.GREEN : Ui.RED));
            if (visible) {
                final PriceBook.ItemEntry fe = e;
                hits.add(new Hit(lx + 14, ry, lw - 20, rowH, () -> selected = fe.id));
                hits.add(new Hit(lx, ry, 14, rowH, () -> PriceBook.toggleFavorite(fe)));
            }
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int barH = Math.max(14, (int) (lh * (lh / (double) (rows.size() * rowH))));
            int barY = ly + (int) ((lh - barH) * (scroll / maxScroll));
            Ui.rrect(g, lx + lw - 4, barY, 3, barH, 1, Ui.argb(Ui.PURPLE, 0.8f * anim()));
        }
        if (sel != null) drawDetail(g, mx, my, sel, cx + cw - 144, ly, 144, lh);
    }

    private void drawDetail(GuiGraphicsExtractor g, int mx, int my, PriceBook.ItemEntry e, int dx, int dy, int dw, int dh) {
        Ui.rrect(g, dx, dy, dw, dh, 8, Ui.argb(Ui.BG, anim()));
        int x = dx + 8;
        int y = dy + 8;
        txt(g, trim(e.name, dw - 30), x, y, Ui.TEXT);
        txt(g, "x", dx + dw - 12, y, Ui.TEXT2);
        hits.add(new Hit(dx + dw - 16, dy + 4, 14, 14, () -> selected = null));
        y += 11;
        txt(g, trim(e.id, dw - 16), x, y, Ui.TEXT2);
        y += 14;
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

        int gh = dy + dh - 26 - y;
        if (gh >= 20 && e.history.size() >= 2) {
            int gw = dw - 16;
            int n = Math.min(e.history.size(), 40);
            int start = e.history.size() - n;
            double lo = Double.MAX_VALUE;
            double hi = 0;
            for (int i = start; i < e.history.size(); i++) {
                double p = e.history.get(i).price;
                lo = Math.min(lo, p);
                hi = Math.max(hi, p);
            }
            int bw = Math.max(1, gw / n);
            for (int i = 0; i < n; i++) {
                double p = e.history.get(start + i).price;
                double f = hi > lo ? (p - lo) / (hi - lo) : 0.5;
                int bh = 4 + (int) (f * (gh - 4));
                int bx = x + i * bw;
                g.fill(bx, y + gh - bh, bx + Math.max(1, bw - (bw > 2 ? 1 : 0)), y + gh, Ui.argb(Ui.PURPLE, anim()));
            }
        } else if (e.history.size() < 2) {
            txt(g, "Needs 2+ scans for a graph", x, y, Ui.TEXT2);
        }
        final PriceBook.ItemEntry fe = e;
        button(g, mx, my, x, dy + dh - 22, dw - 16, 16, e.favorite ? "Unfavorite" : "Favorite", e.favorite, () -> PriceBook.toggleFavorite(fe));
    }

    // ------------------------------------------------------------ market tab

    private void drawMarket(GuiGraphicsExtractor g) {
        txt(g, "Market (from prices you scanned)", cx, cy, Ui.TEXT);
        List<PriceBook.ItemEntry> all = PriceBook.entries();
        if (all.isEmpty()) {
            txt(g, "No prices saved yet. Hover items with a 'Worth' line,", cx, cy + 20, Ui.TEXT2);
            txt(g, "or open chests, and trends will show up here.", cx, cy + 32, Ui.TEXT2);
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
        txt(g, "Biggest gainers", cx, cy + 16, Ui.GREEN);
        txt(g, "Biggest losers", cx + half, cy + 16, Ui.RED);
        for (int i = 0; i < 5; i++) {
            int y = cy + 28 + i * 11;
            if (i < gain.size()) {
                PriceBook.ItemEntry e = gain.get(i);
                txt(g, trim(e.name, half - 62), cx, y, Ui.TEXT);
                txtR(g, pct(PriceBook.changePct(e)), cx + half - 10, y, Ui.GREEN);
            }
            if (i < lose.size()) {
                PriceBook.ItemEntry e = lose.get(i);
                txt(g, trim(e.name, half - 62), cx + half, y, Ui.TEXT);
                txtR(g, pct(PriceBook.changePct(e)), cx + cw, y, Ui.RED);
            }
        }
        if (gain.isEmpty() && lose.isEmpty()) txt(g, "Prices have not changed yet.", cx, cy + 28, Ui.TEXT2);

        // opportunities: current price below the average of what you scanned
        int oy = cy + 92;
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
        txt(g, "Profit Calculator", cx, cy, Ui.TEXT);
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

        int rx = cx + 160;
        int rw = Math.max(120, cw - 160);
        Ui.rrect(g, rx, cy + 22, rw, 130, 8, Ui.argb(Ui.BG, anim()));
        int y = cy + 32;
        txt(g, "Total investment", rx + 10, y, Ui.TEXT2);
        txtR(g, money(invest), rx + rw - 10, y, Ui.TEXT);
        y += 20;
        txt(g, "Expected revenue", rx + 10, y, Ui.TEXT2);
        txtR(g, money(revenue), rx + rw - 10, y, Ui.TEXT);
        y += 20;
        txt(g, "Estimated profit", rx + 10, y, Ui.TEXT2);
        txtR(g, money(profit), rx + rw - 10, y, profit >= 0 ? Ui.GREEN : Ui.RED);
        y += 20;
        txt(g, "Profit %", rx + 10, y, Ui.TEXT2);
        txtR(g, String.format(Locale.US, "%.1f%%", profitPct), rx + rw - 10, y, profit >= 0 ? Ui.GREEN : Ui.RED);
        y += 20;
        txt(g, "Break-even price", rx + 10, y, Ui.TEXT2);
        txtR(g, money(breakEven), rx + rw - 10, y, Ui.TEXT);
        y += 20;
    }

    // ------------------------------------------------------------ macros tab

    private void drawMacros(GuiGraphicsExtractor g, int mx, int my) {
        txt(g, "Macros", cx, cy, Ui.TEXT);
        List<MacroManager.MacroDef> ms = MacroManager.macros;
        button(g, mx, my, cx, cy + 14, 124, 16, "+ New macro", false, () -> {
            MacroManager.macros.add(new MacroManager.MacroDef());
            macroSel = MacroManager.macros.size() - 1;
            MacroManager.save();
            rebuild();
        });
        for (int i = 0; i < ms.size(); i++) {
            final int idx = i;
            int ry = cy + 36 + i * 18;
            if (ry + 18 > cy + ch) break;
            MacroManager.MacroDef d = ms.get(i);
            boolean on = i == macroSel;
            boolean hov = Ui.in(mx, my, cx, ry, 124, 16);
            if (on || hov) Ui.rrect(g, cx, ry, 124, 16, 5, Ui.argb(on ? Ui.PURPLE : Ui.PANEL, anim()));
            txt(g, trim(d.name, 96), cx + 6, ry + 4, on ? 0xFFFFFF : Ui.TEXT);
            txt(g, d.enabled ? "+" : "-", cx + 114, ry + 4, d.enabled ? Ui.GREEN : Ui.RED);
            hits.add(new Hit(cx, ry, 124, 16, () -> {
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
            button(g, mx, my, ex + ew - 18, ry, 16, 16, "x", false, () -> {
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

    private void buildWaypoints() {
        List<Waypoints.WP> l = Waypoints.list;
        if (wpSel >= l.size()) wpSel = l.size() - 1;
        if (wpSel < 0) return;
        Waypoints.WP w = l.get(wpSel);
        int ex = cx + 150;
        EditBox name = new EditBox(this.font, ex, cy + 30, 76, 16, Component.literal("Name"));
        name.setMaxLength(32);
        name.setValue(w.name == null ? "" : w.name);
        name.setResponder(v -> w.name = v);
        this.addRenderableWidget(name);
        EditBox group = new EditBox(this.font, ex + 82, cy + 30, 76, 16, Component.literal("Group"));
        group.setMaxLength(24);
        group.setValue(w.group == null ? "" : w.group);
        group.setResponder(v -> w.group = v);
        this.addRenderableWidget(group);
    }

    private void drawWaypoints(GuiGraphicsExtractor g, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        txt(g, "Waypoints", cx, cy, Ui.TEXT);
        List<Waypoints.WP> l = Waypoints.list;
        button(g, mx, my, cx, cy + 14, 142, 16, "+ Add waypoint here", false, () -> {
            int i = Waypoints.addHere(Minecraft.getInstance());
            if (i >= 0) wpSel = i;
            rebuild();
        });
        if (mc.player == null) txt(g, "Join a world to add waypoints.", cx, cy + 34, Ui.TEXT2);
        int rows = Math.max(1, (ch - 40) / 18);
        int off = (int) Math.max(0, Math.min(scroll / 18, Math.max(0, l.size() - rows)));
        for (int i = 0; i < rows && i + off < l.size(); i++) {
            final int idx = i + off;
            Waypoints.WP w = l.get(idx);
            int ry = cy + 36 + i * 18;
            boolean on = idx == wpSel;
            boolean hov = Ui.in(mx, my, cx, ry, 142, 16);
            if (on || hov) Ui.rrect(g, cx, ry, 142, 16, 5, Ui.argb(on ? Ui.PURPLE : Ui.PANEL, anim()));
            Ui.rrect(g, cx + 4, ry + 4, 8, 8, 3, Ui.argb(w.color, anim()));
            String dist = mc.player != null && Waypoints.dimKey(mc).equals(w.dim)
                    ? String.format(Locale.US, "%.0fm", Waypoints.distance(mc, w)) : "";
            txt(g, trim(w.name, 142 - 22 - this.font.width(dist) - 6), cx + 16, ry + 4, w.enabled ? (on ? 0xFFFFFF : Ui.TEXT) : Ui.TEXT2);
            txtR(g, dist, cx + 138, ry + 4, on ? 0xFFFFFF : Ui.TEXT2);
            hits.add(new Hit(cx, ry, 142, 16, () -> {
                wpSel = idx;
                rebuild();
            }));
        }
        if (l.isEmpty() || wpSel < 0 || wpSel >= l.size()) {
            txt(g, "No waypoints yet.", cx + 150, cy + 34, Ui.TEXT2);
            return;
        }
        Waypoints.WP w = l.get(wpSel);
        int ex = cx + 150;
        txt(g, "Name", ex, cy + 20, Ui.TEXT2);
        txt(g, "Group", ex + 82, cy + 20, Ui.TEXT2);
        txt(g, String.format(Locale.US, "XYZ  %.0f  %.0f  %.0f", w.x, w.y, w.z), ex, cy + 54, Ui.TEXT);
        txt(g, "Dimension: " + trim(w.dim.replace("ResourceKey[minecraft:dimension / ", "").replace("]", ""), cw - 150 - 70), ex, cy + 66, Ui.TEXT2);
        if (mc.player != null && Waypoints.dimKey(mc).equals(w.dim)) {
            txt(g, String.format(Locale.US, "%.0f blocks away, %s", Waypoints.distance(mc, w), Waypoints.direction(mc, w)), ex, cy + 78, Ui.GREEN);
        }
        Ui.rrect(g, ex, cy + 94, 16, 16, 4, Ui.argb(w.color, anim()));
        button(g, mx, my, ex + 22, cy + 94, 52, 16, "Color", false, () -> {
            int idx = 0;
            for (int i = 0; i < Hud.PALETTE.length; i++) if (Hud.PALETTE[i] == w.color) idx = i;
            w.color = Hud.PALETTE[(idx + 1) % Hud.PALETTE.length];
            Waypoints.save();
        });
        button(g, mx, my, ex + 80, cy + 94, 44, 16, w.enabled ? "On" : "Off", w.enabled, () -> {
            w.enabled = !w.enabled;
            Waypoints.save();
        });
        button(g, mx, my, ex, cy + 116, 52, 16, "Delete", false, () -> {
            Waypoints.list.remove(wpSel);
            wpSel = Math.min(wpSel, Waypoints.list.size() - 1);
            Waypoints.save();
            rebuild();
        });
        txt(g, "Shown on the minimap and in the Waypoints HUD list.", ex, cy + ch - 10, Ui.TEXT2);
    }

    // ------------------------------------------------------------ HUD tab

    private void drawHudTab(GuiGraphicsExtractor g, int mx, int my) {
        txt(g, "HUD elements", cx, cy, Ui.TEXT);
        for (int i = 0; i < Hud.IDS.length; i++) {
            final String id = Hud.IDS[i];
            Hud.El el = Hud.els.get(id);
            if (el == null) continue;
            int ry = cy + 16 + i * 19;
            txt(g, Hud.NAMES[i], cx, ry + 4, Ui.TEXT);
            button(g, mx, my, cx + 124, ry, 38, 16, el.enabled ? "On" : "Off", el.enabled, () -> {
                el.enabled = !el.enabled;
                Hud.save();
            });
        }
        int rx = cx + 184;
        button(g, mx, my, rx, cy + 16, 120, 18, "Open HUD editor", true,
                () -> this.minecraft.gui.setScreen(new HudEditorScreen(this)));
        button(g, mx, my, rx, cy + 38, 120, 16, "Reset HUD", false, Hud::reset);
        txt(g, "Minimap zoom", rx, cy + 66, Ui.TEXT2);
        button(g, mx, my, rx, cy + 78, 18, 16, "-", false, () -> {
            Settings.d.minimapBpc = Math.min(8, Settings.d.minimapBpc * 2);
            Settings.save();
        });
        txtC(g, Settings.d.minimapBpc + " blk/px", rx + 58, cy + 82, Ui.TEXT);
        button(g, mx, my, rx + 102, cy + 78, 18, 16, "+", false, () -> {
            Settings.d.minimapBpc = Math.max(1, Settings.d.minimapBpc / 2);
            Settings.save();
        });
        txt(g, "The editor lets you move, resize and", rx, cy + 104, Ui.TEXT2);
        txt(g, "recolor every element.", rx, cy + 115, Ui.TEXT2);
    }

    // ------------------------------------------------------------ settings tab

    private void drawSettings(GuiGraphicsExtractor g, int mx, int my) {
        txt(g, "Settings", cx, cy, Ui.TEXT);
        // zoom level
        txt(g, "Zoom level", cx, cy + 30, Ui.TEXT2);
        button(g, mx, my, cx + 110, cy + 26, 18, 16, "-", false, () -> {
            Settings.d.zoomFactor = Math.min(0.8, Math.round((Settings.d.zoomFactor + 0.05) * 100) / 100.0);
            Settings.save();
        });
        txtC(g, String.format(Locale.US, "%.1fx", 1.0 / Settings.d.zoomFactor), cx + 150, cy + 30, Ui.TEXT);
        button(g, mx, my, cx + 172, cy + 26, 18, 16, "+", false, () -> {
            Settings.d.zoomFactor = Math.max(0.1, Math.round((Settings.d.zoomFactor - 0.05) * 100) / 100.0);
            Settings.save();
        });
        // zoom speed
        txt(g, "Zoom speed", cx, cy + 54, Ui.TEXT2);
        button(g, mx, my, cx + 110, cy + 50, 18, 16, "-", false, () -> {
            Settings.d.zoomSpeed = Math.max(0.1, Math.round((Settings.d.zoomSpeed - 0.05) * 100) / 100.0);
            Settings.save();
        });
        txtC(g, (int) Math.round(Settings.d.zoomSpeed * 100) + "%", cx + 150, cy + 54, Ui.TEXT);
        button(g, mx, my, cx + 172, cy + 50, 18, 16, "+", false, () -> {
            Settings.d.zoomSpeed = Math.min(0.7, Math.round((Settings.d.zoomSpeed + 0.05) * 100) / 100.0);
            Settings.save();
        });
        txt(g, "Zoom: hold C   |   Inventory value: V   |   This menu: Right Shift", cx, cy + 76, Ui.TEXT2);
        txt(g, "(change keys in Options > Controls > Fracker Client)", cx, cy + 87, Ui.TEXT2);
        txt(g, "Unseen SMP Discord invite link (used by the main menu button)", cx, cy + 105, Ui.TEXT2);
    }
}
