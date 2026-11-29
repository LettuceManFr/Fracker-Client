package com.fracker.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Simple macros loaded from config/fracker/macros.json.
 * Each macro = a key + a list of actions (chat/command or wait). Restart the game after editing the file.
 */
public final class MacroManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int MIN_GAP_TICKS = 4;  // pause after every chat/command so you don't get kicked for spam
    private static final int MAX_ACTIONS = 25;

    static class Action { String type; String text; int ticks; }
    static class MacroDef { String name; String key; boolean enabled = true; List<Action> actions = new ArrayList<>(); }
    static class MacroFile { List<MacroDef> macros = new ArrayList<>(); }
    record Entry(MacroDef def, KeyMapping mapping) {}
    static class Runner { MacroDef def; int index; int wait; }

    private static final List<Entry> entries = new ArrayList<>();
    private static final List<Runner> running = new ArrayList<>();

    private MacroManager() {}

    public static void init() {
        MacroFile file = load();
        int i = 0;
        for (MacroDef def : file.macros) {
            i++;
            if (!def.enabled || def.name == null || def.key == null) continue;
            int code = parseKey(def.key);
            if (code < 0) {
                FrackerClient.LOGGER.warn("Macro '{}' has an unknown key '{}', skipping", def.name, def.key);
                continue;
            }
            KeyMapping km = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                    "Macro " + i + ": " + def.name, InputConstants.Type.KEYSYM, code, FrackerClient.CATEGORY));
            entries.add(new Entry(def, km));
        }
        FrackerClient.LOGGER.info("Loaded {} macro(s)", entries.size());
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null) {
            running.clear();
            return;
        }
        for (Entry e : entries) {
            while (e.mapping().consumeClick()) {
                boolean already = running.stream().anyMatch(r -> r.def == e.def());
                if (!already) {
                    Runner r = new Runner();
                    r.def = e.def();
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
            } else if ("chat".equals(a.type) && a.text != null && !a.text.isBlank()) {
                if (a.text.startsWith("/")) mc.player.connection.sendCommand(a.text.substring(1));
                else mc.player.connection.sendChat(a.text);
                r.wait = MIN_GAP_TICKS;
            }
        }
    }

    private static MacroFile load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("fracker").resolve("macros.json");
        try {
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                MacroFile def = new MacroFile();
                MacroDef m = new MacroDef();
                m.name = "Example";
                m.key = "G";
                Action a = new Action();
                a.type = "chat";
                a.text = "/ah";
                m.actions.add(a);
                def.macros.add(m);
                Files.writeString(path, GSON.toJson(def));
                return def;
            }
            MacroFile f = GSON.fromJson(Files.readString(path), MacroFile.class);
            return f == null || f.macros == null ? new MacroFile() : f;
        } catch (IOException | RuntimeException ex) {
            FrackerClient.LOGGER.error("Could not read macros.json", ex);
            return new MacroFile();
        }
    }

    /** Accepts A-Z, 0-9, F1-F12. Returns -1 if unknown. */
    private static int parseKey(String s) {
        s = s.trim().toUpperCase(Locale.ROOT);
        if (s.length() == 1) {
            char c = s.charAt(0);
            if (c >= 'A' && c <= 'Z') return GLFW.GLFW_KEY_A + (c - 'A');
            if (c >= '0' && c <= '9') return GLFW.GLFW_KEY_0 + (c - '0');
        }
        if (s.matches("F([1-9]|1[0-2])")) return GLFW.GLFW_KEY_F1 + (Integer.parseInt(s.substring(1)) - 1);
        return -1;
    }
}
