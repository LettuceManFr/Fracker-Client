package com.fracker.client;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Calmer chat: dimmer chat background, softer text, muted system messages and small grey timestamps.
 * Player messages are never rewritten, only the look around them.
 */
final class ChatTweaks {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static boolean applied;
    private static boolean warned;

    private ChatTweaks() {}

    static void init() {
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
            if (overlay || !Settings.d.chatSoft) return message;
            MutableComponent out = Component.literal("");
            if (Settings.d.chatTimestamps) {
                out.append(Component.literal(LocalTime.now().format(TIME) + "  ").withStyle(ChatFormatting.DARK_GRAY));
            }
            if (Settings.d.chatMuteSystem) {
                out.append(Component.literal("").withStyle(ChatFormatting.GRAY).append(message));
            } else {
                out.append(message);
            }
            return out;
        });
    }

    /** Called every tick; applies the chat look once after start-up. */
    static void tick(Minecraft mc) {
        if (applied || mc.options == null) return;
        applied = true;
        apply(mc);
    }

    /** Pushes the chat settings into the vanilla chat options (also called when you change them in Settings). */
    static void apply(Minecraft mc) {
        if (!Settings.d.chatSoft || mc.options == null) return;
        set(mc.options, "textBackgroundOpacity", Settings.d.chatBg);
        set(mc.options, "chatOpacity", Settings.d.chatTextOpacity);
    }

    // The chat option objects are set by name so a rename in a future Minecraft version cannot break the build.
    private static void set(Object options, String name, double value) {
        try {
            Object option = options.getClass().getMethod(name).invoke(options);
            option.getClass().getMethod("set", Object.class).invoke(option, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                FrackerClient.LOGGER.warn("Could not change chat option {}: {}", name, e.toString());
            }
        }
    }
}
