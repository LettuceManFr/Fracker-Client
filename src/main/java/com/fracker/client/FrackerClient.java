package com.fracker.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FrackerClient implements ClientModInitializer {
    public static final String MOD_ID = "fracker";
    public static final Logger LOGGER = LoggerFactory.getLogger("Fracker");
    public static KeyMapping.Category CATEGORY;

    @Override
    public void onInitializeClient() {
        CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        ZoomHandler.init();
        MacroManager.init();
        PriceBook.init();
        InventoryValue.init();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ZoomHandler.tick(client);
            MacroManager.tick(client);
            PriceBook.tick();
            InventoryValue.tick(client);
        });
        LOGGER.info("Fracker Client loaded");
    }
}
