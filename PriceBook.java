package com.fracker.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Price scanner. Reads the "Worth: $X each" line from items (their lore / hover text)
 * and saves every price to config/fracker/prices.json with a timestamp and price history.
 */
public final class PriceBook {
    private static final Gson GSON = new GsonBuilder().create(); // compact: the file can get big
    private static final Pattern WORTH =
            Pattern.compile("Worth:\\s*\\$([0-9,]+(?:\\.[0-9]+)?)", Pattern.CASE_INSENSITIVE);
    private static final int MAX_HISTORY = 120;

    static class Observation { long time; double price; }
    static class ItemEntry {
        String id; String name; double price; long updated; boolean favorite;
        // text caches for the menus (not saved)
        transient String priceText; transient double priceTextFor = Double.NaN;
        transient String pctText; transient int pctVersion = -1;
        List<Observation> history = new ArrayList<>();
    }
    static class BookFile { Map<String, ItemEntry> items = new LinkedHashMap<>(); }

    private static BookFile book = new BookFile();
    private static boolean dirty;
    /** Goes up whenever any price changes, so menus know when to rebuild their lists. */
    static int version;
    private static List<ItemEntry> cache = new ArrayList<>();
    private static int cacheVersion = -1;
    private static int ticks;
    private static Path path;

    private PriceBook() {}

    public static void init() {
        path = FabricLoader.getInstance().getConfigDir().resolve("fracker").resolve("prices.json");
        load();
        // Also scan whatever you hover over.
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            Double p = parseWorth(lines);
            if (p != null) record(stack, p);
        });
    }

    /**
     * Price of ONE item of this stack. Reads the item's own "Worth" line first (and saves it),
     * otherwise falls back to the last price we saved for that item. Returns null if unknown.
     */
    public static Double priceOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore != null) {
            Double p = parseWorth(lore.lines());
            if (p != null) {
                record(stack, p);
                return p;
            }
        }
        ItemEntry e = book.items.get(idOf(stack));
        return e == null ? null : e.price;
    }

    private static Double parseWorth(List<Component> lines) {
        for (Component line : lines) {
            Matcher m = WORTH.matcher(line.getString());
            if (!m.find()) continue;
            try {
                return Double.parseDouble(m.group(1).replace(",", ""));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static String idOf(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static void record(ItemStack stack, double price) {
        String id = idOf(stack);
        ItemEntry entry = book.items.computeIfAbsent(id, k -> new ItemEntry());
        entry.id = id;
        entry.name = stack.getHoverName().getString();
        if (entry.history.isEmpty() || entry.price != price) {
            Observation o = new Observation();
            o.time = System.currentTimeMillis();
            o.price = price;
            entry.history.add(o);
            if (entry.history.size() > MAX_HISTORY) entry.history.remove(0);
            entry.price = price;
            entry.updated = o.time;
            dirty = true;
            version++;
        }
    }

    // ---- helpers used by the screens ----
    /** Read-only list of all items (cached until a price changes). Do not modify it. */
    static List<ItemEntry> entries() {
        if (cacheVersion != version) {
            cache = new ArrayList<>(book.items.values());
            cacheVersion = version;
        }
        return cache;
    }

    /** Percent change between the last two different prices we saw, or null if we only saw one. */
    static Double changePct(ItemEntry e) {
        int n = e.history.size();
        if (n < 2) return null;
        double prev = e.history.get(n - 2).price;
        if (prev == 0) return null;
        return (e.price - prev) / prev * 100.0;
    }

    static double average(ItemEntry e) {
        if (e.history.isEmpty()) return e.price;
        double sum = 0;
        for (Observation o : e.history) sum += o.price;
        return sum / e.history.size();
    }

    static double min(ItemEntry e) {
        double m = e.price;
        for (Observation o : e.history) m = Math.min(m, o.price);
        return m;
    }

    static double max(ItemEntry e) {
        double m = e.price;
        for (Observation o : e.history) m = Math.max(m, o.price);
        return m;
    }

    static void toggleFavorite(ItemEntry e) {
        e.favorite = !e.favorite;
        dirty = true;
        version++;
    }

    /** Saves the file a few seconds after something changed. */
    public static void tick() {
        if (!dirty || ++ticks < 600) return; // at most every 30 seconds
        ticks = 0;
        dirty = false;
        save();
    }

    private static void load() {
        try {
            if (Files.exists(path)) {
                BookFile f = GSON.fromJson(Files.readString(path), BookFile.class);
                if (f != null && f.items != null) book = f;
            }
        } catch (IOException | RuntimeException e) {
            FrackerClient.LOGGER.error("Could not read prices.json", e);
        }
    }

    /** Writes the file on a background thread so the game never stutters. */
    static void save() {
        final String json;
        try {
            json = GSON.toJson(book);
        } catch (RuntimeException e) {
            FrackerClient.LOGGER.error("Could not save prices.json", e);
            return;
        }
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                Files.createDirectories(path.getParent());
                Files.writeString(path, json);
            } catch (IOException e) {
                FrackerClient.LOGGER.error("Could not save prices.json", e);
            }
        });
    }
}
