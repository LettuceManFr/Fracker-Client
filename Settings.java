package com.fracker.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Simple settings saved in config/fracker/settings.json (editable without recompiling). */
public final class Settings {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static class Data {
        // Put the real Unseen SMP invite link here (or in the Settings tab). Nothing else links to Discord.
        String UNSEEN_SMP_DISCORD_URL = "INSERT_UNSEEN_SMP_DISCORD_INVITE_HERE";
        double zoomFactor = 0.25;
        double zoomSpeed = 0.35;
        int minimapBpc = 2; // blocks per minimap cell (1,2,4,8)
        boolean customTitle = true;      // use the Fracker main menu
        boolean themeScreens = true;     // grey Fracker backdrop on vanilla menus
        boolean chatSoft = true;         // calmer chat
        double chatBg = 0.25;            // chat background opacity 0..1
        double chatTextOpacity = 0.85;   // chat text opacity 0..1
        boolean chatTimestamps = true;   // small grey time before system messages
        boolean chatMuteSystem = true;   // grey system/command messages
        boolean comboCounter = true;     // count hits for the combo HUD element
        int lastTab = 1;                 // tab the Fracker menu opens on
        boolean minimapCoords = true;    // show the x y z line under the minimap
        int minimapDetail = 3;           // 1 = 44 cells, 2 = 66, 3 = 88 (sharper map, a bit more work)
        boolean minimapShading = true;   // slopes and water depth
        boolean musicEnabled = true;     // main menu music
        double musicVolume = 0.6;        // 0..1 (on top of Minecraft's own Music slider)
        boolean animations = true;       // fancy menu animations
        boolean smoothShapes = true;     // anti-aliased rounded shapes in menus (turn off for max FPS in menus)
        boolean uiShadows = true;        // soft shadows in menus
        boolean crispHud = false;        // anti-aliased shapes in the in-game HUD (slower)
        java.util.Map<String, String> boostBackup = new java.util.LinkedHashMap<>(); // options before FPS boost
        List<String> splashes = new ArrayList<>(List.of(
                "Play better.", "Check the price first!", "Lettuce be rich.", "Unseen SMP ready.", "Sell high, buy low."));
    }

    static Data d = new Data();

    private Settings() {}

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("fracker").resolve("settings.json");
    }

    public static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                Data x = GSON.fromJson(Files.readString(p), Data.class);
                if (x != null) {
                    d = x;
                    if (d.splashes == null || d.splashes.isEmpty()) d.splashes = new Data().splashes;
                    if (d.UNSEEN_SMP_DISCORD_URL == null) d.UNSEEN_SMP_DISCORD_URL = "";
                }
            } else {
                save();
            }
        } catch (IOException | RuntimeException e) {
            FrackerClient.LOGGER.error("Could not read settings.json", e);
        }
    }

    public static void save() {
        try {
            Path p = path();
            Files.createDirectories(p.getParent());
            Files.writeString(p, GSON.toJson(d));
        } catch (IOException e) {
            FrackerClient.LOGGER.error("Could not save settings.json", e);
        }
    }
}
