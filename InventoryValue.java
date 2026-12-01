package com.fracker.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Scans every item in the inventory and in any container (chest, shulker, barrel...) you open,
 * adds up the value from each item's "Worth" price, and prints the totals in chat.
 * Press V (changeable in Controls) any time to print your inventory value.
 */
public final class InventoryValue {
    private static KeyMapping valueKey;
    private static Screen lastScreen;
    private static int wait;

    private static final class Totals {
        double value;
        int priced;
        int unpriced;
    }

    private InventoryValue() {}

    public static void init() {
        valueKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.fracker.inventory_value", InputConstants.Type.KEYSYM, InputConstants.KEY_V,
                FrackerClient.CATEGORY));
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null) {
            lastScreen = null;
            return;
        }
        while (valueKey.consumeClick()) report(mc);

        Screen s = mc.gui.screen();
        if (s instanceof AbstractContainerScreen<?>) {
            if (s != lastScreen) {
                lastScreen = s;
                wait = 6; // give the server a moment to send the contents
            } else if (wait > 0 && --wait == 0) {
                report(mc);
            }
        } else {
            lastScreen = null;
        }
    }

    /** Total value of the player's own inventory from known prices. */
    private static double cachedTotal;
    private static long cachedAt;

    static double inventoryTotal(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - cachedAt < 500) return cachedTotal; // recompute at most twice a second
        cachedAt = now;
        cachedTotal = computeTotal(mc);
        return cachedTotal;
    }

    private static double computeTotal(Minecraft mc) {
        double v = 0;
        if (mc.player == null) return 0;
        for (Slot slot : mc.player.inventoryMenu.slots) {
            if (slot.container != mc.player.getInventory()) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            Double p = PriceBook.priceOf(stack);
            if (p != null) v += p * stack.getCount();
        }
        return v;
    }

    private static void report(Minecraft mc) {
        AbstractContainerMenu menu = mc.player.containerMenu;
        Totals inv = new Totals();
        Totals box = new Totals();
        for (Slot slot : menu.slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            Totals t = slot.container == mc.player.getInventory() ? inv : box;
            Double price = PriceBook.priceOf(stack);
            if (price == null) {
                t.unpriced += stack.getCount();
            } else {
                t.value += price * stack.getCount();
                t.priced += stack.getCount();
            }
        }
        boolean isContainer = !(menu instanceof InventoryMenu);
        String msg = "[Fracker] ";
        if (isContainer) msg += "Container: " + format(box) + "  |  ";
        msg += "Inventory: " + format(inv);
        mc.player.sendSystemMessage(Component.literal(msg));
    }

    private static String format(Totals t) {
        String s = String.format("$%,.2f", t.value);
        if (t.unpriced > 0) s += " (" + t.unpriced + " items with no price yet)";
        return s;
    }
}
