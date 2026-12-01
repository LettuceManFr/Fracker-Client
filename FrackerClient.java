package com.fracker.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FrackerClient implements ClientModInitializer {
    public static final String MOD_ID = "fracker";
    public static final Logger LOGGER = LoggerFactory.getLogger("Fracker");
    public static KeyMapping.Category CATEGORY;
    private static KeyMapping openKey;
    private static KeyMapping waypointKey;

    @Override
    public void onInitializeClient() {
        Settings.load();
        CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        ZoomHandler.init();
        MacroManager.init();
        PriceBook.init();
        InventoryValue.init();
        Waypoints.load();
        Hud.load();
        Hud.initCombo();
        Theme.init();
        ChatTweaks.init();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), (graphics, deltaTracker) -> Hud.render(graphics));
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.fracker.open_gui", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY));
        waypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.fracker.quick_waypoint", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ZoomHandler.tick(client);
            MacroManager.tick(client);
            PriceBook.tick();
            InventoryValue.tick(client);
            Hud.tick(client);
            ChatTweaks.tick(client);
            MenuMusic.tick(client);
            while (openKey.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(new FrackerScreen(Settings.d.lastTab, null));
            }
            while (waypointKey.consumeClick()) {
                if (client.gui.screen() == null && client.player != null) {
                    int i = Waypoints.addHere(client);
                    if (i >= 0) client.player.sendSystemMessage(Component.literal("Saved waypoint: " + Waypoints.list.get(i).name));
                }
            }
        });

        // Replace the vanilla main menu with the Fracker one.
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof TitleScreen && Settings.d.customTitle) {
                client.execute(() -> {
                    if (client.gui.screen() == screen) client.gui.setScreen(new FrackerTitleScreen());
                });
            }
        });
        LOGGER.info("Fracker Client loaded");
    }
}
