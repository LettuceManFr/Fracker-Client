package com.fracker.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Macros saved in config/fracker/macros.json. Edit them in the Macros tab (Right Shift) -
 * changes work immediately, no restart needed.
 */
public final class MacroManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int MIN_GAP_TICKS = 4;  // pause after each chat/command so you don't get kicked for spam
    private static final int MAX_ACTIONS = 25;

    static class Action { String type = "chat"; String text = ""; int ticks = 0; }
    static class MacroDef { String name = "New macro"; String key = ""; boolean enabled = true; List<Action> actions = new ArrayList<>(); }
    static class MacroFile { List<MacroDef> macros = new ArrayList<>(); }
    static class Runner { MacroDef def; int index; int wait; }

    static List<MacroDef> macros = new ArrayList<>();
    private static final Map<MacroDef, Boolean> prevDown = new IdentityHashMap<>();
    private static final List<Runner> running = new ArrayList<>();

    private MacroManager() {}

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("fracker").resolve("macros.json");
    }

    public static void init() {
        load();
        FrackerClient.LOGGER.info("Loaded {} macro(s)", macros.size());
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null) {
            running.clear();
            return;
        }
        boolean screenOpen = mc.gui.screen() != null;
        for (MacroDef def : macros) {
            int code = def.enabled && def.key != null ? parseKey(def.key) : -1;
            boolean down = code >= 0 && InputConstants.isKeyDown(mc.getWindow(), code);
            boolean was = Boolean.TRUE.equals(prevDown.get(def));
            prevDown.put(def, down);
            if (down && !was && !screenOpen) {
                boolean already = false;
                for (Runner r : running) if (r.def == def) already = true;
                if (!already) {
                    Runner r = new Runner();
                    r.def = def;
                    running.add(r);
                }
            }
        }
        Iterator<Runner> it = running.iterator();
        while (it.hasNext()) {
            Runner r = it.next();
            if (r.wait > 0) { r.wait--; continue; }
            if (r.index >= r.def.actions.size() || r.index >= MAX_ACTIONS) { it.remove(); continue; }
            Action a = r.def.actions.get(r.index++);
            if ("wait".equals(a.type)) {
                r.wait = Math.max(0, a.ticks);
            } else if (a.text != null && !a.text.isBlank()) {
                if (a.text.startsWith("/")) mc.player.connection.sendCommand(a.text.substring(1));
                else mc.player.connection.sendChat(a.text);
                r.wait = MIN_GAP_TICKS;
            }
        }
    }

    static void load() {
        Path p = path();
        try {
            if (!Files.exists(p)) {
                MacroDef m = new MacroDef();
                m.name = "Open auction house";
                m.key = "G";
                Action a = new Action();
                a.type = "chat";
                a.text = "/ah";
                m.actions.add(a);
                macros = new ArrayList<>();
                macros.add(m);
                save();
                return;
            }
            MacroFile f = GSON.fromJson(Files.readString(p), MacroFile.class);
            macros = f == null || f.macros == null ? new ArrayList<>() : f.macros;
        } catch (IOException | RuntimeException ex) {
            FrackerClient.LOGGER.error("Could not read macros.json", ex);
            macros = new ArrayList<>();
        }
    }

    static void save() {
        try {
            Path p = path();
            Files.createDirectories(p.getParent());
            MacroFile f = new MacroFile();
            f.macros = macros;
            Files.writeString(p, GSON.toJson(f));
        } catch (IOException e) {
            FrackerClient.LOGGER.error("Could not save macros.json", e);
        }
    }

    /** A-Z, 0-9, F1-F12, NUM0-NUM9, SPACE, TAB, arrows, LSHIFT/RSHIFT, LCTRL/RCTRL, LALT/RALT. -1 if unknown. */
    static int parseKey(String s) {
        s = s.trim().toUpperCase(Locale.ROOT);
        if (s.isEmpty()) return -1;
        if (s.length() == 1) {
            char c = s.charAt(0);
            if (c >= 'A' && c <= 'Z') return GLFW.GLFW_KEY_A + (c - 'A');
            if (c >= '0' && c <= '9') return GLFW.GLFW_KEY_0 + (c - '0');
        }
        if (s.matches("F([1-9]|1[0-2])")) return GLFW.GLFW_KEY_F1 + (Integer.parseInt(s.substring(1)) - 1);
        if (s.matches("NUM[0-9]")) return GLFW.GLFW_KEY_KP_0 + (s.charAt(3) - '0');
        return switch (s) {
            case "SPACE" -> GLFW.GLFW_KEY_SPACE;
            case "TAB" -> GLFW.GLFW_KEY_TAB;
            case "UP" -> GLFW.GLFW_KEY_UP;
            case "DOWN" -> GLFW.GLFW_KEY_DOWN;
            case "LEFT" -> GLFW.GLFW_KEY_LEFT;
            case "RIGHT" -> GLFW.GLFW_KEY_RIGHT;
            case "LSHIFT" -> GLFW.GLFW_KEY_LEFT_SHIFT;
            case "RSHIFT" -> GLFW.GLFW_KEY_RIGHT_SHIFT;
            case "LCTRL" -> GLFW.GLFW_KEY_LEFT_CONTROL;
            case "RCTRL" -> GLFW.GLFW_KEY_RIGHT_CONTROL;
            case "LALT" -> GLFW.GLFW_KEY_LEFT_ALT;
            case "RALT" -> GLFW.GLFW_KEY_RIGHT_ALT;
            default -> -1;
        };
    }
}
