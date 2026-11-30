package com.fracker.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Draggable HUD elements: FPS, CPS, ping, coordinates, armor, potion effects, keystrokes,
 * minimap, waypoint list. Layout is saved in config/fracker/hud.json (edit it in the HUD editor).
 */
public final class Hud {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static class El {
        boolean enabled;
        int x = -1, y = -1;
        float scale = 1f;
        int color = 0xF2F2F5;
        float opacity = 0.9f;
        boolean placed;
        transient int w = 60, h = 20;
    }

    static class HudFile { Map<String, El> elements = new LinkedHashMap<>(); }

    static final String[] IDS = {"fps", "cps", "ping", "coords", "armor", "effects", "keys", "minimap", "waypoints",
            "speed", "clock", "memory", "combo"};
    static final String[] NAMES = {"FPS", "CPS", "Ping", "Coordinates", "Armor + durability", "Potion effects",
            "Keystrokes", "Minimap", "Waypoints", "Speed", "Clock", "Memory", "Combo counter"};
    static final int[] PALETTE = {0xF2F2F5, 0x8875F5, 0x4CC38A, 0xD0646E, 0xE8C15A, 0x4DA6FF, 0xFF9F43, 0xF368E0};
    private static final int N = 44; // minimap cells per side

    static Map<String, El> els = new LinkedHashMap<>();

    private static final ArrayDeque<Long> lmb = new ArrayDeque<>();
    private static final ArrayDeque<Long> rmb = new ArrayDeque<>();
    private static boolean lPrev, rPrev;

    // combo counter (hits in a row) and speed (blocks per second)
    static int combo, bestCombo;
    static long comboAt;
    private static double lastX, lastZ, speed;
    private static boolean haveLast;

    private static final int[] mm = new int[N * N];
    private static int mmCx, mmCz, mmBpc = 2, mmTicks;

    private Hud() {}

    /** Counts your own hits: each hit within 2.5 seconds of the last one adds to the combo. */
    static void initCombo() {
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            Minecraft mc = Minecraft.getInstance();
            if (Settings.d.comboCounter && player == mc.player
                    && entity instanceof net.minecraft.world.entity.LivingEntity) {
                long now = System.currentTimeMillis();
                if (now - comboAt > 2500) combo = 0;
                combo++;
                comboAt = now;
                if (combo > bestCombo) bestCombo = combo;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("fracker").resolve("hud.json");
    }

    static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                HudFile f = GSON.fromJson(Files.readString(p), HudFile.class);
                if (f != null && f.elements != null) els = f.elements;
            }
        } catch (IOException | RuntimeException e) {
            FrackerClient.LOGGER.error("Could not read hud.json", e);
        }
        for (String id : IDS) {
            if (!els.containsKey(id)) {
                El e = new El();
                e.enabled = id.equals("fps") || id.equals("cps") || id.equals("ping")
                        || id.equals("coords") || id.equals("minimap") || id.equals("waypoints");
                els.put(id, e);
            }
        }
    }

    static void save() {
        try {
            Path p = path();
            Files.createDirectories(p.getParent());
            HudFile f = new HudFile();
            f.elements = els;
            Files.writeString(p, GSON.toJson(f));
        } catch (IOException e) {
            FrackerClient.LOGGER.error("Could not save hud.json", e);
        }
    }

    static void reset() {
        els = new LinkedHashMap<>();
        load();
        for (El e : els.values()) e.placed = false;
        save();
    }

    static void exportLayout() {
        try {
            Path p = FabricLoader.getInstance().getConfigDir().resolve("fracker").resolve("hud-export.json");
            Files.createDirectories(p.getParent());
            HudFile f = new HudFile();
            f.elements = els;
            Files.writeString(p, GSON.toJson(f));
        } catch (IOException e) {
            FrackerClient.LOGGER.error("Could not export HUD layout", e);
        }
    }

    /** Reads config/fracker/hud-import.json. Returns false if the file is missing or broken. */
    static boolean importLayout() {
        try {
            Path p = FabricLoader.getInstance().getConfigDir().resolve("fracker").resolve("hud-import.json");
            if (!Files.exists(p)) return false;
            HudFile f = GSON.fromJson(Files.readString(p), HudFile.class);
            if (f == null || f.elements == null) return false;
            els = f.elements;
            load();
            save();
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------ per-tick work (minimap sampling)

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            haveLast = false;
            return;
        }
        double px = mc.player.getX();
        double pz = mc.player.getZ();
        if (haveLast) {
            double sp = Math.sqrt((px - lastX) * (px - lastX) + (pz - lastZ) * (pz - lastZ)) * 20.0;
            speed += (sp - speed) * 0.3;
        }
        lastX = px;
        lastZ = pz;
        haveLast = true;
        El m = els.get("minimap");
        if (m == null || !m.enabled) return;
        if (++mmTicks < 10) return;
        mmTicks = 0;
        int bpc = Math.max(1, Settings.d.minimapBpc);
        mmBpc = bpc;
        int cxp = (int) Math.floor(mc.player.getX());
        int czp = (int) Math.floor(mc.player.getZ());
        mmCx = cxp;
        mmCz = czp;
        for (int j = 0; j < N; j++) {
            for (int i = 0; i < N; i++) {
                int x = cxp + (i - N / 2) * bpc;
                int z = czp + (j - N / 2) * bpc;
                int color = 0;
                try {
                    if (mc.level.hasChunk(x >> 4, z >> 4)) {
                        int y = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                        BlockPos pos = new BlockPos(x, y, z);
                        BlockState st = mc.level.getBlockState(pos);
                        color = st.getMapColor(mc.level, pos).col;
                        if (color == 0) color = 0x101010;
                    }
                } catch (RuntimeException e) {
                    color = 0;
                }
                mm[j * N + i] = color;
            }
        }
    }

    // ------------------------------------------------------------ rendering

    /** Called every frame by the HUD registration. */
    static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        pollClicks(mc);
        if (mc.gui.hud.isHidden()) return;
        if (mc.gui.screen() instanceof HudEditorScreen) return;
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        for (String id : IDS) {
            El el = els.get(id);
            if (el != null && el.enabled) drawElement(g, mc, id, el, false, sw, sh);
        }
    }

    static void drawElement(GuiGraphicsExtractor g, Minecraft mc, String id, El el, boolean editing, int sw, int sh) {
        if (!el.placed) place(id, el, sw, sh);
        el.x = Math.max(0, Math.min(el.x, sw - 8));
        el.y = Math.max(0, Math.min(el.y, sh - 8));
        g.pose().pushMatrix();
        g.pose().translate((float) el.x, (float) el.y);
        g.pose().scale(el.scale, el.scale);
        Ui.hudScale = el.scale;
        int[] size;
        try {
            size = content(g, mc, id, el, editing);
        } finally {
            Ui.hudScale = 1f;
        }
        g.pose().popMatrix();
        el.w = size[0];
        el.h = size[1];
    }

    private static void place(String id, El el, int sw, int sh) {
        switch (id) {
            case "fps" -> { el.x = 6; el.y = 6; }
            case "cps" -> { el.x = 6; el.y = 22; }
            case "ping" -> { el.x = 6; el.y = 38; }
            case "coords" -> { el.x = 6; el.y = 54; }
            case "armor" -> { el.x = 6; el.y = 84; }
            case "keys" -> { el.x = 6; el.y = Math.max(0, sh - 76); }
            case "minimap" -> { el.x = Math.max(0, sw - 98); el.y = 6; }
            case "waypoints" -> { el.x = Math.max(0, sw - 150); el.y = 114; }
            case "speed" -> { el.x = 6; el.y = 70; }
            case "clock" -> { el.x = Math.max(0, sw - 50); el.y = Math.max(0, sh - 20); }
            case "memory" -> { el.x = Math.max(0, sw - 110); el.y = Math.max(0, sh - 20); }
            case "combo" -> { el.x = Math.max(0, sw / 2 - 30); el.y = Math.max(0, sh / 2 + 24); }
            default -> { el.x = Math.max(0, sw - 120); el.y = 150; }
        }
        el.placed = true;
    }

    private static void pollClicks(Minecraft mc) {
        long now = System.currentTimeMillis();
        boolean l = mc.options.keyAttack.isDown();
        boolean r = mc.options.keyUse.isDown();
        if (l && !lPrev) lmb.addLast(now);
        if (r && !rPrev) rmb.addLast(now);
        lPrev = l;
        rPrev = r;
    }

    private static int cps(ArrayDeque<Long> q) {
        long now = System.currentTimeMillis();
        while (!q.isEmpty() && now - q.peekFirst() > 1000) q.pollFirst();
        return q.size();
    }

    private static int[] textBox(GuiGraphicsExtractor g, Font font, El el, List<String> lines) {
        if (lines.isEmpty()) return new int[]{0, 0};
        int w = 0;
        for (String s : lines) w = Math.max(w, font.width(s));
        w += 8;
        int h = lines.size() * 10 + 4;
        Ui.panel(g, 0, 0, w, h, 4.5f, Ui.argb(0x15161B, el.opacity * 0.62f), Ui.argb(0xFFFFFF, el.opacity * 0.06f), 0.5f);
        for (int i = 0; i < lines.size(); i++) {
            g.text(font, lines.get(i), 4, 3 + i * 10, Ui.argb(el.color, Math.max(0.25f, el.opacity)), false);
        }
        return new int[]{w, h};
    }

    private static String durability(ItemStack s) {
        if (s.isEmpty()) return null;
        String name = s.getHoverName().getString();
        if (s.isDamageableItem()) return name + " " + (s.getMaxDamage() - s.getDamageValue()) + "/" + s.getMaxDamage();
        return name;
    }

    private static int[] content(GuiGraphicsExtractor g, Minecraft mc, String id, El el, boolean editing) {
        Font font = mc.font;
        boolean live = mc.player != null && mc.level != null;
        switch (id) {
            case "fps":
                return textBox(g, font, el, List.of("FPS: " + mc.getFps()));
            case "cps":
                return textBox(g, font, el, List.of("CPS: " + cps(lmb) + " | " + cps(rmb)));
            case "ping": {
                String p = "-";
                if (live) {
                    var info = mc.player.connection.getPlayerInfo(mc.player.getUUID());
                    if (info != null) p = info.getLatency() + "ms";
                }
                return textBox(g, font, el, List.of("Ping: " + p));
            }
            case "coords": {
                if (!live) return textBox(g, font, el, List.of("XYZ: 0 64 0", "Facing: north"));
                List<String> l = new ArrayList<>();
                l.add(String.format("XYZ: %d %d %d", (int) Math.floor(mc.player.getX()),
                        (int) Math.floor(mc.player.getY()), (int) Math.floor(mc.player.getZ())));
                l.add("Facing: " + mc.player.getDirection());
                return textBox(g, font, el, l);
            }
            case "armor": {
                List<String> l = new ArrayList<>();
                if (live) {
                    EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                    for (EquipmentSlot s : slots) {
                        String d = durability(mc.player.getItemBySlot(s));
                        if (d != null) l.add(d);
                    }
                    String hand = durability(mc.player.getMainHandItem());
                    if (hand != null) l.add("Hand: " + hand);
                }
                if (l.isEmpty() && editing) l.add("Armor + durability");
                return textBox(g, font, el, l);
            }
            case "effects": {
                List<String> l = new ArrayList<>();
                if (live) {
                    for (MobEffectInstance e : mc.player.getActiveEffects()) {
                        int sec = Math.max(0, e.getDuration() / 20);
                        l.add(e.getEffect().value().getDisplayName().getString() + " " + (e.getAmplifier() + 1)
                                + "  " + (e.getDuration() < 0 ? "inf" : sec / 60 + ":" + String.format("%02d", sec % 60)));
                    }
                }
                if (l.isEmpty() && editing) l.add("Potion effects");
                return textBox(g, font, el, l);
            }
            case "speed":
                return textBox(g, font, el, List.of(String.format(java.util.Locale.US, "Speed: %.1f b/s", live ? speed : 0.0)));
            case "clock":
                return textBox(g, font, el, List.of(java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))));
            case "memory": {
                Runtime rt = Runtime.getRuntime();
                long used = (rt.totalMemory() - rt.freeMemory()) / 1048576L;
                long max = rt.maxMemory() / 1048576L;
                return textBox(g, font, el, List.of("Mem: " + used + "/" + max + " MB"));
            }
            case "combo": {
                boolean active = System.currentTimeMillis() - comboAt < 2500;
                int shown = active ? combo : 0;
                return textBox(g, font, el, List.of("Combo: " + shown + "  (best " + bestCombo + ")"));
            }
            case "waypoints": {
                List<String> l = live ? Waypoints.nearestLines(mc, 5) : new ArrayList<>();
                if (l.isEmpty() && editing) l.add("Waypoints");
                return textBox(g, font, el, l);
            }
            case "keys":
                return keys(g, mc, font, el, live);
            default:
                return minimap(g, mc, font, el, live);
        }
    }

    private static void keyBox(GuiGraphicsExtractor g, Font font, El el, String label, int x, int y, int w, int h, boolean down) {
        Ui.rrect(g, x, y, w, h, 3, down ? Ui.argb(Ui.PURPLE, Math.max(0.5f, el.opacity)) : Ui.argb(0x000000, el.opacity * 0.45f));
        g.text(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2, Ui.argb(el.color, Math.max(0.3f, el.opacity)), false);
    }

    private static int[] keys(GuiGraphicsExtractor g, Minecraft mc, Font font, El el, boolean live) {
        var o = mc.options;
        keyBox(g, font, el, "W", 20, 0, 18, 18, live && o.keyUp.isDown());
        keyBox(g, font, el, "A", 0, 20, 18, 18, live && o.keyLeft.isDown());
        keyBox(g, font, el, "S", 20, 20, 18, 18, live && o.keyDown.isDown());
        keyBox(g, font, el, "D", 40, 20, 18, 18, live && o.keyRight.isDown());
        keyBox(g, font, el, "SPACE", 0, 40, 58, 12, live && o.keyJump.isDown());
        keyBox(g, font, el, "L " + cps(lmb), 0, 54, 28, 16, live && o.keyAttack.isDown());
        keyBox(g, font, el, "R " + cps(rmb), 30, 54, 28, 16, live && o.keyUse.isDown());
        return new int[]{58, 70};
    }

    private static int[] minimap(GuiGraphicsExtractor g, Minecraft mc, Font font, El el, boolean live) {
        int cell = 2;
        int size = N * cell;
        int total = size + 4;
        Ui.panel(g, 0, 0, total, total + 12, 6, Ui.argb(0x15161B, el.opacity * 0.75f), Ui.argb(0xFFFFFF, el.opacity * 0.08f), 0.5f);
        int ox = 2;
        int oy = 2;
        for (int j = 0; j < N; j++) {
            for (int i = 0; i < N; i++) {
                int c = mm[j * N + i];
                if (c == 0) continue;
                g.fill(ox + i * cell, oy + j * cell, ox + (i + 1) * cell, oy + (j + 1) * cell,
                        Ui.argb(c, Math.max(0.4f, el.opacity)));
            }
        }
        String coords = "-";
        if (live) {
            double px = mc.player.getX();
            double pz = mc.player.getZ();
            double half = size / 2.0;
            // waypoint markers (clamped to the edge)
            String dim = Waypoints.dimKey(mc);
            for (Waypoints.WP w : Waypoints.list) {
                if (!w.enabled || !dim.equals(w.dim)) continue;
                double rx = (w.x - px) / mmBpc * cell;
                double rz = (w.z - pz) / mmBpc * cell;
                double len = Math.sqrt(rx * rx + rz * rz);
                double lim = half - 4;
                if (len > lim && len > 0) {
                    rx = rx / len * lim;
                    rz = rz / len * lim;
                }
                int mx = (int) (ox + half + rx);
                int my = (int) (oy + half + rz);
                Ui.circle(g, mx, my, 2.6f, Ui.argb(w.color, 1f));
            }
            // player marker + facing direction
            double rx = (px - mmCx) / mmBpc * cell;
            double rz = (pz - mmCz) / mmBpc * cell;
            int pxm = (int) (ox + half + rx);
            int pzm = (int) (oy + half + rz);
            Ui.circle(g, pxm, pzm, 2.6f, Ui.argb(0xFFFFFF, 1f));
            double yaw = Math.toRadians(mc.player.getYRot());
            int fx = pxm + (int) Math.round(-Math.sin(yaw) * 6);
            int fz = pzm + (int) Math.round(Math.cos(yaw) * 6);
            Ui.circle(g, fx, fz, 1.6f, Ui.argb(Ui.PURPLE, 1f));
            coords = (int) Math.floor(px) + " " + (int) Math.floor(mc.player.getY()) + " " + (int) Math.floor(pz);
        }
        g.text(font, coords, 3, total + 2, Ui.argb(el.color, Math.max(0.3f, el.opacity)), false);
        return new int[]{total, total + 12};
    }
}
