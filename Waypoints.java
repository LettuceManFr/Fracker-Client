package com.fracker.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Saved waypoints (config/fracker/waypoints.json). */
public final class Waypoints {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String[] COMPASS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
    private static final String[] ARROW = {"^", "^>", ">", "v>", "v", "<v", "<", "<^"};

    static class WP {
        String name = "Waypoint";
        String group = "Default";
        double x, y, z;
        String dim = "";
        int color = 0x8875F5;
        boolean enabled = true;
    }

    static class FileData { List<WP> waypoints = new ArrayList<>(); }

    static List<WP> list = new ArrayList<>();

    private Waypoints() {}

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("fracker").resolve("waypoints.json");
    }

    static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                FileData f = GSON.fromJson(Files.readString(p), FileData.class);
                list = f == null || f.waypoints == null ? new ArrayList<>() : f.waypoints;
            }
        } catch (IOException | RuntimeException e) {
            FrackerClient.LOGGER.error("Could not read waypoints.json", e);
        }
    }

    static void save() {
        try {
            Path p = path();
            Files.createDirectories(p.getParent());
            FileData f = new FileData();
            f.waypoints = list;
            Files.writeString(p, GSON.toJson(f));
        } catch (IOException e) {
            FrackerClient.LOGGER.error("Could not save waypoints.json", e);
        }
    }

    static String dimKey(Minecraft mc) {
        return mc.level == null ? "" : mc.level.dimension().toString();
    }

    /** Creates a waypoint at the player's position. Returns its index or -1. */
    static int addHere(Minecraft mc) {
        if (mc.player == null) return -1;
        WP w = new WP();
        w.name = "Waypoint " + (list.size() + 1);
        w.x = Math.floor(mc.player.getX());
        w.y = Math.floor(mc.player.getY());
        w.z = Math.floor(mc.player.getZ());
        w.dim = dimKey(mc);
        w.color = Hud.PALETTE[list.size() % Hud.PALETTE.length];
        list.add(w);
        save();
        return list.size() - 1;
    }

    static double distance(Minecraft mc, WP w) {
        double dx = w.x - mc.player.getX();
        double dy = w.y - mc.player.getY();
        double dz = w.z - mc.player.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Compass letters (absolute) and an arrow (relative to where you are facing). */
    static String direction(Minecraft mc, WP w) {
        double dx = w.x - mc.player.getX();
        double dz = w.z - mc.player.getZ();
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = targetYaw - mc.player.getYRot();
        rel = ((rel % 360) + 540) % 360 - 180;
        int rs = (int) Math.round(rel / 45.0);
        rs = ((rs % 8) + 8) % 8;
        int cs = (int) Math.round(((targetYaw % 360) + 360) % 360 / 45.0) % 8;
        return COMPASS[cs] + " " + ARROW[rs];
    }

    /** HUD lines for the nearest enabled waypoints in this dimension. */
    static List<String> nearestLines(Minecraft mc, int max) {
        List<WP> near = new ArrayList<>();
        String dim = dimKey(mc);
        for (WP w : list) if (w.enabled && dim.equals(w.dim)) near.add(w);
        near.sort((a, b) -> Double.compare(distance(mc, a), distance(mc, b)));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(max, near.size()); i++) {
            WP w = near.get(i);
            out.add(w.name + "  " + String.format(Locale.US, "%.0fm", distance(mc, w)) + "  " + direction(mc, w));
        }
        return out;
    }
}
