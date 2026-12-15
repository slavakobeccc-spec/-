package dev.mahi.webguard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Every Minecraft API touch point lives here. Names are Mojang mappings (26.x is unobfuscated)
 * taken from 1.21.x; unverified on 26.2 until it compiles.
 */
final class McBridge {

    private static final int HOTBAR = 9;

    private final Minecraft mc;

    McBridge(Minecraft mc) {
        this.mc = mc;
    }

    GuardLogic.Snapshot snapshot(WebGuardConfig c) {
        LocalPlayer p = mc.player;
        if (p == null) return null;
        Inventory inv = p.getInventory();
        return new GuardLogic.Snapshot(
                p.getHealth(),
                p.getMaxHealth(),
                p.getFoodData().getFoodLevel(),
                p.isOnFire(),
                p.isUsingItem(),
                inv.getSelectedSlot(),
                findFoodSlot(inv, c));
    }

    void selectSlot(int slot) {
        LocalPlayer p = mc.player;
        if (p == null || slot < 0 || slot >= HOTBAR) return;
        p.getInventory().setSelectedSlot(slot);
    }

    void startUse() {
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null) return;
        mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
    }

    void setUseHeld(boolean down) {
        mc.options.keyUse.setDown(down);
    }

    void message(String text) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        p.displayClientMessage(Component.literal("[webguard] " + text), false);
    }

    private static int findFoodSlot(Inventory inv, WebGuardConfig c) {
        if (c.foodSlot >= 0 && isFood(inv.getItem(c.foodSlot), c)) return c.foodSlot;
        int best = -1;
        int bestCount = 0;
        for (int i = 0; i < HOTBAR; i++) {
            ItemStack stack = inv.getItem(i);
            if (isFood(stack, c) && stack.getCount() > bestCount) {
                best = i;
                bestCount = stack.getCount();
            }
        }
        return best;
    }

    private static boolean isFood(ItemStack stack, WebGuardConfig c) {
        if (stack.isEmpty() || !stack.has(DataComponents.FOOD)) return false;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return !c.blacklist.contains(id);
    }
}
