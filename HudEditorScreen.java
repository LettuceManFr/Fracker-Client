package com.fracker.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * HUD editor: click an element to pick it up, move the mouse, click again to drop it.
 * Use the bar at the bottom to resize, change color/opacity, or turn elements on and off.
 */
public class HudEditorScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final Screen parent;
    private final List<Hit> hits = new ArrayList<>();
    private String selected;
    private String grabbed;
    private int grabDx, grabDy;
    private double clickX, clickY;
    private String status = "";
    private long statusAt;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("HUD editor"));
        this.parent = parent;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            clickX = event.x();
            clickY = event.y();
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (Ui.in(clickX, clickY, h.x(), h.y(), h.w(), h.h())) {
                    h.action().run();
                    return true;
                }
            }
            grabbed = null; // clicking empty space drops what you are holding
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void onClose() {
        Hud.save();
        this.minecraft.gui.setScreen(parent);
    }

    private void note(String s) {
        status = s;
        statusAt = System.currentTimeMillis();
    }

    private void button(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, int label16, String label, boolean on, Runnable r) {
        boolean hov = Ui.in(mx, my, x, y, w, label16);
        Ui.rrect(g, x, y, w, label16, 6, Ui.argb(on ? Ui.PURPLE : (hov ? 0x3B3E49 : Ui.PANEL), 1f));
        g.text(this.font, label, x + (w - this.font.width(label)) / 2, y + (label16 - 8) / 2, Ui.argb(on ? 0xFFFFFF : Ui.TEXT, 1f), false);
        hits.add(new Hit(x, y, w, label16, r));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        Ui.frame();
        hits.clear();
        g.fill(0, 0, this.width, this.height, Ui.argb(0x0E0F12, 0.45f));

        // element being carried follows the mouse
        if (grabbed != null) {
            Hud.El el = Hud.els.get(grabbed);
            if (el != null) {
                el.x = Math.max(0, Math.min(mx - grabDx, this.width - Math.max(8, (int) (el.w * el.scale))));
                el.y = Math.max(0, Math.min(my - grabDy, this.height - Math.max(8, (int) (el.h * el.scale))));
            }
        }

        // elements (drawn with sample data so you can place them even when empty)
        List<Hit> elementHits = new ArrayList<>();
        for (String id : Hud.IDS) {
            Hud.El el = Hud.els.get(id);
            if (el == null) continue;
            Hud.drawElement(g, this.minecraft, id, el, true, this.width, this.height);
            int bw = Math.max(10, (int) (el.w * el.scale));
            int bh = Math.max(10, (int) (el.h * el.scale));
            boolean sel = id.equals(selected);
            int oc = sel ? Ui.argb(Ui.PURPLE, 1f) : Ui.argb(0xFFFFFF, el.enabled ? 0.35f : 0.15f);
            g.fill(el.x - 1, el.y - 1, el.x + bw + 1, el.y, oc);
            g.fill(el.x - 1, el.y + bh, el.x + bw + 1, el.y + bh + 1, oc);
            g.fill(el.x - 1, el.y, el.x, el.y + bh, oc);
            g.fill(el.x + bw, el.y, el.x + bw + 1, el.y + bh, oc);
            if (!el.enabled) g.text(this.font, Hud.NAMES[indexOf(id)] + " (off)", el.x, el.y - 10, Ui.argb(Ui.TEXT2, 1f), false);
            final String fid = id;
            elementHits.add(new Hit(el.x, el.y, bw, bh, () -> {
                if (fid.equals(grabbed)) {
                    grabbed = null;
                } else {
                    selected = fid;
                    grabbed = fid;
                    Hud.El e2 = Hud.els.get(fid);
                    grabDx = (int) clickX - e2.x;
                    grabDy = (int) clickY - e2.y;
                }
            }));
        }
        hits.addAll(elementHits);

        // bottom bar (added last so it wins clicks)
        int bw = Math.min(330, this.width - 16);
        int bx = (this.width - bw) / 2;
        int by = this.height - 62;
        Ui.rrect(g, bx, by, bw, 56, 9, Ui.argb(Ui.BG, 0.95f));
        Hud.El sel = selected == null ? null : Hud.els.get(selected);
        String title = sel == null ? "HUD editor: click an element, move it, click again to drop"
                : Hud.NAMES[indexOf(selected)];
        g.text(this.font, title, bx + 8, by + 6, Ui.argb(Ui.TEXT, 1f), false);
        if (sel != null) {
            int x = bx + 8;
            int y = by + 18;
            button(g, mx, my, x, y, 34, 14, sel.enabled ? "On" : "Off", sel.enabled, () -> sel.enabled = !sel.enabled);
            button(g, mx, my, x + 38, y, 40, 14, "Size -", false, () -> sel.scale = Math.max(0.5f, Math.round((sel.scale - 0.1f) * 10) / 10f));
            button(g, mx, my, x + 82, y, 40, 14, "Size +", false, () -> sel.scale = Math.min(3f, Math.round((sel.scale + 0.1f) * 10) / 10f));
            button(g, mx, my, x + 126, y, 42, 14, "Opac -", false, () -> sel.opacity = Math.max(0.2f, Math.round((sel.opacity - 0.1f) * 10) / 10f));
            button(g, mx, my, x + 172, y, 42, 14, "Opac +", false, () -> sel.opacity = Math.min(1f, Math.round((sel.opacity + 0.1f) * 10) / 10f));
            button(g, mx, my, x + 218, y, 42, 14, "Color", false, () -> {
                int idx = 0;
                for (int i = 0; i < Hud.PALETTE.length; i++) if (Hud.PALETTE[i] == sel.color) idx = i;
                sel.color = Hud.PALETTE[(idx + 1) % Hud.PALETTE.length];
            });
            Ui.rrect(g, x + 264, y, 14, 14, 4, Ui.argb(sel.color, 1f));
        }
        int y2 = by + 36;
        int x2 = bx + 8;
        button(g, mx, my, x2, y2, 58, 14, "Reset all", false, () -> {
            Hud.reset();
            selected = null;
            grabbed = null;
            note("HUD reset");
        });
        button(g, mx, my, x2 + 62, y2, 46, 14, "Export", false, () -> {
            Hud.exportLayout();
            note("Saved config/fracker/hud-export.json");
        });
        button(g, mx, my, x2 + 112, y2, 46, 14, "Import", false, () -> {
            note(Hud.importLayout() ? "Imported hud-import.json" : "Put hud-import.json in config/fracker");
        });
        button(g, mx, my, bx + bw - 54, y2, 46, 14, "Done", true, this::onClose);
        int sx = x2 + 164;
        if ("minimap".equals(selected)) {
            button(g, mx, my, sx, y2, 62, 14, Settings.d.minimapCoords ? "Coords: On" : "Coords: Off", Settings.d.minimapCoords, () -> {
                Settings.d.minimapCoords = !Settings.d.minimapCoords;
                Settings.save();
            });
            sx += 68;
        }
        if (System.currentTimeMillis() - statusAt < 3500 && !status.isEmpty()) {
            g.text(this.font, status, sx, y2 + 3, Ui.argb(Ui.GOLD, 1f), false);
        }
    }

    private static int indexOf(String id) {
        for (int i = 0; i < Hud.IDS.length; i++) if (Hud.IDS[i].equals(id)) return i;
        return 0;
    }
}
