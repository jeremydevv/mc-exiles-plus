package dev.jeremydevv.exilesplus.shop;

import dev.jeremydevv.exilesplus.GuideClient;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

public final class ChestShopContainer {
    private record Pending(Object screen, int revision, int slot, int button, List<ItemStack> items,
                           String warning, long time) {}
    private Pending pending;

    public boolean block(Minecraft client, int containerId, int index, int button, ContainerInput input) {
        var previous = pending;
        pending = null;
        if (!GuideClient.onMineBounds() || client.player == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !shop(screen.getTitle().getString())) return false;
        var menu = screen.getMenu();
        if (menu != client.player.containerMenu || menu.containerId != containerId
                || index < 0 || index >= menu.slots.size()) return false;
        var target = menu.getSlot(index);
        if (target.container == client.player.getInventory() || !target.hasItem()) return false;
        var action = lines(target.getItem());
        var context = new ArrayList<String>();
        for (var slot : menu.slots) {
            if (slot != target && slot.container != client.player.getInventory() && slot.hasItem()) {
                context.addAll(lines(slot.getItem()));
            }
        }
        if (!checkout(action, context)) return false;
        var offer = ShopOffer.read(action, context);
        String warning = offer == null ? "Price unverified" : offer.warning();
        if (warning == null) return false;

        boolean pickup = input == ContainerInput.PICKUP && (button == 0 || button == 1)
                && menu.getCarried().isEmpty();
        long now = System.nanoTime();
        boolean override = ShopWarning.overrideHeld(client);
        if (pickup && override && previous != null && previous.screen == screen
                && previous.revision == menu.getStateId() && previous.slot == index && previous.button == button
                && previous.warning.equals(warning) && now - previous.time < 8_000_000_000L
                && previous.items.size() == menu.slots.size()) {
            boolean unchanged = true;
            for (int i = 0; i < menu.slots.size(); i++) {
                if (!ItemStack.matches(previous.items.get(i), menu.getSlot(i).getItem())) {
                    unchanged = false;
                    break;
                }
            }
            if (unchanged) return false;
        }
        if (pickup && !override) {
            pending = new Pending(screen, menu.getStateId(), index, button,
                    menu.slots.stream().map(slot -> slot.getItem().copy()).toList(), warning, now);
        }
        if (pickup && override) ShopWarning.show(warning, "Click normally first to review the offer");
        else if (pickup) ShopWarning.show(warning);
        else ShopWarning.show(warning, "Use a normal click with an empty cursor");
        return true;
    }

    static boolean shop(String title) {
        return title.indexOf('\ua987') >= 0 || ShopCheckout.plain(title).equals("chest shop");
    }

    static boolean checkout(List<String> action, List<String> context) {
        return ShopCheckout.buy(action, context);
    }

    private static List<String> lines(ItemStack item) {
        var result = new ArrayList<String>();
        result.add(item.getHoverName().getString());
        var lore = item.get(DataComponents.LORE);
        if (lore != null) lore.lines().forEach(line -> result.add(line.getString()));
        return result;
    }
}
