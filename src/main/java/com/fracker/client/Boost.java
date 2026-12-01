package com.fracker.client;

import net.minecraft.client.Minecraft;

/**
 * One-click "FPS boost": sets Minecraft's own video options to fast values and remembers the old ones so
 * you can restore them. Options are changed by name, so one that does not exist in this version is simply skipped.
 */
final class Boost {
    // option name, boosted value
    private static final String[][] PLAN = {
            {"particles", "MINIMAL"},
            {"cloudStatus", "OFF"},
            {"entityShadows", "false"},
            {"ambientOcclusion", "false"},
            {"biomeBlendRadius", "1"},
            {"renderDistance", "8"},
            {"simulationDistance", "6"},
            {"enableVsync", "false"},
            {"framerateLimit", "260"},
            {"entityDistanceScaling", "0.75"},
    };

    private Boost() {}

    static String apply(Minecraft mc) {
        int ok = 0;
        Object o = mc.options;
        for (String[] pair : PLAN) {
            try {
                Object opt = o.getClass().getMethod(pair[0]).invoke(o);
                Object cur = opt.getClass().getMethod("get").invoke(opt);
                Object val = coerce(cur, pair[1]);
                if (val == null) continue;
                if (!Settings.d.boostBackup.containsKey(pair[0])) {
                    Settings.d.boostBackup.put(pair[0], text(cur));
                }
                if (!cur.equals(val)) opt.getClass().getMethod("set", Object.class).invoke(opt, val);
                ok++;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // option missing or renamed in this version: skip it
            }
        }
        Settings.save();
        saveOptions(mc);
        return ok == 0 ? "No video options could be changed" : "FPS boost applied (" + ok + " options)";
    }

    static String restore(Minecraft mc) {
        if (Settings.d.boostBackup.isEmpty()) return "Nothing to restore";
        int ok = 0;
        Object o = mc.options;
        for (var e : Settings.d.boostBackup.entrySet()) {
            try {
                Object opt = o.getClass().getMethod(e.getKey()).invoke(o);
                Object cur = opt.getClass().getMethod("get").invoke(opt);
                Object val = coerce(cur, e.getValue());
                if (val == null) continue;
                if (!cur.equals(val)) opt.getClass().getMethod("set", Object.class).invoke(opt, val);
                ok++;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // skip
            }
        }
        Settings.d.boostBackup.clear();
        Settings.save();
        saveOptions(mc);
        return "Video options restored (" + ok + ")";
    }

    private static String text(Object v) {
        return v instanceof Enum<?> e ? e.name() : String.valueOf(v);
    }

    /** Turns the text into the same type as the current value. Returns null if it does not fit. */
    private static Object coerce(Object cur, String text) {
        try {
            if (cur instanceof Boolean) return Boolean.parseBoolean(text);
            if (cur instanceof Integer) return Integer.parseInt(text);
            if (cur instanceof Double) return Double.parseDouble(text);
            if (cur instanceof Enum<?> e) {
                Object[] all = e.getDeclaringClass().getEnumConstants();
                String want = text.equalsIgnoreCase("false") ? "OFF" : text;
                for (Object c : all) if (((Enum<?>) c).name().equalsIgnoreCase(want)) return c;
                if (text.equalsIgnoreCase("false")) {
                    for (Object c : all) if (((Enum<?>) c).name().equalsIgnoreCase("NONE")) return c;
                }
            }
        } catch (RuntimeException ignored) {
            // fall through
        }
        return null;
    }

    private static void saveOptions(Minecraft mc) {
        try {
            mc.options.getClass().getMethod("save").invoke(mc.options);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // vanilla saves on exit anyway
        }
    }
}
